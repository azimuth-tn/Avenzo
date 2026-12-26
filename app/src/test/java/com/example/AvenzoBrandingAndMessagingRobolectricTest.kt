package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.RestTimerStatus
import com.example.domain.VenBrandSignature
import com.example.domain.VenBrandStyle
import com.example.domain.VenElementTone
import com.example.domain.VenFormat
import com.example.domain.VenLayoutFactory
import com.example.domain.VenProjectJson
import com.example.domain.VenTemplateId
import com.example.domain.WorkoutRecapData
import com.example.recap.VenRenderer
import com.example.timer.RestTimerNotifications
import com.example.ui.components.AvenzoConfirmationDialog
import com.example.ui.components.AvenzoEmptyState
import com.example.ui.components.AvenzoInlineBanner
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.NoticeTone
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.theme.CadenceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AvenzoBrandingAndMessagingRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRecap(): WorkoutRecapData = WorkoutRecapData(
        sessionId = 101L,
        programName = "Lower Power",
        completedDate = CalendarDate.fromEpochMillis(1_735_000_000_000L),
        durationSeconds = 2850,
        completedSets = 15,
        totalSets = 15,
        completedExercises = 5,
        totalExercises = 5,
        totalVolume = 6120.0,
        exerciseHighlights = emptyList(),
        personalRecords = emptyList(),
        achievementHeadline = null
    )

    private fun solidBitmap(width: Int, height: Int, color: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(color)
        }

    private fun luma(color: Int): Float =
        0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)

    @Test
    fun allSixTemplates_resolveDistinctBrandStyles() {
        val styles = VenTemplateId.entries.map { template ->
            VenBrandSignature().resolvedStyle(template)
        }
        assertEquals(
            "Every Ven template must have its own distinct brand signature style",
            VenTemplateId.entries.size,
            styles.toSet().size
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun venRenderer_exportsAllTemplatesAndFormatsWithVisibleBrandSignature() {
        val recap = sampleRecap()
        val darkPhoto = solidBitmap(1080, 1350, Color.rgb(16, 18, 24))
        val whitePhoto = solidBitmap(1080, 1350, Color.rgb(245, 247, 250))

        try {
            for (format in VenFormat.entries) {
                for (template in VenTemplateId.entries) {
                    val base = VenLayoutFactory.createInitialLayout(
                        sessionId = recap.sessionId,
                        format = format,
                        nowMillis = 1_000L
                    )
                    val project = VenLayoutFactory.applyTemplate(
                        current = base,
                        templateId = template,
                        recap = recap,
                        nowMillis = 2_000L
                    ).copy(format = format)

                    // Render on dark backdrop
                    val darkExport = VenRenderer.renderToBitmap(project, recap, "kg", darkPhoto)
                    assertEquals(format.widthPx, darkExport.width)
                    assertEquals(format.heightPx, darkExport.height)
                    assertBrandContrastVisible(
                        bitmap = darkExport,
                        brand = project.brandSignature.normalized(),
                        backgroundLuma = luma(Color.rgb(16, 18, 24)),
                        label = "$template/${format.aspectLabel}/dark"
                    )
                    darkExport.recycle()

                    // Render on bright white backdrop to verify auto-contrast visibility
                    val lightExport = VenRenderer.renderToBitmap(project, recap, "kg", whitePhoto)
                    assertEquals(format.widthPx, lightExport.width)
                    assertEquals(format.heightPx, lightExport.height)
                    assertBrandContrastVisible(
                        bitmap = lightExport,
                        brand = project.brandSignature.normalized(),
                        backgroundLuma = luma(Color.rgb(245, 247, 250)),
                        label = "$template/${format.aspectLabel}/light"
                    )
                    lightExport.recycle()
                }
            }
        } finally {
            darkPhoto.recycle()
            whitePhoto.recycle()
        }
    }

    private fun assertBrandContrastVisible(
        bitmap: Bitmap,
        brand: VenBrandSignature,
        backgroundLuma: Float,
        label: String
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val cx = (brand.xFraction * w).roundToInt()
        val cy = (brand.yFraction * h).roundToInt()
        val left = (cx - 260).coerceAtLeast(0)
        val right = (cx + 260).coerceAtMost(w - 1)
        val top = (cy - 60).coerceAtLeast(0)
        val bottom = (cy + 60).coerceAtMost(h - 1)

        var maxDelta = 0f
        var minL = 255f
        var maxL = 0f
        for (y in top..bottom step 2) {
            for (x in left..right step 2) {
                val p = luma(bitmap.getPixel(x, y))
                if (p < minL) minL = p
                if (p > maxL) maxL = p
                val delta = abs(p - backgroundLuma)
                if (delta > maxDelta) maxDelta = delta
            }
        }
        assertTrue(
            "Expected unmistakable Avenzo brand contrast for $label (maxDelta=$maxDelta, minL=$minL, maxL=$maxL)",
            maxDelta > 110f && (maxL - minL) > 100f
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun venRenderer_autoContrastAdaptsBetweenLightAndDarkPhotos() {
        val recap = sampleRecap()
        val base = VenLayoutFactory.createInitialLayout(
            sessionId = recap.sessionId,
            format = VenFormat.PORTRAIT_4_5,
            nowMillis = 1_000L
        )
        val brand = base.brandSignature.copy(autoContrast = true, tone = VenElementTone.LIGHT)
        val darkPhoto = solidBitmap(1080, 1350, Color.rgb(12, 14, 18))
        val lightPhoto = solidBitmap(1080, 1350, Color.rgb(248, 250, 252))

        try {
            val darkLum = VenRenderer.estimateBrandBackdropLuminance(darkPhoto, base, brand)
            val lightLum = VenRenderer.estimateBrandBackdropLuminance(lightPhoto, base, brand)
            assertTrue("Expected low luminance on dark photo, got $darkLum", darkLum < 0.25f)
            assertTrue("Expected high luminance on white photo, got $lightLum", lightLum > 0.85f)

            val darkPalette = VenRenderer.resolveBrandPalette(brand, darkLum)
            val lightPalette = VenRenderer.resolveBrandPalette(brand, lightLum)
            assertTrue(darkPalette.isDarkBackdrop)
            assertFalse(lightPalette.isDarkBackdrop)
            assertTrue("Dark photo should use bright ink", luma(darkPalette.inkColor) > 200f)
            assertTrue("White photo should use dark ink", luma(lightPalette.inkColor) < 40f)

            // When autoContrast is disabled, explicit tone wins
            val forcedDark = brand.copy(autoContrast = false, tone = VenElementTone.DARK)
            val forcedDarkPalette = VenRenderer.resolveBrandPalette(forcedDark, darkLum)
            assertFalse(forcedDarkPalette.isDarkBackdrop)
        } finally {
            darkPhoto.recycle()
            lightPhoto.recycle()
        }
    }

    @Test
    fun venProjectJson_roundTripsBrandAutoContrastAndStyle_andDecodesLegacyJson() {
        val recap = sampleRecap()
        val original = VenLayoutFactory.createInitialLayout(
            sessionId = recap.sessionId,
            format = VenFormat.PORTRAIT_4_5,
            nowMillis = 1_000L
        ).copy(
            brandSignature = VenBrandSignature(
                xFraction = 0.22f,
                yFraction = 0.89f,
                scale = 1.25f,
                tone = VenElementTone.ACCENT,
                autoContrast = false,
                style = VenBrandStyle.EDITORIAL_SEAL
            )
        )

        val encoded = VenProjectJson.encode(original)
        val decoded = VenProjectJson.decode(encoded)
        assertNotNull(decoded)
        assertFalse(decoded!!.brandSignature.autoContrast)
        assertEquals(VenBrandStyle.EDITORIAL_SEAL, decoded.brandSignature.style)
        assertEquals(1.25f, decoded.brandSignature.scale, 0.001f)

        val legacyJson = """
            {
              "sessionId": 42,
              "projectId": "legacy",
              "designName": "Old Design",
              "format": "STORY_9_16",
              "fitMode": "COVER",
              "brandSignature": {
                "xFraction": 0.5,
                "yFraction": 0.94,
                "scale": 1.0,
                "align": "CENTER",
                "tone": "LIGHT"
              },
              "elements": []
            }
        """.trimIndent()

        val legacyDecoded = VenProjectJson.decode(legacyJson)
        assertNotNull(legacyDecoded)
        assertTrue(
            "Legacy JSON without autoContrast must default to true",
            legacyDecoded!!.brandSignature.autoContrast
        )
        assertNull(
            "Legacy JSON without style must default to null (resolved per template)",
            legacyDecoded.brandSignature.style
        )
    }

    @Test
    fun avenzoConfirmationDialog_rendersAndHandlesCallbacks_inLightAndDarkModes() {
        var confirmed = false
        var dismissed = false

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                AvenzoConfirmationDialog(
                    title = "Delete workout?",
                    message = "This removes the recorded session from your history.",
                    eyebrow = "PERMANENT ACTION",
                    tone = AvenzoMessageTone.DESTRUCTIVE,
                    calloutTitle = "Cannot be undone",
                    calloutText = "All logged sets for this session will be removed.",
                    confirmLabel = "Delete",
                    dismissLabel = "Keep",
                    confirmTestTag = "test_confirm",
                    dismissTestTag = "test_dismiss",
                    onConfirm = { confirmed = true },
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PERMANENT ACTION").assertIsDisplayed()
        composeRule.onNodeWithText("Delete workout?").assertIsDisplayed()
        composeRule.onNodeWithText("Cannot be undone").assertIsDisplayed()
        composeRule.onNodeWithTag("test_confirm").performClick()
        composeRule.onNodeWithTag("test_dismiss").performClick()
        assertTrue(confirmed)
        assertTrue(dismissed)
    }

    @Test
    fun avenzoInlineBannerAndEmptyState_renderAndInvokeActions() {
        var bannerActionClicked = false
        var emptyActionClicked = false

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                androidx.compose.foundation.layout.Column {
                    AvenzoInlineBanner(
                        title = "Exact alarms disabled",
                        message = "Turn on exact alarms for on-time rest alerts.",
                        eyebrow = "REST RELIABILITY",
                        tone = AvenzoMessageTone.WARNING,
                        actionLabel = "Open settings",
                        actionTestTag = "banner_action",
                        onAction = { bannerActionClicked = true }
                    )
                    AvenzoEmptyState(
                        icon = Icons.Rounded.FitnessCenter,
                        eyebrow = "HISTORY",
                        title = "No workouts logged yet",
                        message = "Complete a session to unlock stats and Ven recaps.",
                        actionLabel = "Start workout",
                        actionTestTag = "empty_action",
                        onAction = { emptyActionClicked = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("REST RELIABILITY").assertIsDisplayed()
        composeRule.onNodeWithText("Exact alarms disabled").assertIsDisplayed()
        composeRule.onNodeWithText("No workouts logged yet").assertIsDisplayed()
        composeRule.onNodeWithTag("banner_action").performClick()
        composeRule.onNodeWithTag("empty_action").performClick()
        assertTrue(bannerActionClicked)
        assertTrue(emptyActionClicked)
    }

    @Test
    fun cadenceNotificationHost_displaysTitleDetailAndTriggersAction() {
        var actionTapped = false

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                val hostState = rememberCadenceNotificationHostState()
                LaunchedEffect(Unit) {
                    hostState.show(
                        text = "Set logged",
                        detail = "Bench Press · 100 kg × 6",
                        tone = NoticeTone.SUCCESS,
                        actionLabel = "Undo",
                        durationMillis = 10_000L,
                        onAction = { actionTapped = true }
                    )
                }
                CadenceNotificationHost(hostState = hostState)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cadence_notification_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Set logged").assertIsDisplayed()
        composeRule.onNodeWithText("Bench Press · 100 kg × 6").assertIsDisplayed()
        composeRule.onNodeWithText("Undo").performClick()
        assertTrue(actionTapped)
    }

    @Test
    fun restTimerNotifications_carryAvenzoIdentityAndRequiredActions() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = Shadows.shadowOf(nm)

        val endEpoch = System.currentTimeMillis() + 90_000L
        val running = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Back Squat",
            remainingSeconds = 90,
            isPaused = false,
            sessionId = 7L,
            endEpochMillis = endEpoch
        )
        assertEquals("Rest timer", running.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("AVENZO · Resting", running.extras.getString(Notification.EXTRA_SUB_TEXT))
        assertTrue(running.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(running.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(listOf("Return to Workout", "Skip rest"), running.actions.map { it.title.toString() })

        val paused = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Back Squat",
            remainingSeconds = 45,
            isPaused = true,
            sessionId = 7L,
            endEpochMillis = 0L
        )
        assertTrue(paused.extras.getString(Notification.EXTRA_TITLE)!!.contains("paused", ignoreCase = true))
        assertEquals("AVENZO · Paused", paused.extras.getString(Notification.EXTRA_SUB_TEXT))

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Back Squat",
            sessionId = 7L,
            alarmStatus = RestTimerStatus.ALARM_ACTIVE
        )
        val ringing = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(ringing)
        assertTrue(ringing.extras.getString(Notification.EXTRA_TITLE)!!.contains("AVENZO"))
        assertTrue(ringing.extras.getString(Notification.EXTRA_TITLE)!!.contains("Alarm ringing"))
        assertEquals(listOf("Return to Workout", "Mute Alarm"), ringing.actions.map { it.title.toString() })

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Back Squat",
            sessionId = 7L,
            alarmStatus = RestTimerStatus.ALARM_MUTED
        )
        val muted = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertTrue(muted.extras.getString(Notification.EXTRA_TITLE)!!.contains("AVENZO"))
        assertTrue(muted.extras.getString(Notification.EXTRA_TITLE)!!.contains("muted", ignoreCase = true))
        assertEquals(listOf("Return to Workout"), muted.actions.map { it.title.toString() })

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Back Squat",
            sessionId = 7L,
            alarmStatus = RestTimerStatus.ALARM_AUTO_STOPPED
        )
        val autoStopped = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertEquals("AVENZO · Rest complete", autoStopped.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(listOf("Return to Workout"), autoStopped.actions.map { it.title.toString() })
    }
}
