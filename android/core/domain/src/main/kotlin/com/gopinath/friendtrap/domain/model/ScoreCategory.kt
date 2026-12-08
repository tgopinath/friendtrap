package com.gopinath.friendtrap.domain.model

/** Friendship score bands. Keys match shared/categories.json and the backend. */
enum class ScoreCategory(val key: String, val range: IntRange, val label: String) {
    STRANGER("stranger", 0..20, "Do you even know me? 😂"),
    HANGOUT("hangout", 21..40, "We need to hang out more!"),
    NOT_BAD("notbad", 41..60, "Not bad, friend!"),
    PRETTY_WELL("prettywell", 61..80, "You know me pretty well!"),
    TWIN("twin", 81..99, "Almost my twin!"),
    BFF("bff", 100..100, "My Ultimate BFF! 🏆");

    companion object {
        fun forScore(score: Int): ScoreCategory {
            val s = score.coerceIn(0, 100)
            return entries.first { s in it.range }
        }
        fun from(key: String?, score: Int) = entries.firstOrNull { it.key == key } ?: forScore(score)
    }
}
