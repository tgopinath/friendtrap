package com.gopinath.friendtrap.ui.screens.create

import com.baniantree.lang.Text
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.gopinath.friendtrap.data.TemplateRepository
import com.gopinath.friendtrap.designsystem.components.GradientCard
import com.gopinath.friendtrap.designsystem.components.PrimaryButton
import com.gopinath.friendtrap.designsystem.theme.Ft
import com.gopinath.friendtrap.designsystem.theme.QuizThemeBrushes
import com.gopinath.friendtrap.domain.model.QuizTemplate
import com.gopinath.friendtrap.ui.common.FtScreen
import com.gopinath.friendtrap.ui.navigation.Editor
import com.gopinath.friendtrap.ui.navigation.Navigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

@HiltViewModel
class TemplatesViewModel @Inject constructor(repo: TemplateRepository) : ViewModel() {
    val templates = flow { emit(repo.all()) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(n: Navigator, vm: TemplatesViewModel = hiltViewModel()) {
    val templates by vm.templates.collectAsState(emptyList())
    var preview by remember { mutableStateOf<QuizTemplate?>(null) }
    FtScreen("Quiz templates", onBack = n::back) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.padding(pad), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(templates, key = { it.id }) { t ->
                GradientCard(QuizThemeBrushes.fromHex(t.gradient), Modifier.fillMaxWidth().height(190.dp), onClick = { preview = t }) {
                    Text(t.emoji, style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.weight(1f))
                    Text(t.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2)
                    Text("${t.questions.size} questions", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
    preview?.let { t ->
        ModalBottomSheet(onDismissRequest = { preview = null }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text("${t.emoji} ${t.title}", style = MaterialTheme.typography.headlineSmall)
                Text(t.description, style = MaterialTheme.typography.bodyMedium, color = Ft.colors.muted)
                Spacer(Modifier.height(12.dp))
                t.questions.take(6).forEachIndexed { i, q -> Text("${i + 1}. ${q.text}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
                if (t.questions.size > 6) Text("+ ${t.questions.size - 6} more", style = MaterialTheme.typography.labelMedium, color = Ft.colors.muted)
                Spacer(Modifier.height(16.dp))
                Text("You'll pick your real answers and can edit every question.", style = MaterialTheme.typography.bodySmall, color = Ft.colors.muted)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Use this template", { preview = null; n.to(Editor(templateId = t.id)) }, Modifier.fillMaxWidth())
            }
        }
    }
}
