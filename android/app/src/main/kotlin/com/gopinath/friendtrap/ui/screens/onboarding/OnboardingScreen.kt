package com.gopinath.friendtrap.ui.screens.onboarding

import com.baniantree.lang.tr
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import com.baniantree.lang.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.friendtrap.data.PreferencesRepository
import com.gopinath.friendtrap.designsystem.components.PrimaryButton
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.FtPalette
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val prefs: PreferencesRepository) : ViewModel() {
    fun finish(then: () -> Unit) = viewModelScope.launch { prefs.setOnboardingDone(); then() }
}

private data class Slide(val title: String, val body: String, val emojis: List<String>, val colors: List<Color>)

private val slides = listOf(
    Slide("Create your own friendship quiz.", "Make fun questions about yourself.", listOf("📝", "🍕", "🎬", "✈️"), listOf(FtPalette.Primary, Color(0xFFB05CE8))),
    Slide("Challenge your friends.", "Share your quiz and see who really knows you.", listOf("📲", "💬", "🔗", "😏"), listOf(FtPalette.Secondary, Color(0xFFFF8A7A))),
    Slide("Discover your real BFF.", "Compare scores and find your closest friends.", listOf("🏆", "💖", "🥇", "🎉"), listOf(FtPalette.Accent, FtPalette.Secondary)),
)

@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = hiltViewModel()) {
    val pager = rememberPagerState { slides.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == slides.lastIndex
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
            if (!last) TextButton(onClick = { vm.finish(onDone) }) { Text("Skip") } else Spacer(Modifier.height(48.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            val s = slides[page]
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Illustration(s)
                Spacer(Modifier.height(40.dp))
                Text(s.title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Text(s.body, style = MaterialTheme.typography.bodyLarge, color = Ft.colors.muted, textAlign = TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp).semantics { contentDescription = tr("Page ${pager.currentPage + 1} of ${slides.size}") },
            horizontalArrangement = Arrangement.Center) {
            repeat(slides.size) { i ->
                val w by animateDpAsState(if (i == pager.currentPage) 28.dp else 8.dp, label = "dot")
                Box(Modifier.padding(4.dp).height(8.dp).width(w).clip(CircleShape)
                    .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
            }
        }
        PrimaryButton(
            text = if (last) "Get Started" else "Continue",
            onClick = { if (last) vm.finish(onDone) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun Illustration(s: Slide) {
    val t = rememberInfiniteTransition(label = "float")
    val wobble by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "w")
    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).rotate(wobble / 2).clip(RoundedCornerShape(64.dp)).background(Brush.linearGradient(s.colors)))
        Text(s.emojis[0], style = MaterialTheme.typography.displayLarge)
        val positions = listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomEnd)
        s.emojis.drop(1).forEachIndexed { i, e ->
            Box(Modifier.align(positions[i]).offset(y = (if (i % 2 == 0) wobble else -wobble).dp).size(64.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) { Text(e, style = MaterialTheme.typography.headlineMedium) }
        }
    }
}
