package com.gopinath.friendtrap.designsystem.components

import com.baniantree.lang.tr
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.baniantree.lang.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.FtPalette

/** Animated circular friendship score. */
@Composable
fun ScoreRing(score: Int, modifier: Modifier = Modifier, size: Dp = 180.dp, stroke: Dp = 16.dp, animate: Boolean = true, light: Boolean = false) {
    val progress = remember { Animatable(if (animate) 0f else score / 100f) }
    LaunchedEffect(score) { if (animate) progress.animateTo(score / 100f, tween(1400, easing = FastOutSlowInEasing)) }
    val track = if (light) Color.White.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant
    val shown = (progress.value * 100).toInt()
    Box(modifier.size(size).semantics { contentDescription = tr("Friendship score $score percent") }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val arc = Size(this.size.width - s, this.size.height - s)
            drawArc(track, -90f, 360f, false, Offset(s / 2, s / 2), arc, style = Stroke(s, cap = StrokeCap.Round))
            drawArc(Brush.sweepGradient(listOf(FtPalette.Primary, FtPalette.Secondary, FtPalette.Accent, FtPalette.Primary)),
                -90f, 360f * progress.value, false, Offset(s / 2, s / 2), arc, style = Stroke(s, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$shown%", style = MaterialTheme.typography.displayMedium, color = if (light) Color.White else MaterialTheme.colorScheme.onSurface)
            Text("friendship", style = MaterialTheme.typography.labelMedium, color = if (light) Color.White.copy(alpha = 0.8f) else Ft.colors.muted)
        }
    }
}

/** Score summary card: ring + category + correct/incorrect. */
@Composable
fun FriendshipScoreCard(score: Int, categoryLabel: String, correct: Int, total: Int, modifier: Modifier = Modifier) {
    GradientCard(Ft.colors.heroGradient, modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ScoreRing(score, light = true)
            Spacer(Modifier.height(14.dp))
            Text(categoryLabel, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("✅ $correct correct"); Pill("❌ ${total - correct} wrong")
            }
        }
    }
}

@Composable
private fun Pill(text: String) {
    Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 6.dp))
}

@Composable
fun QuizProgressBar(current: Int, total: Int, modifier: Modifier = Modifier) {
    val target = if (total == 0) 0f else current / total.toFloat()
    val anim = remember { Animatable(target) }
    LaunchedEffect(target) { anim.animateTo(target, tween(350)) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text("Question $current of $total", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted, modifier = Modifier.weight(1f))
            Text("${(target * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { anim.value }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.surfaceVariant, drawStopIndicator = {},
        )
    }
}
