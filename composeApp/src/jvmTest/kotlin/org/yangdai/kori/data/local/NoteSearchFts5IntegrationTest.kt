package org.yangdai.kori.data.local

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.yangdai.kori.data.local.entity.FolderEntity
import org.yangdai.kori.data.local.entity.NoteEntity
import org.yangdai.kori.data.local.entity.NoteType
import org.yangdai.kori.data.local.entity.withComputedSummary
import org.yangdai.kori.data.repository.FolderRepositoryImpl
import org.yangdai.kori.data.repository.NoteRepositoryImpl
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.sort.NoteSortType
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteSearchFts5IntegrationTest {

    private lateinit var tempDir: File
    private lateinit var dbFile: File
    private lateinit var db: AppDatabase
    private lateinit var noteRepository: NoteRepositoryImpl
    private lateinit var folderRepository: FolderRepositoryImpl

    private val noopNotifier = object : SyncChangeNotifier {
        override fun onLocalDataMutated() = Unit
    }

    @BeforeTest
    fun setUp() {
        tempDir = Files.createTempDirectory("korinote-fts5-test").toFile()
        dbFile = File(tempDir, "kori-test.db")
        db = getRoomDatabase(Room.databaseBuilder<AppDatabase>(dbFile.absolutePath))
        noteRepository = NoteRepositoryImpl(
            dao = db.noteDao(),
            noteSearchDao = db.noteSearchDao(),
            syncRecordDao = db.syncRecordDao(),
            syncChangeNotifier = noopNotifier
        )
        folderRepository = FolderRepositoryImpl(
            dao = db.folderDao(),
            noteDao = db.noteDao(),
            noteSearchDao = db.noteSearchDao(),
            syncRecordDao = db.syncRecordDao(),
            syncChangeNotifier = noopNotifier
        )
    }

    @AfterTest
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    private fun runFtsIntegrityCheck() {
        val conn = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            conn.execSQL("INSERT INTO notes_fts(notes_fts) VALUES('integrity-check')")
        } finally {
            conn.close()
        }
    }

    private fun countSearchRows(): Int {
        val conn = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            val stmt = conn.prepare("SELECT COUNT(*) FROM note_search_content")
            try {
                assertTrue(stmt.step())
                return stmt.getLong(0).toInt()
            } finally {
                stmt.close()
            }
        } finally {
            conn.close()
        }
    }

    @Test
    fun hybridSearchSupportsChineseShortLongMultiTermSpecialCharsHtmlExclusionAndSnippets() = runBlocking {
        noteRepository.backfillMissingSearchIndex()

        val longBodyPrefix = "这是一段很长的背景说明文字，用来把关键内容推到卡片前三行之外，确保测试能够验证正文深处命中上下文片段提取功能。" +
            "这里再补充一些日常会议纪要与项目背景描述，长度足够超过八十个字符。"
        val deepRichNote = NoteEntity(
            id = "n-rich",
            title = "季度复盘记录",
            content = """<div style="color:red" class="wrapper"><p>$longBodyPrefix</p><p>最终结论：数据库性能优化方案已通过评审，预计本周五上线。</p></div>""",
            createdAt = "2026-12-20T08:00:00Z",
            updatedAt = "2026-12-22T09:00:00Z",
            noteType = NoteType.RICH_TEXT
        )
        val titleMatchNote = NoteEntity(
            id = "n-title",
            title = "性能优化清单",
            content = "<p>整理 SQLite FTS5 trigram 索引参数与基准测试。</p>",
            createdAt = "2026-12-19T08:00:00Z",
            updatedAt = "2026-12-21T09:00:00Z",
            noteType = NoteType.RICH_TEXT
        )
        val pinnedBodyNote = NoteEntity(
            id = "n-pinned",
            title = "架构备忘",
            content = "讨论 C++ 与 \"quoted\" 语法、100% 覆盖率、foo_bar、AND OR NOT 以及性能优化细节。",
            createdAt = "2026-12-18T08:00:00Z",
            updatedAt = "2026-12-20T09:00:00Z",
            isPinned = true,
            noteType = NoteType.PLAIN_TEXT
        )
        val drawingNote = NoteEntity(
            id = "n-draw",
            title = "白板草图",
            content = """{"strokes":[{"tool":"pen","color":"red","points":[1,2,3]}]}""",
            createdAt = "2026-12-18T08:00:00Z",
            updatedAt = "2026-12-20T09:00:00Z",
            noteType = NoteType.Drawing
        )
        val trashNote = NoteEntity(
            id = "n-trash",
            title = "已删性能优化",
            content = "<p>性能优化</p>",
            isDeleted = true,
            createdAt = "2026-12-18T08:00:00Z",
            updatedAt = "2026-12-20T09:00:00Z",
            noteType = NoteType.RICH_TEXT
        )

        noteRepository.insertNotes(listOf(deepRichNote, titleMatchNote, pinnedBodyNote, drawingNote, trashNote))

        // 1. 3+ char Chinese FTS5 trigram search + pin/title ranking + deep snippet extraction
        val perfHits = noteRepository.searchNoteHitsByKeyword("性能优化", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("n-pinned", "n-title", "n-rich"), perfHits.map { it.summary.id })
        val richHit = perfHits.first { it.summary.id == "n-rich" }
        assertNotNull(richHit.matchedSnippet)
        assertTrue(richHit.matchedSnippet!!.contains("性能优化"))
        assertTrue(richHit.matchedSnippet!!.startsWith("…"))

        // 2. 1-char & 2-char Chinese short-term fallback on clean plain_content
        val oneCharHits = noteRepository.searchNoteHitsByKeyword("评", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("n-rich"), oneCharHits.map { it.summary.id })

        val twoCharHits = noteRepository.searchNoteHitsByKeyword("复盘", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("n-rich"), twoCharHits.map { it.summary.id })

        // 3. Multi-term AND (long + short mixed routing)
        val mixedHits = noteRepository.searchNoteHitsByKeyword("性能优化 上线", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("n-rich"), mixedHits.map { it.summary.id })

        // 4. Case-insensitive English FTS5 search
        val englishHits = noteRepository.searchNoteHitsByKeyword("sqlite TRIGRAM", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("n-title"), englishHits.map { it.summary.id })

        // 5. HTML tags/attributes & Drawing JSON must NOT false-match
        assertTrue(noteRepository.searchNoteHitsByKeyword("wrapper", NoteSortType.UPDATE_TIME_DESC).first().isEmpty())
        assertTrue(noteRepository.searchNoteHitsByKeyword("div", NoteSortType.UPDATE_TIME_DESC).first().isEmpty())
        assertTrue(noteRepository.searchNoteHitsByKeyword("strokes", NoteSortType.UPDATE_TIME_DESC).first().isEmpty())
        assertEquals(
            listOf("n-draw"),
            noteRepository.searchNoteHitsByKeyword("白板", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )

        // 6. Special FTS5 & LIKE characters must never throw and must match literally
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("\"quoted\"", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("C++", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("AND OR NOT", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("100%", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("%", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        assertEquals(
            listOf("n-pinned"),
            noteRepository.searchNoteHitsByKeyword("foo_bar", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )

        // 7. Update & delete keep FTS5 synchronized with zero corruption
        noteRepository.updateNote(titleMatchNote.copy(title = "全新索引方案", content = "<p>已替换内容</p>"))
        assertFalse(
            noteRepository.searchNoteHitsByKeyword("trigram", NoteSortType.UPDATE_TIME_DESC).first()
                .any { it.summary.id == "n-title" }
        )
        assertEquals(
            listOf("n-title"),
            noteRepository.searchNoteHitsByKeyword("全新索引方案", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )

        noteRepository.deleteNoteById("n-pinned")
        assertTrue(noteRepository.searchNoteHitsByKeyword("C++", NoteSortType.UPDATE_TIME_DESC).first().isEmpty())

        // 8. Folder cascade delete cleans up search index rows cleanly
        val folder = FolderEntity(id = "f-1", name = "测试文件夹")
        folderRepository.insertFolder(folder)
        val folderNote = NoteEntity(
            id = "n-in-folder",
            title = "文件夹内笔记",
            content = "<p>级联删除验证词组</p>",
            folderId = folder.id,
            noteType = NoteType.RICH_TEXT
        )
        noteRepository.insertNote(folderNote)
        assertEquals(
            listOf("n-in-folder"),
            noteRepository.searchNoteHitsByKeyword("级联删除验证", NoteSortType.UPDATE_TIME_DESC).first().map { it.summary.id }
        )
        folderRepository.deleteFolderById(folder.id)
        assertTrue(noteRepository.searchNoteHitsByKeyword("级联删除验证", NoteSortType.UPDATE_TIME_DESC).first().isEmpty())

        // 9. Verify FTS5 internal integrity check passes after inserts, updates, deletes, and cascades
        runFtsIntegrityCheck()
    }

    @Test
    fun upgradeFromV7FallsBackBeforeBackfillAndPreservesUpdatedAtDuringBackfill() = runBlocking {
        // Insert legacy notes directly into `notes` without populating `note_search_content`,
        // simulating a freshly migrated v7 -> v8 database before startup backfill completes.
        val legacyUpdatedAt = "2026-12-10T12:34:56Z"
        val legacyNote = NoteEntity(
            id = "legacy-1",
            title = "老版本笔记",
            content = "<p>历史数据中的独特关键字验证</p>",
            createdAt = legacyUpdatedAt,
            updatedAt = legacyUpdatedAt,
            noteType = NoteType.RICH_TEXT
        ).withComputedSummary()
        db.noteDao().insertNote(legacyNote)
        assertEquals(0, countSearchRows())

        // Before backfill runs, search must still find legacy notes via fallback (zero missed results)
        val preBackfillHits = noteRepository.searchNoteHitsByKeyword("独特关键字", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("legacy-1"), preBackfillHits.map { it.summary.id })

        // Run silent background backfill
        noteRepository.backfillMissingSearchIndex()
        assertEquals(1, countSearchRows())

        // After backfill, FTS5 serves the query AND updatedAt was NOT modified
        val postBackfillHits = noteRepository.searchNoteHitsByKeyword("独特关键字", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(listOf("legacy-1"), postBackfillHits.map { it.summary.id })
        assertEquals(legacyUpdatedAt, db.noteDao().getNoteById("legacy-1")?.updatedAt)

        runFtsIntegrityCheck()
    }

    @Test
    fun visibleWidgetQueriesExcludeHiddenFoldersAndInheritedChildrenWhileSearchStillFindsThem() = runBlocking {
        val aiParent = FolderEntity(id = "f-ai", name = "AI 资料", excludeFromAll = true)
        val aiChild = FolderEntity(id = "f-ai-sub", name = "AI 摘要", parentId = "f-ai", excludeFromAll = false)
        val workParent = FolderEntity(id = "f-work", name = "工作", excludeFromAll = false)
        val workHiddenChild = FolderEntity(id = "f-work-ai", name = "工作草稿", parentId = "f-work", excludeFromAll = true)
        folderRepository.insertFolders(listOf(aiParent, aiChild, workParent, workHiddenChild))

        noteRepository.insertNotes(
            listOf(
                NoteEntity(id = "n-ai-root", title = "AI 总结", content = "<p>隐藏检索词</p>", folderId = "f-ai"),
                NoteEntity(id = "n-ai-sub", title = "AI 子摘要", content = "<p>隐藏检索词</p>", folderId = "f-ai-sub"),
                NoteEntity(id = "n-work", title = "正常周报", content = "<p>隐藏检索词</p>", folderId = "f-work"),
                NoteEntity(id = "n-work-draft", title = "隐藏草稿", content = "<p>隐藏检索词</p>", folderId = "f-work-ai"),
                NoteEntity(id = "n-uncat", title = "未分类灵感", content = "<p>隐藏检索词</p>", folderId = null)
            )
        )

        // Widget / visible queries filter out hidden parent, inherited child, and hidden child
        assertEquals(2, noteRepository.getVisibleActiveNotesCount().first())
        val visibleRecent = noteRepository.getVisibleRecentNoteSummaries(25).first()
        assertEquals(setOf("n-work", "n-uncat"), visibleRecent.map { it.id }.toSet())

        // Global active count still sees all 5
        assertEquals(5, noteRepository.getActiveNotesCount().first())

        // Global FTS5 search still finds notes inside hidden folders
        val searchHits = noteRepository.searchNoteHitsByKeyword("隐藏检索词", NoteSortType.UPDATE_TIME_DESC).first()
        assertEquals(5, searchHits.size)
    }
}
