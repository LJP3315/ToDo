package com.lyon.todo.ui.home

import androidx.lifecycle.ViewModel
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

class HomeViewModel : ViewModel() {

    private val _tasks = MutableStateFlow(sampleTasks)

    /** 对外只读：调用方只能观察，不能直接修改 */
    val tasks: StateFlow<List<Task>> = _tasks.asStateFlow()

    private companion object {
        // M1 示例数据，M2 接入仓库后移除
        val sampleTasks: List<Task> = run {
            val today = LocalDate.now()
            listOf(
                Task(
                    id = 1L,
                    title = "完成 Java 实验报告",
                    category = "学习",
                    priority = Priority.HIGH,
                    dueAt = today.plusDays(1).atTime(15, 0),
                    status = TaskStatus.TODO
                ),
                Task(
                    id = 2L,
                    title = "复习编译原理第三章",
                    category = "学习",
                    priority = Priority.MEDIUM,
                    dueAt = today.atTime(20, 0),
                    status = TaskStatus.IN_PROGRESS
                ),
                Task(
                    id = 3L,
                    title = "整理房间",
                    category = "生活",
                    priority = Priority.LOW,
                    status = TaskStatus.TODO
                ),
                Task(
                    id = 4L,
                    title = "提交操作系统课设文档",
                    category = "工作",
                    priority = Priority.HIGH,
                    dueAt = today.minusDays(1).atTime(18, 0),
                    status = TaskStatus.DONE,
                    completedAt = today.minusDays(1).atTime(19, 30)
                )
            )
        }
    }
}
