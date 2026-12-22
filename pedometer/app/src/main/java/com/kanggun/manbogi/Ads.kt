package com.kanggun.manbogi

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 광고를 한곳에서 관리합니다.
 * - 지금: 기록·설정 화면 맨 아래 배너 1개 (오늘 화면·위젯·알림에는 광고 없음)
 * - 나중에 전면광고를 넣으면 여기서 '하루 1번, 설치 후 며칠 뒤부터' 같은 규칙을 지킵니다.
 */
object Ads {
    private val bannerId: String = BuildConfig.ADMOB_BANNER_ID
    val enabled: Boolean get() = bannerId.isNotEmpty()

    private val started = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    /** 유럽 등에서 '광고 개인정보 설정' 버튼을 보여야 하는지 */
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    /** 동의 확인(필요한 지역만 동의 창) 후 광고 SDK 시작. 앱 화면이 뜰 때 한 번 부릅니다. */
    fun start(activity: Activity) {
        if (!enabled) return
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    updatePrivacy(consent)
                    if (consent.canRequestAds()) initSdk(activity)
                }
            },
            { /* 동의 정보를 못 받아도 이전 동의로 광고 가능하면 진행 */ if (consent.canRequestAds()) initSdk(activity) },
        )
        if (consent.canRequestAds()) initSdk(activity)
    }

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            updatePrivacy(UserMessagingPlatform.getConsentInformation(activity))
        }
    }

    private fun updatePrivacy(consent: ConsentInformation) {
        _privacyOptionsRequired.value = consent.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initSdk(context: Context) {
        if (!started.compareAndSet(false, true)) return
        Thread {
            MobileAds.initialize(context.applicationContext) { _ready.value = true }
        }.start()
    }

    /** 화면 폭에 맞춘 배너. 광고가 꺼져 있거나 준비 전이면 아무것도 그리지 않습니다. */
    @Composable
    fun Banner(modifier: Modifier = Modifier) {
        if (!enabled) return
        val isReady by ready.collectAsStateWithLifecycle()
        if (!isReady) return
        val context = LocalContext.current
        val widthDp = LocalConfiguration.current.screenWidthDp
        val adView = remember(widthDp) {
            AdView(context).apply {
                adUnitId = bannerId
                setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp))
                loadAd(AdRequest.Builder().build())
            }
        }
        DisposableEffect(adView) { onDispose { adView.destroy() } }
        AndroidView(
            factory = { adView },
            // 버튼과 붙어 있으면 실수로 누르기 쉬우므로 위아래 여백
            modifier = modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
    }
}
