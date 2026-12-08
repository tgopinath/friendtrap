package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.DraftQuestion
import com.gopinath.friendtrap.domain.model.Plan
import com.gopinath.friendtrap.domain.model.QuizDraft

sealed interface QuizIssue {
    val message: String
    data object TitleTooShort : QuizIssue { override val message = "Give your quiz a title (at least 3 characters)." }
    data object TitleTooLong : QuizIssue { override val message = "Keep the title under ${QuizValidator.MAX_TITLE} characters." }
    data object DescriptionTooLong : QuizIssue { override val message = "Keep the description under ${QuizValidator.MAX_DESCRIPTION} characters." }
    data class TooFewQuestions(val min: Int) : QuizIssue { override val message = "Add at least $min questions." }
    data class TooManyQuestions(val max: Int, val plan: Plan) : QuizIssue {
        override val message = if (plan == Plan.FREE) "Free quizzes can have up to $max questions. Go Premium for more."
        else "Quizzes can have up to $max questions."
    }
    data class EmptyQuestion(val index: Int) : QuizIssue { override val message = "Question ${index + 1} needs text." }
    data class QuestionTooLong(val index: Int) : QuizIssue { override val message = "Question ${index + 1} is too long." }
    data class WrongOptionCount(val index: Int) : QuizIssue { override val message = "Question ${index + 1} needs exactly 4 options." }
    data class EmptyOption(val index: Int) : QuizIssue { override val message = "Fill in every option for question ${index + 1}." }
    data class DuplicateOptions(val index: Int) : QuizIssue { override val message = "Question ${index + 1} has duplicate options." }
    data class NoCorrectAnswer(val index: Int) : QuizIssue { override val message = "Pick the correct answer for question ${index + 1}." }
    data class DuplicateQuestion(val index: Int) : QuizIssue { override val message = "Question ${index + 1} repeats an earlier question." }
}

/** Mirrors firebase/functions/src/domain/validation.ts. */
object QuizValidator {
    const val MIN_QUESTIONS = 5
    const val MAX_QUESTIONS_FREE = 20
    const val MAX_QUESTIONS_PREMIUM = 50
    const val OPTIONS_PER_QUESTION = 4
    const val MIN_TITLE = 3
    const val MAX_TITLE = 60
    const val MAX_DESCRIPTION = 200
    const val MAX_QUESTION = 200
    const val MAX_OPTION = 80
    const val FREE_ACTIVE_QUIZ_LIMIT = 3

    fun maxQuestions(plan: Plan) = if (plan == Plan.PREMIUM) MAX_QUESTIONS_PREMIUM else MAX_QUESTIONS_FREE

    fun normalize(text: String) = text.trim().replace(Regex("\\s+"), " ").lowercase()

    fun validateQuestion(q: DraftQuestion, index: Int): List<QuizIssue> {
        val issues = mutableListOf<QuizIssue>()
        if (q.text.isBlank()) issues += QuizIssue.EmptyQuestion(index)
        else if (q.text.trim().length > MAX_QUESTION) issues += QuizIssue.QuestionTooLong(index)
        if (q.options.size != OPTIONS_PER_QUESTION) issues += QuizIssue.WrongOptionCount(index)
        if (q.options.any { it.text.isBlank() || it.text.trim().length > MAX_OPTION }) issues += QuizIssue.EmptyOption(index)
        val filled = q.options.filter { it.text.isNotBlank() }.map { normalize(it.text) }
        if (filled.size != filled.toSet().size) issues += QuizIssue.DuplicateOptions(index)
        if (q.correctOptionId == null || q.options.count { it.id == q.correctOptionId } != 1) issues += QuizIssue.NoCorrectAnswer(index)
        return issues
    }

    fun validate(draft: QuizDraft, plan: Plan): List<QuizIssue> {
        val issues = mutableListOf<QuizIssue>()
        val title = draft.title.trim()
        if (title.length < MIN_TITLE) issues += QuizIssue.TitleTooShort
        if (title.length > MAX_TITLE) issues += QuizIssue.TitleTooLong
        if (draft.description.trim().length > MAX_DESCRIPTION) issues += QuizIssue.DescriptionTooLong
        if (draft.questions.size < MIN_QUESTIONS) issues += QuizIssue.TooFewQuestions(MIN_QUESTIONS)
        val max = maxQuestions(plan)
        if (draft.questions.size > max) issues += QuizIssue.TooManyQuestions(max, plan)
        val seen = mutableSetOf<String>()
        draft.questions.forEachIndexed { i, q ->
            issues += validateQuestion(q, i)
            val key = normalize(q.text)
            if (key.isNotEmpty() && !seen.add(key)) issues += QuizIssue.DuplicateQuestion(i)
        }
        return issues
    }

    fun canCreateAnotherActiveQuiz(plan: Plan, activeQuizzes: Int) =
        plan == Plan.PREMIUM || activeQuizzes < FREE_ACTIVE_QUIZ_LIMIT
}
