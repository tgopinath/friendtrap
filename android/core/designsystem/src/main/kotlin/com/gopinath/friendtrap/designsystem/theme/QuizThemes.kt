package com.gopinath.friendtrap.designsystem.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Gradient for each quiz theme key (matches domain QuizTheme keys) and template hex gradients. */
object QuizThemeBrushes {
    fun colors(key: String): List<Color> = when (key) {
        "sunset" -> listOf(Color(0xFFFF8A5C), Color(0xFFFF5C93))
        "mint" -> listOf(Color(0xFF22C58B), Color(0xFF3AA7E8))
        "midnight" -> listOf(Color(0xFF211B35), Color(0xFF5B3FD9))
        "candy" -> listOf(Color(0xFFFFA6C9), Color(0xFFA18AFF))
        "gold" -> listOf(Color(0xFFFFC857), Color(0xFFFF8A5C))
        else -> listOf(Color(0xFF7657F6), Color(0xFFFF5C93))
    }
    fun brush(key: String) = Brush.linearGradient(colors(key))
    fun fromHex(hex: List<String>): Brush = Brush.linearGradient(
        hex.mapNotNull { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
            .ifEmpty { colors("grape") }.let { if (it.size == 1) it + it else it }
    )
}
