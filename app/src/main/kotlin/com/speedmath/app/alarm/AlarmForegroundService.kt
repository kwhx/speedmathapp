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
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.speedmath.app.MainActivity
import com.speedmath.app.di.SpeedMathApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AlarmForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var attachedEffects: AttachedAudioEffects? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var volumeGuardJob: Job? = null
    private var previousAlarmVolume: Int? = null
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
            else -> {
                isTestAlarm = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST_ALARM, false) ?: false
                createAlarmChannel()
                startForeground(NOTIFICATION_ID, buildNotification())
                acquireWakeLock()
                forceMaxAlarmVolumeAndStartGuard()
                if (mediaPlayer == null || mediaPlayer?.isPlaying == false) {
                    val app = application as SpeedMathApplication
                    scope.launch {
                        val customUri = runCatching {
                            app.container.repository.getSettings().customAlarmUri
                        }.getOrNull()
                        if (mediaPlayer == null || mediaPlayer?.isPlaying == false) {
                            startLoopingAlarmSound(customUri)
                        }
                    }
                }

                // Launch full-screen UI directly as fallback for API 28-29 lock screens
                val fullIntent = Intent(this, AlarmActivity::class.java).apply {
                    this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(AlarmActivity.EXTRA_IS_TEST, isTestAlarm)
                }
                runCatching { startActivity(fullIntent) }
                return START_REDELIVER_INTENT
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

    private fun buildNotification(): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this,
            2001,
            Intent(this, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(if (isTestAlarm) "SpeedMath Test Alarm" else "Time for SpeedMath")
            .setContentText("Tap Start Routine to silence alarm and begin")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenIntent, true)
            .addAction(0, "Start Routine", startIntent)
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "speedmath:AlarmService").apply {
            acquire()
        }
    }

    private fun forceMaxAlarmVolumeAndStartGuard() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (previousAlarmVolume == null) {
            previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        }
        val maxAlarmVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarmVol, 0)
        }

        volumeGuardJob?.cancel()
        volumeGuardJob = scope.launch {
            while (isActive) {
                delay(1000L)
                runCatching {
                    val cur = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                    if (cur < maxAlarmVol) {
                        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarmVol, 0)
                    }
                }
            }
        }
    }

    private fun startLoopingAlarmSound(customUriStr: String? = null) {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .build()
        audioFocusRequest = focusReq
        audioManager.requestAudioFocus(focusReq)

        val candidates = AlarmSoundCatalog.resolveUriCandidates(this, customUriStr)

        for (uri in candidates) {
            val started = runCatching {
                releaseAudioEffects()
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(attrs)
                    setDataSource(this@AlarmForegroundService, uri)
                    setVolume(1.0f, 1.0f)
                    isLooping = true
                    setOnCompletionListener { mp ->
                        runCatching {
                            mp.seekTo(0)
                            mp.start()
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        startLoopingAlarmSound(null)
                        true
                    }
                    prepare()
                    attachedEffects = AlarmSoundCatalog.attachMaxSpeakerEffects(audioSessionId)
                    start()
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to play alarm uri $uri", err)
            }.isSuccess
            if (started) break
        }
    }

    private fun releaseAudioEffects() {
        attachedEffects?.release()
        attachedEffects = null
    }

    private fun stopAlarmAndSelf() {
        volumeGuardJob?.cancel()
        volumeGuardJob = null

        releaseAudioEffects()

        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null

        previousAlarmVolume?.let { prev ->
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_ALARM, prev, 0) }
        }
        previousAlarmVolume = null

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
        volumeGuardJob?.cancel()
        scope.cancel()
        releaseAudioEffects()
        runCatching { mediaPlayer?.release() }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmForegroundService"
        const val CHANNEL_ID = "speedmath_alarm_channel"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START_SESSION = "com.speedmath.app.alarm.START_SESSION"
    }
}
