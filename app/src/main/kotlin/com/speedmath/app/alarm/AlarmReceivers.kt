package com.speedmath.app.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.speedmath.app.MainActivity
import com.speedmath.app.di.SpeedMathApplication
import com.speedmath.domain.model.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST_ALARM, false)
        val app = context.applicationContext as SpeedMathApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val alreadyDoneToday = !isTest && app.container.repository.hasCompletedToday()
                if (!isTest) {
                    app.container.alarmScheduler.rescheduleDailyAlarm()
                }
                if (!alreadyDoneToday) {
                    val serviceIntent = Intent(context, AlarmForegroundService::class.java).apply {
                        putExtra(AlarmScheduler.EXTRA_IS_TEST_ALARM, isTest)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootAndTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return
        val pendingResult = goAsync()
        val app = context.applicationContext as SpeedMathApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching {
                    app.container.alarmScheduler.rescheduleDailyAlarm()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}

class SessionAbandonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getLongExtra(AlarmScheduler.EXTRA_SESSION_ID, -1L)
        if (sessionId <= 0L) return
        val pendingResult = goAsync()
        val app = context.applicationContext as SpeedMathApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val session = app.container.repository.getSession(sessionId)
                if (session != null && session.status == SessionStatus.IN_PROGRESS) {
                    postReminderNotification(context)
                    app.container.repository.setAbandonReminderSessionId(null)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postReminderNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "speedmath_reminder_channel"
        nm.createNotificationChannel(
            NotificationChannel(
                channelId,
                "Routine Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val openPi = PendingIntent.getActivity(
            context,
            3001,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_START_DAILY_SESSION, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("Daily SpeedMath is paused")
            .setContentText("Pick up where you stopped to keep your streak.")
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()
        nm.notify(4201, notification)
    }
}
