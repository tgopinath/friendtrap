package com.gopinath.friendtrap.ui.screens.auth

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.AuthRepository
import com.gopinath.friendtrap.data.UserRepository
import com.gopinath.friendtrap.designsystem.components.PrimaryButton
import com.gopinath.friendtrap.designsystem.components.ProfileAvatar
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.domain.rules.UsernameRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import javax.inject.Inject

data class ProfileSetupUi(
    val name: String = "", val username: String = "", val bio: String = "", val photoUrl: String? = null, val dob: String? = null,
    val terms: Boolean = false, val usernameStatus: String? = null, val usernameOk: Boolean = false, val checking: Boolean = false,
    val uploading: Boolean = false, val saving: Boolean = false, val error: String? = null, val done: Boolean = false,
)

@HiltViewModel
class ProfileSetupViewModel @Inject constructor(private val users: UserRepository, auth: AuthRepository) : ViewModel() {
    val ui = MutableStateFlow(ProfileSetupUi(name = auth.currentUser?.displayName.orEmpty(), photoUrl = auth.currentUser?.photoUrl))
    private var check: Job? = null

    init { auth.currentUser?.displayName?.let { suggestUsername(it) } }

    private fun suggestUsername(name: String) {
        val base = name.lowercase().replace(Regex("[^a-z0-9]"), "").take(14)
        if (base.length >= 3) username(base)
    }

    fun name(v: String) = ui.update { it.copy(name = v.take(40)) }
    fun bio(v: String) = ui.update { it.copy(bio = v.take(120)) }
    fun terms(v: Boolean) = ui.update { it.copy(terms = v) }
    fun dob(millis: Long?) = ui.update { it.copy(dob = millis?.let { m -> Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate().toString() }) }

    fun username(v: String) {
        val u = UsernameRules.normalize(v).take(20)
        ui.update { it.copy(username = u, usernameOk = false, usernameStatus = null) }
        check?.cancel()
        val problem = UsernameRules.problem(u)
        if (problem != null) { ui.update { it.copy(usernameStatus = if (u.isEmpty()) null else problem) }; return }
        check = viewModelScope.launch {
            delay(450)
            ui.update { it.copy(checking = true) }
            users.checkUsername(u).fold(
                { (ok, reason) -> ui.update { it.copy(checking = false, usernameOk = ok, usernameStatus = if (ok) "@$u is yours!" else reason ?: "That username is taken.") } },
                { t -> ui.update { it.copy(checking = false, usernameStatus = t.message) } },
            )
        }
    }

    fun photo(uri: Uri) = viewModelScope.launch {
        ui.update { it.copy(uploading = true) }
        users.uploadImage(uri, "avatars").fold({ url -> ui.update { it.copy(uploading = false, photoUrl = url) } },
            { t -> ui.update { it.copy(uploading = false, error = t.message) } })
    }

    fun save() {
        val s = ui.value
        val err = when {
            s.name.trim().length < 2 -> "Tell friends your name."
            !s.usernameOk -> "Pick an available username."
            !s.terms -> "Please accept the Terms and Privacy Policy."
            else -> null
        }
        if (err != null) { ui.update { it.copy(error = err) }; return }
        viewModelScope.launch {
            ui.update { it.copy(saving = true, error = null) }
            users.createProfile(s.username, s.name, s.photoUrl, s.bio, s.dob).fold(
                { ui.update { it.copy(saving = false, done = true) } },
                { t -> ui.update { it.copy(saving = false, error = t.message) } },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(onDone: () -> Unit, vm: ProfileSetupViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(ui.done) { if (ui.done) onDone() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::photo) }
    var showDob by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Set up your profile", style = MaterialTheme.typography.headlineLarge)
        Text("This is how friends see you on your quizzes.", style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted)
        Spacer(Modifier.height(24.dp))
        Box(Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            ProfileAvatar(ui.name.ifBlank { "You" }, ui.photoUrl, size = 112.dp, ring = MaterialTheme.colorScheme.primary)
            Box(Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                if (ui.uploading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.CameraAlt, "Choose profile photo", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
        val shape = RoundedCornerShape(16.dp)
        OutlinedTextField(ui.name, vm::name, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = shape)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(ui.username, vm::username, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = shape,
            leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
            trailingIcon = {
                when {
                    ui.checking -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    ui.usernameOk -> Icon(Icons.Rounded.CheckCircle, "Available", tint = Ft.colors.success)
                    ui.usernameStatus != null -> Icon(Icons.Rounded.Error, "Unavailable", tint = MaterialTheme.colorScheme.error)
                }
            },
            supportingText = { ui.usernameStatus?.let { Text(it, color = if (ui.usernameOk) Ft.colors.success else MaterialTheme.colorScheme.error) } })
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(ui.bio, vm::bio, label = { Text("Bio (optional)") }, modifier = Modifier.fillMaxWidth(), shape = shape, minLines = 2)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { showDob = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = shape) {
            Text(ui.dob?.let { "Birthday: $it" } ?: "Add birthday (optional)")
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(ui.terms, vm::terms)
            Text("I accept the Terms and Privacy Policy. FriendTrap never reads your contacts.", style = MaterialTheme.typography.bodySmall)
        }
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Let's go", vm::save, loading = ui.saving, modifier = Modifier.fillMaxWidth())
    }

    if (showDob) {
        val state = rememberDatePickerState()
        DatePickerDialog(onDismissRequest = { showDob = false },
            confirmButton = { TextButton(onClick = { vm.dob(state.selectedDateMillis); showDob = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showDob = false }) { Text("Cancel") } }) { DatePicker(state) }
    }
}
