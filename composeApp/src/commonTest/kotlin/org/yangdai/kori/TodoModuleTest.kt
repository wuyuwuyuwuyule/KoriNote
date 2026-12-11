package org.yangdai.kori

import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.local.entity.TodoSubTask
import org.yangdai.kori.data.local.entity.decodeTodoSubTasks
import org.yangdai.kori.data.local.entity.encodeTodoSubTasks
import org.yangdai.kori.data.sync.SyncIndexPayload
import org.yangdai.kori.data.sync.SyncReport
import org.yangdai.kori.data.sync.SyncTodoPayload
import org.yangdai.kori.presentation.component.main.todo.DueDateUrgency
import org.yangdai.kori.presentation.component.main.todo.classifyDueDateUrgency
import org.yangdai.kori.presentation.component.main.todo.parseTodoDueDate
import org.yangdai.kori.presentation.screen.settings.BackupData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodoModuleTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun subTasksEncodeDecodeRoundTripAndHandlesInvalidJson() {
        assertEquals(emptyList(), decodeTodoSubTasks(""))
        assertEquals(emptyList(), decodeTodoSubTasks("[]"))
        assertEquals(emptyList(), decodeTodoSubTasks("not-valid-json"))
        assertEquals("[]", encodeTodoSubTasks(emptyList()))

        val items = listOf(
            TodoSubTask(id = "s1", title = "买牛奶", isCompleted = false),
            TodoSubTask(id = "s2", title = "买鸡蛋", isCompleted = true)
        )
        val encoded = encodeTodoSubTasks(items)
        val decoded = decodeTodoSubTasks(encoded)
        assertEquals(items, decoded)
    }

    @Test
    fun dueDateParsingAndUrgencyClassification() {
        val today = LocalDate.parse("2026-12-12")
        assertNull(parseTodoDueDate(null))
        assertNull(parseTodoDueDate(""))
        assertNull(parseTodoDueDate("bad-date"))

        val yesterday = parseTodoDueDate("2026-12-11")!!
        val sameDay = parseTodoDueDate("2026-12-12")!!
        val nextWeek = parseTodoDueDate("2026-12-19")!!

        assertEquals(DueDateUrgency.OVERDUE, classifyDueDateUrgency(yesterday, isCompleted = false, today = today))
        assertEquals(DueDateUrgency.TODAY, classifyDueDateUrgency(sameDay, isCompleted = false, today = today))
        assertEquals(DueDateUrgency.UPCOMING, classifyDueDateUrgency(nextWeek, isCompleted = false, today = today))
        assertEquals(DueDateUrgency.COMPLETED, classifyDueDateUrgency(yesterday, isCompleted = true, today = today))
    }

    @Test
    fun syncIndexBackwardCompatibleWithLegacyV140Payload() {
        val legacyIndexJson = """
            {
              "schemaVersion": 1,
              "revision": 7,
              "updatedAt": "2026-12-10T12:00:00Z",
              "deviceId": "dev-1",
              "folders": {},
              "folderTombstones": {},
              "notes": {},
              "noteTombstones": {},
              "mediaManifest": {}
            }
        """.trimIndent()

        val decoded = json.decodeFromString<SyncIndexPayload>(legacyIndexJson)
        assertEquals(7L, decoded.revision)
        assertTrue(decoded.todos.isEmpty())
        assertTrue(decoded.todoTombstones.isEmpty())

        val todo = TodoEntity(
            id = "todo-1",
            title = "取快递",
            note = "丰巢 3 号柜",
            isCompleted = false,
            isPinned = true,
            dueDate = "2026-12-12",
            subtasksJson = encodeTodoSubTasks(listOf(TodoSubTask("sub-1", "带手机", false))),
            sortOrder = 0,
            createdAt = "2026-12-12T01:00:00Z",
            updatedAt = "2026-12-12T01:00:00Z"
        )
        val nextIndex = decoded.copy(
            revision = 8L,
            todos = mapOf(todo.id to SyncTodoPayload(todo = todo, hash = "abc", updatedAt = todo.updatedAt)),
            todoTombstones = mapOf("old-todo" to "2026-12-12T00:00:00Z")
        )
        val roundTrip = json.decodeFromString<SyncIndexPayload>(json.encodeToString(nextIndex))
        assertEquals(todo, roundTrip.todos["todo-1"]?.todo)
        assertEquals("2026-12-12T00:00:00Z", roundTrip.todoTombstones["old-todo"])
    }

    @Test
    fun syncReportIncludesTodoChangesInSummary() {
        val empty = SyncReport()
        assertFalse(empty.hasAnyChanges)

        val todoOnly = SyncReport(pushedTodos = 2, pulledTodos = 1)
        assertTrue(todoOnly.hasAnyChanges)
        assertTrue(todoOnly.toHumanSummary().contains("待办 3 项"))
    }

    @Test
    fun backupDataBackwardCompatibleWithoutTodosField() {
        val legacyBackupJson = """{"notes":[],"folders":[]}"""
        val decoded = json.decodeFromString<BackupData>(legacyBackupJson)
        assertTrue(decoded.notes.isEmpty())
        assertTrue(decoded.folders.isEmpty())
        assertTrue(decoded.todos.isEmpty())
    }
}
