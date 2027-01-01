package com.gopinath.friendtrap.ui.screens.settings

import com.baniantree.lang.Text
import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.*
import com.gopinath.friendtrap.designsystem.components.*
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PremiumViewModel @Inject constructor(private val billing: BillingRepository, val sessions: SessionRepository, private val auth: AuthRepository) : ViewModel() {
    val offers = MutableStateFlow<Result<List<PremiumOffer>>?>(null)
    val events = billing.events
    val selected = MutableStateFlow<String?>(null)
    init { load() }
    fun load() = viewModelScope.launch { offers.value = null; offers.value = billing.offers().onSuccess { selected.value = it.firstOrNull()?.productId } }
    fun select(id: String) { selected.value = id }
    fun buy(activity: Activity) {
        val offer = offers.value?.getOrNull()?.firstOrNull { it.productId == selected.value } ?: return
        billing.launch(activity, offer, auth.currentUser?.uid ?: return)
    }
    fun restore() = viewModelScope.launch { billing.restore() }
    fun clear() = billing.clearEvent()
    // Claims carry the new plan after verification.
    fun refreshToken() = viewModelScope.launch { auth.idTokenRefresh() }
}

private val perks = listOf(
    "♾️" to "Unlimited active quizzes", "🎨" to "Premium themes & custom backgrounds", "📊" to "Advanced analytics",
    "⚔️" to "Detailed friendship comparisons", "🖼️" to "Custom result cards", "🏅" to "Exclusive achievements",
)

@Composable
fun PremiumScreen(n: Navigator, vm: PremiumViewModel = hiltViewModel()) {
    val offers by vm.offers.collectAsState()
    val selected by vm.selected.collectAsState()
    val event by vm.events.collectAsState()
    val session by vm.sessions.session.collectAsState()
    val activity = LocalContext.current as? Activity
    LaunchedEffect(event) { if (event is BillingEvent.Success) vm.refreshToken() }

    FtScreen("FriendTrap Premium", onBack = { vm.clear(); n.back() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            GradientCard(Ft.colors.heroGradient, Modifier.fillMaxWidth()) {
                Text("✨ Premium", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text("More quizzes, prettier themes, deeper insights.", style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f))
            }
            if (session.isPremium) FtCard(Modifier.fillMaxWidth()) { Text("You're Premium. Thank you! 💜", style = MaterialTheme.typography.titleMedium) }
            FtCard(Modifier.fillMaxWidth()) {
                perks.forEach { (e, t) -> Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { Text(e); Spacer(Modifier.width(12.dp)); Text(t, style = MaterialTheme.typography.bodyLarge) } }
            }
            when (val o = offers) {
                null -> LoadingSkeleton(height = 140.dp)
                else -> o.fold(
                    onSuccess = { list ->
                        if (list.isEmpty()) Text("Plans aren't available yet. Check back soon.", color = Ft.colors.muted)
                        list.forEach { offer ->
                            OutlinedCard(onClick = { vm.select(offer.productId) }, Modifier.fillMaxWidth(),
                                border = BorderStroke(if (selected == offer.productId) 2.dp else 1.dp, if (selected == offer.productId) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected == offer.productId, { vm.select(offer.productId) })
                                    Column(Modifier.weight(1f)) {
                                        Text(offer.title, style = MaterialTheme.typography.titleMedium)
                                        if (offer.period == "per year") Text("Best value", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    }
                                    Text("${offer.price} ${offer.period}", style = MaterialTheme.typography.titleSmall)
                                }
                            }
                        }
                    },
                    onFailure = { ErrorState(it.message ?: "Billing unavailable.", { vm.load() }) },
                )
            }
            when (val e = event) {
                is BillingEvent.Verifying -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Confirming your purchase…") }
                is BillingEvent.Success -> Text("Welcome to Premium! 🎉", color = Ft.colors.success, style = MaterialTheme.typography.titleMedium)
                is BillingEvent.Failed -> Text(e.message, color = MaterialTheme.colorScheme.error)
                else -> {}
            }
            PrimaryButton("Continue", { activity?.let(vm::buy) }, Modifier.fillMaxWidth(), enabled = !session.isPremium && offers?.getOrNull()?.isNotEmpty() == true)
            TextButton(onClick = vm::restore, Modifier.align(Alignment.CenterHorizontally)) { Text("Restore purchases") }
            Text("Subscriptions renew automatically through Google Play until cancelled. Manage or cancel any time in Play Store → Subscriptions.",
                style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
        }
    }
}
