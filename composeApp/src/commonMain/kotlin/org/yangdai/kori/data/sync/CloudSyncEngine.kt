package org.yangdai.kori.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.Json
import org.yangdai.kori.data.cache.NoteContentCache
import org.yangdai.kori.data.local.AppDatabase
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.dao.NoteDao
import org.yangdai.kori.data.local.dao.NoteSearchDao
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.dao.TodoDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSyncMeta
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.local.entity.toSearchContentEntity
import org.yangdai.kori.data.local.entity.withComputedSummary
import org.yangdai.kori.data.repository.SnapshotRepositoryImpl
import org.yangdai.kori.domain.model.sanitizeTwoLevelFolders
import org.yangdai.kori.domain.repository.SnapshotRepository
import org.yangdai.kori.presentation.screen.settings.extractBackupMediaRelativePaths
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal interface SyncLocalStore {
    suspend fun getAllRecords(): List<SyncRecordEntity>
    suspend fun upsertRecord(record: SyncRecordEntity)
    suspend fun deleteRecord(entityKey: String)
    suspend fun commitPendingRecordChanges(
        upserts: List<SyncRecordEntity>,
        deleteKeys: List<String>
    )

    suspend fun getAllFoldersRaw(): List<FolderEntity>
    suspend fun getAllFolderIds(): List<String>
    suspend fun insertFolder(folder: FolderEntity)
    suspend fun updateFolder(folder: FolderEntity)
    suspend fun clearParentIdForChildren(parentId: String)
    suspend fun deleteFolderById(id: String)
    suspend fun updateFolderParentId(id: String, parentId: String?)

    suspend fun getAllNoteSyncMeta(): List<NoteSyncMeta>
    suspend fun getNoteById(id: String): NoteEntity?
    suspend fun getNoteIdsByFolderId(folderId: String): List<String>
    suspend fun insertNote(note: NoteEntity)
    suspend fun updateNote(note: NoteEntity)
    suspend fun deleteNoteById(id: String)

    suspend fun saveNoteSnapshot(noteId: String, content: String)

    suspend fun getAllTodosRaw(): List<TodoEntity>
    suspend fun insertTodo(todo: TodoEntity)
    suspend fun deleteTodoById(id: String)
}

private class RoomSyncLocalStore(
    private val noteDao: NoteDao,
    private val noteSearchDao: NoteSearchDao,
    private val folderDao: FolderDao,
    private val todoDao: TodoDao,
    private val syncRecordDao: SyncRecordDao,
    private val snapshotRepository: SnapshotRepository
) : SyncLocalStore {
    override suspend fun getAllRecords(): List<SyncRecordEntity> = syncRecordDao.getAllRecords()
    override suspend fun upsertRecord(record: SyncRecordEntity) = syncRecordDao.upsertRecord(record)
    override suspend fun deleteRecord(entityKey: String) = syncRecordDao.deleteRecord(entityKey)
    override suspend fun commitPendingRecordChanges(
        upserts: List<SyncRecordEntity>,
        deleteKeys: List<String>
    ) = syncRecordDao.commitPendingRecordChanges(upserts, deleteKeys)

    override suspend fun getAllFoldersRaw(): List<FolderEntity> = folderDao.getAllFoldersRaw()
    override suspend fun getAllFolderIds(): List<String> = folderDao.getAllFolderIds()
    override suspend fun insertFolder(folder: FolderEntity) {
        folderDao.insertFolder(folder)
    }
    override suspend fun updateFolder(folder: FolderEntity) = folderDao.updateFolder(folder)
    override suspend fun clearParentIdForChildren(parentId: String) = folderDao.clearParentIdForChildren(parentId)
    override suspend fun deleteFolderById(id: String) {
        val affectedNoteIds = noteDao.getNoteIdsByFolderId(id)
        folderDao.deleteFolderById(id)
        noteSearchDao.deleteByNoteIds(affectedNoteIds)
    }
    override suspend fun updateFolderParentId(id: String, parentId: String?) =
        folderDao.updateFolderParentId(id, parentId)

    override suspend fun getAllNoteSyncMeta(): List<NoteSyncMeta> = noteDao.getAllNoteSyncMeta()
    override suspend fun getNoteById(id: String): NoteEntity? = noteDao.getNoteById(id)
    override suspend fun getNoteIdsByFolderId(folderId: String): List<String> = noteDao.getNoteIdsByFolderId(folderId)
    override suspend fun insertNote(note: NoteEntity) {
        noteDao.insertNote(note)
        val entry = note.toSearchContentEntity()
        noteSearchDao.upsertSearchContent(
            noteId = entry.noteId,
            title = entry.title,
            plainContent = entry.plainContent,
            indexVersion = entry.indexVersion
        )
    }
    override suspend fun updateNote(note: NoteEntity) {
        noteDao.updateNote(note)
        val entry = note.toSearchContentEntity()
        noteSearchDao.upsertSearchContent(
            noteId = entry.noteId,
            title = entry.title,
            plainContent = entry.plainContent,
            indexVersion = entry.indexVersion
        )
    }
    override suspend fun deleteNoteById(id: String) = noteDao.deleteNoteById(id)

    override suspend fun saveNoteSnapshot(noteId: String, content: String) =
        snapshotRepository.saveNewSnapshotForNote(noteId, content)

    override suspend fun getAllTodosRaw(): List<TodoEntity> = todoDao.getAllTodosRaw()
    override suspend fun insertTodo(todo: TodoEntity) = todoDao.insertTodo(todo)
    override suspend fun deleteTodoById(id: String) = todoDao.deleteTodoById(id)
}

class CloudSyncEngine internal constructor(
    private val localStore: SyncLocalStore,
    private val platformSupport: SyncPlatformSupport,
    private val noteContentCache: NoteContentCache = NoteContentCache()
) {
    constructor(
        database: AppDatabase,
        platformSupport: SyncPlatformSupport,
        noteContentCache: NoteContentCache = NoteContentCache()
    ) : this(
        localStore = RoomSyncLocalStore(
            noteDao = database.noteDao(),
            noteSearchDao = database.noteSearchDao(),
            folderDao = database.folderDao(),
            todoDao = database.todoDao(),
            syncRecordDao = database.syncRecordDao(),
            snapshotRepository = SnapshotRepositoryImpl(database.snapshotDao())
        ),
        platformSupport = platformSupport,
        noteContentCache = noteContentCache
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun sync(
        config: CloudSyncConfig,
        transport: CloudSyncTransport,
        deviceId: String,
        activeEditingNoteId: String? = null,
        onStage: (String) -> Unit = {}
    ): Result<SyncReport> = runCatching {
        if (!transport.isSupported) {
            throw UnsupportedOperationException("当前平台暂不支持 ${config.activeProvider.displayName} 同步")
        }
        if (!config.isConfigured) {
            throw IllegalStateException("请先完成 ${config.activeProvider.displayName} 同步配置")
        }

        onStage("正在连接 ${config.activeProvider.displayName}…")
        transport.beginSyncSession(config).getOrThrow()

        try {
            // 1. Fetch remote sync_index.json (single lightweight read)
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

            val session = SyncSession(
                config = config,
                transport = transport,
                deviceId = deviceId,
                activeEditingNoteId = activeEditingNoteId,
                onStage = onStage,
                remoteIndex = remoteIndex,
                remoteIndexExists = remoteIndexExists
            )
            session.run()
        } finally {
            runCatching { transport.endSyncSession(config) }
        }
    }

    private inner class SyncSession(
        val config: CloudSyncConfig,
        val transport: CloudSyncTransport,
        val deviceId: String,
        val activeEditingNoteId: String?,
        val onStage: (String) -> Unit,
        val remoteIndex: SyncIndexPayload,
        val remoteIndexExists: Boolean
    ) {
        val createdRemoteDirs = HashSet<String>().apply {
            // Pre-seed remote directories already known to exist from remoteIndex to avoid redundant MKCOL calls.
            // If any directory was externally deleted, transport PUT auto-recovers on HTTP 404/409.
            if (remoteIndexExists) {
                add("")
                if (remoteIndex.notes.isNotEmpty()) {
                    add(NOTES_DIR)
                }
                if (remoteIndex.mediaManifest.isNotEmpty()) {
                    add(MEDIA_DIR)
                    for (relPath in remoteIndex.mediaManifest.keys) {
                        val mediaSubDir = relPath.substringBeforeLast('/', "")
                        if (mediaSubDir.isNotEmpty()) {
                            add("$MEDIA_DIR/$mediaSubDir")
                        }
                    }
                }
            }
        }

        val nowIso: String = Clock.System.now().toString()
        val nextRemoteFolders = remoteIndex.folders.toMutableMap()
        val nextRemoteFolderTombstones = remoteIndex.folderTombstones.toMutableMap()
        val nextRemoteNotes = remoteIndex.notes.toMutableMap()
        val nextRemoteNoteTombstones = remoteIndex.noteTombstones.toMutableMap()
        val nextMediaManifest = remoteIndex.mediaManifest.toMutableMap()
        val nextRemoteTodos = remoteIndex.todos.toMutableMap()
        val nextRemoteTodoTombstones = remoteIndex.todoTombstones.toMutableMap()

        var remoteIndexDirty: Boolean = !remoteIndexExists
        var pulledAnyLocal: Boolean = false
        var currentRevision: Long = remoteIndex.revision
        var pendingIndexNoteOps: Int = 0
        var pendingIndexMediaBytes: Long = 0L
        var hasFlushedCheckpoint: Boolean = false
        var lastCheckpointedReport: SyncReport? = null
        var consecutiveEmptyMediaProbes: Int = 0

        var pushedNotes: Int = 0
        var pulledNotes: Int = 0
        var deletedRemoteNotes: Int = 0
        var deletedLocalNotes: Int = 0
        var conflictCopiesCreated: Int = 0
        var pushedFolders: Int = 0
        var pulledFolders: Int = 0
        var pushedTodos: Int = 0
        var pulledTodos: Int = 0
        var deletedRemoteTodos: Int = 0
        var deletedLocalTodos: Int = 0
        var uploadedMedia: Int = 0
        var downloadedMedia: Int = 0

        lateinit var allRecords: MutableMap<String, SyncRecordEntity>
        lateinit var validFolderIds: HashSet<String>

        // Deferred sync_records changes for staged remote mutations.
        // Persisted atomically ONLY after transport.commitCheckpoint(...) succeeds so an
        // aborted/failed upload can never advance local baselines ahead of remote state.
        val pendingRecordUpserts = LinkedHashMap<String, SyncRecordEntity>()
        val pendingRecordDeletes = LinkedHashSet<String>()

        private fun stageRecordUpsert(rec: SyncRecordEntity) {
            pendingRecordDeletes.remove(rec.entityKey)
            pendingRecordUpserts[rec.entityKey] = rec
            allRecords[rec.entityKey] = rec
        }

        private fun stageRecordDelete(key: String) {
            pendingRecordUpserts.remove(key)
            pendingRecordDeletes.add(key)
            allRecords.remove(key)
        }

        private suspend fun persistRecordUpsertNow(rec: SyncRecordEntity) {
            pendingRecordDeletes.remove(rec.entityKey)
            pendingRecordUpserts.remove(rec.entityKey)
            localStore.upsertRecord(rec)
            allRecords[rec.entityKey] = rec
        }

        private suspend fun persistRecordDeleteNow(key: String) {
            pendingRecordUpserts.remove(key)
            pendingRecordDeletes.remove(key)
            localStore.deleteRecord(key)
            allRecords.remove(key)
        }

        private suspend fun commitPendingSyncRecords() {
            if (pendingRecordUpserts.isEmpty() && pendingRecordDeletes.isEmpty()) return
            val upserts = pendingRecordUpserts.values.toList()
            val deletes = pendingRecordDeletes.toList()
            localStore.commitPendingRecordChanges(upserts = upserts, deleteKeys = deletes)
            pendingRecordUpserts.clear()
            pendingRecordDeletes.clear()
        }

        fun buildCurrentReport(): SyncReport = SyncReport(
            pushedNotes = pushedNotes,
            pulledNotes = pulledNotes,
            deletedRemoteNotes = deletedRemoteNotes,
            deletedLocalNotes = deletedLocalNotes,
            conflictCopiesCreated = conflictCopiesCreated,
            pushedFolders = pushedFolders,
            pulledFolders = pulledFolders,
            pushedTodos = pushedTodos,
            pulledTodos = pulledTodos,
            deletedRemoteTodos = deletedRemoteTodos,
            deletedLocalTodos = deletedLocalTodos,
            uploadedMedia = uploadedMedia,
            downloadedMedia = downloadedMedia
        )

        suspend fun ensureRemoteDirOnce(relativeDir: String) {
            val key = relativeDir.trim('/')
            if (createdRemoteDirs.contains(key)) return
            transport.ensureDirectory(config, key).getOrThrow()
            createdRemoteDirs.add(key)
        }

        suspend fun flushRemoteIndex(stageMessage: String?, isFinalCommit: Boolean = false) {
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
                mediaManifest = nextMediaManifest,
                todos = nextRemoteTodos,
                todoTombstones = pruneOldTombstones(nextRemoteTodoTombstones)
            )
            val indexBytes = json.encodeToString(nextIndex).encodeToByteArray()
            val reportSummary = buildCurrentReport().toHumanSummary()
            val commitMsg = if (isFinalCommit) {
                "KoriNote sync #$nextRevision: $reportSummary"
            } else {
                "KoriNote checkpoint #$nextRevision: $reportSummary"
            }
            transport.commitCheckpoint(config, INDEX_FILE, indexBytes, commitMsg).getOrThrow()
            commitPendingSyncRecords()
            currentRevision = nextRevision
            remoteIndexDirty = false
            pendingIndexNoteOps = 0
            pendingIndexMediaBytes = 0L
            hasFlushedCheckpoint = true
            lastCheckpointedReport = buildCurrentReport()
        }

        suspend fun maybeFlushCheckpoint(stageMessage: String) {
            if (!remoteIndexDirty) return
            val noteInterval = if (transport.provider == CloudSyncProvider.GITHUB) {
                GITHUB_CHECKPOINT_NOTE_INTERVAL
            } else {
                CHECKPOINT_NOTE_INTERVAL
            }
            val mediaThreshold = if (transport.provider == CloudSyncProvider.GITHUB) {
                GITHUB_CHECKPOINT_MEDIA_BYTES
            } else {
                CHECKPOINT_MEDIA_BYTES
            }
            if (pendingIndexNoteOps >= noteInterval ||
                pendingIndexMediaBytes >= mediaThreshold
            ) {
                flushRemoteIndex(stageMessage, isFinalCommit = false)
            }
        }

        suspend fun run(): SyncReport {
            allRecords = localStore.getAllRecords().associateBy { it.entityKey }.toMutableMap()
            try {
                // Phase A: Bidirectional Folder Merge (must run before Notes)
                syncFolders()

                // Phase B: Bidirectional Note Merge (3-way + zero-loss conflict)
                validFolderIds = localStore.getAllFolderIds().toHashSet()
                syncNotes()

                // Phase C: Bidirectional Todo Merge (3-way + tombstone)
                syncTodos()

                // Phase D: Final commit of sync_index.json (if any changes remain since last checkpoint)
                if (remoteIndexDirty) {
                    flushRemoteIndex("正在提交云端同步索引…", isFinalCommit = true)
                }

                if (pulledAnyLocal || downloadedMedia > 0) {
                    platformSupport.clearThumbnailCache()
                }

                return buildCurrentReport()
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                handleSyncFailure(t)
            }
        }

        private suspend fun handleSyncFailure(t: Throwable): Nothing {
            val httpErr = findCloudSyncHttpException(t)
            val isRateLimited = httpErr?.isRateLimited == true
            val isAuthError = httpErr?.statusCode == 401 || httpErr?.statusCode == 403
            val isRefConflict = httpErr?.statusCode == 409 || httpErr?.statusCode == 422

            // Best-effort final checkpoint for non-rate-limit, non-auth, non-conflict interruptions
            if (remoteIndexDirty && !isRateLimited && !isAuthError && !isRefConflict &&
                (pushedNotes > 0 || deletedRemoteNotes > 0 || uploadedMedia > 0 ||
                    pushedFolders > 0 || pushedTodos > 0 || deletedRemoteTodos > 0)
            ) {
                runCatching { flushRemoteIndex(stageMessage = null, isFinalCommit = false) }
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
                        "触发云端请求频率限制，已保存同步断点（本轮已保存：$savedSummary），稍后将从断点继续同步"
                    isRateLimited && hasAnyPartialWork ->
                        "触发云端请求频率限制（HTTP ${httpErr?.statusCode}），稍后重试时将自动跳过已传媒体并继续"
                    isRateLimited ->
                        httpErr?.message ?: "云端触发请求频率限制，请稍后再试"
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

        private suspend fun syncFolders() {
            onStage("正在同步文件夹…")
            val localFolders = localStore.getAllFoldersRaw().associateBy { it.id }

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
                mergeSingleFolder(
                    folderId = folderId,
                    local = localFolders[folderId]
                )
            }

            // Enforce strict max 2-level folder invariant after multi-device merge
            val mergedFolders = localStore.getAllFoldersRaw()
            val sanitized = sanitizeTwoLevelFolders(mergedFolders)
            sanitized.forEachIndexed { idx, fixed ->
                val original = mergedFolders[idx]
                if (fixed.parentId != original.parentId) {
                    localStore.updateFolderParentId(fixed.id, fixed.parentId)
                    pulledAnyLocal = true
                }
            }
        }

        private suspend fun mergeSingleFolder(
            folderId: String,
            local: FolderEntity?
        ) {
            val key = SyncRecordEntity.folderKey(folderId)
            val base = allRecords[key]
            val baseHash = base?.lastSyncedHash?.takeIf { it.isNotEmpty() }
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
                            stageRecordDelete(key)
                        } else {
                            // Remote modified while local deleted -> keep remote folder
                            pullRemoteFolder(folderId, key, remote, existsLocally = false)
                        }
                    } else {
                        persistRecordDeleteNow(key)
                    }
                }

                // Case A2: Remote tombstone exists (and no active remote folder)
                local != null && remote == null && remoteTombstone != null -> {
                    if (baseHash != null && localHash == baseHash) {
                        // Detach any locally modified child notes so CASCADE never destroys edits
                        val childIds = localStore.getNoteIdsByFolderId(folderId)
                        for (childId in childIds) {
                            val childNote = localStore.getNoteById(childId) ?: continue
                            val childRec = allRecords[SyncRecordEntity.noteKey(childId)]
                            val childHash = computeNoteHash(childNote)
                            val childModifiedLocally = childRec == null || childRec.lastSyncedHash != childHash
                            if (childModifiedLocally) {
                                val detached = childNote.copy(
                                    folderId = null,
                                    updatedAt = nowIso
                                ).withComputedSummary()
                                localStore.updateNote(detached)
                            }
                        }
                        localStore.clearParentIdForChildren(folderId)
                        localStore.deleteFolderById(folderId)
                        noteContentCache.invalidate(childIds)
                        pulledAnyLocal = true
                        persistRecordDeleteNow(key)
                    } else {
                        // Locally created or modified -> revive folder remotely
                        pushLocalFolder(folderId, key, local, localHash!!)
                    }
                }

                // Case A3: Only local folder exists
                local != null && remote == null -> {
                    pushLocalFolder(folderId, key, local, localHash!!)
                }

                // Case A4: Only remote folder exists
                local == null && remote != null -> {
                    pullRemoteFolder(folderId, key, remote, existsLocally = false)
                }

                // Case A5: Both local and remote exist
                local != null && remote != null -> {
                    val hash = localHash!!
                    if (hash == remote.hash) {
                        if (base == null || base.lastSyncedHash != hash || base.isDeletedLocally) {
                            persistRecordUpsertNow(buildFolderRecord(folderId, key, hash, remote.updatedAt))
                        }
                    } else {
                        val localChanged = baseHash == null || hash != baseHash
                        val remoteChanged = baseHash == null || remote.hash != baseHash
                        if (localChanged && !remoteChanged) {
                            pushLocalFolder(folderId, key, local, hash)
                        } else if (!localChanged && remoteChanged) {
                            pullRemoteFolder(folderId, key, remote, existsLocally = true)
                        } else {
                            // Both changed: prefer the newer folder metadata
                            val remoteMs = parseTimestampMs(remote.updatedAt)
                            val localBaseMs = parseTimestampMs(base?.lastSyncedUpdatedAt ?: local.createdAt)
                            if (remoteMs > localBaseMs) {
                                pullRemoteFolder(folderId, key, remote, existsLocally = true)
                            } else {
                                pushLocalFolder(folderId, key, local, hash)
                            }
                        }
                    }
                }
            }
        }

        private fun buildFolderRecord(
            folderId: String,
            key: String,
            hash: String,
            updatedAt: String
        ) = SyncRecordEntity(
            entityKey = key,
            entityType = SyncRecordEntity.TYPE_FOLDER,
            entityId = folderId,
            lastSyncedHash = hash,
            lastSyncedUpdatedAt = updatedAt
        )

        private fun buildNoteRecord(
            noteId: String,
            key: String,
            hash: String,
            updatedAt: String
        ) = SyncRecordEntity(
            entityKey = key,
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityId = noteId,
            lastSyncedHash = hash,
            lastSyncedUpdatedAt = updatedAt
        )

        private fun buildTodoRecord(
            todoId: String,
            key: String,
            hash: String,
            updatedAt: String
        ) = SyncRecordEntity(
            entityKey = key,
            entityType = SyncRecordEntity.TYPE_TODO,
            entityId = todoId,
            lastSyncedHash = hash,
            lastSyncedUpdatedAt = updatedAt,
            isDeletedLocally = false,
            deletedAt = null
        )

        private suspend fun pushLocalFolder(
            folderId: String,
            key: String,
            local: FolderEntity,
            hash: String
        ) {
            nextRemoteFolders[folderId] = SyncFolderPayload(
                folder = local,
                hash = hash,
                updatedAt = nowIso
            )
            nextRemoteFolderTombstones.remove(folderId)
            remoteIndexDirty = true
            pushedFolders++
            stageRecordUpsert(buildFolderRecord(folderId, key, hash, nowIso))
        }

        private suspend fun pullRemoteFolder(
            folderId: String,
            key: String,
            remote: SyncFolderPayload,
            existsLocally: Boolean
        ) {
            if (existsLocally) {
                // Use UPDATE instead of INSERT OR REPLACE so ForeignKey ON DELETE CASCADE
                // on `notes(folder_id)` never deletes local notes inside the updated folder.
                localStore.updateFolder(remote.folder)
            } else {
                localStore.insertFolder(remote.folder)
            }
            pulledFolders++
            pulledAnyLocal = true
            persistRecordUpsertNow(buildFolderRecord(folderId, key, remote.hash, remote.updatedAt))
        }

        private suspend fun uploadNoteAndMedia(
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

        private suspend fun downloadMissingMedia(mediaPaths: List<String>) {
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

        private suspend fun fetchRemoteNotePayload(noteId: String): SyncNotePayload? {
            val bytes = transport.getBytes(config, "$NOTES_DIR/$noteId.json").getOrThrow() ?: return null
            return json.decodeFromString<SyncNotePayload>(bytes.decodeToString())
        }

        private fun sanitizeFolderId(note: NoteEntity): NoteEntity =
            if (note.folderId != null && note.folderId !in validFolderIds) {
                note.copy(folderId = null)
            } else {
                note
            }

        private suspend fun buildConflictCopy(sourceNote: NoteEntity): NoteEntity {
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

        private suspend fun pullRemoteNote(
            noteId: String,
            key: String,
            existingLocal: NoteEntity? = null
        ) {
            val payload = fetchRemoteNotePayload(noteId) ?: return
            val remoteNote = if (payload.note.id == noteId) payload.note else payload.note.copy(id = noteId)
            val sanitized = sanitizeFolderId(remoteNote).withComputedSummary()
            val allMedia = (payload.mediaPaths + extractBackupMediaRelativePaths(listOf(sanitized))).distinct()
            downloadMissingMedia(allMedia)
            val previousLocal = existingLocal ?: localStore.getNoteById(noteId)
            if (previousLocal != null) {
                if (previousLocal.content.isNotEmpty() && previousLocal.content != sanitized.content) {
                    runCatching {
                        localStore.saveNoteSnapshot(noteId, previousLocal.content)
                    }
                }
                // Use UPDATE instead of INSERT OR REPLACE so ForeignKey ON DELETE CASCADE
                // on `snapshots(note_id)` never wipes existing or newly saved snapshots.
                localStore.updateNote(sanitized)
            } else {
                localStore.insertNote(sanitized)
            }
            noteContentCache.invalidate(noteId)
            pulledNotes++
            pulledAnyLocal = true
            val finalHash = computeNoteHash(sanitized)
            persistRecordUpsertNow(buildNoteRecord(noteId, key, finalHash, sanitized.updatedAt))
        }

        private suspend fun pushLocalNote(
            noteId: String,
            key: String,
            local: NoteEntity,
            hash: String,
            preferRemoteMediaCheck: Boolean,
            checkpointStage: String
        ) {
            uploadNoteAndMedia(
                note = local,
                noteHash = hash,
                preferRemoteMediaCheck = preferRemoteMediaCheck,
                checkpointStage = checkpointStage
            )
            pushedNotes++
            stageRecordUpsert(buildNoteRecord(noteId, key, hash, local.updatedAt))
            maybeFlushCheckpoint(checkpointStage)
        }

        private suspend fun syncNotes() {
            onStage("正在比对笔记变更…")
            val localNoteMetas = localStore.getAllNoteSyncMeta().associateBy { it.id }
            val localNoteTombstoneIds = allRecords.values
                .filter { it.entityType == SyncRecordEntity.TYPE_NOTE && it.isDeletedLocally }
                .map { it.entityId }

            val allNoteIds = LinkedHashSet<String>().apply {
                addAll(localNoteMetas.keys)
                addAll(remoteIndex.notes.keys)
                addAll(remoteIndex.noteTombstones.keys)
                addAll(localNoteTombstoneIds)
            }

            var processedNotes = 0
            val totalNotesCount = allNoteIds.size.coerceAtLeast(1)

            for (noteId in allNoteIds) {
                processedNotes++
                mergeSingleNote(
                    noteId = noteId,
                    localMeta = localNoteMetas[noteId],
                    processedNotes = processedNotes,
                    totalNotesCount = totalNotesCount
                )
            }
        }

        private suspend fun mergeSingleNote(
            noteId: String,
            localMeta: NoteSyncMeta?,
            processedNotes: Int,
            totalNotesCount: Int
        ) {
            val key = SyncRecordEntity.noteKey(noteId)
            val base = allRecords[key]
            val baseHash = base?.lastSyncedHash?.takeIf { it.isNotEmpty() }
            val remoteEntry = remoteIndex.notes[noteId]
            val remoteTombstone = remoteIndex.noteTombstones[noteId]

            // Fast-path: skip unchanged notes without loading `content` or hashing.
            if (localMeta != null &&
                remoteEntry != null &&
                remoteTombstone == null &&
                base != null &&
                !base.isDeletedLocally &&
                baseHash != null &&
                localMeta.updatedAt.isNotEmpty() &&
                localMeta.updatedAt == base.lastSyncedUpdatedAt &&
                remoteEntry.hash == baseHash
            ) {
                if (remoteEntry.mediaPaths.isNotEmpty()) {
                    downloadMissingMedia(remoteEntry.mediaPaths)
                }
                return
            }

            val local = if (localMeta != null) localStore.getNoteById(noteId) else null
            val localHash = local?.let { computeNoteHash(it) }
            val localDeleted = local == null && base?.isDeletedLocally == true
            val isBeingEdited = activeEditingNoteId != null && noteId == activeEditingNoteId
            val checkpointStage = "正在保存同步进度 ($processedNotes/$totalNotesCount)…"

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
                            stageRecordDelete(key)
                            maybeFlushCheckpoint(checkpointStage)
                        } else {
                            // Remote was edited while local deleted -> edit wins over delete
                            onStage("正在拉取云端更新 ($processedNotes/$totalNotesCount)…")
                            pullRemoteNote(noteId, key, existingLocal = null)
                        }
                    } else {
                        persistRecordDeleteNow(key)
                    }
                }

                // Case B2: Permanently deleted remotely (tombstone present, no active remote entry)
                local != null && remoteEntry == null && remoteTombstone != null -> {
                    if (baseHash != null && localHash == baseHash) {
                        if (!isBeingEdited) {
                            localStore.deleteNoteById(noteId)
                            noteContentCache.invalidate(noteId)
                            deletedLocalNotes++
                            pulledAnyLocal = true
                            persistRecordDeleteNow(key)
                        }
                    } else {
                        // Locally modified or created -> keep local edit and push to cloud
                        onStage("正在上传笔记 ($processedNotes/$totalNotesCount)…")
                        val hash = localHash!!
                        pushLocalNote(
                            noteId = noteId,
                            key = key,
                            local = local,
                            hash = hash,
                            preferRemoteMediaCheck = baseHash != null && baseHash == hash,
                            checkpointStage = checkpointStage
                        )
                    }
                }

                // Case B3: Only exists locally -> Push
                local != null && remoteEntry == null -> {
                    onStage("正在上传新笔记 ($processedNotes/$totalNotesCount)…")
                    val hash = localHash!!
                    pushLocalNote(
                        noteId = noteId,
                        key = key,
                        local = local,
                        hash = hash,
                        preferRemoteMediaCheck = baseHash != null && baseHash == hash,
                        checkpointStage = checkpointStage
                    )
                }

                // Case B4: Only exists remotely -> Pull
                local == null && remoteEntry != null -> {
                    onStage("正在拉取云端笔记 ($processedNotes/$totalNotesCount)…")
                    pullRemoteNote(noteId, key, existingLocal = null)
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
                            persistRecordUpsertNow(buildNoteRecord(noteId, key, hash, local.updatedAt))
                        }
                    } else {
                        val localChanged = baseHash == null || hash != baseHash
                        val remoteChanged = baseHash == null || remoteEntry.hash != baseHash

                        when {
                            localChanged && !remoteChanged -> {
                                onStage("正在上传更新 ($processedNotes/$totalNotesCount)…")
                                pushLocalNote(
                                    noteId = noteId,
                                    key = key,
                                    local = local,
                                    hash = hash,
                                    preferRemoteMediaCheck = false,
                                    checkpointStage = checkpointStage
                                )
                            }

                            !localChanged && remoteChanged -> {
                                if (!isBeingEdited) {
                                    onStage("正在拉取更新 ($processedNotes/$totalNotesCount)…")
                                    pullRemoteNote(noteId, key, existingLocal = local)
                                }
                            }

                            else -> {
                                // TRUE CONFLICT: both local & remote changed offline
                                if (!isBeingEdited) {
                                    resolveNoteConflict(
                                        noteId = noteId,
                                        key = key,
                                        local = local,
                                        localHash = hash,
                                        checkpointStage = checkpointStage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        private suspend fun resolveNoteConflict(
            noteId: String,
            key: String,
            local: NoteEntity,
            localHash: String,
            checkpointStage: String
        ) {
            onStage("检测到多端编辑冲突，正在保留冲突副本…")
            val remotePayload = fetchRemoteNotePayload(noteId) ?: return
            val normalizedRemote = if (remotePayload.note.id == noteId) {
                remotePayload.note
            } else {
                remotePayload.note.copy(id = noteId)
            }
            val remoteNote = sanitizeFolderId(normalizedRemote)
            val remoteMedia = (remotePayload.mediaPaths + extractBackupMediaRelativePaths(listOf(remoteNote))).distinct()
            downloadMissingMedia(remoteMedia)

            val localMs = parseTimestampMs(local.updatedAt)
            val remoteMs = parseTimestampMs(remoteNote.updatedAt)

            if (localMs >= remoteMs) {
                // Local is newer -> keep local as main, save remote as conflict copy
                val conflictCopy = buildConflictCopy(remoteNote).withComputedSummary()
                val conflictHash = computeNoteHash(conflictCopy)
                localStore.insertNote(conflictCopy)
                noteContentCache.invalidate(conflictCopy.id)
                uploadNoteAndMedia(
                    note = conflictCopy,
                    noteHash = conflictHash,
                    preferRemoteMediaCheck = false,
                    checkpointStage = checkpointStage
                )
                stageRecordUpsert(
                    buildNoteRecord(
                        noteId = conflictCopy.id,
                        key = SyncRecordEntity.noteKey(conflictCopy.id),
                        hash = conflictHash,
                        updatedAt = conflictCopy.updatedAt
                    )
                )

                uploadNoteAndMedia(
                    note = local,
                    noteHash = localHash,
                    preferRemoteMediaCheck = false,
                    checkpointStage = checkpointStage
                )
                stageRecordUpsert(buildNoteRecord(noteId, key, localHash, local.updatedAt))
                pushedNotes++
                conflictCopiesCreated++
                pulledAnyLocal = true
                maybeFlushCheckpoint(checkpointStage)
            } else {
                // Remote is newer -> save local as conflict copy, pull remote as main
                val conflictCopy = buildConflictCopy(local).withComputedSummary()
                val conflictHash = computeNoteHash(conflictCopy)
                localStore.insertNote(conflictCopy)
                noteContentCache.invalidate(conflictCopy.id)
                uploadNoteAndMedia(
                    note = conflictCopy,
                    noteHash = conflictHash,
                    preferRemoteMediaCheck = false,
                    checkpointStage = checkpointStage
                )
                stageRecordUpsert(
                    buildNoteRecord(
                        noteId = conflictCopy.id,
                        key = SyncRecordEntity.noteKey(conflictCopy.id),
                        hash = conflictHash,
                        updatedAt = conflictCopy.updatedAt
                    )
                )

                val preparedRemote = remoteNote.withComputedSummary()
                if (local.content.isNotEmpty() && local.content != preparedRemote.content) {
                    runCatching {
                        localStore.saveNoteSnapshot(noteId, local.content)
                    }
                }
                localStore.updateNote(preparedRemote)
                noteContentCache.invalidate(noteId)
                val remoteFinalHash = computeNoteHash(preparedRemote)
                persistRecordUpsertNow(buildNoteRecord(noteId, key, remoteFinalHash, preparedRemote.updatedAt))
                pulledNotes++
                conflictCopiesCreated++
                pulledAnyLocal = true
                maybeFlushCheckpoint(checkpointStage)
            }
        }

        private suspend fun syncTodos() {
            onStage("正在同步待办事项…")
            val localTodos = localStore.getAllTodosRaw().associateBy { it.id }

            val localTodoTombstoneIds = allRecords.values
                .filter { it.entityType == SyncRecordEntity.TYPE_TODO && it.isDeletedLocally }
                .map { it.entityId }

            val allTodoIds = LinkedHashSet<String>().apply {
                addAll(localTodos.keys)
                addAll(remoteIndex.todos.keys)
                addAll(remoteIndex.todoTombstones.keys)
                addAll(localTodoTombstoneIds)
            }

            for (todoId in allTodoIds) {
                mergeSingleTodo(
                    todoId = todoId,
                    local = localTodos[todoId]
                )
            }
        }

        private suspend fun mergeSingleTodo(
            todoId: String,
            local: TodoEntity?
        ) {
            val key = SyncRecordEntity.todoKey(todoId)
            val base = allRecords[key]
            val baseHash = base?.lastSyncedHash?.takeIf { it.isNotEmpty() }
            val localHash = local?.let { computeTodoHash(it) }
            val localDeleted = local == null && base?.isDeletedLocally == true
            val remote = remoteIndex.todos[todoId]
            val remoteTombstone = remoteIndex.todoTombstones[todoId]

            when {
                // Case T1: Deleted locally
                localDeleted -> {
                    if (remote != null) {
                        if (baseHash != null && remote.hash == baseHash) {
                            nextRemoteTodos.remove(todoId)
                            nextRemoteTodoTombstones[todoId] = base.deletedAt ?: nowIso
                            remoteIndexDirty = true
                            deletedRemoteTodos++
                            stageRecordDelete(key)
                        } else {
                            // Remote modified while local deleted -> keep remote todo
                            pullRemoteTodo(todoId, key, remote)
                        }
                    } else {
                        persistRecordDeleteNow(key)
                    }
                }

                // Case T2: Remote tombstone exists (and no active remote todo)
                local != null && remote == null && remoteTombstone != null -> {
                    if (baseHash != null && localHash == baseHash) {
                        localStore.deleteTodoById(todoId)
                        deletedLocalTodos++
                        pulledAnyLocal = true
                        persistRecordDeleteNow(key)
                    } else {
                        // Locally created or modified -> revive todo remotely
                        pushLocalTodo(todoId, key, local, localHash!!)
                    }
                }

                // Case T3: Only local todo exists
                local != null && remote == null -> {
                    pushLocalTodo(todoId, key, local, localHash!!)
                }

                // Case T4: Only remote todo exists
                local == null && remote != null -> {
                    pullRemoteTodo(todoId, key, remote)
                }

                // Case T5: Both local and remote exist
                local != null && remote != null -> {
                    val hash = localHash!!
                    if (hash == remote.hash) {
                        if (base == null || base.lastSyncedHash != hash || base.isDeletedLocally) {
                            persistRecordUpsertNow(buildTodoRecord(todoId, key, hash, remote.updatedAt))
                        }
                    } else {
                        val localChanged = baseHash == null || hash != baseHash
                        val remoteChanged = baseHash == null || remote.hash != baseHash
                        if (localChanged && !remoteChanged) {
                            pushLocalTodo(todoId, key, local, hash)
                        } else if (!localChanged && remoteChanged) {
                            pullRemoteTodo(todoId, key, remote)
                        } else {
                            // Both changed: prefer the newer updatedAt timestamp
                            val remoteMs = parseTimestampMs(remote.todo.updatedAt.ifBlank { remote.updatedAt })
                            val localMs = parseTimestampMs(local.updatedAt)
                            if (remoteMs > localMs) {
                                pullRemoteTodo(todoId, key, remote)
                            } else {
                                pushLocalTodo(todoId, key, local, hash)
                            }
                        }
                    }
                }
            }
        }

        private suspend fun pushLocalTodo(
            todoId: String,
            key: String,
            local: TodoEntity,
            hash: String
        ) {
            val timestamp = local.updatedAt.ifBlank { nowIso }
            nextRemoteTodos[todoId] = SyncTodoPayload(
                todo = local,
                hash = hash,
                updatedAt = timestamp
            )
            nextRemoteTodoTombstones.remove(todoId)
            remoteIndexDirty = true
            pushedTodos++
            stageRecordUpsert(buildTodoRecord(todoId, key, hash, timestamp))
        }

        private suspend fun pullRemoteTodo(
            todoId: String,
            key: String,
            remote: SyncTodoPayload
        ) {
            localStore.insertTodo(remote.todo)
            pulledTodos++
            pulledAnyLocal = true
            persistRecordUpsertNow(buildTodoRecord(todoId, key, remote.hash, remote.updatedAt))
        }
    }

    private fun findCloudSyncHttpException(t: Throwable): CloudSyncHttpException? {
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 8) {
            if (cur is CloudSyncHttpException) return cur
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
            // Only append parentId when non-empty to keep hash 100% backward-compatible for top-level folders
            if (!folder.parentId.isNullOrEmpty()) {
                append('\u0000').append(folder.parentId)
            }
            // Only append excludeFromAll marker when true so existing folders keep identical hashes
            if (folder.excludeFromAll) {
                append('\u0000').append("excludeFromAll:true")
            }
        }
        return platformSupport.sha256Hex(canonical.encodeToByteArray())
    }

    private fun computeTodoHash(todo: TodoEntity): String {
        val canonical = buildString {
            append(todo.id).append('\u0000')
            append(todo.title).append('\u0000')
            append(todo.note).append('\u0000')
            append(todo.isCompleted).append('\u0000')
            append(todo.isPinned).append('\u0000')
            append(todo.dueDate ?: "").append('\u0000')
            append(todo.subtasksJson).append('\u0000')
            append(todo.sortOrder).append('\u0000')
            append(todo.createdAt).append('\u0000')
            append(todo.completedAt ?: "")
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
        internal const val INDEX_FILE = "sync_index.json"
        internal const val NOTES_DIR = "notes"
        internal const val MEDIA_DIR = "media"
        private const val TOMBSTONE_RETENTION_MS = 90L * 24L * 60L * 60L * 1000L
        private const val CHECKPOINT_NOTE_INTERVAL = 10
        private const val CHECKPOINT_MEDIA_BYTES = 5L * 1024L * 1024L
        private const val GITHUB_CHECKPOINT_NOTE_INTERVAL = 20
        private const val GITHUB_CHECKPOINT_MEDIA_BYTES = 12L * 1024L * 1024L
        private const val MAX_EMPTY_MEDIA_PROBES = 3
    }
}
