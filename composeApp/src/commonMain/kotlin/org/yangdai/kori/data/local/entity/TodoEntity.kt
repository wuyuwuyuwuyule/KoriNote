package org.yangdai.kori.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.uuid.Uuid

private val todoSubTaskJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

@Serializable
data class TodoSubTask(
    val id: String = Uuid.random().toString(),
    val title: String = "",
    val isCompleted: Boolean = false
)

@Serializable
@Entity(
    tableName = "todos",
    indices = [
        Index(value = ["is_completed", "is_pinned", "sort_order"], name = "idx_todos_order"),
        Index(value = ["updated_at"], name = "idx_todos_updated_at")
    ]
)
data class TodoEntity(
    @PrimaryKey
    val id: String = Uuid.random().toString(),
    @ColumnInfo(name = "title")
    val title: String = "",
    @ColumnInfo(name = "note", defaultValue = "")
    val note: String = "",
    @ColumnInfo(name = "is_completed", defaultValue = "0")
    val isCompleted: Boolean = false,
    @ColumnInfo(name = "is_pinned", defaultValue = "0")
    val isPinned: Boolean = false,
    @ColumnInfo(name = "due_date")
    val dueDate: String? = null,
    @ColumnInfo(name = "subtasks_json", defaultValue = "[]")
    val subtasksJson: String = "[]",
    @ColumnInfo(name = "sort_order", defaultValue = "0")
    val sortOrder: Int = 0,
    @ColumnInfo(name = "created_at")
    val createdAt: String = Clock.System.now().toString(),
    @ColumnInfo(name = "updated_at")
    val updatedAt: String = Clock.System.now().toString(),
    @ColumnInfo(name = "completed_at")
    val completedAt: String? = null
)

fun decodeTodoSubTasks(subtasksJson: String): List<TodoSubTask> {
    if (subtasksJson.isBlank() || subtasksJson == "[]") return emptyList()
    return runCatching {
        todoSubTaskJson.decodeFromString<List<TodoSubTask>>(subtasksJson)
    }.getOrElse { emptyList() }
}

fun encodeTodoSubTasks(subTasks: List<TodoSubTask>): String {
    if (subTasks.isEmpty()) return "[]"
    return todoSubTaskJson.encodeToString(subTasks)
}
