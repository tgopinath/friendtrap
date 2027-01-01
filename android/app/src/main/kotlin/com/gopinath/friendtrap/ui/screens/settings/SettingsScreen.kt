package com.gopinath.friendtrap.ui.screens.settings

import com.baniantree.lang.asTyped
import com.baniantree.lang.LanguageRow
import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import com.baniantree.lang.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.ConfirmationDialog
import com.gopinath.friendtrap.designsystem.components.FtCard
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.model.NotificationSettings
import com.gopinath.friendtrap.domain.model.PrivacySettings
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.common.Sharing
import com.gopinath.friendtrap.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(private val sessions: SessionRepository, private val users: UserRepository, private val auth: AuthRepository) : ViewModel() {
    val session = sessions.session
    private val uid = sessions.session.map { it.uid }.distinctUntilChanged()
    val settings = uid.flatMapLatest { if (it == null) flowOf(UserSettings()) else users.settings(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())
    val blocked = uid.flatMapLatest { if (it == null) flowOf(emptyList()) else users.blocked(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val message = MutableStateFlow<String?>(null)
    val deleting = MutableStateFlow(false)

    fun privacy(p: PrivacySettings) = viewModelScope.launch { sessions.session.value.uid?.let { users.savePrivacy(it, p).onFailure { t -> message.value = t.message } } }
    fun notifications(n: NotificationSettings) = viewModelScope.launch { sessions.session.value.uid?.let { users.saveNotifications(it, n).onFailure { t -> message.value = t.message } } }
    fun unblock(target: String) = viewModelScope.launch { sessions.session.value.uid?.let { users.unblock(it, target) } }
    fun logout(then: () -> Unit) { auth.signOut(); then() }
    fun deleteAccount(then: () -> Unit) = viewModelScope.launch {
        deleting.value = true
        users.deleteAccount().fold({ deleting.value = false; then() }, { t -> deleting.value = false; message.value = t.message })
    }
}

@Composable
fun SettingsScreen(n: Navigator, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsState()
    val session by vm.session.collectAsState()
    val blocked by vm.blocked.collectAsState()
    val deleting by vm.deleting.collectAsState()
    val msg by vm.message.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    LaunchedEffect(msg) { msg?.let { snackbar.showSnackbar(tr(it)); vm.message.value = null } }
    val registered = session.isRegistered

    FtScreen("Settings", onBack = n::back, snackbar = snackbar) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (registered) {
                item {
                    Group("Account") {
                        Row2(Icons.Rounded.Person, "Edit profile") { n.to(EditProfile) }
                        Row2(Icons.Rounded.WorkspacePremium, if (session.isPremium) "Premium: active" else "Go Premium") { n.to(Premium) }
                        session.user?.email?.let { Text("Signed in as $it", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) }
                    }
                }
                item {
                    Group("Privacy") {
                        Toggle("Hide me from public leaderboards", s.privacy.hideFromLeaderboards) { vm.privacy(s.privacy.copy(hideFromLeaderboards = it)) }
                        Toggle("Show my profile on my quizzes", s.privacy.showProfileOnQuizzes) { vm.privacy(s.privacy.copy(showProfileOnQuizzes = it)) }
                    }
                }
                item {
                    Group("Notifications") {
                        val ns = s.notifications
                        Toggle("Someone completed my quiz", ns.quizCompleted) { vm.notifications(ns.copy(quizCompleted = it)) }
                        Toggle("Someone scored 100%", ns.perfectScore) { vm.notifications(ns.copy(perfectScore = it)) }
                        Toggle("Participant milestones", ns.milestones) { vm.notifications(ns.copy(milestones = it)) }
                        Toggle("New achievements", ns.achievements) { vm.notifications(ns.copy(achievements = it)) }
                        Toggle("Weekly leaderboard update", ns.weeklyLeaderboard) { vm.notifications(ns.copy(weeklyLeaderboard = it)) }
                    }
                }
                item {
                    Group("Blocked users") {
                        if (blocked.isEmpty()) Text("Nobody blocked. You can block someone from your quiz results.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted, modifier = Modifier.padding(12.dp))
                        blocked.forEach { b ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(asTyped(b.displayName), Modifier.weight(1f)); TextButton(onClick = { vm.unblock(b.uid) }) { Text("Unblock") }
                            }
                        }
                    }
                }
            }
            item {
                Group("Help") {
                    LanguageRow(Modifier.padding(horizontal = 16.dp))
                    Row2(Icons.Rounded.HelpOutline, "Help and support") { Sharing.email(context, BuildConfig.SUPPORT_EMAIL, "FriendTrap help") }
                    Row2(Icons.Rounded.Description, "Terms and conditions") { Sharing.openUrl(context, "https://${BuildConfig.LINK_HOST}/terms") }
                    Row2(Icons.Rounded.PrivacyTip, "Privacy policy") { Sharing.openUrl(context, "https://${BuildConfig.LINK_HOST}/privacy") }
                    Text("FriendTrap ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = Ft.colors.muted, modifier = Modifier.padding(12.dp))
                }
            }
            item {
                Group("") {
                    if (session.user != null) Row2(Icons.Rounded.Logout, "Log out") { confirmLogout = true }
                    else Row2(Icons.Rounded.Login, "Sign in") { n.to(Auth()) }
                    if (registered) Row2(Icons.Rounded.DeleteForever, if (deleting) "Deleting…" else "Delete account", destructive = true) { if (!deleting) confirmDelete = true }
                }
            }
        }
    }
    if (confirmLogout) ConfirmationDialog("Log out?", "Your quizzes stay safe in your account.", "Log out",
        onConfirm = { confirmLogout = false; vm.logout { n.replaceAll(Auth()) } }, onDismiss = { confirmLogout = false })
    if (confirmDelete) ConfirmationDialog("Delete your account?",
        "This permanently deletes your profile, quizzes, results, achievements and notifications. It can't be undone.", "Delete forever",
        onConfirm = { confirmDelete = false; vm.deleteAccount { n.replaceAll(Auth()) } }, onDismiss = { confirmDelete = false }, destructive = true)
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        FtCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp), content = content)
    }
}

@Composable
private fun Row2(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
        leadingContent = { Icon(icon, null, tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) },
        modifier = Modifier.heightIn(min = 52.dp).clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
}


@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge); Switch(checked, onChange)
    }
}
