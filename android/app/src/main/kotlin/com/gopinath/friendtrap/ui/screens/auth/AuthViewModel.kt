package com.gopinath.friendtrap.ui.screens.auth

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.AuthRepository
import com.gopinath.friendtrap.data.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUi(
    val email: String = "", val password: String = "", val creating: Boolean = true, val acceptedTerms: Boolean = false,
    val loading: Boolean = false, val error: String? = null, val info: String? = null,
    /** Where to go after sign-in: "profile" or "main". */
    val next: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val auth: AuthRepository, private val session: SessionRepository) : ViewModel() {
    val ui = MutableStateFlow(AuthUi())
    val googleConfigured get() = auth.googleConfigured

    fun email(v: String) = ui.update { it.copy(email = v, error = null) }
    fun password(v: String) = ui.update { it.copy(password = v, error = null) }
    fun toggleMode() = ui.update { it.copy(creating = !it.creating, error = null) }
    fun terms(v: Boolean) = ui.update { it.copy(acceptedTerms = v) }

    private fun requireTerms(): Boolean {
        if (ui.value.creating && !ui.value.acceptedTerms) { ui.update { it.copy(error = "Please accept the Terms and Privacy Policy to continue.") }; return false }
        return true
    }

    fun google(activity: Context) {
        if (!requireTerms()) return
        run { auth.signInWithGoogle(activity) }
    }

    /** Signs in someone who used Google here before, without asking again. New people still accept the terms first. */
    fun autoGoogle(activity: Context) = viewModelScope.launch {
        if (!googleConfigured || ui.value.loading) return@launch
        val token = com.baniantree.signin.autoGoogleIdToken(activity, com.gopinath.friendtrap.BuildConfig.GOOGLE_WEB_CLIENT_ID, returningOnly = true)
        if (token != null && !ui.value.loading) run { auth.signInWithGoogleToken(token) }
    }

    fun submitEmail() {
        val s = ui.value
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(s.email.trim()).matches()) { ui.update { it.copy(error = "Enter a valid email address.") }; return }
        if (s.password.length < (if (s.creating) 8 else 1)) { ui.update { it.copy(error = if (s.creating) "Use at least 8 characters." else "Enter your password.") }; return }
        if (!requireTerms()) return
        run { if (s.creating) auth.createEmailAccount(s.email, s.password) else auth.signInWithEmail(s.email, s.password) }
    }

    fun resetPassword() {
        val e = ui.value.email
        if (e.isBlank()) { ui.update { it.copy(error = "Type your email above first.") }; return }
        viewModelScope.launch {
            auth.sendPasswordReset(e).fold({ ui.update { it.copy(info = "Password reset link sent to $e.") } }, { t -> ui.update { it.copy(error = t.message) } })
        }
    }

    fun guest() = viewModelScope.launch {
        ui.update { it.copy(loading = true) }
        runCatching { auth.ensureSignedIn() }.fold({ ui.update { it.copy(loading = false, next = "main") } }, { t -> ui.update { it.copy(loading = false, error = t.message) } })
    }

    private fun run(block: suspend () -> Result<*>) = viewModelScope.launch {
        ui.update { it.copy(loading = true, error = null) }
        block().fold(
            onSuccess = {
                val s = session.session.first { it.user != null && !it.user.isAnonymous && it.loaded }
                ui.update { it.copy(loading = false, next = if (s.profile == null) "profile" else "main") }
            },
            onFailure = { t -> ui.update { it.copy(loading = false, error = t.message ?: "Sign-in failed.") } },
        )
    }
}
