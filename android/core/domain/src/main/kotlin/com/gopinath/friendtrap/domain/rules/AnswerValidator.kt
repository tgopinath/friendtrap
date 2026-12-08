package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.PlayQuestion

/** Checks a participant's answer sheet before it is sent. The server re-checks everything. */
object AnswerValidator {
    sealed interface Result {
        data object Ok : Result
        data class Unanswered(val questionIndexes: List<Int>) : Result
        data class Invalid(val questionId: String) : Result
    }

    fun validate(questions: List<PlayQuestion>, answers: Map<String, String>): Result {
        val byId = questions.associateBy { it.id }
        answers.forEach { (qid, optionId) ->
            val q = byId[qid] ?: return Result.Invalid(qid)
            if (q.options.none { it.id == optionId }) return Result.Invalid(qid)
        }
        val missing = questions.mapIndexedNotNull { i, q -> if (answers[q.id] == null) i else null }
        return if (missing.isEmpty()) Result.Ok else Result.Unanswered(missing)
    }
}
