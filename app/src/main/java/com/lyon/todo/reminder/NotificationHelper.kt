package com.lyon.todo.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lyon.todo.MainActivity
import com.lyon.todo.R

/**
 * 提醒通知的构建与展示。渠道创建是幂等的，放在 Application.onCreate 最省心。
 */
object NotificationHelper {
    const val CHANNEL_ID = "task_reminder"
    const val EXTRA_TASK_ID = "extra_open_task_id"   // 通知点击/查看 传给 MainActivity
    private const val CHANNEL_NAME = "任务提醒"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "任务到点提醒"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Android 13+ 未授权 POST_NOTIFICATIONS 时直接返回，避免静默失败或崩溃 */
    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, taskId: Long, title: String, remindAtText: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        // 点击通知正文或"查看"：SINGLE_TOP + CLEAR_TOP 复用已有 MainActivity，由它把 taskId 交给导航
        val contentIntent = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TASK_ID, taskId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_color))
            .setContentTitle(title.ifBlank { "任务提醒" })
            .setContentText("提醒时间：$remindAtText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(0, "完成", actionPendingIntent(context, NotificationActionReceiver.ACTION_COMPLETE, taskId))
            .addAction(0, "稍后 10 分钟", actionPendingIntent(context, NotificationActionReceiver.ACTION_SNOOZE, taskId))
            .addAction(0, "查看", contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(taskId.toInt(), notification)
    }

    /** 通知 id 与闹钟请求码统一用 taskId，取消任务时一并清除已展示的通知 */
    fun cancel(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(taskId.toInt())
    }

    /**
     * 两个广播按钮共用 requestCode，靠不同 Intent.action 区分：
     * PendingIntent.filterEquals 不比较 extras，只靠 extras 会互相覆盖。
     */
    private fun actionPendingIntent(context: Context, action: String, taskId: Long): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
