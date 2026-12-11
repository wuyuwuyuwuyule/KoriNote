package org.yangdai.kori.data.repository

import kotlinx.coroutines.flow.Flow
import org.yangdai.kori.data.local.dao.SyncRecordDao
import org.yangdai.kori.data.local.dao.TodoDao
import org.yangdai.kori.data.local.entity.SyncRecordEntity
import org.yangdai.kori.data.local.entity.TodoEntity
import org.yangdai.kori.data.sync.SyncChangeNotifier
import org.yangdai.kori.domain.repository.TodoRepository
import kotlin.time.Clock

class TodoRepositoryImpl(
    private val dao: TodoDao,
    private val syncRecordDao: SyncRecordDao,
    private val syncChangeNotifier: SyncChangeNotifier
) : TodoRepository {
    override fun getAllTodos(): Flow<List<TodoEntity>> = dao.getAllTodos()

    override fun getActiveTodosCount(): Flow<Int> = dao.getActiveTodosCount()

    override suspend fun getAllTodosRaw(): List<TodoEntity> = dao.getAllTodosRaw()

    override suspend fun getMinSortOrder(isPinned: Boolean): Int? = dao.getMinSortOrder(isPinned)

    override suspend fun insertTodo(todo: TodoEntity) {
        dao.insertTodo(todo)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.todoKey(todo.id))
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun insertTodos(todos: List<TodoEntity>) {
        if (todos.isEmpty()) return
        dao.insertTodos(todos)
        todos.forEach { syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.todoKey(it.id)) }
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun updateTodo(todo: TodoEntity) {
        dao.updateTodo(todo)
        syncRecordDao.clearLocalTombstoneIfPresent(SyncRecordEntity.todoKey(todo.id))
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteTodoById(id: String) {
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_TODO,
            entityIds = listOf(id),
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteTodoById(id)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteTodosByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        syncRecordDao.markDeletedLocallyIfSynced(
            entityType = SyncRecordEntity.TYPE_TODO,
            entityIds = ids,
            deletedAt = Clock.System.now().toString()
        )
        dao.deleteTodosByIds(ids)
        syncChangeNotifier.onLocalDataMutated()
    }

    override suspend fun deleteAllTodos() {
        // Local database reset: do not propagate destructive tombstones to cloud
        dao.deleteAllTodos()
    }

    override suspend fun updateTodosOrder(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        dao.updateTodosOrder(
            orderedIds = orderedIds,
            updatedAt = Clock.System.now().toString()
        )
        syncChangeNotifier.onLocalDataMutated()
    }
}
