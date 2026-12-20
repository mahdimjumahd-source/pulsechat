package com.example

import android.app.Application
import com.example.notifications.PulseNotificationHelper

class PulseChatApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PulseNotificationHelper.createNotificationChannels(this)
    }
}
