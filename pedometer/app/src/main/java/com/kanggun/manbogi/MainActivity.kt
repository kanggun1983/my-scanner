package com.kanggun.manbogi

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanggun.manbogi.ui.ManbogiApp
import com.kanggun.manbogi.ui.ManbogiTheme
import com.kanggun.manbogi.ui.StepStatus
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private var hasPermission by mutableStateOf(true)
    /** 권한을 한 번 거절하면 다음에는 휴대폰 설정 화면으로 안내 */
    private var deniedOnce by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = StepService.hasPermission(this)
        if (hasPermission) StepService.start(this) else deniedOnce = true
        StepWidget.update(this, force = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        StepStore.init(this)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale.KOREAN) ?: TextToSpeech.LANG_NOT_SUPPORTED
                ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(0.9f)
            }
        }

        Ads.start(this)

        val hasSensor = StepService.hasStepSensor(this)
        val versionName = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: ""

        setContent {
            val settings by StepStore.settings.collectAsStateWithLifecycle()
            val history by StepStore.history.collectAsStateWithLifecycle()
            val today by StepStore.today.collectAsStateWithLifecycle()
            val adPrivacy by Ads.privacyOptionsRequired.collectAsStateWithLifecycle()
            val status = when {
                !hasSensor -> StepStatus.NO_SENSOR
                !hasPermission -> StepStatus.NEED_PERMISSION
                else -> StepStatus.OK
            }
            ManbogiTheme(settings) {
                ManbogiApp(
                    today = today,
                    history = history,
                    settings = settings,
                    status = status,
                    permissionButtonText = if (deniedOnce) "설정에서 허용하기" else "허용하기",
                    versionName = versionName,
                    onStart = {
                        StepStore.updateSettings { it.copy(onboarded = true) }
                        requestPermissions()
                    },
                    onRequestPermission = {
                        if (deniedOnce) openAppSettings() else requestPermissions()
                    },
                    onSpeak = { speakToday() },
                    onChangeSettings = { t ->
                        StepStore.updateSettings(t)
                        Notifications.updateSteps(this)
                        StepWidget.update(this, force = true)
                    },
                    onOpenPrivacy = {
                        openUrl(PRIVACY_URL)
                    },
                    onOpenAppSettings = { openAppSettings() },
                    showAdPrivacy = adPrivacy,
                    onOpenAdPrivacy = { Ads.showPrivacyOptions(this) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        StepStore.refreshDate()
        hasPermission = StepService.hasPermission(this)
        if (StepStore.settings.value.onboarded) StepService.start(this)
        StepWidget.update(this, force = true)
    }

    override fun onPause() {
        super.onPause()
        StepWidget.update(this, force = true)
    }

    override fun onDestroy() {
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun requestPermissions() {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isEmpty()) {
            StepService.start(this)
        } else {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }

    private fun speakToday() {
        val steps = StepStore.todaySteps()
        val goal = StepStore.settings.value.goal
        val text = buildString {
            append("오늘 ${steps}걸음 걸으셨어요. ")
            if (steps >= goal) append("목표를 달성했어요. 정말 잘하셨어요.")
            else append("목표까지 ${goal - steps}걸음 남았어요.")
        }
        val engine = tts
        if (engine == null || !ttsReady) {
            Toast.makeText(this, text, Toast.LENGTH_LONG).show()
            return
        }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "today")
    }

    private fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        )
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    companion object {
        const val PRIVACY_URL = "https://kanggun1983.github.io/my-scanner/pedometer/privacy.html"
    }
}
