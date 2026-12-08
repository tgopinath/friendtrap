package com.gopinath.friendtrap.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.gopinath.friendtrap.data.FirebaseSetup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("friendtrap_prefs")

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton fun auth(@ApplicationContext c: Context): FirebaseAuth { FirebaseSetup.init(c); return FirebaseAuth.getInstance() }
    @Provides @Singleton fun firestore(@ApplicationContext c: Context): FirebaseFirestore { FirebaseSetup.init(c); return FirebaseFirestore.getInstance() }
    @Provides @Singleton fun functions(@ApplicationContext c: Context): FirebaseFunctions { FirebaseSetup.init(c); return FirebaseFunctions.getInstance(FirebaseSetup.REGION) }
    @Provides @Singleton fun storage(@ApplicationContext c: Context): FirebaseStorage { FirebaseSetup.init(c); return FirebaseStorage.getInstance() }
    @Provides @Singleton fun analytics(@ApplicationContext c: Context): FirebaseAnalytics = FirebaseAnalytics.getInstance(c)
    @Provides @Singleton fun dataStore(@ApplicationContext c: Context): DataStore<Preferences> = c.dataStore
    @Provides @Singleton fun json(): Json = Json { ignoreUnknownKeys = true; isLenient = true }
}
