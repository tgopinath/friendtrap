package com.gopinath.friendtrap.designsystem.components

import com.baniantree.lang.Text
import com.baniantree.lang.Icon
import com.baniantree.lang.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gopinath.friendtrap.designsystem.theme.Ft

data class NavItem(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

/** Five tabs; the middle one (Create) is a raised gradient button. */
@Composable
fun FtBottomNavigation(items: List<NavItem>, selectedRoute: String?, createRoute: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp) {
        Row(Modifier.navigationBarsPadding().height(72.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { item ->
                val selected = item.route == selectedRoute
                if (item.route == createRoute) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(58.dp).offset(y = (-10).dp).shadow(14.dp, CircleShape, spotColor = MaterialTheme.colorScheme.primary)
                                .clip(CircleShape).background(Ft.colors.heroGradient)
                                .clickable(role = Role.Tab) { onSelect(item.route) }
                                .semantics { contentDescription = tr(item.label) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    }
                } else {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Tab) { onSelect(item.route) },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Icon(if (selected) item.selectedIcon else item.icon, null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else Ft.colors.muted)
                        }
                        Text(item.label, style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.primary else Ft.colors.muted)
                    }
                }
            }
        }
    }
}
