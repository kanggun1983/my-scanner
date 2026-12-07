package com.taehoon.alarm

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate
import java.time.YearMonth

/** 설정과 달별 휴무일 저장. */
class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("hyumu", Context.MODE_PRIVATE)

    var name: String
        get() = sp.getString("name", "태훈") ?: "태훈"
        set(v) = sp.edit().putString("name", v).apply()

    /** 하루 중 분 (7:00 = 420) */
    var workMinutes: Int
        get() = sp.getInt("work_min", 7 * 60)
        set(v) = sp.edit().putInt("work_min", v).apply()

    var offAlarmOn: Boolean
        get() = sp.getBoolean("off_on", false)
        set(v) = sp.edit().putBoolean("off_on", v).apply()

    var offMinutes: Int
        get() = sp.getInt("off_min", 10 * 60)
        set(v) = sp.edit().putInt("off_min", v).apply()

    /** 알람 소리 (비어 있으면 폰 기본 알람음) */
    var soundUri: String
        get() = sp.getString("sound_uri", "") ?: ""
        set(v) = sp.edit().putString("sound_uri", v).apply()

    /** 다시 울림(스누즈) 시각, 0이면 없음 */
    var snoozeAt: Long
        get() = sp.getLong("snooze_at", 0L)
        set(v) = sp.edit().putLong("snooze_at", v).apply()

    /** 테스트 알람 시각, 0이면 없음 */
    var testAt: Long
        get() = sp.getLong("test_at", 0L)
        set(v) = sp.edit().putLong("test_at", v).apply()

    private fun key(ym: YearMonth) = "off_%04d_%02d".format(ym.year, ym.monthValue)

    fun offDays(ym: YearMonth): Set<Int> {
        val s = sp.getString(key(ym), null) ?: return emptySet()
        return s.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    fun setOffDays(ym: YearMonth, days: Set<Int>) {
        sp.edit().putString(key(ym), days.sorted().joinToString(",")).apply()
    }

    fun isOff(date: LocalDate): Boolean = date.dayOfMonth in offDays(YearMonth.from(date))
}
