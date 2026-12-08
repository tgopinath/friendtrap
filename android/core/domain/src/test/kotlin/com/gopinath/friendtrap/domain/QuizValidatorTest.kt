package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.Plan
import com.gopinath.friendtrap.domain.rules.QuizIssue
import com.gopinath.friendtrap.domain.rules.QuizValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuizValidatorTest {
    @Test fun `five valid questions pass`() = assertEquals(emptyList<QuizIssue>(), QuizValidator.validate(draft(5), Plan.FREE))

    @Test fun `fewer than five questions fail`() =
        assertTrue(QuizValidator.validate(draft(4), Plan.FREE).any { it is QuizIssue.TooFewQuestions })

    @Test fun `free plan caps at twenty, premium allows more`() {
        assertTrue(QuizValidator.validate(draft(21), Plan.FREE).any { it is QuizIssue.TooManyQuestions })
        assertEquals(emptyList<QuizIssue>(), QuizValidator.validate(draft(21), Plan.PREMIUM))
        assertTrue(QuizValidator.validate(draft(20), Plan.FREE).isEmpty())
    }

    @Test fun `empty question text fails`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[2] = question(3, text = "  ") }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.EmptyQuestion(2)))
    }

    @Test fun `duplicate options fail ignoring case and spaces`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[0] = question(1, options = listOf("Pizza", " pizza ", "Dosa", "Idli")) }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.DuplicateOptions(0)))
    }

    @Test fun `missing correct answer fails`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[1] = question(2, correct = null) }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.NoCorrectAnswer(1)))
    }

    @Test fun `correct answer must be one of the options`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[1] = question(2).copy(correctOptionId = "nope") }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.NoCorrectAnswer(1)))
    }

    @Test fun `needs exactly four options`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[0] = question(1, options = listOf("a", "b", "c")) }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.WrongOptionCount(0)))
    }

    @Test fun `blank option fails`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[0] = question(1, options = listOf("a", "", "c", "d")) }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.EmptyOption(0)))
    }

    @Test fun `title rules`() {
        assertTrue(QuizValidator.validate(draft(title = "Hi"), Plan.FREE).contains(QuizIssue.TitleTooShort))
        assertTrue(QuizValidator.validate(draft(title = "x".repeat(61)), Plan.FREE).contains(QuizIssue.TitleTooLong))
    }

    @Test fun `duplicate question text fails`() {
        val d = draft().let { it.copy(questions = it.questions.toMutableList().also { q -> q[4] = question(5, text = "question 1?") }) }
        assertTrue(QuizValidator.validate(d, Plan.FREE).contains(QuizIssue.DuplicateQuestion(4)))
    }

    @Test fun `free plan allows three active quizzes`() {
        assertTrue(QuizValidator.canCreateAnotherActiveQuiz(Plan.FREE, 2))
        assertFalse(QuizValidator.canCreateAnotherActiveQuiz(Plan.FREE, 3))
        assertTrue(QuizValidator.canCreateAnotherActiveQuiz(Plan.PREMIUM, 300))
    }
}
