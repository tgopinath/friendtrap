package com.gopinath.friendtrap.designsystem.components

import com.baniantree.lang.Text
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gopinath.friendtrap.designsystem.theme.Ft

@Composable
fun EmptyState(emoji: String, title: String, message: String, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val bob by rememberInfiniteTransition(label = "bob").animateFloat(0f, -8f, infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")
        Box(Modifier.size(96.dp).offset(y = bob.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(emoji, style = MaterialTheme.typography.displaySmall)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            PrimaryButton(actionText, onAction)
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) =
    EmptyState("😵", "Something went wrong", message, modifier, "Try again", onRetry)

/** Shimmering placeholder block. */
@Composable
fun LoadingSkeleton(modifier: Modifier = Modifier, height: Dp = 80.dp, corner: Dp = 20.dp) {
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(-400f, 1200f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "x")
    val base = MaterialTheme.colorScheme.surfaceVariant
    val shine = MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(corner))
        .background(Brush.linearGradient(listOf(base, shine, base), start = androidx.compose.ui.geometry.Offset(x, 0f), end = androidx.compose.ui.geometry.Offset(x + 400f, 0f))))
}

@Composable
fun SkeletonList(count: Int = 4, modifier: Modifier = Modifier) {
    Column(modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LoadingSkeleton(height = 160.dp, corner = 28.dp)
        repeat(count) { LoadingSkeleton() }
    }
}

@Composable
fun ConfirmationDialog(
    title: String, message: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    dismissText: String = "Cancel", destructive: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss, shape = RoundedCornerShape(28.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissText) } },
    )
}

@Composable
fun FtSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data ->
        Snackbar(data, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface, actionColor = MaterialTheme.colorScheme.tertiary)
    }
}

/** Branded strip with a quiz link, used in share sheets and result cards. */
@Composable
fun ShareCard(title: String, subtitle: String, link: String, modifier: Modifier = Modifier, brush: Brush = Ft.colors.heroGradient, score: Int? = null) {
    GradientCard(brush, modifier.fillMaxWidth()) {
        Text("FriendTrap", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f))
        Spacer(Modifier.height(10.dp))
        if (score != null) { ScoreRing(score, size = 120.dp, stroke = 12.dp, light = true, modifier = Modifier.align(Alignment.CenterHorizontally)); Spacer(Modifier.height(10.dp)) }
        Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
        Spacer(Modifier.height(14.dp))
        Text(link, style = MaterialTheme.typography.labelMedium, color = Color.White,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 8.dp))
    }
}
