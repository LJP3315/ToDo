package com.lyon.todo

import android.app.Application
import com.lyon.todo.data.TaskRepository
import com.lyon.todo.data.local.AppDatabase
import com.lyon.todo.reminder.NotificationHelper
import com.lyon.todo.reminder.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TodoApplication : Application() {
    // 唯一的装配中心：by lazy 保证整个进程只创建一个数据库和仓库实例
    private val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(this) }
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val taskRepository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.categoryDao(), reminderScheduler)
    }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
        // 闹钟不持久（重启、强停、覆盖安装会被系统清空），每次启动都重排一次
        applicationScope.launch { taskRepository.rescheduleAllReminders() }
    }
}
