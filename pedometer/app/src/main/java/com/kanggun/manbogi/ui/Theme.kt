package com.kanggun.manbogi.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.kanggun.manbogi.ThemeMode
import com.kanggun.manbogi.UserSettings

// 노령층도 잘 보이도록 대비가 높은 색을 씁니다.
private val Light = lightColorScheme(
    primary = Color(0xFF1B7F3B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFD6),
    onPrimaryContainer = Color(0xFF00210B),
    secondary = Color(0xFFB4570B),
    onSecondary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFF0F3F0),
    onSurfaceVariant = Color(0xFF333833),
    outline = Color(0xFF6F7A70),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF7EE29B),
    onPrimary = Color(0xFF00391A),
    primaryContainer = Color(0xFF145C2B),
    onPrimaryContainer = Color(0xFFCDEFD6),
    secondary = Color(0xFFFFB77C),
    onSecondary = Color(0xFF4A2800),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1C211D),
    onSurfaceVariant = Color(0xFFD5DBD5),
    outline = Color(0xFF8C968D),
    error = Color(0xFFFFB4AB),
)

private val BigType = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    bodyLarge = TextStyle(fontSize = 19.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
    labelLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    labelMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
)

@Composable
fun ManbogiTheme(settings: UserSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val base = LocalDensity.current
    // 앱 안의 '글자 크기' 설정을 휴대폰 글자 크기 위에 곱해서 적용 (너무 커지지 않게 상한)
    val fontScale = (base.fontScale * settings.textSize.scale).coerceAtMost(2.0f)
    CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = BigType,
            content = content,
        )
    }
}
