package org.yangdai.kori.domain.repository

import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.entity.TodoEntity

interface TodoRepository {
    fun getAllTodos(): Flow<List<TodoEntity>>
    fun getActiveTodosCount(): Flow<Int>
    suspend fun getAllTodosRaw(): List<TodoEntity>
    suspend fun getMinSortOrder(isPinned: Boolean): Int?
    suspend fun insertTodo(todo: TodoEntity)
    suspend fun insertTodos(todos: List<TodoEntity>)
    suspend fun updateTodo(todo: TodoEntity)
    suspend fun deleteTodoById(id: String)
    suspend fun deleteTodosByIds(ids: List<String>)
    suspend fun deleteAllTodos()
    suspend fun updateTodosOrder(orderedIds: List<String>)
}
