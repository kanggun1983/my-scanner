package com.taehoon.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat

class AlarmService : Service() {

    companion object {
        const val ACTION_RING = "ring"
        const val ACTION_STOP = "stop"
        const val ACTION_SNOOZE = "snooze"
        const val CHANNEL = "alarm_ring"
        const val NOTI_ID = 7
        const val SNOOZE_MIN = 5

        fun send(ctx: Context, action: String) {
            ctx.startService(Intent(ctx, AlarmService::class.java).setAction(action))
        }
    }

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    /** 정해진 시간이 지나면 소리를 멈춤 (다시 울림은 울리기 시작할 때 미리 예약해 둠) */
    private val autoStop = Runnable { stopRinging() }

    private fun ringMs() = Prefs(this).ringMinutes * 60_000L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val p = Prefs(this)
                p.missedCount = 0
                p.snoozeAt = 0L
                AlarmScheduler.scheduleNext(this)
                stopRinging()
            }
            ACTION_SNOOZE -> {
                Prefs(this).missedCount = 0
                Prefs(this).snoozeAt = System.currentTimeMillis() + SNOOZE_MIN * 60_000L
                AlarmScheduler.scheduleNext(this)
                stopRinging()
            }
            else -> startRinging()
        }
        return START_NOT_STICKY
    }

    private fun pi(action: String, code: Int): PendingIntent =
        PendingIntent.getService(
            this, code, Intent(this, AlarmService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "알람", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            nm.createNotificationChannel(ch)
        }
        val full = PendingIntent.getActivity(
            this, 200,
            Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_alarm)
            .setContentTitle(Prefs(this).ringKind)
            .setContentText("눌러서 알람 끄기")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "알람 끄기", pi(ACTION_STOP, 201))
            .addAction(0, "${SNOOZE_MIN}분 뒤 다시", pi(ACTION_SNOOZE, 202))
            .build()
    }

    private fun startRinging() {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTI_ID, buildNotification(), type)

        val firstStart = player == null && vibrator == null
        if (firstStart) {
            // 못 끄고 지나갈 때를 대비해 다시 울릴 시각을 미리 예약 (앱이 강제로 꺼져도 울리도록)
            val p = Prefs(this)
            if (p.repeatMax < 0 || p.missedCount < p.repeatMax) {
                p.missedCount = p.missedCount + 1
                p.snoozeAt = System.currentTimeMillis() + ringMs() + p.repeatGap * 60_000L
                AlarmScheduler.scheduleNext(this)
            }
        }

        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hyumu:ring").apply { acquire(ringMs() + 5000) }
        }

        // 화면이 켜져 있으면 알림 대신 바로 화면 띄우기 시도
        try {
            startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }

        if (player == null) {
            val def = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val saved = Prefs(this).soundUri.takeIf { it.isNotEmpty() }?.let { Uri.parse(it) }
            player = makePlayer(saved) ?: makePlayer(def)
        }

        if (vibrator == null) {
            vibrator = if (Build.VERSION.SDK_INT >= 31) {
                getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
        }

        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, ringMs())
    }

    private fun makePlayer(uri: Uri?): MediaPlayer? {
        if (uri == null) return null
        return try {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                prepare()
                start()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stopRinging() {
        handler.removeCallbacks(autoStop)
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        sendBroadcast(Intent(AlarmActivity.ACTION_FINISH).setPackage(packageName))
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(autoStop)
        player?.release()
        vibrator?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }
}
