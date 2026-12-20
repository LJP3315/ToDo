package com.lyon.todo.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyon.todo.TodoApplication
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 处理通知上的"完成 / 稍后 10 分钟"按钮；应用可能不在前台，
 * 用 goAsync() + 协程访问仓库，finish() 必须放 finally。
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId == -1L) return
        val action = intent.action
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = (context.applicationContext as TodoApplication).taskRepository
                when (action) {
                    // 走 Repository 的 updateStatus → syncReminder，通知与闹钟一并取消
                    ACTION_COMPLETE -> repository.updateStatus(taskId, TaskStatus.DONE)
                    ACTION_SNOOZE -> repository.snoozeReminder(taskId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "com.lyon.todo.action.COMPLETE_TASK"
        const val ACTION_SNOOZE = "com.lyon.todo.action.SNOOZE_TASK"
    }
}
