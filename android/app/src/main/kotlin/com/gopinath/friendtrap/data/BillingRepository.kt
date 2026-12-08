package com.gopinath.friendtrap.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.*
import com.google.firebase.functions.FirebaseFunctions
import com.gopinath.friendtrap.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

data class PremiumOffer(val productId: String, val title: String, val price: String, val period: String, val details: ProductDetails, val offerToken: String)

sealed interface BillingEvent {
    data object Idle : BillingEvent
    data object Verifying : BillingEvent
    data object Success : BillingEvent
    data class Failed(val message: String) : BillingEvent
}

/**
 * Google Play Billing for the two premium subscriptions. A purchase only counts after the backend
 * (verifyPurchase) checks the token with the Play Developer API and sets users.plan.
 */
@Singleton
class BillingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val functions: FirebaseFunctions,
    private val analytics: Analytics,
) : PurchasesUpdatedListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _events = MutableStateFlow<BillingEvent>(BillingEvent.Idle)
    val events: StateFlow<BillingEvent> = _events.asStateFlow()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private suspend fun connect(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) { if (cont.isActive) cont.resume(r.responseCode == BillingClient.BillingResponseCode.OK) }
                override fun onBillingServiceDisconnected() { if (cont.isActive) cont.resume(false) }
            })
        }
    }

    suspend fun offers(): Result<List<PremiumOffer>> = appCall {
        if (!connect()) throw AppError.Precondition("Google Play billing isn't available on this device.")
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(BuildConfig.PREMIUM_MONTHLY_ID, BuildConfig.PREMIUM_YEARLY_ID).map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.SUBS).build()
            }
        ).build()
        val result = client.queryProductDetails(params)
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) throw AppError.Unknown(result.billingResult.debugMessage)
        result.productDetailsList.orEmpty().mapNotNull { pd ->
            val offer = pd.subscriptionOfferDetails?.firstOrNull() ?: return@mapNotNull null
            val phase = offer.pricingPhases.pricingPhaseList.lastOrNull() ?: return@mapNotNull null
            PremiumOffer(pd.productId, if (pd.productId == BuildConfig.PREMIUM_YEARLY_ID) "Yearly" else "Monthly", phase.formattedPrice,
                if (phase.billingPeriod == "P1Y") "per year" else "per month", pd, offer.offerToken)
        }.sortedBy { if (it.productId == BuildConfig.PREMIUM_YEARLY_ID) 0 else 1 }
    }

    fun launch(activity: Activity, offer: PremiumOffer, obfuscatedUid: String) {
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(offer.details).setOfferToken(offer.offerToken).build()))
            .setObfuscatedAccountId(obfuscatedUid)
            .build()
        client.launchBillingFlow(activity, params)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases?.forEach { scope.launch { verify(it) } }
            BillingClient.BillingResponseCode.USER_CANCELED -> _events.value = BillingEvent.Idle
            else -> _events.value = BillingEvent.Failed(result.debugMessage.ifBlank { "Purchase failed." })
        }
    }

    /** Re-checks existing subscriptions, e.g. after reinstall. */
    suspend fun restore(): Result<Boolean> = appCall {
        if (!connect()) throw AppError.Precondition("Google Play billing isn't available on this device.")
        val r = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build())
        val active = r.purchasesList.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        active.forEach { verify(it) }
        active.isNotEmpty()
    }

    private suspend fun verify(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        _events.value = BillingEvent.Verifying
        val product = p.products.firstOrNull() ?: return
        val ok = runCatching {
            functions.getHttpsCallable("verifyPurchase").call(mapOf("productId" to product, "purchaseToken" to p.purchaseToken)).await()
        }.isSuccess
        if (!ok) { _events.value = BillingEvent.Failed("We couldn't confirm your purchase yet. It will retry next time you open Premium."); return }
        if (!p.isAcknowledged) client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
        analytics.premiumPurchase(product)
        _events.value = BillingEvent.Success
    }

    fun clearEvent() { _events.value = BillingEvent.Idle }
}
