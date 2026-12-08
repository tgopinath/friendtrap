package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.Attempt
import com.gopinath.friendtrap.domain.model.LeaderboardEntry
import com.gopinath.friendtrap.domain.rules.AttemptSort
import com.gopinath.friendtrap.domain.rules.LeaderboardSorter
import org.junit.Assert.assertEquals
import org.junit.Test

class LeaderboardSorterTest {
    private fun e(uid: String, points: Int, perfect: Int = 0, at: Long = 0) =
        LeaderboardEntry(uid, uid, uid, null, points, 1, 0, perfect, at)
    private fun a(id: String, score: Int, at: Long, dur: Int = 60, hidden: Boolean = false) =
        Attempt(id, "q", id, id, null, false, hidden, score / 10, 10, score, dur, at)

    @Test fun `ranks by points then perfect count then time`() {
        val ranked = LeaderboardSorter.rank(listOf(e("a", 100), e("b", 300), e("c", 300, perfect = 2), e("d", 100, at = -1)))
        assertEquals(listOf("c", "b", "d", "a"), ranked.map { it.uid })
        assertEquals(listOf(1, 2, 3, 3), ranked.map { it.rank })
    }

    @Test fun `empty leaderboard stays empty`() = assertEquals(emptyList<LeaderboardEntry>(), LeaderboardSorter.rank(emptyList()))

    @Test fun `attempt sorting`() {
        val list = listOf(a("x", 50, 1), a("y", 90, 2), a("z", 90, 3, dur = 30))
        assertEquals(listOf("z", "y", "x"), LeaderboardSorter.sortAttempts(list, AttemptSort.HIGHEST).map { it.id })
        assertEquals(listOf("x", "z", "y"), LeaderboardSorter.sortAttempts(list, AttemptSort.LOWEST).map { it.id })
        assertEquals(listOf("z", "y", "x"), LeaderboardSorter.sortAttempts(list, AttemptSort.RECENT).map { it.id })
    }

    @Test fun `champions skip hidden attempts`() {
        val list = listOf(a("x", 100, 1, hidden = true), a("y", 80, 2), a("z", 70, 3), a("w", 60, 4))
        assertEquals(listOf("y", "z", "w"), LeaderboardSorter.champions(list).map { it.id })
    }
}
