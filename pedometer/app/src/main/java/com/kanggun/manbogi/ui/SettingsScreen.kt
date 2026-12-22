package com.kanggun.manbogi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kanggun.manbogi.Fmt
import com.kanggun.manbogi.TextSize
import com.kanggun.manbogi.ThemeMode
import com.kanggun.manbogi.UserSettings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    versionName: String,
    onChange: ((UserSettings) -> UserSettings) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAppSettings: () -> Unit,
    showAdPrivacy: Boolean = false,
    onOpenAdPrivacy: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("설정", style = MaterialTheme.typography.headlineLarge)

        SectionCard {
            Text("글자 크기", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextSize.entries.forEach { t ->
                    ChoiceButton(
                        t.label, settings.textSize == t,
                        onClick = { onChange { it.copy(textSize = t) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        SectionCard {
            Text("하루 목표 걸음", style = MaterialTheme.typography.titleLarge)
            Stepper(
                value = "${Fmt.num(settings.goal)}걸음",
                onMinus = { onChange { it.copy(goal = it.goal - 500) } },
                onPlus = { onChange { it.copy(goal = it.goal + 500) } },
                minusLabel = "목표 500걸음 줄이기",
                plusLabel = "목표 500걸음 늘리기",
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(3000, 5000, 7000, 10000).forEach { g ->
                    ChoiceButton(Fmt.num(g), settings.goal == g, onClick = { onChange { it.copy(goal = g) } })
                }
            }
            Text(
                "처음에는 무리하지 말고 3,000~5,000걸음부터 시작해 보세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard {
            Text("키와 몸무게", style = MaterialTheme.typography.titleLarge)
            Text(
                "거리와 칼로리를 계산하는 데만 쓰여요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("키", style = MaterialTheme.typography.titleMedium)
            Stepper(
                value = "${settings.heightCm} cm",
                onMinus = { onChange { it.copy(heightCm = it.heightCm - 1) } },
                onPlus = { onChange { it.copy(heightCm = it.heightCm + 1) } },
                minusLabel = "키 1센티미터 줄이기",
                plusLabel = "키 1센티미터 늘리기",
            )
            Text("몸무게", style = MaterialTheme.typography.titleMedium)
            Stepper(
                value = "${settings.weightKg} kg",
                onMinus = { onChange { it.copy(weightKg = it.weightKg - 1) } },
                onPlus = { onChange { it.copy(weightKg = it.weightKg + 1) } },
                minusLabel = "몸무게 1킬로그램 줄이기",
                plusLabel = "몸무게 1킬로그램 늘리기",
            )
        }

        SectionCard {
            Text("화면 색", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m ->
                    ChoiceButton(
                        m.title, settings.themeMode == m,
                        onClick = { onChange { it.copy(themeMode = m) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        SectionCard {
            Text("정보", style = MaterialTheme.typography.titleLarge)
            Text(
                "걸음 기록은 이 휴대폰 안에만 저장되며 어디로도 보내지 않아요.",
                style = MaterialTheme.typography.bodyLarge,
            )
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("알림·권한 설정 열기", style = MaterialTheme.typography.labelLarge) }
            OutlinedButton(
                onClick = onOpenPrivacy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("개인정보처리방침", style = MaterialTheme.typography.labelLarge) }
            if (showAdPrivacy) {
                OutlinedButton(
                    onClick = onOpenAdPrivacy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    shape = RoundedCornerShape(16.dp),
                ) { Text("광고 개인정보 설정", style = MaterialTheme.typography.labelLarge) }
            }
            Text(
                "버전 $versionName",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        com.kanggun.manbogi.Ads.Banner()
    }
}
