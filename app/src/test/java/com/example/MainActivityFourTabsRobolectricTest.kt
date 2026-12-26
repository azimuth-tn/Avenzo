package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MainActivityFourTabsRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `bottom navigation shows 3 unified tabs without Museum or standalone History tabs`() {
        composeRule.mainClock.advanceTimeBy(1_600L)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("nav_calendar"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("nav_calendar").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_saved_programs").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        assertTrue(
            "Quote Museum navigation item must be removed",
            composeRule.onAllNodes(hasTestTag("nav_quote_museum")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Museum tab label must be absent",
            composeRule.onAllNodes(hasText("Museum")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Standalone History navigation item must be removed",
            composeRule.onAllNodes(hasTestTag("nav_history")).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Standalone History tab label must be absent",
            composeRule.onAllNodes(hasText("History")).fetchSemanticsNodes().isEmpty()
        )
    }
}
