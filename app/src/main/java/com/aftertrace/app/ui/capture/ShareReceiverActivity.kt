package com.aftertrace.app.ui.capture

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.aftertrace.app.R
import com.aftertrace.app.data.sync.SyncScheduler
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.usecase.CaptureMemoryUseCase
import com.aftertrace.app.domain.usecase.ShareDraftBuilder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Headless capture target for the Android Sharesheet.
 *
 * It finishes immediately: the user gets a toast, the memory is written to Room,
 * and sync is queued. Nothing is held open, so sharing from another app never
 * feels like a detour.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject lateinit var captureMemory: CaptureMemoryUseCase
    @Inject lateinit var syncScheduler: SyncScheduler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val draft = buildDraft(intent)
        if (draft == null) {
            toast(getString(R.string.share_capture_failed))
            finish()
            return
        }

        lifecycleScope.launch {
            captureMemory(draft).fold(
                onSuccess = {
                    syncScheduler.requestImmediateSync()
                    toast(getString(R.string.share_capture_done))
                },
                onFailure = { error ->
                    val message = when (error) {
                        is com.aftertrace.app.core.common.AppFailure.Duplicate ->
                            "Already saved to AFTERTRACE"
                        else -> getString(R.string.share_capture_failed)
                    }
                    toast(message)
                },
            )
            finish()
        }
    }

    private fun buildDraft(intent: Intent?): MemoryDraft? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_SEND -> when {
                intent.type?.startsWith("image/") == true -> {
                    val uri = intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                    ShareDraftBuilder.fromSharedImage(uri?.toString(), intent.getStringExtra(Intent.EXTRA_TEXT))
                }
                intent.type == "application/pdf" -> {
                    val uri = intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                    ShareDraftBuilder.fromSharedPdf(uri?.toString(), intent.getStringExtra(Intent.EXTRA_SUBJECT))
                }
                else -> ShareDraftBuilder.fromSharedText(
                    intent.getStringExtra(Intent.EXTRA_TEXT),
                    intent.getStringExtra(Intent.EXTRA_SUBJECT),
                )
            }
            Intent.ACTION_PROCESS_TEXT -> ShareDraftBuilder.fromSharedText(
                intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString(),
            )
            else -> null
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
