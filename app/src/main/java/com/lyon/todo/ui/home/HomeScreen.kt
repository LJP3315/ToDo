package com.lyon.todo.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme
import java.time.LocalDateTime

@Composable
fun HomeScreen(
    onTaskClick: (Long) -> Unit,
    onAddTask: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeContent(
        uiState = uiState,
        onTaskClick = onTaskClick,
        onAddTask = onAddTask,
        onToggleComplete = viewModel::toggleComplete,
        onCategoryFilterChange = viewModel::setCategoryFilter,
        onToggleGroup = viewModel::toggleGroupCollapsed,
        onDeleteCategory = viewModel::deleteCategory,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    uiState: HomeUiState,
    onTaskClick: (Long) -> Unit,
    onAddTask: () -> Unit,
    onToggleComplete: (Task) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onToggleGroup: (TaskGroup) -> Unit,
    onDeleteCategory: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showManageCategories by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "我的任务",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showManageCategories = true }) {
                            Text(
                                text = "管理分类",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTask,
                shape = MaterialTheme.shapes.extraLarge,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新建任务"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            CategoryFilterRow(
                categories = uiState.categories,
                selectedCategory = uiState.categoryFilter,
                onCategorySelect = onCategoryFilterChange
            )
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

/** 分类筛选：单独一行全宽 LazyRow，分类较多时可横向滑动 */
@Composable
private fun CategoryFilterRow(
    categories: List<String>,
    selectedCategory: String?,
    onCategorySelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.pageHorizontal,
            vertical = AppSpacing.group
        ),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.group)
    ) {
        item(key = "category-all") {
            CategoryChip(
                label = "全部",
                selected = selectedCategory == null,
                onClick = { onCategorySelect(null) }
            )
        }
        items(categories, key = { "category-$it" }) { category ->
            CategoryChip(
                label = category,
                selected = selectedCategory == category,
                onClick = { onCategorySelect(category) }
            )
        }
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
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
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.tight)) {
                Text(
                    text = "预设分类不可删除；删除自定义分类后，该分类下的任务将归入「${Category.DEFAULT}」。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (customCategories.isEmpty()) {
                    Text(
                        text = "暂无自定义分类",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = AppSpacing.group)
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
    // ViewModel 已按 TaskGroup 顺序输出（已逾期在前）；这里再做一次稳定排序，
    // 确保「已逾期」分组始终置顶，其余分组保持原有顺序。
    val sections = remember(uiState.sections) {
        uiState.sections.sortedBy { if (it.group == TaskGroup.OVERDUE) 0 else 1 }
    }

    if (sections.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(AppSpacing.pageHorizontal),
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
        contentPadding = PaddingValues(
            start = AppSpacing.pageHorizontal,
            end = AppSpacing.pageHorizontal,
            top = AppSpacing.pageHorizontal,
            bottom = AppSizes.fabClearance
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
    ) {
        sections.forEach { section ->
            val isCollapsed = section.group in uiState.collapsedGroups
            item(key = "header-${section.group.name}") {
                GroupHeader(
                    group = section.group,
                    count = section.tasks.size,
                    collapsed = isCollapsed,
                    onClick = { onToggleGroup(section.group) }
                )
            }
            if (!isCollapsed) {
                items(section.tasks, key = { "task-${it.id}" }) { task ->
                    TaskItem(
                        task = task,
                        onToggleComplete = onToggleComplete,
                        onClick = { onTaskClick(task.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(
    group: TaskGroup,
    count: Int,
    collapsed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (group == TaskGroup.OVERDUE) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppSizes.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(horizontal = AppSpacing.tight, vertical = AppSpacing.tight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (collapsed) {
                Icons.AutoMirrored.Filled.KeyboardArrowRight
            } else {
                Icons.Default.KeyboardArrowDown
            },
            contentDescription = if (collapsed) "展开${group.label}" else "折叠${group.label}",
            tint = contentColor
        )
        Spacer(modifier = Modifier.width(AppSpacing.tight))
        Text(
            text = "${group.label}（$count）",
            style = MaterialTheme.typography.titleSmall,
            color = contentColor
        )
    }
}

private fun previewUiState(): HomeUiState {
    val now = LocalDateTime.now()
    return HomeUiState(
        sections = listOf(
            TaskSection(
                group = TaskGroup.OVERDUE,
                tasks = listOf(
                    Task(
                        id = 1L,
                        title = "提交编译原理实验报告",
                        category = "学习",
                        priority = Priority.HIGH,
                        dueAt = now.minusHours(2)
                    )
                )
            ),
            TaskSection(
                group = TaskGroup.TODAY,
                tasks = listOf(
                    Task(
                        id = 2L,
                        title = "完成 Java 实验",
                        category = "学习",
                        priority = Priority.MEDIUM,
                        dueAt = now.plusHours(3)
                    ),
                    Task(
                        id = 3L,
                        title = "整理会议纪要",
                        category = "工作",
                        priority = Priority.LOW
                    )
                )
            ),
            TaskSection(
                group = TaskGroup.DONE,
                tasks = listOf(
                    Task(
                        id = 4L,
                        title = "背英语单词",
                        category = "学习",
                        status = TaskStatus.DONE,
                        completedAt = now.minusHours(1)
                    )
                )
            )
        ),
        categories = Category.PRESETS,
        hasAnyTask = true,
        collapsedGroups = setOf(TaskGroup.DONE)
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HomeContentPreview() {
    ToDoTheme {
        HomeContent(
            uiState = previewUiState(),
            onTaskClick = {},
            onAddTask = {},
            onToggleComplete = {},
            onCategoryFilterChange = {},
            onToggleGroup = {},
            onDeleteCategory = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun HomeContentEmptyPreview() {
    ToDoTheme {
        HomeContent(
            uiState = HomeUiState(categories = Category.PRESETS),
            onTaskClick = {},
            onAddTask = {},
            onToggleComplete = {},
            onCategoryFilterChange = {},
            onToggleGroup = {},
            onDeleteCategory = {}
        )
    }
}

@Preview(
    showBackground = true,
    widthDp = 360,
    heightDp = 720,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun HomeContentDarkPreview() {
    ToDoTheme {
        HomeContent(
            uiState = previewUiState(),
            onTaskClick = {},
            onAddTask = {},
            onToggleComplete = {},
            onCategoryFilterChange = {},
            onToggleGroup = {},
            onDeleteCategory = {}
        )
    }
}
