package com.aftertrace.app

import com.aftertrace.app.core.common.AppFailure
import com.aftertrace.app.data.sync.SyncScheduler
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.domain.model.MemoryDraft
import com.aftertrace.app.domain.usecase.CaptureMemoryUseCase
import com.aftertrace.app.ui.capture.CaptureMode
import com.aftertrace.app.ui.capture.CaptureViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val captureMemory = mockk<CaptureMemoryUseCase>()
    private val scheduler = mockk<SyncScheduler>(relaxed = true)

    private lateinit var viewModel: CaptureViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = CaptureViewModel(captureMemory, scheduler)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun memory(title: String = "Saved") = Memory(
        id = "id-1",
        clientId = "client-1",
        title = title,
    )

    @Test
    fun `saving a valid link closes the sheet and requests sync`() = runTest(dispatcher) {
        coEvery { captureMemory(any()) } returns Result.success(memory())
        viewModel.open()
        viewModel.onUrlChange("https://example.com/a")
        viewModel.save()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.visible)
        assertEquals(1, viewModel.state.value.savedCount)
        verify(exactly = 1) { scheduler.requestImmediateSync() }
    }

    @Test
    fun `duplicate shows a message and keeps the sheet open`() = runTest(dispatcher) {
        coEvery { captureMemory(any()) } returns Result.failure(AppFailure.Duplicate("existing"))
        viewModel.open()
        viewModel.onUrlChange("https://example.com/a")
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.visible)
        assertTrue(state.error!!.contains("Already in your library"))
        assertFalse(state.saving)
    }

    @Test
    fun `offline capture reports local success`() = runTest(dispatcher) {
        coEvery { captureMemory(any()) } returns Result.failure(AppFailure.Network())
        viewModel.open()
        viewModel.onTextChange("a thought")
        viewModel.setMode(CaptureMode.NOTE)
        viewModel.save()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.error!!.contains("Saved locally"))
    }

    @Test
    fun `tags are deduplicated and trimmed`() = runTest(dispatcher) {
        viewModel.open()
        viewModel.addTag("  Design ")
        viewModel.addTag("design")
        viewModel.addTag("#Kotlin")
        assertEquals(listOf("design", "kotlin"), viewModel.state.value.tags)
    }

    @Test
    fun `private flag is passed to the use case`() = runTest(dispatcher) {
        coEvery { captureMemory(any()) } returns Result.success(memory())
        viewModel.open()
        viewModel.onTextChange("secret")
        viewModel.togglePrivate()
        viewModel.save()
        advanceUntilIdle()
        coVerify { captureMemory(match { it.isPrivate }) }
    }

    @Test
    fun `close resets the form`() = runTest(dispatcher) {
        viewModel.open(MemoryDraft(url = "https://x.example.com", title = "From share"))
        viewModel.close()
        val state = viewModel.state.value
        assertFalse(state.visible)
        assertEquals("", state.url)
    }
}
