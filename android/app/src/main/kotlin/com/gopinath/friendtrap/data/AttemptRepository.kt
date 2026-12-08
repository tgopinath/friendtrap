package com.gopinath.friendtrap.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.FirebaseFunctions
import com.gopinath.friendtrap.domain.model.Attempt
import com.gopinath.friendtrap.domain.model.AttemptResult
import com.gopinath.friendtrap.domain.model.CompareResult
import com.gopinath.friendtrap.domain.model.ParticipantInfo
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class MyAttempt(val id: String, val quizId: String, val quizTitle: String, val ownerName: String, val score: Int, val completedAtMillis: Long)

@Singleton
class AttemptRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions,
    private val analytics: Analytics,
) {
    suspend fun start(quizId: String, key: String?): Result<Unit> = appCall {
        functions.getHttpsCallable("startAttempt").call(buildMap { put("quizId", quizId); key?.let { put("key", it) } }).await()
        analytics.quizStart()
    }

    /** The server scores the answers; the client never sends a score. */
    suspend fun submit(quizId: String, key: String?, answers: Map<String, String>, participant: ParticipantInfo, vsAttemptId: String?, ref: String?): Result<AttemptResult> = appCall {
        val req = buildMap<String, Any> {
            put("quizId", quizId); put("answers", answers)
            put("participant", buildMap {
                put("displayName", participant.displayName.trim()); put("isAnonymous", participant.isAnonymous)
                put("hideFromLeaderboard", participant.hideFromLeaderboard); participant.photoUrl?.let { put("photoUrl", it) }
            })
            key?.let { put("key", it) }; vsAttemptId?.let { put("vsAttemptId", it) }; ref?.let { put("ref", it) }
        }
        M.result(functions.getHttpsCallable("submitAttempt").call(req).await().getData()).also { analytics.quizComplete(it.score) }
    }

    suspend fun result(attemptId: String): Result<AttemptResult> = appCall {
        M.result(functions.getHttpsCallable("getAttemptResult").call(mapOf("attemptId" to attemptId)).await().getData())
    }

    suspend fun compare(a: String, b: String): Result<CompareResult> = appCall {
        M.compare(functions.getHttpsCallable("compareAttempts").call(mapOf("attemptIdA" to a, "attemptIdB" to b)).await().getData())
            ?: throw AppError.NotFound("Those attempts can't be compared.")
    }

    suspend fun moderate(attemptId: String, action: String): Result<Unit> = appCall {
        functions.getHttpsCallable("ownerModerateAttempt").call(mapOf("attemptId" to attemptId, "action" to action)).await(); Unit
    }

    /** Owner view of attempts on a quiz, newest or best first, paged by limit. */
    fun forQuiz(quizId: String, ownerId: String, orderByScore: Boolean, ascending: Boolean, limit: Long): Flow<List<Attempt>> = callbackFlow {
        val field = if (orderByScore) "score" else "completedAt"
        val dir = if (ascending) Query.Direction.ASCENDING else Query.Direction.DESCENDING
        val reg = db.collection("quizAttempts").whereEqualTo("quizId", quizId).whereEqualTo("ownerId", ownerId)
            .orderBy(field, dir).limit(limit).addSnapshotListener { snap, _ -> trySend(snap?.documents?.map(M::attempt) ?: emptyList()) }
        awaitClose { reg.remove() }
    }

    suspend fun attemptDoc(attemptId: String): Map<String, Any?>? = runCatching { db.collection("quizAttempts").document(attemptId).get().await().data }.getOrNull()

    fun mine(uid: String): Flow<List<MyAttempt>> = callbackFlow {
        val reg = db.collection("quizAttempts").whereEqualTo("participantId", uid).orderBy("completedAt", Query.Direction.DESCENDING).limit(50)
            .addSnapshotListener { snap, _ ->
                trySend(snap?.documents?.map { d ->
                    MyAttempt(d.id, d.getString("quizId") ?: "", d.getString("quizTitle") ?: "A friend's quiz", d.getString("ownerName") ?: "",
                        (d.getLong("score") ?: 0).toInt(), M.millis(d.get("completedAt")))
                } ?: emptyList())
            }
        awaitClose { reg.remove() }
    }
}
