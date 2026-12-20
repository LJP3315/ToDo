package com.lyon.todo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.lyon.todo.reminder.NotificationHelper
import com.lyon.todo.ui.navigation.AppNavHost
import com.lyon.todo.ui.theme.ToDoTheme

class MainActivity : ComponentActivity() {

    // 拒绝后不重复弹窗、不阻塞使用；用户可在系统设置中自行开启
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // Compose 状态：冷启动读 onCreate 的 Intent，热启动由 onNewIntent 更新，AppNavHost 消费后清空
    private val pendingTaskId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTaskId.value = readTaskId(intent)
        requestNotificationPermissionIfNeeded()
        enableEdgeToEdge()
        setContent {
            ToDoTheme {
                AppNavHost(
                    pendingTaskId = pendingTaskId.value,
                    onPendingTaskHandled = { pendingTaskId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingTaskId.value = readTaskId(intent)
    }

    private fun readTaskId(intent: Intent?): Long? =
        intent?.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)?.takeIf { it != -1L }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) return
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val requested = prefs.getBoolean(KEY_NOTIFICATION_REQUESTED, false)
        if (requested) return
        prefs.edit().putBoolean(KEY_NOTIFICATION_REQUESTED, true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val PREFS_NAME = "permission_prefs"
        const val KEY_NOTIFICATION_REQUESTED = "notification_permission_requested"
    }
}
