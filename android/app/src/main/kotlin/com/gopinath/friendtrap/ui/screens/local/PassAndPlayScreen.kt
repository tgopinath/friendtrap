package com.gopinath.friendtrap.ui.screens.local

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.TemplateRepository
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.TemplateQuestion
import com.gopinath.friendtrap.domain.rules.PassAndPlay
import com.gopinath.friendtrap.domain.rules.PassAndPlay.Step
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Two players on one phone. Works with no internet: questions come from the templates bundled in the APK. */
@HiltViewModel
class PassAndPlayViewModel @Inject constructor(private val templates: TemplateRepository) : ViewModel() {
    private val _state = MutableStateFlow(PassAndPlay.State())
    val state: StateFlow<PassAndPlay.State> = _state
    val names = MutableStateFlow(listOf("", ""))
    val count = MutableStateFlow(PassAndPlay.DEFAULT_QUESTIONS)
    private var bank: List<TemplateQuestion> = emptyList()

    init { viewModelScope.launch { bank = templates.questionBank() } }

    private fun fresh() = PassAndPlay.pickQuestions(bank, count.value)
    fun name(i: Int, v: String) = names.update { it.toMutableList().also { l -> l[i] = v.take(PassAndPlay.MAX_NAME) } }
    fun count(n: Int) { count.value = n }
    fun start() { if (PassAndPlay.canStart(names.value) && bank.size >= PassAndPlay.MIN_QUESTIONS) _state.value = PassAndPlay.start(names.value, fresh()) }
    fun pick(i: Int) = _state.update { PassAndPlay.pick(it, i) }
    fun next() = _state.update { PassAndPlay.next(it) }
    fun back() = _state.update { PassAndPlay.back(it) }
    fun handedOver() = _state.update { PassAndPlay.handedOver(it) }
    fun swap() = _state.update { PassAndPlay.swap(it, fresh()) }
    fun rematch() = _state.update { PassAndPlay.rematch(it, fresh()) }
    fun newPlayers() { _state.value = PassAndPlay.State() }
}

private val labels = listOf("A", "B", "C", "D", "E", "F")

@Composable
fun PassAndPlayScreen(n: Navigator, vm: PassAndPlayViewModel = hiltViewModel()) {
    val s by vm.state.collectAsState()
    var confirmExit by remember { mutableStateOf(false) }
    val inGame = s.step == Step.ANSWER || s.step == Step.GUESS || s.step == Step.HANDOFF
    BackHandler(enabled = inGame) { confirmExit = true }
    Scaffold(
        topBar = {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (inGame) confirmExit = true else n.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                Text("Play on one phone", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                if (s.step != Step.SETUP) Text("No internet needed", style = MaterialTheme.typography.labelSmall, color = Ft.colors.muted, modifier = Modifier.padding(end = 16.dp))
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (s.step) {
                Step.SETUP -> Setup(vm)
                Step.ANSWER, Step.GUESS -> Asking(s, vm)
                Step.HANDOFF -> Handoff(s.guesser, s.subject, vm::handedOver)
                Step.RESULT -> Result(s, vm, onDone = { n.back() })
            }
        }
    }
    if (confirmExit) ConfirmationDialog("Stop this game?", "Nothing is saved, so the answers so far will be lost.", "Stop",
        onConfirm = { confirmExit = false; n.back() }, onDismiss = { confirmExit = false }, dismissText = "Keep playing")
}

@Composable
private fun Setup(vm: PassAndPlayViewModel) {
    val names by vm.names.collectAsState()
    val count by vm.count.collectAsState()
    val same = names.all { it.isNotBlank() } && !PassAndPlay.canStart(names)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("👯", style = MaterialTheme.typography.displaySmall)
        Text("Who knows who better?", style = MaterialTheme.typography.headlineMedium)
        Text("One of you answers questions about yourself, then passes the phone. The other guesses. Then you swap. Works without wifi, and nothing is saved.",
            style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted)
        OutlinedTextField(names[0], { vm.name(0, it) }, label = { Text("Player one") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
        OutlinedTextField(names[1], { vm.name(1, it) }, label = { Text("Player two") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            isError = same, supportingText = { if (same) Text("Use two different names.") })
        Text("Questions each", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15).forEach { c -> FilterChip(selected = count == c, onClick = { vm.count(c) }, label = { Text("$c") }) }
        }
        Spacer(Modifier.height(4.dp))
        PrimaryButton("Start", vm::start, Modifier.fillMaxWidth(), enabled = PassAndPlay.canStart(names), icon = Icons.Rounded.PlayArrow)
    }
}

@Composable
private fun Asking(s: PassAndPlay.State, vm: PassAndPlayViewModel) {
    val q = s.question ?: return
    val answering = s.step == Step.ANSWER
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Surface(color = if (answering) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer, shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(if (answering) "${s.subject}, answer about yourself. ${s.guesser}, no peeking!" else "${s.guesser}, what would ${s.subject} pick?",
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(12.dp))
        }
        QuizProgressBar(s.index + 1, s.questions.size, Modifier.padding(vertical = 8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuizQuestionCard(s.index + 1, s.questions.size, q.text, category = q.category)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.options.forEachIndexed { i, o ->
                    AnswerOptionCard(labels.getOrElse(i) { "" }, o, if (s.picked == i) AnswerState.SELECTED else AnswerState.IDLE, onClick = { vm.pick(i) })
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Back", vm::back, Modifier.weight(1f), enabled = s.index > 0)
            PrimaryButton(if (!s.isLast) "Next" else if (answering) "Done, pass the phone" else "See the score", vm::next, Modifier.weight(1.4f), enabled = s.picked != null)
        }
    }
}

@Composable
private fun Handoff(to: String, from: String, onReady: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ft.colors.heroGradient).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("📱", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(16.dp))
        Text("Pass the phone to $to", style = MaterialTheme.typography.headlineMedium, color = Color.White, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("$from's answers are hidden. $to, guess what $from picked.", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Button(onClick = onReady, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black), modifier = Modifier.heightIn(min = 52.dp)) {
            Text("I'm $to, let's go", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Result(s: PassAndPlay.State, vm: PassAndPlayViewModel, onDone: () -> Unit) {
    val r = s.rounds.last()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("How well does ${r.guesser} know ${r.subject}?", style = MaterialTheme.typography.titleLarge)
        FriendshipScoreCard(r.score, r.category.label, r.correct, r.total)
        if (s.bothPlayed) FtCard(Modifier.fillMaxWidth()) {
            Text(s.winner?.let { "🏆 $it knows the other best!" } ?: "🤝 It's a draw!", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            s.rounds.forEach { x -> Text("${x.guesser} on ${x.subject}: ${x.score}% (${x.correct}/${x.total})", style = MaterialTheme.typography.bodyMedium) }
        }
        SectionHeader("Answers")
        s.questions.forEachIndexed { i, q ->
            val a = s.answers[i]; val g = s.guesses[i]; val ok = a == g
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(q.text, style = MaterialTheme.typography.titleSmall)
                    Text("${r.subject}: ${a?.let { q.options[it] } ?: "–"}", style = MaterialTheme.typography.bodySmall)
                    if (!ok) Text("${r.guesser} guessed: ${g?.let { q.options[it] } ?: "–"}", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                }
                Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, if (ok) "Right" else "Wrong", tint = if (ok) Color(0xFF16A36F) else MaterialTheme.colorScheme.error)
            }
        }
        if (!s.bothPlayed) PrimaryButton("Swap: ${r.guesser}'s turn to answer", vm::swap, Modifier.fillMaxWidth(), icon = Icons.Rounded.SwapHoriz)
        else PrimaryButton("Rematch", vm::rematch, Modifier.fillMaxWidth(), icon = Icons.Rounded.Replay)
        SecondaryButton("New players", vm::newPlayers, Modifier.fillMaxWidth())
        TextButton(onClick = onDone, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Done") }
        Spacer(Modifier.navigationBarsPadding())
    }
}
