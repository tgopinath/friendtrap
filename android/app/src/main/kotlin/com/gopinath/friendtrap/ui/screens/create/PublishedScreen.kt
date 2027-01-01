package com.gopinath.friendtrap.ui.screens.create

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.google.firebase.messaging.FirebaseMessaging
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.ui.common.*
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@HiltViewModel
class PublishedViewModel @Inject constructor(
    handle: SavedStateHandle, private val quizzes: QuizRepository, private val sessions: SessionRepository,
    private val prefs: PreferencesRepository, private val users: UserRepository,
) : ViewModel() {
    val route = handle.toRoute<Published>()
    val url = ShareLinks.quizUrl(BuildConfig.LINK_HOST, route.slug, accessKey = route.accessKey, ref = sessions.session.value.uid)
    val quiz = quizzes.quiz(route.quizId)
    val ownerName = sessions.session.map { it.profile?.displayName ?: "me" }
    fun shared(channel: ShareChannel) = viewModelScope.launch { quizzes.recordShare(route.quizId, channel.key) }
    suspend fun shouldAskNotifications(): Boolean = !prefs.askedNotifications().also { prefs.setAskedNotifications() }
    fun registerPush() = viewModelScope.launch { runCatching { users.registerDevice(FirebaseMessaging.getInstance().token.await()) } }
}

@Composable
fun PublishedScreen(n: Navigator, vm: PublishedViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val quiz by vm.quiz.collectAsState(null)
    val owner by vm.ownerName.collectAsState("me")
    var copied by remember { mutableStateOf(false) }
    val qr = remember(vm.url) { QrCode.bitmap(vm.url) }
    val message = ShareLinks.inviteMessage(vm.url)
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.registerPush() }
    LaunchedEffect(Unit) {
        // Ask for notifications in context: right after publishing, when "someone finished your quiz" is meaningful.
        if (vm.shouldAskNotifications()) {
            if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.registerPush()
        } else vm.registerPush()
    }
    LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(2000); copied = false } }

    fun share(c: ShareChannel) {
        vm.shared(c)
        when (c) {
            ShareChannel.COPY -> { Sharing.copy(context, "FriendTrap link", vm.url); copied = true }
            ShareChannel.INSTAGRAM -> {
                val card = CardRenderer.inviteCard(owner, quiz?.title ?: "My FriendTrap", vm.url.removePrefix("https://"), qr)
                if (!Sharing.shareToInstagramStory(context, card, vm.url)) Sharing.shareImage(context, card, message)
            }
            else -> Sharing.shareText(context, message, c)
        }
    }

    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 260f)) }
    val wobble by rememberInfiniteTransition(label = "card").animateFloat(-2f, 2f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "r")

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).systemBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth()) { IconButton(onClick = { n.replaceAll(Main) }) { Icon(Icons.Rounded.Close, "Close") } }
        Text("🎉", style = MaterialTheme.typography.displayLarge, modifier = Modifier.scale(pop.value))
        Text("Your FriendTrap is ready!", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        Text(quiz?.title ?: "", style = MaterialTheme.typography.titleMedium, color = Ft.colors.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        ShareCard("Think you know $owner? 😏", "Take the challenge and find out who's the real BFF.", vm.url.removePrefix("https://"),
            Modifier.rotate(wobble).scale(pop.value))
        Spacer(Modifier.height(16.dp))
        FtCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(vm.url, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2)
                FilledTonalButton(onClick = { share(ShareChannel.COPY) }, shape = RoundedCornerShape(14.dp)) {
                    Icon(if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (copied) "Copied!" else "Copy")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RoundActionButton("WhatsApp", Icons.Rounded.Chat, Color(0xFF25D366), { share(ShareChannel.WHATSAPP) })
            RoundActionButton("Instagram", Icons.Rounded.CameraAlt, Color(0xFFE1306C), { share(ShareChannel.INSTAGRAM) })
            RoundActionButton("Telegram", Icons.Rounded.Send, Color(0xFF229ED9), { share(ShareChannel.TELEGRAM) })
            RoundActionButton("More", Icons.Rounded.IosShare, MaterialTheme.colorScheme.primary, { share(ShareChannel.MORE) })
        }
        Spacer(Modifier.height(20.dp))
        FtCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("QR Code Challenge", style = MaterialTheme.typography.titleMedium)
                Text("Perfect for parties, college fests and office events.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Image(qr.asImageBitmap(), "QR code for your quiz link", Modifier.size(200.dp).clip(RoundedCornerShape(16.dp)))
                TextButton(onClick = { vm.shared(ShareChannel.QR); Sharing.shareImage(context, CardRenderer.inviteCard(owner, quiz?.title ?: "", vm.url.removePrefix("https://"), qr), message, "qr") }) {
                    Icon(Icons.Rounded.QrCode2, null); Spacer(Modifier.width(6.dp)); Text("Share QR poster")
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Preview", { n.to(Play(vm.route.slug, vm.route.accessKey)) }, Modifier.weight(1f), icon = Icons.Rounded.Visibility)
            PrimaryButton("View results", { n.replaceAll(Main); n.to(OwnerResults(vm.route.quizId)) }, Modifier.weight(1f), icon = Icons.Rounded.Leaderboard)
        }
    }
}
