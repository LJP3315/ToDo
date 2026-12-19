package com.lyon.todo.data

import com.lyon.todo.data.local.TaskDao
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import java.time.LocalDateTime

/**
 * 唯一的数据入口。M3 起由 Room 持久化，公开 API 与 M2 内存实现保持一致。
 */
class TaskRepository(private val taskDao: TaskDao) {

    /** 全部任务，按 createdAt 降序（相同则 id 降序） */
    val tasks: Flow<List<Task>> = taskDao.observeAll()

    suspend fun getTask(id: Long): Task? = taskDao.getById(id)

    suspend fun addTask(task: Task): Long = taskDao.insert(task.copy(id = 0))

    suspend fun updateTask(task: Task) {
        taskDao.update(task)
    }

    suspend fun deleteTask(id: Long) {
        taskDao.deleteById(id)
    }

    /** completedAt 规则统一在这里维护，所有页面共用 */
    suspend fun updateStatus(id: Long, status: TaskStatus) {
        val task = getTask(id) ?: return
        val completedAt = if (status == TaskStatus.DONE) {
            task.completedAt ?: LocalDateTime.now()
        } else {
            null
        }
        updateTask(task.copy(status = status, completedAt = completedAt))
    }
}
