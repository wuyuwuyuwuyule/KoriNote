package org.yangdai.kori.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.TodoEntity

@Dao
interface TodoDao {
    @Query(
        """
        SELECT * FROM todos
        ORDER BY is_completed ASC,
                 is_pinned DESC,
                 CASE WHEN is_completed = 0 THEN sort_order ELSE 0 END ASC,
                 CASE WHEN is_completed = 1 THEN COALESCE(completed_at, updated_at) ELSE '' END DESC,
                 created_at DESC
        """
    )
    fun getAllTodos(): Flow<List<TodoEntity>>

    @Query("SELECT COUNT(*) FROM todos WHERE is_completed = 0")
    fun getActiveTodosCount(): Flow<Int>

    @Query("SELECT * FROM todos")
    suspend fun getAllTodosRaw(): List<TodoEntity>

    @Query("SELECT MIN(sort_order) FROM todos WHERE is_completed = 0 AND is_pinned = :isPinned")
    suspend fun getMinSortOrder(isPinned: Boolean): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTodo(todo: TodoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTodos(todos: List<TodoEntity>)

    @Update
    suspend fun updateTodo(todo: TodoEntity)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun deleteTodoById(id: String)

    @Query("DELETE FROM todos WHERE id IN (:ids)")
    suspend fun deleteTodosByIds(ids: List<String>)

    @Query("DELETE FROM todos")
    suspend fun deleteAllTodos()

    @Query("UPDATE todos SET sort_order = :sortOrder, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int, updatedAt: String)

    @Transaction
    suspend fun updateTodosOrder(orderedIds: List<String>, updatedAt: String) {
        orderedIds.forEachIndexed { index, id ->
            updateSortOrder(id = id, sortOrder = index, updatedAt = updatedAt)
        }
    }
}
