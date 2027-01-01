package com.gopinath.friendtrap.ui.screens.leaderboard

import com.baniantree.lang.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.LeaderboardEntry
import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BoardUi(
    val period: LeaderboardPeriod = LeaderboardPeriod.WEEK, val entries: List<LeaderboardEntry> = emptyList(),
    val quizEntries: List<QuizBoardEntry> = emptyList(), val myQuizzes: List<PublishedQuiz> = emptyList(), val quizId: String? = null,
    val loading: Boolean = true, val error: String? = null, val myUid: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LeaderboardViewModel @Inject constructor(private val repo: EngagementRepository, quizzes: QuizRepository, sessions: SessionRepository) : ViewModel() {
    val ui = MutableStateFlow(BoardUi(myUid = sessions.session.value.uid))
    init {
        load()
        viewModelScope.launch {
            sessions.session.map { it.takeIf { s -> s.isRegistered }?.uid }.distinctUntilChanged()
                .flatMapLatest { if (it == null) flowOf(emptyList()) else quizzes.myQuizzes(it) }
                .collect { q -> ui.update { it.copy(myQuizzes = q, quizId = it.quizId ?: q.firstOrNull()?.id) } }
        }
    }
    fun period(p: LeaderboardPeriod) { ui.update { it.copy(period = p) }; load() }
    fun quiz(id: String) { ui.update { it.copy(quizId = id) }; load() }
    fun load() = viewModelScope.launch {
        ui.update { it.copy(loading = true, error = null) }
        val s = ui.value
        if (s.period == LeaderboardPeriod.QUIZ) {
            val id = s.quizId ?: run { ui.update { it.copy(loading = false, quizEntries = emptyList()) }; return@launch }
            repo.quizLeaderboard(id).fold({ e -> ui.update { it.copy(loading = false, quizEntries = e) } }, { t -> ui.update { it.copy(loading = false, error = t.message) } })
        } else repo.leaderboard(s.period).fold({ e -> ui.update { it.copy(loading = false, entries = e) } }, { t -> ui.update { it.copy(loading = false, error = t.message) } })
    }
}

@Composable
fun LeaderboardScreen(n: Navigator, vm: LeaderboardViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Friendship Leaderboard", style = MaterialTheme.typography.headlineLarge)
            Text("Points = your friendship scores across friends' quizzes.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LeaderboardPeriod.entries) { p -> FtChip(if (p == LeaderboardPeriod.QUIZ) "My quiz" else p.label, ui.period == p, { vm.period(p) }) }
            }
            if (ui.period == LeaderboardPeriod.QUIZ && ui.myQuizzes.size > 1) LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ui.myQuizzes) { q -> FilterChip(ui.quizId == q.id, { vm.quiz(q.id) }, { Text(q.title, maxLines = 1) }) }
            }
        }
        when {
            ui.loading -> item { SkeletonList(4) }
            ui.error != null -> item { ErrorState(ui.error!!, { vm.load() }) }
            ui.period == LeaderboardPeriod.QUIZ -> {
                if (ui.quizEntries.isEmpty()) item { EmptyState("🏁", "No scores yet", if (ui.myQuizzes.isEmpty()) "Publish a quiz to get a leaderboard of your friends." else "Share your quiz. Friends who play show up here.") }
                else {
                    item { FtCard(Modifier.fillMaxWidth()) { Podium(ui.quizEntries.take(3).map { Triple(it.displayName, it.photoUrl, "${it.score}%") }) } }
                    items(ui.quizEntries.drop(3).withIndex().toList()) { (i, e) -> LeaderboardItem(i + 4, e.displayName, e.photoUrl, "${e.score}%", subtitle = "${e.correct}/${e.total} correct") }
                }
            }
            ui.entries.isEmpty() -> item { EmptyState("🏆", "The board is empty", "Play your friends' quizzes to earn points this ${if (ui.period == LeaderboardPeriod.MONTH) "month" else "week"}.") }
            else -> {
                item { FtCard(Modifier.fillMaxWidth()) { Podium(ui.entries.take(3).map { Triple(it.displayName, it.photoUrl, "${it.points} pts") }) } }
                items(ui.entries.drop(3), key = { it.uid }) { e ->
                    LeaderboardItem(e.rank, e.displayName, e.photoUrl, "${e.points}", subtitle = "@${e.username ?: ""} · ${e.quizzesPlayed} quizzes",
                        badge = when { e.perfectCount >= 3 -> "💯"; e.bestScore == 100 -> "🏆"; else -> null }, highlight = e.uid == ui.myUid)
                }
            }
        }
    }
}
