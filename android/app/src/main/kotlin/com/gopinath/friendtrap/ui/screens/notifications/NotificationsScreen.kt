package com.gopinath.friendtrap.ui.screens.notifications

import com.baniantree.lang.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.EngagementRepository
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.designsystem.components.EmptyState
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.NotificationItem
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.common.Format
import com.gopinath.friendtrap.ui.navigation.*
import com.gopinath.friendtrap.ui.screens.home.activityEmoji
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotificationsViewModel @Inject constructor(sessions: SessionRepository, private val repo: EngagementRepository) : ViewModel() {
    val items = sessions.session.map { it.uid }.distinctUntilChanged().flatMapLatest { if (it == null) flowOf(emptyList()) else repo.notifications(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun open(n: NotificationItem) = repo.markRead(n.id)
    fun readAll() = viewModelScope.launch { repo.markAllRead(items.value) }
}

@Composable
fun NotificationsScreen(n: Navigator, vm: NotificationsViewModel = hiltViewModel()) {
    val items by vm.items.collectAsState()
    FtScreen("Notifications", onBack = n::back, actions = {
        if (items.any { !it.read }) TextButton(onClick = vm::readAll) { Text("Mark all read") }
        TextButton(onClick = { n.to(Settings) }) { Text("Settings") }
    }) { pad ->
        if (items.isEmpty()) EmptyState("🔔", "All quiet", "You'll hear when friends finish your quiz or you unlock a badge.", Modifier.padding(pad))
        else LazyColumn(Modifier.padding(pad)) {
            items(items, key = { it.id }) { item ->
                ListItem(
                    modifier = Modifier.clickable {
                        vm.open(item)
                        when {
                            item.quizId != null && item.type in setOf("quiz_completed", "perfect_score", "milestone") -> n.to(OwnerResults(item.quizId!!))
                            item.type == "achievement" -> n.to(Achievements)
                            item.type == "weekly" -> n.back()
                        }
                    }.background(if (item.read) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)),
                    leadingContent = { Text(activityEmoji(item.type), style = MaterialTheme.typography.headlineSmall) },
                    headlineContent = { Text(item.title, style = MaterialTheme.typography.titleSmall) },
                    supportingContent = { Text(item.message, style = MaterialTheme.typography.bodySmall) },
                    trailingContent = { Text(Format.relative(item.createdAtMillis), style = MaterialTheme.typography.labelSmall, color = Ft.colors.muted) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider(Modifier.padding(start = 72.dp))
            }
        }
    }
}
