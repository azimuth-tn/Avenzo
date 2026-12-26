package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.MachineSetting
import com.example.domain.PersonalRecordKind
import com.example.domain.ProgramExerciseItem
import com.example.domain.RecapAnalyticsCalculator
import com.example.domain.RecapCustomization
import com.example.domain.RecapFormat
import com.example.domain.RecapThemeFinish
import com.example.domain.SessionExerciseDetail
import com.example.domain.SessionSetRecordItem
import com.example.domain.SessionStatus
import com.example.domain.WorkoutRecapData
import com.example.domain.WorkoutSessionDetail
import com.example.recap.AvenzoRecapExporter
import com.example.recap.AvenzoRecapRenderer
import com.example.ui.recap.WorkoutRecapStudio
import com.example.ui.theme.CadenceTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkoutRecapRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createInMemoryRepository(): Pair<CadenceDatabase, WorkoutRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = WorkoutRepository(db, db.workoutDao(), prefs)
        return db to repo
    }

    private fun sampleSession(
        id: Long,
        programName: String,
        finishedAtMillis: Long,
        durationMillis: Long,
        exercises: List<SessionExerciseDetail>
    ): WorkoutSessionDetail = WorkoutSessionDetail(
        id = id,
        sourceProgramId = 1L,
        programName = programName,
        scheduledDate = CalendarDate.fromEpochMillis(finishedAtMillis),
        startedAtMillis = finishedAtMillis - durationMillis,
        finishedAtMillis = finishedAtMillis,
        accumulatedActiveMillis = durationMillis,
        lastResumedAtMillis = null,
        currentExerciseIndex = 0,
        status = SessionStatus.COMPLETED,
        exercises = exercises
    )

    private fun sampleExercise(
        id: Long,
        sessionId: Long,
        name: String,
        sets: List<Triple<Double, Int, Boolean>>,
        machineSettings: List<MachineSetting> = emptyList()
    ): SessionExerciseDetail = SessionExerciseDetail(
        id = id,
        sessionId = sessionId,
        exerciseName = name,
        sortOrder = id.toInt(),
        isDropset = false,
        supersetGroupId = null,
        plannedSets = sets.size,
        plannedReps = sets.firstOrNull()?.second ?: 8,
        plannedWeight = sets.firstOrNull()?.first ?: 0.0,
        restSeconds = 90,
        machineSettings = machineSettings,
        isCompleted = sets.any { it.third },
        sets = sets.mapIndexed { idx, (w, r, done) ->
            SessionSetRecordItem(
                id = id * 100 + idx,
                sessionExerciseId = id,
                setIndex = idx,
                cardOrder = idx,
                plannedWeight = w,
                plannedReps = r,
                actualWeight = w,
                actualReps = r,
                isCompleted = done
            )
        }
    )

    @Test
    fun `calculator detects genuine weight and rep PRs while excluding private machine settings`() {
        val day1 = 1_700_000_000_000L
        val day2 = day1 + 86_400_000L * 2

        val priorSession = sampleSession(
            id = 1L,
            programName = "Push Day",
            finishedAtMillis = day1,
            durationMillis = 42 * 60_000L,
            exercises = listOf(
                sampleExercise(10L, 1L, "Bench Press", listOf(Triple(100.0, 5, true), Triple(100.0, 5, true))),
                sampleExercise(11L, 1L, "Overhead Press", listOf(Triple(60.0, 6, true))),
                sampleExercise(12L, 1L, "Lateral Raise", listOf(Triple(14.0, 12, true)))
            )
        )

        val currentSession = sampleSession(
            id = 2L,
            programName = "Push Day",
            finishedAtMillis = day2,
            durationMillis = 54 * 60_000L,
            exercises = listOf(
                sampleExercise(
                    id = 20L,
                    sessionId = 2L,
                    name = "Bench Press",
                    sets = listOf(Triple(102.5, 5, true), Triple(100.0, 5, true)),
                    machineSettings = listOf(MachineSetting("Rack height", "Pin 7"))
                ),
                sampleExercise(
                    id = 21L,
                    sessionId = 2L,
                    name = "Overhead Press",
                    sets = listOf(Triple(60.0, 8, true))
                ),
                sampleExercise(
                    id = 22L,
                    sessionId = 2L,
                    name = "Lateral Raise",
                    sets = listOf(Triple(12.0, 12, true))
                )
            )
        )

        val recap = RecapAnalyticsCalculator.compute(
            session = currentSession,
            allCompletedSessions = listOf(priorSession, currentSession)
        )

        assertEquals("Push Day", recap.programName)
        assertEquals(54 * 60, recap.durationSeconds)
        assertEquals(3, recap.completedExercises)
        assertEquals(4, recap.completedSets)
        assertEquals(2, recap.personalRecords.size)

        val benchPr = recap.personalRecords.first { it.exerciseName == "Bench Press" }
        assertEquals(PersonalRecordKind.WEIGHT_PR, benchPr.kind)
        assertEquals(102.5, benchPr.bestWeight, 0.01)

        val ohpPr = recap.personalRecords.first { it.exerciseName == "Overhead Press" }
        assertEquals(PersonalRecordKind.REP_PR, ohpPr.kind)
        assertEquals(8, ohpPr.bestReps)

        assertNotNull(recap.totalVolume)
        assertEquals(102.5 * 5 + 100.0 * 5 + 60.0 * 8 + 12.0 * 12, recap.totalVolume!!, 0.01)
        assertEquals("2 Personal Records", recap.achievementHeadline)
    }

    @Test
    fun `calculator excludes weekly session counts, app branding, and slogans even across multi-session weeks`() {
        val day1 = 1_700_000_000_000L
        val day2 = day1 + 86_400_000L
        val day3 = day2 + 86_400_000L

        val s1 = sampleSession(
            id = 101L,
            programName = "Upper A",
            finishedAtMillis = day1,
            durationMillis = 30 * 60_000L,
            exercises = listOf(sampleExercise(1001L, 101L, "Push-Up", listOf(Triple(0.0, 15, true))))
        )
        val s2 = sampleSession(
            id = 102L,
            programName = "Upper B",
            finishedAtMillis = day2,
            durationMillis = 35 * 60_000L,
            exercises = listOf(sampleExercise(1002L, 102L, "Row", listOf(Triple(50.0, 10, true))))
        )
        // Partial workout on day3 (1 of 2 sets completed, no PR)
        val s3 = sampleSession(
            id = 103L,
            programName = "Quick Pull",
            finishedAtMillis = day3,
            durationMillis = 12 * 60_000L,
            exercises = listOf(
                sampleExercise(
                    1003L,
                    103L,
                    "Lat Pulldown",
                    listOf(Triple(55.0, 10, true), Triple(55.0, 10, false))
                )
            )
        )

        val recap = RecapAnalyticsCalculator.compute(s3, listOf(s1, s2, s3))
        val headline = recap.achievementHeadline.orEmpty().lowercase()
        assertTrue(!headline.contains("week"))
        assertTrue(!headline.contains("session"))
        assertTrue(!headline.contains("avenzo"))
        assertTrue(!headline.contains("quiet precision"))
        assertEquals("1 Set Completed", recap.achievementHeadline)
    }

    @Test
    fun `calculator handles bodyweight or missing metrics without inventing PRs or zero volume`() {
        val day1 = 1_700_000_000_000L
        val bodyweightQuickSession = sampleSession(
            id = 5L,
            programName = "Morning Mobility & Core",
            finishedAtMillis = day1,
            durationMillis = 0L,
            exercises = listOf(
                sampleExercise(50L, 5L, "Pull-Up", listOf(Triple(0.0, 10, true), Triple(0.0, 8, true))),
                sampleExercise(51L, 5L, "Hanging Leg Raise", listOf(Triple(0.0, 12, true)))
            )
        )

        val recap = RecapAnalyticsCalculator.compute(
            session = bodyweightQuickSession,
            allCompletedSessions = listOf(bodyweightQuickSession)
        )

        assertNull(recap.totalVolume)
        assertTrue(recap.personalRecords.isEmpty())
        assertEquals(0, recap.durationSeconds)
        assertEquals(3, recap.completedSets)
        assertEquals(2, recap.completedExercises)
        assertEquals("All 3 Sets Completed", recap.achievementHeadline)
    }

    @Test
    fun `renderer and exporter produce valid high-res PNGs in all 3 formats and both finishes`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val day = 1_700_000_000_000L
        val session = sampleSession(
            id = 9L,
            programName = "Lower Body Strength & Conditioning",
            finishedAtMillis = day,
            durationMillis = 68 * 60_000L,
            exercises = listOf(
                sampleExercise(91L, 9L, "Back Squat", listOf(Triple(140.0, 5, true), Triple(140.0, 5, true))),
                sampleExercise(92L, 9L, "Romanian Deadlift", listOf(Triple(120.0, 8, true))),
                sampleExercise(93L, 9L, "Walking Lunge", listOf(Triple(40.0, 12, true))),
                sampleExercise(94L, 9L, "Standing Calf Raise", listOf(Triple(80.0, 15, true))),
                sampleExercise(95L, 9L, "Plank Hold", listOf(Triple(0.0, 60, true)))
            )
        )
        val prior = sampleSession(
            id = 8L,
            programName = "Lower Body",
            finishedAtMillis = day - 86_400_000L * 3,
            durationMillis = 50 * 60_000L,
            exercises = listOf(sampleExercise(81L, 8L, "Back Squat", listOf(Triple(135.0, 5, true))))
        )
        val recap = RecapAnalyticsCalculator.compute(session, listOf(prior, session))

        for (format in RecapFormat.entries) {
            for (finish in RecapThemeFinish.entries) {
                val bmp = AvenzoRecapRenderer.renderBitmap(
                    context = context,
                    recap = recap,
                    format = format,
                    customization = RecapCustomization(finish = finish),
                    weightUnit = "kg"
                )
                assertEquals(format.widthPx, bmp.width)
                assertEquals(format.heightPx, bmp.height)

                val uri = AvenzoRecapExporter.exportCacheFileUri(context, bmp, recap, format)
                assertNotNull(uri)
                val suggestedName = AvenzoRecapExporter.suggestedFileName(recap, format)
                assertTrue(!suggestedName.lowercase().contains("avenzo"))
                val cachedDir = File(context.cacheDir, "shared_recaps")
                val cachedFile = File(cachedDir, suggestedName)
                assertTrue(cachedFile.exists() && cachedFile.length() > 1_000L)

                val shareIntent = AvenzoRecapExporter.buildNativeShareIntent(context, uri, recap.programName)
                assertEquals(Intent.ACTION_CHOOSER, shareIntent.action)
                val targetIntent = shareIntent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                assertEquals("image/png", targetIntent?.type)
                assertEquals(Intent.ACTION_SEND, targetIntent?.action)
                val subject = targetIntent?.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().lowercase()
                assertTrue(!subject.contains("avenzo"))
                assertTrue(!subject.contains("quiet precision"))
                assertTrue((shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            }
        }
    }

    @Test
    fun `repository completes workout offline and builds recap preserving session in history`() = runTest {
        val (db, repo) = createInMemoryRepository()
        try {
            val created = repo.createProgram(CalendarDate.today(), "Upper Power")
            val programId = (created as ScheduleActionResult.Success).programId
            repo.saveExercise(
                ProgramExerciseItem(
                    programId = programId,
                    exerciseName = "Incline Dumbbell Press",
                    muscleGroup = "Chest",
                    sortOrder = 0,
                    isDropset = false,
                    supersetGroupId = null,
                    plannedSets = 2,
                    plannedReps = 8,
                    plannedWeight = 36.0,
                    restSeconds = 90,
                    machineSettings = listOf(MachineSetting("Bench Angle", "30 deg"))
                )
            )
            val sessionId = repo.startOrResumeSessionForProgram(programId)!!
            val active = repo.observeSessionById(sessionId).first()!!
            val firstSet = active.exercises.first().sets.first()
            repo.updateSetRecord(firstSet.id, actualWeight = 38.0, actualReps = 8, isCompleted = true)

            val summary = repo.completeSession(sessionId)
            assertNotNull(summary)

            val recap = repo.buildWorkoutRecap(sessionId)
            assertNotNull(recap)
            assertEquals("Upper Power", recap!!.programName)
            assertEquals(1, recap.completedSets)
            assertEquals(304.0, recap.totalVolume!!, 0.01)

            val history = repo.observeCompletedSessionSummaries().first()
            assertEquals(1, history.size)
            assertEquals(sessionId, history.first().id)
        } finally {
            db.close()
        }
    }

    @Test
    fun `renderer handles long titles and 10 exercises gracefully across all 3 formats`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val day = 1_700_000_000_000L
        val manyExercises = (1..10).map { i ->
            sampleExercise(
                id = i.toLong(),
                sessionId = 77L,
                name = "Heavy Compound Barbell Movement Variation #$i",
                sets = listOf(Triple(80.0 + i, 8, true), Triple(80.0 + i, 8, true))
            )
        }
        val session = sampleSession(
            id = 77L,
            programName = "Full Body Hypertrophy & Strength Block Phase II",
            finishedAtMillis = day,
            durationMillis = 82 * 60_000L,
            exercises = manyExercises
        )
        val recap = RecapAnalyticsCalculator.compute(session, listOf(session))

        for (format in RecapFormat.entries) {
            val bmp = AvenzoRecapRenderer.renderBitmap(
                context = context,
                recap = recap,
                format = format,
                customization = RecapCustomization(finish = RecapThemeFinish.ALABASTER),
                weightUnit = "lb"
            )
            assertEquals(format.widthPx, bmp.width)
            assertEquals(format.heightPx, bmp.height)
        }
    }

    @Test
    fun `recap studio hides irrelevant toggles for bodyweight session without PRs and switches formats in dark theme`() {
        val minimalRecap = WorkoutRecapData(
            sessionId = 33L,
            programName = "Core Session",
            completedDate = CalendarDate.of(2026, 12, 16),
            durationSeconds = 900,
            completedExercises = 2,
            totalExercises = 2,
            completedSets = 4,
            totalSets = 4,
            totalVolume = null,
            personalRecords = emptyList(),
            exerciseHighlights = emptyList(),
            achievementHeadline = "All 4 Sets Completed"
        )

        var doneClicked = false
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                WorkoutRecapStudio(
                    recap = minimalRecap,
                    weightUnit = "kg",
                    isCompletedFlow = true,
                    onDone = { doneClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workout_recap_studio").assertIsDisplayed()
        composeRule.onNodeWithTag("recap_poster_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("recap_format_story_9x16").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recap_format_portrait_4x5").performScrollTo().performClick()
        composeRule.onNodeWithTag("recap_format_square_1x1").performScrollTo().performClick()
        composeRule.onNodeWithTag("recap_finish_alabaster").performScrollTo().performClick()

        // Only present fields have toggles
        composeRule.onNodeWithTag("recap_toggle_duration").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recap_toggle_date").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recap_toggle_volume").assertDoesNotExist()
        composeRule.onNodeWithTag("recap_toggle_prs").assertDoesNotExist()
        composeRule.onNodeWithTag("recap_toggle_exercises").assertDoesNotExist()

        composeRule.onNodeWithTag("recap_save_button").assertIsDisplayed()
        composeRule.onNodeWithTag("recap_share_button").assertIsDisplayed()
        composeRule.onNodeWithTag("session_complete_done_button").performClick()
        assertTrue(doneClicked)
    }

    @Test
    fun `recap studio renders all detail toggles in light theme for complete strength session with PR`() {
        val fullRecap = WorkoutRecapData(
            sessionId = 44L,
            programName = "Push Day",
            completedDate = CalendarDate.of(2026, 12, 16),
            durationSeconds = 3240,
            completedExercises = 2,
            totalExercises = 2,
            completedSets = 5,
            totalSets = 5,
            totalVolume = 2850.0,
            personalRecords = listOf(
                com.example.domain.RecapPersonalRecord(
                    exerciseName = "Bench Press",
                    bestWeight = 105.0,
                    bestReps = 5,
                    previousBestWeight = 100.0,
                    previousBestRepsAtWeight = 5,
                    kind = PersonalRecordKind.WEIGHT_PR
                )
            ),
            exerciseHighlights = listOf(
                com.example.domain.RecapExerciseHighlight(
                    exerciseName = "Bench Press",
                    completedSetsCount = 3,
                    topWeight = 105.0,
                    topReps = 5,
                    isDropset = false,
                    volumeContribution = 1575.0,
                    isPr = true
                ),
                com.example.domain.RecapExerciseHighlight(
                    exerciseName = "Incline Press",
                    completedSetsCount = 2,
                    topWeight = 70.0,
                    topReps = 8,
                    isDropset = false,
                    volumeContribution = 1275.0,
                    isPr = false
                )
            ),
            achievementHeadline = "New Personal Record"
        )

        var closed = false
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                WorkoutRecapStudio(
                    recap = fullRecap,
                    weightUnit = "kg",
                    isCompletedFlow = false,
                    onDone = { closed = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recap_toggle_duration").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recap_toggle_volume").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recap_toggle_prs").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recap_toggle_exercises").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recap_toggle_date").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("recap_finish_obsidian").performScrollTo().performClick()

        composeRule.onNodeWithTag("session_complete_done_button").performClick()
        assertTrue(closed)
    }

    @Test
    fun `single exercise workout renders cleanly across all formats in system theme`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val quickSession = sampleSession(
            id = 55L,
            programName = "Quick Mobility",
            finishedAtMillis = 1_700_000_000_000L,
            durationMillis = 10 * 60_000L,
            exercises = listOf(
                sampleExercise(550L, 55L, "Kettlebell Swing", listOf(Triple(24.0, 15, true), Triple(24.0, 15, true)))
            )
        )
        val recap = RecapAnalyticsCalculator.compute(quickSession, listOf(quickSession))
        for (format in RecapFormat.entries) {
            val bmp = AvenzoRecapRenderer.renderBitmap(
                context = context,
                recap = recap,
                format = format,
                customization = RecapCustomization(finish = RecapThemeFinish.OBSIDIAN),
                weightUnit = "kg"
            )
            assertEquals(format.widthPx, bmp.width)
            assertEquals(format.heightPx, bmp.height)
        }

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.SYSTEM) {
                WorkoutRecapStudio(
                    recap = recap,
                    weightUnit = "kg",
                    isCompletedFlow = true,
                    onDone = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workout_recap_studio").assertIsDisplayed()
        composeRule.onNodeWithText("Session Complete").assertIsDisplayed()
    }

    @Test
    fun `photo-backed renderer renders cleanly across all 3 photo layouts and bright dark images`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recapData = WorkoutRecapData(
            sessionId = 88L,
            programName = "Pull Day",
            completedDate = CalendarDate.of(2026, 12, 16),
            durationSeconds = 2700,
            completedExercises = 4,
            totalExercises = 4,
            completedSets = 12,
            totalSets = 12,
            totalVolume = 4120.0,
            personalRecords = listOf(
                com.example.domain.RecapPersonalRecord(
                    exerciseName = "Weighted Pull-Up",
                    bestWeight = 25.0,
                    bestReps = 6,
                    previousBestWeight = 20.0,
                    previousBestRepsAtWeight = 6,
                    kind = PersonalRecordKind.WEIGHT_PR
                )
            ),
            exerciseHighlights = listOf(
                com.example.domain.RecapExerciseHighlight(
                    exerciseName = "Weighted Pull-Up",
                    completedSetsCount = 4,
                    topWeight = 25.0,
                    topReps = 6,
                    isDropset = false,
                    volumeContribution = 1500.0,
                    isPr = true
                )
            ),
            achievementHeadline = "New Personal Record"
        )

        val brightPhoto = android.graphics.Bitmap.createBitmap(800, 1200, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.WHITE)
        }
        val darkPhoto = android.graphics.Bitmap.createBitmap(1200, 800, android.graphics.Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(12, 14, 18))
        }

        try {
            for (layout in com.example.domain.RecapPhotoLayout.entries) {
                for (format in RecapFormat.entries) {
                    val custom = RecapCustomization(
                        photoLayout = layout
                    )
                    val brightBmp = AvenzoRecapRenderer.renderBitmap(
                        context = context,
                        recap = recapData,
                        format = format,
                        customization = custom,
                        weightUnit = "kg",
                        photoBitmap = brightPhoto,
                        photoTransform = com.example.domain.RecapPhotoTransform(
                            scale = 1.4f,
                            offsetXFraction = 0.25f,
                            offsetYFraction = -0.3f
                        )
                    )
                    assertEquals(format.widthPx, brightBmp.width)
                    assertEquals(format.heightPx, brightBmp.height)

                    val darkBmp = AvenzoRecapRenderer.renderBitmap(
                        context = context,
                        recap = recapData,
                        format = format,
                        customization = custom,
                        weightUnit = "lb",
                        photoBitmap = darkPhoto
                    )
                    assertEquals(format.widthPx, darkBmp.width)
                    assertEquals(format.heightPx, darkBmp.height)

                    val editorialBmp = AvenzoRecapRenderer.renderBitmap(
                        context = context,
                        recap = recapData,
                        format = format,
                        customization = RecapCustomization(),
                        weightUnit = "kg"
                    )
                    assertEquals(format.widthPx, editorialBmp.width)
                    assertEquals(format.heightPx, editorialBmp.height)

                    val overlayBmp = AvenzoRecapRenderer.renderPhotoOverlayBitmap(
                        context = context,
                        recap = recapData,
                        format = format,
                        customization = custom,
                        weightUnit = "kg",
                        topLuminance = 0.9f,
                        bottomLuminance = 0.85f
                    )
                    assertEquals(format.widthPx, overlayBmp.width)
                    assertEquals(format.heightPx, overlayBmp.height)
                }
            }
        } finally {
            brightPhoto.recycle()
            darkPhoto.recycle()
        }

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                WorkoutRecapStudio(
                    recap = recapData,
                    weightUnit = "kg",
                    isCompletedFlow = true,
                    onDone = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recap_take_photo_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("recap_gallery_photo_button").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodes(hasTestTag("recap_quote_unlocked_banner")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("recap_toggle_quote")).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodes(hasTestTag("recap_open_museum_button")).fetchSemanticsNodes().isEmpty())
    }
}
