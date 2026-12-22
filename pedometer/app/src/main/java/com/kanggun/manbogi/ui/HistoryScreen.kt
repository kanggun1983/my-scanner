package com.kanggun.manbogi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kanggun.manbogi.Fmt
import java.time.LocalDate

@Composable
fun HistoryScreen(today: LocalDate, history: Map<LocalDate, Int>, goal: Int) {
    val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val weekSteps = week.map { history[it] ?: 0 }
    val weekAvg = weekSteps.sum() / 7
    val weekMet = weekSteps.count { it >= goal }
    val streak = run {
        // 오늘이 아직 미달이면 어제부터 셈
        var d = if ((history[today] ?: 0) >= goal) today else today.minusDays(1)
        var n = 0
        while ((history[d] ?: 0) >= goal) { n++; d = d.minusDays(1) }
        n
    }
    val month = (0L until 30L).map { today.minusDays(it) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Text("최근 7일", style = MaterialTheme.typography.headlineLarge) }
        item {
            SectionCard {
                WeekChart(week, weekSteps, goal, today)
                Text(
                    "진한 막대는 목표를 채운 날이에요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard {
                SummaryRow("하루 평균", "${Fmt.num(weekAvg)}걸음")
                SummaryRow("목표 달성", "7일 중 ${weekMet}일")
                SummaryRow("연속 달성", "${streak}일째")
                SummaryRow("7일 합계", "${Fmt.num(weekSteps.sum())}걸음")
            }
        }
        item { Text("지난 30일", style = MaterialTheme.typography.headlineLarge) }
        items(month, key = { it.toString() }) { d ->
            val s = history[d] ?: 0
            Column {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (d == today) "오늘" else "${Fmt.shortDate(d)} (${Fmt.dayOfWeek(d)})",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        (if (s >= goal) "✅ " else "") + "${Fmt.num(s)}걸음",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (s >= goal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                }
                HorizontalDivider()
            }
        }
        item { com.kanggun.manbogi.Ads.Banner() }
    }
}

@Composable
private fun WeekChart(days: List<LocalDate>, steps: List<Int>, goal: Int, today: LocalDate) {
    val max = maxOf(goal, steps.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(
        Modifier.fillMaxWidth().height(200.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.zip(steps).forEach { (d, s) ->
            val met = s >= goal
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clearAndSetSemantics {
                        contentDescription = "${d.monthValue}월 ${d.dayOfMonth}일 ${s}걸음"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight((s.toFloat() / max).coerceIn(0.02f, 1f))
                            .background(
                                if (met) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                            )
                    )
                }
                Text(
                    if (d == today) "오늘" else Fmt.dayOfWeek(d),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (d == today) FontWeight.ExtraBold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}
