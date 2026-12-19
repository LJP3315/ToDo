package com.lyon.todo.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.lyon.todo.TodoApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 系统重启后闹钟会被清空，这里重排全部未触发的提醒。
 * goAsync() 延长广播生命周期（约 10 秒），finish() 必须放 finally。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                (context.applicationContext as TodoApplication)
                    .taskRepository
                    .rescheduleAllReminders()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
