package com.speedmath.app.alarm

import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AlarmSchedulerTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun schedulesSameDayWhenTimeInFutureAndTodayNotCompleted() {
        val now = ZonedDateTime.of(2026, 12, 27, 6, 30, 0, 0, zone) // Sunday
        val allDays = 0b1111111
        val next = AlarmScheduler.computeNextTrigger(
            now = now,
            hour = 7,
            minute = 0,
            daysMask = allDays,
            todayAlreadyCompleted = false
        )
        assertNotNull(next)
        assertEquals(27, next.dayOfMonth)
        assertEquals(7, next.hour)
    }

    @Test
    fun skipsTodayWhenTodayAlreadyCompleted() {
        val now = ZonedDateTime.of(2026, 12, 27, 6, 30, 0, 0, zone)
        val allDays = 0b1111111
        val next = AlarmScheduler.computeNextTrigger(
            now = now,
            hour = 7,
            minute = 0,
            daysMask = allDays,
            todayAlreadyCompleted = true
        )
        assertNotNull(next)
        assertEquals(28, next.dayOfMonth)
    }

    @Test
    fun skipsDisabledDaysAndFindsNextEnabledDay() {
        val now = ZonedDateTime.of(2026, 12, 27, 8, 0, 0, 0, zone) // Sunday after 7:00
        // Enable only Wednesday (DayOfWeek.WEDNESDAY.value == 3 -> bit 2)
        val wedOnly = 1 shl (DayOfWeek.WEDNESDAY.value - 1)
        val next = AlarmScheduler.computeNextTrigger(
            now = now,
            hour = 7,
            minute = 0,
            daysMask = wedOnly,
            todayAlreadyCompleted = false
        )
        assertNotNull(next)
        assertEquals(DayOfWeek.WEDNESDAY, next.dayOfWeek)
        assertEquals(30, next.dayOfMonth)
    }

    @Test
    fun returnsNullWhenNoDaysSelected() {
        val now = ZonedDateTime.of(2026, 12, 27, 6, 30, 0, 0, zone)
        assertNull(AlarmScheduler.computeNextTrigger(now, 7, 0, 0, false))
    }
}

