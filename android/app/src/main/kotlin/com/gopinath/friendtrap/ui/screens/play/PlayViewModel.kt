package com.gopinath.friendtrap.ui.screens.play

import android.app.Activity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.domain.model.*
import com.gopinath.friendtrap.domain.rules.AnswerValidator
import com.gopinath.friendtrap.ui.navigation.Play
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class PlayPhase { LOADING, ERROR, LANDING, DETAILS, QUESTION, SUBMITTING, RESULT }

data class PlayUi(
    val phase: PlayPhase = PlayPhase.LOADING,
    val quiz: PublishedQuiz? = null,
    val index: Int = 0,
    val answers: Map<String, String> = emptyMap(),
    val name: String = "",
    val photoUrl: String? = null,
    val anonymous: Boolean = false,
    val hideFromBoard: Boolean = false,
    val ownerPreview: Boolean = false,
    val result: AttemptResult? = null,
    val alreadyPlayed: Boolean = false,
    val board: List<QuizBoardEntry> = emptyList(),
    val error: String? = null,
    val errorEmoji: String = "😵",
    val canRetry: Boolean = true,
    val message: String? = null,
    val isRegistered: Boolean = false,
    val myUid: String? = null,
) {
    val question: PlayQuestion? get() = quiz?.questions?.getOrNull(index)
    val total: Int get() = quiz?.questions?.size ?: 0
    val isLast: Boolean get() = index == total - 1
}

@HiltViewModel
class PlayViewModel @Inject constructor(
    private val handle: SavedStateHandle,
    private val auth: AuthRepository,
    private val sessions: SessionRepository,
    private val quizzes: QuizRepository,
    private val attempts: AttemptRepository,
    private val engagement: EngagementRepository,
    private val prefs: PreferencesRepository,
    private val ads: AdsManager,
    private val analytics: Analytics,
) : ViewModel() {
    val route = handle.toRoute<Play>()
    private val _ui = MutableStateFlow(PlayUi(
        // Answers survive process death so a friend never loses progress.
        answers = (handle.get<HashMap<String, String>>("answers") ?: hashMapOf()),
        index = handle.get<Int>("index") ?: 0,
    ))
    val ui: StateFlow<PlayUi> = _ui
    private var submitting = false

    init { load() }

    private fun persist() { handle["answers"] = HashMap(_ui.value.answers); handle["index"] = _ui.value.index }

    fun load() = viewModelScope.launch {
        _ui.update { it.copy(phase = PlayPhase.LOADING, error = null) }
        analytics.linkOpen()
        val user = runCatching { auth.ensureSignedIn() }.getOrElse { t -> fail(t.toAppError()); return@launch }
        val s = sessions.session.value
        quizzes.loadForPlay(route.slug, null, route.k).fold(
            onSuccess = { loaded ->
                val q = loaded.quiz
                val profile = s.profile
                _ui.update { it.copy(quiz = q, myUid = user.uid, isRegistered = s.isRegistered,
                    name = it.name.ifBlank { profile?.displayName ?: "" }, photoUrl = it.photoUrl ?: profile?.photoUrl) }
                when {
                    q.ownerId == user.uid -> _ui.update { it.copy(phase = PlayPhase.LANDING, ownerPreview = true) }
                    loaded.alreadyAttemptedId != null -> showExisting(loaded.alreadyAttemptedId)
                    _ui.value.answers.isNotEmpty() -> _ui.update { it.copy(phase = PlayPhase.QUESTION) } // restored after process death
                    else -> _ui.update { it.copy(phase = PlayPhase.LANDING) }
                }
            },
            onFailure = { fail(it as? AppError ?: it.toAppError()) },
        )
    }

    private suspend fun showExisting(attemptId: String) {
        attempts.result(attemptId).fold(
            { r -> _ui.update { it.copy(phase = PlayPhase.RESULT, result = r, alreadyPlayed = true) }; loadBoard() },
            { fail(it.toAppError()) },
        )
    }

    private fun fail(e: AppError) = _ui.update {
        val (emoji, msg, retry) = when (e) {
            is AppError.NotFound -> Triple("🕵️", "This FriendTrap doesn't exist or was deleted.", false)
            is AppError.Precondition -> Triple("🔒", e.message.ifBlank { "This quiz isn't taking answers right now." }, false)
            is AppError.Denied -> Triple("🙈", if (route.k == null) "This quiz is private. Ask your friend for the full link." else e.message, false)
            is AppError.Offline -> Triple("📡", e.message, true)
            is AppError.Limit -> Triple("⏳", e.message, true)
            else -> Triple("😵", e.message, true)
        }
        it.copy(phase = PlayPhase.ERROR, error = msg, errorEmoji = emoji, canRetry = retry)
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    fun startQuiz() {
        val q = _ui.value.quiz ?: return
        if (_ui.value.ownerPreview) { _ui.update { it.copy(phase = PlayPhase.QUESTION, index = 0) }; return }
        if (q.settings.participantDetails == ParticipantDetailsTiming.BEFORE) _ui.update { it.copy(phase = PlayPhase.DETAILS) } else beginQuestions()
    }

    private fun beginQuestions() {
        viewModelScope.launch { attempts.start(_ui.value.quiz!!.id, route.k) } // counts a start; scoring never depends on it
        _ui.update { it.copy(phase = PlayPhase.QUESTION, index = 0) }
    }

    fun name(v: String) = _ui.update { it.copy(name = v.take(30)) }
    fun anonymous(v: Boolean) = _ui.update { it.copy(anonymous = v) }
    fun hide(v: Boolean) = _ui.update { it.copy(hideFromBoard = v) }

    fun confirmDetails() {
        val s = _ui.value
        if (!s.anonymous && s.name.trim().length < 2) { _ui.update { it.copy(message = "Add your name so your friend knows who played.") }; return }
        val before = s.quiz?.settings?.participantDetails == ParticipantDetailsTiming.BEFORE
        if (before) beginQuestions() else submit()
    }

    fun select(optionId: String) {
        val q = _ui.value.question ?: return
        _ui.update { it.copy(answers = it.answers + (q.id to optionId)) }
        persist()
    }

    fun next() {
        val s = _ui.value
        if (s.question?.let { s.answers[it.id] } == null && !s.ownerPreview) { _ui.update { it.copy(message = "Pick an answer to continue.") }; return }
        if (!s.isLast) { _ui.update { it.copy(index = it.index + 1) }; persist(); return }
        if (s.ownerPreview) { _ui.update { it.copy(phase = PlayPhase.LANDING, index = 0) }; return }
        if (s.quiz?.settings?.participantDetails == ParticipantDetailsTiming.AFTER) _ui.update { it.copy(phase = PlayPhase.DETAILS) } else submit()
    }

    fun back() { if (_ui.value.index > 0) { _ui.update { it.copy(index = it.index - 1) }; persist() } }

    fun submit() {
        val s = _ui.value
        val q = s.quiz ?: return
        if (submitting) return // no double submissions
        when (val v = AnswerValidator.validate(q.questions, s.answers)) {
            is AnswerValidator.Result.Unanswered -> { _ui.update { it.copy(phase = PlayPhase.QUESTION, index = v.questionIndexes.first(), message = "You skipped a question.") }; return }
            is AnswerValidator.Result.Invalid -> { _ui.update { it.copy(message = "Something's off with an answer. Please pick again.") }; return }
            AnswerValidator.Result.Ok -> Unit
        }
        submitting = true
        _ui.update { it.copy(phase = PlayPhase.SUBMITTING) }
        viewModelScope.launch {
            val anonymous = s.anonymous && q.settings.allowAnonymous
            val participant = ParticipantInfo(if (anonymous) "Anonymous" else s.name.trim(), if (anonymous) null else s.photoUrl, anonymous, s.hideFromBoard || anonymous)
            attempts.submit(q.id, route.k, s.answers, participant, route.vs, route.ref).fold(
                onSuccess = { r ->
                    prefs.recordFirstAction("attempt")
                    handle.remove<HashMap<String, String>>("answers"); handle.remove<Int>("index")
                    _ui.update { it.copy(phase = PlayPhase.RESULT, result = r) }
                    loadBoard()
                },
                onFailure = { t ->
                    submitting = false
                    val e = t.toAppError()
                    if (e is AppError.AlreadyExists) showExisting("${q.id}_${s.myUid}")
                    else if (e is AppError.Offline || e is AppError.Limit) _ui.update { it.copy(phase = PlayPhase.QUESTION, message = e.message + " Your answers are saved.") }
                    else fail(e)
                },
            )
        }
    }

    private suspend fun loadBoard() {
        val q = _ui.value.quiz ?: return
        if (!q.settings.showLeaderboard) return
        engagement.quizLeaderboard(q.id, 10).onSuccess { b -> _ui.update { it.copy(board = b) } }
    }

    /** Natural break: only after the result has been displayed. */
    fun leave(activity: Activity?, then: () -> Unit) = viewModelScope.launch {
        if (activity != null && _ui.value.phase == PlayPhase.RESULT) ads.maybeShowInterstitialAfterResult(activity, sessions.session.value.isPremium)
        then()
    }
}
