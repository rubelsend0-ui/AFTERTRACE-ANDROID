package com.aftertrace.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aftertrace.app.ui.capture.CaptureSheet
import com.aftertrace.app.ui.capture.CaptureViewModel
import com.aftertrace.app.ui.navigation.AftertraceNavHost
import com.aftertrace.app.ui.navigation.Destination
import com.aftertrace.app.ui.navigation.TopLevelTab
import com.aftertrace.app.ui.theme.LocalAftertraceColors

/**
 * App shell: five sections, one global capture action.
 *
 * The capture button is a pill rather than a bare circle, so it reads as an
 * action ("Capture") and not as another navigation target.
 */
@Composable
fun AftertraceApp(viewModel: AppViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val captureViewModel: CaptureViewModel = hiltViewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val hideChrome = currentRoute?.startsWith("memory/") == true ||
        currentRoute == Destination.Settings.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            AnimatedVisibility(
                visible = !hideChrome,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                ) {
                    TopLevelTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.destination.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(navController, tab.destination) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.clip(CircleShape),
                                )
                            },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = LocalAftertraceColors.current.muted,
                                unselectedTextColor = LocalAftertraceColors.current.muted,
                            ),
                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !hideChrome,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                ExtendedFloatingActionButton(
                    onClick = { captureViewModel.open() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("capture_fab"),
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Capture", style = MaterialTheme.typography.labelLarge) },
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
        ) {
            AftertraceNavHost(
                navController = navController,
                onRequestCapture = { captureViewModel.open() },
                onOpenSettings = { navController.navigate(Destination.Settings.route) },
            )
        }
    }

    val scope = rememberCoroutineScope()
    CaptureSheet(
        viewModel = captureViewModel,
        onSaved = { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            scope.launch {
                snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
            }
        },
    )
}

private fun navigateToTab(navController: NavHostController, destination: Destination) {
    navController.navigate(destination.route) {
        popUpTo(navController.graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
