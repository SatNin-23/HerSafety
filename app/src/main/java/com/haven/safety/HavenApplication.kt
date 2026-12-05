package com.haven.safety

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class HavenApplication : Application() {

    companion object {
        const val EMERGENCY_CHANNEL_ID = "haven_emergency_channel"
        const val EMERGENCY_CHANNEL_NAME = "Emergency & Safety Alert Service"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                EMERGENCY_CHANNEL_ID,
                EMERGENCY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Active safety monitoring, journey tracking, and SOS dispatch status"
                enableVibration(true)
                setShowBadge(true)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }
}
