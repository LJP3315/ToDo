package com.lyon.todo.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.data.remote.ManageAction
import com.lyon.todo.data.remote.ParsedTaskDraft
import com.lyon.todo.data.remote.PlanItem
import com.lyon.todo.data.remote.PlanSuggestion
import com.lyon.todo.data.remote.TaskOperation
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.ui.components.CategorySelector
import com.lyon.todo.ui.components.DateTimeField
import com.lyon.todo.ui.components.PrioritySelector
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    onManualCreate: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            viewModel.consumeSaved()
            onSaved()
        }
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(title = { Text("AI 助手") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!uiState.isConfigured) {
                Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    UnconfiguredCard(onManualCreate = onManualCreate)
                }
            }
            TabRow(selectedTabIndex = uiState.tab.ordinal) {
                AiTab.entries.forEach { tab ->
                    Tab(
                        selected = uiState.tab == tab,
                        onClick = { viewModel.onTabChange(tab) },
                        text = { Text(tab.label) }
                    )
                }
            }
            when (uiState.tab) {
                AiTab.CREATE -> CreateTaskTab(
                    uiState = uiState,
                    categories = categories,
                    viewModel = viewModel,
                    onManualCreate = onManualCreate
                )

                AiTab.PLAN -> PlanTab(
                    planInput = uiState.planInput,
                    isPlanning = uiState.isPlanning,
                    suggestion = uiState.suggestion,
                    planError = uiState.planError,
                    onPlanInputChange = viewModel::onPlanInputChange,
                    onPlan = viewModel::plan,
                    onAdopt = viewModel::adoptSuggestion,
                    onIgnore = viewModel::ignoreSuggestion
                )

                AiTab.MANAGE -> ManageTab(
                    uiState = uiState,
                    onManageInputChange = viewModel::onManageInputChange,
                    onManage = viewModel::manage,
                    onDismissManageError = viewModel::dismissManageError,
                    onConfirmOperation = viewModel::confirmOperation,
                    onDismissOperation = viewModel::dismissOperation
                )
            }
        }
    }
}

@Composable
private fun CreateTaskTab(
    uiState: AiUiState,
    categories: List<String>,
    viewModel: AiViewModel,
    onManualCreate: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        InputCard(
            input = uiState.input,
            isLoading = uiState.isLoading,
            onInputChange = viewModel::onInputChange,
            onParse = viewModel::parse
        )
        uiState.error?.let { error ->
            ErrorCard(
                message = error,
                onManualCreate = onManualCreate,
                onRetry = viewModel::parse
            )
        }
        uiState.draft?.let { draft ->
            DraftCard(
                draft = draft,
                categories = categories,
                onTitleChange = viewModel::onDraftTitleChange,
                onDescriptionChange = viewModel::onDraftDescriptionChange,
                onCategoryChange = viewModel::onDraftCategoryChange,
                onPriorityChange = viewModel::onDraftPriorityChange,
                onDueAtChange = viewModel::onDraftDueAtChange,
                onRemindAtChange = viewModel::onDraftRemindAtChange,
                onCreateCategory = viewModel::onCreateDraftCategory,
                onDismiss = viewModel::dismissDraft,
                onSave = viewModel::saveDraft
            )
        }
    }
}

@Composable
private fun ManageTab(
    uiState: AiUiState,
    onManageInputChange: (String) -> Unit,
    onManage: () -> Unit,
    onDismissManageError: () -> Unit,
    onConfirmOperation: () -> Unit,
    onDismissOperation: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ManageInputCard(
            manageInput = uiState.manageInput,
            isManaging = uiState.isManaging,
            onManageInputChange = onManageInputChange,
            onManage = onManage
        )
        uiState.manageError?.let { error ->
            ManageErrorCard(
                message = error,
                onRetry = onManage,
                onDismiss = onDismissManageError
            )
        }
        uiState.operation?.let { operation ->
            OperationCard(
                operation = operation,
                onDismiss = onDismissOperation,
                onConfirm = onConfirmOperation
            )
        }
    }
}

@Composable
private fun ManageInputCard(
    manageInput: String,
    isManaging: Boolean,
    onManageInputChange: (String) -> Unit,
    onManage: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AI 管理已有任务",
                style = MaterialTheme.typography.titleMedium
            )
            OutlinedTextField(
                value = manageInput,
                onValueChange = onManageInputChange,
                label = { Text("描述要对任务做什么") },
                placeholder = {
                    Text("把明天的 Java 实验改到后天下午三点，或删除英语作业，或把复习标记为完成。")
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (isManaging) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("AI 正在处理…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Button(
                    onClick = onManage,
                    enabled = manageInput.isNotBlank() && !isManaging,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("执行")
                }
            }
        }
    }
}

@Composable
private fun ManageErrorCard(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRetry) {
                    Text("重试")
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        }
    }
}

@Composable
private fun OperationCard(
    operation: TaskOperation,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "待确认操作（确认后才会修改任务）",
                style = MaterialTheme.typography.titleMedium
            )
            when (operation.action) {
                ManageAction.UPDATE -> {
                    val updated = operation.updated
                    if (updated != null) {
                        Text(
                            text = "修改任务：${operation.original.title}",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        buildDiffRows(operation.original, updated).forEach { (label, change) ->
                            Text(
                                text = "$label：$change",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                ManageAction.COMPLETE -> {
                    Text(
                        text = "将任务标记为已完成：${operation.original.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                ManageAction.DELETE -> {
                    Text(
                        text = "将删除任务：${operation.original.title}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "确认后任务将被删除，无法恢复",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
                Button(
                    onClick = onConfirm,
                    colors = if (operation.action == ManageAction.DELETE) {
                        ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    } else {
                        ButtonDefaults.buttonColors()
                    }
                ) {
                    Text(
                        when (operation.action) {
                            ManageAction.UPDATE -> "确认修改"
                            ManageAction.COMPLETE -> "确认完成"
                            ManageAction.DELETE -> "确认删除"
                        }
                    )
                }
            }
        }
    }
}

/** 只生成实际变化的字段，格式为「字段名 to 原值 → 新值」 */
private fun buildDiffRows(original: Task, updated: Task): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    if (original.title != updated.title) {
        rows += "标题" to "${original.title} → ${updated.title}"
    }
    if (original.description != updated.description) {
        rows += "描述" to "${original.description.ifEmpty { "（空）" }} → ${updated.description.ifEmpty { "（空）" }}"
    }
    if (original.category != updated.category) {
        rows += "分类" to "${original.category} → ${updated.category}"
    }
    if (original.priority != updated.priority) {
        rows += "优先级" to "${original.priority.label} → ${updated.priority.label}"
    }
    if (original.dueAt != updated.dueAt) {
        rows += "截止时间" to "${TimeUtils.formatFull(original.dueAt)} → ${TimeUtils.formatFull(updated.dueAt)}"
    }
    if (original.remindAt != updated.remindAt) {
        rows += "提醒时间" to "${TimeUtils.formatFull(original.remindAt)} → ${TimeUtils.formatFull(updated.remindAt)}"
    }
    return rows
}

@Composable
private fun PlanTab(
    planInput: String,
    isPlanning: Boolean,
    suggestion: PlanSuggestion?,
    planError: String?,
    onPlanInputChange: (String) -> Unit,
    onPlan: () -> Unit,
    onAdopt: () -> Unit,
    onIgnore: () -> Unit
) {
    var showAdoptDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PlanInputCard(
            planInput = planInput,
            isPlanning = isPlanning,
            onPlanInputChange = onPlanInputChange,
            onPlan = onPlan
        )
        planError?.let { error ->
            PlanErrorCard(message = error, onRetry = onPlan)
        }
        suggestion?.let { current ->
            PlanSuggestionCard(
                suggestion = current,
                onIgnore = {
                    showAdoptDialog = false
                    onIgnore()
                },
                onAdopt = { showAdoptDialog = true }
            )
        }
    }

    if (showAdoptDialog && suggestion != null && suggestion.items.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showAdoptDialog = false },
            title = { Text("采纳规划建议") },
            text = {
                Text(
                    "将创建 ${suggestion.items.size} 个新任务：截止时间为各时段结束时间，" +
                        "提醒时间为各时段开始时间，分类为“其他”，优先级为“中”。不会修改任何已有任务。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAdoptDialog = false
                        onAdopt()
                    }
                ) {
                    Text("确认创建")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdoptDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun PlanInputCard(
    planInput: String,
    isPlanning: Boolean,
    onPlanInputChange: (String) -> Unit,
    onPlan: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = planInput,
                onValueChange = onPlanInputChange,
                label = { Text("描述你要安排的任务") },
                placeholder = {
                    Text("我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间。")
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (isPlanning) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("AI 正在规划…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Button(
                    onClick = onPlan,
                    enabled = planInput.isNotBlank() && !isPlanning,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("生成规划")
                }
            }
        }
    }
}

@Composable
private fun PlanErrorCard(message: String, onRetry: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onRetry) {
                Text("重试")
            }
        }
    }
}

@Composable
private fun PlanSuggestionCard(
    suggestion: PlanSuggestion,
    onIgnore: () -> Unit,
    onAdopt: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "规划建议（请确认后采纳）",
                style = MaterialTheme.typography.titleMedium
            )
            if (suggestion.note.isNotBlank()) {
                Text(
                    text = suggestion.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            suggestion.items.forEach { item ->
                PlanItemRow(item)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onIgnore) {
                    Text("忽略")
                }
                if (suggestion.items.isNotEmpty()) {
                    Button(onClick = onAdopt) {
                        Text("采纳")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanItemRow(item: PlanItem) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = formatTimeRange(item.startAt, item.endAt),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
        if (item.reason.isNotBlank()) {
            Text(
                text = item.reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val TIME_ONLY_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

private fun formatTimeRange(startAt: LocalDateTime, endAt: LocalDateTime): String =
    if (startAt.toLocalDate() == endAt.toLocalDate()) {
        "${startAt.format(TIME_ONLY_FORMATTER)} – ${endAt.format(TIME_ONLY_FORMATTER)}"
    } else {
        "${TimeUtils.formatFull(startAt)} – ${TimeUtils.formatFull(endAt)}"
    }

@Composable
private fun UnconfiguredCard(onManualCreate: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AI 服务未配置：请在 local.properties 中填写 AI_BASE_URL、AI_API_KEY、AI_MODEL 后重新构建。你仍然可以手动创建任务。",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onManualCreate) {
                Text("手动创建任务")
            }
        }
    }
}

@Composable
private fun InputCard(
    input: String,
    isLoading: Boolean,
    onInputChange: (String) -> Unit,
    onParse: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                label = { Text("用自然语言描述任务") },
                placeholder = {
                    Text("明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我。")
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("AI 正在解析…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Button(
                    onClick = onParse,
                    enabled = input.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("解析")
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onManualCreate: () -> Unit,
    onRetry: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onManualCreate) {
                    Text("手动创建任务")
                }
                TextButton(onClick = onRetry) {
                    Text("重试")
                }
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: ParsedTaskDraft,
    categories: List<String>,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onPriorityChange: (Priority) -> Unit,
    onDueAtChange: (LocalDateTime?) -> Unit,
    onRemindAtChange: (LocalDateTime?) -> Unit,
    onCreateCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "解析结果（请确认后保存）",
                style = MaterialTheme.typography.titleMedium
            )
            if (draft.needsConfirmation) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "需要确认：${draft.clarification}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            OutlinedTextField(
                value = draft.title,
                onValueChange = onTitleChange,
                label = { Text("任务标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = onDescriptionChange,
                label = { Text("描述") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "分类",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategorySelector(
                    categories = categories,
                    selected = draft.category,
                    onSelect = onCategoryChange,
                    onCreateCategory = onCreateCategory
                )
            }
            PrioritySelector(
                selected = draft.priority,
                onSelect = onPriorityChange
            )
            DateTimeField(
                label = "截止时间",
                value = draft.dueAt,
                onChange = onDueAtChange
            )
            DateTimeField(
                label = "提醒时间",
                value = draft.remindAt,
                onChange = onRemindAtChange
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("放弃")
                }
                Button(onClick = onSave) {
                    Text("确认保存")
                }
            }
        }
    }
}
