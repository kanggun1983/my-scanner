package com.taehoon.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Prefs(context)
        val now = System.currentTimeMillis()
        if (p.snoozeAt in 1..(now + 2000)) p.snoozeAt = 0L
        if (p.testAt in 1..(now + 2000)) p.testAt = 0L

        val svc = Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_RING)
        ContextCompat.startForegroundService(context, svc)
        // 다음 알람 미리 등록
        AlarmScheduler.scheduleNext(context)
    }
}
