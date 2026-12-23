package org.yangdai.kori.domain.repository

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteSearchHit
import org.yangdai.kori.data.local.entity.NoteSummary
import org.yangdai.kori.domain.sort.NoteSortType

interface NoteRepository {
    suspend fun insertNote(note: NoteEntity): Long
    suspend fun insertNotes(notes: List<NoteEntity>)
    suspend fun updateNote(note: NoteEntity)
    suspend fun deleteNote(note: NoteEntity)
    suspend fun deleteNoteById(id: String)
    suspend fun deleteNoteByIds(ids: List<String>)
    suspend fun deleteAllNotes()
    suspend fun emptyTrash()
    suspend fun restoreAllFromTrash()
    suspend fun setNotesPinned(ids: List<String>, pinned: Boolean)
    suspend fun moveNotesToFolder(ids: List<String>, folderId: String?)
    suspend fun moveNotesToTrash(ids: List<String>)
    suspend fun restoreNotesFromTrash(ids: List<String>)
    suspend fun duplicateNotes(ids: List<String>)
    fun getTrashNotesCount(): Flow<Int>
    fun getTrashNotesTotalBytes(): Flow<Long>
    fun getActiveNotesCount(): Flow<Int>
    fun getVisibleActiveNotesCount(): Flow<Int>
    fun getUncategorizedNotesCount(): Flow<Int>
    fun getTemplatesCount(): Flow<Int>
    suspend fun getNoteById(id: String): NoteEntity?
    fun getCachedNote(id: String): NoteEntity?
    fun prefetchNote(id: String): Deferred<NoteEntity?>
    suspend fun backfillMissingSummaries()
    suspend fun backfillMissingSearchIndex()
    suspend fun getAllActiveNotesRaw(): List<NoteEntity>

    /**
     * 获取最近修改的活跃笔记摘要（供桌面小组件等轻量场景使用）
     */
    fun getRecentNoteSummaries(limit: Int = 25): Flow<List<NoteSummary>>

    /**
     * 获取最近修改的可见活跃笔记摘要（自动过滤自身或父文件夹开启「不在全部中显示」的笔记，供桌面小组件使用）
     */
    fun getVisibleRecentNoteSummaries(limit: Int = 25): Flow<List<NoteSummary>>

    /**
     * 获取回收站中的笔记摘要（不加载正文 content）
     */
    fun getTrashNoteSummaries(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteSummary>>

    /**
     * 获取所有活跃笔记摘要（排除模板笔记，不加载正文 content）
     */
    fun getAllNoteSummaries(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteSummary>>

    /**
     * 搜索笔记摘要（FTS5 trigram + 短词纯文本混合检索，仅返回轻量摘要）
     */
    fun searchNoteSummariesByKeyword(
        keyword: String,
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteSummary>>

    /**
     * 搜索笔记摘要并附带正文命中上下文片段（FTS5 trigram + 短词纯文本混合检索）
     */
    fun searchNoteHitsByKeyword(
        keyword: String,
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteSearchHit>>

    /**
     * 获取回收站中的笔记
     * @param sortType 排序字段
     */
    fun getNotesInTrash(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>

    /**
     * 获取所有活跃笔记（排除模板笔记）
     * @param sortType 排序字段
     */
    fun getAllNotes(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>

    /**
     * 获取所有未分类笔记（folder_id IS NULL，排除模板笔记）
     * @param sortType 排序字段
     */
    fun getUncategorizedNotes(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>

    /**
     * 按文件夹查询笔记（排除模板笔记）
     * @param folderId 文件夹ID
     * @param sortType 排序字段
     */
    fun getNotesByFolderId(
        folderId: String,
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>

    /**
     * 搜索笔记（排除模板笔记）
     * @param keyword 搜索关键词
     * @param sortType 排序字段
     */
    fun searchNotesByKeyword(
        keyword: String,
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>

    /**
     * 获取所有模板笔记
     * @param sortType 排序字段
     */
    fun getAllTemplates(
        sortType: NoteSortType = NoteSortType.UPDATE_TIME_DESC
    ): Flow<List<NoteEntity>>
}
