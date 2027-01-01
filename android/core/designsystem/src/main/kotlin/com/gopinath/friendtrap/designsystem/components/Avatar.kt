package com.gopinath.friendtrap.designsystem.components

import com.baniantree.lang.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import com.baniantree.lang.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private val avatarGradients = listOf(
    listOf(Color(0xFF7657F6), Color(0xFFFF5C93)), listOf(Color(0xFFFFC857), Color(0xFFFF8A5C)),
    listOf(Color(0xFF22C58B), Color(0xFF3AA7E8)), listOf(Color(0xFFFF5C93), Color(0xFFFFC857)),
    listOf(Color(0xFF5B3FD9), Color(0xFF22C58B)),
)

/** Photo when available, otherwise initials on a gradient picked from the name. Anonymous shows a mask. */
@Composable
fun ProfileAvatar(name: String, photoUrl: String?, modifier: Modifier = Modifier, size: Dp = 44.dp, anonymous: Boolean = false, ring: Color? = null) {
    val base = modifier.size(size).clip(CircleShape).let { if (ring != null) it.border(3.dp, ring, CircleShape) else it }
    if (!anonymous && !photoUrl.isNullOrBlank()) {
        AsyncImage(model = photoUrl, contentDescription = tr("$name's photo"), contentScale = ContentScale.Crop, modifier = base.background(MaterialTheme.colorScheme.surfaceVariant))
        return
    }
    val colors = avatarGradients[(name.hashCode() and 0x7fffffff) % avatarGradients.size]
    Box(base.background(if (anonymous) Brush.linearGradient(listOf(Color(0xFF4A4562), Color(0xFF211B35))) else Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
        val label = if (anonymous) "🎭" else name.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
        Text(label, color = Color.White, fontSize = (size.value * 0.38f).sp, style = MaterialTheme.typography.titleMedium)
    }
}
