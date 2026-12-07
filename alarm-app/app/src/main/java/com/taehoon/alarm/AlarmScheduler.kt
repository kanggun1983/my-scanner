package com.taehoon.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object AlarmScheduler {

    data class Next(val millis: Long, val kind: String)

    /** 그날 알람: (울릴 시각 분, 종류). 울리지 않으면 분이 null. 휴무 > 공휴일 > 토·일 > 평일 순서 */
    fun dayPlan(p: Prefs, d: LocalDate): Pair<Int?, String> = when {
        p.isOff(d) -> (if (p.offAlarmOn) p.offMinutes else null) to "휴무날 알람"
        p.holidayOn && p.holidayName(d) != null -> p.holidayMinutes to "공휴일 알람"
        p.satOn && d.dayOfWeek == java.time.DayOfWeek.SATURDAY -> p.satMinutes to "토요일 알람"
        p.sunOn && d.dayOfWeek == java.time.DayOfWeek.SUNDAY -> p.sunMinutes to "일요일 알람"
        else -> p.workMinutes to "출근 알람"
    }

    /** 지금 이후 가장 가까운 알람을 계산 */
    fun computeNext(ctx: Context, now: Long = System.currentTimeMillis()): Next? {
        val p = Prefs(ctx)
        val zone = ZoneId.systemDefault()
        var best: Next? = null
        fun consider(n: Next) {
            if (n.millis > now && (best == null || n.millis < best!!.millis)) best = n
        }
        if (p.snoozeAt > now) consider(Next(p.snoozeAt, "다시 울림"))
        if (p.testAt > now) consider(Next(p.testAt, "테스트 알람"))

        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (i in 0..62) {
            val d: LocalDate = today.plusDays(i.toLong())
            val (m, kind) = dayPlan(p, d)
            val minutes = m ?: continue
            val t = LocalDateTime.of(d, LocalTime.of(minutes / 60, minutes % 60))
                .atZone(zone).toInstant().toEpochMilli()
            if (t > now) {
                consider(Next(t, kind))
                break
            }
        }
        return best
    }

    private fun firePi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, 100, Intent(ctx, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun showPi(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 101, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** 다음 알람 1개만 시스템에 등록 (울리면 그 다음 것을 다시 등록) */
    fun scheduleNext(ctx: Context): Next? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val next = computeNext(ctx)
        val pi = firePi(ctx)
        if (next == null) {
            am.cancel(pi)
            return null
        }
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(next.millis, showPi(ctx)), pi)
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.millis, pi)
            }
        }
        return next
    }
}
