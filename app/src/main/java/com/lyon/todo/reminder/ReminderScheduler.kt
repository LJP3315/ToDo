package com.lyon.todo.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 提醒的唯一调度入口。schedule/cancel 只能由 TaskRepository 调用，
 * 保证任何写操作（含 M6/M7 的 AI 创建）都会同步提醒。
 */
class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager =
        context.getSystemService(AlarmManager::class.java)

    fun schedule(taskId: Long, title: String, remindAt: LocalDateTime) {
        // 与 Converters 一致：LocalDateTime ↔ 毫秒一律用系统默认时区
        val triggerAtMillis = remindAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pendingIntent = buildPendingIntent(taskId, title, remindAt.toString())

        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
                return
            } catch (_: SecurityException) {
                // 权限在检查与调用之间被撤销：降级为非精确闹钟，不能崩溃
            }
        }
        // 无精确权限时用 setAndAllowWhileIdle 而非 set()，否则 Doze 下可能延迟很久
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    /** 取消闹钟并清除已展示的通知；Intent 必须与 schedule 同组件、同 requestCode 才能匹配 */
    fun cancel(taskId: Long) {
        val pendingIntent = buildPendingIntent(taskId, title = "", remindAtText = "")
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
        NotificationHelper.cancel(context, taskId)
    }

    /** API 31+ 需要用户单独授予特殊权限；以下版本恒为可用 */
    fun canScheduleExactAlarms(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

    /** filterEquals 不比较 extras，所以取消时传空值仍能匹配到同一 PendingIntent */
    private fun buildPendingIntent(taskId: Long, title: String, remindAtText: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_REMIND_AT, remindAtText)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_REMIND_AT = "extra_remind_at"   // ISO 字符串 remindAt.toString()
    }
}
