package com.lyon.todo.ui.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.ui.components.TaskForm
import com.lyon.todo.ui.components.TaskSaveBar
import com.lyon.todo.ui.components.canScheduleExactAlarms
import com.lyon.todo.ui.components.openExactAlarmSettings

/**
 * AI 解析确认页：全屏表单，复用 TaskForm。
 * 与 AI 助手页共用同一个 AiViewModel 实例（由 AppNavHost 提供），
 * 因此返回后 AI 页的输入内容保持不变。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiConfirmScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // AiViewModel 没有权限状态流，这里在页面恢复时直接读取系统状态
    var exactAlarmAllowed by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    var exiting by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        exactAlarmAllowed = canScheduleExactAlarms(context)
        onPauseOrDispose { }
    }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            viewModel.consumeSaved()
            onSaved()
        }
    }

    // 返回 AI 页：清空草稿与错误，否则 AI 页会因 draft 仍存在而立即再次跳转
    val leaveConfirm: () -> Unit = {
        if (!exiting) {
            exiting = true
            viewModel.dismissDraft()
            viewModel.dismissError()
            onBack()
        }
    }

    // 进程被回收后重建时草稿可能已丢失：直接返回，避免空白页
    LaunchedEffect(uiState.draft, uiState.saved) {
        if (uiState.draft == null && !uiState.saved) {
            leaveConfirm()
        }
    }

    BackHandler(onBack = leaveConfirm)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "确认任务",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = leaveConfirm) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            TaskSaveBar(
                text = "保存任务",
                onClick = viewModel::saveDraft
            )
        }
    ) { innerPadding ->
        val draft = uiState.draft
        if (draft != null) {
            TaskForm(
                title = draft.title,
                description = draft.description,
                category = draft.category,
                categories = categories,
                priority = draft.priority,
                dueAt = draft.dueAt,
                remindAt = draft.remindAt,
                onTitleChange = { value ->
                    // onDraftTitleChange 不会清错误，这里手动清掉标题必填提示
                    if (uiState.error != null) viewModel.dismissError()
                    viewModel.onDraftTitleChange(value)
                },
                onDescriptionChange = viewModel::onDraftDescriptionChange,
                onCategoryChange = viewModel::onDraftCategoryChange,
                onCreateCategory = viewModel::onCreateDraftCategory,
                onPriorityChange = viewModel::onDraftPriorityChange,
                onDueAtChange = viewModel::onDraftDueAtChange,
                onRemindAtChange = viewModel::onDraftRemindAtChange,
                modifier = Modifier.padding(innerPadding),
                titleError = uiState.error,
                confirmationNote = draft.clarification.takeIf {
                    draft.needsConfirmation && it.isNotBlank()
                },
                exactAlarmAllowed = exactAlarmAllowed,
                onOpenExactAlarmSettings = { openExactAlarmSettings(context) }
            )
        }
    }
}
