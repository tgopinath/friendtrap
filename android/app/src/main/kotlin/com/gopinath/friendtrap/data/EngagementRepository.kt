package com.gopinath.friendtrap.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.gopinath.friendtrap.domain.model.Achievement
import com.gopinath.friendtrap.domain.model.AchievementType
import com.gopinath.friendtrap.domain.model.LeaderboardEntry
import com.gopinath.friendtrap.domain.model.NotificationItem
import com.gopinath.friendtrap.domain.rules.LeaderboardSorter
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.IsoFields
import javax.inject.Inject
import javax.inject.Singleton

enum class LeaderboardPeriod(val label: String) { ALL("All-time"), WEEK("This week"), MONTH("This month"), QUIZ("Quiz") }

data class QuizBoardEntry(val participantId: String, val displayName: String, val photoUrl: String?, val score: Int, val correct: Int, val total: Int, val completedAtMillis: Long)

@Singleton
class EngagementRepository @Inject constructor(private val db: FirebaseFirestore) {

    /** Period keys use India time, matching the backend: all, w2026-49, m2026-12. */
    fun periodKey(p: LeaderboardPeriod, now: ZonedDateTime = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))): String = when (p) {
        LeaderboardPeriod.WEEK -> "w%d-%02d".format(now.get(IsoFields.WEEK_BASED_YEAR), now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        LeaderboardPeriod.MONTH -> "m%d-%02d".format(now.year, now.monthValue)
        else -> "all"
    }

    suspend fun leaderboard(p: LeaderboardPeriod, limit: Long = 50): Result<List<LeaderboardEntry>> = appCall {
        val docs = db.collection("leaderboards").whereEqualTo("period", periodKey(p)).orderBy("points", Query.Direction.DESCENDING).limit(limit).get().await()
        LeaderboardSorter.rank(docs.documents.map(M::leaderboard))
    }

    suspend fun quizLeaderboard(quizId: String, limit: Long = 50): Result<List<QuizBoardEntry>> = appCall {
        db.collection("quizzes").document(quizId).collection("leaderboard").orderBy("score", Query.Direction.DESCENDING).limit(limit).get().await()
            .documents.map { d ->
                QuizBoardEntry(d.id, d.getString("displayName") ?: "Friend", d.getString("photoUrl"), (d.getLong("score") ?: 0).toInt(),
                    (d.getLong("correctAnswers") ?: 0).toInt(), (d.getLong("totalQuestions") ?: 0).toInt(), M.millis(d.get("completedAt")))
            }
    }

    fun achievements(uid: String): Flow<List<Achievement>> = callbackFlow {
        val reg = db.collection("achievements").whereEqualTo("uid", uid).addSnapshotListener { snap, _ ->
            trySend(snap?.documents?.mapNotNull { d -> AchievementType.from(d.getString("type"))?.let { Achievement(it, M.millis(d.get("unlockedAt"))) } } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun notifications(uid: String, limit: Long = 50): Flow<List<NotificationItem>> = callbackFlow {
        val reg = db.collection("notifications").whereEqualTo("userId", uid).orderBy("createdAt", Query.Direction.DESCENDING).limit(limit)
            .addSnapshotListener { snap, _ -> trySend(snap?.documents?.map(M::notification) ?: emptyList()) }
        awaitClose { reg.remove() }
    }

    fun markRead(id: String) { db.collection("notifications").document(id).update("read", true) }

    suspend fun markAllRead(items: List<NotificationItem>) {
        val unread = items.filterNot { it.read }
        if (unread.isEmpty()) return
        runCatching { db.runBatch { b -> unread.forEach { b.update(db.collection("notifications").document(it.id), "read", true) } }.await() }
    }
}
