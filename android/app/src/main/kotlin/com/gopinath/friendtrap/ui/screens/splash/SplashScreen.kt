package com.gopinath.friendtrap.ui.screens.splash

import com.baniantree.lang.tr
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.baniantree.lang.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.R
import com.gopinath.friendtrap.data.PreferencesRepository
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(private val prefs: PreferencesRepository, private val session: SessionRepository) : ViewModel() {
    val route = MutableStateFlow<Any?>(null)
    init {
        viewModelScope.launch {
            delay(900) // let the logo animation land
            val onboarded = prefs.onboardingDone.first()
            val s = withTimeoutOrNull(6000) { session.session.first { it.loaded } } ?: session.session.value
            route.value = when {
                !onboarded -> Onboarding
                s.user == null -> Auth()
                s.user.isAnonymous -> Main // a guest who already played can keep exploring
                s.profile == null -> ProfileSetup
                else -> Main
            }
        }
    }
}

@Composable
fun SplashScreen(onRoute: (Any) -> Unit, openNotifications: Boolean, vm: SplashViewModel = hiltViewModel()) {
    val route by vm.route.collectAsState()
    LaunchedEffect(route) { route?.let { onRoute(it); if (openNotifications && it == Main) onRoute(Notifications) } }
    val scale = remember { Animatable(0.4f) }
    val rot = remember { Animatable(-25f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 220f)) }
        launch { rot.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 200f)) }
        alpha.animateTo(1f, tween(600, 250))
    }
    Box(Modifier.fillMaxSize().background(Ft.colors.heroGradient), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(132.dp).scale(scale.value).rotate(rot.value).clip(RoundedCornerShape(40.dp)).background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center) {
                androidx.compose.foundation.Image(painterResource(R.drawable.ic_logo_foreground), contentDescription = null, modifier = Modifier.size(150.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text("FriendTrap", style = MaterialTheme.typography.displayMedium, color = Color.White, modifier = Modifier.alpha(alpha.value))
            Spacer(Modifier.height(8.dp))
            Text("How well do your friends know you?", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center, modifier = Modifier.alpha(alpha.value).padding(horizontal = 32.dp))
            Spacer(Modifier.height(40.dp))
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(28.dp).alpha(alpha.value))
        }
    }
}
