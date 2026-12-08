package com.gopinath.friendtrap.ui.screens.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.google.firebase.firestore.DocumentSnapshot
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.data.AdsManager
import com.gopinath.friendtrap.data.QuizRepository
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.domain.model.QuizCategory
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.ui.common.AdBanner
import com.gopinath.friendtrap.ui.common.ShareChannel
import com.gopinath.friendtrap.ui.common.Sharing
import com.gopinath.friendtrap.ui.navigation.Navigator
import com.gopinath.friendtrap.ui.navigation.Play
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExploreUi(
    val items: List<PublishedQuiz> = emptyList(), val featured: PublishedQuiz? = null, val category: QuizCategory? = null,
    val query: String = "", val loading: Boolean = true, val loadingMore: Boolean = false, val endReached: Boolean = false,
    val error: String? = null, val message: String? = null,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(private val quizzes: QuizRepository, sessions: SessionRepository, ads: AdsManager) : ViewModel() {
    val ui = MutableStateFlow(ExploreUi())
    val bannerUnit = ads.bannerUnitId
    val showAds = combine(ads.ready, sessions.session) { r, s -> r && !s.isPremium }.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    private var cursor: DocumentSnapshot? = null

    init { refresh(); viewModelScope.launch { ui.update { it.copy(featured = quizzes.quizOfTheWeek()) } } }

    fun category(c: QuizCategory?) { ui.update { it.copy(category = c) }; refresh() }
    fun query(q: String) = ui.update { it.copy(query = q) }

    fun refresh() = viewModelScope.launch {
        cursor = null
        ui.update { it.copy(loading = true, error = null) }
        val s = ui.value
        quizzes.explore(s.category, s.query, null).fold(
            { p -> cursor = p.cursor; ui.update { it.copy(items = p.items, loading = false, endReached = p.endReached) } },
            { t -> ui.update { it.copy(loading = false, error = t.message) } },
        )
    }

    fun more() {
        val s = ui.value
        if (s.loadingMore || s.endReached || s.loading) return
        viewModelScope.launch {
            ui.update { it.copy(loadingMore = true) }
            quizzes.explore(s.category, s.query, cursor).fold(
                { p -> cursor = p.cursor; ui.update { it.copy(items = it.items + p.items, loadingMore = false, endReached = p.endReached) } },
                { t -> ui.update { it.copy(loadingMore = false, message = t.message) } },
            )
        }
    }

    fun report(q: PublishedQuiz, reason: String) = viewModelScope.launch {
        quizzes.report("quiz", q.id, reason, "").fold({ ui.update { it.copy(message = "Thanks. Our team will review this quiz.") } }, { t -> ui.update { it.copy(message = t.message) } })
    }
    fun shared(q: PublishedQuiz) = viewModelScope.launch { quizzes.recordShare(q.id, "system") }
    fun consume() = ui.update { it.copy(message = null) }
}

private val reasons = listOf("Bullying or harassment", "Hate or abuse", "Sexual content", "Spam or scam", "Shares private information", "Something else")

@Composable
fun ExploreScreen(n: Navigator, vm: ExploreViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val showAds by vm.showAds.collectAsState()
    val context = LocalContext.current
    var reporting by remember { mutableStateOf<PublishedQuiz?>(null) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ui.message) { ui.message?.let { snackbar.showSnackbar(it); vm.consume() } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Explore", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(ui.query, vm::query, placeholder = { Text("Search quizzes") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = { if (ui.query.isNotEmpty()) IconButton(onClick = { vm.query(""); vm.refresh() }) { Icon(Icons.Rounded.Close, "Clear search") } },
                        singleLine = true, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { vm.refresh() }))
                }
            }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FtChip("🔥 Trending", ui.category == null, { vm.category(null) }) }
                    items(QuizCategory.entries) { c -> FtChip(c.label, ui.category == c, { vm.category(c) }) }
                }
            }
            ui.featured?.takeIf { ui.category == null && ui.query.isBlank() }?.let { f ->
                item {
                    GradientCard(Ft.colors.accentGradient, Modifier.padding(20.dp).fillMaxWidth(), onClick = { n.to(Play(f.slug)) }) {
                        Text("⭐ QUIZ OF THE WEEK", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text(f.title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text("by ${f.owner.displayName} · ${f.stats.totalAttempts} played", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                    }
                }
            }
            item { AdBanner(vm.bannerUnit, showAds, Modifier.padding(horizontal = 20.dp)) }
            when {
                ui.loading -> item { SkeletonList(3) }
                ui.error != null -> item { ErrorState(ui.error!!, vm::refresh) }
                ui.items.isEmpty() -> item { EmptyState("🔍", "Nothing here yet", if (ui.query.isNotBlank()) "No public quizzes match \"${ui.query}\"." else "Be the first to publish a public quiz in this category.") }
                else -> items(ui.items, key = { it.id }) { q ->
                    LaunchedEffect(q.id) { if (q == ui.items.lastOrNull()) vm.more() }
                    QuizRow(q, onPlay = { n.to(Play(q.slug)) },
                        onShare = { vm.shared(q); Sharing.shareText(context, "Can you beat everyone at \"${q.title}\"? ${ShareLinks.quizUrl(BuildConfig.LINK_HOST, q.slug)}", ShareChannel.MORE) },
                        onReport = { reporting = q })
                }
            }
            if (ui.loadingMore) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        }
        FtSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    reporting?.let { q ->
        AlertDialog(onDismissRequest = { reporting = null }, title = { Text("Report this quiz") },
            text = { Column { reasons.forEach { r -> TextButton(onClick = { vm.report(q, r); reporting = null }) { Text(r) } } } },
            confirmButton = { TextButton(onClick = { reporting = null }) { Text("Cancel") } })
    }
}

@Composable
private fun QuizRow(q: PublishedQuiz, onPlay: () -> Unit, onShare: () -> Unit, onReport: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    FtCard(Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth(), onClick = onPlay) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(QuizThemeBrushes.brush(q.theme.key))) {
                if (q.coverImage != null) AsyncImage(q.coverImage, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(q.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(q.owner.displayName, q.owner.photoUrl, size = 18.dp)
                    Text("  ${q.owner.displayName} · ${q.questionCount} Qs · ${q.stats.totalAttempts} played", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, maxLines = 1)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More options") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Play") }, { menu = false; onPlay() }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) })
                    DropdownMenuItem({ Text("Share") }, { menu = false; onShare() }, leadingIcon = { Icon(Icons.Rounded.Share, null) })
                    DropdownMenuItem({ Text("Report") }, { menu = false; onReport() }, leadingIcon = { Icon(Icons.Rounded.Flag, null) })
                }
            }
        }
    }
}
