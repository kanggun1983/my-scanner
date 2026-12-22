package com.kanggun.manbogi

import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

object Fmt {
    private val nf = NumberFormat.getIntegerInstance(Locale.KOREA)
    fun num(n: Int): String = nf.format(n)
    fun km(v: Double): String = String.format(Locale.KOREA, "%.1f", v)
    fun dayOfWeek(d: LocalDate): String = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)
    fun fullDate(d: LocalDate): String =
        "${d.monthValue}월 ${d.dayOfMonth}일 ${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.KOREAN)}"
    fun shortDate(d: LocalDate): String = "${d.monthValue}/${d.dayOfMonth}"
}
