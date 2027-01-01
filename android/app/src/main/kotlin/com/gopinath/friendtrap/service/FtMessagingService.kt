package com.gopinath.friendtrap.service

import com.baniantree.lang.tr
import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.gopinath.friendtrap.MainActivity
import com.gopinath.friendtrap.R
import com.gopinath.friendtrap.data.UserRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class FtMessagingService : FirebaseMessagingService() {
    @Inject lateinit var users: UserRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) { scope.launch { users.registerDevice(token) } }

    override fun onMessageReceived(message: RemoteMessage) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["message"].orEmpty()
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            message.data["quizId"]?.let { putExtra(MainActivity.EXTRA_QUIZ_ID, it) }
            putExtra(MainActivity.EXTRA_OPEN_NOTIFICATIONS, true)
        }
        val pi = PendingIntent.getActivity(this, title.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val channel = if (message.data["type"] == "weekly") "friendtrap_weekly" else "friendtrap_activity"
        val n = NotificationCompat.Builder(this, channel).setSmallIcon(R.drawable.ic_notification).setColor(0xFF7657F6.toInt())
            .setContentTitle(tr(title)).setContentText(tr(body)).setStyle(NotificationCompat.BigTextStyle().bigText(tr(body)))
            .setAutoCancel(true).setContentIntent(pi).build()
        NotificationManagerCompat.from(this).notify(message.messageId?.hashCode() ?: title.hashCode(), n)
    }
}
