package com.gopinath.friendtrap.domain.model

enum class Visibility(val key: String) {
    PUBLIC("public"), UNLISTED("unlisted"), PRIVATE("private");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: UNLISTED }
}

enum class ParticipantDetailsTiming(val key: String) {
    BEFORE("before"), AFTER("after");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: BEFORE }
}

enum class QuizStatus(val key: String) {
    PUBLISHED("published"), DISABLED("disabled"), REMOVED("removed");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: PUBLISHED }
}

enum class Plan(val key: String) {
    FREE("free"), PREMIUM("premium");
    companion object { fun from(key: String?) = if (key == "premium") PREMIUM else FREE }
}

/** Quiz look. Premium themes need the premium plan (or a rewarded-ad unlock for one quiz). */
enum class QuizTheme(val key: String, val label: String, val premium: Boolean) {
    GRAPE("grape", "Grape Pop", false),
    SUNSET("sunset", "Sunset", false),
    MINT("mint", "Mint Fresh", false),
    MIDNIGHT("midnight", "Midnight", true),
    CANDY("candy", "Cotton Candy", true),
    GOLD("gold", "Golden Hour", true);
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: GRAPE }
}

enum class QuizCategory(val key: String, val label: String) {
    BEST_FRIENDS("bestfriends", "Best Friends"),
    COLLEGE("college", "College"),
    COUPLES("couples", "Couples"),
    FAMILY("family", "Family"),
    FUNNY("funny", "Funny"),
    PERSONALITY("personality", "Personality"),
    GENERAL("general", "General Knowledge About Friends");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } ?: BEST_FRIENDS }
}

data class QuizSettings(
    val allowAnonymous: Boolean = true,
    val participantDetails: ParticipantDetailsTiming = ParticipantDetailsTiming.BEFORE,
    val allowAnswerReview: Boolean = false,
    val showLeaderboard: Boolean = true,
)

data class AnswerOption(val id: String, val text: String)

/** A question as the owner edits it, including the correct answer. Lives only in the owner's draft. */
data class DraftQuestion(
    val id: String,
    val text: String,
    val options: List<AnswerOption>,
    val correctOptionId: String?,
    val category: String = "personal",
    val imageUrl: String? = null,
)

data class QuizDraft(
    val id: String,
    val ownerId: String,
    val title: String = "",
    val description: String = "",
    val coverImage: String? = null,
    val theme: QuizTheme = QuizTheme.GRAPE,
    val category: QuizCategory = QuizCategory.BEST_FRIENDS,
    val visibility: Visibility = Visibility.UNLISTED,
    val settings: QuizSettings = QuizSettings(),
    val questions: List<DraftQuestion> = emptyList(),
    val templateId: String? = null,
    val publishedQuizId: String? = null,
    val updatedAtMillis: Long = 0,
)

/** A question as a participant sees it: no correct answer. */
data class PlayQuestion(
    val id: String,
    val text: String,
    val options: List<AnswerOption>,
    val category: String = "personal",
    val imageUrl: String? = null,
)

data class OwnerSnapshot(val displayName: String, val username: String, val photoUrl: String?)

data class QuizStats(
    val totalAttempts: Int = 0,
    val starts: Int = 0,
    val linkClicks: Int = 0,
    val shares: Int = 0,
    val averageScore: Double = 0.0,
    val highestScore: Int = 0,
    val lowestScore: Int = 0,
    val perfectScores: Int = 0,
) {
    /** Share of started attempts that were completed, 0..100. */
    val completionRate: Int get() = if (starts <= 0) (if (totalAttempts > 0) 100 else 0)
        else ((totalAttempts.toDouble() / starts) * 100).toInt().coerceIn(0, 100)
}

data class PublishedQuiz(
    val id: String,
    val ownerId: String,
    val owner: OwnerSnapshot,
    val slug: String,
    val title: String,
    val description: String,
    val coverImage: String?,
    val theme: QuizTheme,
    val category: QuizCategory,
    val visibility: Visibility,
    val status: QuizStatus,
    val settings: QuizSettings,
    val questions: List<PlayQuestion>,
    val questionCount: Int,
    val stats: QuizStats,
    val createdAtMillis: Long,
    val featured: Boolean = false,
)

data class ParticipantInfo(
    val displayName: String,
    val photoUrl: String? = null,
    val isAnonymous: Boolean = false,
    val hideFromLeaderboard: Boolean = false,
)

data class ReviewItem(val questionId: String, val selectedOptionId: String?, val correctOptionId: String, val isCorrect: Boolean)

data class AttemptSummary(
    val attemptId: String,
    val participantName: String,
    val participantPhoto: String?,
    val isAnonymous: Boolean,
    val score: Int,
    val correctAnswers: Int,
    val totalQuestions: Int,
)

data class CompareResult(val a: AttemptSummary, val b: AttemptSummary, val difference: Int, val winner: String)

data class AttemptResult(
    val attemptId: String,
    val quizId: String,
    val correctAnswers: Int,
    val totalQuestions: Int,
    val score: Int,
    val category: ScoreCategory,
    val review: List<ReviewItem>?,
    val quizTitle: String,
    val ownerName: String,
    val vs: CompareResult? = null,
) {
    val incorrectAnswers: Int get() = totalQuestions - correctAnswers
}

/** An attempt as the quiz owner sees it on the results dashboard. */
data class Attempt(
    val id: String,
    val quizId: String,
    val participantId: String,
    val participantName: String,
    val participantPhoto: String?,
    val isAnonymous: Boolean,
    val hiddenByOwner: Boolean,
    val correctAnswers: Int,
    val totalQuestions: Int,
    val score: Int,
    val durationSec: Int,
    val completedAtMillis: Long,
)

data class LeaderboardEntry(
    val uid: String,
    val displayName: String,
    val username: String?,
    val photoUrl: String?,
    val points: Int,
    val quizzesPlayed: Int,
    val bestScore: Int,
    val perfectCount: Int,
    val updatedAtMillis: Long,
    val rank: Int = 0,
)

data class UserStats(
    val quizzesCreated: Int = 0,
    val activeQuizzes: Int = 0,
    val totalParticipants: Int = 0,
    val attemptsMade: Int = 0,
    val perfectScores: Int = 0,
)

data class Streak(val current: Int = 0, val best: Int = 0, val lastDay: String? = null)

data class UserProfile(
    val uid: String,
    val username: String,
    val displayName: String,
    val photoUrl: String?,
    val bio: String,
    val createdAtMillis: Long,
    val plan: Plan,
    val stats: UserStats,
    val streak: Streak,
    val isActive: Boolean = true,
)

data class PrivacySettings(val hideFromLeaderboards: Boolean = false, val showProfileOnQuizzes: Boolean = true)

data class NotificationSettings(
    val quizCompleted: Boolean = true,
    val perfectScore: Boolean = true,
    val milestones: Boolean = true,
    val achievements: Boolean = true,
    val weeklyLeaderboard: Boolean = true,
)

data class NotificationItem(
    val id: String,
    val type: String,
    val title: String,
    val message: String,
    val quizId: String?,
    val attemptId: String?,
    val read: Boolean,
    val createdAtMillis: Long,
)

data class Achievement(val type: AchievementType, val unlockedAtMillis: Long)

enum class AchievementType(val key: String, val title: String, val description: String, val emoji: String) {
    FIRST_QUIZ("FIRST_QUIZ", "First Quiz Created", "You published your first FriendTrap.", "🎉"),
    FIRST_10("FIRST_10", "First 10 Participants", "Ten friends took your quizzes.", "🔟"),
    HUNDRED("HUNDRED", "100 Participants", "A hundred friends took the challenge.", "💯"),
    ULTIMATE_BFF("ULTIMATE_BFF", "Ultimate BFF", "You scored 100% on a friend's quiz.", "🏆"),
    QUIZ_MASTER("QUIZ_MASTER", "Quiz Master", "You published five quizzes.", "🧠"),
    PERFECT_SCORE("PERFECT_SCORE", "Perfect Score", "A friend scored 100% on your quiz.", "⭐"),
    VIRAL_CREATOR("VIRAL_CREATOR", "Viral Creator", "One quiz reached 50 participants.", "🚀"),
    FRIENDSHIP_CHAMPION("FRIENDSHIP_CHAMPION", "Friendship Champion", "Top 3 on a weekly leaderboard.", "👑");
    companion object { fun from(key: String?) = entries.firstOrNull { it.key == key } }
}

data class TemplateQuestion(val text: String, val category: String, val options: List<String>)

data class QuizTemplate(
    val id: String,
    val title: String,
    val description: String,
    val emoji: String,
    val category: QuizCategory,
    val gradient: List<String>,
    val questions: List<TemplateQuestion>,
)
