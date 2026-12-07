package com.taehoon.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = Prefs(context)
        val now = System.currentTimeMillis()
        val isSnooze = p.snoozeAt in 1..(now + 5000)
        val isTest = p.testAt in 1..(now + 5000)
        if (isSnooze) p.snoozeAt = 0L
        if (isTest) p.testAt = 0L
        when {
            isSnooze -> {} // 이전 알람 이름 그대로
            isTest -> { p.ringKind = "미리 울려보기"; p.missedCount = 0 }
            else -> {
                p.ringKind = when (AlarmScheduler.dayPlan(p, java.time.LocalDate.now()).second) {
                    "휴무날 알람" -> "쉬는 날 알람"
                    "공휴일 알람" -> "공휴일 출근 알람"
                    "토요일 알람" -> "토요일 출근 알람"
                    "일요일 알람" -> "일요일 출근 알람"
                    else -> "출근 알람"
                }
                p.missedCount = 0
            }
        }

        val svc = Intent(context, AlarmService::class.java).setAction(AlarmService.ACTION_RING)
        ContextCompat.startForegroundService(context, svc)
        // 잠금화면 권한이 꺼져 있어도 알람 화면을 띄워보기 (안 되면 알림으로 대신 보임)
        try {
            context.startActivity(
                Intent(context, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            )
        } catch (_: Exception) {
        }
        // 다음 알람 미리 등록
        AlarmScheduler.scheduleNext(context)
    }
}
