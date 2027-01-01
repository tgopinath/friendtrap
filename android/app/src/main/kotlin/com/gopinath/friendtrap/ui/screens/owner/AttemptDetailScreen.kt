package com.gopinath.friendtrap.ui.screens.owner

import com.baniantree.lang.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.DraftQuestion
import com.gopinath.friendtrap.domain.model.ScoreCategory
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.navigation.AttemptDetail
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AttemptDetailUi(
    val loading: Boolean = true, val name: String = "", val photo: String? = null, val anonymous: Boolean = false,
    val score: Int = 0, val correct: Int = 0, val total: Int = 0, val durationSec: Int = 0, val completedAt: Long = 0,
    val rows: List<Triple<DraftQuestion, String?, Boolean>> = emptyList(), val error: String? = null,
)

/** Owner view of one friend's answers. The owner already has the answer key in their own draft. */
@HiltViewModel
class AttemptDetailViewModel @Inject constructor(
    handle: SavedStateHandle, attempts: AttemptRepository, quizzes: QuizRepository, sessions: SessionRepository,
) : ViewModel() {
    private val route = handle.toRoute<AttemptDetail>()
    val ui = MutableStateFlow(AttemptDetailUi())
    init {
        viewModelScope.launch {
            val uid = sessions.session.first { it.loaded }.uid
            val doc = attempts.attemptDoc(route.attemptId)
            val draft = uid?.let { quizzes.draftForQuiz(it, route.quizId) }
            if (doc == null) { ui.value = AttemptDetailUi(loading = false, error = "This attempt was deleted."); return@launch }
            @Suppress("UNCHECKED_CAST") val answers = (doc["answers"] as? Map<String, String>) ?: emptyMap()
            ui.value = AttemptDetailUi(
                loading = false, name = doc["participantName"] as? String ?: "Friend", photo = doc["participantPhoto"] as? String,
                anonymous = doc["isAnonymous"] as? Boolean ?: false, score = (doc["score"] as? Number)?.toInt() ?: 0,
                correct = (doc["correctAnswers"] as? Number)?.toInt() ?: 0, total = (doc["totalQuestions"] as? Number)?.toInt() ?: 0,
                durationSec = (doc["durationSec"] as? Number)?.toInt() ?: 0, completedAt = com.gopinath.friendtrap.data.MPublic.millis(doc["completedAt"]),
                rows = draft?.questions?.map { q -> Triple(q, answers[q.id], answers[q.id] == q.correctOptionId) } ?: emptyList(),
            )
        }
    }
}

@Composable
fun AttemptDetailScreen(n: Navigator, vm: AttemptDetailViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    FtScreen(if (ui.anonymous) "Anonymous" else ui.name.ifBlank { "Attempt" }, onBack = n::back) { pad ->
        when {
            ui.loading -> SkeletonList(modifier = Modifier.padding(pad))
            ui.error != null -> EmptyState("🗑️", "Not available", ui.error!!, Modifier.padding(pad))
            else -> LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    FriendshipScoreCard(ui.score, ScoreCategory.forScore(ui.score).label, ui.correct, ui.total)
                    Text("Took ${Format.duration(ui.durationSec)} · ${Format.date(ui.completedAt)}", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted,
                        modifier = Modifier.padding(top = 8.dp))
                }
                itemsIndexed(ui.rows) { i, (q, picked, ok) ->
                    FtCard(Modifier.fillMaxWidth()) {
                        Text("${if (ok) "✅" else "❌"}  ${i + 1}. ${q.text}", style = MaterialTheme.typography.titleSmall)
                        val pickedText = q.options.firstOrNull { it.id == picked }?.text ?: "No answer"
                        val right = q.options.firstOrNull { it.id == q.correctOptionId }?.text ?: ""
                        Text(if (ok) "Answered: $pickedText" else "Answered: $pickedText · Correct: $right", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                    }
                }
            }
        }
    }
}
