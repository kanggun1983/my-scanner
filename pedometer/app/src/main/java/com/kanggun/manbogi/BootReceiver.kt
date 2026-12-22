package com.kanggun.manbogi

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 휴대폰을 다시 켜거나 앱이 업데이트되면 걸음 세기를 다시 시작합니다. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                StepStore.init(context)
                if (StepStore.settings.value.onboarded) StepService.start(context)
            }
        }
    }
}
