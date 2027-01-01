package com.gopinath.friendtrap.ui.screens.owner

import com.baniantree.lang.asTyped
import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import com.baniantree.lang.tr
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.Attempt
import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.domain.model.QuizStatus
import com.gopinath.friendtrap.domain.rules.AttemptSort
import com.gopinath.friendtrap.domain.rules.LeaderboardSorter
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.ui.common.*
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OwnerUi(
    val quiz: PublishedQuiz? = null, val attempts: List<Attempt> = emptyList(), val sort: AttemptSort = AttemptSort.HIGHEST,
    val limit: Long = 30, val loading: Boolean = true, val selected: Set<String> = emptySet(), val message: String? = null,
    val accessKeyLink: String? = null, val busy: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OwnerResultsViewModel @Inject constructor(
    handle: SavedStateHandle, private val quizzes: QuizRepository, private val attempts: AttemptRepository,
    private val sessions: SessionRepository, private val users: UserRepository,
) : ViewModel() {
    val quizId = handle.toRoute<OwnerResults>().quizId
    private val sort = MutableStateFlow(AttemptSort.HIGHEST)
    private val limit = MutableStateFlow(30L)
    private val local = MutableStateFlow(OwnerUi())

    private val attemptFlow = combine(sort, limit, sessions.session.map { it.uid }.distinctUntilChanged()) { s, l, uid -> Triple(s, l, uid) }
        .flatMapLatest { (s, l, uid) ->
            if (uid == null) flowOf(emptyList())
            else attempts.forQuiz(quizId, uid, orderByScore = s != AttemptSort.RECENT, ascending = s == AttemptSort.LOWEST, limit = l)
                .map { LeaderboardSorter.sortAttempts(it, s) }
        }

    val ui: StateFlow<OwnerUi> = combine(quizzes.quiz(quizId), attemptFlow, sort, limit, local) { q, a, s, l, loc ->
        loc.copy(quiz = q, attempts = a, sort = s, limit = l, loading = q == null && loc.loading)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OwnerUi())

    init { viewModelScope.launch { sessions.session.first { it.loaded }; local.update { it.copy(loading = false) } } }

    fun share(q: PublishedQuiz, onUrl: (String) -> Unit) = viewModelScope.launch {
        onUrl(quizzes.shareUrl(q, BuildConfig.LINK_HOST, sessions.session.value.uid)); quizzes.recordShare(quizId, "system")
    }

    fun sort(s: AttemptSort) { sort.value = s }
    fun more() { limit.value += 30 }
    fun toggleSelect(id: String) = local.update { val s = it.selected; it.copy(selected = if (id in s) s - id else if (s.size < 2) s + id else s) }
    fun clearSelection() = local.update { it.copy(selected = emptySet()) }
    fun consume() = local.update { it.copy(message = null) }

    fun moderate(a: Attempt, action: String) = viewModelScope.launch {
        attempts.moderate(a.id, action).fold({ local.update { it.copy(message = when (action) { "delete" -> "Attempt deleted."; "hide" -> "${a.participantName} is hidden."; else -> "${a.participantName} is visible again." }) } },
            { t -> local.update { it.copy(message = t.message) } })
    }

    fun block(a: Attempt) = viewModelScope.launch {
        val uid = sessions.session.value.uid ?: return@launch
        users.block(uid, a.participantId, a.participantName).fold({ moderate(a, "hide"); local.update { it.copy(message = "${a.participantName} can't play your quizzes now.") } },
            { t -> local.update { it.copy(message = t.message) } })
    }

    fun setActive(active: Boolean) = viewModelScope.launch {
        local.update { it.copy(busy = true) }
        quizzes.setActive(quizId, active).fold({ local.update { it.copy(busy = false, message = if (active) "Quiz is live again." else "Quiz disabled. Nobody can play it until you turn it back on.") } },
            { t -> local.update { it.copy(busy = false, message = t.message) } })
    }

    fun delete(then: () -> Unit) = viewModelScope.launch {
        quizzes.delete(quizId).fold({ then() }, { t -> local.update { it.copy(message = t.message) } })
    }

}

@Composable
fun OwnerResultsScreen(n: Navigator, vm: OwnerResultsViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<Attempt?>(null) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    LaunchedEffect(ui.message) { ui.message?.let { snackbar.showSnackbar(tr(it)); vm.consume() } }
    val q = ui.quiz

    FtScreen("Results", onBack = n::back, snackbar = snackbar, actions = {
        if (q != null) IconButton(onClick = { vm.share(q) { Sharing.shareText(context, ShareLinks.inviteMessage(it), ShareChannel.MORE) } }) {
            Icon(Icons.Rounded.Share, "Share quiz again")
        }
    }) { pad ->
        if (q == null) { SkeletonList(modifier = Modifier.padding(pad)); return@FtScreen }
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(q.title, style = MaterialTheme.typography.headlineSmall)
                if (q.status == QuizStatus.DISABLED) Text("Disabled: friends can't play right now.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                val st = q.stats
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("${st.totalAttempts}", "Participants", Modifier.weight(1f)); StatTile("${st.averageScore.toInt()}%", "Average", Modifier.weight(1f))
                    StatTile("${st.completionRate}%", "Completion", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(if (st.totalAttempts == 0) "–" else "${st.highestScore}%", "Highest", Modifier.weight(1f))
                    StatTile(if (st.totalAttempts == 0) "–" else "${st.lowestScore}%", "Lowest", Modifier.weight(1f))
                    StatTile("${st.linkClicks}", "Link opens", Modifier.weight(1f))
                }
            }
            val top = LeaderboardSorter.champions(ui.attempts)
            if (top.isNotEmpty() && ui.sort == AttemptSort.HIGHEST) item {
                SectionHeader("Top performers")
                FtCard(Modifier.fillMaxWidth()) { Podium(top.map { Triple(if (it.isAnonymous) "Anonymous" else it.participantName, it.participantPhoto, "${it.score}%") }) }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(AttemptSort.HIGHEST to "Highest score", AttemptSort.RECENT to "Recent", AttemptSort.LOWEST to "Lowest score")) { (s, l) -> FtChip(l, ui.sort == s, { vm.sort(s) }) }
                }
                if (ui.selected.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${ui.selected.size}/2 selected to compare", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::clearSelection) { Text("Clear") }
                    Button(onClick = { val (a, b) = ui.selected.toList(); vm.clearSelection(); n.to(Compare(a, b)) }, enabled = ui.selected.size == 2) { Text("Compare") }
                }
            }
            if (ui.attempts.isEmpty()) item {
                EmptyState("📭", "No one has played yet", "Share your link in your group chat. Results show up here live.", actionText = "Share quiz", onAction = { vm.share(q) { Sharing.shareText(context, ShareLinks.inviteMessage(it), ShareChannel.WHATSAPP) } })
            }
            items(ui.attempts, key = { it.id }) { a ->
                val chosen = a.id in ui.selected
                FtCard(Modifier.fillMaxWidth(), onClick = { n.to(AttemptDetail(a.id, q.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(chosen, { vm.toggleSelect(a.id) })
                        ProfileAvatar(a.participantName, a.participantPhoto, size = 44.dp, anonymous = a.isAnonymous)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(asTyped((if (a.isAnonymous) tr("Anonymous 🎭") else a.participantName) + if (a.hiddenByOwner) " · " + tr("hidden") else ""), style = MaterialTheme.typography.titleSmall)
                            Text("${a.correctAnswers}/${a.totalQuestions} correct · ${Format.duration(a.durationSec)} · ${Format.relative(a.completedAtMillis)}",
                                style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                        }
                        Text("${a.score}%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        Box {
                            IconButton(onClick = { menuFor = a }) { Icon(Icons.Rounded.MoreVert, "Actions for ${a.participantName}") }
                            DropdownMenu(menuFor == a, { menuFor = null }) {
                                DropdownMenuItem({ Text("View answers") }, { menuFor = null; n.to(AttemptDetail(a.id, q.id)) })
                                DropdownMenuItem({ Text(if (a.hiddenByOwner) "Show participant" else "Hide participant") }, { menuFor = null; vm.moderate(a, if (a.hiddenByOwner) "unhide" else "hide") })
                                if (!a.isAnonymous) DropdownMenuItem({ Text("Block") }, { menuFor = null; confirm = "Block ${a.participantName}? They won't be able to play your quizzes." to { vm.block(a) } })
                                DropdownMenuItem({ Text("Delete attempt", color = MaterialTheme.colorScheme.error) }, { menuFor = null; confirm = "Delete ${a.participantName}'s attempt? Stats will update." to { vm.moderate(a, "delete") } })
                            }
                        }
                    }
                }
            }
            if (ui.attempts.size >= ui.limit) item { TextButton(onClick = vm::more, Modifier.fillMaxWidth()) { Text("Load more") } }
            item {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(if (q.status == QuizStatus.DISABLED) "Enable quiz" else "Disable quiz", { vm.setActive(q.status == QuizStatus.DISABLED) }, Modifier.weight(1f))
                    TextButton(onClick = { confirm = "Delete this quiz and all its results? This can't be undone." to { vm.delete { n.back() } } }, Modifier.weight(1f)) {
                        Text("Delete quiz", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    confirm?.let { (msg, action) -> ConfirmationDialog("Are you sure?", msg, "Yes", onConfirm = { confirm = null; action() }, onDismiss = { confirm = null }, destructive = true) }
}
