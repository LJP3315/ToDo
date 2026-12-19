package com.lyon.todo.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDateTime

enum class Priority(val label: String) {
    HIGH("高"), MEDIUM("中"), LOW("低")
}

enum class TaskStatus(val label: String) {
    TODO("待开始"), IN_PROGRESS("进行中"), DONE("已完成")
}

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,                              // 0 = 尚未保存
    val title: String,
    val description: String = "",
    val category: String = Category.DEFAULT,
    val priority: Priority = Priority.MEDIUM,
    val createdAt: LocalDateTime = LocalDateTime.now(),
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val status: TaskStatus = TaskStatus.TODO,
    val completedAt: LocalDateTime? = null
)
