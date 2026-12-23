package org.yangdai.kori.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.NOTE_SUMMARY_VERSION
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.data.local.entity.NoteSyncMeta

private const val NOTE_SUMMARY_COLUMNS =
    "id, title, created_at, updated_at, is_pinned, is_deleted, folder_id, note_type, is_template, preview_title, preview_text, formatted_preview, first_image_url, summary_version"

private const val QUALIFIED_NOTE_SUMMARY_COLUMNS =
    "n.id, n.title, n.created_at, n.updated_at, n.is_pinned, n.is_deleted, n.folder_id, n.note_type, n.is_template, n.preview_title, n.preview_text, n.formatted_preview, n.first_image_url, n.summary_version"

@Dao
interface NoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotes(notes: List<NoteEntity>)

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Delete
    suspend fun deleteNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: String)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deleteNotesByIdsChunk(ids: List<String>)

    @Transaction
    suspend fun deleteNotesByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEach { chunk ->
            deleteNotesByIdsChunk(chunk)
        }
    }

    @Query("DELETE FROM notes WHERE is_deleted = 1")
    suspend fun emptyTrash()

    @Query("UPDATE notes SET is_deleted = 0, updated_at = :updatedAt WHERE is_deleted = 1")
    suspend fun restoreAllFromTrash(updatedAt: String): Int

    @Query("DELETE FROM notes")
    suspend fun deleteAllNotes()

    @Query(
        """
        UPDATE notes
        SET is_pinned = :pinned, updated_at = :updatedAt
        WHERE id IN (:ids) AND is_pinned != :pinned
        """
    )
    suspend fun setNotesPinnedChunk(ids: List<String>, pinned: Boolean, updatedAt: String): Int

    @Transaction
    suspend fun setNotesPinnedBatch(ids: List<String>, pinned: Boolean, updatedAt: String): Int {
        if (ids.isEmpty()) return 0
        var updated = 0
        ids.chunked(500).forEach { chunk ->
            updated += setNotesPinnedChunk(chunk, pinned, updatedAt)
        }
        return updated
    }

    @Query(
        """
        UPDATE notes
        SET folder_id = :folderId, updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun moveNotesToFolderChunk(ids: List<String>, folderId: String?, updatedAt: String): Int

    @Transaction
    suspend fun moveNotesToFolderBatch(ids: List<String>, folderId: String?, updatedAt: String): Int {
        if (ids.isEmpty()) return 0
        var updated = 0
        ids.chunked(500).forEach { chunk ->
            updated += moveNotesToFolderChunk(chunk, folderId, updatedAt)
        }
        return updated
    }

    @Query(
        """
        UPDATE notes
        SET is_deleted = 1, is_pinned = 0, updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun moveNotesToTrashChunk(ids: List<String>, updatedAt: String): Int

    @Transaction
    suspend fun moveNotesToTrashBatch(ids: List<String>, updatedAt: String): Int {
        if (ids.isEmpty()) return 0
        var updated = 0
        ids.chunked(500).forEach { chunk ->
            updated += moveNotesToTrashChunk(chunk, updatedAt)
        }
        return updated
    }

    @Query(
        """
        UPDATE notes
        SET is_deleted = 0, updated_at = :updatedAt
        WHERE id IN (:ids)
        """
    )
    suspend fun restoreNotesFromTrashChunk(ids: List<String>, updatedAt: String): Int

    @Transaction
    suspend fun restoreNotesFromTrashBatch(ids: List<String>, updatedAt: String): Int {
        if (ids.isEmpty()) return 0
        var updated = 0
        ids.chunked(500).forEach { chunk ->
            updated += restoreNotesFromTrashChunk(chunk, updatedAt)
        }
        return updated
    }

    @Query("SELECT * FROM notes WHERE id IN (:ids)")
    suspend fun getNotesByIdsChunk(ids: List<String>): List<NoteEntity>

    @Transaction
    suspend fun getNotesByIdsBatch(ids: List<String>): List<NoteEntity> {
        if (ids.isEmpty()) return emptyList()
        val result = ArrayList<NoteEntity>(ids.size)
        ids.chunked(500).forEach { chunk ->
            result.addAll(getNotesByIdsChunk(chunk))
        }
        return result
    }

    @Query("SELECT COUNT(*) FROM notes WHERE is_deleted = 1")
    fun getTrashNotesCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(LENGTH(CAST(content AS BLOB))), 0) FROM notes WHERE is_deleted = 1")
    fun getTrashNotesTotalBytes(): Flow<Long>

    @Query("SELECT COUNT(*) FROM notes WHERE is_deleted = 0 AND is_template = 0")
    fun getActiveNotesCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM notes n
        LEFT JOIN folders f ON n.folder_id = f.id
        LEFT JOIN folders pf ON f.parent_id = pf.id
        WHERE n.is_deleted = 0
          AND n.is_template = 0
          AND COALESCE(f.exclude_from_all, 0) = 0
          AND COALESCE(pf.exclude_from_all, 0) = 0
        """
    )
    fun getVisibleActiveNotesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0")
    fun getUncategorizedNotesCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE is_template = 1 AND is_deleted = 0")
    fun getTemplatesCount(): Flow<Int>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getNoteById(id: String): NoteEntity?

    @Query("SELECT * FROM notes")
    suspend fun getAllNotesRaw(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC")
    suspend fun getAllActiveNotesRaw(): List<NoteEntity>

    @Query("SELECT id, updated_at, is_deleted, is_template, folder_id FROM notes")
    suspend fun getAllNoteSyncMeta(): List<NoteSyncMeta>

    @Query("SELECT id FROM notes")
    suspend fun getAllNoteIds(): List<String>

    @Query("SELECT id FROM notes WHERE is_deleted = 1")
    suspend fun getTrashNoteIds(): List<String>

    @Query("SELECT id FROM notes WHERE folder_id = :folderId")
    suspend fun getNoteIdsByFolderId(folderId: String): List<String>

    @Query("SELECT id FROM notes WHERE folder_id IN (:folderIds)")
    suspend fun getNoteIdsByFolderIds(folderIds: List<String>): List<String>

    @Query("UPDATE notes SET folder_id = NULL, updated_at = :updatedAt WHERE folder_id = :folderId")
    suspend fun detachNotesFromFolder(folderId: String, updatedAt: String)

    @Query("UPDATE notes SET folder_id = NULL, is_deleted = 1, is_pinned = 0, updated_at = :updatedAt WHERE folder_id IN (:folderIds)")
    suspend fun softDeleteNotesInFolders(folderIds: List<String>, updatedAt: String)

    // --- One-time background summary backfill (never bumps updated_at) ---

    @Query(
        """
        SELECT * FROM notes
        WHERE summary_version < :targetVersion
        ORDER BY is_pinned DESC, updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getNotesNeedingSummaryBackfill(
        targetVersion: Int = NOTE_SUMMARY_VERSION,
        limit: Int = 40
    ): List<NoteEntity>

    @Query(
        """
        UPDATE notes
        SET preview_title = :previewTitle,
            preview_text = :previewText,
            formatted_preview = :formattedPreview,
            first_image_url = :firstImageUrl,
            summary_version = :summaryVersion
        WHERE id = :id AND updated_at = :expectedUpdatedAt
        """
    )
    suspend fun updateNoteSummaryIfUnchanged(
        id: String,
        expectedUpdatedAt: String,
        previewTitle: String,
        previewText: String,
        formattedPreview: String,
        firstImageUrl: String?,
        summaryVersion: Int
    )

    @Transaction
    suspend fun updateNoteSummariesBatch(entries: List<NoteEntity>) {
        for (note in entries) {
            updateNoteSummaryIfUnchanged(
                id = note.id,
                expectedUpdatedAt = note.updatedAt,
                previewTitle = note.previewTitle,
                previewText = note.previewText,
                formattedPreview = note.formattedPreview,
                firstImageUrl = note.firstImageUrl,
                summaryVersion = note.summaryVersion
            )
        }
    }

    // --- Lightweight NoteSummary queries (no `content` column loaded) ---

    @Query(
        "SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC LIMIT :limit"
    )
    fun getRecentNoteSummaries(limit: Int = 25): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $QUALIFIED_NOTE_SUMMARY_COLUMNS FROM notes n
        LEFT JOIN folders f ON n.folder_id = f.id
        LEFT JOIN folders pf ON f.parent_id = pf.id
        WHERE n.is_deleted = 0
          AND n.is_template = 0
          AND COALESCE(f.exclude_from_all, 0) = 0
          AND COALESCE(pf.exclude_from_all, 0) = 0
        ORDER BY n.is_pinned DESC, n.updated_at DESC
        LIMIT :limit
        """
    )
    fun getVisibleRecentNoteSummaries(limit: Int = 25): Flow<List<NoteSummary>>

    // 活跃笔记摘要（6 种排序）
    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title ASC")
    fun getAllNoteSummariesOrderByNameAsc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title DESC")
    fun getAllNoteSummariesOrderByNameDesc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at ASC")
    fun getAllNoteSummariesOrderByCreatedAsc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at DESC")
    fun getAllNoteSummariesOrderByCreatedDesc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at ASC")
    fun getAllNoteSummariesOrderByUpdatedAsc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC")
    fun getAllNoteSummariesOrderByUpdatedDesc(): Flow<List<NoteSummary>>

    // 回收站笔记摘要（6 种排序）
    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY updated_at DESC")
    fun getTrashNoteSummariesOrderByUpdatedDesc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY updated_at ASC")
    fun getTrashNoteSummariesOrderByUpdatedAsc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY created_at DESC")
    fun getTrashNoteSummariesOrderByCreatedDesc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY created_at ASC")
    fun getTrashNoteSummariesOrderByCreatedAsc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY title DESC")
    fun getTrashNoteSummariesOrderByNameDesc(): Flow<List<NoteSummary>>

    @Query("SELECT $NOTE_SUMMARY_COLUMNS FROM notes WHERE is_deleted = 1 ORDER BY title ASC")
    fun getTrashNoteSummariesOrderByNameAsc(): Flow<List<NoteSummary>>

    // 搜索笔记摘要（保持 SQLite LIKE 搜索，仅返回轻量 NoteSummary）
    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          title ASC
        """
    )
    fun searchNoteSummariesByKeywordOrderByNameAsc(keyword: String): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          title DESC
        """
    )
    fun searchNoteSummariesByKeywordOrderByNameDesc(keyword: String): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          created_at ASC
        """
    )
    fun searchNoteSummariesByKeywordOrderByCreatedAsc(keyword: String): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          created_at DESC
        """
    )
    fun searchNoteSummariesByKeywordOrderByCreatedDesc(keyword: String): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          updated_at ASC
        """
    )
    fun searchNoteSummariesByKeywordOrderByUpdatedAsc(keyword: String): Flow<List<NoteSummary>>

    @Query(
        """
        SELECT $NOTE_SUMMARY_COLUMNS FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          updated_at DESC
        """
    )
    fun searchNoteSummariesByKeywordOrderByUpdatedDesc(keyword: String): Flow<List<NoteSummary>>

    // --- Full-entity queries retained for templates / backup / legacy callers ---

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY updated_at DESC")
    fun getNotesInTrashOrderByUpdatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY updated_at ASC")
    fun getNotesInTrashOrderByUpdatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY created_at DESC")
    fun getNotesInTrashOrderByCreatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY created_at ASC")
    fun getNotesInTrashOrderByCreatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY title DESC")
    fun getNotesInTrashOrderByNameDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 1 ORDER BY title ASC")
    fun getNotesInTrashOrderByNameAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title ASC")
    fun getAllNotesOrderByNameAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title DESC")
    fun getAllNotesOrderByNameDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at ASC")
    fun getAllNotesOrderByCreatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at DESC")
    fun getAllNotesOrderByCreatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at ASC")
    fun getAllNotesOrderByUpdatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC")
    fun getAllNotesOrderByUpdatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title ASC")
    fun getUncategorizedNotesOrderByNameAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title DESC")
    fun getUncategorizedNotesOrderByNameDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at ASC")
    fun getUncategorizedNotesOrderByCreatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at DESC")
    fun getUncategorizedNotesOrderByCreatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at ASC")
    fun getUncategorizedNotesOrderByUpdatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id IS NULL AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC")
    fun getUncategorizedNotesOrderByUpdatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title ASC")
    fun getNotesByFolderIdOrderByNameAsc(folderId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, title DESC")
    fun getNotesByFolderIdOrderByNameDesc(folderId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at ASC")
    fun getNotesByFolderIdOrderByCreatedAsc(folderId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, created_at DESC")
    fun getNotesByFolderIdOrderByCreatedDesc(folderId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at ASC")
    fun getNotesByFolderIdOrderByUpdatedAsc(folderId: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE folder_id = :folderId AND is_deleted = 0 AND is_template = 0 ORDER BY is_pinned DESC, updated_at DESC")
    fun getNotesByFolderIdOrderByUpdatedDesc(folderId: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          title ASC
        """
    )
    fun searchNotesByKeywordOrderByNameAsc(keyword: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          title DESC
        """
    )
    fun searchNotesByKeywordOrderByNameDesc(keyword: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          created_at ASC
        """
    )
    fun searchNotesByKeywordOrderByCreatedAsc(keyword: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          created_at DESC
        """
    )
    fun searchNotesByKeywordOrderByCreatedDesc(keyword: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          updated_at ASC
        """
    )
    fun searchNotesByKeywordOrderByUpdatedAsc(keyword: String): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT * FROM notes
        WHERE (title LIKE '%' || :keyword || '%' OR content LIKE '%' || :keyword || '%')
          AND is_deleted = 0
          AND is_template = 0
        ORDER BY
          is_pinned DESC,
          CASE WHEN title LIKE '%' || :keyword || '%' THEN 1 ELSE 0 END DESC,
          updated_at DESC
        """
    )
    fun searchNotesByKeywordOrderByUpdatedDesc(keyword: String): Flow<List<NoteEntity>>

    // 获取模板笔记相关查询

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY title ASC")
    fun getAllTemplatesOrderByNameAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY title DESC")
    fun getAllTemplatesOrderByNameDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY created_at ASC")
    fun getAllTemplatesOrderByCreatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY created_at DESC")
    fun getAllTemplatesOrderByCreatedDesc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY updated_at ASC")
    fun getAllTemplatesOrderByUpdatedAsc(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE is_template = 1 AND is_deleted = 0 ORDER BY updated_at DESC")
    fun getAllTemplatesOrderByUpdatedDesc(): Flow<List<NoteEntity>>
}
