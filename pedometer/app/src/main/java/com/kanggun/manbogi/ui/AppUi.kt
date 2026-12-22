package com.kanggun.manbogi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kanggun.manbogi.R
import com.kanggun.manbogi.UserSettings
import java.time.LocalDate

enum class Tab(val label: String, val icon: Int) {
    HOME("오늘", R.drawable.ic_home),
    HISTORY("기록", R.drawable.ic_chart),
    SETTINGS("설정", R.drawable.ic_settings),
}

@Composable
fun ManbogiApp(
    today: LocalDate,
    history: Map<LocalDate, Int>,
    settings: UserSettings,
    status: StepStatus,
    permissionButtonText: String,
    versionName: String,
    onStart: () -> Unit,
    onRequestPermission: () -> Unit,
    onSpeak: () -> Unit,
    onChangeSettings: ((UserSettings) -> UserSettings) -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAppSettings: () -> Unit,
    showAdPrivacy: Boolean = false,
    onOpenAdPrivacy: () -> Unit = {},
) {
    if (!settings.onboarded) {
        Scaffold { pad -> Onboarding(Modifier.padding(pad), onStart) }
        return
    }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(painterResource(t.icon), contentDescription = null, modifier = Modifier.size(30.dp)) },
                        label = { Text(t.label, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            when (tab) {
                Tab.HOME -> HomeScreen(
                    today = today,
                    steps = history[today] ?: 0,
                    settings = settings,
                    status = status,
                    permissionButtonText = permissionButtonText,
                    onRequestPermission = onRequestPermission,
                    onSpeak = onSpeak,
                )
                Tab.HISTORY -> HistoryScreen(today, history, settings.goal)
                Tab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    versionName = versionName,
                    onChange = onChangeSettings,
                    onOpenPrivacy = onOpenPrivacy,
                    onOpenAppSettings = onOpenAppSettings,
                    showAdPrivacy = showAdPrivacy,
                    onOpenAdPrivacy = onOpenAdPrivacy,
                )
            }
        }
    }
}

@Composable
private fun Onboarding(modifier: Modifier, onStart: () -> Unit) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Icon(
            painterResource(R.drawable.ic_walk),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(120.dp),
        )
        Text("튼튼 만보기", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(
            "휴대폰을 주머니나 가방에 넣고 걷기만 하세요.\n걸음 수를 자동으로 세어 드려요.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        SectionCard {
            Text("✔ 큰 글씨로 한눈에", style = MaterialTheme.typography.titleMedium)
            Text("✔ 걸음 수를 소리로 읽어 드려요", style = MaterialTheme.typography.titleMedium)
            Text("✔ 기록은 휴대폰 안에만 저장", style = MaterialTheme.typography.titleMedium)
            Text("✔ 회원가입 없이 바로 사용", style = MaterialTheme.typography.titleMedium)
        }
        Text(
            "다음 화면에서 '신체 활동'과 '알림'을 허용해 주세요.\n그래야 걸음을 셀 수 있어요.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onStart,
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
            shape = RoundedCornerShape(20.dp),
        ) { Text("시작하기", style = MaterialTheme.typography.headlineMedium) }
    }
}
