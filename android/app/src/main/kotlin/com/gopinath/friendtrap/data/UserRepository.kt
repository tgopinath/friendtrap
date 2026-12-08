package com.gopinath.friendtrap.data

import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.gopinath.friendtrap.domain.model.NotificationSettings
import com.gopinath.friendtrap.domain.model.PrivacySettings
import com.gopinath.friendtrap.domain.model.UserProfile
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class UserSettings(
    val email: String? = null,
    val privacy: PrivacySettings = PrivacySettings(),
    val notifications: NotificationSettings = NotificationSettings(),
)

data class BlockedUser(val uid: String, val displayName: String)

@Singleton
class UserRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val functions: FirebaseFunctions,
    private val storage: FirebaseStorage,
    private val auth: AuthRepository,
) {
    fun profile(uid: String?): Flow<UserProfile?> = if (uid == null) flowOf(null) else callbackFlow {
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, err ->
            if (err != null) { trySend(null); return@addSnapshotListener }
            trySend(snap?.let { M.user(it) })
        }
        awaitClose { reg.remove() }
    }

    suspend fun getProfile(uid: String): UserProfile? = runCatching { M.user(db.collection("users").document(uid).get().await()) }.getOrNull()

    suspend fun checkUsername(username: String): Result<Pair<Boolean, String?>> = appCall {
        val r = M.map(functions.getHttpsCallable("checkUsername").call(mapOf("username" to username)).await().getData())
        M.bool(r["available"]) to M.str(r["reason"])
    }

    suspend fun createProfile(username: String, displayName: String, photoUrl: String?, bio: String, dateOfBirth: String?): Result<Unit> = appCall {
        functions.getHttpsCallable("createProfile").call(
            mapOf("username" to username, "displayName" to displayName.trim(), "photoUrl" to photoUrl, "bio" to bio.trim(),
                "dateOfBirth" to dateOfBirth, "acceptedTerms" to true)
        ).await()
        Unit
    }

    suspend fun updateProfile(uid: String, displayName: String, bio: String, photoUrl: String?): Result<Unit> = appCall {
        db.collection("users").document(uid).update(mapOf("displayName" to displayName.trim(), "bio" to bio.trim(), "photoUrl" to photoUrl)).await()
        Unit
    }

    /** Uploads to Storage under the signed-in user's folder; returns the download URL. */
    suspend fun uploadImage(uri: Uri, folder: String): Result<String> = appCall {
        val uid = auth.currentUser?.uid ?: throw AppError.SignInRequired()
        val ref = storage.reference.child("$folder/$uid/${UUID.randomUUID()}.jpg")
        ref.putFile(uri, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
        ref.downloadUrl.await().toString()
    }

    fun settings(uid: String): Flow<UserSettings> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("private").document("settings").addSnapshotListener { snap, _ ->
            val d = snap?.data ?: emptyMap()
            val p = M.map(d["privacySettings"]); val n = M.map(d["notificationSettings"])
            trySend(UserSettings(
                email = M.str(d["email"]),
                privacy = PrivacySettings(M.bool(p["hideFromLeaderboards"]), M.bool(p["showProfileOnQuizzes"], true)),
                notifications = NotificationSettings(M.bool(n["quizCompleted"], true), M.bool(n["perfectScore"], true), M.bool(n["milestones"], true),
                    M.bool(n["achievements"], true), M.bool(n["weeklyLeaderboard"], true)),
            ))
        }
        awaitClose { reg.remove() }
    }

    suspend fun savePrivacy(uid: String, p: PrivacySettings): Result<Unit> = appCall {
        db.collection("users").document(uid).collection("private").document("settings")
            .set(mapOf("privacySettings" to mapOf("hideFromLeaderboards" to p.hideFromLeaderboards, "showProfileOnQuizzes" to p.showProfileOnQuizzes)), SetOptions.merge()).await()
        Unit
    }

    suspend fun saveNotifications(uid: String, n: NotificationSettings): Result<Unit> = appCall {
        db.collection("users").document(uid).collection("private").document("settings")
            .set(mapOf("notificationSettings" to mapOf("quizCompleted" to n.quizCompleted, "perfectScore" to n.perfectScore, "milestones" to n.milestones,
                "achievements" to n.achievements, "weeklyLeaderboard" to n.weeklyLeaderboard)), SetOptions.merge()).await()
        Unit
    }

    suspend fun registerDevice(token: String) {
        val uid = auth.currentUser?.takeIf { !it.isAnonymous }?.uid ?: return
        runCatching {
            db.collection("users").document(uid).collection("devices").document(token)
                .set(mapOf("token" to token, "platform" to "android", "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    fun blocked(uid: String): Flow<List<BlockedUser>> = callbackFlow {
        val reg = db.collection("users").document(uid).collection("blocked").addSnapshotListener { snap, _ ->
            trySend(snap?.documents?.map { BlockedUser(it.id, it.getString("displayName") ?: "Blocked user") } ?: emptyList())
        }
        awaitClose { reg.remove() }
    }

    suspend fun block(uid: String, target: String, displayName: String): Result<Unit> = appCall {
        db.collection("users").document(uid).collection("blocked").document(target)
            .set(mapOf("createdAt" to FieldValue.serverTimestamp(), "displayName" to displayName)).await(); Unit
    }

    suspend fun unblock(uid: String, target: String): Result<Unit> = appCall {
        db.collection("users").document(uid).collection("blocked").document(target).delete().await(); Unit
    }

    suspend fun deleteAccount(): Result<Unit> = appCall {
        functions.getHttpsCallable("deleteAccount").call(emptyMap<String, Any>()).await()
        auth.signOut()
    }
}
