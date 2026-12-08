package com.gopinath.friendtrap.domain.rules

object UsernameRules {
    private val pattern = Regex("^[a-z0-9](?:[a-z0-9._]{1,18})[a-z0-9]$")
    private val reserved = setOf("admin", "friendtrap", "support", "help", "root", "moderator", "official", "null", "undefined")

    fun normalize(input: String) = input.trim().removePrefix("@").lowercase()

    /** null when valid, otherwise a user-facing reason. Mirrors the backend. */
    fun problem(input: String): String? {
        val u = normalize(input)
        return when {
            u.length < 3 -> "At least 3 characters."
            u.length > 20 -> "20 characters at most."
            !pattern.matches(u) -> "Use letters, numbers, dots or underscores (not at the start or end)."
            ".." in u || "__" in u -> "No repeated dots or underscores."
            u in reserved -> "That username is reserved."
            else -> null
        }
    }

    fun isValid(input: String) = problem(input) == null
}
