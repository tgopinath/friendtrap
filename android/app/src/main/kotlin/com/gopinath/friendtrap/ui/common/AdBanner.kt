package com.gopinath.friendtrap.ui.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

/** Banner for non-critical screens (Home, Explore) only. Never placed in the play or result flow. */
@Composable
fun AdBanner(unitId: String, show: Boolean, modifier: Modifier = Modifier) {
    if (!show || unitId.isBlank()) return
    AndroidView(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        factory = { ctx -> AdView(ctx).apply { setAdSize(AdSize.BANNER); adUnitId = unitId; loadAd(AdRequest.Builder().build()) } },
        onRelease = { it.destroy() },
    )
}
