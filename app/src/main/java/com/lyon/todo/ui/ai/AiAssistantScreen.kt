package com.lyon.todo.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.R
import com.lyon.todo.data.remote.ManageAction
import com.lyon.todo.data.remote.PlanItem
import com.lyon.todo.data.remote.PlanSuggestion
import com.lyon.todo.data.remote.TaskOperation
import com.lyon.todo.model.Task
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    onManualCreate: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // 解析成功（draft 非空）后打开全屏确认页；确认页负责保存与消费结果
    LaunchedEffect(uiState.draft) {
        if (uiState.draft != null) onConfirm()
    }

    LaunchedEffect(uiState.message) {
        uiState.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "AI 助手",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // innerPadding 已含底部安全区，先消费掉，避免与 imePadding 叠加双倍底部留白
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (!uiState.isConfigured) {
                Column(
                    modifier = Modifier.padding(
                        start = AppSpacing.pageHorizontal,
                        end = AppSpacing.pageHorizontal,
                        top = AppSpacing.pageHorizontal
                    )
                ) {
                    UnconfiguredCard(onManualCreate = onManualCreate)
                }
            }
            PrimaryTabRow(
                selectedTabIndex = uiState.tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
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
    viewModel: AiViewModel,
    onManualCreate: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.pageHorizontal)
    ) {
        InputSurface(
            value = uiState.input,
            onValueChange = viewModel::onInputChange,
            placeholder = "明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我。",
            actionLabel = "解析",
            loadingText = "AI 正在解析…",
            isLoading = uiState.isLoading,
            onAction = viewModel::parse
        )
        uiState.error?.let { error ->
            Spacer(modifier = Modifier.height(AppSpacing.pageHorizontal))
            AiErrorCard(
                message = error,
                actions = listOf(
                    "手动创建任务" to onManualCreate,
                    "重试" to viewModel::parse
                )
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.section))
        ExampleSection(
            phrases = CREATE_EXAMPLES,
            onPhraseClick = viewModel::onInputChange
        )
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
            .padding(AppSpacing.pageHorizontal)
    ) {
        InputSurface(
            value = uiState.manageInput,
            onValueChange = onManageInputChange,
            placeholder = "把明天的 Java 实验改到后天下午三点，或删除英语作业，或把复习标记为完成。",
            actionLabel = "执行",
            loadingText = "AI 正在处理…",
            isLoading = uiState.isManaging,
            onAction = onManage
        )
        uiState.manageError?.let { error ->
            Spacer(modifier = Modifier.height(AppSpacing.pageHorizontal))
            AiErrorCard(
                message = error,
                actions = listOf(
                    "重试" to onManage,
                    "关闭" to onDismissManageError
                )
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.section))
        val operation = uiState.operation
        if (operation != null) {
            OperationCard(
                operation = operation,
                onDismiss = onDismissOperation,
                onConfirm = onConfirmOperation
            )
        } else {
            ExampleSection(
                phrases = MANAGE_EXAMPLES,
                onPhraseClick = onManageInputChange
            )
        }
    }
}

/**
 * AI 各标签页通用的错误卡片：错误文案 + 一排文字操作按钮。
 * 圆角、边框、背景沿用 OutlinedCard 默认值，与 TaskTimeCard 保持一致。
 */
@Composable
private fun AiErrorCard(
    message: String,
    actions: List<Pair<String, () -> Unit>>
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.tight)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.group)) {
                actions.forEach { (label, onClick) ->
                    TextButton(onClick = onClick) {
                        Text(label)
                    }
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
            modifier = Modifier.padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemPadding)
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
            .padding(AppSpacing.pageHorizontal)
    ) {
        InputSurface(
            value = planInput,
            onValueChange = onPlanInputChange,
            placeholder = "我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间。",
            actionLabel = "生成规划",
            loadingText = "AI 正在规划…",
            isLoading = isPlanning,
            onAction = onPlan
        )
        planError?.let { error ->
            Spacer(modifier = Modifier.height(AppSpacing.pageHorizontal))
            AiErrorCard(
                message = error,
                actions = listOf("重试" to onPlan)
            )
        }
        Spacer(modifier = Modifier.height(AppSpacing.section))
        val current = suggestion
        if (current != null) {
            PlanSuggestionCard(
                suggestion = current,
                onIgnore = {
                    showAdoptDialog = false
                    onIgnore()
                },
                onAdopt = { showAdoptDialog = true }
            )
        } else {
            ExampleSection(
                phrases = PLAN_EXAMPLES,
                onPhraseClick = onPlanInputChange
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
private fun PlanSuggestionCard(
    suggestion: PlanSuggestion,
    onIgnore: () -> Unit,
    onAdopt: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemPadding)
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
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.micro)) {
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
            modifier = Modifier.padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.itemPadding)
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

/**
 * 输入区：16dp 圆角、白色背景、1dp 浅色边框的 Surface，
 * 内部是无边框 TextField + 右下角「解析」小按钮（输入为空时禁用）。
 */
@Composable
private fun InputSurface(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    actionLabel: String,
    loadingText: String,
    isLoading: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(AppSizes.borderWidth, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.pageHorizontal)
        ) {
            TextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                textStyle = MaterialTheme.typography.bodyLarge,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(AppSizes.progressSize),
                        strokeWidth = AppSizes.progressStroke
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.group))
                    Text(
                        text = loadingText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FilledTonalButton(
                        onClick = onAction,
                        enabled = value.isNotBlank(),
                        contentPadding = PaddingValues(
                            horizontal = AppSpacing.pageHorizontal,
                            vertical = AppSpacing.group
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = null,
                            modifier = Modifier.size(AppSizes.iconSmall)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.tight))
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

/** 示例短语：点击后只填入上方输入框，不自动解析 */
@Composable
private fun ExampleSection(
    phrases: List<String>,
    onPhraseClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "试试这些示例",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(AppSpacing.group))
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.group)) {
            phrases.forEach { phrase ->
                ExampleItem(
                    phrase = phrase,
                    onClick = { onPhraseClick(phrase) }
                )
            }
        }
    }
}

@Composable
private fun ExampleItem(
    phrase: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.itemPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.group)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_auto_awesome),
                contentDescription = null,
                modifier = Modifier.size(AppSizes.iconSmall),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = phrase,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private val CREATE_EXAMPLES = listOf(
    "明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我",
    "后天上午十点前提交编译原理作业，分类学习",
    "今晚八点背英语单词，优先级低"
)

private val PLAN_EXAMPLES = listOf(
    "我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间",
    "这周末要写实验报告和复习高数，帮我规划到周六和周日",
    "下周有英语作业、Java 实验和实验报告三个截止任务，帮我安排时间"
)

private val MANAGE_EXAMPLES = listOf(
    "把明天的 Java 实验改到后天下午三点",
    "删除英语作业",
    "把复习标记为完成"
)

