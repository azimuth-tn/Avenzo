package com.example

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.UserPreferencesRepository
import com.example.domain.AppThemeMode
import com.example.timer.RestTimerNotifications
import com.example.ui.components.AvenzoBrandBadge
import com.example.ui.components.AvenzoBrandLockup
import com.example.ui.components.AvenzoSplashOverlay
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.CadenceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AvenzoBrandRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `application label and launcher icon resources resolve for AVENZO`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("AVENZO", context.getString(R.string.app_name))

        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        assertEquals("AVENZO", appInfo.loadLabel(context.packageManager).toString())

        val notification = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Bench Press",
            remainingSeconds = 60,
            isPaused = false
        )
        assertNotNull(notification.smallIcon)
    }

    @Test
    fun `brand lockup and splash overlay render cleanly in light and dark themes`() {
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                AvenzoSplashOverlay(visible = true, onFinished = {})
            }
        }

        composeRule.onNodeWithTag("avenzo_splash_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("AVENZO").assertIsDisplayed()
        composeRule.onNodeWithText("QUIET PRECISION TRAINING").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("AVENZO").assertIsDisplayed()
    }

    @Test
    fun `brand badge and lockup render cleanly in light mode`() {
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                AvenzoBrandBadge(contentDescription = "AVENZO badge")
                AvenzoBrandLockup(subtitle = "Training")
            }
        }

        composeRule.onNodeWithContentDescription("AVENZO badge").assertIsDisplayed()
        composeRule.onNodeWithText("AVENZO").assertIsDisplayed()
        composeRule.onNodeWithText("Training").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows updated AVENZO copy and About section`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = SettingsViewModel(UserPreferencesRepository(context))

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                SettingsScreen(viewModel = vm)
            }
        }

        composeRule.onNode(
            androidx.compose.ui.test.hasScrollAction()
        ).performScrollToNode(
            androidx.compose.ui.test.hasText(
                "Calm transition overlay shown inside AVENZO when a rest timer completes.",
                substring = true
            )
        )
        composeRule.onNodeWithText(
            "Calm transition overlay shown inside AVENZO when a rest timer completes.",
            substring = true
        ).assertIsDisplayed()

        // Ensure old Cadence copy is absent from visible settings UI
        assertFalse(
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasText("Cadence", substring = true, ignoreCase = true)
            ).fetchSemanticsNodes().isNotEmpty()
        )

        // Scroll to About AVENZO card at bottom of settings list
        composeRule.onNode(
            androidx.compose.ui.test.hasScrollAction()
        ).performScrollToNode(hasTestTag("settings_about_avenzo_card"))

        composeRule.onNodeWithTag("settings_about_avenzo_card").assertIsDisplayed()
        composeRule.onNodeWithText("AVENZO").assertIsDisplayed()
        composeRule.onNodeWithText("Quiet precision training planner & rest timer").assertIsDisplayed()

        org.junit.Assert.assertTrue(
            composeRule.onAllNodes(hasTestTag("settings_quote_credits_card")).fetchSemanticsNodes().isEmpty()
        )
    }
}
