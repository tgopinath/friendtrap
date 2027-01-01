package com.gopinath.friendtrap.ui.common

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.gopinath.friendtrap.designsystem.components.FtSnackbarHost
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FtScreen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = actions,
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { if (snackbar != null) FtSnackbarHost(snackbar) },
        bottomBar = bottomBar,
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

object Format {
    fun date(millis: Long): String = if (millis <= 0) "" else SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(millis))
    fun relative(millis: Long, now: Long = System.currentTimeMillis()): String {
        if (millis <= 0) return ""
        val s = (now - millis) / 1000
        return when {
            s < 60 -> "just now"; s < 3600 -> "${s / 60}m ago"; s < 86_400 -> "${s / 3600}h ago"
            s < 7 * 86_400 -> "${s / 86_400}d ago"; else -> date(millis)
        }
    }
    fun duration(sec: Int) = if (sec < 60) "${sec}s" else "${sec / 60}m ${sec % 60}s"
    fun count(n: Int) = when { n >= 1_000_000 -> "%.1fM".format(n / 1e6); n >= 1000 -> "%.1fk".format(n / 1e3); else -> n.toString() }
}
