package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.rules.AnswerValidator
import org.junit.Assert.assertEquals
import org.junit.Test

class AnswerValidatorTest {
    private val qs = quiz().questions

    @Test fun `all answered is ok`() =
        assertEquals(AnswerValidator.Result.Ok, AnswerValidator.validate(qs, qs.associate { it.id to it.options[1].id }))

    @Test fun `reports unanswered questions`() =
        assertEquals(AnswerValidator.Result.Unanswered(listOf(3, 4)),
            AnswerValidator.validate(qs, qs.take(3).associate { it.id to it.options[0].id }))

    @Test fun `unknown option is invalid`() =
        assertEquals(AnswerValidator.Result.Invalid("q1"), AnswerValidator.validate(qs, mapOf("q1" to "q2-o0")))

    @Test fun `unknown question is invalid`() =
        assertEquals(AnswerValidator.Result.Invalid("zz"), AnswerValidator.validate(qs, mapOf("zz" to "q1-o0")))
}
