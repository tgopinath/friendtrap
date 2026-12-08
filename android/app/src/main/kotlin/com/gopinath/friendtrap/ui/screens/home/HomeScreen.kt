package com.gopinath.friendtrap.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.ui.common.AdBanner
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.common.ShareChannel
import com.gopinath.friendtrap.ui.common.Sharing
import com.gopinath.friendtrap.ui.navigation.*

@Composable
fun HomeScreen(n: Navigator, onTab: (Any) -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    val s = ui.session
    if (ui.loading) { SkeletonList(); return }

    fun create() { if (s?.isRegistered == true) onTab(CreateTab) else n.to(Auth("Create a free account to make your own FriendTrap.")) }

    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(s?.profile?.displayName ?: "Guest", s?.profile?.photoUrl, size = 46.dp, anonymous = s?.isRegistered != true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Hey, ${s?.profile?.username ?: "friend"}! 👋", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (ui.streak > 1) Text("🔥 ${ui.streak}-day friendship streak", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                }
                BadgedBox(badge = { if (ui.unread > 0) Badge { Text("${ui.unread}") } }) {
                    IconButton(onClick = { if (s?.isRegistered == true) n.to(Notifications) else n.to(Auth()) }) { Icon(Icons.Rounded.Notifications, "Notifications") }
                }
            }
        }
        item {
            GradientCard(Ft.colors.heroGradient, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                Text("How well do your friends know you?", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Create your quiz and put your friends to the test.", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
                Spacer(Modifier.height(18.dp))
                Button(onClick = ::create, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(18.dp), modifier = Modifier.heightIn(min = 52.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(8.dp)); Text("Create My Quiz", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (s?.isRegistered == true) item {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Format.count(ui.stats.totalAttempts), "Quiz attempts", Modifier.weight(1f), "🎯")
                StatTile(Format.count(ui.stats.participants), "Participants", Modifier.weight(1f), "👥")
            }
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(if (ui.stats.totalAttempts == 0) "–" else "${ui.stats.highest}%", "Highest score", Modifier.weight(1f), "🏆")
                StatTile(if (ui.stats.totalAttempts == 0) "–" else "${ui.stats.average}%", "Average score", Modifier.weight(1f), "📊")
            }
        }
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                SectionHeader("Your Active Quiz", action = if (ui.quizzes.size > 1) "All quizzes" else null, onAction = { onTab(ProfileTab) })
                val q = ui.activeQuiz
                if (q == null) EmptyState("📝", "No quiz yet", "Your first FriendTrap takes about a minute.", actionText = "Create My Quiz", onAction = ::create)
                else ActiveQuizCard(q, onShare = { vm.share(q) { Sharing.shareText(context, ShareLinks.inviteMessage(it), ShareChannel.WHATSAPP) } }, onResults = { n.to(OwnerResults(q.id)) })
            }
        }
        if (ui.champions.isNotEmpty()) item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                SectionHeader("Your Friendship Champions", action = "See all", onAction = { ui.activeQuiz?.let { n.to(OwnerResults(it.id)) } })
                FtCard(Modifier.fillMaxWidth()) {
                    Podium(ui.champions.map { Triple(if (it.isAnonymous) "Anonymous" else it.participantName, it.participantPhoto, "${it.score}%") })
                }
            }
        }
        item { AdBanner(vm.bannerUnit, ui.adsReady, Modifier.padding(horizontal = 20.dp)) }
        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                SectionHeader("Trending Challenges", Modifier.padding(horizontal = 20.dp), action = "All templates", onAction = { if (s?.isRegistered == true) n.to(Templates) else n.to(Auth()) })
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(ui.templates, key = { it.id }) { t ->
                        GradientCard(QuizThemeBrushes.fromHex(t.gradient), Modifier.width(200.dp).height(170.dp),
                            onClick = { if (s?.isRegistered == true) n.to(Editor(templateId = t.id)) else n.to(Auth("Sign up to use the ${t.title} template.")) }) {
                            Text(t.emoji, style = MaterialTheme.typography.headlineLarge)
                            Spacer(Modifier.weight(1f))
                            Text(t.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2)
                            Text("${t.questions.size} questions · Play now", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
            }
        }
        if (ui.activity.isNotEmpty()) item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                SectionHeader("Recent Activity", action = "View all", onAction = { n.to(Notifications) })
                FtCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                    ui.activity.forEach { a ->
                        ListItem(
                            headlineContent = { Text(a.title, style = MaterialTheme.typography.titleSmall) },
                            supportingContent = { Text(a.message, style = MaterialTheme.typography.bodySmall, maxLines = 2) },
                            leadingContent = { Text(activityEmoji(a.type), style = MaterialTheme.typography.titleLarge) },
                            trailingContent = { Text(Format.relative(a.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = Ft.colors.muted) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        }
        item {
            GradientCard(Ft.colors.accentGradient, Modifier.padding(20.dp).fillMaxWidth(), onClick = ::create) {
                Text("Think your friends know you? Prove it!", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text("Make a quiz, drop it in your group chat, watch the scores roll in.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f))
            }
        }
    }
}

fun activityEmoji(type: String) = when (type) {
    "quiz_completed" -> "🎯"; "perfect_score" -> "💯"; "milestone" -> "🚀"; "achievement" -> "🏅"; "weekly" -> "📈"; else -> "✨"
}

@Composable
private fun ActiveQuizCard(q: PublishedQuiz, onShare: () -> Unit, onResults: () -> Unit) {
    FtCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(QuizThemeBrushes.brush(q.theme.key))) {
            if (q.coverImage != null) coil3.compose.AsyncImage(q.coverImage, null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Text("${q.questionCount} questions", style = MaterialTheme.typography.labelMedium, color = Color.White,
                modifier = Modifier.padding(12.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        Column(Modifier.padding(16.dp)) {
            Text(q.title, style = MaterialTheme.typography.titleLarge, maxLines = 2)
            Text("${q.stats.totalAttempts} friends played · avg ${q.stats.averageScore.toInt()}%", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Share", onShare, Modifier.weight(1f), icon = Icons.Rounded.Share)
                SecondaryButton("Results", onResults, Modifier.weight(1f), icon = Icons.Rounded.Leaderboard)
            }
        }
    }
}
