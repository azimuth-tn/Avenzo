package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.RecapExerciseHighlight
import com.example.domain.VenElementKind
import com.example.domain.VenElementTone
import com.example.domain.VenFormat
import com.example.domain.VenLayoutFactory
import com.example.domain.VenPhotoConstraints
import com.example.domain.VenPhotoFitMode
import com.example.domain.VenProjectJson
import com.example.domain.VenTemplateId
import com.example.domain.WorkoutRecapData
import com.example.recap.VenProjectStore
import com.example.recap.VenRenderer
import com.example.ui.history.HistoryDetailScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.theme.CadenceTheme
import com.example.ui.ven.VenEditorScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VenImprovementsAndQuoteRuleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleRecap(sessionId: Long = 77L, volume: Double? = 4320.0): WorkoutRecapData =
        WorkoutRecapData(
            sessionId = sessionId,
            programName = "Upper Strength",
            completedDate = CalendarDate.fromEpochMillis(1_735_000_000_000L),
            durationSeconds = 3420,
            completedSets = 12,
            totalSets = 12,
            completedExercises = 4,
            totalExercises = 4,
            totalVolume = volume,
            exerciseHighlights = listOf(
                RecapExerciseHighlight("Bench Press", 3, 100.0, 6, false, 1800.0, false),
                RecapExerciseHighlight("Weighted Row", 3, 80.0, 8, false, 1920.0, false)
            ),
            personalRecords = emptyList(),
            achievementHeadline = null
        )

    private fun createInMemoryRepo(): Pair<CadenceDatabase, WorkoutRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = WorkoutRepository(db, db.workoutDao(), prefs)
        return db to repo
    }

    @Test
    fun allSixVenTemplates_applyExactElementSets_omitUnavailableStats_andPreservePhoto() {
        val recap = sampleRecap()
        val recapWithoutPr = recap.copy(personalRecords = emptyList())
        val initial = VenLayoutFactory.createInitialLayout(
            sessionId = recap.sessionId,
            photoUriString = "file:///tmp/gym_shot.jpg",
            format = VenFormat.STORY_9_16
        ).copy(photoScale = 1.6f, photoOffsetX = 0.25f, photoOffsetY = -0.15f)

        // Seed extra manually added element that is NOT in MINIMAL or PHOTO_FIRST
        val polluted = initial.copy(
            elements = initial.elements + com.example.domain.VenElement(
                id = "manual_extra_ex",
                kind = VenElementKind.EXERCISES
            )
        )

        val fingerprints = VenTemplateId.entries.map { template ->
            val applied = VenLayoutFactory.applyTemplate(polluted, template, recap)
            assertEquals("Must preserve photo URI", "file:///tmp/gym_shot.jpg", applied.photoUriString)
            assertEquals("Must preserve photoScale", 1.6f, applied.photoScale, 0.001f)
            assertEquals("Must preserve photoOffsetX", 0.25f, applied.photoOffsetX, 0.001f)
            assertEquals("Must preserve photoOffsetY", -0.15f, applied.photoOffsetY, 0.001f)
            assertEquals("Must preserve fitMode", initial.fitMode, applied.fitMode)
            assertEquals("Must record selected templateId", template, applied.templateId)

            val expectedKinds = VenLayoutFactory.definedKindsForTemplate(
                template,
                com.example.domain.VenMetricResolver.availableKinds(recap)
            )
            val actualKinds = applied.elements.map { it.kind }
            assertEquals("Template $template must apply EXACT element set (removing extras and adding missing)", expectedKinds, actualKinds)
            assertEquals("Template $template must never duplicate elements", actualKinds.size, actualKinds.toSet().size)

            // Switching to a template when PR is unavailable must omit unavailable stats cleanly
            val withoutPr = VenLayoutFactory.applyTemplate(applied, template, recapWithoutPr)
            assertFalse("Template $template must omit PR when unavailable", withoutPr.elements.any { it.kind == VenElementKind.PR })

            val squareApplied = VenLayoutFactory.applyTemplate(
                applied.copy(format = VenFormat.SQUARE_1_1),
                template,
                recap
            )
            assertEquals(VenFormat.SQUARE_1_1, squareApplied.format)

            // Build structural signature proving templates aren't clones
            applied.elements.joinToString("|") {
                "${it.kind}:${"%.2f".format(it.xFraction)},${"%.2f".format(it.yFraction)},${"%.2f".format(it.scale)},${it.style},${it.tone}"
            } + "@${"%.2f".format(applied.brandSignature.xFraction)},${"%.2f".format(applied.brandSignature.yFraction)}"
        }

        assertEquals(
            "All 6 Ven templates must produce distinct visual compositions",
            VenTemplateId.entries.size,
            fingerprints.toSet().size
        )

        // Verify manually removed element is restored when re-applying a template containing it
        val stripped = VenLayoutFactory.applyTemplate(initial, VenTemplateId.STATS_FOCUS, recap).let {
            it.copy(elements = it.elements.filterNot { el -> el.kind == VenElementKind.COMPLETED_SETS })
        }
        assertFalse(stripped.elements.any { it.kind == VenElementKind.COMPLETED_SETS })
        val reapplied = VenLayoutFactory.applyTemplate(stripped, VenTemplateId.STATS_FOCUS, recap)
        assertTrue(
            "Re-applying STATS_FOCUS must restore COMPLETED_SETS",
            reapplied.elements.any { it.kind == VenElementKind.COMPLETED_SETS }
        )
    }

    @Test
    fun photoTransformMatrix_supportsZoomOutAndZoomInAndRoundTripsJson() {
        val mOut = VenRenderer.computePhotoDrawMatrix(
            photoWidth = 4000f,
            photoHeight = 3000f,
            targetWidth = 1080f,
            targetHeight = 1920f,
            fitMode = VenPhotoFitMode.COVER,
            photoScale = VenPhotoConstraints.MIN_SCALE,
            photoOffsetX = 0.4f,
            photoOffsetY = -0.3f
        )
        val mDefault = VenRenderer.computePhotoDrawMatrix(
            photoWidth = 4000f,
            photoHeight = 3000f,
            targetWidth = 1080f,
            targetHeight = 1920f,
            fitMode = VenPhotoFitMode.COVER,
            photoScale = 1.0f,
            photoOffsetX = 0f,
            photoOffsetY = 0f
        )
        val outVals = FloatArray(9)
        val defVals = FloatArray(9)
        mOut.getValues(outVals)
        mDefault.getValues(defVals)
        assertTrue("Zoom-out scale must be strictly smaller than 1.0x fill scale", outVals[0] < defVals[0])

        val project = VenLayoutFactory.createInitialLayout(99L).copy(
            photoScale = 0.55f,
            photoOffsetX = 0.85f,
            photoOffsetY = -0.6f,
            templateId = VenTemplateId.ATHLETIC
        )
        val decoded = VenProjectJson.decode(VenProjectJson.encode(project))
        assertNotNull(decoded)
        assertEquals(0.55f, decoded!!.photoScale, 0.001f)
        assertEquals(0.85f, decoded.photoOffsetX, 0.001f)
        assertEquals(-0.6f, decoded.photoOffsetY, 0.001f)
        assertEquals(VenTemplateId.ATHLETIC, decoded.templateId)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun venRenderer_drawsAvenzoBrandSignatureAcrossAllTemplatesAndFormats() {
        val recap = sampleRecap()
        val solidBg = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 24, 30))
        }

        VenTemplateId.entries.forEach { template ->
            val baseProject = VenLayoutFactory.createInitialLayout(recap.sessionId).copy(
                elements = emptyList(),
                format = VenFormat.PORTRAIT_4_5
            )
            val templated = VenLayoutFactory.applyTemplate(
                current = baseProject,
                templateId = template,
                recap = recap
            )
            val project = templated.copy(
                elements = emptyList(),
                brandSignature = templated.brandSignature.copy(tone = VenElementTone.LIGHT)
            )

            val rendered = VenRenderer.renderToBitmap(project, recap, "kg", solidBg)
            assertEquals(1080, rendered.width)
            assertEquals(1350, rendered.height)

            // Robolectric software Canvas renders real pixels into Bitmap; verify non-uniform
            // contrast change (mark + wordmark drawn) in the brand signature band.
            val cy = (project.brandSignature.yFraction * rendered.height).toInt().coerceIn(40, rendered.height - 40)
            var minLuma = 255
            var maxLuma = 0
            for (x in 0 until rendered.width step 2) {
                for (y in (cy - 36).coerceAtLeast(0)..(cy + 36).coerceAtMost(rendered.height - 1) step 2) {
                    val p = rendered.getPixel(x, y)
                    val luma = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
                    if (luma < minLuma) minLuma = luma
                    if (luma > maxLuma) maxLuma = luma
                }
            }
            assertTrue(
                "Expected real AVENZO brand signature pixels on template $template (minLuma=$minLuma, maxLuma=$maxLuma, cy=$cy)",
                maxLuma > 180 && (maxLuma - minLuma) > 120
            )
        }
    }

    @Test
    fun venProjectStore_persistsMultipleIndependentDesignsPerSessionOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sid = System.nanoTime()
        val p1 = VenLayoutFactory.createInitialLayout(
            sessionId = sid,
            projectId = "design_a_${UUID.randomUUID().toString().take(6)}",
            designName = "Design 1"
        ).copy(templateId = VenTemplateId.EDITORIAL)
        val p2 = VenLayoutFactory.createInitialLayout(
            sessionId = sid,
            projectId = "design_b_${UUID.randomUUID().toString().take(6)}",
            designName = "Design 2"
        ).copy(templateId = VenTemplateId.PHOTO_FIRST, format = VenFormat.SQUARE_1_1)

        VenProjectStore.saveProject(context, p1)
        VenProjectStore.saveProject(context, p2)

        val listed = VenProjectStore.listProjectsForSession(context, sid)
        assertEquals(2, listed.size)
        assertNotEquals(listed[0].projectId, listed[1].projectId)
        assertEquals(VenTemplateId.EDITORIAL, VenProjectStore.loadProject(context, sid, p1.projectId)?.templateId)
        assertEquals(VenTemplateId.PHOTO_FIRST, VenProjectStore.loadProject(context, sid, p2.projectId)?.templateId)
    }

    @Test
    fun historyDetailScreen_showsCreateVenActionAndInvokesWithHistoricalSessionId() {
        val (db, repo) = createInMemoryRepo()
        try {
            val sessionId = runBlocking {
                val progId = (repo.createProgram(CalendarDate.today(), "Old Leg Day") as ScheduleActionResult.Success).programId
                repo.saveExercise(
                    ProgramExerciseItem(
                        id = 0,
                        programId = progId,
                        exerciseName = "Back Squat",
                        muscleGroup = "Legs",
                        sortOrder = 0,
                        isDropset = false,
                        supersetGroupId = null,
                        plannedSets = 2,
                        plannedReps = 5,
                        plannedWeight = 120.0,
                        restSeconds = 120,
                        sets = listOf(
                            ProgramSetItem(setIndex = 0, plannedWeight = 120.0, plannedReps = 5),
                            ProgramSetItem(setIndex = 1, plannedWeight = 120.0, plannedReps = 5)
                        ),
                        machineSettings = emptyList()
                    )
                )
                val sid = repo.startOrResumeSessionForProgram(progId)!!
                val detail = repo.observeSessionById(sid).first()!!
                detail.exercises.first().sets.forEach { s ->
                    repo.updateSetRecord(s.id, 125.0, 5, isCompleted = true)
                }
                repo.completeSession(sid)
                sid
            }

            var openedVenSessionId = -1L
            val vm = HistoryViewModel(repo)
            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                    HistoryDetailScreen(
                        sessionId = sessionId,
                        viewModel = vm,
                        onNavigateBack = {},
                        onCreateVen = { id -> openedVenSessionId = id }
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("history_detail_create_ven_button")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("history_detail_create_ven_button").performClick()
            assertEquals(sessionId, openedVenSessionId)
        } finally {
            db.close()
        }
    }

    @Test
    fun venEditorScreen_lightTheme_switchesModes_templates_andTogglesElements() {
        val recap = sampleRecap(sessionId = 900123L)
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                VenEditorScreen(
                    recap = recap,
                    weightUnit = "kg",
                    onExit = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("ven_skip_photo_button")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ven_skip_photo_button").performClick()
        composeRule.waitForIdle()

        // Verify mandatory brand signature and mode toggle appear
        composeRule.onNodeWithTag("ven_brand_signature").assertIsDisplayed()
        composeRule.onNodeWithTag("ven_mode_element_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ven_mode_photo_button").assertIsDisplayed()

        // Switch to Photo Mode (Element dock hides so canvas stays spacious & uncluttered)
        composeRule.onNodeWithTag("ven_mode_photo_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_photo_controls_strip").assertIsDisplayed()
        assertTrue(
            "Photo mode should hide Element dock to keep canvas unobstructed",
            composeRule.onAllNodes(hasTestTag("ven_templates_button")).fetchSemanticsNodes().isEmpty()
        )

        // Switch back to Element Mode
        composeRule.onNodeWithTag("ven_mode_element_button").performClick()
        composeRule.waitForIdle()

        // Open Templates modal and apply Athletic template (exact element set includes Completed Sets)
        composeRule.onNodeWithTag("ven_templates_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_template_card_athletic").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ven_template_card_athletic").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_element_completed_sets").assertExists()

        // Switch to Minimal template (exact element set MUST remove Completed Sets & Title)
        composeRule.onNodeWithTag("ven_templates_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_template_card_minimal").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(
            composeRule.onAllNodes(hasTestTag("ven_element_completed_sets")).fetchSemanticsNodes().isNotEmpty()
        )
        assertFalse(
            composeRule.onAllNodes(hasTestTag("ven_element_title")).fetchSemanticsNodes().isNotEmpty()
        )

        // Re-open Templates modal and verify Return to Original Layout works
        composeRule.onNodeWithTag("ven_templates_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_restore_original_layout_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_element_title").assertExists()

        // Open Elements selector, toggle Completed Sets ON then OFF
        composeRule.onNodeWithTag("ven_add_element_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_add_kind_completed_sets").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ven_element_completed_sets").assertExists()

        composeRule.onNodeWithTag("ven_add_kind_completed_sets").performClick()
        composeRule.waitForIdle()
        assertFalse(
            composeRule.onAllNodes(hasTestTag("ven_element_completed_sets")).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun venProjectStore_persistLocalPhoto_returnsUniqueUriOnReplacement_andKeepsOldPhotoOnFailure() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sid = System.nanoTime()

        val firstSource = File(context.cacheDir, "src_red_${UUID.randomUUID().toString().take(6)}.png")
        val secondSource = File(context.cacheDir, "src_blue_${UUID.randomUUID().toString().take(6)}.png")
        val bmp1 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val bmp2 = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        FileOutputStream(firstSource).use { bmp1.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(secondSource).use { bmp2.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val uri1 = VenProjectStore.persistLocalPhoto(context, sid, Uri.fromFile(firstSource), "p1")
        assertNotNull(uri1)
        val file1 = File(uri1!!.path!!)
        assertTrue(file1.exists())

        val uri2 = VenProjectStore.persistLocalPhoto(
            context = context,
            sessionId = sid,
            sourceUri = Uri.fromFile(secondSource),
            projectId = "p1",
            previousPhotoUriString = uri1.toString()
        )
        assertNotNull(uri2)
        assertNotEquals("Replacement photo MUST produce a new unique URI so Compose reloads immediately", uri1.toString(), uri2.toString())
        assertTrue("Previous photo file should remain intact for Undo", file1.exists())
        assertTrue("New photo file must exist", File(uri2!!.path!!).exists())

        // Failed replacement must return null and leave previous photo intact
        val badUri = Uri.fromFile(File(context.cacheDir, "does_not_exist_${System.nanoTime()}.png"))
        val failed = VenProjectStore.persistLocalPhoto(
            context = context,
            sessionId = sid,
            sourceUri = badUri,
            projectId = "p1",
            previousPhotoUriString = uri2.toString()
        )
        assertNull(failed)
        assertTrue("Existing photo must remain intact when replacement fails", File(uri2.path!!).exists())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun venEditorScreen_photoModeShowsChangePhoto_neverAddPhoto_whenPhotoExists_darkTheme() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sid = 900777L
        runBlocking {
            val src = File(context.cacheDir, "ven_existing_${UUID.randomUUID().toString().take(6)}.png")
            val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40, 80, 120)) }
            FileOutputStream(src).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val localUri = VenProjectStore.persistLocalPhoto(context, sid, Uri.fromFile(src))!!

            val project = VenLayoutFactory.createInitialLayout(
                sessionId = sid,
                photoUriString = localUri.toString(),
                format = VenFormat.STORY_9_16
            )
            VenProjectStore.saveProject(context, project)
        }

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                VenEditorScreen(
                    recap = sampleRecap(sessionId = sid),
                    weightUnit = "kg",
                    onExit = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("ven_mode_photo_button")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ven_mode_photo_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ven_photo_controls_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("ven_photo_replace_button").assertIsDisplayed()
        composeRule.onNodeWithText("Change Photo", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(
            "Photo mode must NOT show redundant Add Photo button when a photo already exists",
            composeRule.onAllNodesWithText("Add Photo", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("ven_photo_fit_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("ven_reset_crop_button").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp", sdk = [36])
    fun venEditorScreen_shareButton_staysSingleLineOnCompact320dpScreen() {
        val recap = sampleRecap(sessionId = 900320L)
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                VenEditorScreen(
                    recap = recap,
                    weightUnit = "kg",
                    onExit = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("ven_skip_photo_button")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ven_skip_photo_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ven_share_button").assertIsDisplayed()
        val textNode = composeRule.onNode(hasText("Share"), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        val action = textNode.config[SemanticsActions.GetTextLayoutResult].action
        action?.invoke(results)
        assertTrue("Expected TextLayoutResult for Share label", results.isNotEmpty())
        assertEquals("Share label MUST stay strictly on one single line on 320dp screen", 1, results.first().lineCount)
    }
}
