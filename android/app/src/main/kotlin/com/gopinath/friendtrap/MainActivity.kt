package com.gopinath.friendtrap

import com.baniantree.lang.KeepLayout
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavHostController
import com.gopinath.friendtrap.designsystem.theme.FriendTrapTheme
import com.gopinath.friendtrap.ui.navigation.FriendTrapRoot
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var navController: NavHostController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FriendTrapTheme {
                KeepLayout {
                    FriendTrapRoot(
                        onNavController = { navController = it },
                        openNotifications = intent?.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false) == true,
                    )
                }
            }
        }
    }

    /** singleTask: App Links that arrive while the app is open are routed by the nav graph's deep links. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        navController?.handleDeepLink(intent)
    }

    companion object {
        const val EXTRA_QUIZ_ID = "quizId"
        const val EXTRA_OPEN_NOTIFICATIONS = "openNotifications"
    }
}
