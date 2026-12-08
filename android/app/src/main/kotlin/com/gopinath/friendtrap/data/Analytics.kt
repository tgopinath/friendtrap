package com.gopinath.friendtrap.data

import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import javax.inject.Inject
import javax.inject.Singleton

/** Funnel events from docs/ARCHITECTURE.md §5. No personal data in parameters. */
@Singleton
class Analytics @Inject constructor(private val fa: FirebaseAnalytics) {
    private fun log(name: String, vararg params: Pair<String, Any>) = fa.logEvent(name, Bundle().apply {
        params.forEach { (k, v) -> when (v) { is Int -> putInt(k, v); is Long -> putLong(k, v); else -> putString(k, v.toString()) } }
    })
    fun signUp(method: String) = log(FirebaseAnalytics.Event.SIGN_UP, FirebaseAnalytics.Param.METHOD to method)
    fun quizCreated(source: String) = log("quiz_created", "source" to source)
    fun quizPublished(questions: Int) = log("quiz_published", "questions" to questions)
    fun quizShared(channel: String) = log("quiz_shared", "channel" to channel)
    fun linkOpen() = log("link_open")
    fun quizStart() = log("quiz_start")
    fun quizComplete(score: Int) = log("quiz_complete", "score" to score)
    fun participantToCreator() = log("participant_to_creator")
    fun premiumPurchase(product: String) = log("premium_purchase", "product" to product)
    fun screen(name: String) = log(FirebaseAnalytics.Event.SCREEN_VIEW, FirebaseAnalytics.Param.SCREEN_NAME to name)
}
