package com.lyon.todo.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lyon.todo.ui.ai.AiAssistantScreen
import com.lyon.todo.ui.detail.TaskDetailScreen
import com.lyon.todo.ui.editor.TaskEditorScreen
import com.lyon.todo.ui.home.HomeScreen

object Routes {
    const val HOME = "home"
    const val EDITOR = "editor?taskId={taskId}"
    fun editor(taskId: Long = -1L) = "editor?taskId=$taskId"   // -1 = 新建
    const val DETAIL = "detail/{taskId}"
    fun detail(taskId: Long) = "detail/$taskId"
    const val AI = "ai"
}

@Composable
fun AppNavHost(
    pendingTaskId: Long? = null,
    onPendingTaskHandled: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    // 通知点击/查看的一次性导航：冷启动先经过首页再压栈详情，消费后立即清空
    LaunchedEffect(pendingTaskId) {
        val taskId = pendingTaskId ?: return@LaunchedEffect
        navController.navigate(Routes.detail(taskId)) { launchSingleTop = true }
        onPendingTaskHandled()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // 白名单：只有两个一级页面显示底栏，编辑页/详情页全屏
    val showBottomBar = currentRoute == Routes.HOME || currentRoute == Routes.AI

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // 内层页面自带 TopAppBar 处理状态栏 inset，这里关闭默认 inset 避免顶部双倍留白
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                MainBottomBar(
                    currentRoute = currentRoute,
                    onHomeClick = { navigateToTab(Routes.HOME) },
                    onAddClick = { navController.navigate(Routes.editor()) },
                    onAiClick = { navigateToTab(Routes.AI) }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onTaskClick = { taskId -> navController.navigate(Routes.detail(taskId)) }
                )
            }
            composable(Routes.AI) {
                AiAssistantScreen(
                    onManualCreate = { navController.navigate(Routes.editor()) },
                    onSaved = { navigateToTab(Routes.HOME) }
                )
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(
                    navArgument("taskId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    }
                )
            ) {
                TaskEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(
                    navArgument("taskId") { type = NavType.LongType }
                )
            ) {
                TaskDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { taskId -> navController.navigate(Routes.editor(taskId)) }
                )
            }
        }
    }
}
