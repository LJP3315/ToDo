package com.lyon.todo.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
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
fun AppNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onAddTask = { navController.navigate(Routes.editor()) },
                onTaskClick = { taskId -> navController.navigate(Routes.detail(taskId)) },
                onOpenAi = { navController.navigate(Routes.AI) }
            )
        }
        composable(Routes.AI) {
            AiAssistantScreen(
                onBack = { navController.popBackStack() },
                onManualCreate = { navController.navigate(Routes.editor()) }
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
