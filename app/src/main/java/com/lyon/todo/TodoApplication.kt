package com.lyon.todo

import android.app.Application
import com.lyon.todo.data.TaskRepository

class TodoApplication : Application() {
    // 唯一的装配中心：by lazy 保证整个进程只创建一个仓库实例
    val taskRepository: TaskRepository by lazy { TaskRepository() }
}
