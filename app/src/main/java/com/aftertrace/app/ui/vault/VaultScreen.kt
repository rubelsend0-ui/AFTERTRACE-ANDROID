package com.aftertrace.app.ui.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.data.security.BiometricGate
import com.aftertrace.app.data.security.BiometricStatus
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.GlassSurface
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.theme.LocalAftertraceColors

@Composable
fun VaultScreen(
    onOpenMemory: (String) -> Unit,
    onCapture: () -> Unit,
    viewModel: VaultViewModel = hiltViewModel(),
    biometricGate: BiometricGate = rememberBiometricGate(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val muted = LocalAftertraceColors.current.muted

    if (!state.unlocked) {
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp).testTag("vault_locked"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text("Vault locked", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Private memories are encrypted with a key that never leaves this device.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
            Spacer(Modifier.height(26.dp))

            val status = biometricGate.availability(context)
            if (status == BiometricStatus.AVAILABLE) {
                Button(
                    onClick = {
                        (context as? FragmentActivity)?.let { activity ->
                            biometricGate.authenticate(
                                activity = activity,
                                onSuccess = viewModel::unlockWithSuccess,
                                onFailure = { viewModel.clearError() },
                                onPinFallback = viewModel::beginPinCreation,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("vault_biometric"),
                ) {
                    Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(10.dp))
                    Text("Unlock with biometrics", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(12.dp))
            }

            OutlinedTextField(
                value = state.pinEntry,
                onValueChange = viewModel::onPinChange,
                label = { Text(if (state.hasPin) "PIN" else "Create a 4–6 digit PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth().testTag("vault_pin"),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = viewModel::submitPin,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.pinEntry.length >= 4,
            ) {
                Text(if (state.hasPin) "Unlock" else "Set PIN")
            }
            state.error?.let { message ->
                Spacer(Modifier.height(12.dp))
                ErrorBanner(message = message)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("vault_unlocked"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 120.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Vault", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        text = "${state.items.size} private ${if (state.items.size == 1) "memory" else "memories"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                TextButton(onClick = viewModel::lock, modifier = Modifier.testTag("vault_lock")) {
                    Icon(Icons.Outlined.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Lock")
                }
            }
            Spacer(Modifier.height(18.dp))
            GlassSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Encrypted on this device",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Content is sealed with an AES-256-GCM key held in the Android Keystore. Auto-locks after ${state.autoLockSeconds}s.",
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (state.items.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Outlined.Lock,
                    title = "The vault is empty",
                    body = "Capture something with “Private” switched on and it lands here, encrypted.",
                    actionLabel = "Capture privately",
                    onAction = onCapture,
                )
            }
        } else {
            items(state.items, key = { it.id }) { memory ->
                MemoryCard(memory = memory, onClick = { onOpenMemory(memory.id) })
            }
        }
    }
}

@Composable
private fun rememberBiometricGate(): BiometricGate = androidx.compose.runtime.remember { BiometricGate() }
