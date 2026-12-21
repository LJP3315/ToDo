package com.lyon.todo.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime

/**
 * 首页任务卡片：复选框 + 标题 + 一行副信息（分类、截止时间、仅高/低优先级标记）。
 * 不显示任务状态；无截止时间时不显示时间。
 */
@Composable
fun TaskItem(
    task: Task,
    onToggleComplete: (Task) -> Unit,
    onClick: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDone = task.status == TaskStatus.DONE
    val isOverdue = task.isOverdue()

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        // 点击事件放在卡片内部，水波纹会被卡片圆角裁剪
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick(task) }
                .padding(
                    start = AppSpacing.tight,
                    end = AppSpacing.pageHorizontal,
                    top = AppSpacing.tight,
                    bottom = AppSpacing.tight
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isDone,
                onCheckedChange = { onToggleComplete(task) }
            )
            Spacer(modifier = Modifier.width(AppSpacing.tight))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.tight)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (isDone) TextDecoration.LineThrough else null,
                    color = if (isDone) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                TaskMetaRow(task = task, isOverdue = isOverdue)
            }
        }
    }
}

@Composable
private fun TaskMetaRow(
    task: Task,
    isOverdue: Boolean,
    modifier: Modifier = Modifier
) {
    val metaColor = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = task.category,
                style = MaterialTheme.typography.bodySmall,
                color = metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            task.dueAt?.let { dueAt ->
                Text(
                    text = " · ",
                    style = MaterialTheme.typography.bodySmall,
                    color = metaColor
                )
                Text(
                    text = TimeUtils.formatDateTime(dueAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverdue) MaterialTheme.colorScheme.error else metaColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
        if (task.priority != Priority.MEDIUM) {
            Spacer(modifier = Modifier.width(AppSpacing.group))
            PriorityIndicator(priority = task.priority)
        }
    }
}

/** 优先级标记：仅高、低显示，小色点 + 文字（不只依赖颜色区分） */
@Composable
private fun PriorityIndicator(
    priority: Priority,
    modifier: Modifier = Modifier
) {
    val dotColor = when (priority) {
        Priority.HIGH -> MaterialTheme.colorScheme.error
        Priority.LOW -> MaterialTheme.colorScheme.primary
        Priority.MEDIUM -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.tight)
    ) {
        Box(
            modifier = Modifier
                .size(AppSizes.priorityDot)
                .background(color = dotColor, shape = CircleShape)
        )
        Text(
            text = priority.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun TaskItemPreview() {
    ToDoTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(AppSpacing.pageHorizontal),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
            ) {
                TaskItem(
                    task = Task(
                        id = 1L,
                        title = "完成 Java 实验报告",
                        category = "学习",
                        priority = Priority.HIGH,
                        dueAt = LocalDateTime.now().plusDays(1)
                    ),
                    onToggleComplete = {},
                    onClick = {}
                )
                TaskItem(
                    task = Task(
                        id = 2L,
                        title = "整理会议纪要",
                        category = "工作",
                        priority = Priority.MEDIUM
                    ),
                    onToggleComplete = {},
                    onClick = {}
                )
                TaskItem(
                    task = Task(
                        id = 3L,
                        title = "背英语单词",
                        category = "学习",
                        priority = Priority.LOW,
                        dueAt = LocalDateTime.now().plusDays(2),
                        status = TaskStatus.DONE
                    ),
                    onToggleComplete = {},
                    onClick = {}
                )
            }
        }
    }
}
