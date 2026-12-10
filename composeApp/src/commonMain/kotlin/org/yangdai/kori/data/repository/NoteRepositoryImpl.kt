package org.yangdai.kori.data.repository

import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.dao.NoteDao
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.repository.NoteRepository
import org.yangdai.kori.domain.sort.NoteSortType
import kotlin.time.Clock

class NoteRepositoryImpl(
    private val dao: NoteDao,
    private val syncRecordDao: SyncRecordDao,
    private val syncChangeNotifier: SyncChangeNotifier
) : NoteRepository {
    override suspend fun insertNote(note: NoteEntity): Long {
        val result = dao.insertNote(note)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.noteKey(note.id))
        syncChangeNotifier.onLocalDataMutated()
        return result
    }

    override suspend fun insertNotes(notes: List<NoteEntity>) {
        dao.insertNotes(notes)
        notes.forEach { syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.noteKey(it.id)) }
        if (notes.isNotEmpty()) {
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun updateNote(note: NoteEntity) {
        dao.updateNote(note)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.noteKey(note.id))
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteNote(note: NoteEntity) {
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityIds = listOf(note.id),
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteNote(note)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteNoteById(id: String) {
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_NOTE,
            entityIds = listOf(id),
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteNoteById(id)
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
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteAllNotes() {
        // Local database reset: clear local sync baselines instead of propagating destructive tombstones to cloud
        dao.deleteAllNotes()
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
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun restoreAllFromTrash() {
        val trashIds = dao.getTrashNoteIds()
        dao.restoreAllFromTrash()
        if (trashIds.isNotEmpty()) {
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override fun getTrashNotesCount(): Flow<Int> = dao.getTrashNotesCount()
    override fun getActiveNotesCount(): Flow<Int> = dao.getActiveNotesCount()
    override fun getUncategorizedNotesCount(): Flow<Int> = dao.getUncategorizedNotesCount()
    override fun getTemplatesCount(): Flow<Int> = dao.getTemplatesCount()

    override suspend fun getNoteById(id: String): NoteEntity? {
        return dao.getNoteById(id)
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
}
