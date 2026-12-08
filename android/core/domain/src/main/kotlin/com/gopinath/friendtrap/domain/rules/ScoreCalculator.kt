package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.ScoreCategory
import kotlin.math.roundToInt

/**
 * Friendship Score = (correct / total) x 100, rounded to the nearest whole number.
 * The server is the source of truth; this mirror exists for previews and tests.
 */
object ScoreCalculator {
    fun score(correct: Int, total: Int): Int {
        require(total > 0) { "total must be positive" }
        require(correct in 0..total) { "correct must be between 0 and total" }
        return ((correct.toDouble() / total) * 100).roundToInt()
    }

    fun countCorrect(answers: Map<String, String>, answerKey: Map<String, String>): Int =
        answerKey.count { (questionId, correct) -> answers[questionId] == correct }

    fun category(score: Int): ScoreCategory = ScoreCategory.forScore(score)

    /** "Your friendship accuracy: 85%" */
    fun accuracyLabel(score: Int) = "Your friendship accuracy: $score%"
}
