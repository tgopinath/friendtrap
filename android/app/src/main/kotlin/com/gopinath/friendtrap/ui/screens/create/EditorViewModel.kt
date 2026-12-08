package com.gopinath.friendtrap.ui.screens.create

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.domain.model.*
import com.gopinath.friendtrap.domain.rules.AccessControl
import com.gopinath.friendtrap.domain.rules.QuizIssue
import com.gopinath.friendtrap.domain.rules.QuizValidator
import com.gopinath.friendtrap.ui.navigation.Editor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class EditorStep { SETUP, QUESTIONS, PREVIEW }

data class EditorUi(
    val loading: Boolean = true,
    val draft: QuizDraft? = null,
    val step: EditorStep = EditorStep.SETUP,
    val expanded: Int? = 0,
    val issues: List<QuizIssue> = emptyList(),
    val showIssues: Boolean = false,
    val plan: Plan = Plan.FREE,
    val questionsLocked: Boolean = false,
    val uploading: Boolean = false,
    val publishing: Boolean = false,
    val published: PublishOutcome? = null,
    val message: String? = null,
    val unlockedThemes: Set<String> = emptySet(),
    val rewardedAvailable: Boolean = false,
    val bank: List<TemplateQuestion> = emptyList(),
)

@OptIn(FlowPreview::class)
@HiltViewModel
class EditorViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val quizzes: QuizRepository,
    private val templates: TemplateRepository,
    private val users: UserRepository,
    private val sessions: SessionRepository,
    private val prefs: PreferencesRepository,
    private val ads: AdsManager,
    private val analytics: Analytics,
) : ViewModel() {
    private val route = handle.toRoute<Editor>()
    private val _ui = MutableStateFlow(EditorUi())
    val ui: StateFlow<EditorUi> = _ui

    init {
        viewModelScope.launch {
            val uid = sessions.session.first { it.loaded }.uid ?: run { _ui.update { it.copy(loading = false, message = "Sign in to create a quiz.") }; return@launch }
            val draft = when {
                route.draftId != null -> quizzes.getDraft(route.draftId)
                route.templateId != null -> templates.byId(route.templateId)?.let { quizzes.draftFromTemplate(uid, it) }?.also { analytics.quizCreated("template") }
                route.copyFromDraftId != null -> quizzes.getDraft(route.copyFromDraftId)?.let { quizzes.copyOf(uid, it) }?.also { analytics.quizCreated("copy") }
                else -> null
            } ?: QuizDraft(id = quizzes.newDraftId(), ownerId = uid, questions = listOf(blankQuestion())).also { analytics.quizCreated("scratch") }
            var locked = false
            draft.publishedQuizId?.let { qid -> locked = !AccessControl.canEditQuestions(quizzes.quiz(qid).first()?.stats?.totalAttempts ?: 0) }
            _ui.update { it.copy(loading = false, draft = draft, plan = sessions.session.value.plan, questionsLocked = locked,
                expanded = if (draft.questions.size <= 1) 0 else null, bank = templates.questionBank(), rewardedAvailable = ads.rewardedAvailable) }
            quizzes.saveDraft(draft)
            prefs.recordFirstAction("create")
            if (prefs.firstAction() == "attempt") analytics.participantToCreator()
        }
        viewModelScope.launch { prefs.rewardedThemes.collect { set -> _ui.update { it.copy(unlockedThemes = set) } } }
        // Autosave: debounced so typing doesn't write on every keystroke.
        viewModelScope.launch { _ui.map { it.draft }.filterNotNull().distinctUntilChanged().drop(1).debounce(700).collect { quizzes.saveDraft(it) } }
        viewModelScope.launch { sessions.session.collect { s -> _ui.update { it.copy(plan = s.plan) } } }
    }

    private fun blankQuestion(): DraftQuestion {
        val id = UUID.randomUUID().toString().take(8)
        return DraftQuestion(id, "", (0..3).map { AnswerOption("$id-$it", "") }, null)
    }

    private fun edit(block: (QuizDraft) -> QuizDraft) = _ui.update { s ->
        val d = s.draft ?: return@update s
        val next = block(d)
        s.copy(draft = next, issues = if (s.showIssues) QuizValidator.validate(next, s.plan) else s.issues)
    }

    private fun editQuestions(block: (MutableList<DraftQuestion>) -> Unit) {
        if (_ui.value.questionsLocked) { _ui.update { it.copy(message = "Friends already played this quiz, so questions are locked. Duplicate it to change them.") }; return }
        edit { d -> d.copy(questions = d.questions.toMutableList().also(block)) }
    }

    fun step(s: EditorStep) = _ui.update { it.copy(step = s) }
    fun expand(i: Int?) = _ui.update { it.copy(expanded = if (it.expanded == i) null else i) }
    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun title(v: String) = edit { it.copy(title = v.take(QuizValidator.MAX_TITLE)) }
    fun description(v: String) = edit { it.copy(description = v.take(QuizValidator.MAX_DESCRIPTION)) }
    fun category(c: QuizCategory) = edit { it.copy(category = c) }
    fun visibility(v: Visibility) = edit { it.copy(visibility = v) }
    fun settings(s: QuizSettings) = edit { it.copy(settings = s) }

    fun isThemeUsable(t: QuizTheme): Boolean {
        val s = _ui.value
        return !t.premium || s.plan == Plan.PREMIUM || "${s.draft?.id}:${t.key}" in s.unlockedThemes
    }

    fun theme(t: QuizTheme) {
        if (!isThemeUsable(t)) { _ui.update { it.copy(message = "${t.label} is a Premium theme.") }; return }
        edit { it.copy(theme = t) }
    }

    /** Rewarded ad: unlock one premium theme for this quiz. */
    fun unlockThemeWithAd(activity: Activity, t: QuizTheme) {
        val id = _ui.value.draft?.id ?: return
        val shown = ads.showRewarded(activity) { viewModelScope.launch { prefs.unlockTheme(id, t.key); edit { it.copy(theme = t) } } }
        if (!shown) _ui.update { it.copy(message = "No video available right now. Try again in a minute.") }
        _ui.update { it.copy(rewardedAvailable = ads.rewardedAvailable) }
    }

    fun cover(uri: Uri) = viewModelScope.launch {
        _ui.update { it.copy(uploading = true) }
        users.uploadImage(uri, "covers").fold({ url -> _ui.update { it.copy(uploading = false) }; edit { it.copy(coverImage = url) } },
            { t -> _ui.update { it.copy(uploading = false, message = t.message) } })
    }
    fun removeCover() = edit { it.copy(coverImage = null) }

    fun questionImage(i: Int, uri: Uri) = viewModelScope.launch {
        _ui.update { it.copy(uploading = true) }
        users.uploadImage(uri, "questions").fold({ url -> _ui.update { it.copy(uploading = false) }; editQuestions { q -> q[i] = q[i].copy(imageUrl = url) } },
            { t -> _ui.update { it.copy(uploading = false, message = t.message) } })
    }

    private fun maxQuestions() = QuizValidator.maxQuestions(_ui.value.plan)

    fun addQuestion() {
        val count = _ui.value.draft?.questions?.size ?: 0
        if (count >= maxQuestions()) { _ui.update { it.copy(message = QuizIssue.TooManyQuestions(maxQuestions(), it.plan).message) }; return }
        editQuestions { it.add(blankQuestion()) }
        _ui.update { it.copy(expanded = count) }
    }

    fun addFromBank(t: TemplateQuestion) {
        val count = _ui.value.draft?.questions?.size ?: 0
        if (count >= maxQuestions()) { _ui.update { it.copy(message = QuizIssue.TooManyQuestions(maxQuestions(), it.plan).message) }; return }
        val id = UUID.randomUUID().toString().take(8)
        editQuestions { it.add(DraftQuestion(id, t.text, t.options.mapIndexed { i, o -> AnswerOption("$id-$i", o) }, null, t.category)) }
        _ui.update { it.copy(expanded = count) }
    }

    fun questionText(i: Int, v: String) = editQuestions { it[i] = it[i].copy(text = v.take(QuizValidator.MAX_QUESTION)) }
    fun optionText(i: Int, optionIndex: Int, v: String) = editQuestions { q ->
        q[i] = q[i].copy(options = q[i].options.mapIndexed { j, o -> if (j == optionIndex) o.copy(text = v.take(QuizValidator.MAX_OPTION)) else o })
    }
    fun correct(i: Int, optionId: String) = editQuestions { it[i] = it[i].copy(correctOptionId = optionId) }
    fun questionCategory(i: Int, c: String) = editQuestions { it[i] = it[i].copy(category = c) }
    fun removeQuestionImage(i: Int) = editQuestions { it[i] = it[i].copy(imageUrl = null) }
    fun delete(i: Int) { editQuestions { it.removeAt(i) }; _ui.update { it.copy(expanded = null) } }
    fun duplicate(i: Int) {
        if ((_ui.value.draft?.questions?.size ?: 0) >= maxQuestions()) { _ui.update { it.copy(message = QuizIssue.TooManyQuestions(maxQuestions(), it.plan).message) }; return }
        editQuestions { list ->
            val src = list[i]; val id = UUID.randomUUID().toString().take(8)
            val idMap = src.options.mapIndexed { j, o -> o.id to "$id-$j" }.toMap()
            list.add(i + 1, src.copy(id = id, text = src.text, options = src.options.mapIndexed { j, o -> AnswerOption("$id-$j", o.text) }, correctOptionId = src.correctOptionId?.let(idMap::get)))
        }
        _ui.update { it.copy(expanded = i + 1) }
    }
    fun move(i: Int, delta: Int) {
        val size = _ui.value.draft?.questions?.size ?: return
        val j = i + delta
        if (j !in 0 until size) return
        editQuestions { java.util.Collections.swap(it, i, j) }
        _ui.update { it.copy(expanded = j) }
    }

    fun validateNow(): Boolean {
        val d = _ui.value.draft ?: return false
        val issues = QuizValidator.validate(d, _ui.value.plan)
        _ui.update { it.copy(issues = issues, showIssues = true) }
        return issues.isEmpty()
    }

    fun publish() {
        val d = _ui.value.draft ?: return
        if (!validateNow()) { _ui.update { it.copy(message = it.issues.first().message) }; return }
        val s = sessions.session.value
        if (d.publishedQuizId == null && !QuizValidator.canCreateAnotherActiveQuiz(s.plan, s.profile?.stats?.activeQuizzes ?: 0)) {
            _ui.update { it.copy(message = "Free accounts can have ${QuizValidator.FREE_ACTIVE_QUIZ_LIMIT} active quizzes. Disable one or go Premium.") }; return
        }
        viewModelScope.launch {
            _ui.update { it.copy(publishing = true) }
            quizzes.publish(d).fold(
                { out -> _ui.update { it.copy(publishing = false, published = out, draft = d.copy(publishedQuizId = out.quizId)) } },
                { t -> _ui.update { it.copy(publishing = false, message = t.message) } },
            )
        }
    }
}
