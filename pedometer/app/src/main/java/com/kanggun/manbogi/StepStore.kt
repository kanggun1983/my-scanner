package com.kanggun.manbogi

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class TextSize(val scale: Float, val label: String) {
    NORMAL(1.0f, "보통"),
    LARGE(1.2f, "크게"),
    HUGE(1.4f, "아주 크게"),
}

enum class ThemeMode { SYSTEM, LIGHT, DARK;
    val title: String get() = when (this) { SYSTEM -> "휴대폰 설정"; LIGHT -> "밝게"; DARK -> "어둡게" }
}

data class UserSettings(
    val goal: Int = 6000,
    val heightCm: Int = 165,
    val weightKg: Int = 60,
    val textSize: TextSize = TextSize.LARGE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val onboarded: Boolean = false,
) {
    /** 보폭(m): 키의 약 41% */
    val strideMeters: Double get() = heightCm * 0.41 / 100.0
}

/**
 * 날짜별 걸음 수와 사용자 설정을 휴대폰 안에만 저장합니다 (서버로 보내지 않음).
 */
object StepStore {
    private const val KEEP_DAYS = 400L

    private lateinit var data: SharedPreferences    // 기록 + 설정 (백업 대상)
    private lateinit var sensor: SharedPreferences  // 센서 기준값 (기기마다 다르므로 백업 안 함)

    private val _history = MutableStateFlow<Map<LocalDate, Int>>(emptyMap())
    val history: StateFlow<Map<LocalDate, Int>> = _history.asStateFlow()

    private val _settings = MutableStateFlow(UserSettings())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    /** 화면이 날짜 변경(자정)을 알아차리도록 하는 값 */
    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private lateinit var appContext: Context

    fun init(context: Context) {
        if (::data.isInitialized) return
        appContext = context.applicationContext
        data = context.getSharedPreferences("steps", Context.MODE_PRIVATE)
        sensor = context.getSharedPreferences("sensor", Context.MODE_PRIVATE)
        _history.value = decode(data.getString("history", "") ?: "")
        _settings.value = UserSettings(
            goal = data.getInt("goal", 6000),
            heightCm = data.getInt("height", 165),
            weightKg = data.getInt("weight", 60),
            textSize = runCatching { TextSize.valueOf(data.getString("textSize", "")!!) }
                .getOrDefault(TextSize.LARGE),
            themeMode = runCatching { ThemeMode.valueOf(data.getString("theme", "")!!) }
                .getOrDefault(ThemeMode.SYSTEM),
            onboarded = data.getBoolean("onboarded", false),
        )
    }

    fun stepsOn(date: LocalDate): Int = _history.value[date] ?: 0
    fun todaySteps(): Int = stepsOn(LocalDate.now())

    fun refreshDate() {
        val now = LocalDate.now()
        if (_today.value != now) _today.value = now
    }

    /**
     * 걸음 센서(TYPE_STEP_COUNTER)의 누적값을 받아 오늘 걸음 수에 더합니다.
     * 센서 값은 휴대폰을 켠 뒤부터 계속 늘어나며, 재부팅하면 0부터 다시 시작합니다.
     * @return 이번에 더해진 걸음 수
     */
    @Synchronized
    fun onSensorValue(total: Long): Int {
        refreshDate()
        // 휴대폰을 다시 켜면 센서가 0부터 시작하므로 부팅 횟수로 알아챕니다.
        val bootCount = Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val savedBoot = sensor.getInt("boot", -1)
        var last = sensor.getLong("last", -1L)
        if (last >= 0 && bootCount != -1 && savedBoot != -1 && bootCount != savedBoot) last = 0L
        val delta = when {
            last < 0 -> 0L             // 처음 시작: 기준값만 저장
            total >= last -> total - last
            else -> total              // 재부팅으로 센서가 0부터 다시 시작
        }.coerceIn(0L, 100_000L).toInt()
        sensor.edit().putLong("last", total).putInt("boot", bootCount).apply()
        if (delta > 0) {
            val today = LocalDate.now()
            val map = _history.value.toMutableMap()
            map[today] = (map[today] ?: 0) + delta
            val oldest = today.minusDays(KEEP_DAYS)
            map.keys.removeAll { it.isBefore(oldest) }
            _history.value = map
            data.edit().putString("history", encode(map)).apply()
        }
        return delta
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val s = transform(_settings.value).let {
            it.copy(
                goal = it.goal.coerceIn(1000, 30000),
                heightCm = it.heightCm.coerceIn(100, 220),
                weightKg = it.weightKg.coerceIn(25, 200),
            )
        }
        _settings.value = s
        data.edit()
            .putInt("goal", s.goal)
            .putInt("height", s.heightCm)
            .putInt("weight", s.weightKg)
            .putString("textSize", s.textSize.name)
            .putString("theme", s.themeMode.name)
            .putBoolean("onboarded", s.onboarded)
            .apply()
    }

    /** 오늘 목표 달성 알림을 이미 보냈는지 */
    fun goalNotifiedOn(date: LocalDate): Boolean = data.getString("goalNotified", "") == date.toString()
    fun markGoalNotified(date: LocalDate) {
        data.edit().putString("goalNotified", date.toString()).apply()
    }

    private fun encode(map: Map<LocalDate, Int>): String =
        map.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" }

    private fun decode(s: String): Map<LocalDate, Int> =
        s.split(';').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) return@mapNotNull null
            val date = runCatching { LocalDate.parse(part.substring(0, i)) }.getOrNull()
            val steps = part.substring(i + 1).toIntOrNull()
            if (date != null && steps != null) date to steps else null
        }.toMap()
}

/** 걸음 수로 거리·칼로리·시간을 대략 계산합니다. */
object Calc {
    fun km(steps: Int, s: UserSettings): Double = steps * s.strideMeters / 1000.0
    /** 걷기 칼로리 근사: 체중(kg) × 거리(km) × 0.5 */
    fun kcal(steps: Int, s: UserSettings): Int = (s.weightKg * km(steps, s) * 0.5).toInt()
    /** 1분에 약 100걸음 기준 */
    fun minutes(steps: Int): Int = steps / 100
}
