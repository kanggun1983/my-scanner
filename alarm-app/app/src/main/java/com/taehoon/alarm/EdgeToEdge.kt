package com.taehoon.alarm

import android.app.Activity
import android.graphics.Color
import android.os.Build
import androidx.core.view.WindowCompat

/** 상태바·내비게이션바까지 배경을 깔고, 아이콘 색만 맞춤 (안드로이드 15 화면 꽉 채우기 대응) */
fun Activity.edgeToEdge(lightBackground: Boolean) {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    @Suppress("DEPRECATION")
    window.statusBarColor = Color.TRANSPARENT
    @Suppress("DEPRECATION")
    window.navigationBarColor = if (Build.VERSION.SDK_INT >= 27 || !lightBackground) Color.TRANSPARENT else 0x33000000
    if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = lightBackground
        isAppearanceLightNavigationBars = lightBackground
    }
}
