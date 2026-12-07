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

    /** 공휴일은 출근 시간을 따로 */
    var holidayOn: Boolean
        get() = sp.getBoolean("hol_on", true)
        set(v) = sp.edit().putBoolean("hol_on", v).apply()

    var holidayMinutes: Int
        get() = sp.getInt("hol_min", 9 * 60)
        set(v) = sp.edit().putInt("hol_min", v).apply()

    /** 토요일·일요일 출근 시간 따로 */
    var satOn: Boolean
        get() = sp.getBoolean("sat_on", false)
        set(v) = sp.edit().putBoolean("sat_on", v).apply()

    var satMinutes: Int
        get() = sp.getInt("sat_min", 9 * 60)
        set(v) = sp.edit().putInt("sat_min", v).apply()

    var sunOn: Boolean
        get() = sp.getBoolean("sun_on", false)
        set(v) = sp.edit().putBoolean("sun_on", v).apply()

    var sunMinutes: Int
        get() = sp.getInt("sun_min", 9 * 60)
        set(v) = sp.edit().putInt("sun_min", v).apply()

    /** 직접 추가/뺀 공휴일 (yyyy-MM-dd) */
    private var holAdd: Set<String>
        get() = sp.getStringSet("hol_add", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("hol_add", HashSet(v)).apply()

    private var holDel: Set<String>
        get() = sp.getStringSet("hol_del", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("hol_del", HashSet(v)).apply()

    /** 공휴일 이름 (공휴일 아니면 null) */
    fun holidayName(date: LocalDate): String? {
        val k = date.toString()
        if (k in holDel) return null
        if (k in holAdd) return "직접 추가한 공휴일"
        return Holidays.name(date)
    }

    fun toggleHoliday(date: LocalDate) {
        val k = date.toString()
        val builtIn = Holidays.name(date) != null
        if (holidayName(date) != null) {
            holAdd = holAdd - k
            if (builtIn) holDel = holDel + k
        } else {
            holDel = holDel - k
            if (!builtIn) holAdd = holAdd + k
        }
    }

    /** 휴무표에서 내 막대 색 (한 번 정하면 다음부터 이름 못 읽어도 색으로 찾음) */
    var savedBar: ScheduleParser.BarColor?
        get() = when (sp.getInt("bar_kind", 0)) {
            1 -> ScheduleParser.BarColor(true, sp.getFloat("bar_hue", 0f), 0)
            2 -> ScheduleParser.BarColor(false, 0f, sp.getInt("bar_rgb", 0))
            else -> null
        }
        set(v) {
            val e = sp.edit()
            if (v == null) e.putInt("bar_kind", 0)
            else e.putInt("bar_kind", if (v.useHue) 1 else 2).putFloat("bar_hue", v.hue).putInt("bar_rgb", v.rgb)
            e.apply()
        }

    /** 한 번 울릴 때 몇 분 울릴지 */
    var ringMinutes: Int
        get() = sp.getInt("ring_min", 5)
        set(v) = sp.edit().putInt("ring_min", v).apply()

    /** 못 끄면 몇 분 뒤 다시 울릴지 */
    var repeatGap: Int
        get() = sp.getInt("repeat_gap", 5)
        set(v) = sp.edit().putInt("repeat_gap", v).apply()

    /** 못 끄면 최대 몇 번 더 울릴지 (0 = 안 함, -1 = 끌 때까지 계속) */
    var repeatMax: Int
        get() = sp.getInt("repeat_max", 3)
        set(v) = sp.edit().putInt("repeat_max", v).apply()

    /** 지금까지 못 끄고 지나간 횟수 */
    var missedCount: Int
        get() = sp.getInt("missed", 0)
        set(v) = sp.edit().putInt("missed", v).apply()

    /** 지금 울리는 알람 이름 (알람 화면 표시용) */
    var ringKind: String
        get() = sp.getString("ring_kind", "알람") ?: "알람"
        set(v) = sp.edit().putString("ring_kind", v).apply()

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
