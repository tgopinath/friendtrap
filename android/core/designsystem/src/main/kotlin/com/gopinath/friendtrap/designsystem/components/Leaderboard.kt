package com.gopinath.friendtrap.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.FtPalette

fun medalColor(rank: Int): Color? = when (rank) { 1 -> FtPalette.Gold; 2 -> FtPalette.Silver; 3 -> FtPalette.Bronze; else -> null }

@Composable
fun LeaderboardItem(
    rank: Int, name: String, photoUrl: String?, scoreText: String, modifier: Modifier = Modifier,
    subtitle: String? = null, badge: String? = null, anonymous: Boolean = false, highlight: Boolean = false, onClick: (() -> Unit)? = null,
) {
    FtCard(modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val medal = medalColor(rank)
            Box(Modifier.size(32.dp).clip(CircleShape).background(medal ?: MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Text("$rank", style = MaterialTheme.typography.labelLarge, color = if (medal != null) FtPalette.TextPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            ProfileAvatar(name, photoUrl, size = 44.dp, anonymous = anonymous, ring = if (highlight) MaterialTheme.colorScheme.primary else medal)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, maxLines = 1)
            }
            if (badge != null) Text(badge, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
            Text(scoreText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** Podium for the top three. */
@Composable
fun Podium(top: List<Triple<String, String?, String>>, modifier: Modifier = Modifier) {
    // top: (name, photoUrl, scoreText) in rank order
    val order = listOf(1, 0, 2).filter { it < top.size }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        order.forEach { i ->
            val (name, photo, score) = top[i]
            val rank = i + 1
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (rank == 1) Text("👑", style = MaterialTheme.typography.headlineSmall)
                ProfileAvatar(name, photo, size = if (rank == 1) 72.dp else 58.dp, ring = medalColor(rank))
                Spacer(Modifier.height(6.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(score, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth(0.85f).height(if (rank == 1) 86.dp else if (rank == 2) 64.dp else 48.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(medalColor(rank)!!.copy(alpha = 0.85f)),
                    contentAlignment = Alignment.Center,
                ) { Text("#$rank", style = MaterialTheme.typography.titleLarge, color = FtPalette.TextPrimary) }
            }
        }
    }
}
