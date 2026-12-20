package com.lyon.todo.data

import com.lyon.todo.data.local.CategoryDao
import com.lyon.todo.data.local.CategoryEntity
import com.lyon.todo.data.local.TaskDao
import com.lyon.todo.model.Category
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import com.lyon.todo.reminder.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime

/**
 * 唯一的数据入口。M3 起由 Room 持久化，M4 增加自定义分类，M5 在每个写操作内同步提醒。
 */
class TaskRepository(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao,
    private val reminderScheduler: ReminderScheduler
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

    /** 一次性读取全部任务；AI 管理任务据此构造未完成快照（排序/截取在 ViewModel） */
    suspend fun getAllTasksOnce(): List<Task> = taskDao.getAllOnce()

    suspend fun addTask(task: Task): Long {
        val newId = taskDao.insert(task.copy(id = 0))
        syncReminder(task.copy(id = newId))
        return newId
    }

    suspend fun updateTask(task: Task) {
        taskDao.update(task)
        syncReminder(task)
    }

    suspend fun deleteTask(id: Long) {
        taskDao.deleteById(id)
        reminderScheduler.cancel(id)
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

    /** 只允许删除自定义分类；该分类下的任务先归入默认分类，再删除分类本身 */
    suspend fun deleteCustomCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || Category.isPreset(trimmed)) return
        taskDao.reassignCategory(trimmed, Category.DEFAULT)
        categoryDao.deleteByName(trimmed)
    }

    /**
     * 稍后提醒：先取消当前闹钟与通知，再更新 remindAt 并交给 updateTask 重排。
     * 基于 now 而非旧 remindAt，避免到点后延迟点击立即再次触发。
     */
    suspend fun snoozeReminder(id: Long, minutes: Long = DEFAULT_SNOOZE_MINUTES): Boolean {
        if (minutes <= 0) return false
        val task = getTask(id) ?: return false
        if (task.status == TaskStatus.DONE) return false
        reminderScheduler.cancel(id)
        updateTask(task.copy(remindAt = LocalDateTime.now().plusMinutes(minutes)))
        return true
    }

    /** 应用启动/开机时调用：闹钟不持久，系统重启或强停后必须重排 */
    suspend fun rescheduleAllReminders() {
        val now = LocalDateTime.now()
        taskDao.getAllOnce().forEach { syncReminder(it, now) }
    }

    /**
     * 提醒同步规则（唯一调度点，updateStatus 经 updateTask 自动生效）：
     * 无提醒时间、已完成、时间已过 → 取消；否则安排。
     */
    private fun syncReminder(task: Task, now: LocalDateTime = LocalDateTime.now()) {
        val remindAt = task.remindAt
        if (remindAt == null || task.status == TaskStatus.DONE || !remindAt.isAfter(now)) {
            reminderScheduler.cancel(task.id)
        } else {
            reminderScheduler.schedule(task.id, task.title, remindAt)
        }
    }

    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 10L
    }
}
