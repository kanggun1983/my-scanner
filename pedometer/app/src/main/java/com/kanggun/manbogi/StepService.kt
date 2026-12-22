package com.kanggun.manbogi

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 화면이 꺼져 있어도 걸음 수를 세고, 알림창에 오늘 걸음 수를 보여 주는 서비스.
 * 걸음 세기는 휴대폰의 저전력 걸음 센서가 하므로 배터리를 거의 쓰지 않습니다.
 */
class StepService : Service(), SensorEventListener {

    private var sensorManager: SensorManager? = null
    private var registered = false
    private val handler = Handler(Looper.getMainLooper())

    private val midnightTick = object : Runnable {
        override fun run() {
            StepStore.refreshDate()
            Notifications.updateSteps(this@StepService)
            StepWidget.update(this@StepService, force = true)
            scheduleMidnight()
        }
    }

    /** 걷다가 멈췄을 때 마지막 걸음 수가 위젯에 반영되도록 한 번 더 갱신 */
    private val widgetTrailing = Runnable { StepWidget.update(this, force = true) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startInForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!registered) {
            val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (sensor == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            sensorManager = sm
            registered = sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
            scheduleMidnight()
        }
        return START_STICKY
    }

    private fun startInForeground(): Boolean = try {
        ServiceCompat.startForeground(
            this,
            Notifications.ID_STEPS,
            Notifications.stepsNotification(this),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH else 0
        )
        true
    } catch (e: Exception) {
        // 권한이 없거나 시스템이 지금은 허용하지 않는 경우
        false
    }

    private fun scheduleMidnight() {
        handler.removeCallbacks(midnightTick)
        val now = LocalDateTime.now()
        val next = LocalDate.now().plusDays(1).atStartOfDay().plusSeconds(5)
        handler.postDelayed(midnightTick, Duration.between(now, next).toMillis())
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
        StepStore.onSensorValue(event.values[0].toLong())
        Notifications.updateSteps(this)
        Notifications.maybeNotifyGoal(this)
        StepWidget.update(this)
        handler.removeCallbacks(widgetTrailing)
        handler.postDelayed(widgetTrailing, 21_000)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onDestroy() {
        handler.removeCallbacks(midnightTick)
        handler.removeCallbacks(widgetTrailing)
        sensorManager?.unregisterListener(this)
        registered = false
        super.onDestroy()
    }

    companion object {
        fun hasStepSensor(context: Context): Boolean =
            (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager)
                .getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

        fun hasPermission(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            if (!hasPermission(context) || !hasStepSensor(context)) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, StepService::class.java))
            } catch (_: Exception) {
                // 백그라운드 시작 제한 등: 다음에 앱을 열 때 다시 시작됩니다.
            }
        }
    }
}
