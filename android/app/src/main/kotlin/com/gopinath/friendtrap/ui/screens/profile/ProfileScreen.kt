package com.gopinath.friendtrap.ui.screens.profile

import com.baniantree.lang.asTyped
import com.baniantree.lang.tr
import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.Achievement
import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.domain.model.QuizStatus
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ProfileUi(val session: Session? = null, val quizzes: List<PublishedQuiz> = emptyList(), val attempts: List<MyAttempt> = emptyList(), val achievements: List<Achievement> = emptyList())

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProfileViewModel @Inject constructor(sessions: SessionRepository, quizzes: QuizRepository, attempts: AttemptRepository, engagement: EngagementRepository) : ViewModel() {
    private val uid = sessions.session.map { it.uid }.distinctUntilChanged()
    val ui = combine(
        sessions.session,
        uid.flatMapLatest { if (it == null) flowOf(emptyList()) else quizzes.myQuizzes(it) },
        uid.flatMapLatest { if (it == null) flowOf(emptyList()) else attempts.mine(it) },
        uid.flatMapLatest { if (it == null) flowOf(emptyList()) else engagement.achievements(it) },
    ) { s, q, a, ach -> ProfileUi(s, q, a, ach) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUi())
}

@Composable
fun ProfileScreen(n: Navigator, vm: ProfileViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    val p = ui.session?.profile
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(Ft.colors.heroGradient).statusBarsPadding().padding(20.dp)) {
                Row(Modifier.align(Alignment.TopEnd)) {
                    IconButton(onClick = { n.to(Settings) }) { Icon(Icons.Rounded.Settings, "Settings", tint = Color.White) }
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    ProfileAvatar(p?.displayName ?: "Guest", p?.photoUrl, size = 96.dp, ring = Color.White, anonymous = p == null)
                    Spacer(Modifier.height(10.dp))
                    Text(asTyped(p?.displayName ?: tr("Guest")), style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    if (p != null) Text(asTyped("@${p.username}" + if (ui.session?.isPremium == true) "  ·  " + tr("✨ Premium") else ""), style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                    if (!p?.bio.isNullOrBlank()) Text(asTyped(p!!.bio), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f), modifier = Modifier.padding(top = 6.dp))
                    if (p != null) Text("Joined ${Format.date(p.createdAtMillis)}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(12.dp))
                    if (p != null) OutlinedButton(onClick = { n.to(EditProfile) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.6f))) { Text("Edit Profile") }
                    else Button(onClick = { n.to(Auth()) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = MaterialTheme.colorScheme.primary)) { Text("Create account") }
                }
            }
        }
        if (p != null) item {
            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${p.stats.quizzesCreated}", "Quizzes created", Modifier.weight(1f))
                StatTile("${p.stats.totalParticipants}", "Participants", Modifier.weight(1f))
                StatTile("${ui.achievements.size}", "Achievements", Modifier.weight(1f))
            }
        }
        if (ui.achievements.isNotEmpty()) item {
            SectionHeader("My Achievements", Modifier.padding(horizontal = 20.dp), action = "See all", onAction = { n.to(Achievements) })
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.achievements) { a -> FtCard(Modifier.width(110.dp)) { Text(a.type.emoji, style = MaterialTheme.typography.headlineMedium); Text(a.type.title, style = MaterialTheme.typography.labelMedium, maxLines = 2) } }
            }
        } else if (p != null) item {
            TextButton(onClick = { n.to(Achievements) }, Modifier.padding(horizontal = 12.dp)) { Text("🏅 See achievements you can unlock") }
        }
        item {
            TabRow(tab, Modifier.padding(top = 12.dp), containerColor = Color.Transparent) {
                Tab(tab == 0, { tab = 0 }, text = { Text("My Quizzes") })
                Tab(tab == 1, { tab = 1 }, text = { Text("My Attempts") })
            }
        }
        if (tab == 0) {
            if (ui.quizzes.isEmpty()) item { EmptyState("📝", "No quizzes yet", "Create one and send it to your group.", actionText = if (p != null) "Create quiz" else null, onAction = { n.to(Editor()) }) }
            items(ui.quizzes, key = { it.id }) { q ->
                FtCard(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = { n.to(OwnerResults(q.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(QuizThemeBrushes.brush(q.theme.key)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(q.title, style = MaterialTheme.typography.titleSmall)
                            Text("${q.stats.totalAttempts} played · avg ${q.stats.averageScore.toInt()}%" + if (q.status == QuizStatus.DISABLED) " · disabled" else "",
                                style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                        }
                        Icon(Icons.Rounded.ChevronRight, null)
                    }
                }
            }
        } else {
            if (ui.attempts.isEmpty()) item { EmptyState("🎯", "No attempts yet", "Quizzes you play from friends' links show up here.") }
            items(ui.attempts, key = { it.id }) { a ->
                LeaderboardItem(0, a.quizTitle, null, "${a.score}%", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), subtitle = "${a.ownerName} · ${Format.relative(a.completedAtMillis)}")
            }
        }
    }
}
