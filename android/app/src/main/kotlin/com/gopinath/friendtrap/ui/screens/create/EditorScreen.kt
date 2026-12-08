package com.gopinath.friendtrap.ui.screens.create

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.*
import com.gopinath.friendtrap.domain.rules.QuizValidator
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.navigation.Navigator
import com.gopinath.friendtrap.ui.navigation.Premium
import com.gopinath.friendtrap.ui.navigation.Published

private val questionCategories = listOf("personal", "food", "travel", "movies", "music", "hobbies", "favourites", "childhood", "college", "family", "couples", "fun")
private val optionLabels = listOf("A", "B", "C", "D")

@Composable
fun EditorScreen(n: Navigator, vm: EditorViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(ui.message) { ui.message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }
    LaunchedEffect(ui.published) { ui.published?.let { n.toPublishedReplacingEditor(Published(it.quizId, it.slug, it.accessKey)) } }
    val d = ui.draft

    FtScreen(
        title = when (ui.step) { EditorStep.SETUP -> "Quiz setup"; EditorStep.QUESTIONS -> "Questions"; EditorStep.PREVIEW -> "Preview" },
        onBack = { if (ui.step == EditorStep.SETUP) n.back() else vm.step(EditorStep.entries[ui.step.ordinal - 1]) },
        snackbar = snackbar,
        actions = { if (d != null) TextButton(onClick = { n.back() }) { Text("Save draft") } },
        bottomBar = {
            if (d != null) Surface(shadowElevation = 12.dp, color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    StepDots(ui.step)
                    Spacer(Modifier.weight(1f))
                    when (ui.step) {
                        EditorStep.SETUP -> PrimaryButton("Add questions", { vm.step(EditorStep.QUESTIONS) }, icon = Icons.Rounded.ArrowForward)
                        EditorStep.QUESTIONS -> PrimaryButton("Preview", { if (vm.validateNow()) vm.step(EditorStep.PREVIEW) else vm.step(EditorStep.QUESTIONS) }, icon = Icons.Rounded.Visibility)
                        EditorStep.PREVIEW -> PrimaryButton(if (d.publishedQuizId != null) "Update quiz" else "Publish", vm::publish, loading = ui.publishing, icon = Icons.Rounded.RocketLaunch)
                    }
                }
            }
        },
    ) { pad ->
        when {
            ui.loading -> SkeletonList(modifier = Modifier.padding(pad))
            d == null -> EmptyState("🔒", "Sign in to create", "You need an account to make a quiz.", Modifier.padding(pad))
            ui.step == EditorStep.SETUP -> SetupStep(ui, d, vm, n, Modifier.padding(pad))
            ui.step == EditorStep.QUESTIONS -> QuestionsStep(ui, d, vm, Modifier.padding(pad))
            else -> PreviewStep(d, Modifier.padding(pad))
        }
    }
}

@Composable
private fun StepDots(step: EditorStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorStep.entries.forEach { s ->
            Box(Modifier.size(width = if (s == step) 22.dp else 8.dp, height = 8.dp).clip(CircleShape)
                .background(if (s.ordinal <= step.ordinal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupStep(ui: EditorUi, d: QuizDraft, vm: EditorViewModel, n: Navigator, modifier: Modifier) {
    val activity = LocalContext.current as? Activity
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::cover) }
    val shape = RoundedCornerShape(16.dp)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(28.dp)).background(QuizThemeBrushes.brush(d.theme.key))
                .clickable { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, contentAlignment = Alignment.Center) {
                if (d.coverImage != null) AsyncImage(d.coverImage, "Quiz cover", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (ui.uploading) CircularProgressIndicator(color = Color.White)
                    else if (d.coverImage == null) { Icon(Icons.Rounded.AddPhotoAlternate, null, tint = Color.White); Text("Add a cover photo", color = Color.White, style = MaterialTheme.typography.labelLarge) }
                }
                if (d.coverImage != null) IconButton(onClick = vm::removeCover, Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close, "Remove cover", tint = Color.White) }
            }
        }
        item {
            OutlinedTextField(d.title, vm::title, label = { Text("Quiz title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = shape,
                supportingText = { Text("${d.title.length}/${QuizValidator.MAX_TITLE}") })
            OutlinedTextField(d.description, vm::description, label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), shape = shape, minLines = 2,
                placeholder = { Text("Only my real ones will get 10/10 😌") }, supportingText = { Text("${d.description.length}/${QuizValidator.MAX_DESCRIPTION}") })
        }
        item {
            Text("Theme", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(QuizTheme.entries) { t ->
                    val usable = vm.isThemeUsable(t)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(QuizThemeBrushes.brush(t.key))
                            .border(3.dp, if (d.theme == t) MaterialTheme.colorScheme.onBackground else Color.Transparent, RoundedCornerShape(20.dp))
                            .clickable { vm.theme(t) }, contentAlignment = Alignment.Center) {
                            if (!usable) Icon(Icons.Rounded.Lock, "Premium", tint = Color.White)
                            else if (d.theme == t) Icon(Icons.Rounded.Check, "Selected", tint = Color.White)
                        }
                        Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!usable) TextButton(onClick = { if (activity != null && ui.rewardedAvailable) vm.unlockThemeWithAd(activity, t) else n.to(Premium) },
                            contentPadding = PaddingValues(0.dp)) { Text(if (ui.rewardedAvailable) "Watch ad" else "Premium", style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
        item {
            Text("Category", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuizCategory.entries.forEach { c -> FtChip(c.label, d.category == c, { vm.category(c) }) }
            }
        }
        item {
            Text("Who can find it?", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Visibility.entries.forEach { v ->
                val (label, help) = when (v) {
                    Visibility.PUBLIC -> "Public" to "Anyone with the link, and listed in Explore."
                    Visibility.UNLISTED -> "Link only" to "Anyone with your link can play. Not listed."
                    Visibility.PRIVATE -> "Private" to "Needs a secret key in the link. Best for close groups."
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { vm.visibility(v) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(d.visibility == v, { vm.visibility(v) })
                    Column { Text(label, style = MaterialTheme.typography.titleSmall); Text(help, style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted) }
                }
            }
        }
        item {
            FtCard(Modifier.fillMaxWidth()) {
                Text("Player settings", style = MaterialTheme.typography.titleMedium)
                ToggleRow("Allow anonymous players", "They can play without showing their name.", d.settings.allowAnonymous) { vm.settings(d.settings.copy(allowAnonymous = it)) }
                ToggleRow("Ask for name before the quiz", "Off: ask after the last question.", d.settings.participantDetails == ParticipantDetailsTiming.BEFORE) {
                    vm.settings(d.settings.copy(participantDetails = if (it) ParticipantDetailsTiming.BEFORE else ParticipantDetailsTiming.AFTER))
                }
                ToggleRow("Show correct answers after", "Friends see which ones they missed.", d.settings.allowAnswerReview) { vm.settings(d.settings.copy(allowAnswerReview = it)) }
                ToggleRow("Show quiz leaderboard", "Players see the top scores (anonymous players stay hidden).", d.settings.showLeaderboard) { vm.settings(d.settings.copy(showLeaderboard = it)) }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted) }
        Switch(checked, onChange)
    }
}

@Composable
private fun QuestionsStep(ui: EditorUi, d: QuizDraft, vm: EditorViewModel, modifier: Modifier) {
    var showBank by remember { mutableStateOf(false) }
    val max = QuizValidator.maxQuestions(ui.plan)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${d.questions.size} of $max questions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("min ${QuizValidator.MIN_QUESTIONS}", style = MaterialTheme.typography.labelMedium, color = if (d.questions.size < QuizValidator.MIN_QUESTIONS) MaterialTheme.colorScheme.error else Ft.colors.muted)
            }
            if (ui.questionsLocked) Text("Friends have already played, so questions are locked. Title, theme and settings can still change.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            if (ui.showIssues && ui.issues.isNotEmpty()) FtCard(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Fix these before publishing", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                ui.issues.take(5).forEach { Text("• ${it.message}", style = MaterialTheme.typography.bodySmall) }
            }
        }
        itemsIndexed(d.questions, key = { _, q -> q.id }) { i, q ->
            QuestionEditorCard(i, q, d.questions.size, ui.expanded == i, ui.questionsLocked, vm)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Add question", vm::addQuestion, Modifier.weight(1f), enabled = !ui.questionsLocked && d.questions.size < max, icon = Icons.Rounded.Add)
                SecondaryButton("Suggestions", { showBank = true }, Modifier.weight(1f), enabled = !ui.questionsLocked && d.questions.size < max, icon = Icons.Rounded.Lightbulb)
            }
        }
    }
    if (showBank) QuestionBankSheet(ui.bank.filter { b -> d.questions.none { QuizValidator.normalize(it.text) == QuizValidator.normalize(b.text) } }, onPick = { vm.addFromBank(it); showBank = false }, onDismiss = { showBank = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionBankSheet(bank: List<TemplateQuestion>, onPick: (TemplateQuestion) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text("Pick a question", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
        Text("You choose the right answer after adding it.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, modifier = Modifier.padding(horizontal = 20.dp))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(bank) { q ->
                FtCard(Modifier.fillMaxWidth(), onClick = { onPick(q) }) {
                    Text(q.text, style = MaterialTheme.typography.titleSmall)
                    Text(q.options.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionEditorCard(i: Int, q: DraftQuestion, total: Int, expanded: Boolean, locked: Boolean, vm: EditorViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { vm.questionImage(i, it) } }
    var confirmDelete by remember { mutableStateOf(false) }
    val problems = QuizValidator.validateQuestion(q, i)
    FtCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Row(Modifier.fillMaxWidth().clickable { vm.expand(i) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).clip(CircleShape).background(if (problems.isEmpty()) Ft.colors.success else MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                if (problems.isEmpty()) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                else Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Text(q.text.ifBlank { "Untitled question" }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (expanded) "Collapse" else "Edit question")
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                val shape = RoundedCornerShape(14.dp)
                OutlinedTextField(q.text, { vm.questionText(i, it) }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth(), shape = shape, enabled = !locked,
                    placeholder = { Text("What is my favourite food?") })
                Spacer(Modifier.height(8.dp))
                Text("Tap the circle next to the right answer", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted)
                q.options.forEachIndexed { j, o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(q.correctOptionId == o.id, { vm.correct(i, o.id) }, enabled = !locked)
                        OutlinedTextField(o.text, { vm.optionText(i, j, it) }, label = { Text("Option ${optionLabels[j]}") }, singleLine = true, enabled = !locked,
                            modifier = Modifier.weight(1f).padding(vertical = 3.dp), shape = shape,
                            colors = if (q.correctOptionId == o.id) OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ft.colors.success, focusedBorderColor = Ft.colors.success) else OutlinedTextFieldDefaults.colors())
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    questionCategories.forEach { c -> FtChip(c.replaceFirstChar { it.uppercase() }, q.category == c, { vm.questionCategory(i, c) }) }
                }
                if (q.imageUrl != null) Box(Modifier.padding(top = 8.dp)) {
                    AsyncImage(q.imageUrl, "Question image", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(18.dp)))
                    IconButton(onClick = { vm.removeQuestionImage(i) }, Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close, "Remove image", tint = Color.White) }
                }
                problems.firstOrNull()?.let { Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !locked) { Icon(Icons.Rounded.Image, "Add image") }
                    IconButton(onClick = { vm.move(i, -1) }, enabled = !locked && i > 0) { Icon(Icons.Rounded.ArrowUpward, "Move up") }
                    IconButton(onClick = { vm.move(i, 1) }, enabled = !locked && i < total - 1) { Icon(Icons.Rounded.ArrowDownward, "Move down") }
                    IconButton(onClick = { vm.duplicate(i) }, enabled = !locked) { Icon(Icons.Rounded.ContentCopy, "Duplicate") }
                    IconButton(onClick = { confirmDelete = true }, enabled = !locked) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmDelete) ConfirmationDialog("Delete question?", "Question ${i + 1} will be removed from this quiz.", "Delete",
        onConfirm = { vm.delete(i); confirmDelete = false }, onDismiss = { confirmDelete = false }, destructive = true)
}

@Composable
private fun PreviewStep(d: QuizDraft, modifier: Modifier) {
    val pager = rememberPagerState { d.questions.size + 1 }
    Column(modifier.fillMaxSize()) {
        Text("This is what friends see. Correct answers are marked only for you.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp, modifier = Modifier.weight(1f)) { page ->
            if (page == 0) {
                GradientCard(QuizThemeBrushes.brush(d.theme.key), Modifier.fillMaxWidth()) {
                    Text("FriendTrap", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    Spacer(Modifier.height(30.dp))
                    Text(d.title.ifBlank { "Your quiz" }, style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text(d.description, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
                    Spacer(Modifier.height(20.dp))
                    Text("${d.questions.size} questions · Can you beat everyone else?", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            } else {
                val q = d.questions[page - 1]
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuizQuestionCard(page, d.questions.size, q.text.ifBlank { "Untitled question" }, category = q.category)
                    q.imageUrl?.let { AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(20.dp))) }
                    q.options.forEachIndexed { j, o ->
                        AnswerOptionCard(optionLabels[j], o.text.ifBlank { "—" }, if (o.id == q.correctOptionId) AnswerState.CORRECT else AnswerState.IDLE, onClick = {}, enabled = false)
                    }
                }
            }
        }
        Text("${pager.currentPage + 1} / ${d.questions.size + 1}  ·  swipe", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(12.dp))
    }
}
