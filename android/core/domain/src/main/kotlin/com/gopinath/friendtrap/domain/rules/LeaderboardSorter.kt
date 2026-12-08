package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.Attempt
import com.gopinath.friendtrap.domain.model.LeaderboardEntry

enum class AttemptSort { HIGHEST, RECENT, LOWEST }

object LeaderboardSorter {
    /** Points desc, then perfect scores desc, then whoever got there first. Equal keys share a rank (1, 1, 3). */
    fun rank(entries: List<LeaderboardEntry>): List<LeaderboardEntry> {
        val sorted = entries.sortedWith(
            compareByDescending<LeaderboardEntry> { it.points }
                .thenByDescending { it.perfectCount }
                .thenBy { it.updatedAtMillis }
        )
        var rank = 0
        var previous: LeaderboardEntry? = null
        return sorted.mapIndexed { index, e ->
            if (previous == null || previous!!.points != e.points || previous!!.perfectCount != e.perfectCount) rank = index + 1
            previous = e
            e.copy(rank = rank)
        }
    }

    fun sortAttempts(attempts: List<Attempt>, sort: AttemptSort): List<Attempt> = when (sort) {
        AttemptSort.HIGHEST -> attempts.sortedWith(compareByDescending<Attempt> { it.score }.thenBy { it.durationSec }.thenBy { it.completedAtMillis })
        AttemptSort.LOWEST -> attempts.sortedWith(compareBy<Attempt> { it.score }.thenByDescending { it.completedAtMillis })
        AttemptSort.RECENT -> attempts.sortedByDescending { it.completedAtMillis }
    }

    /** Top three "Friendship Champions" of a quiz, ignoring attempts the owner hid. */
    fun champions(attempts: List<Attempt>, count: Int = 3) =
        sortAttempts(attempts.filterNot { it.hiddenByOwner }, AttemptSort.HIGHEST).take(count)
}
