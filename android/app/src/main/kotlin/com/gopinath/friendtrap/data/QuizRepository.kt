package com.gopinath.friendtrap.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.gopinath.friendtrap.domain.model.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PublishOutcome(val quizId: String, val slug: String, val url: String, val accessKey: String?)
data class LoadedQuiz(val quiz: PublishedQuiz, val alreadyAttemptedId: String?, val accessKey: String? = null)
data class QuizPage(val items: List<PublishedQuiz>, val cursor: DocumentSnapshot?, val endReached: Boolean)

@Singleton
class QuizRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions,
    private val analytics: Analytics,
) {
    private val drafts get() = db.collection("drafts")
    private val quizzes get() = db.collection("quizzes")

    // ---------- Drafts (owner-only, offline-capable) ----------

    fun newDraftId(): String = drafts.document().id

    fun myDrafts(uid: String): Flow<List<QuizDraft>> = callbackFlow {
        val reg = drafts.whereEqualTo("ownerId", uid).addSnapshotListener { snap, _ ->
            trySend(snap?.documents?.map(M::draft)?.sortedByDescending { it.updatedAtMillis } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun draft(id: String): Flow<QuizDraft?> = callbackFlow {
        val reg = drafts.document(id).addSnapshotListener { snap, _ -> trySend(snap?.takeIf { it.exists() }?.let(M::draft)) }
        awaitClose { reg.remove() }
    }

    suspend fun getDraft(id: String): QuizDraft? = runCatching { drafts.document(id).get().await().takeIf { it.exists() }?.let(M::draft) }.getOrNull()

    suspend fun draftForQuiz(uid: String, quizId: String): QuizDraft? = runCatching {
        drafts.whereEqualTo("ownerId", uid).whereEqualTo("publishedQuizId", quizId).limit(1).get().await().documents.firstOrNull()?.let(M::draft)
    }.getOrNull()

    /** Writes are queued locally when offline and synced later, so this never blocks on the network. */
    fun saveDraft(d: QuizDraft) {
        drafts.document(d.id).set(M.draftMap(d) + ("updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    suspend fun deleteDraft(id: String): Result<Unit> = appCall { drafts.document(id).delete().await(); Unit }

    fun draftFromTemplate(uid: String, t: QuizTemplate): QuizDraft = QuizDraft(
        id = newDraftId(), ownerId = uid, title = t.title, description = t.description, category = t.category, templateId = t.id,
        theme = QuizTheme.GRAPE,
        questions = t.questions.map { q ->
            val qid = UUID.randomUUID().toString().take(8)
            DraftQuestion(qid, q.text, q.options.mapIndexed { i, o -> AnswerOption("$qid-$i", o) }, correctOptionId = null, category = q.category)
        },
    )

    fun copyOf(uid: String, d: QuizDraft): QuizDraft = d.copy(
        id = newDraftId(), ownerId = uid, title = (d.title + " (copy)").take(60), publishedQuizId = null,
        questions = d.questions.map { q ->
            val qid = UUID.randomUUID().toString().take(8)
            val map = q.options.mapIndexed { i, o -> o.id to "$qid-$i" }.toMap()
            q.copy(id = qid, options = q.options.mapIndexed { i, o -> AnswerOption("$qid-$i", o.text) }, correctOptionId = q.correctOptionId?.let(map::get))
        },
    )

    // ---------- Published quizzes ----------

    suspend fun publish(draft: QuizDraft): Result<PublishOutcome> = appCall {
        // Make sure the server sees the latest draft before it validates it.
        drafts.document(draft.id).set(M.draftMap(draft) + ("updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        val r = M.map(functions.getHttpsCallable("publishQuiz").call(mapOf("draftId" to draft.id)).await().getData())
        analytics.quizPublished(draft.questions.size)
        PublishOutcome(M.str(r["quizId"]) ?: "", M.str(r["slug"]) ?: "", M.str(r["url"]) ?: "", M.str(r["accessKey"]))
    }

    fun myQuizzes(uid: String): Flow<List<PublishedQuiz>> = callbackFlow {
        val reg = quizzes.whereEqualTo("ownerId", uid).orderBy("createdAt", Query.Direction.DESCENDING).addSnapshotListener { snap, _ ->
            trySend(snap?.documents?.map(M::quiz)?.filter { it.status != QuizStatus.REMOVED } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    fun quiz(id: String): Flow<PublishedQuiz?> = callbackFlow {
        val reg = quizzes.document(id).addSnapshotListener { snap, _ -> trySend(snap?.takeIf { it.exists() }?.let(M::quiz)) }
        awaitClose { reg.remove() }
    }

    /** Server read: works for private quizzes with a key, and never includes correct answers. */
    suspend fun loadForPlay(slug: String?, quizId: String?, key: String?): Result<LoadedQuiz> = appCall {
        val req = buildMap<String, Any> { slug?.let { put("slug", it) }; quizId?.let { put("quizId", it) }; key?.let { put("key", it) } }
        val r = M.map(functions.getHttpsCallable("getQuiz").call(req).await().getData())
        val q = M.map(r["quiz"])
        LoadedQuiz(M.quiz(M.str(q["quizId"]) ?: quizId ?: "", q), M.str(r["alreadyAttemptedId"]), M.str(r["accessKey"]))
    }

    /** The link to share for one of my quizzes (private quizzes need the access key from the server). */
    suspend fun shareUrl(q: PublishedQuiz, host: String, ref: String?): String {
        val key = if (q.visibility == Visibility.PRIVATE) loadForPlay(null, q.id, null).getOrNull()?.accessKey else null
        return com.gopinath.friendtrap.domain.rules.ShareLinks.quizUrl(host, q.slug, accessKey = key, ref = ref)
    }

    suspend fun setActive(quizId: String, active: Boolean): Result<Unit> = appCall {
        functions.getHttpsCallable("setQuizStatus").call(mapOf("quizId" to quizId, "active" to active)).await(); Unit
    }

    suspend fun delete(quizId: String): Result<Unit> = appCall {
        functions.getHttpsCallable("deleteQuiz").call(mapOf("quizId" to quizId)).await(); Unit
    }

    suspend fun recordShare(quizId: String, channel: String) {
        analytics.quizShared(channel)
        runCatching { functions.getHttpsCallable("recordShare").call(mapOf("quizId" to quizId, "channel" to channel)).await() }
    }

    suspend fun report(targetType: String, targetId: String, reason: String, details: String): Result<Unit> = appCall {
        functions.getHttpsCallable("reportContent").call(mapOf("targetType" to targetType, "targetId" to targetId, "reason" to reason, "details" to details)).await(); Unit
    }

    // ---------- Explore ----------

    suspend fun explore(category: QuizCategory?, search: String?, cursor: DocumentSnapshot?, pageSize: Long = 20): Result<QuizPage> = appCall {
        var q: Query = quizzes.whereEqualTo("visibility", "public").whereEqualTo("status", "published")
        val term = search?.trim()?.lowercase()?.split(" ")?.firstOrNull { it.length >= 2 }
        if (term != null) q = q.whereArrayContains("searchKeywords", term)
        if (category != null) q = q.whereEqualTo("category", category.key)
        q = q.orderBy("trendingScore", Query.Direction.DESCENDING).limit(pageSize)
        if (cursor != null) q = q.startAfter(cursor)
        val snap = q.get().await()
        QuizPage(snap.documents.map(M::quiz), snap.documents.lastOrNull(), snap.size() < pageSize)
    }

    suspend fun quizOfTheWeek(): PublishedQuiz? = runCatching {
        quizzes.whereEqualTo("visibility", "public").whereEqualTo("status", "published").whereEqualTo("featured", true)
            .orderBy("trendingScore", Query.Direction.DESCENDING).limit(1).get().await().documents.firstOrNull()?.let(M::quiz)
    }.getOrNull()
}
