package com.lyon.todo.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: TaskDetailViewModel = viewModel()
) {
    val task by viewModel.task.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(deleted) {
        if (deleted) onBack()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "任务详情",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            val currentTask = task
            if (!deleted && currentTask != null) {
                DetailActionBar(
                    onEdit = { onEdit(currentTask.id) },
                    onDelete = { showDeleteDialog = true }
                )
            }
        }
    ) { innerPadding ->
        val currentTask = task
        when {
            // 删除后等待返回，避免闪现"任务不存在"空态
            deleted -> Unit
            currentTask == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(AppSpacing.pageHorizontal),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
                    ) {
                        Text("任务不存在或已被删除", style = MaterialTheme.typography.bodyLarge)
                        OutlinedButton(onClick = onBack) { Text("返回") }
                    }
                }
            }
            else -> DetailContent(
                task = currentTask,
                onSetStatus = viewModel::setStatus,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }

    val currentTask = task
    if (showDeleteDialog && currentTask != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("删除任务") },
            text = { Text("确定要删除「${currentTask.title}」吗？此操作无法撤销。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete()
                }) {
                    Text("确认", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

/**
 * 详情内容：第一张卡片展示标题与描述（描述为空不显示），
 * 第二张卡片以「左侧名称、右侧内容」展示状态、分类、优先级、截止时间、提醒时间。
 */
@Composable
private fun DetailContent(
    task: Task,
    onSetStatus: (TaskStatus) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(AppSpacing.pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.section)
    ) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.pageHorizontal),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(AppSpacing.pageHorizontal),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.itemPadding)
            ) {
                StatusRow(selected = task.status, onSelect = onSetStatus)
                DetailRow(label = "分类", value = task.category)
                DetailRow(label = "优先级", value = task.priority.label)
                DetailRow(label = "截止时间", value = TimeUtils.formatFull(task.dueAt))
                DetailRow(label = "提醒时间", value = TimeUtils.formatFull(task.remindAt))
            }
        }
    }
}

/** 底部操作栏：样式与 TaskSaveBar 一致，「删除」为 error 色文字按钮，「编辑」为主按钮 */
@Composable
private fun DetailActionBar(
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.pageHorizontal, vertical = AppSpacing.itemPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.group)
        ) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.heightIn(min = AppSizes.minTouchTarget)
            ) {
                Text(
                    text = "删除",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error
                )
            }
            Button(
                onClick = onEdit,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = AppSizes.minTouchTarget)
            ) {
                Text(
                    text = "编辑",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusRow(
    selected: TaskStatus,
    onSelect: (TaskStatus) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "状态",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f)
        )
        FlowRow(
            modifier = Modifier.weight(0.7f),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.group),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
        ) {
            TaskStatus.entries.forEach { status ->
                FilterChip(
                    selected = status == selected,
                    onClick = { onSelect(status) },
                    label = {
                        Text(
                            text = status.label,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.3f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.7f)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailContentPreview() {
    ToDoTheme {
        DetailContent(
            task = Task(
                id = 1L,
                title = "完成 Java 实验报告",
                description = "整理实验数据并撰写总结",
                category = "学习",
                priority = Priority.HIGH,
                dueAt = LocalDateTime.now().plusDays(1),
                remindAt = LocalDateTime.now().plusHours(2)
            ),
            onSetStatus = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DetailActionBarPreview() {
    ToDoTheme {
        DetailActionBar(onEdit = {}, onDelete = {})
    }
}
