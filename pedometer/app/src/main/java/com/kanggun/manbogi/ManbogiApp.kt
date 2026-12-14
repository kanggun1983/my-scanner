package com.kanggun.manbogi

import android.app.Application

class ManbogiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StepStore.init(this)
        Notifications.createChannels(this)
    }
}
