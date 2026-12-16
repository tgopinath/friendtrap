package com.gopinath.friendtrap.ui.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.gopinath.friendtrap.BuildConfig
import com.gopinath.friendtrap.R
import com.gopinath.friendtrap.designsystem.components.FtBottomNavigation
import com.gopinath.friendtrap.designsystem.components.NavItem
import com.gopinath.friendtrap.ui.screens.achievements.AchievementsScreen
import com.gopinath.friendtrap.ui.screens.auth.AuthScreen
import com.gopinath.friendtrap.ui.screens.auth.ProfileSetupScreen
import com.gopinath.friendtrap.ui.screens.create.CreateHubScreen
import com.gopinath.friendtrap.ui.screens.create.EditorScreen
import com.gopinath.friendtrap.ui.screens.create.PublishedScreen
import com.gopinath.friendtrap.ui.screens.create.TemplatesScreen
import com.gopinath.friendtrap.ui.screens.explore.ExploreScreen
import com.gopinath.friendtrap.ui.screens.home.HomeScreen
import com.gopinath.friendtrap.ui.screens.leaderboard.LeaderboardScreen
import com.gopinath.friendtrap.ui.screens.notifications.NotificationsScreen
import com.gopinath.friendtrap.ui.screens.onboarding.OnboardingScreen
import com.gopinath.friendtrap.ui.screens.owner.AttemptDetailScreen
import com.gopinath.friendtrap.ui.screens.owner.CompareScreen
import com.gopinath.friendtrap.ui.screens.owner.OwnerResultsScreen
import com.gopinath.friendtrap.ui.screens.play.PlayScreen
import com.gopinath.friendtrap.ui.screens.profile.EditProfileScreen
import com.gopinath.friendtrap.ui.screens.profile.ProfileScreen
import com.gopinath.friendtrap.ui.screens.settings.PremiumScreen
import com.gopinath.friendtrap.ui.screens.settings.SettingsScreen
import com.gopinath.friendtrap.ui.screens.splash.SplashScreen

/** Callbacks screens use to move around, so composables never touch the NavController directly. */
class Navigator(private val nav: NavHostController) {
    fun back() { nav.popBackStack() }
    fun to(route: Any) { nav.navigate(route) { launchSingleTop = true } }
    fun replaceAll(route: Any) { nav.navigate(route) { popUpTo(0) { inclusive = true }; launchSingleTop = true } }
    fun tab(route: Any) {
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true; restoreState = true
        }
    }
    fun toPublishedReplacingEditor(route: Published) { nav.navigate(route) { popUpTo<Editor> { inclusive = true } } }
}

@Composable
fun FriendTrapRoot(onNavController: (NavHostController) -> Unit, openNotifications: Boolean) {
    val nav = rememberNavController()
    LaunchedEffect(nav) { onNavController(nav) }
    val n = remember(nav) { Navigator(nav) }
    val host = BuildConfig.LINK_HOST

    NavHost(
        navController = nav, startDestination = Splash,
        enterTransition = { slideInHorizontally(tween(280)) { it / 5 } + fadeIn(tween(280)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { slideOutHorizontally(tween(260)) { it / 5 } + fadeOut(tween(220)) },
    ) {
        composable<Splash> { SplashScreen(onRoute = { n.replaceAll(it) }, openNotifications = openNotifications) }
        composable<Onboarding> { OnboardingScreen(onDone = { n.replaceAll(Auth()) }) }
        composable<Auth> { AuthScreen(n, it.toRoute<Auth>().reason) }
        composable<ProfileSetup> { ProfileSetupScreen(onDone = { n.replaceAll(Main) }) }
        composable<Main> { MainTabs(n) }
        composable<Templates> { TemplatesScreen(n) }
        composable<Editor> { EditorScreen(n) }
        composable<Published> { PublishedScreen(n) }
        composable<Play>(deepLinks = listOf(navDeepLink<Play>(basePath = "https://$host/q"))) { PlayScreen(n) }
        composable<OwnerResults> { OwnerResultsScreen(n) }
        composable<AttemptDetail> { AttemptDetailScreen(n) }
        composable<Compare> { CompareScreen(n) }
        composable<Achievements> { AchievementsScreen(n) }
        composable<Notifications> { NotificationsScreen(n) }
        composable<Settings> { SettingsScreen(n) }
        composable<EditProfile> { EditProfileScreen(n) }
        composable<Premium> { PremiumScreen(n) }
        composable<PassAndPlay> { com.gopinath.friendtrap.ui.screens.local.PassAndPlayScreen(n) }
    }
}

private data class Tab(val route: Any, val key: String, val labelRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector, val selected: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun MainTabs(outer: Navigator) {
    val tabsNav = rememberNavController()
    val tabs = listOf(
        Tab(HomeTab, "home", R.string.nav_home, Icons.Outlined.Home, Icons.Rounded.Home),
        Tab(ExploreTab, "explore", R.string.nav_explore, Icons.Outlined.Explore, Icons.Rounded.Explore),
        Tab(CreateTab, "create", R.string.nav_create, Icons.Rounded.Add, Icons.Rounded.Add),
        Tab(LeaderboardTab, "leaderboard", R.string.nav_leaderboard, Icons.Outlined.EmojiEvents, Icons.Rounded.EmojiEvents),
        Tab(ProfileTab, "profile", R.string.nav_profile, Icons.Outlined.Person, Icons.Rounded.Person),
    )
    val entry by tabsNav.currentBackStackEntryAsState()
    val selected = tabs.firstOrNull { t -> entry?.destination?.hasRoute(t.route::class) == true }?.key
    val tabNav = remember(tabsNav) { Navigator(tabsNav) }
    Scaffold(
        bottomBar = {
            FtBottomNavigation(
                items = tabs.map { NavItem(it.key, stringResource(it.labelRes), it.icon, it.selected) },
                selectedRoute = selected, createRoute = "create",
                onSelect = { key -> tabNav.tab(tabs.first { it.key == key }.route) },
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { pad ->
        NavHost(tabsNav, startDestination = HomeTab, modifier = Modifier.padding(pad),
            enterTransition = { fadeIn(tween(200)) }, exitTransition = { fadeOut(tween(150)) }) {
            composable<HomeTab> { HomeScreen(outer, onTab = { tabNav.tab(it) }) }
            composable<ExploreTab> { ExploreScreen(outer) }
            composable<CreateTab> { CreateHubScreen(outer) }
            composable<LeaderboardTab> { LeaderboardScreen(outer) }
            composable<ProfileTab> { ProfileScreen(outer) }
        }
    }
}
