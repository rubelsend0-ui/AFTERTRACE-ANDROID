package com.aftertrace.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.ui.graphics.vector.ImageVector

/** Every destination in one place so navigation cannot drift from the UI. */
sealed class Destination(val route: String) {
    data object Home : Destination("home")
    data object Discover : Destination("discover")
    data object Timeline : Destination("timeline")
    data object Search : Destination("search")
    data object Vault : Destination("vault")
    data object Settings : Destination("settings")
    data object Capture : Destination("capture")

    data object MemoryDetail : Destination("memory/{memoryId}") {
        fun route(memoryId: String) = "memory/$memoryId"
        const val ARG = "memoryId"
    }
}

enum class TopLevelTab(
    val destination: Destination,
    val label: String,
    val icon: ImageVector,
) {
    HOME(Destination.Home, "Home", Icons.Outlined.Home),
    DISCOVER(Destination.Discover, "Discover", Icons.Outlined.AutoAwesome),
    TIMELINE(Destination.Timeline, "Timeline", Icons.Outlined.Timeline),
    SEARCH(Destination.Search, "Search", Icons.Outlined.Search),
    VAULT(Destination.Vault, "Vault", Icons.Outlined.Lock),
}
