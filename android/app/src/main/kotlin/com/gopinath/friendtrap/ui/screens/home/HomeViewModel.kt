package com.gopinath.friendtrap.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.domain.model.*
import com.gopinath.friendtrap.domain.rules.LeaderboardSorter
import com.gopinath.friendtrap.domain.rules.StreakCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class HomeStats(val totalAttempts: Int, val participants: Int, val highest: Int, val average: Int)

data class HomeUi(
    val loading: Boolean = true,
    val session: Session? = null,
    val activeQuiz: PublishedQuiz? = null,
    val quizzes: List<PublishedQuiz> = emptyList(),
    val stats: HomeStats = HomeStats(0, 0, 0, 0),
    val champions: List<Attempt> = emptyList(),
    val templates: List<QuizTemplate> = emptyList(),
    val activity: List<NotificationItem> = emptyList(),
    val unread: Int = 0,
    val streak: Int = 0,
    val adsReady: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val quizzes: QuizRepository,
    attempts: AttemptRepository,
    engagement: EngagementRepository,
    templates: TemplateRepository,
    ads: AdsManager,
) : ViewModel() {
    val bannerUnit = ads.bannerUnitId

    fun share(q: PublishedQuiz, onUrl: (String) -> Unit) = viewModelScope.launch {
        onUrl(quizzes.shareUrl(q, com.gopinath.friendtrap.BuildConfig.LINK_HOST, sessions.session.value.uid)); quizzes.recordShare(q.id, "whatsapp")
    }

    private val myQuizzes = sessions.session.map { it.takeIf { s -> s.isRegistered }?.uid }.distinctUntilChanged()
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else quizzes.myQuizzes(uid) }

    private val active = myQuizzes.map { list -> list.firstOrNull { it.status == QuizStatus.PUBLISHED } }

    private val champions = combine(sessions.session, active) { s, q -> s.uid to q?.id }.distinctUntilChanged()
        .flatMapLatest { (uid, qid) -> if (uid == null || qid == null) flowOf(emptyList()) else attempts.forQuiz(qid, uid, orderByScore = true, ascending = false, limit = 10) }
        .map { LeaderboardSorter.champions(it) }

    private val activity = sessions.session.map { it.takeIf { s -> s.isRegistered }?.uid }.distinctUntilChanged()
        .flatMapLatest { uid -> if (uid == null) flowOf(emptyList()) else engagement.notifications(uid, 20) }

    private val templateFlow = flow { emit(templates.all()) }

    val ui: StateFlow<HomeUi> = combine(sessions.session, myQuizzes, champions, activity, combine(templateFlow, ads.ready) { t, r -> t to r }) { s, qs, champs, acts, (tpl, adsReady) ->
        val published = qs.filter { it.status != QuizStatus.REMOVED }
        val total = published.sumOf { it.stats.totalAttempts }
        val avg = if (total == 0) 0 else (published.sumOf { it.stats.averageScore * it.stats.totalAttempts } / total).toInt()
        HomeUi(
            loading = !s.loaded, session = s, activeQuiz = published.firstOrNull { it.status == QuizStatus.PUBLISHED }, quizzes = published,
            stats = HomeStats(total, s.profile?.stats?.totalParticipants ?: total, published.maxOfOrNull { it.stats.highestScore } ?: 0, avg),
            champions = champs, templates = tpl.take(6), activity = acts.take(5), unread = acts.count { !it.read },
            streak = s.profile?.streak?.let { StreakCalculator.visible(it, LocalDate.now(ZoneId.of("Asia/Kolkata"))) } ?: 0,
            adsReady = adsReady && !s.isPremium,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUi())
}
