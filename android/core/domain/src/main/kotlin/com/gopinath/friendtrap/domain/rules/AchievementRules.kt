package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.AchievementType

/** Facts about a user's activity. Mirrors firebase/functions/src/domain/achievements.ts. */
data class ActivityFacts(
    val quizzesPublished: Int = 0,
    val totalParticipants: Int = 0,
    val maxParticipantsOnOneQuiz: Int = 0,
    val scoredPerfectOnFriendQuiz: Boolean = false,
    val friendScoredPerfectOnMyQuiz: Boolean = false,
    val weeklyTopThree: Boolean = false,
)

object AchievementRules {
    fun earned(f: ActivityFacts): Set<AchievementType> = buildSet {
        if (f.quizzesPublished >= 1) add(AchievementType.FIRST_QUIZ)
        if (f.quizzesPublished >= 5) add(AchievementType.QUIZ_MASTER)
        if (f.totalParticipants >= 10) add(AchievementType.FIRST_10)
        if (f.totalParticipants >= 100) add(AchievementType.HUNDRED)
        if (f.maxParticipantsOnOneQuiz >= 50) add(AchievementType.VIRAL_CREATOR)
        if (f.scoredPerfectOnFriendQuiz) add(AchievementType.ULTIMATE_BFF)
        if (f.friendScoredPerfectOnMyQuiz) add(AchievementType.PERFECT_SCORE)
        if (f.weeklyTopThree) add(AchievementType.FRIENDSHIP_CHAMPION)
    }

    fun newlyUnlocked(f: ActivityFacts, alreadyUnlocked: Set<AchievementType>) = earned(f) - alreadyUnlocked

    /** Progress 0..1 toward a badge, for the achievements screen. */
    fun progress(type: AchievementType, f: ActivityFacts): Float = when (type) {
        AchievementType.FIRST_QUIZ -> (f.quizzesPublished / 1f)
        AchievementType.QUIZ_MASTER -> f.quizzesPublished / 5f
        AchievementType.FIRST_10 -> f.totalParticipants / 10f
        AchievementType.HUNDRED -> f.totalParticipants / 100f
        AchievementType.VIRAL_CREATOR -> f.maxParticipantsOnOneQuiz / 50f
        AchievementType.ULTIMATE_BFF -> if (f.scoredPerfectOnFriendQuiz) 1f else 0f
        AchievementType.PERFECT_SCORE -> if (f.friendScoredPerfectOnMyQuiz) 1f else 0f
        AchievementType.FRIENDSHIP_CHAMPION -> if (f.weeklyTopThree) 1f else 0f
    }.coerceIn(0f, 1f)
}
