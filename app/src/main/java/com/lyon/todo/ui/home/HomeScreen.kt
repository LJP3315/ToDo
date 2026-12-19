package com.lyon.todo.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.model.Task
import com.lyon.todo.ui.theme.ToDoTheme

@Composable
fun HomeScreen(
    onAddTask: () -> Unit,
    onTaskClick: (Long) -> Unit,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(
        uiState = uiState,
        onAddTask = onAddTask,
        onTaskClick = onTaskClick,
        onOpenAi = onOpenAi,
        onToggleComplete = viewModel::toggleComplete,
        onStatusFilterChange = viewModel::setStatusFilter,
        onCategoryFilterChange = viewModel::setCategoryFilter,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HomeContent(
    uiState: HomeUiState,
    onAddTask: () -> Unit,
    onTaskClick: (Long) -> Unit,
    onOpenAi: () -> Unit,
    onToggleComplete: (Task) -> Unit,
    onStatusFilterChange: (StatusFilter) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("我的任务") },
                actions = {
                    TextButton(onClick = onOpenAi) {
                        Text("AI 助手")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTask) {
                Icon(Icons.Default.Add, contentDescription = "新建任务")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            FilterBar {
                FilterChip(
                    selected = uiState.categoryFilter == null,
                    onClick = { onCategoryFilterChange(null) },
                    label = { Text("全部分类") }
                )
                uiState.categories.forEach { category ->
                    FilterChip(
                        selected = uiState.categoryFilter == category,
                        onClick = { onCategoryFilterChange(category) },
                        label = { Text(category) }
                    )
                }
            }
            FilterBar {
                StatusFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = uiState.statusFilter == filter,
                        onClick = { onStatusFilterChange(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }
            TaskListContent(
                uiState = uiState,
                onTaskClick = onTaskClick,
                onToggleComplete = onToggleComplete,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterBar(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
private fun TaskListContent(
    uiState: HomeUiState,
    onTaskClick: (Long) -> Unit,
    onToggleComplete: (Task) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEmpty = if (uiState.statusFilter == StatusFilter.ALL) {
        uiState.sections.isEmpty()
    } else {
        uiState.flatTasks.isEmpty()
    }

    if (isEmpty) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (uiState.hasAnyTask) "没有符合条件的任务" else "暂无任务",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (uiState.statusFilter == StatusFilter.ALL) {
            uiState.sections.forEach { section ->
                item(key = "header-${section.group.name}") {
                    Text(
                        text = "${section.group.label}（${section.tasks.size}）",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(section.tasks, key = { it.id }) { task ->
                    TaskItem(
                        task = task,
                        onToggleComplete = onToggleComplete,
                        onClick = { onTaskClick(task.id) }
                    )
                }
            }
        } else {
            items(uiState.flatTasks, key = { it.id }) { task ->
                TaskItem(
                    task = task,
                    onToggleComplete = onToggleComplete,
                    onClick = { onTaskClick(task.id) }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeContentPreview() {
    ToDoTheme {
        HomeContent(
            uiState = HomeUiState(
                sections = listOf(
                    TaskSection(
                        group = TaskGroup.TODAY,
                        tasks = listOf(Task(id = 1L, title = "示例任务", category = "学习"))
                    )
                ),
                categories = listOf("学习", "工作", "生活", "其他"),
                hasAnyTask = true
            ),
            onAddTask = {},
            onTaskClick = {},
            onOpenAi = {},
            onToggleComplete = {},
            onStatusFilterChange = {},
            onCategoryFilterChange = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeContentEmptyPreview() {
    ToDoTheme {
        HomeContent(
            uiState = HomeUiState(),
            onAddTask = {},
            onTaskClick = {},
            onOpenAi = {},
            onToggleComplete = {},
            onStatusFilterChange = {},
            onCategoryFilterChange = {}
        )
    }
}
