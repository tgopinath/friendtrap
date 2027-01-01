package com.gopinath.friendtrap.ui.screens.create

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.QuizRepository
import com.gopinath.friendtrap.data.Session
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.QuizDraft
import com.gopinath.friendtrap.domain.rules.QuizValidator
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CreateHubUi(val session: Session? = null, val drafts: List<QuizDraft> = emptyList(), val loading: Boolean = true)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CreateHubViewModel @Inject constructor(sessions: SessionRepository, private val quizzes: QuizRepository) : ViewModel() {
    val ui = sessions.session.flatMapLatest { s ->
        if (!s.isRegistered) flowOf(CreateHubUi(s, emptyList(), !s.loaded)) else quizzes.myDrafts(s.uid!!).map { CreateHubUi(s, it, false) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CreateHubUi())

    fun delete(id: String) = viewModelScope.launch { quizzes.deleteDraft(id) }
}

@Composable
fun CreateHubScreen(n: Navigator, vm: CreateHubViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    var pickCopy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<QuizDraft?>(null) }
    if (ui.loading) { SkeletonList(); return }
    if (ui.session?.isRegistered != true) {
        Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EmptyState("✨", "Make your own FriendTrap", "Create a free account to build a quiz about yourself and share it with friends.",
                    actionText = "Create free account", onAction = { n.to(Auth()) })
                TextButton(onClick = { n.to(PassAndPlay) }) { Text("Or play two players on this phone, no internet needed") }
            }
        }
        return
    }
    val active = ui.session?.profile?.stats?.activeQuizzes ?: 0
    val atLimit = !QuizValidator.canCreateAnotherActiveQuiz(ui.session!!.plan, active)
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Create a quiz", style = MaterialTheme.typography.headlineLarge)
            Text("Pick how you want to start. You can change every question.", style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted)
        }
        if (atLimit) item {
            FtCard(Modifier.fillMaxWidth(), onClick = { n.to(Premium) }) {
                Text("You have $active active quizzes", style = MaterialTheme.typography.titleSmall)
                Text("Free accounts can keep ${QuizValidator.FREE_ACTIVE_QUIZ_LIMIT} live at once. Disable one, or go Premium for unlimited.",
                    style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
            }
        }
        item { MethodCard(Icons.Rounded.EditNote, "Start from scratch", "Write your own questions.", Ft.colors.heroGradient) { n.to(Editor()) } }
        item { MethodCard(Icons.Rounded.AutoAwesome, "Use a template", "10 ready-made quizzes like Best Friend Test.", Ft.colors.accentGradient) { n.to(Templates) } }
        item { MethodCard(Icons.Rounded.ContentCopy, "Customize an existing quiz", "Copy one of your quizzes and tweak it.", QuizThemeBrushes.brush("mint")) {
            if (ui.drafts.isNotEmpty()) pickCopy = true
        } }
        item { MethodCard(Icons.Rounded.People, "Play on one phone", "Two players, pass the phone. Works without wifi.", QuizThemeBrushes.brush("sunset")) { n.to(PassAndPlay) } }
        if (ui.drafts.isNotEmpty()) item { SectionHeader("Your drafts & quizzes") }
        items(ui.drafts, key = { it.id }) { d ->
            FtCard(Modifier.fillMaxWidth(), onClick = { n.to(Editor(draftId = d.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(QuizThemeBrushes.brush(d.theme.key)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.title.ifBlank { "Untitled quiz" }, style = MaterialTheme.typography.titleSmall)
                        Text((if (d.publishedQuizId != null) "Published" else "Draft") + " · ${d.questions.size} questions · ${Format.relative(d.updatedAtMillis)}",
                            style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                    }
                    if (d.publishedQuizId == null) IconButton(onClick = { deleting = d }) { Icon(Icons.Rounded.Delete, "Delete draft") }
                }
            }
        }
    }
    if (pickCopy) AlertDialog(onDismissRequest = { pickCopy = false }, title = { Text("Copy which quiz?") },
        text = { Column { ui.drafts.take(8).forEach { d -> TextButton(onClick = { pickCopy = false; n.to(Editor(copyFromDraftId = d.id)) }) { Text(d.title.ifBlank { "Untitled quiz" }) } } } },
        confirmButton = { TextButton(onClick = { pickCopy = false }) { Text("Cancel") } })
    deleting?.let { d -> ConfirmationDialog("Delete draft?", "\"${d.title.ifBlank { "Untitled quiz" }}\" will be deleted.", "Delete",
        onConfirm = { vm.delete(d.id); deleting = null }, onDismiss = { deleting = null }, destructive = true) }
}

@Composable
private fun MethodCard(icon: ImageVector, title: String, subtitle: String, brush: androidx.compose.ui.graphics.Brush, onClick: () -> Unit) {
    GradientCard(brush, Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color.White) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Color.White)
        }
    }
}
