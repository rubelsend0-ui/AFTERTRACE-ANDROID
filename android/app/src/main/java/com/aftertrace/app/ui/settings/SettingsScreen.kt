package com.aftertrace.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.domain.model.Theme
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.SectionHeader
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val muted = LocalAftertraceColors.current.muted
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("settings_screen"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 60.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }
                Text("Settings", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(8.dp))
        }

        state.error?.let { message ->
            item { ErrorBanner(message = message, onRetry = viewModel::consumeMessage) }
        }
        state.message?.let { message ->
            item {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }

        // ---- Appearance ----
        item {
            Spacer(Modifier.height(14.dp))
            SectionHeader(title = "Appearance")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Theme.entries.forEach { theme ->
                    TagChip(
                        text = theme.name.lowercase().replaceFirstChar { it.uppercase() },
                        selected = state.settings.theme == theme,
                        onClick = { viewModel.setTheme(theme) },
                    )
                }
            }
        }
        item {
            SettingRow(
                title = "Dynamic colour",
                subtitle = "Tint the interface from your wallpaper (Android 12+)",
                checked = state.settings.dynamicColor,
                onToggle = { viewModel.toggleDynamicColor() },
            )
        }

        // ---- Account ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Account")
            Spacer(Modifier.height(8.dp))
            if (state.session == null) {
                Text(
                    text = "Sign in to sync across devices. Everything you save already works offline without an account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.email,
                    onValueChange = viewModel::onEmailChange,
                    label = { Text("Email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.password,
                    onValueChange = viewModel::onPasswordChange,
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = viewModel::signIn, enabled = !state.busy) { Text("Sign in") }
                    TextButton(onClick = viewModel::register, enabled = !state.busy) { Text("Create account") }
                }
            } else {
                Text(
                    text = state.session!!.email.ifBlank { "Signed in" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = viewModel::syncNow, enabled = !state.busy) {
                        Text(if (state.busy) "Syncing…" else "Sync now")
                    }
                    TextButton(onClick = viewModel::signOut) { Text("Sign out") }
                }
                if (state.pendingSync > 0) {
                    Text(
                        text = "${state.pendingSync} changes queued",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAftertraceColors.current.accentAmber,
                    )
                }
            }
        }

        // ---- Server ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Server")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.settings.serverUrl,
                onValueChange = viewModel::onServerUrlChange,
                label = { Text("API address") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = viewModel::saveServerUrl) { Text("Save address") }
        }

        // ---- AI ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Intelligence")
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Active engine: ${state.providerName}. Without a key, everything runs on-device.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.aiBaseUrl,
                onValueChange = viewModel::onAiBaseUrlChange,
                label = { Text("Provider base URL") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.aiModel,
                onValueChange = viewModel::onAiModelChange,
                label = { Text("Model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.aiKeyInput,
                onValueChange = viewModel::onAiKeyChange,
                label = { Text("API key (stored encrypted)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = viewModel::saveAiConfig) { Text("Save provider") }
                TextButton(onClick = viewModel::clearAiKey) { Text("Remove key") }
            }
        }

        // ---- Sync ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Sync")
            SettingRow(
                title = "Background sync",
                subtitle = "Reconcile changes every 6 hours",
                checked = state.settings.syncEnabled,
                onToggle = { viewModel.toggleSync() },
            )
            SettingRow(
                title = "Wi-Fi only",
                subtitle = "Never use mobile data for syncing",
                checked = state.settings.syncWifiOnly,
                onToggle = { viewModel.toggleWifiOnly() },
            )
        }

        // ---- Privacy ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Privacy")
            SettingRow(
                title = "Biometric unlock",
                subtitle = "Use your fingerprint or face for the vault",
                checked = state.settings.biometricEnabled,
                onToggle = { viewModel.toggleBiometric() },
            )
            Spacer(Modifier.height(10.dp))
            Text("Vault auto-lock", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 300).forEach { seconds ->
                    TagChip(
                        text = if (seconds < 60) "${seconds}s" else "${seconds / 60}m",
                        selected = state.settings.vaultAutoLockSeconds == seconds,
                        onClick = { viewModel.setAutoLock(seconds) },
                    )
                }
            }
        }

        // ---- Data ----
        item {
            Spacer(Modifier.height(18.dp))
            SectionHeader(title = "Your data")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = viewModel::exportData) { Text("Export JSON") }
                TextButton(onClick = { showDeleteDialog = true }) {
                    Text("Delete account", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // ---- About ----
        item {
            Spacer(Modifier.height(22.dp))
            SectionHeader(title = "About")
            Spacer(Modifier.height(8.dp))
            Text(
                text = "AFTERTRACE 1.0.0 · The Internet never forgets. Your app should.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Privacy policy and terms of service are included with the app (docs/privacy-policy.md, docs/terms-of-service.md).",
                style = MaterialTheme.typography.labelSmall,
                color = muted,
            )
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete account?") },
            text = {
                Column {
                    Text(
                        text = "This removes your account and every memory on the server. Local data on this device is wiped too. This cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = deletePassword,
                        onValueChange = { deletePassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAccount(deletePassword)
                        showDeleteDialog = false
                        deletePassword = ""
                    },
                    enabled = deletePassword.isNotBlank(),
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = LocalAftertraceColors.current.muted)
        }
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}
