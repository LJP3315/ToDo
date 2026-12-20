package com.lyon.todo.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.model.Category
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
        onToggleGroup = viewModel::toggleGroupCollapsed,
        onDeleteCategory = viewModel::deleteCategory,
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
    onToggleGroup: (TaskGroup) -> Unit,
    onDeleteCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var categoriesExpanded by rememberSaveable { mutableStateOf(true) }
    var statusExpanded by rememberSaveable { mutableStateOf(true) }
    var showManageCategories by remember { mutableStateOf(false) }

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
            CollapsibleFilterBar(
                title = "分类",
                expanded = categoriesExpanded,
                onToggleExpanded = { categoriesExpanded = !categoriesExpanded },
                action = {
                    TextButton(onClick = { showManageCategories = true }) {
                        Text("管理")
                    }
                }
            ) {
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
            CollapsibleFilterBar(
                title = "状态",
                expanded = statusExpanded,
                onToggleExpanded = { statusExpanded = !statusExpanded }
            ) {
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
                onToggleGroup = onToggleGroup,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showManageCategories) {
        CategoryManageDialog(
            categories = uiState.categories,
            onDeleteCategory = onDeleteCategory,
            onDismiss = { showManageCategories = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollapsibleFilterBar(
    title: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.weight(1f))
            action?.invoke()
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.KeyboardArrowUp
                } else {
                    Icons.Default.KeyboardArrowDown
                },
                contentDescription = if (expanded) "收起$title" else "展开$title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun CategoryManageDialog(
    categories: List<String>,
    onDeleteCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    // 预设分类固定不可删，只列出用户自己创建的分类
    val customCategories = categories.filterNot { Category.isPreset(it) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("管理分类") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "预设分类不可删除；删除自定义分类后，该分类下的任务将归入「${Category.DEFAULT}」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (customCategories.isEmpty()) {
                    Text(
                        text = "暂无自定义分类",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    customCategories.forEach { name ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { pendingDelete = name }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "删除分类$name",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除分类") },
            text = {
                Text("确定要删除分类「$target」吗？该分类下的任务将归入「${Category.DEFAULT}」。")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteCategory(target)
                    pendingDelete = null
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun TaskListContent(
    uiState: HomeUiState,
    onTaskClick: (Long) -> Unit,
    onToggleComplete: (Task) -> Unit,
    onToggleGroup: (TaskGroup) -> Unit,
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
                val isCollapsed = section.group in uiState.collapsedGroups
                item(key = "header-${section.group.name}") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleGroup(section.group) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCollapsed) {
                                Icons.Default.KeyboardArrowRight
                            } else {
                                Icons.Default.KeyboardArrowDown
                            },
                            contentDescription = if (isCollapsed) {
                                "展开${section.group.label}"
                            } else {
                                "折叠${section.group.label}"
                            },
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${section.group.label}（${section.tasks.size}）",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (!isCollapsed) {
                    items(section.tasks, key = { it.id }) { task ->
                        TaskItem(
                            task = task,
                            onToggleComplete = onToggleComplete,
                            onClick = { onTaskClick(task.id) }
                        )
                    }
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
            onCategoryFilterChange = {},
            onToggleGroup = {},
            onDeleteCategory = {}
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
            onCategoryFilterChange = {},
            onToggleGroup = {},
            onDeleteCategory = {}
        )
    }
}
