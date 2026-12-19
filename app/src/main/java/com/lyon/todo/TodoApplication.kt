package com.lyon.todo

import android.app.Application
import com.lyon.todo.data.TaskRepository
import com.lyon.todo.data.local.AppDatabase

class TodoApplication : Application() {
    // 唯一的装配中心：by lazy 保证整个进程只创建一个数据库和仓库实例
    private val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val taskRepository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.categoryDao())
    }
}
