package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.PublishedQuiz
import com.gopinath.friendtrap.domain.model.QuizStatus
import com.gopinath.friendtrap.domain.model.Visibility

sealed interface PlayAccess {
    data object Allowed : PlayAccess
    data object OwnQuiz : PlayAccess
    data object Disabled : PlayAccess
    data object Removed : PlayAccess
    data object NeedsKey : PlayAccess
    data object Blocked : PlayAccess
    data object AlreadyPlayed : PlayAccess
}

/** Client-side mirror of the server's access checks, used to show the right screen without a round trip. */
object AccessControl {
    fun canPlay(
        quiz: PublishedQuiz,
        viewerUid: String?,
        hasValidKey: Boolean,
        viewerIsBlockedByOwner: Boolean,
        alreadyAttempted: Boolean,
    ): PlayAccess = when {
        quiz.status == QuizStatus.REMOVED -> PlayAccess.Removed
        quiz.status == QuizStatus.DISABLED -> PlayAccess.Disabled
        viewerUid != null && viewerUid == quiz.ownerId -> PlayAccess.OwnQuiz
        quiz.visibility == Visibility.PRIVATE && !hasValidKey -> PlayAccess.NeedsKey
        viewerIsBlockedByOwner -> PlayAccess.Blocked
        alreadyAttempted -> PlayAccess.AlreadyPlayed
        else -> PlayAccess.Allowed
    }

    fun canEditQuestions(totalAttempts: Int) = totalAttempts == 0

    fun canViewResults(viewerUid: String?, ownerId: String) = viewerUid != null && viewerUid == ownerId

    fun isListedInExplore(quiz: PublishedQuiz) = quiz.visibility == Visibility.PUBLIC && quiz.status == QuizStatus.PUBLISHED
}
