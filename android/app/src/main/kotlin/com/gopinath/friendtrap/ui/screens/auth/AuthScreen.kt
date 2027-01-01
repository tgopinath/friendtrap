package com.gopinath.friendtrap.ui.screens.auth

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.designsystem.components.FtCard
import com.gopinath.friendtrap.designsystem.components.PrimaryButton
import com.gopinath.friendtrap.designsystem.components.SecondaryButton
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.ui.common.Sharing
import com.gopinath.friendtrap.ui.navigation.Main
import com.gopinath.friendtrap.ui.navigation.Navigator
import com.gopinath.friendtrap.ui.navigation.ProfileSetup

@Composable
fun AuthScreen(n: Navigator, reason: String?, vm: AuthViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.autoGoogle(context) }
    LaunchedEffect(ui.next) { when (ui.next) { "profile" -> n.replaceAll(ProfileSetup); "main" -> n.replaceAll(Main) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).imePadding()) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(Ft.colors.heroGradient)
            .statusBarsPadding().padding(28.dp)) {
            Column {
                Text("FriendTrap", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(Modifier.height(18.dp))
                Text(if (ui.creating) "Make your friends prove it." else "Welcome back!", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                Spacer(Modifier.height(6.dp))
                Text(reason ?: "Create your quiz in a minute. Friends can play from a link, no app needed.",
                    style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
            }
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (vm.googleConfigured) {
                SecondaryButton("Continue with Google", onClick = { vm.google(context) }, enabled = !ui.loading, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f)); Text("  or use email  ", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted); HorizontalDivider(Modifier.weight(1f))
                }
            }
            FtCard(Modifier.fillMaxWidth()) {
                OutlinedTextField(ui.email, vm::email, label = { Text("Email") }, leadingIcon = { Icon(Icons.Rounded.Email, null) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(ui.password, vm::password, label = { Text("Password") }, leadingIcon = { Icon(Icons.Rounded.Lock, null) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                    supportingText = { if (ui.creating) Text("At least 8 characters") })
                if (!ui.creating) TextButton(onClick = vm::resetPassword) { Text("Forgot password?") }
                if (ui.creating) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(ui.acceptedTerms, vm::terms)
                    Text("I agree to the ", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { Sharing.openUrl(context, "https://${BuildConfig.LINK_HOST}/terms") }, contentPadding = PaddingValues(0.dp)) { Text("Terms", style = MaterialTheme.typography.bodySmall) }
                    Text(" & ", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { Sharing.openUrl(context, "https://${BuildConfig.LINK_HOST}/privacy") }, contentPadding = PaddingValues(0.dp)) { Text("Privacy", style = MaterialTheme.typography.bodySmall) }
                }
                ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                ui.info?.let { Text(it, color = Ft.colors.success, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(if (ui.creating) "Create account" else "Sign in", vm::submitEmail, loading = ui.loading, modifier = Modifier.fillMaxWidth())
            }
            TextButton(onClick = vm::toggleMode, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (ui.creating) "Already have an account? Sign in" else "New here? Create an account")
            }
            HorizontalDivider()
            Text("Just here to play a friend's quiz? Open their link. You never need an account to play.",
                style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = vm::guest, enabled = !ui.loading, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Look around as a guest") }
            TextButton(onClick = { n.to(com.gopinath.friendtrap.ui.navigation.PassAndPlay) }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("No internet? Play two players on this phone") }
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
