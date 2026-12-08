package com.gopinath.friendtrap

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.gopinath.friendtrap.data.FirebaseSetup
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class FriendTrapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseSetup.init(this)
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("friendtrap_activity", getString(R.string.channel_activity), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = getString(R.string.channel_activity_desc) })
        nm.createNotificationChannel(NotificationChannel("friendtrap_weekly", getString(R.string.channel_weekly), NotificationManager.IMPORTANCE_LOW))
    }
}
