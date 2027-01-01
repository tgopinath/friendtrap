package com.gopinath.friendtrap.designsystem.components

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gopinath.friendtrap.designsystem.theme.Ft

/** Soft-shadow rounded surface used everywhere. */
@Composable
fun FtCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .shadow(10.dp, shape, ambientColor = Ft.colors.cardShadow, spotColor = Ft.colors.cardShadow)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun GradientCard(brush: Brush, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier.clip(shape).background(brush)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(20.dp),
        content = content,
    )
}

/** The question header shown while playing and in previews. */
@Composable
fun QuizQuestionCard(number: Int, total: Int, text: String, modifier: Modifier = Modifier, category: String? = null) {
    GradientCard(Ft.colors.heroGradient, modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Question $number of $total", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            if (category != null) {
                Spacer(Modifier.weight(1f))
                Text(category.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(text, style = MaterialTheme.typography.headlineSmall, color = Color.White)
    }
}

enum class AnswerState { IDLE, SELECTED, CORRECT, WRONG }

/** One of the four options. Single-select semantics for accessibility. */
@Composable
fun AnswerOptionCard(label: String, text: String, state: AnswerState, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val success = Ft.colors.success
    val border by animateColorAsState(when (state) {
        AnswerState.SELECTED -> scheme.primary; AnswerState.CORRECT -> success; AnswerState.WRONG -> scheme.error; else -> scheme.outlineVariant
    }, label = "border")
    val bg by animateColorAsState(when (state) {
        AnswerState.SELECTED -> scheme.primary.copy(alpha = 0.10f); AnswerState.CORRECT -> success.copy(alpha = 0.12f)
        AnswerState.WRONG -> scheme.error.copy(alpha = 0.10f); else -> scheme.surface
    }, label = "bg")
    val scale by animateFloatAsState(if (state == AnswerState.SELECTED) 1.02f else 1f, label = "scale")
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier.fillMaxWidth().scale(scale).heightIn(min = 60.dp).clip(shape).background(bg)
            .border(BorderStroke(if (state == AnswerState.IDLE) 1.dp else 2.dp, border), shape)
            .selectable(selected = state == AnswerState.SELECTED, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(if (state == AnswerState.IDLE) scheme.surfaceVariant else border),
            contentAlignment = Alignment.Center,
        ) {
            if (state == AnswerState.SELECTED || state == AnswerState.CORRECT) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
            else Text(label, style = MaterialTheme.typography.labelLarge, color = if (state == AnswerState.IDLE) scheme.onSurfaceVariant else Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, emoji: String? = null) {
    FtCard(modifier, padding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
        if (emoji != null) Text(emoji, style = MaterialTheme.typography.titleLarge)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, maxLines = 2)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextButton(onClick = onAction) { Text(action, style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
fun FtChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(text, style = MaterialTheme.typography.labelMedium) },
        modifier = modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White),
    )
}
