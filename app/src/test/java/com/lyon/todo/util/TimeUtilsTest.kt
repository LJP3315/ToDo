package com.lyon.todo.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class TimeUtilsTest {

    private val now = LocalDateTime.of(2026, 12, 19, 10, 0)

    @Test
    fun formatDateTime_null_returnsNotSet() {
        assertEquals("未设置", TimeUtils.formatDateTime(null, now))
    }

    @Test
    fun formatDateTime_today_returnsTodayTime() {
        assertEquals("今天 15:30", TimeUtils.formatDateTime(LocalDateTime.of(2026, 12, 19, 15, 30), now))
    }

    @Test
    fun formatDateTime_tomorrow_returnsTomorrowTime() {
        assertEquals("明天 09:05", TimeUtils.formatDateTime(LocalDateTime.of(2026, 12, 20, 9, 5), now))
    }

    @Test
    fun formatDateTime_dayAfterTomorrow_returnsDayAfterTomorrowTime() {
        assertEquals("后天 12:00", TimeUtils.formatDateTime(LocalDateTime.of(2026, 12, 21, 12, 0), now))
    }

    @Test
    fun formatDateTime_threeDaysLater_returnsFullDate() {
        assertEquals("2026-12-22 12:00", TimeUtils.formatDateTime(LocalDateTime.of(2026, 12, 22, 12, 0), now))
    }

    @Test
    fun formatDateTime_yesterday_returnsFullDate() {
        assertEquals("2026-12-18 18:00", TimeUtils.formatDateTime(LocalDateTime.of(2026, 12, 18, 18, 0), now))
    }

    @Test
    fun formatDateTime_nextYear_returnsFullDate() {
        assertEquals("2027-01-02 08:00", TimeUtils.formatDateTime(LocalDateTime.of(2027, 1, 2, 8, 0), now))
    }

    @Test
    fun formatDateTime_newYearTomorrow_returnsTomorrow() {
        val newYearEve = LocalDateTime.of(2026, 12, 31, 22, 0)
        assertEquals("明天 00:30", TimeUtils.formatDateTime(LocalDateTime.of(2027, 1, 1, 0, 30), newYearEve))
    }

    @Test
    fun formatFull_today_returnsFullDate() {
        assertEquals("2026-12-19 15:30", TimeUtils.formatFull(LocalDateTime.of(2026, 12, 19, 15, 30)))
    }

    @Test
    fun formatFull_tomorrow_returnsFullDate() {
        assertEquals("2026-12-20 09:05", TimeUtils.formatFull(LocalDateTime.of(2026, 12, 20, 9, 5)))
    }

    @Test
    fun formatFull_null_returnsNotSet() {
        assertEquals("未设置", TimeUtils.formatFull(null))
    }
}
