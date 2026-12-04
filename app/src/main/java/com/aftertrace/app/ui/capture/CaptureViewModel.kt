package com.aftertrace.app.ui.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.data.sync.SyncScheduler
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.usecase.CaptureMemoryUseCase
import com.aftertrace.app.domain.usecase.ShareDraftBuilder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CaptureMode(val label: String, val contentType: ContentType) {
    LINK("Link", ContentType.LINK),
    NOTE("Note", ContentType.NOTE),
    IMAGE("Image", ContentType.IMAGE),
    PDF("PDF", ContentType.PDF),
}

data class CaptureUiState(
    val visible: Boolean = false,
    val mode: CaptureMode = CaptureMode.LINK,
    val url: String = "",
    val title: String = "",
    val text: String = "",
    val tagInput: String = "",
    val tags: List<String> = emptyList(),
    val isPrivate: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
    val savedCount: Int = 0,
    val message: String? = null,
    val draftFromShare: Boolean = false,
)

/**
 * Owns the capture sheet. Validation lives in the use case, not here, so the
 * share receiver and the sheet cannot drift apart.
 */
@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val captureMemory: CaptureMemoryUseCase,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    private val _state = MutableStateFlow(CaptureUiState())
    val state: StateFlow<CaptureUiState> = _state.asStateFlow()

    fun open(prefill: MemoryDraft? = null) {
        _state.update { current ->
            if (prefill == null) {
                current.copy(visible = true, error = null, message = null)
            } else {
                current.copy(
                    visible = true,
                    url = prefill.url.orEmpty(),
                    title = prefill.title,
                    text = prefill.contentText,
                    tags = prefill.tags,
                    isPrivate = prefill.isPrivate,
                    draftFromShare = true,
                    error = null,
                    message = null,
                )
            }
        }
    }

    fun close() {
        _state.update {
            CaptureUiState(visible = false, savedCount = it.savedCount)
        }
    }

    fun setMode(mode: CaptureMode) {
        _state.update { it.copy(mode = mode, error = null) }
    }

    fun onUrlChange(value: String) {
        _state.update { it.copy(url = value, error = null) }
    }

    fun onTitleChange(value: String) {
        _state.update { it.copy(title = value) }
    }

    fun onTextChange(value: String) {
        _state.update {
            it.copy(
                text = value,
                // Suggest tags as the user types, but never overwrite chosen ones.
                tags = if (it.tags.isEmpty() && value.length > 40) {
                    ShareDraftBuilder.suggestTags(value, 3)
                } else {
                    it.tags
                },
            )
        }
    }

    fun onTagInputChange(value: String) {
        if (value.endsWith(",") || value.endsWith(" ")) {
            addTag(value.dropLast(1))
        } else {
            _state.update { it.copy(tagInput = value) }
        }
    }

    fun addTag(raw: String) {
        val tag = raw.trim().lowercase().removePrefix("#").take(30)
        if (tag.isEmpty()) return
        _state.update {
            it.copy(tagInput = "", tags = (it.tags + tag).distinct().take(10))
        }
    }

    fun removeTag(tag: String) {
        _state.update { it.copy(tags = it.tags - tag) }
    }

    fun togglePrivate() {
        _state.update { it.copy(isPrivate = !it.isPrivate) }
    }

    fun save() {
        val current = _state.value
        if (current.saving) return
        _state.update { it.copy(saving = true, error = null) }

        val draft = MemoryDraft(
            url = current.url.takeIf { it.isNotBlank() },
            title = current.title.trim(),
            contentText = current.text.trim(),
            contentType = current.mode.contentType,
            tags = current.tags,
            isPrivate = current.isPrivate,
        )

        viewModelScope.launch {
            captureMemory(draft).fold(
                onSuccess = {
                    syncScheduler.requestImmediateSync()
                    _state.update {
                        it.copy(
                            saving = false,
                            visible = false,
                            savedCount = it.savedCount + 1,
                            message = if (current.isPrivate) "Saved to your vault" else "Saved",
                            url = "",
                            title = "",
                            text = "",
                            tags = emptyList(),
                            tagInput = "",
                            isPrivate = false,
                            draftFromShare = false,
                        )
                    }
                },
                onFailure = { error ->
                    val message = when (error) {
                        is AppFailure.Duplicate -> "Already in your library — opening the existing memory."
                        is AppFailure.InvalidInput -> error.userMessage
                        is AppFailure.Network -> "Saved locally. It will sync when you are back online."
                        else -> error.message ?: "Could not save that"
                    }
                    _state.update { it.copy(saving = false, error = message) }
                },
            )
        }
    }

    fun notify(message: String) {
        _state.update { it.copy(message = message) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }
}
