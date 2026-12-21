package com.lyon.todo.util

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object TimeUtils {
    private val FULL_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

    /** null → "未设置"；今天 → "今天 HH:mm"；明天 → "明天 HH:mm"；后天 → "后天 HH:mm"；其他 → "yyyy-MM-dd HH:mm" */
    fun formatDateTime(time: LocalDateTime?, now: LocalDateTime = LocalDateTime.now()): String {
        if (time == null) return "未设置"
        val today = now.toLocalDate()
        return when (time.toLocalDate()) {
            today -> "今天 ${time.format(TIME_FORMATTER)}"
            today.plusDays(1) -> "明天 ${time.format(TIME_FORMATTER)}"
            today.plusDays(2) -> "后天 ${time.format(TIME_FORMATTER)}"
            else -> time.format(FULL_FORMATTER)
        }
    }

    /** null → "未设置"；否则 "yyyy-MM-dd HH:mm" */
    fun formatFull(time: LocalDateTime?): String =
        time?.format(FULL_FORMATTER) ?: "未设置"
}
