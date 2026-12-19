package com.lyon.todo.ui.editor

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.ui.components.CategorySelector
import com.lyon.todo.ui.components.DateTimeField
import com.lyon.todo.ui.components.PrioritySelector
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditorScreen(
    onBack: () -> Unit,
    viewModel: TaskEditorViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val exactAlarmAllowed by viewModel.exactAlarmAllowed.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // 从系统设置返回页面时刷新权限状态：此时 onResume 比 LaunchedEffect(Unit) 可靠
    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissionState()
        onPauseOrDispose { }
    }

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (uiState.isEditMode) "编辑任务" else "新建任务") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = uiState.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text("标题") },
                singleLine = true,
                isError = uiState.error != null,
                supportingText = uiState.error?.let { message ->
                    { Text(message) }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = uiState.description,
                onValueChange = viewModel::onDescriptionChange,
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
                    selected = uiState.category,
                    onSelect = viewModel::onCategoryChange,
                    onCreateCategory = viewModel::onCreateCategory
                )
            }
            PrioritySelector(
                selected = uiState.priority,
                onSelect = viewModel::onPriorityChange
            )
            DateTimeField(
                label = "截止时间",
                value = uiState.dueAt,
                onChange = viewModel::onDueAtChange
            )
            DateTimeField(
                label = "提醒时间",
                value = uiState.remindAt,
                onChange = viewModel::onRemindAtChange
            )
            ReminderHints(
                remindAt = uiState.remindAt,
                exactAlarmAllowed = exactAlarmAllowed,
                onOpenExactAlarmSettings = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val intent = Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}")
                        )
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            // 个别系统没有该设置页：保持提示即可，不崩溃
                        }
                    }
                }
            )
            Button(
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存")
            }
        }
    }
}

/**
 * 两条互不排斥的提示：时间已过、无精确闹钟权限。
 * 只做提示，不阻塞保存——调度由 Repository 决定。
 */
@Composable
private fun ReminderHints(
    remindAt: LocalDateTime?,
    exactAlarmAllowed: Boolean,
    onOpenExactAlarmSettings: () -> Unit
) {
    if (remindAt == null) return

    // 重组时重新取值：页面停留期间时间会流逝，提示需要随之刷新
    val isPast = remindAt.isBefore(LocalDateTime.now())
    val needExactPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmAllowed
    if (!isPast && !needExactPermission) return

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (isPast) {
            Text(
                text = "提醒时间已过，保存后不会触发提醒",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (needExactPermission) {
            Text(
                text = "未授予精确闹钟权限，提醒可能延迟几分钟",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = onOpenExactAlarmSettings) {
                Text("去授权")
            }
        }
    }
}
