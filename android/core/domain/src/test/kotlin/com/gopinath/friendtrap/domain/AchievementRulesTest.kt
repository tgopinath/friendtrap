package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.AchievementType.*
import com.gopinath.friendtrap.domain.rules.AchievementRules
import com.gopinath.friendtrap.domain.rules.ActivityFacts
import org.junit.Assert.assertEquals
import org.junit.Test

class AchievementRulesTest {
    @Test fun `nothing for a new user`() = assertEquals(emptySet<Any>(), AchievementRules.earned(ActivityFacts()))

    @Test fun `thresholds unlock the right badges`() {
        assertEquals(setOf(FIRST_QUIZ), AchievementRules.earned(ActivityFacts(quizzesPublished = 1)))
        assertEquals(setOf(FIRST_QUIZ, QUIZ_MASTER, FIRST_10), AchievementRules.earned(ActivityFacts(quizzesPublished = 5, totalParticipants = 10)))
        assertEquals(setOf(FIRST_QUIZ, FIRST_10, HUNDRED, VIRAL_CREATOR),
            AchievementRules.earned(ActivityFacts(quizzesPublished = 2, totalParticipants = 120, maxParticipantsOnOneQuiz = 50)))
        assertEquals(setOf(ULTIMATE_BFF), AchievementRules.earned(ActivityFacts(scoredPerfectOnFriendQuiz = true)))
        assertEquals(setOf(PERFECT_SCORE, FRIENDSHIP_CHAMPION),
            AchievementRules.earned(ActivityFacts(friendScoredPerfectOnMyQuiz = true, weeklyTopThree = true)))
    }

    @Test fun `just below a threshold unlocks nothing`() =
        assertEquals(setOf(FIRST_QUIZ), AchievementRules.earned(ActivityFacts(quizzesPublished = 4, totalParticipants = 9, maxParticipantsOnOneQuiz = 49)))

    @Test fun `already unlocked badges are not unlocked again`() =
        assertEquals(setOf(FIRST_10), AchievementRules.newlyUnlocked(ActivityFacts(quizzesPublished = 1, totalParticipants = 10), setOf(FIRST_QUIZ)))

    @Test fun `progress is clamped`() {
        assertEquals(0.5f, AchievementRules.progress(FIRST_10, ActivityFacts(totalParticipants = 5)))
        assertEquals(1f, AchievementRules.progress(HUNDRED, ActivityFacts(totalParticipants = 500)))
    }
}
