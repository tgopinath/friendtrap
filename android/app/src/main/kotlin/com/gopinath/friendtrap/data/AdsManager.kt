package com.gopinath.friendtrap.data

import android.app.Activity
import android.content.Context
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import com.gopinath.friendtrap.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ad policy (docs/ARCHITECTURE.md §6): banners only on Home and Explore; one interstitial at most every
 * 3 minutes and only when leaving a result that was already shown; never during play or submission.
 * Premium users never see ads.
 */
@Singleton
class AdsManager @Inject constructor(@ApplicationContext private val context: Context, private val prefs: PreferencesRepository) {
    private val started = AtomicBoolean(false)
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null

    val bannerUnitId: String get() = BuildConfig.ADMOB_BANNER_ID

    /** Shows the UMP consent form when required, then initialises the SDK. */
    fun gatherConsentAndInit(activity: Activity) {
        if (!started.compareAndSet(false, true)) return
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { if (consent.canRequestAds()) initSdk() }
        }, { if (consent.canRequestAds()) initSdk() })
        if (consent.canRequestAds()) initSdk()
    }

    private fun initSdk() {
        if (_ready.value) return
        MobileAds.initialize(context) { _ready.value = true; preloadInterstitial(); preloadRewarded() }
    }

    private fun preloadInterstitial() {
        if (BuildConfig.ADMOB_INTERSTITIAL_ID.isBlank()) return
        InterstitialAd.load(context, BuildConfig.ADMOB_INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
            override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
        })
    }

    private fun preloadRewarded() {
        if (BuildConfig.ADMOB_REWARDED_ID.isBlank()) return
        RewardedAd.load(context, BuildConfig.ADMOB_REWARDED_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewarded = ad }
            override fun onAdFailedToLoad(e: LoadAdError) { rewarded = null }
        })
    }

    /** Call only after a result screen has been seen, when the user navigates away. */
    suspend fun maybeShowInterstitialAfterResult(activity: Activity, isPremium: Boolean) {
        if (isPremium || !_ready.value) return
        val now = System.currentTimeMillis()
        if (now - prefs.lastInterstitialAt() < 3 * 60_000) return
        val ad = interstitial ?: return
        interstitial = null
        prefs.setLastInterstitialAt(now)
        ad.show(activity)
        preloadInterstitial()
    }

    val rewardedAvailable: Boolean get() = rewarded != null

    fun showRewarded(activity: Activity, onReward: () -> Unit): Boolean {
        val ad = rewarded ?: return false
        rewarded = null
        ad.show(activity) { onReward() }
        preloadRewarded()
        return true
    }
}
