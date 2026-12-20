package com.lyon.todo.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lyon.todo.TodoApplication
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class TaskSection(val group: TaskGroup, val tasks: List<Task>)

data class HomeUiState(
    val sections: List<TaskSection> = emptyList(),  // statusFilter == ALL 时使用（不显示空分组）
    val flatTasks: List<Task> = emptyList(),        // statusFilter != ALL 时使用
    val statusFilter: StatusFilter = StatusFilter.ALL,
    val categoryFilter: String? = null,             // null 表示"全部分类"
    val categories: List<String> = emptyList(),     // 预设 + 自定义
    val hasAnyTask: Boolean = false,                // 区分"暂无任务"与"没有符合条件的任务"
    val collapsedGroups: Set<TaskGroup> = setOf(TaskGroup.DONE) // 默认折叠"已完成"分组
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as TodoApplication).taskRepository

    private val _statusFilter = MutableStateFlow(StatusFilter.ALL)
    private val _categoryFilter = MutableStateFlow<String?>(null)
    private val _collapsedGroups = MutableStateFlow(setOf(TaskGroup.DONE))

    val uiState: StateFlow<HomeUiState> = combine(
        repository.tasks,
        repository.allCategories,
        _statusFilter,
        _categoryFilter,
        _collapsedGroups
    ) { tasks, categories, statusFilter, categoryFilter, collapsedGroups ->
        // 同一次计算只取一次 now，避免分组与逾期判定在边界时刻不一致
        val now = LocalDateTime.now()
        // 选中的分类已被删除时回退到"全部分类"，避免列表卡在空筛选
        val validCategoryFilter = categoryFilter?.takeIf { it in categories }

        val filtered = tasks.filter { task ->
            (validCategoryFilter == null || task.category == validCategoryFilter) &&
                when (statusFilter) {
                    StatusFilter.ALL -> true
                    StatusFilter.TODO -> task.status == TaskStatus.TODO
                    StatusFilter.IN_PROGRESS -> task.status == TaskStatus.IN_PROGRESS
                    StatusFilter.DONE -> task.status == TaskStatus.DONE
                    StatusFilter.OVERDUE -> task.isOverdue(now)
                }
        }

        val sections = if (statusFilter == StatusFilter.ALL) {
            TaskGroup.entries.mapNotNull { group ->
                val groupTasks = filtered
                    .filter { it.groupFor(now) == group }
                    .sortedWith(group.taskComparator())
                if (groupTasks.isEmpty()) null else TaskSection(group, groupTasks)
            }
        } else {
            emptyList()
        }

        val flatTasks = if (statusFilter != StatusFilter.ALL) {
            filtered.sortedWith(
                if (statusFilter == StatusFilter.DONE) completedAtDescending else dueAtAscending
            )
        } else {
            emptyList()
        }

        HomeUiState(
            sections = sections,
            flatTasks = flatTasks,
            statusFilter = statusFilter,
            categoryFilter = validCategoryFilter,
            categories = categories,
            hasAnyTask = tasks.isNotEmpty(),
            collapsedGroups = collapsedGroups
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    fun setStatusFilter(filter: StatusFilter) {
        _statusFilter.value = filter
    }

    fun setCategoryFilter(category: String?) {
        _categoryFilter.value = category
    }

    fun toggleGroupCollapsed(group: TaskGroup) {
        _collapsedGroups.update { collapsed ->
            if (group in collapsed) collapsed - group else collapsed + group
        }
    }

    /** 预设分类不可删除；自定义分类删除后其任务归入默认分类 */
    fun deleteCategory(name: String) {
        viewModelScope.launch {
            repository.deleteCustomCategory(name)
            if (_categoryFilter.value == name) {
                _categoryFilter.value = null
            }
        }
    }

    fun toggleComplete(task: Task) {
        val newStatus = if (task.status == TaskStatus.DONE) TaskStatus.TODO else TaskStatus.DONE
        viewModelScope.launch {
            repository.updateStatus(task.id, newStatus)
        }
    }
}
