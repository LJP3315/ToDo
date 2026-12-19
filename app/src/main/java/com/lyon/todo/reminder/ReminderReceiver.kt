package com.lyon.todo.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyon.todo.util.TimeUtils
import java.time.LocalDateTime

/**
 * 闹钟到点后由系统投递，只负责展示通知；任务的合法性已在 Repository 同步时判断。
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId == -1L) return

        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
        val remindAtText = intent.getStringExtra(ReminderScheduler.EXTRA_REMIND_AT)
            ?.let { raw ->
                try {
                    TimeUtils.formatFull(LocalDateTime.parse(raw))
                } catch (_: Exception) {
                    "未知时间"
                }
            } ?: "未知时间"

        NotificationHelper.showReminder(context, taskId, title, remindAtText)
    }
}
