package com.lyon.todo.ui.ai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lyon.todo.TodoApplication
import com.lyon.todo.data.remote.AiException
import com.lyon.todo.data.remote.AiService
import com.lyon.todo.data.remote.ParsedTaskDraft
import com.lyon.todo.data.remote.PlanSuggestion
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

enum class AiTab(val label: String) {
    CREATE("创建任务"),
    PLAN("任务规划")
}

data class AiUiState(
    val input: String = "",
    val isLoading: Boolean = false,
    val draft: ParsedTaskDraft? = null,
    val error: String? = null,
    val saved: Boolean = false,
    val isConfigured: Boolean = true,
    val tab: AiTab = AiTab.CREATE,
    val planInput: String = "",
    val isPlanning: Boolean = false,
    val suggestion: PlanSuggestion? = null,
    val planError: String? = null,
    val message: String? = null
)

class AiViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as TodoApplication).taskRepository
    private val aiService = AiService()

    private val _uiState = MutableStateFlow(AiUiState())
    val uiState: StateFlow<AiUiState> = _uiState.asStateFlow()

    val categories: StateFlow<List<String>> = repository.allCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Category.PRESETS)

    init {
        _uiState.update { it.copy(isConfigured = aiService.isConfigured()) }
    }

    fun onInputChange(value: String) = _uiState.update { it.copy(input = value) }

    fun parse() {
        val state = _uiState.value
        if (state.isLoading) return
        if (state.input.isBlank()) {
            _uiState.update { it.copy(error = "请先输入任务描述") }
            return
        }
        val input = state.input
        _uiState.update { it.copy(isLoading = true, error = null, draft = null) }
        viewModelScope.launch {
            val result = aiService.parseTask(input)
            result.fold(
                onSuccess = { draft ->
                    _uiState.update { it.copy(draft = draft, isLoading = false) }
                },
                onFailure = { throwable ->
                    val message = (throwable as? AiException)?.message ?: "AI 调用失败，请稍后重试"
                    _uiState.update { it.copy(error = message, isLoading = false) }
                }
            )
        }
    }

    fun dismissError() = _uiState.update { it.copy(error = null) }

    fun onDraftTitleChange(value: String) = updateDraft { it.copy(title = value) }

    fun onDraftDescriptionChange(value: String) = updateDraft { it.copy(description = value) }

    fun onDraftCategoryChange(category: String) = updateDraft { it.copy(category = category) }

    fun onDraftPriorityChange(priority: Priority) = updateDraft { it.copy(priority = priority) }

    fun onDraftDueAtChange(value: LocalDateTime?) = updateDraft { it.copy(dueAt = value) }

    fun onDraftRemindAtChange(value: LocalDateTime?) = updateDraft { it.copy(remindAt = value) }

    /** 先更新草稿选中项，再写入自定义分类表 */
    fun onCreateDraftCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updateDraft { it.copy(category = trimmed) }
        viewModelScope.launch {
            repository.addCustomCategory(trimmed)
        }
    }

    fun dismissDraft() = _uiState.update { it.copy(draft = null) }

    /** 唯一写库入口：必须由用户点击"确认保存"触发 */
    fun saveDraft() {
        val draft = _uiState.value.draft ?: return
        val title = draft.title.trim()
        if (title.isEmpty()) {
            _uiState.update { it.copy(error = "任务标题不能为空") }
            return
        }
        viewModelScope.launch {
            repository.addTask(
                Task(
                    title = title,
                    description = draft.description.trim(),
                    category = draft.category,
                    priority = draft.priority,
                    dueAt = draft.dueAt,
                    remindAt = draft.remindAt
                )
            )
            _uiState.update { it.copy(draft = null, saved = true, error = null) }
        }
    }

    fun onTabChange(tab: AiTab) = _uiState.update { it.copy(tab = tab) }

    fun onPlanInputChange(value: String) = _uiState.update { it.copy(planInput = value) }

    fun plan() {
        val state = _uiState.value
        if (state.isPlanning) return
        if (state.planInput.isBlank()) {
            _uiState.update { it.copy(planError = "请先描述你要安排的任务") }
            return
        }
        val input = state.planInput
        _uiState.update { it.copy(isPlanning = true, planError = null, suggestion = null) }
        viewModelScope.launch {
            val result = aiService.planTasks(input)
            result.fold(
                onSuccess = { suggestion ->
                    _uiState.update { it.copy(suggestion = suggestion, isPlanning = false) }
                },
                onFailure = { throwable ->
                    val message = (throwable as? AiException)?.message ?: "AI 规划失败，请稍后重试"
                    _uiState.update { it.copy(planError = message, isPlanning = false) }
                }
            )
        }
    }

    fun dismissPlanError() = _uiState.update { it.copy(planError = null) }

    /** 采纳 = 为每条建议新建任务，不修改任何已有任务；提醒由 Repository 自动同步 */
    fun adoptSuggestion() {
        val current = _uiState.value.suggestion ?: return
        if (current.items.isEmpty()) {
            ignoreSuggestion()
            return
        }
        viewModelScope.launch {
            try {
                current.items.forEach { item ->
                    repository.addTask(
                        Task(
                            title = item.title,
                            description = item.reason,
                            category = Category.DEFAULT,
                            priority = Priority.MEDIUM,
                            dueAt = item.endAt,
                            remindAt = item.startAt
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        suggestion = null,
                        planInput = "",
                        message = "已创建 ${current.items.size} 个任务"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 已创建的任务不回滚；保留建议，用户需先"忽略"再重新规划
                _uiState.update { it.copy(planError = "创建任务失败，请重试") }
            }
        }
    }

    fun ignoreSuggestion() = _uiState.update { it.copy(suggestion = null, planInput = "") }

    fun consumeMessage() = _uiState.update { it.copy(message = null) }

    /** 消费一次性保存标记：Tab 切换会复用 ViewModel，不清空会重复触发跳转 */
    fun consumeSaved() = _uiState.update { it.copy(saved = false) }

    private fun updateDraft(transform: (ParsedTaskDraft) -> ParsedTaskDraft) {
        _uiState.update { state ->
            val draft = state.draft ?: return@update state
            state.copy(draft = transform(draft))
        }
    }
}
