package com.taehoon.alarm

import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 한국 공휴일 (대체공휴일 포함). 설날·추석·부처님오신날은 음력이라 연도별 표로 넣음.
 * 표에 없는 날(임시공휴일, 선거일 등)은 달력에서 길게 눌러 직접 추가할 수 있음.
 */
object Holidays {

    private const val SEOLLAL = "설날"
    private const val CHUSEOK = "추석"
    private const val BUDDHA = "부처님오신날"
    private const val CHILDREN = "어린이날"

    /** 연도 → (설날, 부처님오신날, 추석) 양력 날짜 (월, 일) */
    private val lunar = mapOf(
        2025 to Triple(1 to 29, 5 to 5, 10 to 6),
        2026 to Triple(2 to 17, 5 to 24, 9 to 25),
        2027 to Triple(2 to 7, 5 to 13, 9 to 15),
        2028 to Triple(1 to 27, 5 to 2, 10 to 3),
        2029 to Triple(2 to 13, 5 to 20, 9 to 22),
        2030 to Triple(2 to 3, 5 to 9, 9 to 12),
    )

    /** 선거일 등 그 해에만 쉬는 날 */
    private val special = mapOf(
        LocalDate.of(2026, 6, 3) to "지방선거",
        LocalDate.of(2028, 4, 12) to "국회의원선거",
    )

    /** 일요일과 겹치면 대체공휴일이 생기는 날 */
    private val substSunday = setOf(SEOLLAL, CHUSEOK, CHILDREN, "삼일절", "광복절", "개천절", "한글날", BUDDHA, "성탄절")

    /** 토요일과 겹쳐도 대체공휴일이 생기는 날 */
    private val substSaturday = setOf(CHILDREN, "삼일절", "광복절", "개천절", "한글날", BUDDHA, "성탄절")

    private val cache = HashMap<Int, Map<LocalDate, String>>()

    fun forYear(year: Int): Map<LocalDate, String> = cache.getOrPut(year) { build(year) }

    fun name(date: LocalDate): String? = forYear(date.year)[date]

    private fun build(y: Int): Map<LocalDate, String> {
        val base = LinkedHashMap<LocalDate, MutableList<String>>()
        fun add(d: LocalDate, n: String) = base.getOrPut(d) { ArrayList() }.add(n)

        add(LocalDate.of(y, 1, 1), "신정")
        add(LocalDate.of(y, 3, 1), "삼일절")
        add(LocalDate.of(y, 5, 5), CHILDREN)
        add(LocalDate.of(y, 6, 6), "현충일")
        add(LocalDate.of(y, 8, 15), "광복절")
        add(LocalDate.of(y, 10, 3), "개천절")
        add(LocalDate.of(y, 10, 9), "한글날")
        add(LocalDate.of(y, 12, 25), "성탄절")
        lunar[y]?.let { (s, b, c) ->
            val sd = LocalDate.of(y, s.first, s.second)
            add(sd.minusDays(1), SEOLLAL); add(sd, SEOLLAL); add(sd.plusDays(1), SEOLLAL)
            add(LocalDate.of(y, b.first, b.second), BUDDHA)
            val cd = LocalDate.of(y, c.first, c.second)
            add(cd.minusDays(1), CHUSEOK); add(cd, CHUSEOK); add(cd.plusDays(1), CHUSEOK)
        }
        special.forEach { (d, n) -> if (d.year == y) add(d, n) }

        val out = HashMap<LocalDate, String>()
        base.forEach { (d, ns) -> out[d] = ns.distinct().joinToString("·") }

        // 대체공휴일
        for (d in base.keys.sorted()) {
            val ns = base[d]!!
            val dow = d.dayOfWeek
            val needs = ns.size >= 2 ||
                (dow == DayOfWeek.SUNDAY && ns.any { it in substSunday }) ||
                (dow == DayOfWeek.SATURDAY && ns.any { it in substSaturday })
            if (!needs) continue
            var s = d.plusDays(1)
            while (out.containsKey(s) || s.dayOfWeek == DayOfWeek.SATURDAY || s.dayOfWeek == DayOfWeek.SUNDAY) {
                s = s.plusDays(1)
            }
            out[s] = "대체공휴일"
        }
        return out
    }
}
