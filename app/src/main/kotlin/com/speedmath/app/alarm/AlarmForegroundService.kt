package com.speedmath.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.speedmath.app.MainActivity
import com.speedmath.app.di.SpeedMathApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate

class AlarmForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isTestAlarm: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SESSION -> {
                stopAlarmAndSelf()
                val launch = Intent(this, MainActivity::class.java).apply {
                    this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_START_DAILY_SESSION, true)
                }
                startActivity(launch)
                return START_NOT_STICKY
            }
            ACTION_SNOOZE -> {
                val app = application as SpeedMathApplication
                val today = LocalDate.now().toString()
                scope.launch {
                    app.container.repository.markSnoozedToday(today)
                    app.container.alarmScheduler.scheduleSnooze10Minutes()
                    stopAlarmAndSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_DISMISS -> {
                stopAlarmAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                isTestAlarm = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST_ALARM, false) ?: false
                createAlarmChannel()
                val app = application as SpeedMathApplication
                // Start foreground immediately before async checks (API 26+ 5-second rule)
                val initialNotification = buildNotification(allowSnooze = false)
                startForeground(NOTIFICATION_ID, initialNotification)
                acquireWakeLock()
                startLoopingAlarmSound()

                scope.launch {
                    val settings = app.container.repository.getSettings()
                    val today = LocalDate.now().toString()
                    val allowSnooze = !isTestAlarm && settings.snoozedForDate != today
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIFICATION_ID, buildNotification(allowSnooze))

                    // Launch full-screen UI directly as fallback for API 28-29 lock screens
                    val fullIntent = Intent(this@AlarmForegroundService, AlarmActivity::class.java).apply {
                        this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(AlarmActivity.EXTRA_ALLOW_SNOOZE, allowSnooze)
                        putExtra(AlarmActivity.EXTRA_IS_TEST, isTestAlarm)
                    }
                    runCatching { startActivity(fullIntent) }
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun createAlarmChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Daily SpeedMath Alarm",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Full-screen alarm for your daily CAT SpeedMath routine"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(null, null)
            enableVibration(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(allowSnooze: Boolean): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            2001,
            Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(AlarmActivity.EXTRA_ALLOW_SNOOZE, allowSnooze)
                putExtra(AlarmActivity.EXTRA_IS_TEST, isTestAlarm)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val startIntent = PendingIntent.getService(
            this,
            2002,
            Intent(this, AlarmForegroundService::class.java).apply { action = ACTION_START_SESSION },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isTestAlarm) "SpeedMath Test Alarm" else "Time for SpeedMath")
            .setContentText("Tap Start to begin today's mental-maths routine")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Start", startIntent)

        if (allowSnooze) {
            val snoozeIntent = PendingIntent.getService(
                this,
                2003,
                Intent(this, AlarmForegroundService::class.java).apply { action = ACTION_SNOOZE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Snooze 10m", snoozeIntent)
        }

        return builder.build()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "speedmath:AlarmService").apply {
            acquire(10 * 60_000L)
        }
    }

    private fun startLoopingAlarmSound() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .build()
        audioFocusRequest = focusReq
        audioManager.requestAudioFocus(focusReq)

        val uri = resolveAlarmAudioUri()
        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(this@AlarmForegroundService, uri)
                isLooping = true
                prepare()
                start()
            }
        }
    }

    private fun resolveAlarmAudioUri(): Uri {
        val rawId = resources.getIdentifier("alarm", "raw", packageName)
        if (rawId != 0) {
            return Uri.parse("android.resource://$packageName/$rawId")
        }
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    private fun stopAlarmAndSelf() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        audioFocusRequest?.let { req ->
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager.abandonAudioFocusRequest(req)
        }
        audioFocusRequest = null

        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        runCatching { mediaPlayer?.release() }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "speedmath_alarm_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START_SESSION = "com.speedmath.app.alarm.START_SESSION"
        const val ACTION_SNOOZE = "com.speedmath.app.alarm.SNOOZE"
        const val ACTION_DISMISS = "com.speedmath.app.alarm.DISMISS"
    }
}

