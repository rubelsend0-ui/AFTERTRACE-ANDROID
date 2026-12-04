package com.aftertrace.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.aftertrace.app.ui.detail.MemoryDetailScreen
import com.aftertrace.app.ui.discover.DiscoverScreen
import com.aftertrace.app.ui.home.HomeScreen
import com.aftertrace.app.ui.search.SearchScreen
import com.aftertrace.app.ui.settings.SettingsScreen
import com.aftertrace.app.ui.timeline.TimelineScreen
import com.aftertrace.app.ui.vault.VaultScreen

/** 220 ms cross-fades with a shallow slide: fast enough to feel instant. */
private const val TRANSITION_MS = 220

@Composable
fun AftertraceNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    onRequestCapture: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    NavHost(
        navController = navController,
        startDestination = Destination.Home.route,
        modifier = modifier,
        enterTransition = {
            fadeIn(tween(TRANSITION_MS)) + slideInHorizontally(tween(TRANSITION_MS)) { it / 12 }
        },
        exitTransition = { fadeOut(tween(TRANSITION_MS)) },
        popEnterTransition = { fadeIn(tween(TRANSITION_MS)) },
        popExitTransition = {
            fadeOut(tween(TRANSITION_MS)) + slideOutHorizontally(tween(TRANSITION_MS)) { it / 12 }
        },
    ) {
        composable(Destination.Home.route) {
            HomeScreen(
                onOpenMemory = { id -> navController.navigate(Destination.MemoryDetail.route(id)) },
                onOpenSearch = { navController.navigate(Destination.Search.route) },
                onCapture = onRequestCapture,
                onOpenSettings = onOpenSettings,
            )
        }
        composable(Destination.Discover.route) {
            DiscoverScreen(
                onOpenMemory = { id -> navController.navigate(Destination.MemoryDetail.route(id)) },
            )
        }
        composable(Destination.Timeline.route) {
            TimelineScreen(
                onOpenMemory = { id -> navController.navigate(Destination.MemoryDetail.route(id)) },
            )
        }
        composable(Destination.Search.route) {
            SearchScreen(
                onOpenMemory = { id -> navController.navigate(Destination.MemoryDetail.route(id)) },
            )
        }
        composable(Destination.Vault.route) {
            VaultScreen(
                onOpenMemory = { id -> navController.navigate(Destination.MemoryDetail.route(id)) },
                onCapture = onRequestCapture,
            )
        }
        composable(Destination.Settings.route) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Destination.MemoryDetail.route,
            arguments = listOf(navArgument(Destination.MemoryDetail.ARG) { type = NavType.StringType }),
        ) { entry ->
            MemoryDetailScreen(
                memoryId = entry.arguments?.getString(Destination.MemoryDetail.ARG).orEmpty(),
                onBack = { navController.popBackStack() },
            )
        }
    }
}
