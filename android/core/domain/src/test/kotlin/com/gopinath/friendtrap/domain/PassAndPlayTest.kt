package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.ScoreCategory
import com.gopinath.friendtrap.domain.model.TemplateQuestion
import com.gopinath.friendtrap.domain.rules.PassAndPlay
import com.gopinath.friendtrap.domain.rules.PassAndPlay.Step
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class PassAndPlayTest {
    private val bank = (1..30).map { TemplateQuestion("Question $it?", "personal", listOf("A", "B", "C", "D")) } +
        TemplateQuestion("Question 1?", "personal", listOf("A", "B")) + TemplateQuestion("One option", "personal", listOf("A"))

    private fun play(s0: PassAndPlay.State, answers: List<Int>, guesses: List<Int>): PassAndPlay.State {
        var s = s0
        answers.forEach { s = PassAndPlay.next(PassAndPlay.pick(s, it)) }
        assertEquals(Step.HANDOFF, s.step)
        s = PassAndPlay.handedOver(s)
        guesses.forEach { s = PassAndPlay.next(PassAndPlay.pick(s, it)) }
        return s
    }

    @Test fun namesMustBeTwoDifferentPeople() {
        assertTrue(PassAndPlay.canStart(listOf("Priya", " Karthik ")))
        assertFalse(PassAndPlay.canStart(listOf("Priya", "")))
        assertFalse(PassAndPlay.canStart(listOf("Priya", "priya ")))
        assertEquals("Anu Devi", PassAndPlay.cleanName("  Anu   Devi "))
    }

    @Test fun questionsAreUniqueAndBounded() {
        val qs = PassAndPlay.pickQuestions(bank, 10, Random(1))
        assertEquals(10, qs.size)
        assertEquals(10, qs.map { it.text.lowercase() }.toSet().size)
        assertTrue(qs.none { it.options.size < 2 })
        assertEquals(PassAndPlay.MAX_QUESTIONS, PassAndPlay.pickQuestions(bank, 99).size)
        assertEquals(PassAndPlay.MIN_QUESTIONS, PassAndPlay.pickQuestions(bank, 1).size)
    }

    @Test fun cannotMoveOnWithoutPicking() {
        val s = PassAndPlay.start(listOf("Priya", "Karthik"), PassAndPlay.pickQuestions(bank, 5, Random(2)))
        assertEquals(s, PassAndPlay.next(s))
        assertEquals(s, PassAndPlay.pick(s, 9))
    }

    @Test fun fullGameScoresBothWaysAndPicksAWinner() {
        var s = PassAndPlay.start(listOf("Priya", "Karthik"), PassAndPlay.pickQuestions(bank, 5, Random(3)))
        s = play(s, listOf(0, 1, 2, 3, 0), listOf(0, 1, 2, 3, 0))
        assertEquals(Step.RESULT, s.step)
        assertEquals(PassAndPlay.Round("Priya", "Karthik", 100, 5, 5), s.rounds[0])
        assertEquals(ScoreCategory.BFF, s.rounds[0].category)
        assertNull(s.winner)
        s = PassAndPlay.swap(s, PassAndPlay.pickQuestions(bank, 5, Random(4)))
        assertEquals("Karthik", s.subject); assertEquals("Priya", s.guesser)
        s = play(s, listOf(0, 0, 0, 0, 0), listOf(0, 1, 1, 1, 1))
        assertEquals(20, s.rounds[1].score)
        assertTrue(s.bothPlayed)
        assertEquals("Karthik", s.winner)
        assertEquals(s, PassAndPlay.swap(s, emptyList()))
    }

    @Test fun backKeepsEarlierPicks() {
        var s = PassAndPlay.start(listOf("A", "B"), PassAndPlay.pickQuestions(bank, 5, Random(5)))
        s = PassAndPlay.next(PassAndPlay.pick(s, 2))
        s = PassAndPlay.back(s)
        assertEquals(0, s.index); assertEquals(2, s.picked)
    }
}
