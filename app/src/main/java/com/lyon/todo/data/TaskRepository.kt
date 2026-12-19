package com.lyon.todo.data

import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDateTime

/**
 * 唯一的数据入口。M2 为内存实现（进程重启数据丢失），M3 换成 Room 实现时公开 API 不变。
 */
class TaskRepository {

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())

    /** 全部任务，按 createdAt 降序（相同则 id 降序） */
    val tasks: Flow<List<Task>> = _tasks.asStateFlow()

    private var nextId = 1L

    suspend fun getTask(id: Long): Task? = _tasks.value.firstOrNull { it.id == id }

    suspend fun addTask(task: Task): Long {
        val id = nextId++
        val newTask = task.copy(id = id)
        _tasks.update { (it + newTask).sortedWith(TASK_ORDER) }
        return id
    }

    suspend fun updateTask(task: Task) {
        _tasks.update { list ->
            if (list.none { it.id == task.id }) return@update list
            list.map { if (it.id == task.id) task else it }.sortedWith(TASK_ORDER)
        }
    }

    suspend fun deleteTask(id: Long) {
        _tasks.update { list -> list.filterNot { it.id == id } }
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

    private companion object {
        val TASK_ORDER = compareByDescending<Task> { it.createdAt }.thenByDescending { it.id }
    }
}
