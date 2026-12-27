package com.speedmath.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.speedmath.app.MainActivity
import com.speedmath.app.data.repository.SpeedMathRepository
import java.time.DayOfWeek
import java.time.ZonedDateTime

class AlarmScheduler(
    private val context: Context,
    private val repository: SpeedMathRepository
) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun rescheduleDailyAlarm(): Long? {
        val settings = repository.getSettings()
        cancelDailyAlarm()
        if (!settings.alarmEnabled || settings.alarmDaysMask == 0) return null

        val now = ZonedDateTime.now()
        val nextTrigger = computeNextTrigger(
            now = now,
            hour = settings.alarmHour,
            minute = settings.alarmMinute,
            daysMask = settings.alarmDaysMask,
            todayAlreadyCompleted = repository.hasCompletedToday(now.toLocalDate())
        ) ?: return null

        val triggerMillis = nextTrigger.toInstant().toEpochMilli()
        scheduleAlarmClock(triggerMillis, requestCode = REQ_DAILY_ALARM, isTest = false)
        return triggerMillis
    }

    fun scheduleTestAlarmInOneMinute(): Long {
        val triggerMillis = System.currentTimeMillis() + 60_000L
        scheduleAlarmClock(triggerMillis, requestCode = REQ_TEST_ALARM, isTest = true)
        return triggerMillis
    }

    fun scheduleSnooze10Minutes(): Long {
        val triggerMillis = System.currentTimeMillis() + 10 * 60_000L
        scheduleAlarmClock(triggerMillis, requestCode = REQ_SNOOZE_ALARM, isTest = false)
        return triggerMillis
    }

    fun scheduleAbandonReminder20Minutes(sessionId: Long) {
        cancelAbandonReminder()
        val triggerMillis = System.currentTimeMillis() + 20 * 60_000L
        val pi = abandonPendingIntent(sessionId)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
        }
    }

    fun cancelAbandonReminder() {
        val intent = Intent(context, SessionAbandonReceiver::class.java).apply {
            action = ACTION_ABANDON_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_ABANDON_REMINDER,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    fun cancelDailyAlarm() {
        val pi = alarmPendingIntent(REQ_DAILY_ALARM, isTest = false, flags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun scheduleAlarmClock(triggerMillis: Long, requestCode: Int, isTest: Boolean) {
        val showIntent = PendingIntent.getActivity(
            context,
            REQ_SHOW_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fireIntent = alarmPendingIntent(
            requestCode = requestCode,
            isTest = isTest,
            flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )!!
        val info = AlarmManager.AlarmClockInfo(triggerMillis, showIntent)
        alarmManager.setAlarmClock(info, fireIntent)
    }

    private fun alarmPendingIntent(requestCode: Int, isTest: Boolean, flags: Int): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_FIRE_ALARM
            putExtra(EXTRA_IS_TEST_ALARM, isTest)
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun abandonPendingIntent(sessionId: Long): PendingIntent {
        val intent = Intent(context, SessionAbandonReceiver::class.java).apply {
            action = ACTION_ABANDON_REMINDER
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getBroadcast(
            context,
            REQ_ABANDON_REMINDER,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_FIRE_ALARM = "com.speedmath.app.ACTION_FIRE_ALARM"
        const val ACTION_ABANDON_REMINDER = "com.speedmath.app.ACTION_ABANDON_REMINDER"
        const val EXTRA_IS_TEST_ALARM = "extra_is_test_alarm"
        const val EXTRA_SESSION_ID = "extra_session_id"

        private const val REQ_DAILY_ALARM = 1001
        private const val REQ_SNOOZE_ALARM = 1002
        private const val REQ_TEST_ALARM = 1003
        private const val REQ_ABANDON_REMINDER = 1004
        private const val REQ_SHOW_APP = 1005

        fun isDayEnabled(daysMask: Int, dayOfWeek: DayOfWeek): Boolean {
            val bit = 1 shl (dayOfWeek.value - 1)
            return (daysMask and bit) != 0
        }

        fun toggleDay(daysMask: Int, dayOfWeek: DayOfWeek): Int {
            val bit = 1 shl (dayOfWeek.value - 1)
            return daysMask xor bit
        }

        fun computeNextTrigger(
            now: ZonedDateTime,
            hour: Int,
            minute: Int,
            daysMask: Int,
            todayAlreadyCompleted: Boolean
        ): ZonedDateTime? {
            if (daysMask == 0) return null
            for (offset in 0L..7L) {
                val candidateDate = now.toLocalDate().plusDays(offset)
                if (!isDayEnabled(daysMask, candidateDate.dayOfWeek)) continue
                if (offset == 0L && todayAlreadyCompleted) continue
                val candidate = candidateDate.atTime(hour, minute).atZone(now.zone)
                if (candidate.isAfter(now)) {
                    return candidate
                }
            }
            return null
        }
    }
}

