package com.lyon.todo.ui.components

import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** API 31+ 精确闹钟属于特殊权限，需要用户到系统设置手动授予；以下版本恒为可用 */
fun canScheduleExactAlarms(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    } else {
        true
    }

/** 打开本应用的精确闹钟授权页；个别系统没有该页面时静默忽略，不崩溃 */
fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val intent = Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.parse("package:${context.packageName}")
    )
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // 个别系统没有该设置页：保持提示即可，不崩溃
    }
}
