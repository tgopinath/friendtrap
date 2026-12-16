package com.gopinath.friendtrap.domain.rules

import com.gopinath.friendtrap.domain.model.ScoreCategory
import com.gopinath.friendtrap.domain.model.TemplateQuestion

/**
 * Two players, one phone, no internet. Player one answers questions about themselves, passes the phone, and
 * player two guesses. Then they swap. Nothing leaves the phone and nothing is saved: it's a party game.
 *
 * Scoring and tiers are the same as online quizzes ([ScoreCalculator], [ScoreCategory]).
 */
object PassAndPlay {
    const val MIN_QUESTIONS = 5
    const val MAX_QUESTIONS = 20
    const val DEFAULT_QUESTIONS = 10
    const val MAX_NAME = 20

    enum class Step { SETUP, ANSWER, HANDOFF, GUESS, RESULT }

    data class Round(val subject: String, val guesser: String, val score: Int, val correct: Int, val total: Int) {
        val category get() = ScoreCategory.forScore(score)
    }

    data class State(
        val players: List<String> = listOf("", ""),
        val questions: List<TemplateQuestion> = emptyList(),
        /** 0 = player one is the subject, 1 = player two. */
        val turn: Int = 0,
        val step: Step = Step.SETUP,
        val index: Int = 0,
        val answers: Map<Int, Int> = emptyMap(),
        val guesses: Map<Int, Int> = emptyMap(),
        val rounds: List<Round> = emptyList(),
    ) {
        val subject get() = players[turn]
        val guesser get() = players[1 - turn]
        val question get() = questions.getOrNull(index)
        val isLast get() = index == questions.lastIndex
        /** The pick on the current question for whoever is holding the phone. */
        val picked get() = (if (step == Step.ANSWER) answers else guesses)[index]
        val bothPlayed get() = rounds.size == 2
        /** Who knows the other better, once both rounds are done (null = a draw). */
        val winner: String? get() = if (!bothPlayed || rounds[0].score == rounds[1].score) null else rounds.maxBy { it.score }.guesser
    }

    fun cleanName(raw: String) = raw.trim().replace(Regex("\\s+"), " ").take(MAX_NAME)

    fun canStart(names: List<String>) = names.size == 2 && names.all { cleanName(it).isNotEmpty() } &&
        !cleanName(names[0]).equals(cleanName(names[1]), ignoreCase = true)

    /** Questions from the bundled templates: shuffled, no repeats, only ones with at least two options. */
    fun pickQuestions(bank: List<TemplateQuestion>, count: Int = DEFAULT_QUESTIONS, random: kotlin.random.Random = kotlin.random.Random): List<TemplateQuestion> =
        bank.filter { it.options.size >= 2 }.distinctBy { it.text.lowercase() }.shuffled(random).take(count.coerceIn(MIN_QUESTIONS, MAX_QUESTIONS))

    fun start(names: List<String>, questions: List<TemplateQuestion>): State {
        require(canStart(names)) { "two different names needed" }
        require(questions.size >= MIN_QUESTIONS) { "not enough questions" }
        return State(players = names.map(::cleanName), questions = questions, step = Step.ANSWER)
    }

    fun pick(s: State, option: Int): State {
        val q = s.question ?: return s
        if (option !in q.options.indices) return s
        return when (s.step) {
            Step.ANSWER -> s.copy(answers = s.answers + (s.index to option))
            Step.GUESS -> s.copy(guesses = s.guesses + (s.index to option))
            else -> s
        }
    }

    fun back(s: State) = if (s.index > 0 && (s.step == Step.ANSWER || s.step == Step.GUESS)) s.copy(index = s.index - 1) else s

    fun next(s: State): State {
        if (s.picked == null) return s
        if (!s.isLast) return s.copy(index = s.index + 1)
        return when (s.step) {
            Step.ANSWER -> s.copy(step = Step.HANDOFF, index = 0)
            Step.GUESS -> {
                val correct = s.questions.indices.count { s.answers[it] == s.guesses[it] }
                val score = ScoreCalculator.score(correct, s.questions.size)
                s.copy(step = Step.RESULT, rounds = s.rounds + Round(s.subject, s.guesser, score, correct, s.questions.size))
            }
            else -> s
        }
    }

    fun handedOver(s: State) = if (s.step == Step.HANDOFF) s.copy(step = Step.GUESS, index = 0) else s

    /** After round one: swap roles with fresh questions. */
    fun swap(s: State, questions: List<TemplateQuestion>): State {
        if (s.step != Step.RESULT || s.bothPlayed) return s
        return s.copy(turn = 1 - s.turn, questions = questions, step = Step.ANSWER, index = 0, answers = emptyMap(), guesses = emptyMap())
    }

    /** Same two players, new game. */
    fun rematch(s: State, questions: List<TemplateQuestion>) = State(players = s.players, questions = questions, step = Step.ANSWER)
}
