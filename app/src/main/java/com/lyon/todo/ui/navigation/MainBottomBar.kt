package com.lyon.todo.ui.navigation

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lyon.todo.R
import com.lyon.todo.ui.theme.AppSizes

/**
 * 底部导航栏：仅保留「首页」和「AI 助手」两个一级页面 Tab。
 * 新建任务入口已移到首页右下角的 FAB（见 HomeScreen）。
 */
@Composable
fun MainBottomBar(
    currentRoute: String?,
    onHomeClick: () -> Unit,
    onAiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        NavigationBarItem(
            selected = currentRoute == Routes.HOME,
            onClick = onHomeClick,
            icon = { Icon(Icons.Default.Home, contentDescription = "首页") },
            label = { Text("首页", style = MaterialTheme.typography.labelMedium) },
            colors = itemColors
        )
        NavigationBarItem(
            selected = currentRoute == Routes.AI,
            onClick = onAiClick,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_auto_awesome),
                    contentDescription = "AI 助手",
                    modifier = Modifier.size(AppSizes.navIcon)
                )
            },
            label = { Text("AI 助手", style = MaterialTheme.typography.labelMedium) },
            colors = itemColors
        )
    }
}
