package org.yangdai.kori.data.repository

import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.cache.NoteContentCache
import org.yangdai.kori.data.local.dao.FolderDao
import org.yangdai.kori.data.local.dao.FolderDao.FolderWithNoteCount
import org.yangdai.kori.data.local.dao.NoteDao
import org.yangdai.kori.data.local.dao.NoteSearchDao
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.model.FolderDeleteMode
import org.yangdai.kori.domain.repository.FolderRepository
import org.yangdai.kori.domain.sort.FolderSortType
import kotlin.time.Clock

class FolderRepositoryImpl(
    private val dao: FolderDao,
    private val noteDao: NoteDao,
    private val noteSearchDao: NoteSearchDao,
    private val syncRecordDao: SyncRecordDao,
    private val syncChangeNotifier: SyncChangeNotifier,
    private val noteContentCache: NoteContentCache = NoteContentCache()
) : FolderRepository {
    override suspend fun insertFolder(folder: FolderEntity): Long {
        val result = dao.insertFolder(folder)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.folderKey(folder.id))
        syncChangeNotifier.onLocalDataMutated()
        return result
    }

    override suspend fun insertFolders(folders: List<FolderEntity>) {
        dao.insertFolders(folders)
        syncRecordDao.clearLocalTombstonesIfPresent(folders.map { SyncRecordEntity.folderKey(it.id) })
        if (folders.isNotEmpty()) {
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override suspend fun updateFolder(folder: FolderEntity) {
        dao.updateFolder(folder)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.folderKey(folder.id))
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteFolder(folder: FolderEntity) {
        dao.clearParentIdForChildren(folder.id)
        val affectedNoteIds = recordFolderAndCascadeNoteTombstones(folder.id)
        dao.deleteFolder(folder)
        noteSearchDao.deleteByNoteIds(affectedNoteIds)
        noteContentCache.invalidate(affectedNoteIds)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteFolderById(id: String) {
        dao.clearParentIdForChildren(id)
        val affectedNoteIds = recordFolderAndCascadeNoteTombstones(id)
        dao.deleteFolderById(id)
        noteSearchDao.deleteByNoteIds(affectedNoteIds)
        noteContentCache.invalidate(affectedNoteIds)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteParentFolder(folderId: String, mode: FolderDeleteMode) {
        val now = Clock.System.now().toString()
        when (mode) {
            FolderDeleteMode.DISSOLVE_GROUP -> {
                val affectedNoteIds = noteDao.getNoteIdsByFolderId(folderId)
                dao.clearParentIdForChildren(folderId)
                noteDao.detachNotesFromFolder(folderId, now)
                syncRecordDao.markDeletedLocallyIfSynced(
                    entityType = SyncRecordEntity.TYPE_FOLDER,
                    entityIds = listOf(folderId),
                    deletedAt = now
                )
                dao.deleteFolderById(folderId)
                noteContentCache.invalidate(affectedNoteIds)
            }

            FolderDeleteMode.MOVE_ALL_TO_TRASH -> {
                val childIds = dao.getChildFolderIds(folderId)
                val allFolderIds = listOf(folderId) + childIds
                val affectedNoteIds = noteDao.getNoteIdsByFolderIds(allFolderIds)
                // Detach folder_id & mark soft-deleted BEFORE deleting folders so CASCADE never destroys notes
                noteDao.softDeleteNotesInFolders(allFolderIds, now)
                syncRecordDao.markDeletedLocallyIfSynced(
                    entityType = SyncRecordEntity.TYPE_FOLDER,
                    entityIds = allFolderIds,
                    deletedAt = now
                )
                dao.deleteFoldersByIds(allFolderIds)
                noteContentCache.invalidate(affectedNoteIds)
            }
        }
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteAllFolders() {
        // Local database reset: do not propagate destructive tombstones to cloud
        dao.deleteAllFolders()
        noteSearchDao.deleteAll()
        noteContentCache.invalidateAll()
        syncRecordDao.deleteAllRecords()
    }

    override suspend fun updateFoldersOrder(orderedIds: List<String>) {
        dao.updateFoldersOrder(orderedIds)
        if (orderedIds.isNotEmpty()) {
            syncChangeNotifier.onLocalDataMutated()
        }
    }

    override fun getFoldersWithNoteCounts(sortType: FolderSortType): Flow<List<FolderWithNoteCount>> =
        when (sortType) {
            FolderSortType.MANUAL -> dao.getFoldersWithNoteCountsByManual()
            FolderSortType.NAME_ASC -> dao.getFoldersWithNoteCountsByNameAsc()
            FolderSortType.NAME_DESC -> dao.getFoldersWithNoteCountsByNameDesc()
            FolderSortType.CREATE_TIME_ASC -> dao.getFoldersWithNoteCountsByCreatedAsc()
            FolderSortType.CREATE_TIME_DESC -> dao.getFoldersWithNoteCountsByCreatedDesc()
            FolderSortType.NOTE_COUNT_DESC -> dao.getFoldersWithNoteCountsByNoteCountDesc()
            FolderSortType.NOTE_COUNT_ASC -> dao.getFoldersWithNoteCountsByNoteCountAsc()
        }

    private suspend fun recordFolderAndCascadeNoteTombstones(folderId: String): List<String> {
        val now = Clock.System.now().toString()
        val childNoteIds = noteDao.getNoteIdsByFolderId(folderId)
        if (childNoteIds.isNotEmpty()) {
            syncRecordDao.markDeletedLocallyIfSynced(
                entityType = SyncRecordEntity.TYPE_NOTE,
                entityIds = childNoteIds,
                deletedAt = now
            )
        }
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_FOLDER,
            entityIds = listOf(folderId),
            deletedAt = now
        )
        return childNoteIds
    }
}
