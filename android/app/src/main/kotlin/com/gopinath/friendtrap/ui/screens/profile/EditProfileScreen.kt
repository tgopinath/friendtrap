package com.gopinath.friendtrap.ui.screens.profile

import com.baniantree.lang.Text
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.SessionRepository
import com.gopinath.friendtrap.data.UserRepository
import com.gopinath.friendtrap.designsystem.components.PrimaryButton
import com.gopinath.friendtrap.designsystem.components.ProfileAvatar
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditProfileUi(val name: String = "", val bio: String = "", val photo: String? = null, val username: String = "", val busy: Boolean = false,
    val error: String? = null, val saved: Boolean = false, val loaded: Boolean = false)

@HiltViewModel
class EditProfileViewModel @Inject constructor(private val sessions: SessionRepository, private val users: UserRepository) : ViewModel() {
    val ui = MutableStateFlow(EditProfileUi())
    init { viewModelScope.launch { sessions.session.first { it.profile != null }.profile!!.let { p -> ui.value = EditProfileUi(p.displayName, p.bio, p.photoUrl, p.username, loaded = true) } } }
    fun name(v: String) = ui.update { it.copy(name = v.take(40)) }
    fun bio(v: String) = ui.update { it.copy(bio = v.take(120)) }
    fun photo(uri: Uri) = viewModelScope.launch {
        ui.update { it.copy(busy = true) }
        users.uploadImage(uri, "avatars").fold({ url -> ui.update { it.copy(busy = false, photo = url) } }, { t -> ui.update { it.copy(busy = false, error = t.message) } })
    }
    fun save() = viewModelScope.launch {
        val s = ui.value; val uid = sessions.session.value.uid ?: return@launch
        if (s.name.trim().length < 2) { ui.update { it.copy(error = "Name is too short.") }; return@launch }
        ui.update { it.copy(busy = true) }
        users.updateProfile(uid, s.name, s.bio, s.photo).fold({ ui.update { it.copy(busy = false, saved = true) } }, { t -> ui.update { it.copy(busy = false, error = t.message) } })
    }
}

@Composable
fun EditProfileScreen(n: Navigator, vm: EditProfileViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    LaunchedEffect(ui.saved) { if (ui.saved) n.back() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::photo) }
    FtScreen("Edit profile", onBack = n::back) { pad ->
        Column(Modifier.padding(pad).padding(20.dp).imePadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileAvatar(ui.name.ifBlank { "You" }, ui.photo, size = 104.dp, ring = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Change photo") }
            OutlinedTextField(ui.name, vm::name, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
            OutlinedTextField(ui.bio, vm::bio, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), minLines = 2)
            Text("Username @${ui.username} can't be changed.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            PrimaryButton("Save", vm::save, Modifier.fillMaxWidth(), loading = ui.busy, enabled = ui.loaded)
        }
    }
}
