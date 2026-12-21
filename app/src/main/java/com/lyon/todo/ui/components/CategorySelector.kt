package com.lyon.todo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme

private const val MAX_CATEGORY_LENGTH = 10

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorySelector(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onCreateCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.group),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
    ) {
        categories.forEach { category ->
            FilterChip(
                selected = category == selected,
                onClick = { onSelect(category) },
                label = { Text(category) }
            )
        }
        FilterChip(
            selected = false,
            onClick = { showDialog = true },
            label = { Text("+ 新建") }
        )
    }

    if (showDialog) {
        CreateCategoryDialog(
            existing = categories,
            onDismiss = { showDialog = false },
            onConfirm = { name ->
                onCreateCategory(name)
                showDialog = false
            }
        )
    }
}

@Composable
private fun CreateCategoryDialog(
    existing: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建分类") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = null
                },
                label = { Text("分类名称") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(message) } }
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = input.trim()
                error = when {
                    trimmed.isEmpty() -> "分类名称不能为空"
                    trimmed.length > MAX_CATEGORY_LENGTH -> "分类名称不能超过 $MAX_CATEGORY_LENGTH 个字"
                    trimmed in existing -> "该分类已存在"
                    else -> null
                }
                if (error == null) onConfirm(trimmed)
            }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Preview(showBackground = true)
@Composable
private fun CategorySelectorPreview() {
    ToDoTheme {
        CategorySelector(
            categories = Category.PRESETS,
            selected = Category.DEFAULT,
            onSelect = {},
            onCreateCategory = {}
        )
    }
}
