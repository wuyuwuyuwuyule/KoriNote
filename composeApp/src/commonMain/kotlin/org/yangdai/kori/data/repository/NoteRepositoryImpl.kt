package org.yangdai.kori.data.repository

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.yangdai.kori.data.cache.NoteContentCache
import org.yangdai.kori.data.local.dao.NoteDao
import org.yangdai.kori.data.local.dao.NoteSearchDao
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.entity.NOTE_SEARCH_INDEX_VERSION
import org.yangdai.kori.data.local.entity.NOTE_SUMMARY_VERSION
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSearchHit
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.toSearchContentEntity
import org.yangdai.kori.data.local.entity.withComputedSummary
import org.yangdai.kori.data.local.search.buildHybridSearchQuery
import org.yangdai.kori.data.local.search.buildLegacyFallbackSearchQuery
import org.yangdai.kori.data.local.search.normalizeSnippetForCard
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.domain.sort.NoteSortType
import kotlin.time.Clock
import kotlin.uuid.Uuid

class NoteRepositoryImpl(
    private val dao: NoteDao,
    private val noteSearchDao: NoteSearchDao,
    private val syncRecordDao: SyncRecordDao,
    private val syncChangeNotifier: SyncChangeNotifier,
    private val noteContentCache: NoteContentCache = NoteContentCache()
) : NoteRepository {
    private val searchIndexReady = MutableStateFlow(false)

    override suspend fun insertNote(note: NoteEntity): Long {
        val (prepared, searchEntry) = withContext(Dispatchers.Default) {
            val summaryNote = note.withComputedSummary()
            summaryNote to summaryNote.toSearchContentEntity()
        }
        val result = dao.insertNote(prepared)
        noteSearchDao.upsertSearchContent(
            noteId = searchEntry.noteId,
            title = searchEntry.title,
            plainContent = searchEntry.plainContent,
            indexVersion = searchEntry.indexVersion
        )
        if (prepared.isDeleted) {
            noteContentCache.invalidate(prepared.id)
        } else {
            noteContentCache.put(prepared)
        }
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.noteKey(prepared.id))
        syncChangeNotifier.onLocalDataMutated()
        return result
    }

    override suspend fun insertNotes(notes: List<NoteEntity>) {
        if (notes.isEmpty()) return
        val (prepared, searchEntries) = withContext(Dispatchers.Default) {
            val preparedList = notes.map { it.withComputedSummary() }
            preparedList to preparedList.map { it.toSearchContentEntity() }
        }
        dao.insertNotes(prepared)
        noteSearchDao.upsertSearchContents(searchEntries)
        noteContentCache.invalidate(prepared.map { it.id })
        syncRecordDao.clearLocalTombstonesIfPresent(prepared.map { SyncRecordEntity.noteKey(it.id) })
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun updateNote(note: NoteEntity) {
        val (prepared, searchEntry) = withContext(Dispatchers.Default) {
            val summaryNote = note.withComputedSummary()
            summaryNote to summaryNote.toSearchContentEntity()
        }
        dao.updateNote(prepared)
        noteSearchDao.upsertSearchContent(
            noteId = searchEntry.noteId,
            title = searchEntry.title,
            plainContent = searchEntry.plainContent,
            indexVersion = searchEntry.indexVersion
        )
        if (prepared.isDeleted) {
            noteContentCache.invalidate(prepared.id)
        } else {
            noteContentCache.put(prepared)
        }
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.noteKey(prepared.id))
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteNote(note: NoteEntity) {
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityIds = listOf(note.id),
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteNote(note)
        noteContentCache.invalidate(note.id)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteNoteById(id: String) {
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityIds = listOf(id),
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteNoteById(id)
        noteContentCache.invalidate(id)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteNoteByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityIds = ids,
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteNotesByIds(ids)
        noteContentCache.invalidate(ids)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteAllNotes() {
        // Local database reset: clear local sync baselines instead of propagating destructive tombstones to cloud
        dao.deleteAllNotes()
        noteSearchDao.deleteAll()
        noteContentCache.invalidateAll()
        syncRecordDao.deleteAllRecords()
    }

    override suspend fun emptyTrash() {
        val trashIds = dao.getTrashNoteIds()
        if (trashIds.isNotEmpty()) {
            syncRecordDao.markDeletedLocallyIfSynced(
                entityType = SyncRecordEntity.TYPE_NOTE,
                entityIds = trashIds,
                deletedAt = Clock.System.now().toString()
            )
        }
        dao.emptyTrash()
        if (trashIds.isNotEmpty()) {
            noteContentCache.invalidate(trashIds)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun restoreAllFromTrash() {
        val trashIds = dao.getTrashNoteIds()
        if (trashIds.isEmpty()) return
        val updated = dao.restoreAllFromTrash(Clock.System.now().toString())
        if (updated > 0) {
            noteContentCache.invalidate(trashIds)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun setNotesPinned(ids: List<String>, pinned: Boolean) {
        if (ids.isEmpty()) return
        val updated = dao.setNotesPinnedBatch(ids, pinned, Clock.System.now().toString())
        if (updated > 0) {
            noteContentCache.invalidate(ids)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun moveNotesToFolder(ids: List<String>, folderId: String?) {
        if (ids.isEmpty()) return
        val updated = dao.moveNotesToFolderBatch(ids, folderId, Clock.System.now().toString())
        if (updated > 0) {
            noteContentCache.invalidate(ids)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun moveNotesToTrash(ids: List<String>) {
        if (ids.isEmpty()) return
        val updated = dao.moveNotesToTrashBatch(ids, Clock.System.now().toString())
        if (updated > 0) {
            noteContentCache.invalidate(ids)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun restoreNotesFromTrash(ids: List<String>) {
        if (ids.isEmpty()) return
        val updated = dao.restoreNotesFromTrashBatch(ids, Clock.System.now().toString())
        if (updated > 0) {
            noteContentCache.invalidate(ids)
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun duplicateNotes(ids: List<String>) {
        if (ids.isEmpty()) return
        val originals = dao.getNotesByIdsBatch(ids)
        if (originals.isEmpty()) return
        val (duplicates, searchEntries) = withContext(Dispatchers.Default) {
            val duplicateList = originals.map { original ->
                val now = Clock.System.now().toString()
                original.copy(
                    id = Uuid.random().toString(),
                    title = original.title + " (\uD83D\uDCD1)",
                    createdAt = now,
                    updatedAt = now
                ).withComputedSummary()
            }
            duplicateList to duplicateList.map { it.toSearchContentEntity() }
        }
        dao.insertNotes(duplicates)
        noteSearchDao.upsertSearchContents(searchEntries)
        syncChangeNotifier.onLocalDataMutated()
    }

    override fun getTrashNotesCount(): Flow<Int> = dao.getTrashNotesCount()
    override fun getTrashNotesTotalBytes(): Flow<Long> = dao.getTrashNotesTotalBytes()
    override fun getActiveNotesCount(): Flow<Int> = dao.getActiveNotesCount()
    override fun getVisibleActiveNotesCount(): Flow<Int> = dao.getVisibleActiveNotesCount()
    override fun getUncategorizedNotesCount(): Flow<Int> = dao.getUncategorizedNotesCount()
    override fun getTemplatesCount(): Flow<Int> = dao.getTemplatesCount()

    override suspend fun getNoteById(id: String): NoteEntity? {
        return noteContentCache.getOrLoad(id) { dao.getNoteById(it) }
    }

    override fun getCachedNote(id: String): NoteEntity? = noteContentCache.getIfPresent(id)

    override fun prefetchNote(id: String): Deferred<NoteEntity?> =
        noteContentCache.prefetch(id) { dao.getNoteById(it) }

    override suspend fun backfillMissingSummaries() {
        val seenIds = HashSet<String>()
        while (true) {
            val batch = dao.getNotesNeedingSummaryBackfill(
                targetVersion = NOTE_SUMMARY_VERSION,
                limit = SUMMARY_BACKFILL_BATCH_SIZE
            )
            if (batch.isEmpty()) break
            val pending = batch.filter { seenIds.add(it.id) }
            if (pending.isEmpty()) break
            val computed = withContext(Dispatchers.Default) {
                pending.map { it.withComputedSummary() }
            }
            dao.updateNoteSummariesBatch(computed)
        }
    }

    override suspend fun backfillMissingSearchIndex() {
        val pendingCount = noteSearchDao.countNotesNeedingSearchIndex(NOTE_SEARCH_INDEX_VERSION)
        if (pendingCount == 0) {
            searchIndexReady.value = true
            return
        }
        val seenIds = HashSet<String>()
        while (true) {
            val batch = noteSearchDao.getNotesNeedingSearchIndex(
                targetVersion = NOTE_SEARCH_INDEX_VERSION,
                limit = SUMMARY_BACKFILL_BATCH_SIZE
            )
            if (batch.isEmpty()) break
            val pending = batch.filter { seenIds.add(it.id) }
            if (pending.isEmpty()) break
            val entries = withContext(Dispatchers.Default) {
                pending.map { it.toSearchContentEntity() }
            }
            noteSearchDao.upsertSearchContents(entries)
        }
        searchIndexReady.value = true
    }

    override suspend fun getAllActiveNotesRaw(): List<NoteEntity> = dao.getAllActiveNotesRaw()

    override fun getRecentNoteSummaries(limit: Int): Flow<List<NoteSummary>> =
        dao.getRecentNoteSummaries(limit)

    override fun getVisibleRecentNoteSummaries(limit: Int): Flow<List<NoteSummary>> =
        dao.getVisibleRecentNoteSummaries(limit)

    override fun getTrashNoteSummaries(sortType: NoteSortType): Flow<List<NoteSummary>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getTrashNoteSummariesOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getTrashNoteSummariesOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getTrashNoteSummariesOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getTrashNoteSummariesOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getTrashNoteSummariesOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getTrashNoteSummariesOrderByUpdatedDesc()
    }

    override fun getAllNoteSummaries(sortType: NoteSortType): Flow<List<NoteSummary>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getAllNoteSummariesOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getAllNoteSummariesOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getAllNoteSummariesOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getAllNoteSummariesOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getAllNoteSummariesOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getAllNoteSummariesOrderByUpdatedDesc()
    }

    override fun searchNoteSummariesByKeyword(
        keyword: String,
        sortType: NoteSortType
    ): Flow<List<NoteSummary>> = searchNoteHitsByKeyword(keyword, sortType).map { hits ->
        hits.map { it.summary }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun searchNoteHitsByKeyword(
        keyword: String,
        sortType: NoteSortType
    ): Flow<List<NoteSearchHit>> {
        val hybridQuery = buildHybridSearchQuery(keyword, sortType) ?: return flowOf(emptyList())
        return searchIndexReady.flatMapLatest { ready ->
            val rawQuery = if (ready) {
                hybridQuery
            } else {
                buildLegacyFallbackSearchQuery(keyword, sortType) ?: return@flatMapLatest flowOf(emptyList())
            }
            noteSearchDao.searchRaw(rawQuery).map { rows ->
                rows.map { row ->
                    NoteSearchHit(
                        summary = row.toNoteSummary(),
                        matchedSnippet = normalizeSnippetForCard(row.matchedSnippet)
                    )
                }
            }
        }
    }

    override fun getNotesInTrash(sortType: NoteSortType): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getNotesInTrashOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getNotesInTrashOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getNotesInTrashOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getNotesInTrashOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getNotesInTrashOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getNotesInTrashOrderByUpdatedDesc()
    }

    override fun getAllNotes(sortType: NoteSortType): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getAllNotesOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getAllNotesOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getAllNotesOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getAllNotesOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getAllNotesOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getAllNotesOrderByUpdatedDesc()
    }

    override fun getUncategorizedNotes(sortType: NoteSortType): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getUncategorizedNotesOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getUncategorizedNotesOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getUncategorizedNotesOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getUncategorizedNotesOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getUncategorizedNotesOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getUncategorizedNotesOrderByUpdatedDesc()
    }

    override fun getNotesByFolderId(
        folderId: String, sortType: NoteSortType
    ): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getNotesByFolderIdOrderByNameAsc(folderId)
        NoteSortType.NAME_DESC -> dao.getNotesByFolderIdOrderByNameDesc(folderId)
        NoteSortType.CREATE_TIME_ASC -> dao.getNotesByFolderIdOrderByCreatedAsc(folderId)
        NoteSortType.CREATE_TIME_DESC -> dao.getNotesByFolderIdOrderByCreatedDesc(folderId)
        NoteSortType.UPDATE_TIME_ASC -> dao.getNotesByFolderIdOrderByUpdatedAsc(folderId)
        NoteSortType.UPDATE_TIME_DESC -> dao.getNotesByFolderIdOrderByUpdatedDesc(folderId)
    }

    override fun searchNotesByKeyword(
        keyword: String, sortType: NoteSortType
    ): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.searchNotesByKeywordOrderByNameAsc(keyword)
        NoteSortType.NAME_DESC -> dao.searchNotesByKeywordOrderByNameDesc(keyword)
        NoteSortType.CREATE_TIME_ASC -> dao.searchNotesByKeywordOrderByCreatedAsc(keyword)
        NoteSortType.CREATE_TIME_DESC -> dao.searchNotesByKeywordOrderByCreatedDesc(keyword)
        NoteSortType.UPDATE_TIME_ASC -> dao.searchNotesByKeywordOrderByUpdatedAsc(keyword)
        NoteSortType.UPDATE_TIME_DESC -> dao.searchNotesByKeywordOrderByUpdatedDesc(keyword)
    }

    override fun getAllTemplates(sortType: NoteSortType): Flow<List<NoteEntity>> = when (sortType) {
        NoteSortType.NAME_ASC -> dao.getAllTemplatesOrderByNameAsc()
        NoteSortType.NAME_DESC -> dao.getAllTemplatesOrderByNameDesc()
        NoteSortType.CREATE_TIME_ASC -> dao.getAllTemplatesOrderByCreatedAsc()
        NoteSortType.CREATE_TIME_DESC -> dao.getAllTemplatesOrderByCreatedDesc()
        NoteSortType.UPDATE_TIME_ASC -> dao.getAllTemplatesOrderByUpdatedAsc()
        NoteSortType.UPDATE_TIME_DESC -> dao.getAllTemplatesOrderByUpdatedDesc()
    }

    companion object {
        private const val SUMMARY_BACKFILL_BATCH_SIZE = 40
    }
}
