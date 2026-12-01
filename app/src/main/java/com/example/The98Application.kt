package com.example

import android.app.Application
import com.example.firebase.FirebaseModule
import com.example.notifications.NotificationChannels

class The98Application : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseModule.initialize(this)
        NotificationChannels.createAll(this)
    }
}
