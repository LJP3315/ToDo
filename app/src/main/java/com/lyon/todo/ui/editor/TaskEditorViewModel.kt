package com.lyon.todo.ui.editor

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.lyon.todo.TodoApplication
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

data class TaskEditorUiState(
    val isEditMode: Boolean = false,
    val title: String = "",
    val description: String = "",
    val category: String = Category.DEFAULT,
    val priority: Priority = Priority.MEDIUM,
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val error: String? = null,
    val saved: Boolean = false
)

class TaskEditorViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val repository = (application as TodoApplication).taskRepository
    private val reminderScheduler = (application as TodoApplication).reminderScheduler
    private val taskId: Long = savedStateHandle.get<Long>("taskId") ?: -1L

    private val _exactAlarmAllowed = MutableStateFlow(true)
    val exactAlarmAllowed: StateFlow<Boolean> = _exactAlarmAllowed.asStateFlow()

    private val _uiState = MutableStateFlow(TaskEditorUiState(isEditMode = taskId != -1L))
    val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

    /** 预设 + 自定义分类；初始值用预设，避免首帧空白 */
    val categories: StateFlow<List<String>> = repository.allCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Category.PRESETS)

    init {
        if (taskId != -1L) {
            viewModelScope.launch {
                val task = repository.getTask(taskId)
                if (task != null) {
                    _uiState.update {
                        it.copy(
                            title = task.title,
                            description = task.description,
                            category = task.category,
                            priority = task.priority,
                            dueAt = task.dueAt,
                            remindAt = task.remindAt
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(value: String) = _uiState.update { it.copy(title = value, error = null) }

    fun onDescriptionChange(value: String) = _uiState.update { it.copy(description = value) }

    fun onCategoryChange(category: String) = _uiState.update { it.copy(category = category) }

    /** 先选中再写库：自定义分类 Flow 发射后对应 Chip 出现并处于选中态 */
    fun onCreateCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(category = trimmed) }
        viewModelScope.launch {
            repository.addCustomCategory(trimmed)
        }
    }

    fun onPriorityChange(value: Priority) = _uiState.update { it.copy(priority = value) }

    fun onDueAtChange(value: LocalDateTime?) = _uiState.update { it.copy(dueAt = value) }

    fun onRemindAtChange(value: LocalDateTime?) = _uiState.update { it.copy(remindAt = value) }

    fun consumeError() = _uiState.update { it.copy(error = null) }

    /** 从系统设置返回后必须重新查询，权限状态不会自动通知应用 */
    fun refreshPermissionState() {
        _exactAlarmAllowed.value = reminderScheduler.canScheduleExactAlarms()
    }

    fun save() {
        val state = _uiState.value
        if (state.saved) return

        val title = state.title.trim()
        if (title.isEmpty()) {
            _uiState.update { it.copy(error = "任务标题不能为空") }
            return
        }

        viewModelScope.launch {
            if (taskId == -1L) {
                repository.addTask(
                    Task(
                        title = title,
                        description = state.description.trim(),
                        category = state.category,
                        priority = state.priority,
                        dueAt = state.dueAt,
                        remindAt = state.remindAt
                    )
                )
            } else {
                val existing = repository.getTask(taskId)
                if (existing == null) {
                    _uiState.update { it.copy(error = "任务不存在或已被删除") }
                    return@launch
                }
                repository.updateTask(
                    existing.copy(
                        title = title,
                        description = state.description.trim(),
                        category = state.category,
                        priority = state.priority,
                        dueAt = state.dueAt,
                        remindAt = state.remindAt
                    )
                )
            }
            _uiState.update { it.copy(saved = true) }
        }
    }
}
