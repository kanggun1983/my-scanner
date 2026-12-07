package com.taehoon.alarm

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class AlarmActivity : AppCompatActivity() {

    companion object {
        const val ACTION_FINISH = "com.taehoon.alarm.FINISH_ALARM"
    }

    private val finishReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_alarm)

        val now = LocalDateTime.now()
        findViewById<TextView>(R.id.alarmTime).text = now.format(DateTimeFormatter.ofPattern("HH:mm"))
        findViewById<TextView>(R.id.alarmDate).text =
            now.format(DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN))

        findViewById<Button>(R.id.stopBtn).setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_STOP)
            finish()
        }
        findViewById<Button>(R.id.snoozeBtn).setOnClickListener {
            AlarmService.send(this, AlarmService.ACTION_SNOOZE)
            finish()
        }
        // 뒤로가기로는 안 꺼지게
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {}
        })

        ContextCompat.registerReceiver(
            this, finishReceiver, IntentFilter(ACTION_FINISH), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(finishReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }
}
