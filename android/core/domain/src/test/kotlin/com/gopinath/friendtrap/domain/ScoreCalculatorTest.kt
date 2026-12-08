package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.ScoreCategory
import com.gopinath.friendtrap.domain.rules.ScoreCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreCalculatorTest {
    @Test fun `score is correct over total times 100 rounded`() {
        assertEquals(0, ScoreCalculator.score(0, 10))
        assertEquals(100, ScoreCalculator.score(10, 10))
        assertEquals(67, ScoreCalculator.score(2, 3))
        assertEquals(33, ScoreCalculator.score(1, 3))
        assertEquals(85, ScoreCalculator.score(17, 20))
    }

    @Test(expected = IllegalArgumentException::class) fun `zero questions rejected`() { ScoreCalculator.score(0, 0) }
    @Test(expected = IllegalArgumentException::class) fun `more correct than total rejected`() { ScoreCalculator.score(6, 5) }

    @Test fun `category boundaries match the spec`() {
        assertEquals(ScoreCategory.STRANGER, ScoreCalculator.category(0))
        assertEquals(ScoreCategory.STRANGER, ScoreCalculator.category(20))
        assertEquals(ScoreCategory.HANGOUT, ScoreCalculator.category(21))
        assertEquals(ScoreCategory.HANGOUT, ScoreCalculator.category(40))
        assertEquals(ScoreCategory.NOT_BAD, ScoreCalculator.category(41))
        assertEquals(ScoreCategory.NOT_BAD, ScoreCalculator.category(60))
        assertEquals(ScoreCategory.PRETTY_WELL, ScoreCalculator.category(61))
        assertEquals(ScoreCategory.PRETTY_WELL, ScoreCalculator.category(80))
        assertEquals(ScoreCategory.TWIN, ScoreCalculator.category(81))
        assertEquals(ScoreCategory.TWIN, ScoreCalculator.category(99))
        assertEquals(ScoreCategory.BFF, ScoreCalculator.category(100))
    }

    @Test fun `counts only answers that match the key`() {
        val key = mapOf("q1" to "a", "q2" to "b", "q3" to "c")
        assertEquals(2, ScoreCalculator.countCorrect(mapOf("q1" to "a", "q2" to "x", "q3" to "c", "zz" to "a"), key))
        assertEquals(0, ScoreCalculator.countCorrect(emptyMap(), key))
    }
}
