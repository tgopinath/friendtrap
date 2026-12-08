package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.Streak
import java.time.LocalDate

/** Friendship streak: consecutive days (IST) with at least one quiz played or published. */
object StreakCalculator {
    fun onActivity(streak: Streak, today: LocalDate): Streak {
        val last = streak.lastDay?.let(LocalDate::parse)
        val current = when {
            last == null -> 1
            last == today -> streak.current
            last.plusDays(1) == today -> streak.current + 1
            last.isAfter(today) -> streak.current
            else -> 1
        }
        return Streak(current = current, best = maxOf(streak.best, current), lastDay = maxOf(today, last ?: today).toString())
    }

    /** The streak to display today: it lapses if yesterday was missed. */
    fun visible(streak: Streak, today: LocalDate): Int {
        val last = streak.lastDay?.let(LocalDate::parse) ?: return 0
        return if (last == today || last.plusDays(1) == today) streak.current else 0
    }
}
