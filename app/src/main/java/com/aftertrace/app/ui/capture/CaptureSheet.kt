package com.aftertrace.app.ui.capture

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aftertrace.app.ui.components.ErrorBanner
import com.aftertrace.app.ui.components.TagChip
import com.aftertrace.app.ui.theme.LocalAftertraceColors

/**
 * The global capture surface. Four modes, one save button, no nested dialogs.
 * Private is a switch rather than a separate flow, because deciding *after*
 * writing is the honest order of operations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureSheet(
    viewModel: CaptureViewModel,
    onSaved: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val muted = LocalAftertraceColors.current.muted

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            onSaved(message)
            viewModel.consumeMessage()
        }
    }

    if (!state.visible) return

    ModalBottomSheet(
        onDismissRequest = viewModel::close,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("capture_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Capture",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Save it now, understand it later.",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CaptureMode.entries.forEach { mode ->
                    TagChip(
                        text = mode.label,
                        selected = state.mode == mode,
                        onClick = { viewModel.setMode(mode) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            when (state.mode) {
                CaptureMode.LINK -> {
                    OutlinedTextField(
                        value = state.url,
                        onValueChange = viewModel::onUrlChange,
                        label = { Text("Link") },
                        placeholder = { Text("https://…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().testTag("capture_url"),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = viewModel::onTitleChange,
                        label = { Text("Title (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                CaptureMode.NOTE -> {
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = viewModel::onTitleChange,
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = viewModel::onTextChange,
                        label = { Text("Note") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("capture_text"),
                    )
                }

                CaptureMode.IMAGE, CaptureMode.PDF -> {
                    Text(
                        text = if (state.mode == CaptureMode.IMAGE) {
                            "Pick an image from your device"
                        } else {
                            "Pick a PDF document"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.title,
                        onValueChange = viewModel::onTitleChange,
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = viewModel::onTextChange,
                        label = { Text("Notes (optional)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = state.tagInput,
                onValueChange = viewModel::onTagInputChange,
                label = { Text("Tags") },
                placeholder = { Text("design, reading…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("capture_tags"),
            )
            if (state.tags.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tags.take(5).forEach { tag ->
                        TagChip(text = "#$tag", selected = true, onClick = { viewModel.removeTag(tag) })
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (state.isPrivate) MaterialTheme.colorScheme.primary else muted,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Column {
                        Text(
                            text = "Private",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Encrypted, hidden behind the vault",
                            style = MaterialTheme.typography.labelSmall,
                            color = muted,
                        )
                    }
                }
                Switch(
                    checked = state.isPrivate,
                    onCheckedChange = { viewModel.togglePrivate() },
                    modifier = Modifier.testTag("capture_private"),
                )
            }

            state.error?.let { message ->
                Spacer(Modifier.height(12.dp))
                ErrorBanner(message = message)
            }

            Spacer(Modifier.height(18.dp))
            Button(
                onClick = viewModel::save,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("capture_save"),
            ) {
                if (state.saving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text("Save memory", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
