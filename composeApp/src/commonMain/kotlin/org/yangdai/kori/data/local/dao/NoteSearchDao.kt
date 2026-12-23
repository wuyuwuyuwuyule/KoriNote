package org.yangdai.kori.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.RoomRawQuery
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.NOTE_SEARCH_INDEX_VERSION
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSearchContentEntity
import org.yangdai.kori.data.local.entity.NoteSearchSummaryRow

@Dao
interface NoteSearchDao {
    /**
     * Upserts search index content using `ON CONFLICT(note_id) DO UPDATE` (never `INSERT OR REPLACE`)
     * so SQLite fires `AFTER UPDATE` triggers cleanly and preserves external-content FTS5 integrity.
     */
    @Query(
        """
        INSERT INTO note_search_content (note_id, title, plain_content, index_version)
        VALUES (:noteId, :title, :plainContent, :indexVersion)
        ON CONFLICT(note_id) DO UPDATE SET
            title = excluded.title,
            plain_content = excluded.plain_content,
            index_version = excluded.index_version
        """
    )
    suspend fun upsertSearchContent(
        noteId: String,
        title: String,
        plainContent: String,
        indexVersion: Int = NOTE_SEARCH_INDEX_VERSION
    )

    @Transaction
    suspend fun upsertSearchContents(entries: List<NoteSearchContentEntity>) {
        if (entries.isEmpty()) return
        for (entry in entries) {
            upsertSearchContent(
                noteId = entry.noteId,
                title = entry.title,
                plainContent = entry.plainContent,
                indexVersion = entry.indexVersion
            )
        }
    }

    @Query("DELETE FROM note_search_content WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)

    @Query("DELETE FROM note_search_content WHERE note_id IN (:noteIds)")
    suspend fun deleteByNoteIdsChunk(noteIds: List<String>)

    @Transaction
    suspend fun deleteByNoteIds(noteIds: List<String>) {
        if (noteIds.isEmpty()) return
        noteIds.chunked(500).forEach { chunk ->
            deleteByNoteIdsChunk(chunk)
        }
    }

    @Query("DELETE FROM note_search_content")
    suspend fun deleteAll()

    @Query(
        """
        SELECT COUNT(*) FROM notes n
        LEFT JOIN note_search_content s ON s.note_id = n.id
        WHERE s.note_id IS NULL OR s.index_version < :targetVersion
        """
    )
    suspend fun countNotesNeedingSearchIndex(
        targetVersion: Int = NOTE_SEARCH_INDEX_VERSION
    ): Int

    @Query(
        """
        SELECT n.* FROM notes n
        LEFT JOIN note_search_content s ON s.note_id = n.id
        WHERE s.note_id IS NULL OR s.index_version < :targetVersion
        ORDER BY n.is_deleted ASC, n.is_pinned DESC, n.updated_at DESC
        LIMIT :limit
        """
    )
    suspend fun getNotesNeedingSearchIndex(
        targetVersion: Int = NOTE_SEARCH_INDEX_VERSION,
        limit: Int = 40
    ): List<NoteEntity>

    @RawQuery(observedEntities = [NoteEntity::class, NoteSearchContentEntity::class])
    fun searchRaw(query: RoomRawQuery): Flow<List<NoteSearchSummaryRow>>
}
