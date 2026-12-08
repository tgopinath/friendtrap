package com.gopinath.friendtrap.ui.screens.play

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.rules.ScoreCalculator
import com.gopinath.friendtrap.domain.rules.ShareLinks
import com.gopinath.friendtrap.ui.common.*
import com.gopinath.friendtrap.ui.navigation.*

private val labels = listOf("A", "B", "C", "D")

@Composable
fun PlayScreen(n: Navigator, vm: PlayViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val activity = LocalContext.current as? Activity
    var confirmExit by remember { mutableStateOf(false) }
    LaunchedEffect(ui.message) { ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    val inProgress = ui.phase == PlayPhase.QUESTION && !ui.ownerPreview && ui.answers.isNotEmpty()
    fun exit() { if (inProgress) confirmExit = true else vm.leave(activity) { n.back() } }
    BackHandler { exit() }

    FtScreen(
        title = ui.quiz?.let { if (ui.ownerPreview) "Preview" else "${it.owner.displayName}'s FriendTrap" } ?: "FriendTrap",
        onBack = ::exit, snackbar = snackbar,
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AnimatedContent(ui.phase to ui.index, transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith (slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(200)))
            }, label = "play") { (phase, _) ->
                when (phase) {
                    PlayPhase.LOADING -> SkeletonList(2)
                    PlayPhase.ERROR -> EmptyState(ui.errorEmoji, "Can't open this quiz", ui.error ?: "", actionText = if (ui.canRetry) "Try again" else "Explore quizzes",
                        onAction = { if (ui.canRetry) vm.load() else n.replaceAll(Main) })
                    PlayPhase.LANDING -> Landing(ui, vm::startQuiz, onResults = { ui.quiz?.let { n.to(OwnerResults(it.id)) } })
                    PlayPhase.DETAILS -> Details(ui, vm)
                    PlayPhase.QUESTION -> Question(ui, vm)
                    PlayPhase.SUBMITTING -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(); Spacer(Modifier.height(16.dp)); Text("Calculating your friendship score…", style = MaterialTheme.typography.titleMedium)
                    }
                    PlayPhase.RESULT -> Result(ui, n, vm, activity)
                }
            }
        }
    }
    if (confirmExit) ConfirmationDialog("Leave the quiz?", "Your answers so far are saved on this phone, but your friend won't see a score until you finish.",
        "Leave", onConfirm = { confirmExit = false; n.back() }, onDismiss = { confirmExit = false }, dismissText = "Keep playing")
}

@Composable
private fun Landing(ui: PlayUi, onStart: () -> Unit, onResults: () -> Unit) {
    val q = ui.quiz ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(28.dp)).background(QuizThemeBrushes.brush(q.theme.key))) {
            if (q.coverImage != null) AsyncImage(q.coverImage, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        ProfileAvatar(q.owner.displayName, q.owner.photoUrl, size = 84.dp, ring = MaterialTheme.colorScheme.background, modifier = Modifier.offset(y = (-42).dp))
        Column(Modifier.offset(y = (-30).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Take ${q.owner.displayName}'s friendship challenge!", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(q.title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            if (q.description.isNotBlank()) Text(q.description, style = MaterialTheme.typography.bodyLarge, color = Ft.colors.muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("${q.questionCount}", "questions", Modifier.weight(1f), "❓")
                StatTile("${q.stats.totalAttempts}", "friends played", Modifier.weight(1f), "👥")
            }
            Spacer(Modifier.height(16.dp))
            if (ui.ownerPreview) {
                Text("This is your quiz. You can preview it, but you can't score on your own quiz.", style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Preview questions", onStart, Modifier.fillMaxWidth(), icon = Icons.Rounded.Visibility)
                Spacer(Modifier.height(8.dp))
                SecondaryButton("View results", onResults, Modifier.fillMaxWidth())
            } else {
                Text("Can you beat everyone else?", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Start Quiz", onStart, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            }
        }
    }
}

@Composable
private fun Details(ui: PlayUi, vm: PlayViewModel) {
    val q = ui.quiz ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ProfileAvatar(ui.name.ifBlank { "You" }, ui.photoUrl, size = 88.dp, anonymous = ui.anonymous)
        Spacer(Modifier.height(16.dp))
        Text(if (q.settings.participantDetails.key == "before") "Who's playing?" else "Almost there! Who played?", style = MaterialTheme.typography.headlineSmall)
        Text("${q.owner.displayName} sees this name next to your score.", style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(ui.name, vm::name, label = { Text("Your name") }, singleLine = true, enabled = !ui.anonymous, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
        Spacer(Modifier.height(12.dp))
        if (q.settings.allowAnonymous) FtCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🎭 Play anonymously", style = MaterialTheme.typography.titleSmall)
                    Text("Your score shows as \"Anonymous\" and stays off leaderboards.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                }
                Switch(ui.anonymous, vm::anonymous)
            }
        }
        if (!ui.anonymous) {
            Spacer(Modifier.height(8.dp))
            FtCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hide me from leaderboards", style = MaterialTheme.typography.titleSmall)
                        Text("Only ${q.owner.displayName} will see your name.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                    }
                    Switch(ui.hideFromBoard, vm::hide)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("No phone number or email needed.", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted)
        Spacer(Modifier.height(20.dp))
        PrimaryButton(if (q.settings.participantDetails.key == "before") "Let's go" else "Submit Quiz", vm::confirmDetails, Modifier.fillMaxWidth())
    }
}

@Composable
private fun Question(ui: PlayUi, vm: PlayViewModel) {
    val q = ui.question ?: return
    val selected = ui.answers[q.id]
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        QuizProgressBar(ui.index + 1, ui.total, Modifier.padding(vertical = 8.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            QuizQuestionCard(ui.index + 1, ui.total, q.text, category = q.category)
            q.imageUrl?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(20.dp))) }
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.options.forEachIndexed { i, o ->
                    AnswerOptionCard(labels.getOrElse(i) { "" }, o.text, if (selected == o.id) AnswerState.SELECTED else AnswerState.IDLE,
                        onClick = { vm.select(o.id) }, enabled = !ui.ownerPreview)
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Back", vm::back, Modifier.weight(1f), enabled = ui.index > 0, icon = Icons.Rounded.ArrowBack)
            PrimaryButton(
                text = when { ui.ownerPreview && ui.isLast -> "Done"; ui.isLast && ui.quiz?.settings?.participantDetails?.key == "after" -> "Continue"; ui.isLast -> "Submit Quiz"; else -> "Next" },
                onClick = vm::next, modifier = Modifier.weight(1.4f), enabled = ui.ownerPreview || selected != null,
            )
        }
    }
}


@Composable
private fun Result(ui: PlayUi, n: Navigator, vm: PlayViewModel, activity: Activity?) {
    val r = ui.result ?: return
    val q = ui.quiz
    val context = LocalContext.current
    val url = q?.let { ShareLinks.quizUrl(BuildConfig.LINK_HOST, it.slug, vm.route.k) } ?: ""
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (ui.alreadyPlayed) Text("You already played this one. Here's your score:", style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted)
        FriendshipScoreCard(r.score, r.category.label, r.correctAnswers, r.totalQuestions)
        Text(ScoreCalculator.accuracyLabel(r.score), style = MaterialTheme.typography.titleMedium, modifier = Modifier.align(Alignment.CenterHorizontally))

        r.vs?.let { vs ->
            FtCard(Modifier.fillMaxWidth()) {
                Text("⚔️ Friendship Versus", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VsSide(vs.a.participantName, vs.a.participantPhoto, vs.a.score, vs.winner == "a", Modifier.weight(1f))
                    Text("VS", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.secondary)
                    VsSide(vs.b.participantName, vs.b.participantPhoto, vs.b.score, vs.winner == "b", Modifier.weight(1f))
                }
                Text(if (vs.winner == "tie") "It's a tie!" else "${if (vs.winner == "a") vs.a.participantName else vs.b.participantName} wins by ${vs.difference}%",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Share result", {
                val card = CardRenderer.resultCard(ShareLinks.resultMessage(r.score, r.ownerName, "").lineSequence().first(), r.score, r.category.label, url.removePrefix("https://"))
                Sharing.shareImage(context, card, ShareLinks.resultMessage(r.score, r.ownerName, url), "result")
            }, Modifier.weight(1f), icon = Icons.Rounded.Share)
            SecondaryButton("Challenge", {
                Sharing.shareText(context, "I scored ${r.score}% on ${r.ownerName}'s FriendTrap. Beat me 😤\n" +
                    ShareLinks.quizUrl(BuildConfig.LINK_HOST, q?.slug ?: "", vm.route.k, vs = r.attemptId), ShareChannel.MORE)
            }, Modifier.weight(1f), icon = Icons.Rounded.SportsMma)
        }

        r.review?.let { review ->
            FtCard(Modifier.fillMaxWidth()) {
                Text("Your answers", style = MaterialTheme.typography.titleMedium)
                review.forEachIndexed { i, item ->
                    val question = q?.questions?.firstOrNull { it.id == item.questionId }
                    val picked = question?.options?.firstOrNull { it.id == item.selectedOptionId }?.text ?: "—"
                    val right = question?.options?.firstOrNull { it.id == item.correctOptionId }?.text ?: ""
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Text(if (item.isCorrect) "✅" else "❌")
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("${i + 1}. ${question?.text ?: ""}", style = MaterialTheme.typography.titleSmall)
                            Text(if (item.isCorrect) picked else "You said $picked · Answer: $right", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                        }
                    }
                }
            }
        }

        if (ui.board.isNotEmpty()) {
            SectionHeader("Leaderboard")
            ui.board.forEachIndexed { i, e ->
                LeaderboardItem(i + 1, e.displayName, e.photoUrl, "${e.score}%", highlight = e.participantId == ui.myUid, badge = if (e.score == 100) "🏆" else null)
            }
        }

        GradientCard(Ft.colors.accentGradient, Modifier.fillMaxWidth()) {
            Text("Your turn! 😏", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text("Make a FriendTrap about you and see who knows you best.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.92f))
            Spacer(Modifier.height(12.dp))
            Button(onClick = { vm.leave(activity) { if (ui.isRegistered) n.to(Editor()) else n.to(Auth("Create your own quiz. It's free.")) } },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = MaterialTheme.colorScheme.secondary), shape = RoundedCornerShape(16.dp)) {
                Text("Create your own quiz", style = MaterialTheme.typography.labelLarge)
            }
        }
        TextButton(onClick = { vm.leave(activity) { n.replaceAll(Main) } }, Modifier.align(Alignment.CenterHorizontally)) { Text("Try another quiz") }
    }
}

@Composable
private fun VsSide(name: String, photo: String?, score: Int, winner: Boolean, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (winner) Text("👑")
        ProfileAvatar(name, photo, size = 56.dp, ring = if (winner) MaterialTheme.colorScheme.tertiary else null)
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        Text("$score%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}
