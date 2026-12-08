package com.gopinath.friendtrap.domain

import com.gopinath.friendtrap.domain.model.*

fun question(i: Int, text: String = "Question $i?", options: List<String> = listOf("A$i", "B$i", "C$i", "D$i"), correct: Int? = 0) =
    DraftQuestion(
        id = "q$i", text = text,
        options = options.mapIndexed { j, t -> AnswerOption("q$i-o$j", t) },
        correctOptionId = correct?.let { "q$i-o$it" },
    )

fun draft(count: Int = 5, title: String = "Best Friend Test") =
    QuizDraft(id = "d1", ownerId = "u1", title = title, questions = (1..count).map { question(it) })

fun quiz(
    ownerId: String = "owner",
    visibility: Visibility = Visibility.UNLISTED,
    status: QuizStatus = QuizStatus.PUBLISHED,
) = PublishedQuiz(
    id = "quiz1", ownerId = ownerId, owner = OwnerSnapshot("Gopi", "gopi", null), slug = "abcd2345",
    title = "Best Friend Test", description = "", coverImage = null, theme = QuizTheme.GRAPE,
    category = QuizCategory.BEST_FRIENDS, visibility = visibility, status = status, settings = QuizSettings(),
    questions = (1..5).map { PlayQuestion("q$it", "Q$it", (0..3).map { j -> AnswerOption("q$it-o$j", "O$j") }) },
    questionCount = 5, stats = QuizStats(), createdAtMillis = 0,
)
