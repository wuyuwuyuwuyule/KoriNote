package org.yangdai.kori.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import org.yangdai.kori.data.local.AppDatabase
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.presentation.screen.settings.extractBackupMediaRelativePaths
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

class WebDavSyncEngine(
    private val database: AppDatabase,
    private val transport: WebDavTransport,
    private val platformSupport: SyncPlatformSupport
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun sync(
        config: WebDavConfig,
        deviceId: String,
        activeEditingNoteId: String? = null,
        onStage: (String) -> Unit = {}
    ): Result<SyncReport> = runCatching {
        if (!transport.isSupported) {
            throw UnsupportedOperationException("当前平台暂不支持 WebDAV 同步")
        }
        if (!config.isConfigured) {
            throw IllegalStateException("请先完成 WebDAV 服务器与账号密码配置")
        }

        val noteDao = database.noteDao()
        val folderDao = database.folderDao()
        val syncRecordDao = database.syncRecordDao()

        val createdRemoteDirs = HashSet<String>()
        suspend fun ensureRemoteDirOnce(relativeDir: String) {
            val key = relativeDir.trim('/')
            if (createdRemoteDirs.contains(key)) return
            transport.ensureDirectory(config, key).getOrThrow()
            createdRemoteDirs.add(key)
        }

        // 1. Fetch remote sync_index.json (single lightweight HTTP GET)
        onStage("正在检查云端索引…")
        val rawIndexBytes = transport.getBytes(config, INDEX_FILE).getOrThrow()
        val remoteIndexExists = rawIndexBytes != null
        val remoteIndex = if (rawIndexBytes != null && rawIndexBytes.isNotEmpty()) {
            runCatching {
                json.decodeFromString<SyncIndexPayload>(rawIndexBytes.decodeToString())
            }.getOrElse {
                throw IllegalStateException("云端索引 sync_index.json 解析失败：${it.message}", it)
            }
        } else {
            SyncIndexPayload()
        }

        // Pre-seed remote directories already known to exist from remoteIndex to avoid redundant MKCOL calls.
        // If any directory was externally deleted, transport PUT auto-recovers on HTTP 404/409.
        if (remoteIndexExists) {
            createdRemoteDirs.add("")
            if (remoteIndex.notes.isNotEmpty()) {
                createdRemoteDirs.add(NOTES_DIR)
            }
            if (remoteIndex.mediaManifest.isNotEmpty()) {
                createdRemoteDirs.add(MEDIA_DIR)
                for (relPath in remoteIndex.mediaManifest.keys) {
                    val mediaSubDir = relPath.substringBeforeLast('/', "")
                    if (mediaSubDir.isNotEmpty()) {
                        createdRemoteDirs.add("$MEDIA_DIR/$mediaSubDir")
                    }
                }
            }
        }

        val nowIso = Clock.System.now().toString()
        val nextRemoteFolders = remoteIndex.folders.toMutableMap()
        val nextRemoteFolderTombstones = remoteIndex.folderTombstones.toMutableMap()
        val nextRemoteNotes = remoteIndex.notes.toMutableMap()
        val nextRemoteNoteTombstones = remoteIndex.noteTombstones.toMutableMap()
        val nextMediaManifest = remoteIndex.mediaManifest.toMutableMap()

        var remoteIndexDirty = !remoteIndexExists
        var pulledAnyLocal = false
        var currentRevision = remoteIndex.revision
        var pendingIndexNoteOps = 0
        var pendingIndexMediaBytes = 0L
        var hasFlushedCheckpoint = false
        var lastCheckpointedReport: SyncReport? = null
        var consecutiveEmptyMediaProbes = 0

        var pushedNotes = 0
        var pulledNotes = 0
        var deletedRemoteNotes = 0
        var deletedLocalNotes = 0
        var conflictCopiesCreated = 0
        var pushedFolders = 0
        var pulledFolders = 0
        var uploadedMedia = 0
        var downloadedMedia = 0

        fun buildCurrentReport(): SyncReport = SyncReport(
            pushedNotes = pushedNotes,
            pulledNotes = pulledNotes,
            deletedRemoteNotes = deletedRemoteNotes,
            deletedLocalNotes = deletedLocalNotes,
            conflictCopiesCreated = conflictCopiesCreated,
            pushedFolders = pushedFolders,
            pulledFolders = pulledFolders,
            uploadedMedia = uploadedMedia,
            downloadedMedia = downloadedMedia
        )

        suspend fun flushRemoteIndex(stageMessage: String?) {
            if (!remoteIndexDirty) return
            if (stageMessage != null) {
                onStage(stageMessage)
            }
            ensureRemoteDirOnce("")
            val nextRevision = currentRevision + 1L
            val nextIndex = SyncIndexPayload(
                schemaVersion = 1,
                revision = nextRevision,
                updatedAt = Clock.System.now().toString(),
                deviceId = deviceId,
                folders = nextRemoteFolders,
                folderTombstones = pruneOldTombstones(nextRemoteFolderTombstones),
                notes = nextRemoteNotes,
                noteTombstones = pruneOldTombstones(nextRemoteNoteTombstones),
                mediaManifest = nextMediaManifest
            )
            val indexBytes = json.encodeToString(nextIndex).encodeToByteArray()
            transport.putBytes(config, INDEX_FILE, indexBytes).getOrThrow()
            currentRevision = nextRevision
            remoteIndexDirty = false
            pendingIndexNoteOps = 0
            pendingIndexMediaBytes = 0L
            hasFlushedCheckpoint = true
            lastCheckpointedReport = buildCurrentReport()
        }

        suspend fun maybeFlushCheckpoint(stageMessage: String) {
            if (!remoteIndexDirty) return
            if (pendingIndexNoteOps >= CHECKPOINT_NOTE_INTERVAL ||
                pendingIndexMediaBytes >= CHECKPOINT_MEDIA_BYTES
            ) {
                flushRemoteIndex(stageMessage)
            }
        }

        val allRecords = syncRecordDao.getAllRecords().associateBy { it.entityKey }.toMutableMap()

        try {

        // ============================================================
        // Phase A: Bidirectional Folder Merge (must run before Notes)
        // ============================================================
        onStage("正在同步文件夹…")
        val localFolders = folderDao.getAllFoldersRaw().associateBy { it.id }
        val localNotesBeforeFolderMerge = noteDao.getAllNotesRaw().associateBy { it.id }

        val localFolderTombstoneIds = allRecords.values
            .filter { it.entityType == SyncRecordEntity.TYPE_FOLDER && it.isDeletedLocally }
            .map { it.entityId }

        val allFolderIds = LinkedHashSet<String>().apply {
            addAll(localFolders.keys)
            addAll(remoteIndex.folders.keys)
            addAll(remoteIndex.folderTombstones.keys)
            addAll(localFolderTombstoneIds)
        }

        for (folderId in allFolderIds) {
            val key = SyncRecordEntity.folderKey(folderId)
            val base = allRecords[key]
            val baseHash = base?.lastSyncedHash?.takeIf { it.isNotEmpty() }
            val local = localFolders[folderId]
            val localHash = local?.let { computeFolderHash(it) }
            val localDeleted = local == null && base?.isDeletedLocally == true
            val remote = remoteIndex.folders[folderId]
            val remoteTombstone = remoteIndex.folderTombstones[folderId]

            when {
                // Case A1: Deleted locally
                localDeleted -> {
                    if (remote != null) {
                        if (baseHash != null && remote.hash == baseHash) {
                            nextRemoteFolders.remove(folderId)
                            nextRemoteFolderTombstones[folderId] = base.deletedAt ?: nowIso
                            remoteIndexDirty = true
                            syncRecordDao.deleteRecord(key)
                            allRecords.remove(key)
                        } else {
                            // Remote modified while local deleted -> keep remote folder
                            folderDao.insertFolder(remote.folder)
                            pulledFolders++
                            pulledAnyLocal = true
                            val rec = SyncRecordEntity(
                                entityKey = key,
                                entityType = SyncRecordEntity.TYPE_FOLDER,
                                entityId = folderId,
                                lastSyncedHash = remote.hash,
                                lastSyncedUpdatedAt = remote.updatedAt
                            )
                            syncRecordDao.upsertRecord(rec)
                            allRecords[key] = rec
                        }
                    } else {
                        syncRecordDao.deleteRecord(key)
                        allRecords.remove(key)
                    }
                }

                // Case A2: Remote tombstone exists (and no active remote folder)
                local != null && remote == null && remoteTombstone != null -> {
                    if (baseHash != null && localHash == baseHash) {
                        // Detach any locally modified child notes so CASCADE never destroys edits
                        val childIds = noteDao.getNoteIdsByFolderId(folderId)
                        for (childId in childIds) {
                            val childNote = localNotesBeforeFolderMerge[childId] ?: continue
                            val childRec = allRecords[SyncRecordEntity.noteKey(childId)]
                            val childHash = computeNoteHash(childNote)
                            val childModifiedLocally = childRec == null || childRec.lastSyncedHash != childHash
                            if (childModifiedLocally) {
                                noteDao.updateNote(childNote.copy(folderId = null))
                            }
                        }
                        folderDao.deleteFolderById(folderId)
                        pulledAnyLocal = true
                        syncRecordDao.deleteRecord(key)
                        allRecords.remove(key)
                    } else {
                        // Locally created or modified -> revive folder remotely
                        val hash = localHash!!
                        nextRemoteFolders[folderId] = SyncFolderPayload(
                            folder = local,
                            hash = hash,
                            updatedAt = nowIso
                        )
                        nextRemoteFolderTombstones.remove(folderId)
                        remoteIndexDirty = true
                        pushedFolders++
                        val rec = SyncRecordEntity(
                            entityKey = key,
                            entityType = SyncRecordEntity.TYPE_FOLDER,
                            entityId = folderId,
                            lastSyncedHash = hash,
                            lastSyncedUpdatedAt = nowIso
                        )
                        syncRecordDao.upsertRecord(rec)
                        allRecords[key] = rec
                    }
                }

                // Case A3: Only local folder exists
                local != null && remote == null -> {
                    val hash = localHash!!
                    nextRemoteFolders[folderId] = SyncFolderPayload(
                        folder = local,
                        hash = hash,
                        updatedAt = nowIso
                    )
                    nextRemoteFolderTombstones.remove(folderId)
                    remoteIndexDirty = true
                    pushedFolders++
                    val rec = SyncRecordEntity(
                        entityKey = key,
                        entityType = SyncRecordEntity.TYPE_FOLDER,
                        entityId = folderId,
                        lastSyncedHash = hash,
                        lastSyncedUpdatedAt = nowIso
                    )
                    syncRecordDao.upsertRecord(rec)
                    allRecords[key] = rec
                }

                // Case A4: Only remote folder exists
                local == null && remote != null -> {
                    folderDao.insertFolder(remote.folder)
                    pulledFolders++
                    pulledAnyLocal = true
                    val rec = SyncRecordEntity(
                        entityKey = key,
                        entityType = SyncRecordEntity.TYPE_FOLDER,
                        entityId = folderId,
                        lastSyncedHash = remote.hash,
                        lastSyncedUpdatedAt = remote.updatedAt
                    )
                    syncRecordDao.upsertRecord(rec)
                    allRecords[key] = rec
                }

                // Case A5: Both local and remote exist
                local != null && remote != null -> {
                    val hash = localHash!!
                    if (hash == remote.hash) {
                        if (base == null || base.lastSyncedHash != hash || base.isDeletedLocally) {
                            val rec = SyncRecordEntity(
                                entityKey = key,
                                entityType = SyncRecordEntity.TYPE_FOLDER,
                                entityId = folderId,
                                lastSyncedHash = hash,
                                lastSyncedUpdatedAt = remote.updatedAt
                            )
                            syncRecordDao.upsertRecord(rec)
                            allRecords[key] = rec
                        }
                    } else {
                        val localChanged = baseHash == null || hash != baseHash
                        val remoteChanged = baseHash == null || remote.hash != baseHash
                        if (localChanged && !remoteChanged) {
                            nextRemoteFolders[folderId] = SyncFolderPayload(
                                folder = local,
                                hash = hash,
                                updatedAt = nowIso
                            )
                            remoteIndexDirty = true
                            pushedFolders++
                            val rec = SyncRecordEntity(
                                entityKey = key,
                                entityType = SyncRecordEntity.TYPE_FOLDER,
                                entityId = folderId,
                                lastSyncedHash = hash,
                                lastSyncedUpdatedAt = nowIso
                            )
                            syncRecordDao.upsertRecord(rec)
                            allRecords[key] = rec
                        } else if (!localChanged && remoteChanged) {
                            folderDao.insertFolder(remote.folder)
                            pulledFolders++
                            pulledAnyLocal = true
                            val rec = SyncRecordEntity(
                                entityKey = key,
                                entityType = SyncRecordEntity.TYPE_FOLDER,
                                entityId = folderId,
                                lastSyncedHash = remote.hash,
                                lastSyncedUpdatedAt = remote.updatedAt
                            )
                            syncRecordDao.upsertRecord(rec)
                            allRecords[key] = rec
                        } else {
                            // Both changed: prefer the newer folder metadata
                            val remoteMs = parseTimestampMs(remote.updatedAt)
                            val localBaseMs = parseTimestampMs(base?.lastSyncedUpdatedAt ?: local.createdAt)
                            if (remoteMs > localBaseMs) {
                                folderDao.insertFolder(remote.folder)
                                pulledFolders++
                                pulledAnyLocal = true
                                val rec = SyncRecordEntity(
                                    entityKey = key,
                                    entityType = SyncRecordEntity.TYPE_FOLDER,
                                    entityId = folderId,
                                    lastSyncedHash = remote.hash,
                                    lastSyncedUpdatedAt = remote.updatedAt
                                )
                                syncRecordDao.upsertRecord(rec)
                                allRecords[key] = rec
                            } else {
                                nextRemoteFolders[folderId] = SyncFolderPayload(
                                    folder = local,
                                    hash = hash,
                                    updatedAt = nowIso
                                )
                                remoteIndexDirty = true
                                pushedFolders++
                                val rec = SyncRecordEntity(
                                    entityKey = key,
                                    entityType = SyncRecordEntity.TYPE_FOLDER,
                                    entityId = folderId,
                                    lastSyncedHash = hash,
                                    lastSyncedUpdatedAt = nowIso
                                )
                                syncRecordDao.upsertRecord(rec)
                                allRecords[key] = rec
                            }
                        }
                    }
                }
            }
        }

        // Helper lambdas for media + single-note upload/download
        val validFolderIds = folderDao.getAllFolderIds().toHashSet()

        suspend fun uploadNoteAndMedia(
            note: NoteEntity,
            noteHash: String,
            preferRemoteMediaCheck: Boolean = false,
            checkpointStage: String = "正在保存同步进度…"
        ): List<String> {
            val mediaPaths = extractBackupMediaRelativePaths(listOf(note))
            for (relPath in mediaPaths) {
                val localSize = platformSupport.localMediaSize(relPath) ?: continue
                val remoteSize = nextMediaManifest[relPath]
                if (remoteSize == localSize) continue

                // Zero-traffic existence check when recovering from a previous interrupted sync
                // (avoids re-uploading multi-MB media files that already reached the cloud).
                val shouldProbeRemote = preferRemoteMediaCheck ||
                    (!remoteIndexExists && consecutiveEmptyMediaProbes < MAX_EMPTY_MEDIA_PROBES)
                if (shouldProbeRemote) {
                    val existingRemoteSize = transport.getRemoteFileSize(config, "$MEDIA_DIR/$relPath").getOrThrow()
                    if (existingRemoteSize != null && existingRemoteSize == localSize) {
                        nextMediaManifest[relPath] = localSize
                        remoteIndexDirty = true
                        consecutiveEmptyMediaProbes = 0
                        val mediaSubDir = relPath.substringBeforeLast('/', "")
                        createdRemoteDirs.add(if (mediaSubDir.isEmpty()) MEDIA_DIR else "$MEDIA_DIR/$mediaSubDir")
                        continue
                    } else if (!preferRemoteMediaCheck && existingRemoteSize == null) {
                        consecutiveEmptyMediaProbes++
                    }
                }

                val mediaSubDir = relPath.substringBeforeLast('/', "")
                val remoteDir = if (mediaSubDir.isEmpty()) MEDIA_DIR else "$MEDIA_DIR/$mediaSubDir"
                ensureRemoteDirOnce(remoteDir)
                transport.uploadLocalMedia(config, "$MEDIA_DIR/$relPath", relPath).getOrThrow()
                nextMediaManifest[relPath] = localSize
                remoteIndexDirty = true
                uploadedMedia++
                pendingIndexMediaBytes += localSize
                maybeFlushCheckpoint(checkpointStage)
            }

            ensureRemoteDirOnce(NOTES_DIR)
            val payload = SyncNotePayload(
                note = note,
                hash = noteHash,
                mediaPaths = mediaPaths
            )
            val bytes = json.encodeToString(payload).encodeToByteArray()
            transport.putBytes(config, "$NOTES_DIR/${note.id}.json", bytes).getOrThrow()
            nextRemoteNotes[note.id] = SyncNoteIndexEntry(
                hash = noteHash,
                updatedAt = note.updatedAt,
                isDeleted = note.isDeleted,
                mediaPaths = mediaPaths
            )
            nextRemoteNoteTombstones.remove(note.id)
            remoteIndexDirty = true
            pendingIndexNoteOps++
            return mediaPaths
        }

        suspend fun downloadMissingMedia(mediaPaths: List<String>) {
            for (relPath in mediaPaths) {
                val expectedSize = nextMediaManifest[relPath]
                val localSize = platformSupport.localMediaSize(relPath)
                if (localSize != null && (expectedSize == null || localSize == expectedSize)) {
                    continue
                }
                val ok = transport.downloadToLocalMedia(config, "$MEDIA_DIR/$relPath", relPath)
                    .getOrDefault(false)
                if (ok) {
                    downloadedMedia++
                }
            }
        }

        suspend fun fetchRemoteNotePayload(noteId: String): SyncNotePayload? {
            val bytes = transport.getBytes(config, "$NOTES_DIR/$noteId.json").getOrThrow() ?: return null
            return json.decodeFromString<SyncNotePayload>(bytes.decodeToString())
        }

        fun sanitizeFolderId(note: NoteEntity): NoteEntity =
            if (note.folderId != null && note.folderId !in validFolderIds) {
                note.copy(folderId = null)
            } else {
                note
            }

        suspend fun buildConflictCopy(sourceNote: NoteEntity): NoteEntity {
            val newId = Uuid.random().toString()
            val tz = TimeZone.currentSystemDefault()
            val dt = runCatching { Instant.parse(sourceNote.updatedAt) }
                .getOrElse { Clock.System.now() }
                .toLocalDateTime(tz)
            val dateParts = dt.date.toString().split("-")
            val mmdd = if (dateParts.size == 3) "${dateParts[1]}-${dateParts[2]}" else dt.date.toString()
            val hhmm = "${dt.time.hour.toString().padStart(2, '0')}:${dt.time.minute.toString().padStart(2, '0')}"
            val stamp = "$mmdd $hhmm"
            val baseTitle = sourceNote.title.ifBlank { "未命名笔记" }
            val conflictTitle = "$baseTitle（冲突副本 $stamp）"

            // Copy any media owned under sourceNote.id/ to newId/ so deleting either copy stays safe
            var rewrittenContent = sourceNote.content
            val oldPrefix = "${sourceNote.id}/"
            val newPrefix = "$newId/"
            val sourceMedia = extractBackupMediaRelativePaths(listOf(sourceNote))
            for (relPath in sourceMedia) {
                if (relPath.startsWith(oldPrefix)) {
                    val fileName = relPath.removePrefix(oldPrefix)
                    val targetRelPath = "$newPrefix$fileName"
                    if (platformSupport.copyLocalMedia(relPath, targetRelPath)) {
                        rewrittenContent = rewrittenContent.replace(relPath, targetRelPath)
                    }
                }
            }
            if (sourceNote.noteType == NoteType.Drawing) {
                platformSupport.copyLocalMedia("${sourceNote.id}/ink.png", "$newId/ink.png")
            }

            return sanitizeFolderId(
                sourceNote.copy(
                    id = newId,
                    title = conflictTitle,
                    content = rewrittenContent,
                    updatedAt = Clock.System.now().toString()
                )
            )
        }

        // ============================================================
        // Phase B: Bidirectional Note Merge (3-way + zero-loss conflict)
        // ============================================================
        onStage("正在比对笔记变更…")
        val localNotes = noteDao.getAllNotesRaw().associateBy { it.id }
        val localNoteTombstoneIds = allRecords.values
            .filter { it.entityType == SyncRecordEntity.TYPE_NOTE && it.isDeletedLocally }
            .map { it.entityId }

        val allNoteIds = LinkedHashSet<String>().apply {
            addAll(localNotes.keys)
            addAll(remoteIndex.notes.keys)
            addAll(remoteIndex.noteTombstones.keys)
            addAll(localNoteTombstoneIds)
        }

        var processedNotes = 0
        val totalNotesCount = allNoteIds.size.coerceAtLeast(1)

        for (noteId in allNoteIds) {
            processedNotes++
            val key = SyncRecordEntity.noteKey(noteId)
            val base = allRecords[key]
            val baseHash = base?.lastSyncedHash?.takeIf { it.isNotEmpty() }
            val local = localNotes[noteId]
            val localHash = local?.let { computeNoteHash(it) }
            val localDeleted = local == null && base?.isDeletedLocally == true
            val remoteEntry = remoteIndex.notes[noteId]
            val remoteTombstone = remoteIndex.noteTombstones[noteId]
            val isBeingEdited = activeEditingNoteId != null && noteId == activeEditingNoteId

            when {
                // Case B1: Permanently deleted locally
                localDeleted -> {
                    if (remoteEntry != null) {
                        if (baseHash != null && remoteEntry.hash == baseHash) {
                            onStage("正在清理云端已删除笔记 ($processedNotes/$totalNotesCount)…")
                            transport.deleteRemote(config, "$NOTES_DIR/$noteId.json").getOrThrow()
                            nextRemoteNotes.remove(noteId)
                            nextRemoteNoteTombstones[noteId] = base.deletedAt ?: nowIso
                            remoteIndexDirty = true
                            pendingIndexNoteOps++
                            deletedRemoteNotes++
                            syncRecordDao.deleteRecord(key)
                            allRecords.remove(key)
                            maybeFlushCheckpoint("正在保存同步进度 ($processedNotes/$totalNotesCount)…")
                        } else {
                            // Remote was edited while local deleted -> edit wins over delete
                            onStage("正在拉取云端更新 ($processedNotes/$totalNotesCount)…")
                            val payload = fetchRemoteNotePayload(noteId)
                            if (payload != null) {
                                val sanitized = sanitizeFolderId(payload.note)
                                val allMedia = (payload.mediaPaths + extractBackupMediaRelativePaths(listOf(sanitized))).distinct()
                                downloadMissingMedia(allMedia)
                                noteDao.insertNote(sanitized)
                                pulledNotes++
                                pulledAnyLocal = true
                                val finalHash = computeNoteHash(sanitized)
                                val rec = SyncRecordEntity(
                                    entityKey = key,
                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                    entityId = noteId,
                                    lastSyncedHash = finalHash,
                                    lastSyncedUpdatedAt = sanitized.updatedAt
                                )
                                syncRecordDao.upsertRecord(rec)
                                allRecords[key] = rec
                            }
                        }
                    } else {
                        syncRecordDao.deleteRecord(key)
                        allRecords.remove(key)
                    }
                }

                // Case B2: Permanently deleted remotely (tombstone present, no active remote entry)
                local != null && remoteEntry == null && remoteTombstone != null -> {
                    if (baseHash != null && localHash == baseHash) {
                        if (!isBeingEdited) {
                            noteDao.deleteNoteById(noteId)
                            deletedLocalNotes++
                            pulledAnyLocal = true
                            syncRecordDao.deleteRecord(key)
                            allRecords.remove(key)
                        }
                    } else {
                        // Locally modified or created -> keep local edit and push to cloud
                        onStage("正在上传笔记 ($processedNotes/$totalNotesCount)…")
                        val hash = localHash!!
                        val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"
                        uploadNoteAndMedia(
                            note = local,
                            noteHash = hash,
                            preferRemoteMediaCheck = baseHash != null && baseHash == hash,
                            checkpointStage = checkpointStage
                        )
                        pushedNotes++
                        val rec = SyncRecordEntity(
                            entityKey = key,
                            entityType = SyncRecordEntity.TYPE_NOTE,
                            entityId = noteId,
                            lastSyncedHash = hash,
                            lastSyncedUpdatedAt = local.updatedAt
                        )
                        syncRecordDao.upsertRecord(rec)
                        allRecords[key] = rec
                        maybeFlushCheckpoint(checkpointStage)
                    }
                }

                // Case B3: Only exists locally -> Push
                local != null && remoteEntry == null -> {
                    onStage("正在上传新笔记 ($processedNotes/$totalNotesCount)…")
                    val hash = localHash!!
                    val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"
                    uploadNoteAndMedia(
                        note = local,
                        noteHash = hash,
                        preferRemoteMediaCheck = baseHash != null && baseHash == hash,
                        checkpointStage = checkpointStage
                    )
                    pushedNotes++
                    val rec = SyncRecordEntity(
                        entityKey = key,
                        entityType = SyncRecordEntity.TYPE_NOTE,
                        entityId = noteId,
                        lastSyncedHash = hash,
                        lastSyncedUpdatedAt = local.updatedAt
                    )
                    syncRecordDao.upsertRecord(rec)
                    allRecords[key] = rec
                    maybeFlushCheckpoint(checkpointStage)
                }

                // Case B4: Only exists remotely -> Pull
                local == null && remoteEntry != null -> {
                    onStage("正在拉取云端笔记 ($processedNotes/$totalNotesCount)…")
                    val payload = fetchRemoteNotePayload(noteId)
                    if (payload != null) {
                        val sanitized = sanitizeFolderId(payload.note)
                        val allMedia = (payload.mediaPaths + extractBackupMediaRelativePaths(listOf(sanitized))).distinct()
                        downloadMissingMedia(allMedia)
                        noteDao.insertNote(sanitized)
                        pulledNotes++
                        pulledAnyLocal = true
                        val finalHash = computeNoteHash(sanitized)
                        val rec = SyncRecordEntity(
                            entityKey = key,
                            entityType = SyncRecordEntity.TYPE_NOTE,
                            entityId = noteId,
                            lastSyncedHash = finalHash,
                            lastSyncedUpdatedAt = sanitized.updatedAt
                        )
                        syncRecordDao.upsertRecord(rec)
                        allRecords[key] = rec
                    }
                }

                // Case B5: Exists on both local and remote
                local != null && remoteEntry != null -> {
                    val hash = localHash!!
                    if (hash == remoteEntry.hash) {
                        // Identical content; ensure any missing local media is downloaded & record synced
                        if (remoteEntry.mediaPaths.isNotEmpty()) {
                            downloadMissingMedia(remoteEntry.mediaPaths)
                        }
                        if (base == null || base.lastSyncedHash != hash || base.isDeletedLocally) {
                            val rec = SyncRecordEntity(
                                entityKey = key,
                                entityType = SyncRecordEntity.TYPE_NOTE,
                                entityId = noteId,
                                lastSyncedHash = hash,
                                lastSyncedUpdatedAt = local.updatedAt
                            )
                            syncRecordDao.upsertRecord(rec)
                            allRecords[key] = rec
                        }
                    } else {
                        val localChanged = baseHash == null || hash != baseHash
                        val remoteChanged = baseHash == null || remoteEntry.hash != baseHash

                        when {
                            localChanged && !remoteChanged -> {
                                onStage("正在上传更新 ($processedNotes/$totalNotesCount)…")
                                val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"
                                uploadNoteAndMedia(
                                    note = local,
                                    noteHash = hash,
                                    preferRemoteMediaCheck = false,
                                    checkpointStage = checkpointStage
                                )
                                pushedNotes++
                                val rec = SyncRecordEntity(
                                    entityKey = key,
                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                    entityId = noteId,
                                    lastSyncedHash = hash,
                                    lastSyncedUpdatedAt = local.updatedAt
                                )
                                syncRecordDao.upsertRecord(rec)
                                allRecords[key] = rec
                                maybeFlushCheckpoint(checkpointStage)
                            }

                            !localChanged && remoteChanged -> {
                                if (!isBeingEdited) {
                                    onStage("正在拉取更新 ($processedNotes/$totalNotesCount)…")
                                    val payload = fetchRemoteNotePayload(noteId)
                                    if (payload != null) {
                                        val sanitized = sanitizeFolderId(payload.note)
                                        val allMedia = (payload.mediaPaths + extractBackupMediaRelativePaths(listOf(sanitized))).distinct()
                                        downloadMissingMedia(allMedia)
                                        noteDao.insertNote(sanitized)
                                        pulledNotes++
                                        pulledAnyLocal = true
                                        val finalHash = computeNoteHash(sanitized)
                                        val rec = SyncRecordEntity(
                                            entityKey = key,
                                            entityType = SyncRecordEntity.TYPE_NOTE,
                                            entityId = noteId,
                                            lastSyncedHash = finalHash,
                                            lastSyncedUpdatedAt = sanitized.updatedAt
                                        )
                                        syncRecordDao.upsertRecord(rec)
                                        allRecords[key] = rec
                                    }
                                }
                            }

                            else -> {
                                // TRUE CONFLICT: both local & remote changed offline
                                if (!isBeingEdited) {
                                    onStage("检测到多端编辑冲突，正在保留冲突副本…")
                                    val remotePayload = fetchRemoteNotePayload(noteId)
                                    if (remotePayload != null) {
                                        val remoteNote = sanitizeFolderId(remotePayload.note)
                                        val remoteMedia = (remotePayload.mediaPaths + extractBackupMediaRelativePaths(listOf(remoteNote))).distinct()
                                        downloadMissingMedia(remoteMedia)

                                        val localMs = parseTimestampMs(local.updatedAt)
                                        val remoteMs = parseTimestampMs(remoteNote.updatedAt)

                                        if (localMs >= remoteMs) {
                                            // Local is newer -> keep local as main, save remote as conflict copy
                                            val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"
                                            val conflictCopy = buildConflictCopy(remoteNote)
                                            val conflictHash = computeNoteHash(conflictCopy)
                                            noteDao.insertNote(conflictCopy)
                                            uploadNoteAndMedia(
                                                note = conflictCopy,
                                                noteHash = conflictHash,
                                                preferRemoteMediaCheck = false,
                                                checkpointStage = checkpointStage
                                            )
                                            syncRecordDao.upsertRecord(
                                                SyncRecordEntity(
                                                    entityKey = SyncRecordEntity.noteKey(conflictCopy.id),
                                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                                    entityId = conflictCopy.id,
                                                    lastSyncedHash = conflictHash,
                                                    lastSyncedUpdatedAt = conflictCopy.updatedAt
                                                )
                                            )

                                            uploadNoteAndMedia(
                                                note = local,
                                                noteHash = hash,
                                                preferRemoteMediaCheck = false,
                                                checkpointStage = checkpointStage
                                            )
                                            syncRecordDao.upsertRecord(
                                                SyncRecordEntity(
                                                    entityKey = key,
                                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                                    entityId = noteId,
                                                    lastSyncedHash = hash,
                                                    lastSyncedUpdatedAt = local.updatedAt
                                                )
                                            )
                                            pushedNotes++
                                            conflictCopiesCreated++
                                            pulledAnyLocal = true
                                            maybeFlushCheckpoint(checkpointStage)
                                        } else {
                                            // Remote is newer -> save local as conflict copy, pull remote as main
                                            val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"
                                            val conflictCopy = buildConflictCopy(local)
                                            val conflictHash = computeNoteHash(conflictCopy)
                                            noteDao.insertNote(conflictCopy)
                                            uploadNoteAndMedia(
                                                note = conflictCopy,
                                                noteHash = conflictHash,
                                                preferRemoteMediaCheck = false,
                                                checkpointStage = checkpointStage
                                            )
                                            syncRecordDao.upsertRecord(
                                                SyncRecordEntity(
                                                    entityKey = SyncRecordEntity.noteKey(conflictCopy.id),
                                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                                    entityId = conflictCopy.id,
                                                    lastSyncedHash = conflictHash,
                                                    lastSyncedUpdatedAt = conflictCopy.updatedAt
                                                )
                                            )

                                            noteDao.insertNote(remoteNote)
                                            val remoteFinalHash = computeNoteHash(remoteNote)
                                            syncRecordDao.upsertRecord(
                                                SyncRecordEntity(
                                                    entityKey = key,
                                                    entityType = SyncRecordEntity.TYPE_NOTE,
                                                    entityId = noteId,
                                                    lastSyncedHash = remoteFinalHash,
                                                    lastSyncedUpdatedAt = remoteNote.updatedAt
                                                )
                                            )
                                            pulledNotes++
                                            conflictCopiesCreated++
                                            pulledAnyLocal = true
                                            maybeFlushCheckpoint(checkpointStage)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ============================================================
        // Phase C: Final commit of sync_index.json (if any changes remain since last checkpoint)
        // ============================================================
        if (remoteIndexDirty) {
            flushRemoteIndex("正在更新云端同步索引…")
        }

        if (pulledAnyLocal || downloadedMedia > 0) {
            platformSupport.clearThumbnailCache()
        }

        buildCurrentReport()
        } catch (t: Throwable) {
            if (t is CancellationException) throw t

            val httpErr = findWebDavHttpException(t)
            val isRateLimited = httpErr?.isRateLimited == true
            val isAuthError = httpErr?.statusCode == 401 || httpErr?.statusCode == 403

            // Best-effort final checkpoint for non-rate-limit, non-auth interruptions when unsaved progress exists
            if (remoteIndexDirty && !isRateLimited && !isAuthError &&
                (pushedNotes > 0 || deletedRemoteNotes > 0 || uploadedMedia > 0 || pushedFolders > 0)
            ) {
                runCatching { flushRemoteIndex(stageMessage = null) }
            }

            if (pulledAnyLocal || downloadedMedia > 0) {
                platformSupport.clearThumbnailCache()
            }

            val savedReport = lastCheckpointedReport ?: buildCurrentReport()
            val hasSavedProgress = hasFlushedCheckpoint && savedReport.hasAnyChanges
            val hasAnyPartialWork = buildCurrentReport().hasAnyChanges

            if (isRateLimited || hasSavedProgress) {
                val savedSummary = savedReport.toHumanSummary()
                val msg = when {
                    isRateLimited && hasSavedProgress ->
                        "触发网盘请求频率限制，已保存同步断点（本轮已保存：$savedSummary），稍后将从断点继续同步"
                    isRateLimited && hasAnyPartialWork ->
                        "触发网盘请求频率限制（HTTP ${httpErr?.statusCode}），稍后重试时将自动跳过已传媒体并继续"
                    isRateLimited ->
                        httpErr?.message ?: "网盘触发请求频率限制，请稍后再试"
                    else ->
                        "${t.message ?: "同步中断"}（已保存断点：$savedSummary，下次将从断点继续）"
                }
                throw SyncInterruptedException(
                    message = msg,
                    causeError = t,
                    isRateLimited = isRateLimited,
                    retryAfterSeconds = httpErr?.retryAfterSeconds,
                    partialReport = if (hasSavedProgress) savedReport else buildCurrentReport(),
                    checkpointSaved = hasSavedProgress
                )
            }

            throw t
        }
    }

    private fun findWebDavHttpException(t: Throwable): WebDavHttpException? {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 8) {
            if (cur is WebDavHttpException) return cur
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun computeNoteHash(note: NoteEntity): String {
        val canonical = buildString {
            append(note.id).append('\u0000')
            append(note.title).append('\u0000')
            append(note.content).append('\u0000')
            append(note.createdAt).append('\u0000')
            append(note.isPinned).append('\u0000')
            append(note.isDeleted).append('\u0000')
            append(note.folderId ?: "").append('\u0000')
            append(note.noteType.name).append('\u0000')
            append(note.isTemplate)
        }
        return platformSupport.sha256Hex(canonical.encodeToByteArray())
    }

    private fun computeFolderHash(folder: FolderEntity): String {
        val canonical = buildString {
            append(folder.id).append('\u0000')
            append(folder.name).append('\u0000')
            append(folder.createdAt).append('\u0000')
            append(folder.colorValue).append('\u0000')
            append(folder.isStarred).append('\u0000')
            append(folder.sortOrder)
        }
        return platformSupport.sha256Hex(canonical.encodeToByteArray())
    }

    private fun parseTimestampMs(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilliseconds() }.getOrDefault(0L)

    private fun pruneOldTombstones(tombstones: Map<String, String>): Map<String, String> {
        if (tombstones.size <= 500) return tombstones
        val cutoffMs = Clock.System.now().toEpochMilliseconds() - TOMBSTONE_RETENTION_MS
        return tombstones.filterValues { parseTimestampMs(it) >= cutoffMs }
    }

    companion object {
        private const val INDEX_FILE = "sync_index.json"
        private const val NOTES_DIR = "notes"
        private const val MEDIA_DIR = "media"
        private const val TOMBSTONE_RETENTION_MS = 90L * 24L * 60L * 60L * 1000L
        private const val CHECKPOINT_NOTE_INTERVAL = 10
        private const val CHECKPOINT_MEDIA_BYTES = 5L * 1024L * 1024L
        private const val MAX_EMPTY_MEDIA_PROBES = 3
    }
}
