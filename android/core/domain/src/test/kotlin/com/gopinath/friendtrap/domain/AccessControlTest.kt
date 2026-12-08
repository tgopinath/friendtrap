package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.QuizStatus
import com.gopinath.friendtrap.domain.model.Visibility
import com.gopinath.friendtrap.domain.rules.AccessControl
import com.gopinath.friendtrap.domain.rules.PlayAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessControlTest {
    private fun check(q: com.gopinath.friendtrap.domain.model.PublishedQuiz, uid: String? = "friend", key: Boolean = false, blocked: Boolean = false, played: Boolean = false) =
        AccessControl.canPlay(q, uid, key, blocked, played)

    @Test fun `friend can play an unlisted quiz`() = assertEquals(PlayAccess.Allowed, check(quiz()))
    @Test fun `guest without account can play`() = assertEquals(PlayAccess.Allowed, check(quiz(), uid = null))
    @Test fun `owner cannot play own quiz`() = assertEquals(PlayAccess.OwnQuiz, check(quiz(), uid = "owner"))
    @Test fun `private quiz needs the key`() {
        assertEquals(PlayAccess.NeedsKey, check(quiz(visibility = Visibility.PRIVATE)))
        assertEquals(PlayAccess.Allowed, check(quiz(visibility = Visibility.PRIVATE), key = true))
    }
    @Test fun `disabled and removed quizzes are closed`() {
        assertEquals(PlayAccess.Disabled, check(quiz(status = QuizStatus.DISABLED)))
        assertEquals(PlayAccess.Removed, check(quiz(status = QuizStatus.REMOVED)))
    }
    @Test fun `blocked user and duplicate attempt`() {
        assertEquals(PlayAccess.Blocked, check(quiz(), blocked = true))
        assertEquals(PlayAccess.AlreadyPlayed, check(quiz(), played = true))
    }
    @Test fun `only the owner sees results`() {
        assertTrue(AccessControl.canViewResults("owner", "owner"))
        assertFalse(AccessControl.canViewResults("friend", "owner"))
        assertFalse(AccessControl.canViewResults(null, "owner"))
    }
    @Test fun `questions lock after the first attempt`() {
        assertTrue(AccessControl.canEditQuestions(0)); assertFalse(AccessControl.canEditQuestions(1))
    }
    @Test fun `only public published quizzes are listed`() {
        assertTrue(AccessControl.isListedInExplore(quiz(visibility = Visibility.PUBLIC)))
        assertFalse(AccessControl.isListedInExplore(quiz(visibility = Visibility.UNLISTED)))
        assertFalse(AccessControl.isListedInExplore(quiz(visibility = Visibility.PUBLIC, status = QuizStatus.DISABLED)))
    }
}
