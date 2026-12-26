package com.example

import android.app.Activity
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.domain.AppThemeMode
import com.example.domain.ExerciseSuggestion
import com.example.domain.MachineSetting
import com.example.domain.ProgramSetItem
import com.example.ui.editor.ExerciseEditorSheet
import com.example.ui.theme.CadenceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ExerciseEditorScrollAndInsetsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleSuggestions = listOf(
        ExerciseSuggestion(1L, "Incline Bench Press", "Chest", false),
        ExerciseSuggestion(2L, "Cable Chest Fly", "Chest", false),
        ExerciseSuggestion(3L, "Lat Pulldown", "Back", false),
        ExerciseSuggestion(4L, "Seated Cable Row", "Back", false),
        ExerciseSuggestion(5L, "Barbell Squat", "Legs", false),
        ExerciseSuggestion(6L, "Romanian Deadlift", "Legs", false),
        ExerciseSuggestion(7L, "Overhead Press", "Shoulders", false),
        ExerciseSuggestion(8L, "Bicep Curl", "Arms", false)
    )

    private fun dispatchSimulatedInsets(
        targetView: View,
        statusBarPx: Int,
        navBarPx: Int,
        imePx: Int = 0
    ) {
        val activity = targetView.context as? Activity
        activity?.window?.let { win ->
            WindowCompat.setDecorFitsSystemWindows(win, false)
        }
        val effectiveBottomPx = maxOf(navBarPx, imePx)
        val simulatedInsets = WindowInsetsCompat.Builder()
            .setInsets(
                WindowInsetsCompat.Type.systemBars(),
                Insets.of(0, statusBarPx, 0, navBarPx)
            )
            .setInsets(
                WindowInsetsCompat.Type.statusBars(),
                Insets.of(0, statusBarPx, 0, 0)
            )
            .setInsets(
                WindowInsetsCompat.Type.navigationBars(),
                Insets.of(0, 0, 0, navBarPx)
            )
            .setInsets(
                WindowInsetsCompat.Type.tappableElement(),
                Insets.of(0, statusBarPx, 0, navBarPx)
            )
            .setInsets(
                WindowInsetsCompat.Type.ime(),
                Insets.of(0, 0, 0, imePx)
            )
            .setInsets(
                WindowInsetsCompat.Type.displayCutout(),
                Insets.of(0, statusBarPx, 0, 0)
            )
            .setVisible(WindowInsetsCompat.Type.ime(), imePx > 0)
            .build()
        val contentRoot = activity?.findViewById<View>(android.R.id.content)
        val dispatchTarget = (targetView.parent as? View) ?: targetView
        if (contentRoot != null) {
            ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { _, _ ->
                ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
                simulatedInsets
            }
            ViewCompat.requestApplyInsets(contentRoot)
        }
        ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
        ViewCompat.dispatchApplyWindowInsets(targetView, simulatedInsets)
        assertTrue(effectiveBottomPx >= navBarPx)
    }

    @Test
    fun `3-button navigation bar keeps Save button strictly above nav bar and allows vertical scrolling`() {
        val statusBarPx = 96
        val navBarPx = 144

        composeRule.setContent {
            val view = LocalView.current
            LaunchedEffect(view) {
                dispatchSimulatedInsets(view, statusBarPx = statusBarPx, navBarPx = navBarPx)
            }
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("editor_host_root")
                ) {
                    ExerciseEditorSheet(
                        editingExercise = null,
                        suggestions = sampleSuggestions,
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        val rootBounds = composeRule.onNodeWithTag("editor_host_root").getUnclippedBoundsInRoot()
        val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
        val sheetBounds = composeRule.onNodeWithTag("exercise_editor_sheet").getUnclippedBoundsInRoot()
        val sheetTopPx = with(composeRule.density) { sheetBounds.top.toPx() }
        val saveBounds = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
        val saveBottomPx = with(composeRule.density) { saveBounds.bottom.toPx() }
        val footerBounds = composeRule.onNodeWithTag("exercise_editor_footer").getUnclippedBoundsInRoot()
        val footerTopPx = with(composeRule.density) { footerBounds.top.toPx() }

        assertTrue(
            "Sheet top ($sheetTopPx) must stay below status bar ($statusBarPx)",
            sheetTopPx >= statusBarPx - 1f
        )
        assertTrue(
            "Save button bottom ($saveBottomPx) must stay strictly above 3-button nav bar (${rootBottomPx - navBarPx})",
            saveBottomPx <= rootBottomPx - navBarPx + 1f
        )

        // Scroll vertically via real swipe gesture to reach Rest between sets and Machine settings
        composeRule.onNodeWithTag("exercise_editor_scroll_container").performTouchInput {
            swipeUp(
                startY = bottom - 40f,
                endY = top + 40f
            )
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_machine_setting_button").performScrollTo().assertIsDisplayed()
        val machineBtnBounds = composeRule.onNodeWithTag("add_machine_setting_button").getUnclippedBoundsInRoot()
        val machineBtnBottomPx = with(composeRule.density) { machineBtnBounds.bottom.toPx() }
        assertTrue(
            "Scrolled bottom control ($machineBtnBottomPx) must be visible above pinned footer ($footerTopPx)",
            machineBtnBottomPx <= footerTopPx + 2f
        )

        // Save button stays pinned at the exact same position after scrolling
        val saveBoundsAfter = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
        assertEquals(saveBounds.top.value, saveBoundsAfter.top.value, 1f)
        assertEquals(saveBounds.bottom.value, saveBoundsAfter.bottom.value, 1f)
    }

    @Test
    fun `gesture navigation bar keeps Save button strictly above gesture pill`() {
        val statusBarPx = 96
        val gestureBarPx = 72

        composeRule.setContent {
            val view = LocalView.current
            LaunchedEffect(view) {
                dispatchSimulatedInsets(view, statusBarPx = statusBarPx, navBarPx = gestureBarPx)
            }
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("editor_host_root")
                ) {
                    ExerciseEditorSheet(
                        editingExercise = null,
                        suggestions = sampleSuggestions,
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        val rootBounds = composeRule.onNodeWithTag("editor_host_root").getUnclippedBoundsInRoot()
        val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
        val saveBounds = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
        val saveBottomPx = with(composeRule.density) { saveBounds.bottom.toPx() }

        assertTrue(
            "Save button bottom ($saveBottomPx) must stay above gesture bar (${rootBottomPx - gestureBarPx})",
            saveBottomPx <= rootBottomPx - gestureBarPx + 1f
        )
    }

    @Test
    fun `open keyboard IME pushes Save button above keyboard and keeps form scrollable`() {
        val statusBarPx = 96
        val navBarPx = 144
        val imeHeightPx = 840

        composeRule.setContent {
            val view = LocalView.current
            LaunchedEffect(view) {
                dispatchSimulatedInsets(
                    targetView = view,
                    statusBarPx = statusBarPx,
                    navBarPx = navBarPx,
                    imePx = imeHeightPx
                )
            }
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("editor_host_root")
                ) {
                    ExerciseEditorSheet(
                        editingExercise = null,
                        suggestions = sampleSuggestions,
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        val rootBounds = composeRule.onNodeWithTag("editor_host_root").getUnclippedBoundsInRoot()
        val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
        val saveBounds = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
        val saveBottomPx = with(composeRule.density) { saveBounds.bottom.toPx() }
        val footerBounds = composeRule.onNodeWithTag("exercise_editor_footer").getUnclippedBoundsInRoot()
        val footerTopPx = with(composeRule.density) { footerBounds.top.toPx() }

        assertTrue(
            "Save button bottom ($saveBottomPx) must sit above open keyboard IME (${rootBottomPx - imeHeightPx})",
            saveBottomPx <= rootBottomPx - imeHeightPx + 1f
        )

        // Form must still scroll cleanly down to rest & machine settings with keyboard open
        composeRule.onNodeWithTag("exercise_auto_rest_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("add_machine_setting_button").performScrollTo().assertIsDisplayed()
        val machineBounds = composeRule.onNodeWithTag("add_machine_setting_button").getUnclippedBoundsInRoot()
        val machineBottomPx = with(composeRule.density) { machineBounds.bottom.toPx() }
        assertTrue(
            "Bottom control ($machineBottomPx) must scroll fully above footer ($footerTopPx) when IME is open",
            machineBottomPx <= footerTopPx + 2f
        )
    }

    @Test
    fun `adding many sets extends scroll content while preserving state and saving all sets`() {
        val statusBarPx = 96
        val navBarPx = 144
        var savedName: String? = null
        var savedSets: List<ProgramSetItem> = emptyList()
        var savedMachineSettings: List<MachineSetting> = emptyList()
        var savedAutoRest = false
        var dismissed = false

        composeRule.setContent {
            val view = LocalView.current
            LaunchedEffect(view) {
                dispatchSimulatedInsets(view, statusBarPx = statusBarPx, navBarPx = navBarPx)
            }
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("editor_host_root")
                ) {
                    ExerciseEditorSheet(
                        editingExercise = null,
                        suggestions = sampleSuggestions,
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = { dismissed = true },
                        onSave = { name, _, _, sets, machine, _, autoRest, _, _ ->
                            savedName = name
                            savedSets = sets
                            savedMachineSettings = machine
                            savedAutoRest = autoRest
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Enter custom exercise name
        composeRule.onNodeWithTag("exercise_name_input").performTextInput("Bulgarian Split Squat")
        composeRule.waitForIdle()

        // Add 6 more sets (default 3 + 6 = 9 sets)
        composeRule.onNodeWithTag("add_set_sheet_button").performScrollTo().assertIsDisplayed()
        repeat(6) {
            composeRule.onNodeWithTag("add_set_sheet_button").performClick()
        }
        composeRule.waitForIdle()

        // Scroll to auto rest & toggle it on
        composeRule.onNodeWithTag("exercise_auto_rest_switch").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Scroll down to machine settings button & add a setting
        composeRule.onNodeWithTag("add_machine_setting_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Machine settings (1/3)").performScrollTo().assertIsDisplayed()

        // Confirm Save button stayed above the nav bar and clickable
        val rootBounds = composeRule.onNodeWithTag("editor_host_root").getUnclippedBoundsInRoot()
        val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
        val saveBounds = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
        val saveBottomPx = with(composeRule.density) { saveBounds.bottom.toPx() }

        assertTrue(
            "Save button bottom ($saveBottomPx) must stay above nav bar (${rootBottomPx - navBarPx}) with 9 sets + rest + machine settings",
            saveBottomPx <= rootBottomPx - navBarPx + 1f
        )

        // Confirm outside tap in scrim area does NOT dismiss
        composeRule.onNodeWithTag("editor_host_root").performTouchInput {
            down(Offset(width / 2f, 20f))
            up()
        }
        composeRule.waitForIdle()
        assertFalse(dismissed)

        composeRule.onNodeWithTag("save_exercise_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("Bulgarian Split Squat", savedName)
        assertEquals(9, savedSets.size)
        assertTrue(savedAutoRest)
        assertEquals(1, savedMachineSettings.size)
        assertFalse(dismissed)

        // Verify close X button meets >= 48.dp touch target
        val closeBounds = composeRule.onNodeWithTag("exercise_editor_close_button").getUnclippedBoundsInRoot()
        assertTrue((closeBounds.right - closeBounds.left) >= 48.dp - 0.5.dp)
        assertTrue((closeBounds.bottom - closeBounds.top) >= 48.dp - 0.5.dp)
    }
}
