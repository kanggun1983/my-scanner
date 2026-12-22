package com.kanggun.manbogi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kanggun.manbogi.Calc
import com.kanggun.manbogi.Fmt
import com.kanggun.manbogi.R
import com.kanggun.manbogi.UserSettings
import java.time.LocalDate

enum class StepStatus { OK, NEED_PERMISSION, NO_SENSOR }

@Composable
fun HomeScreen(
    today: LocalDate,
    steps: Int,
    settings: UserSettings,
    status: StepStatus,
    permissionButtonText: String,
    onRequestPermission: () -> Unit,
    onSpeak: () -> Unit,
) {
    val goal = settings.goal
    val progress = (steps.toFloat() / goal).coerceIn(0f, 1f)
    val percent = (steps * 100L / goal).toInt()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(Fmt.fullDate(today), style = MaterialTheme.typography.titleLarge)

        when (status) {
            StepStatus.NEED_PERMISSION -> NoticeCard(
                "걸음 수를 세려면 '신체 활동' 권한이 필요해요.",
                permissionButtonText,
                onRequestPermission,
            )
            StepStatus.NO_SENSOR -> NoticeCard(
                "이 휴대폰에는 걸음 센서가 없어서 걸음 수를 셀 수 없어요.",
                null,
                null,
            )
            StepStatus.OK -> Unit
        }

        StepRing(steps = steps, goal = goal, progress = progress, percent = percent)

        Text(
            if (steps >= goal) "🎉 오늘 목표를 달성했어요!\n정말 잘하셨어요."
            else "목표까지 ${Fmt.num(goal - steps)}걸음 남았어요.",
            style = MaterialTheme.typography.titleLarge,
            color = if (steps >= goal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        SectionCard {
            StatRow("거리", "${Fmt.km(Calc.km(steps, settings))} km")
            StatRow("칼로리", "${Fmt.num(Calc.kcal(steps, settings))} kcal")
            StatRow("걸은 시간", "약 ${Fmt.num(Calc.minutes(steps))}분")
        }

        Button(
            onClick = onSpeak,
            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Icon(painterResource(R.drawable.ic_speaker), contentDescription = null, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Text("소리로 듣기", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.heightIn(min = 8.dp))
    }
}

@Composable
private fun StepRing(steps: Int, goal: Int, progress: Float, percent: Int) {
    val track = MaterialTheme.colorScheme.primaryContainer
    val bar = MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        Modifier
            .fillMaxWidth(0.86f)
            .aspectRatio(1f)
            .clearAndSetSemantics {
                contentDescription = "오늘 ${steps}걸음. 목표 ${goal}걸음의 ${percent}퍼센트"
            },
        contentAlignment = Alignment.Center,
    ) {
        val stroke = maxWidth * 0.09f
        Canvas(Modifier.fillMaxSize().padding(stroke / 2)) {
            val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
            drawArc(track, startAngle = 0f, sweepAngle = 360f, useCenter = false, style = s)
            if (progress > 0f) {
                drawArc(bar, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false, style = s)
            }
        }
        // 링 안쪽 폭에 맞춰 숫자 크기를 정함 (글자 크기 설정과 무관하게 넘치지 않게)
        val stepsText = Fmt.num(steps)
        val inner = maxWidth * 0.68f
        val numberDp = (inner.value / (stepsText.length * 0.58f)).coerceAtMost(inner.value * 0.36f)
        val density = LocalDensity.current
        val numberSp = with(density) { numberDp.dp.toSp() }
        val labelSp = with(density) { (inner.value * 0.085f).dp.toSp() }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("오늘 걸음", fontSize = labelSp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stepsText, fontSize = numberSp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(
                "목표 ${Fmt.num(goal)} · ${percent}%",
                fontSize = labelSp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun NoticeCard(message: String, buttonText: String?, onClick: (() -> Unit)?) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(message, style = MaterialTheme.typography.bodyLarge)
            if (buttonText != null && onClick != null) {
                Button(
                    onClick = onClick,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text(buttonText, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
