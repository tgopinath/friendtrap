package com.gopinath.friendtrap

import com.baniantree.lang.Lang
import com.baniantree.lang.tr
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
        Lang.init(this)
        FirebaseSetup.init(this)
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("friendtrap_activity", tr(getString(R.string.channel_activity)), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = tr(getString(R.string.channel_activity_desc)) })
        nm.createNotificationChannel(NotificationChannel("friendtrap_weekly", tr(getString(R.string.channel_weekly)), NotificationManager.IMPORTANCE_LOW))
    }
}
