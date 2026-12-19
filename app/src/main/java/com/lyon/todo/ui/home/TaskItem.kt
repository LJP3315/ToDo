package com.lyon.todo.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import com.lyon.todo.ui.theme.ToDoTheme
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime

@Composable
fun TaskItem(
    task: Task,
    onToggleComplete: (Task) -> Unit,
    onClick: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDone = task.status == TaskStatus.DONE
    val isOverdue = task.isOverdue()
    val variantColor = MaterialTheme.colorScheme.onSurfaceVariant
    val dueColor = if (isOverdue) MaterialTheme.colorScheme.error else variantColor

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick(task) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isDone,
                onCheckedChange = { onToggleComplete(task) }
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (isDone) TextDecoration.LineThrough else null,
                    color = if (isDone) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = variantColor)) { append(task.category) }
                        withStyle(SpanStyle(color = variantColor)) { append(" · ") }
                        withStyle(SpanStyle(color = priorityColor(task.priority))) {
                            append(task.priority.label)
                        }
                        withStyle(SpanStyle(color = variantColor)) {
                            append(" · ${task.status.label} · ")
                        }
                        if (isOverdue) {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) {
                                append("已逾期")
                            }
                            withStyle(SpanStyle(color = variantColor)) { append(" · ") }
                        }
                        withStyle(SpanStyle(color = dueColor)) {
                            append("截止：${TimeUtils.formatDateTime(task.dueAt)}")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun priorityColor(priority: Priority): Color = when (priority) {
    Priority.HIGH -> MaterialTheme.colorScheme.error
    Priority.MEDIUM -> MaterialTheme.colorScheme.tertiary
    Priority.LOW -> MaterialTheme.colorScheme.primary
}

@Preview(showBackground = true)
@Composable
private fun TaskItemPreview() {
    ToDoTheme {
        TaskItem(
            task = Task(
                id = 1L,
                title = "完成 Java 实验报告",
                category = "学习",
                priority = Priority.HIGH,
                dueAt = LocalDateTime.now().plusDays(1)
            ),
            onToggleComplete = {},
            onClick = {},
            modifier = Modifier.padding(16.dp)
        )
    }
}
