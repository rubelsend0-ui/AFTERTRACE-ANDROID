package com.aftertrace.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.aftertrace.app.domain.model.ContentType
import com.aftertrace.app.domain.model.Memory
import com.aftertrace.app.ui.components.EmptyState
import com.aftertrace.app.ui.components.MemoryCard
import com.aftertrace.app.ui.theme.AftertraceTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock

@RunWith(AndroidJUnit4::class)
class MemoryCardUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val memory = Memory(
        id = "1",
        clientId = "c1",
        title = "Designing calm interfaces",
        description = "Notes on typography and spacing",
        url = "https://example.com/calm",
        domain = "example.com",
        contentType = ContentType.LINK,
        category = "Design",
        tags = listOf("design"),
    )

    @Test
    fun cardShowsTitleSubtitleAndMetadata() {
        composeRule.setContent {
            AftertraceTheme(darkTheme = true) {
                MemoryCard(memory = memory, onClick = {})
            }
        }
        composeRule.onNodeWithText("Designing calm interfaces").assertIsDisplayed()
        composeRule.onNodeWithText("Notes on typography and spacing").assertIsDisplayed()
        composeRule.onNodeWithText("example.com").assertIsDisplayed()
    }

    @Test
    fun cardIsClickable() {
        var clicked = false
        composeRule.setContent {
            AftertraceTheme(darkTheme = true) {
                MemoryCard(memory = memory, onClick = { clicked = true })
            }
        }
        composeRule.onNodeWithText("Designing calm interfaces").performClick()
        assertTrue(clicked)
    }

    @Test
    fun emptyStateRendersTitleAndAction() {
        var actioned = false
        composeRule.setContent {
            AftertraceTheme(darkTheme = true) {
                EmptyState(
                    icon = Icons.Outlined.Lock,
                    title = "The vault is empty",
                    body = "Capture something private and it lands here.",
                    actionLabel = "Capture privately",
                    onAction = { actioned = true },
                )
            }
        }
        composeRule.onNodeWithText("The vault is empty").assertIsDisplayed()
        composeRule.onNodeWithText("Capture privately").performClick()
        assertTrue(actioned)
    }
}
