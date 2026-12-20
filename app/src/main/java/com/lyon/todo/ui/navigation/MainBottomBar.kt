package com.lyon.todo.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * 底部导航栏：首页 Tab / 中间 FAB「＋」/ AI 助手 Tab。
 * 只在首页与 AI 助手两个一级页面显示；中间按钮是操作入口而非 Tab。
 */
@Composable
fun MainBottomBar(
    currentRoute: String?,
    onHomeClick: () -> Unit,
    onAddClick: () -> Unit,
    onAiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        NavigationBarItem(
            selected = currentRoute == Routes.HOME,
            onClick = onHomeClick,
            icon = { Icon(Icons.Default.Home, contentDescription = "首页") },
            label = { Text("首页") }
        )
        Box(
            // 只用 weight 分宽度；不能加 fillMaxHeight()：Scaffold 的 bottomBar 以"整屏最大高度"
            // 测量子项，fillMaxHeight 会把底栏撑成全屏，图标会被垂直居中到屏幕中间
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = "新建任务")
            }
        }
        NavigationBarItem(
            selected = currentRoute == Routes.AI,
            onClick = onAiClick,
            icon = { Icon(Icons.Default.Star, contentDescription = "AI 助手") },
            label = { Text("AI 助手") }
        )
    }
}
