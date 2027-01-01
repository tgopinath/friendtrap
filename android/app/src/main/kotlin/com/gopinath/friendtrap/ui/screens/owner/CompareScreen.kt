package com.gopinath.friendtrap.ui.screens.owner

import com.baniantree.lang.Text
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.gopinath.friendtrap.data.AttemptRepository
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.AttemptSummary
import com.gopinath.friendtrap.domain.model.CompareResult
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.navigation.Compare
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CompareViewModel @Inject constructor(handle: SavedStateHandle, private val attempts: AttemptRepository) : ViewModel() {
    private val route = handle.toRoute<Compare>()
    val result = MutableStateFlow<Result<CompareResult>?>(null)
    init { load() }
    fun load() = viewModelScope.launch { result.value = null; result.value = attempts.compare(route.a, route.b) }
}

@Composable
fun CompareScreen(n: Navigator, vm: CompareViewModel = hiltViewModel()) {
    val r by vm.result.collectAsState()
    FtScreen("Friendship comparison", onBack = n::back) { pad ->
        val res = r
        when {
            res == null -> SkeletonList(1, Modifier.padding(pad))
            res.isFailure -> ErrorState(res.exceptionOrNull()?.message ?: "", vm::load, Modifier.padding(pad))
            else -> {
                val c = res.getOrThrow()
                Column(Modifier.padding(pad).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(when (c.winner) { "tie" -> "It's a tie! 🤝"; "a" -> "${name(c.a)} wins! 🏆"; else -> "${name(c.b)} wins! 🏆" },
                        style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Side(c.a, c.winner == "a", Modifier.weight(1f)); Text("VS", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.secondary)
                        Side(c.b, c.winner == "b", Modifier.weight(1f))
                    }
                    FtCard(Modifier.fillMaxWidth()) {
                        Row { Text("Score difference", Modifier.weight(1f)); Text("${c.difference}%", style = MaterialTheme.typography.titleMedium) }
                        Row { Text("Correct answers", Modifier.weight(1f)); Text("${c.a.correctAnswers} vs ${c.b.correctAnswers}", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }
}

private fun name(s: AttemptSummary) = if (s.isAnonymous) "Anonymous" else s.participantName

@Composable
private fun Side(s: AttemptSummary, winner: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (winner) Text("👑", style = MaterialTheme.typography.headlineSmall) else Spacer(Modifier.height(32.dp))
        ProfileAvatar(name(s), s.participantPhoto, size = 72.dp, anonymous = s.isAnonymous, ring = if (winner) MaterialTheme.colorScheme.tertiary else null)
        Text(name(s), style = MaterialTheme.typography.titleSmall, maxLines = 1)
        ScoreRing(s.score, size = 110.dp, stroke = 10.dp)
        Text("${s.correctAnswers}/${s.totalQuestions} correct", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
    }
}
