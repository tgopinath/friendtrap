package com.gopinath.friendtrap.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.gopinath.friendtrap.domain.model.*
import java.util.Date

/** Lenient readers for Firestore documents and callable responses (which arrive as Map<String, Any?>). */
@Suppress("UNCHECKED_CAST")
internal object M {
    fun map(v: Any?): Map<String, Any?> = (v as? Map<String, Any?>) ?: emptyMap()
    fun list(v: Any?): List<Any?> = (v as? List<Any?>) ?: emptyList()
    fun str(v: Any?): String? = (v as? String)?.takeIf { it.isNotEmpty() }
    fun int(v: Any?): Int = (v as? Number)?.toInt() ?: 0
    fun dbl(v: Any?): Double = (v as? Number)?.toDouble() ?: 0.0
    fun bool(v: Any?, default: Boolean = false): Boolean = (v as? Boolean) ?: default

    fun millis(v: Any?): Long = when (v) {
        is Timestamp -> v.toDate().time
        is Date -> v.time
        is Number -> v.toLong()
        is String -> runCatching { java.time.Instant.parse(v).toEpochMilli() }.getOrDefault(0L)
        is Map<*, *> -> ((v["_seconds"] ?: v["seconds"]) as? Number)?.toLong()?.times(1000) ?: 0L
        else -> 0L
    }

    fun options(v: Any?) = list(v).map { o -> map(o).let { AnswerOption(str(it["id"]) ?: "", str(it["text"]) ?: "") } }

    fun settings(v: Any?) = map(v).let {
        QuizSettings(
            allowAnonymous = bool(it["allowAnonymous"], true),
            participantDetails = ParticipantDetailsTiming.from(str(it["participantDetails"])),
            allowAnswerReview = bool(it["allowAnswerReview"]),
            showLeaderboard = bool(it["showLeaderboard"], true),
        )
    }

    fun settingsMap(s: QuizSettings) = mapOf(
        "allowAnonymous" to s.allowAnonymous, "participantDetails" to s.participantDetails.key,
        "allowAnswerReview" to s.allowAnswerReview, "showLeaderboard" to s.showLeaderboard,
    )

    fun stats(v: Any?) = map(v).let {
        QuizStats(int(it["totalAttempts"]), int(it["starts"]), int(it["linkClicks"]), int(it["shares"]), dbl(it["averageScore"]),
            int(it["highestScore"]), int(it["lowestScore"]), int(it["perfectScores"]))
    }

    fun quiz(id: String, d: Map<String, Any?>): PublishedQuiz {
        val owner = map(d["owner"])
        val questions = list(d["questions"]).map { q ->
            map(q).let { PlayQuestion(str(it["id"]) ?: "", str(it["text"]) ?: "", options(it["options"]), str(it["category"]) ?: "personal", str(it["imageUrl"])) }
        }
        return PublishedQuiz(
            id = str(d["quizId"]) ?: id, ownerId = str(d["ownerId"]) ?: "",
            owner = OwnerSnapshot(str(owner["displayName"]) ?: "A friend", str(owner["username"]) ?: "", str(owner["photoUrl"])),
            slug = str(d["slug"]) ?: "", title = str(d["title"]) ?: "", description = str(d["description"]) ?: "",
            coverImage = str(d["coverImage"]), theme = QuizTheme.from(str(d["theme"])), category = QuizCategory.from(str(d["category"])),
            visibility = Visibility.from(str(d["visibility"])), status = QuizStatus.from(str(d["status"])), settings = settings(d["settings"]),
            questions = questions, questionCount = int(d["questionCount"]).takeIf { it > 0 } ?: questions.size,
            stats = stats(d["stats"]), createdAtMillis = millis(d["createdAt"]), featured = bool(d["featured"]),
        )
    }

    fun quiz(doc: DocumentSnapshot) = quiz(doc.id, doc.data ?: emptyMap())

    fun draft(doc: DocumentSnapshot): QuizDraft {
        val d = doc.data ?: emptyMap()
        return QuizDraft(
            id = doc.id, ownerId = str(d["ownerId"]) ?: "", title = str(d["title"]) ?: "", description = str(d["description"]) ?: "",
            coverImage = str(d["coverImage"]), theme = QuizTheme.from(str(d["theme"])), category = QuizCategory.from(str(d["category"])),
            visibility = Visibility.from(str(d["visibility"])), settings = settings(d["settings"]),
            questions = list(d["questions"]).map { q ->
                map(q).let { DraftQuestion(str(it["id"]) ?: "", str(it["text"]) ?: "", options(it["options"]), str(it["correctOptionId"]), str(it["category"]) ?: "personal", str(it["imageUrl"])) }
            },
            templateId = str(d["templateId"]), publishedQuizId = str(d["publishedQuizId"]), updatedAtMillis = millis(d["updatedAt"]),
        )
    }

    fun draftMap(d: QuizDraft) = mapOf(
        "ownerId" to d.ownerId, "title" to d.title, "description" to d.description, "coverImage" to d.coverImage,
        "theme" to d.theme.key, "category" to d.category.key, "visibility" to d.visibility.key, "settings" to settingsMap(d.settings),
        "templateId" to d.templateId, "publishedQuizId" to d.publishedQuizId,
        "questions" to d.questions.map { q ->
            mapOf("id" to q.id, "text" to q.text, "category" to q.category, "imageUrl" to q.imageUrl, "correctOptionId" to q.correctOptionId,
                "options" to q.options.map { mapOf("id" to it.id, "text" to it.text) })
        },
    )

    fun user(doc: DocumentSnapshot): UserProfile? {
        val d = doc.data ?: return null
        val s = map(d["stats"]); val st = map(d["streak"])
        return UserProfile(
            uid = doc.id, username = str(d["username"]) ?: "", displayName = str(d["displayName"]) ?: "", photoUrl = str(d["photoUrl"]),
            bio = str(d["bio"]) ?: "", createdAtMillis = millis(d["createdAt"]), plan = Plan.from(str(d["plan"])),
            stats = UserStats(int(s["quizzesCreated"]), int(s["activeQuizzes"]), int(s["totalParticipants"]), int(s["attemptsMade"]), int(s["perfectScores"])),
            streak = Streak(int(st["current"]), int(st["best"]), str(st["lastDay"])), isActive = bool(d["isActive"], true),
        )
    }

    fun attempt(doc: DocumentSnapshot): Attempt {
        val d = doc.data ?: emptyMap()
        return Attempt(
            id = doc.id, quizId = str(d["quizId"]) ?: "", participantId = str(d["participantId"]) ?: "",
            participantName = str(d["participantName"]) ?: "Friend", participantPhoto = str(d["participantPhoto"]),
            isAnonymous = bool(d["isAnonymous"]), hiddenByOwner = bool(d["hiddenByOwner"]),
            correctAnswers = int(d["correctAnswers"]), totalQuestions = int(d["totalQuestions"]), score = int(d["score"]),
            durationSec = int(d["durationSec"]), completedAtMillis = millis(d["completedAt"]),
        )
    }

    fun summary(v: Any?) = map(v).let {
        AttemptSummary(str(it["attemptId"]) ?: "", str(it["participantName"]) ?: "Friend", str(it["participantPhoto"]), bool(it["isAnonymous"]),
            int(it["score"]), int(it["correctAnswers"]), int(it["totalQuestions"]))
    }

    fun compare(v: Any?): CompareResult? {
        val m = map(v); if (m.isEmpty()) return null
        return CompareResult(summary(m["a"]), summary(m["b"]), int(m["difference"]), str(m["winner"]) ?: "tie")
    }

    fun result(v: Any?): AttemptResult {
        val m = map(v)
        val score = int(m["score"])
        return AttemptResult(
            attemptId = str(m["attemptId"]) ?: "", quizId = str(m["quizId"]) ?: "", correctAnswers = int(m["correctAnswers"]),
            totalQuestions = int(m["totalQuestions"]), score = score, category = ScoreCategory.from(str(m["category"]), score),
            review = (m["review"] as? List<*>)?.map { r -> map(r).let { ReviewItem(str(it["questionId"]) ?: "", str(it["selectedOptionId"]), str(it["correctOptionId"]) ?: "", bool(it["isCorrect"])) } },
            quizTitle = str(m["quizTitle"]) ?: "", ownerName = str(m["ownerName"]) ?: "your friend", vs = compare(m["vs"]),
        )
    }

    fun leaderboard(doc: DocumentSnapshot): LeaderboardEntry {
        val d = doc.data ?: emptyMap()
        return LeaderboardEntry(str(d["uid"]) ?: doc.id, str(d["displayName"]) ?: "Friend", str(d["username"]), str(d["photoUrl"]),
            int(d["points"]), int(d["quizzesPlayed"]), int(d["bestScore"]), int(d["perfectCount"]), millis(d["updatedAt"]))
    }

    fun notification(doc: DocumentSnapshot): NotificationItem {
        val d = doc.data ?: emptyMap()
        return NotificationItem(doc.id, str(d["type"]) ?: "", str(d["title"]) ?: "", str(d["message"]) ?: "", str(d["quizId"]), str(d["attemptId"]),
            bool(d["read"]), millis(d["createdAt"]))
    }
}

/** Public access to the timestamp reader for screens that read raw documents. */
object MPublic { fun millis(v: Any?): Long = M.millis(v) }
