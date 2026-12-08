package com.gopinath.friendtrap.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesRepository @Inject constructor(private val store: DataStore<Preferences>) {
    private val onboardingKey = booleanPreferencesKey("onboarding_done")
    private val firstActionKey = stringPreferencesKey("first_action")
    private val lastInterstitialKey = longPreferencesKey("last_interstitial")
    private val askedNotifKey = booleanPreferencesKey("asked_notifications")
    private val unlockedThemesKey = stringPreferencesKey("rewarded_themes")

    val onboardingDone: Flow<Boolean> = store.data.map { it[onboardingKey] ?: false }
    suspend fun setOnboardingDone() { store.edit { it[onboardingKey] = true } }

    /** "attempt" or "create": used once to measure participant-to-creator conversion. */
    suspend fun firstAction(): String? = store.data.first()[firstActionKey]
    suspend fun recordFirstAction(action: String) { store.edit { if (it[firstActionKey] == null) it[firstActionKey] = action } }

    suspend fun lastInterstitialAt(): Long = store.data.first()[lastInterstitialKey] ?: 0L
    suspend fun setLastInterstitialAt(t: Long) { store.edit { it[lastInterstitialKey] = t } }

    suspend fun askedNotifications(): Boolean = store.data.first()[askedNotifKey] ?: false
    suspend fun setAskedNotifications() { store.edit { it[askedNotifKey] = true } }

    /** Premium themes unlocked with a rewarded ad, per draft: "draftId:theme,draftId:theme". */
    val rewardedThemes: Flow<Set<String>> = store.data.map { p -> p[unlockedThemesKey]?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet() }
    suspend fun unlockTheme(draftId: String, theme: String) {
        store.edit { p -> p[unlockedThemesKey] = ((p[unlockedThemesKey]?.split(",") ?: emptyList()) + "$draftId:$theme").filter { it.isNotBlank() }.toSet().joinToString(",") }
    }
}
