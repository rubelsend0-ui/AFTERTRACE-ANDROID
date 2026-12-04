package com.aftertrace.app.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.domain.model.Theme
import com.aftertrace.app.ui.theme.AftertraceTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * The single activity. Edge-to-edge with transparent system bars; the theme is
 * driven by the user's preference and falls back to the system setting.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val appViewModel: AppViewModel = hiltViewModel()
            val settings by appViewModel.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (settings.theme) {
                Theme.DARK -> true
                Theme.LIGHT -> false
                Theme.SYSTEM -> systemDark
            }
            AftertraceTheme(darkTheme = dark, dynamicColor = settings.dynamicColor) {
                AftertraceApp(viewModel = appViewModel)
            }
        }
    }
}
