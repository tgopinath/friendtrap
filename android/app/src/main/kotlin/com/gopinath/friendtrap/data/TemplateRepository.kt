package com.gopinath.friendtrap.data

import android.content.Context
import com.gopinath.friendtrap.domain.model.QuizCategory
import com.gopinath.friendtrap.domain.model.QuizTemplate
import com.gopinath.friendtrap.domain.model.TemplateQuestion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable private data class TemplateDto(val id: String, val title: String, val description: String, val emoji: String, val category: String,
    val gradient: List<String>, val questions: List<TemplateQuestionDto>)
@Serializable private data class TemplateQuestionDto(val text: String, val category: String, val options: List<String>)

/** Templates ship in the APK (assets/templates.json, synced from shared/) so creating works offline. */
@Singleton
class TemplateRepository @Inject constructor(@ApplicationContext private val context: Context, private val json: Json) {
    @Volatile private var cache: List<QuizTemplate>? = null

    suspend fun all(): List<QuizTemplate> = cache ?: withContext(Dispatchers.IO) {
        val raw = context.assets.open("templates.json").bufferedReader().use { it.readText() }
        json.decodeFromString<List<TemplateDto>>(raw).map { t ->
            QuizTemplate(t.id, t.title, t.description, t.emoji, QuizCategory.from(t.category), t.gradient,
                t.questions.map { TemplateQuestion(it.text, it.category, it.options) })
        }.also { cache = it }
    }

    suspend fun byId(id: String) = all().firstOrNull { it.id == id }

    /** Question bank across all templates, for "suggest a question". */
    suspend fun questionBank(): List<TemplateQuestion> = all().flatMap { it.questions }.distinctBy { it.text }
}
