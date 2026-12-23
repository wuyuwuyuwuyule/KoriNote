package org.yangdai.kori.data.sync

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSyncMeta
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.TodoEntity
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CloudSyncEngineTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val githubConfig = CloudSyncConfig(
        activeProvider = CloudSyncProvider.GITHUB,
        enabled = true,
        gitHub = GitHubSyncConfig(
            repository = "alice/korinote-sync",
            branch = "main",
            remoteDir = "KoriNote",
            token = "ghp_test_token"
        )
    )

    @Test
    fun failedCommitDoesNotAdvanceSyncRecordAndNextSyncPushesLocalEditInsteadOfRollingBack() = runBlocking {
        val localStore = InMemorySyncLocalStore()
        val transport = AtomicGitHubLikeTransport()
        val engine = CloudSyncEngine(localStore, FakeSyncPlatformSupport())

        // 1. Seed initial synced note v1
        val noteV1 = NoteEntity(
            id = "n1",
            title = "Daily Note",
            content = "<p>Version 1</p>",
            createdAt = "2026-12-20T08:00:00Z",
            updatedAt = "2026-12-20T08:00:00Z",
            noteType = NoteType.RICH_TEXT
        )
        localStore.notes[noteV1.id] = noteV1
        val initialSync = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(initialSync.isSuccess)
        assertEquals(1, initialSync.getOrThrow().pushedNotes)
        val v1Baseline = localStore.records[SyncRecordEntity.noteKey("n1")]?.lastSyncedHash
        assertNotNull(v1Baseline)

        // 2. Edit note locally to v2 and simulate commitCheckpoint failure (e.g. HTTP 422 / network drop)
        val noteV2 = noteV1.copy(
            content = "<p>Version 2 local edit</p>",
            updatedAt = "2026-12-22T10:00:00Z"
        )
        localStore.notes[noteV2.id] = noteV2
        transport.failNextCommitWith = CloudSyncHttpException(422, "远端分支有新提交")

        val failedSync = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(failedSync.isFailure)

        // Remote must still hold v1, AND local sync_records baseline MUST remain at v1 (not poisoned to v2)
        val remotePayloadAfterFail = transport.readCommittedNote("n1", json)
        assertEquals("<p>Version 1</p>", remotePayloadAfterFail?.note?.content)
        assertEquals(
            v1Baseline,
            localStore.records[SyncRecordEntity.noteKey("n1")]?.lastSyncedHash
        )

        // 3. Next sync succeeds: must push v2 instead of rolling back local note to v1
        val retrySync = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(retrySync.isSuccess)
        val retryReport = retrySync.getOrThrow()
        assertEquals(1, retryReport.pushedNotes)
        assertEquals(0, retryReport.pulledNotes)
        assertEquals("<p>Version 2 local edit</p>", localStore.notes["n1"]?.content)
        assertEquals("<p>Version 2 local edit</p>", transport.readCommittedNote("n1", json)?.note?.content)
    }

    @Test
    fun failedCommitOfLocalDeletionPreservesLocalTombstoneForRetry() = runBlocking {
        val localStore = InMemorySyncLocalStore()
        val transport = AtomicGitHubLikeTransport()
        val engine = CloudSyncEngine(localStore, FakeSyncPlatformSupport())

        val noteV1 = NoteEntity(
            id = "n-del",
            title = "To Delete",
            content = "<p>Body</p>",
            createdAt = "2026-12-20T08:00:00Z",
            updatedAt = "2026-12-20T08:00:00Z"
        )
        localStore.notes[noteV1.id] = noteV1
        assertTrue(engine.sync(githubConfig, transport, deviceId = "phone-1").isSuccess)

        // Permanently delete locally (sets local tombstone in sync_records)
        localStore.notes.remove("n-del")
        val key = SyncRecordEntity.noteKey("n-del")
        val existingRec = localStore.records[key]!!
        localStore.records[key] = existingRec.copy(
            isDeletedLocally = true,
            deletedAt = "2026-12-22T12:00:00Z"
        )

        // Fail commit -> local tombstone must NOT be deleted prematurely
        transport.failNextCommitWith = CloudSyncHttpException(429, "Rate limited")
        assertTrue(engine.sync(githubConfig, transport, deviceId = "phone-1").isFailure)
        assertTrue(localStore.records[key]?.isDeletedLocally == true)

        // Retry succeeds -> note deleted remotely, not resurrected locally, and tombstone cleaned up
        val retry = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(retry.isSuccess)
        assertEquals(1, retry.getOrThrow().deletedRemoteNotes)
        assertEquals(0, retry.getOrThrow().pulledNotes)
        assertNull(localStore.notes["n-del"])
        assertNull(localStore.records[key])
        assertNull(transport.readCommittedNote("n-del", json))
    }

    @Test
    fun pullRemoteOverwriteSavesPreOverwriteSnapshotAndUsesUpdateWithoutCascade() = runBlocking {
        val localStore = InMemorySyncLocalStore()
        val transport = AtomicGitHubLikeTransport()
        val engine = CloudSyncEngine(localStore, FakeSyncPlatformSupport())

        val noteV1 = NoteEntity(
            id = "n-snap",
            title = "Shared Note",
            content = "<p>Local original content</p>",
            createdAt = "2026-12-20T08:00:00Z",
            updatedAt = "2026-12-20T08:00:00Z"
        )
        localStore.notes[noteV1.id] = noteV1
        assertTrue(engine.sync(githubConfig, transport, deviceId = "phone-1").isSuccess)

        // Simulate another device pushing v2 to remote
        val otherLocalStore = InMemorySyncLocalStore()
        val otherEngine = CloudSyncEngine(otherLocalStore, FakeSyncPlatformSupport())
        assertTrue(otherEngine.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)
        otherLocalStore.notes["n-snap"] = otherLocalStore.notes["n-snap"]!!.copy(
            content = "<p>Remote updated content</p>",
            updatedAt = "2026-12-22T15:00:00Z"
        )
        assertTrue(otherEngine.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)

        // Phone pulls remote update
        localStore.insertNoteCalls.clear()
        localStore.updateNoteCalls.clear()
        val pullResult = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(pullResult.isSuccess)
        assertEquals(1, pullResult.getOrThrow().pulledNotes)
        assertEquals("<p>Remote updated content</p>", localStore.notes["n-snap"]?.content)

        // Snapshot of previous local content was saved and UPDATE (not INSERT OR REPLACE) was used
        assertEquals(listOf("<p>Local original content</p>"), localStore.savedSnapshots["n-snap"]?.toList())
        assertTrue("n-snap" in localStore.updateNoteCalls)
        assertTrue("n-snap" !in localStore.insertNoteCalls)
    }

    @Test
    fun pullRemoteFolderUpdateUsesUpdateInsteadOfInsertToAvoidCascadeDeletingNotes() = runBlocking {
        val localStore = InMemorySyncLocalStore()
        val transport = AtomicGitHubLikeTransport()
        val engine = CloudSyncEngine(localStore, FakeSyncPlatformSupport())

        val folder = FolderEntity(
            id = "f1",
            name = "Work",
            createdAt = "2026-12-20T08:00:00Z"
        )
        val note = NoteEntity(
            id = "n-in-f1",
            title = "Work Note",
            content = "<p>Important</p>",
            folderId = "f1",
            createdAt = "2026-12-20T08:00:00Z",
            updatedAt = "2026-12-20T08:00:00Z"
        )
        localStore.folders[folder.id] = folder
        localStore.notes[note.id] = note
        assertTrue(engine.sync(githubConfig, transport, deviceId = "phone-1").isSuccess)

        // Another device renames folder f1
        val otherLocalStore = InMemorySyncLocalStore()
        val otherEngine = CloudSyncEngine(otherLocalStore, FakeSyncPlatformSupport())
        assertTrue(otherEngine.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)
        otherLocalStore.folders["f1"] = otherLocalStore.folders["f1"]!!.copy(name = "Work Renamed")
        assertTrue(otherEngine.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)

        // Phone pulls folder update
        localStore.insertFolderCalls.clear()
        localStore.updateFolderCalls.clear()
        val pullResult = engine.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(pullResult.isSuccess)
        assertEquals("Work Renamed", localStore.folders["f1"]?.name)
        assertTrue("f1" in localStore.updateFolderCalls)
        assertTrue("f1" !in localStore.insertFolderCalls)
        assertEquals("<p>Important</p>", localStore.notes["n-in-f1"]?.content)
    }

    @Test
    fun folderExcludeFromAllSyncsAcrossDevicesAndPreservesHashCompatibility() = runBlocking {
        val device1Store = InMemorySyncLocalStore()
        val transport = AtomicGitHubLikeTransport()
        val engine1 = CloudSyncEngine(device1Store, FakeSyncPlatformSupport())

        val folder = FolderEntity(
            id = "ai-root",
            name = "AI 资料",
            createdAt = "2026-12-23T00:00:00Z",
            excludeFromAll = false
        )
        device1Store.folders[folder.id] = folder
        assertTrue(engine1.sync(githubConfig, transport, deviceId = "phone-1").isSuccess)

        val device2Store = InMemorySyncLocalStore()
        val engine2 = CloudSyncEngine(device2Store, FakeSyncPlatformSupport())
        assertTrue(engine2.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)
        assertEquals(false, device2Store.folders["ai-root"]?.excludeFromAll)

        // Toggle excludeFromAll = true on device 2 and sync
        device2Store.folders["ai-root"] = device2Store.folders["ai-root"]!!.copy(excludeFromAll = true)
        assertTrue(engine2.sync(githubConfig, transport, deviceId = "desktop-2").isSuccess)

        // Device 1 pulls the updated excludeFromAll = true flag
        val pullResult = engine1.sync(githubConfig, transport, deviceId = "phone-1")
        assertTrue(pullResult.isSuccess)
        assertEquals(true, device1Store.folders["ai-root"]?.excludeFromAll)
    }

    private class FakeSyncPlatformSupport : SyncPlatformSupport {
        override fun isNetworkConnected(): Boolean = true
        override fun isWifiConnected(): Boolean = true
        override fun encryptSecret(plain: String): String = plain
        override fun decryptSecret(cipher: String): String = cipher
        override fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        override fun localMediaSize(relativePath: String): Long? = null
        override fun copyLocalMedia(sourceRelativePath: String, targetRelativePath: String): Boolean = false
        override fun deleteLocalMediaIfExists(relativePath: String) = Unit
        override fun clearThumbnailCache() = Unit
    }

    private class InMemorySyncLocalStore : SyncLocalStore {
        val records = LinkedHashMap<String, SyncRecordEntity>()
        val folders = LinkedHashMap<String, FolderEntity>()
        val notes = LinkedHashMap<String, NoteEntity>()
        val todos = LinkedHashMap<String, TodoEntity>()
        val savedSnapshots = LinkedHashMap<String, MutableList<String>>()
        val insertNoteCalls = mutableListOf<String>()
        val updateNoteCalls = mutableListOf<String>()
        val insertFolderCalls = mutableListOf<String>()
        val updateFolderCalls = mutableListOf<String>()

        override suspend fun getAllRecords(): List<SyncRecordEntity> = records.values.toList()
        override suspend fun upsertRecord(record: SyncRecordEntity) {
            records[record.entityKey] = record
        }
        override suspend fun deleteRecord(entityKey: String) {
            records.remove(entityKey)
        }
        override suspend fun commitPendingRecordChanges(
            upserts: List<SyncRecordEntity>,
            deleteKeys: List<String>
        ) {
            deleteKeys.forEach { records.remove(it) }
            upserts.forEach { records[it.entityKey] = it }
        }

        override suspend fun getAllFoldersRaw(): List<FolderEntity> = folders.values.toList()
        override suspend fun getAllFolderIds(): List<String> = folders.keys.toList()
        override suspend fun insertFolder(folder: FolderEntity) {
            insertFolderCalls.add(folder.id)
            folders[folder.id] = folder
        }
        override suspend fun updateFolder(folder: FolderEntity) {
            updateFolderCalls.add(folder.id)
            folders[folder.id] = folder
        }
        override suspend fun clearParentIdForChildren(parentId: String) {
            folders.replaceAll { _, f -> if (f.parentId == parentId) f.copy(parentId = null) else f }
        }
        override suspend fun deleteFolderById(id: String) {
            folders.remove(id)
        }
        override suspend fun updateFolderParentId(id: String, parentId: String?) {
            folders[id]?.let { folders[id] = it.copy(parentId = parentId) }
        }

        override suspend fun getAllNoteSyncMeta(): List<NoteSyncMeta> = notes.values.map {
            NoteSyncMeta(
                id = it.id,
                updatedAt = it.updatedAt,
                isDeleted = it.isDeleted,
                isTemplate = it.isTemplate,
                folderId = it.folderId
            )
        }
        override suspend fun getNoteById(id: String): NoteEntity? = notes[id]
        override suspend fun getNoteIdsByFolderId(folderId: String): List<String> =
            notes.values.filter { it.folderId == folderId }.map { it.id }
        override suspend fun insertNote(note: NoteEntity) {
            insertNoteCalls.add(note.id)
            notes[note.id] = note
        }
        override suspend fun updateNote(note: NoteEntity) {
            updateNoteCalls.add(note.id)
            notes[note.id] = note
        }
        override suspend fun deleteNoteById(id: String) {
            notes.remove(id)
        }

        override suspend fun saveNoteSnapshot(noteId: String, content: String) {
            val list = savedSnapshots.getOrPut(noteId) { mutableListOf() }
            if (list.lastOrNull() != content) {
                list.add(content)
            }
        }

        override suspend fun getAllTodosRaw(): List<TodoEntity> = todos.values.toList()
        override suspend fun insertTodo(todo: TodoEntity) {
            todos[todo.id] = todo
        }
        override suspend fun deleteTodoById(id: String) {
            todos.remove(id)
        }
    }

    /**
     * Simulates GitHub Git Data API atomic semantics:
     * `putBytes` and `deleteRemote` stage pending changes in memory;
     * they only become visible in `committedFiles` if `commitCheckpoint` succeeds.
     */
    private class AtomicGitHubLikeTransport : CloudSyncTransport {
        override val provider: CloudSyncProvider = CloudSyncProvider.GITHUB
        override val isSupported: Boolean = true

        private val committedFiles = LinkedHashMap<String, ByteArray>()
        private val stagedUpdates = LinkedHashMap<String, ByteArray?>()
        var failNextCommitWith: Throwable? = null

        fun readCommittedNote(noteId: String, json: Json): SyncNotePayload? {
            val bytes = committedFiles["${CloudSyncEngine.NOTES_DIR}/$noteId.json"] ?: return null
            return json.decodeFromString<SyncNotePayload>(bytes.decodeToString())
        }

        override suspend fun beginSyncSession(config: CloudSyncConfig): Result<Unit> {
            stagedUpdates.clear()
            return Result.success(Unit)
        }

        override suspend fun endSyncSession(config: CloudSyncConfig) {
            stagedUpdates.clear()
        }

        override suspend fun testConnection(config: CloudSyncConfig): Result<String> =
            Result.success("OK")

        override suspend fun ensureDirectory(config: CloudSyncConfig, relativeDir: String): Result<Unit> =
            Result.success(Unit)

        override suspend fun getBytes(config: CloudSyncConfig, relativePath: String): Result<ByteArray?> =
            Result.success(committedFiles[relativePath])

        override suspend fun putBytes(
            config: CloudSyncConfig,
            relativePath: String,
            bytes: ByteArray,
            contentType: String
        ): Result<Unit> {
            stagedUpdates[relativePath] = bytes
            return Result.success(Unit)
        }

        override suspend fun uploadLocalMedia(
            config: CloudSyncConfig,
            remoteRelativePath: String,
            localMediaRelativePath: String
        ): Result<Unit> = Result.success(Unit)

        override suspend fun downloadToLocalMedia(
            config: CloudSyncConfig,
            remoteRelativePath: String,
            localMediaRelativePath: String
        ): Result<Boolean> = Result.success(false)

        override suspend fun deleteRemote(config: CloudSyncConfig, relativePath: String): Result<Unit> {
            stagedUpdates[relativePath] = null
            return Result.success(Unit)
        }

        override suspend fun commitCheckpoint(
            config: CloudSyncConfig,
            indexRelativePath: String,
            indexBytes: ByteArray,
            commitMessage: String
        ): Result<Unit> {
            failNextCommitWith?.let { err ->
                failNextCommitWith = null
                return Result.failure(err)
            }
            stagedUpdates[indexRelativePath] = indexBytes
            for ((path, data) in stagedUpdates) {
                if (data != null) {
                    committedFiles[path] = data
                } else {
                    committedFiles.remove(path)
                }
            }
            stagedUpdates.clear()
            return Result.success(Unit)
        }
    }
}
