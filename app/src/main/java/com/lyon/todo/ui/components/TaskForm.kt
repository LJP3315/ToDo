package com.lyon.todo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme
import java.time.LocalDateTime

/**
 * 新建任务、编辑任务、AI 解析确认三处共用的无状态表单。
 * 只负责展示与回调，不持有业务状态；顶栏、底部保存栏与键盘避让由外层 Scaffold 负责。
 */
@Composable
fun TaskForm(
    title: String,
    description: String,
    category: String,
    categories: List<String>,
    priority: Priority,
    dueAt: LocalDateTime?,
    remindAt: LocalDateTime?,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onCreateCategory: (String) -> Unit,
    onPriorityChange: (Priority) -> Unit,
    onDueAtChange: (LocalDateTime?) -> Unit,
    onRemindAtChange: (LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier,
    titleError: String? = null,
    confirmationNote: String? = null,
    exactAlarmAllowed: Boolean = true,
    onOpenExactAlarmSettings: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.pageHorizontal, vertical = AppSpacing.pageHorizontal),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.section)
    ) {
        if (!confirmationNote.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "需要确认：$confirmationNote",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(AppSpacing.itemPadding)
                )
            }
        }
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("标题") },
            singleLine = true,
            isError = titleError != null,
            supportingText = titleError?.let { message -> { Text(message) } },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description,
            onValueChange = onDescriptionChange,
            label = { Text("描述") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
        FormSection(title = "分类") {
            CategorySelector(
                categories = categories,
                selected = category,
                onSelect = onCategoryChange,
                onCreateCategory = onCreateCategory
            )
        }
        FormSection(title = "优先级") {
            PrioritySelector(
                selected = priority,
                onSelect = onPriorityChange
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.group)) {
            TaskTimeCard(
                dueAt = dueAt,
                remindAt = remindAt,
                onDueAtChange = onDueAtChange,
                onRemindAtChange = onRemindAtChange
            )
            if (remindAt != null && !exactAlarmAllowed) {
                ExactAlarmHint(onOpenExactAlarmSettings = onOpenExactAlarmSettings)
            }
        }
    }
}

@Composable
private fun FormSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.group)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

/** 精确闹钟权限提示：只做提示，不阻塞保存——调度由 Repository 决定 */
@Composable
private fun ExactAlarmHint(
    onOpenExactAlarmSettings: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.tight)) {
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

@Preview(showBackground = true)
@Composable
private fun TaskFormPreview() {
    ToDoTheme {
        var title by remember { mutableStateOf("完成 Java 实验报告") }
        var description by remember { mutableStateOf("整理实验数据并撰写总结") }
        var category by remember { mutableStateOf("学习") }
        var priority by remember { mutableStateOf(Priority.HIGH) }
        var dueAt by remember { mutableStateOf<LocalDateTime?>(LocalDateTime.now().plusDays(1)) }
        var remindAt by remember { mutableStateOf<LocalDateTime?>(null) }
        TaskForm(
            title = title,
            description = description,
            category = category,
            categories = Category.PRESETS,
            priority = priority,
            dueAt = dueAt,
            remindAt = remindAt,
            onTitleChange = { title = it },
            onDescriptionChange = { description = it },
            onCategoryChange = { category = it },
            onCreateCategory = { category = it },
            onPriorityChange = { priority = it },
            onDueAtChange = { dueAt = it },
            onRemindAtChange = { remindAt = it }
        )
    }
}
