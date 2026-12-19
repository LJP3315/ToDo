package com.lyon.todo.data

import com.lyon.todo.data.local.CategoryDao
import com.lyon.todo.data.local.CategoryEntity
import com.lyon.todo.data.local.TaskDao
import com.lyon.todo.model.Category
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime

/**
 * 唯一的数据入口。M3 起由 Room 持久化，M4 增加自定义分类。
 */
class TaskRepository(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao
) {

    /** 全部任务，按 createdAt 降序（相同则 id 降序） */
    val tasks: Flow<List<Task>> = taskDao.observeAll()

    /** 预设分类在前 + 自定义分类（过滤与预设同名，去重） */
    val allCategories: Flow<List<String>> = categoryDao.observeAll().map { entities ->
        val custom = entities.map { it.name }
            .filterNot { it in Category.PRESETS }
            .distinct()
        Category.PRESETS + custom
    }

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

    /** 校验不通过直接忽略；重名由 CategoryDao 的 IGNORE 策略兜底 */
    suspend fun addCustomCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 10 || Category.isPreset(trimmed)) return
        categoryDao.insert(CategoryEntity(trimmed))
    }
}
