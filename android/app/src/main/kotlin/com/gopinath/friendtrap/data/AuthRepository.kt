package com.gopinath.friendtrap.data

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.gopinath.friendtrap.BuildConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class AuthUser(val uid: String, val isAnonymous: Boolean, val email: String?, val displayName: String?, val photoUrl: String?)

@Singleton
class AuthRepository @Inject constructor(private val auth: FirebaseAuth, private val analytics: Analytics) {

    val currentUser: AuthUser? get() = auth.currentUser?.toAuthUser()

    val authState: Flow<AuthUser?> = callbackFlow {
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAuthUser()) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    val googleConfigured: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    /** Guests play with an anonymous account so the server can stop duplicate submissions. */
    suspend fun ensureSignedIn(): AuthUser = currentUser ?: auth.signInAnonymously().await().user!!.toAuthUser()

    suspend fun signInWithGoogle(activityContext: Context): Result<AuthUser> = appCall {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
            .setFilterByAuthorizedAccounts(false)
            .build()
        val response = CredentialManager.create(activityContext).getCredential(activityContext, GetCredentialRequest(listOf(option)))
        val cred = response.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw AppError.Invalid("Google sign-in returned no account.")
        withGoogleToken(GoogleIdTokenCredential.createFrom(cred.data).idToken)
    }

    suspend fun signInWithGoogleToken(idToken: String): Result<AuthUser> = appCall { withGoogleToken(idToken) }

    private suspend fun withGoogleToken(idToken: String): AuthUser =
        signInOrLink(GoogleAuthProvider.getCredential(idToken, null)).also { analytics.signUp("google") }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthUser> = appCall {
        auth.signInWithEmailAndPassword(email.trim(), password).await().user!!.toAuthUser()
    }

    suspend fun createEmailAccount(email: String, password: String): Result<AuthUser> = appCall {
        if (password.length < 8) throw AppError.Invalid("Use at least 8 characters for your password.")
        signInOrLink(EmailAuthProvider.getCredential(email.trim(), password)).also { analytics.signUp("email") }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = appCall { auth.sendPasswordResetEmail(email.trim()).await(); Unit }

    /** A guest who played quizzes keeps their attempts by linking the new credential to the anonymous account. */
    private suspend fun signInOrLink(credential: AuthCredential): AuthUser {
        val current = auth.currentUser
        if (current != null && current.isAnonymous) {
            try { return current.linkWithCredential(credential).await().user!!.toAuthUser() }
            catch (_: FirebaseAuthUserCollisionException) { /* account already exists: plain sign-in below */ }
        }
        return auth.signInWithCredential(credential).await().user!!.toAuthUser()
    }

    suspend fun idTokenRefresh() { auth.currentUser?.getIdToken(true)?.await() }

    fun signOut() = auth.signOut()

    private fun FirebaseUser.toAuthUser() = AuthUser(uid, isAnonymous, email, displayName, photoUrl?.toString())
}
