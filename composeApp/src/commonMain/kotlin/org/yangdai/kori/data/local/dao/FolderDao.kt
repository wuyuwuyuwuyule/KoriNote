package org.yangdai.kori.data.local.dao

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.FolderEntity

@Dao
interface FolderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(folders: List<FolderEntity>)

    @Update
    suspend fun updateFolder(folder: FolderEntity)

    @Delete
    suspend fun deleteFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolderById(id: String)

    @Query("DELETE FROM folders WHERE id IN (:ids)")
    suspend fun deleteFoldersByIds(ids: List<String>)

    @Query("SELECT id FROM folders WHERE parent_id = :parentId")
    suspend fun getChildFolderIds(parentId: String): List<String>

    @Query("UPDATE folders SET parent_id = NULL WHERE parent_id = :parentId")
    suspend fun clearParentIdForChildren(parentId: String)

    @Query("UPDATE folders SET parent_id = :parentId WHERE id = :id")
    suspend fun updateFolderParentId(id: String, parentId: String?)

    @Query("DELETE FROM folders")
    suspend fun deleteAllFolders()

    @Query("SELECT * FROM folders")
    suspend fun getAllFoldersRaw(): List<FolderEntity>

    @Query("SELECT id FROM folders")
    suspend fun getAllFolderIds(): List<String>

    @Query("UPDATE folders SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateFolderSortOrder(id: String, sortOrder: Int)

    @Transaction
    suspend fun updateFoldersOrder(orderedIds: List<String>) {
        orderedIds.forEachIndexed { index, id ->
            updateFolderSortOrder(id, index)
        }
    }

    /**
     * 获取所有文件夹及其包含的笔记数量（按手动排序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, f.sort_order ASC, f.created_at DESC
    """
    )
    fun getFoldersWithNoteCountsByManual(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按名称升序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, f.name ASC
    """
    )
    fun getFoldersWithNoteCountsByNameAsc(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按名称降序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, f.name DESC
    """
    )
    fun getFoldersWithNoteCountsByNameDesc(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按创建时间升序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, f.created_at ASC
    """
    )
    fun getFoldersWithNoteCountsByCreatedAsc(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按创建时间降序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, f.created_at DESC
    """
    )
    fun getFoldersWithNoteCountsByCreatedDesc(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按笔记数量降序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, noteCount DESC, f.name ASC
    """
    )
    fun getFoldersWithNoteCountsByNoteCountDesc(): Flow<List<FolderWithNoteCount>>

    /**
     * 获取所有文件夹及其包含的笔记数量（按笔记数量升序，置顶/星标文件夹优先）
     */
    @Transaction
    @Query(
        """
        SELECT f.*,
               (SELECT COUNT(*) FROM notes WHERE folder_id = f.id AND is_deleted = 0 AND is_template = 0) AS noteCount
        FROM folders f
        ORDER BY f.is_starred DESC, noteCount ASC, f.name ASC
    """
    )
    fun getFoldersWithNoteCountsByNoteCountAsc(): Flow<List<FolderWithNoteCount>>

    /**
     * 表示文件夹及其包含的笔记数量的数据类
     */
    @Immutable
    data class FolderWithNoteCount(
        @Embedded val folder: FolderEntity,
        val noteCount: Int
    )
}
