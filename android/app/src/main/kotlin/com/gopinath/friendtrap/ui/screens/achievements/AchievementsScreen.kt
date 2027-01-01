package com.gopinath.friendtrap.ui.screens.achievements

import com.baniantree.lang.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.EngagementRepository
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.designsystem.components.FtCard
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.AchievementType
import com.gopinath.friendtrap.domain.rules.AchievementRules
import com.gopinath.friendtrap.domain.rules.ActivityFacts
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class BadgeRow(val type: AchievementType, val unlockedAt: Long?, val progress: Float)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AchievementsViewModel @Inject constructor(sessions: SessionRepository, engagement: EngagementRepository) : ViewModel() {
    val rows = sessions.session.flatMapLatest { s ->
        val uid = s.uid ?: return@flatMapLatest flowOf(emptyList())
        engagement.achievements(uid).map { unlocked ->
            val st = s.profile?.stats
            // Progress bars come from the profile counters; the badges themselves are unlocked only by the server.
            val facts = ActivityFacts(quizzesPublished = st?.quizzesCreated ?: 0, totalParticipants = st?.totalParticipants ?: 0)
            AchievementType.entries.map { t -> val u = unlocked.firstOrNull { it.type == t }; BadgeRow(t, u?.unlockedAtMillis, if (u != null) 1f else AchievementRules.progress(t, facts)) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@Composable
fun AchievementsScreen(n: Navigator, vm: AchievementsViewModel = hiltViewModel()) {
    val rows by vm.rows.collectAsState()
    FtScreen("Achievements", onBack = n::back) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.padding(pad), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows, key = { it.type.key }) { r ->
                val unlocked = r.unlockedAt != null
                FtCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().alpha(if (unlocked) 1f else 0.6f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (unlocked) r.type.emoji else "🔒", style = MaterialTheme.typography.displaySmall)
                        Text(r.type.title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                        Text(r.type.description, style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        if (unlocked) Text("Unlocked ${Format.date(r.unlockedAt!!)}", style = MaterialTheme.typography.labelSmall, color = Ft.colors.success)
                        else LinearProgressIndicator({ r.progress }, Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)), drawStopIndicator = {})
                    }
                }
            }
        }
    }
}
