package com.lyon.todo.ui.ai

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lyon.todo.TodoApplication
import com.lyon.todo.data.remote.AiException
import com.lyon.todo.data.remote.AiService
import com.lyon.todo.data.remote.ManageAction
import com.lyon.todo.data.remote.ParsedTaskDraft
import com.lyon.todo.data.remote.PlanSuggestion
import com.lyon.todo.data.remote.TaskOperation
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** AI 管理任务只把最近的快照传给模型，避免任务多时 prompt 过长、结果不稳定 */
private const val MAX_MANAGE_TASKS = 30

enum class AiTab(val label: String) {
    CREATE("创建任务"),
    PLAN("任务规划"),
    MANAGE("管理任务")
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
    val manageInput: String = "",
    val isManaging: Boolean = false,
    val operation: TaskOperation? = null,
    val manageError: String? = null,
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

    fun onManageInputChange(value: String) = _uiState.update { it.copy(manageInput = value) }

    /**
     * 读取未完成任务快照 → 按截止时间升序（无截止时间在后）取前 30 条 → 请求 AI。
     * 结果只是操作提案，写库由 confirmOperation() 在用户确认后执行。
     */
    fun manage() {
        val state = _uiState.value
        if (state.isManaging) return
        val input = state.manageInput.trim()
        if (input.isEmpty()) {
            _uiState.update { it.copy(manageError = "请先描述要对任务做什么") }
            return
        }
        _uiState.update { it.copy(isManaging = true, manageError = null, operation = null) }
        viewModelScope.launch {
            val activeTasks = repository.getAllTasksOnce()
                .filter { it.status != TaskStatus.DONE }
                .sortedWith(compareBy<Task> { it.dueAt == null }.thenBy { it.dueAt })
                .take(MAX_MANAGE_TASKS)
            if (activeTasks.isEmpty()) {
                _uiState.update {
                    it.copy(isManaging = false, manageError = "当前没有未完成的任务可以管理")
                }
                return@launch
            }
            val categories = repository.allCategories.first()
            val result = aiService.manageTasks(input, activeTasks, categories)
            result.fold(
                onSuccess = { operation ->
                    _uiState.update { it.copy(operation = operation, isManaging = false) }
                },
                onFailure = { throwable ->
                    val message = (throwable as? AiException)?.message ?: "AI 调用失败，请稍后重试"
                    _uiState.update { it.copy(manageError = message, isManaging = false) }
                }
            )
        }
    }

    fun dismissManageError() = _uiState.update { it.copy(manageError = null) }

    /** 取消提案：保留 manageInput，方便用户改说法后重试 */
    fun dismissOperation() = _uiState.update { it.copy(operation = null) }

    /**
     * 用户确认后才写库。先重读任务：确认期间任务可能被删除或被通知"完成"；
     * UPDATE 只覆盖 6 个可编辑字段，避免旧快照覆盖最新的 status/completedAt/createdAt。
     */
    fun confirmOperation() {
        val operation = _uiState.value.operation ?: return
        viewModelScope.launch {
            try {
                val current = repository.getTask(operation.original.id)
                if (current == null) {
                    _uiState.update {
                        it.copy(operation = null, manageError = "任务不存在或已被删除，请重新描述")
                    }
                    return@launch
                }
                val resultMessage = when (operation.action) {
                    ManageAction.UPDATE -> {
                        val updated = operation.updated ?: return@launch
                        repository.updateTask(
                            current.copy(
                                title = updated.title,
                                description = updated.description,
                                category = updated.category,
                                priority = updated.priority,
                                dueAt = updated.dueAt,
                                remindAt = updated.remindAt
                            )
                        )
                        "已修改任务「${updated.title}」"
                    }

                    ManageAction.COMPLETE -> {
                        // 走 updateStatus 才能维护 completedAt 并触发提醒取消
                        repository.updateStatus(current.id, TaskStatus.DONE)
                        "已完成任务「${current.title}」"
                    }

                    ManageAction.DELETE -> {
                        repository.deleteTask(current.id)
                        "已删除任务「${current.title}」"
                    }
                }
                _uiState.update {
                    it.copy(
                        operation = null,
                        manageInput = "",
                        manageError = null,
                        message = resultMessage
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 保留 operation 供用户直接重试
                _uiState.update { it.copy(manageError = "操作失败，请重试") }
            }
        }
    }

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
