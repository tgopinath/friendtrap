package com.gopinath.friendtrap.data

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.gopinath.friendtrap.BuildConfig

object FirebaseSetup {
    const val REGION = "asia-south1"
    const val DEMO_PROJECT = "demo-friendtrap"
    private var done = false

    /**
     * With google-services.json, FirebaseInitProvider has already created the default app.
     * Without it, create an app for the emulator-only demo project and route every SDK to the local emulators.
     */
    fun init(context: Context) {
        if (done) return
        done = true
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setProjectId(DEMO_PROJECT)
                    .setApplicationId("1:000000000000:android:0000000000000000")
                    .setApiKey("demo-api-key-emulator-only")
                    .setStorageBucket("$DEMO_PROJECT.appspot.com")
                    .build(),
            )
        }
        if (BuildConfig.USE_EMULATORS) {
            val host = BuildConfig.EMULATOR_HOST
            FirebaseAuth.getInstance().useEmulator(host, 9099)
            FirebaseFirestore.getInstance().useEmulator(host, 8080)
            FirebaseFunctions.getInstance(REGION).useEmulator(host, 5001)
            FirebaseStorage.getInstance().useEmulator(host, 9199)
            Log.i("FriendTrap", "Using Firebase emulators at $host")
        } else {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                if (BuildConfig.DEBUG) debugAppCheckFactory() ?: PlayIntegrityAppCheckProviderFactory.getInstance()
                else PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }
        // Drafts and profile stay readable offline.
        FirebaseFirestore.getInstance().firestoreSettings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().setSizeBytes(50L * 1024 * 1024).build())
            .build()
    }

    /** The debug provider is a debugImplementation dependency, so load it reflectively. */
    private fun debugAppCheckFactory(): com.google.firebase.appcheck.AppCheckProviderFactory? = runCatching {
        val cls = Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
        cls.getMethod("getInstance").invoke(null) as com.google.firebase.appcheck.AppCheckProviderFactory
    }.getOrNull()
}
