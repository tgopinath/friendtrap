package com.gopinath.friendtrap.domain.rules

import java.net.URLEncoder

object ShareLinks {
    fun quizUrl(host: String, slug: String, accessKey: String? = null, ref: String? = null, vs: String? = null): String {
        val params = buildList {
            accessKey?.takeIf { it.isNotBlank() }?.let { add("k=" + enc(it)) }
            ref?.takeIf { it.isNotBlank() }?.let { add("ref=" + enc(it)) }
            vs?.takeIf { it.isNotBlank() }?.let { add("vs=" + enc(it)) }
        }
        return "https://$host/q/$slug" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
    }

    fun inviteMessage(url: String) =
        "Think you know me? 😏\nI created a FriendTrap quiz about myself.\nLet's see how well you know me!\nTake the challenge:\n$url"

    fun resultMessage(score: Int, ownerName: String, url: String): String {
        val line = if (score == 100) "Apparently, I'm $ownerName's Ultimate BFF! 😂" else "I scored $score% on $ownerName's FriendTrap!"
        return "$line\nThink you can beat me? $url"
    }

    /** Parses https://host/q/<slug>?k=..&vs=..&ref=.. into its parts, or null if it isn't a quiz link. */
    fun parse(url: String): QuizLink? {
        val match = Regex("^https?://[^/]+/q/([a-z0-9]{4,32})/?(?:\\?(.*))?$").find(url.trim()) ?: return null
        val slug = match.groupValues[1]
        val query = match.groupValues.getOrNull(2).orEmpty().split("&").filter { "=" in it }
            .associate { it.substringBefore("=") to java.net.URLDecoder.decode(it.substringAfter("="), "UTF-8") }
        return QuizLink(slug, query["k"], query["ref"], query["vs"])
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

data class QuizLink(val slug: String, val key: String?, val ref: String?, val vs: String?)
