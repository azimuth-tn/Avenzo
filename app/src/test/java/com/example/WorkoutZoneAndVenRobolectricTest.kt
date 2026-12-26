package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.BuildWorkoutStage
import com.example.domain.CalendarDate
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.RecapAnalyticsCalculator
import com.example.domain.VenElement
import com.example.domain.VenElementAlign
import com.example.domain.VenElementKind
import com.example.domain.VenElementTone
import com.example.domain.VenFormat
import com.example.domain.VenLayoutFactory
import com.example.domain.VenMetricResolver
import com.example.domain.VenPhotoFitMode
import com.example.domain.VenProjectJson
import com.example.domain.VenTypographyStyle
import com.example.domain.WorkoutCard
import com.example.domain.WorkoutRecapData
import com.example.recap.VenProjectStore
import com.example.recap.VenRenderer
import com.example.timer.RestTimerController
import com.example.ui.theme.CadenceTheme
import com.example.ui.ven.VenPostWorkoutPrompt
import com.example.ui.workout.WorkoutZoneViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class WorkoutZoneAndVenRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createHarness(): TestHarness {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = WorkoutRepository(db, db.workoutDao(), prefs)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val timer = RestTimerController(context, prefs, scope, isAppInForeground = { true })
        return TestHarness(context, db, repo, timer, scope)
    }

    private data class TestHarness(
        val context: Context,
        val db: CadenceDatabase,
        val repo: WorkoutRepository,
        val timer: RestTimerController,
        val scope: CoroutineScope
    ) {
        fun close() {
            timer.skipRest()
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun throwSetCard_completesWithEditedActualValuesAndPreventsDuplicate() {
        val harness = createHarness()
        try {
            val today = CalendarDate.today()
            val programId = runBlocking {
                (harness.repo.createProgram(today, "Push Day") as ScheduleActionResult.Success).programId
            }
            runBlocking {
                harness.repo.saveExercise(
                    ProgramExerciseItem(
                        id = 0,
                        programId = programId,
                        exerciseName = "Bench Press",
                        muscleGroup = "Chest",
                        sortOrder = 0,
                        isDropset = false,
                        supersetGroupId = null,
                        plannedSets = 2,
                        plannedReps = 10,
                        plannedWeight = 60.0,
                        restSeconds = 90,
                        machineSettings = emptyList(),
                        sets = listOf(
                            ProgramSetItem(id = 0, setIndex = 0, plannedWeight = 60.0, plannedReps = 10),
                            ProgramSetItem(id = 0, setIndex = 1, plannedWeight = 60.0, plannedReps = 10)
                        ),
                        autoRestBetweenSets = true,
                        autoRestDurationSeconds = 90
                    )
                )
            }
            val sessionId = runBlocking { harness.repo.startOrResumeSessionForProgram(programId)!! }
            val vmStore = androidx.lifecycle.ViewModelStore()
            val vm = androidx.lifecycle.ViewModelProvider(
                vmStore,
                WorkoutZoneViewModel.Factory(
                    programId = null,
                    sessionId = sessionId,
                    repository = harness.repo,
                    restTimerController = harness.timer,
                    isBuildMode = false
                )
            )[WorkoutZoneViewModel::class.java]

            val collector = harness.scope.launch(Dispatchers.Unconfined) {
                vm.uiState.collect {}
            }
            try {
                composeRule.waitUntil(timeoutMillis = 5_000L) {
                    vm.uiState.value.session != null && !vm.uiState.value.isLoading
                }
                val session = vm.uiState.value.session!!
                val cards = session.cards
                assertTrue("Expected set + rest cards", cards.size >= 3)

                val firstSet = cards[0] as WorkoutCard.ExerciseSetCard
                val restCard = cards[1] as WorkoutCard.RestCard
                val secondSet = cards[2] as WorkoutCard.ExerciseSetCard

                // User edits actual weight/reps then immediately throws card
                vm.updateSetRecordValues(firstSet.setRecord, 72.5, 8)
                vm.completeCardOnThrow(0, firstSet, 1)
                // Rapid duplicate throw on same card must be safely ignored
                vm.completeCardOnThrow(0, firstSet, 1)
                // Throw rest card to complete rest
                vm.completeCardOnThrow(1, restCard, 2)

                val deadline = System.currentTimeMillis() + 5_000L
                while (System.currentTimeMillis() < deadline) {
                    val s = runBlocking { harness.repo.observeSessionById(sessionId).first() }
                    val s0 = s?.exercises?.firstOrNull()?.sets?.firstOrNull { it.id == firstSet.setRecord.id }
                    val r0 = s?.restItems?.firstOrNull { it.id == restCard.restItem.id }
                    if (s0?.isCompleted == true && r0?.isCompleted == true) break
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(25L)
                }

                val persisted = runBlocking { harness.repo.observeSessionById(sessionId).first() }!!
                val set0 = persisted.exercises.first().sets.first { it.id == firstSet.setRecord.id }
                assertTrue("Thrown set must be completed", set0.isCompleted)
                assertEquals("Edited actual weight must be saved", 72.5, set0.actualWeight, 0.001)
                assertEquals("Edited actual reps must be saved", 8, set0.actualReps)

                val set1 = persisted.exercises.first().sets.first { it.id == secondSet.setRecord.id }
                assertFalse("Unthrown set must remain incomplete", set1.isCompleted)

                val persistedRest = persisted.restItems.first { it.id == restCard.restItem.id }
                assertTrue("Thrown rest card must be completed", persistedRest.isCompleted)
            } finally {
                collector.cancel()
                vmStore.clear()
            }
        } finally {
            harness.close()
        }
    }

    @Test
    fun resumedBuildSession_withIsBuildModeFalse_reviewsAndSavesExactlyOneWorkoutAndProgram() {
        val harness = createHarness()
        try {
            val today = CalendarDate.today()
            val slotProgramId = runBlocking {
                (harness.repo.createProgram(today, "Evening Pull") as ScheduleActionResult.Success).programId
            }
            val sessionId = runBlocking {
                harness.repo.startOrResumeBuildWorkoutSession(slotProgramId)!!
            }

            runBlocking {
                harness.repo.addExerciseToBuildSession(
                    sessionId = sessionId,
                    exerciseName = "Lat Pulldown",
                    muscleGroup = "Back",
                    isDropset = false,
                    sets = listOf(ProgramSetItem(0, 0, plannedWeight = 45.0, plannedReps = 12)),
                    machineSettings = emptyList(),
                    dropsetStages = emptyList(),
                    autoRestBetweenSets = false,
                    autoRestDurationSeconds = 90
                )
            }

            // Resume with isBuildMode = false (matches Calendar banner / notification resume path!)
            val vmStore = androidx.lifecycle.ViewModelStore()
            val vm = androidx.lifecycle.ViewModelProvider(
                vmStore,
                WorkoutZoneViewModel.Factory(
                    programId = null,
                    sessionId = sessionId,
                    repository = harness.repo,
                    restTimerController = harness.timer,
                    isBuildMode = false
                )
            )[WorkoutZoneViewModel::class.java]

            val collector = harness.scope.launch(Dispatchers.Unconfined) {
                vm.uiState.collect {}
            }
            try {
                composeRule.waitUntil(timeoutMillis = 5_000L) {
                    vm.uiState.value.session != null && vm.uiState.value.programBuilderDraft != null
                }
                assertNotNull("Draft MUST load even when resumed with isBuildMode = false", vm.uiState.value.programBuilderDraft)

                vm.confirmSaveAndFinishBuildWorkout()

                val reviewDeadline = System.currentTimeMillis() + 5_000L
                while (System.currentTimeMillis() < reviewDeadline) {
                    val s = vm.uiState.value
                    val reachedReview = s.programBuilderDraft?.buildStage == BuildWorkoutStage.REVIEW && !s.isPreparingReview
                    if (reachedReview || (!s.isPreparingReview && !s.builderMessage.isNullOrBlank())) {
                        break
                    }
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(25L)
                }
                assertEquals(
                    "Expected REVIEW stage (isPreparing=${vm.uiState.value.isPreparingReview}, builderMessage=${vm.uiState.value.builderMessage})",
                    BuildWorkoutStage.REVIEW,
                    vm.uiState.value.programBuilderDraft?.buildStage
                )
                assertFalse(
                    "Expected isPreparingReview to clear (stage=${vm.uiState.value.programBuilderDraft?.buildStage}, builderMessage=${vm.uiState.value.builderMessage})",
                    vm.uiState.value.isPreparingReview
                )

                vm.finalConfirmBuildWorkout()

                val deadline = System.currentTimeMillis() + 5_000L
                while (System.currentTimeMillis() < deadline) {
                    val s = vm.uiState.value
                    if ((s.completedSummary != null && s.completedRecap != null) || !s.builderMessage.isNullOrBlank()) {
                        break
                    }
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    Thread.sleep(25L)
                }
                val finished = vm.uiState.value
                assertNotNull(
                    "Expected completedSummary (isFinalizing=${finished.isFinalizingBuild}, stage=${finished.programBuilderDraft?.buildStage}, msg=${finished.builderMessage}, summary=${finished.completedSummary}, recap=${finished.completedRecap})",
                    finished.completedSummary
                )
                assertNotNull("Expected completedRecap (msg=${finished.builderMessage})", finished.completedRecap)
            } finally {
                collector.cancel()
                vmStore.clear()
            }

            val completedSummaries = runBlocking { harness.repo.observeCompletedSessionSummaries().first() }
            assertEquals("Must save exactly 1 completed workout session", 1, completedSummaries.size)

            val savedTemplates = runBlocking { harness.repo.observeSavedProgramTemplates().first() }
            assertEquals("Must save exactly 1 reusable template program", 1, savedTemplates.size)
            assertEquals("Evening Pull", savedTemplates.first().name)
        } finally {
            harness.close()
        }
    }

    @Test
    fun venModels_singleTotalVolume_unavailableWhenNoWeightedSets_andRoundTripsJson() = runBlocking {
        val harness = createHarness()
        try {
            val today = CalendarDate.today()
            val progId = (harness.repo.createProgram(today, "Upper Body") as ScheduleActionResult.Success).programId
            harness.repo.saveExercise(
                ProgramExerciseItem(
                    id = 0,
                    programId = progId,
                    exerciseName = "Row",
                    muscleGroup = "Back",
                    sortOrder = 0,
                    isDropset = false,
                    supersetGroupId = null,
                    plannedSets = 2,
                    plannedReps = 10,
                    plannedWeight = 50.0,
                    restSeconds = 90,
                    machineSettings = emptyList(),
                    sets = listOf(
                        ProgramSetItem(0, 0, plannedWeight = 50.0, plannedReps = 10),
                        ProgramSetItem(0, 1, plannedWeight = 50.0, plannedReps = 10)
                    ),
                    autoRestBetweenSets = false,
                    autoRestDurationSeconds = 90
                )
            )
            val sessionId = harness.repo.startOrResumeSessionForProgram(progId)!!
            val rawSession = harness.repo.observeSessionById(sessionId).first()!!
            val s0 = rawSession.exercises.first().sets[0]

            // Zero completed sets -> Total Volume must be null / "Unavailable"
            val emptyRecap = RecapAnalyticsCalculator.compute(rawSession, emptyList())
            assertNull(emptyRecap.totalVolume)
            assertEquals("Unavailable", VenMetricResolver.resolve(VenElementKind.TOTAL_VOLUME, emptyRecap, "kg").primaryValue)

            // Complete ONLY first set with 55kg x 8 (= 440 kg); second set remains incomplete
            harness.repo.updateSetRecord(s0.id, actualWeight = 55.0, actualReps = 8, isCompleted = true)
            val updatedSession = harness.repo.observeSessionById(sessionId).first()!!
            val recap = RecapAnalyticsCalculator.compute(updatedSession, emptyList())
            assertEquals("Only completed sets count toward Total Volume", 440.0, recap.totalVolume ?: 0.0, 0.001)

            // Default Ven layout must contain EXACTLY ONE Total Volume element (no duplicate Weight Lifted)
            val initialProject = VenLayoutFactory.createInitialLayout(sessionId, format = VenFormat.STORY_9_16)
            assertEquals(1, initialProject.elements.count { it.kind == VenElementKind.TOTAL_VOLUME })
            assertTrue(initialProject.elements.any { it.kind == VenElementKind.DURATION })

            val customized = initialProject.copy(
                format = VenFormat.PORTRAIT_4_5,
                fitMode = VenPhotoFitMode.CONTAIN,
                photoScale = 1.4f,
                photoOffsetX = -0.15f,
                photoOffsetY = 0.2f,
                elements = initialProject.elements + VenElement(
                    id = "custom_sets",
                    kind = VenElementKind.COMPLETED_SETS,
                    xFraction = 0.5f,
                    yFraction = 0.5f,
                    scale = 1.3f,
                    align = VenElementAlign.CENTER,
                    style = VenTypographyStyle.EDITORIAL,
                    tone = VenElementTone.ACCENT
                )
            )
            val encoded = VenProjectJson.encode(customized)
            val decoded = VenProjectJson.decode(encoded)!!
            assertEquals(VenFormat.PORTRAIT_4_5, decoded.format)
            assertEquals(VenPhotoFitMode.CONTAIN, decoded.fitMode)
            assertEquals(1.4f, decoded.photoScale, 0.001f)
            assertEquals(customized.elements.size, decoded.elements.size)

            // Local offline persistence in filesDir/ven_projects/
            assertTrue(VenProjectStore.saveProject(harness.context, decoded).isSuccess)
            val reloaded = VenProjectStore.loadProject(harness.context, sessionId)
            assertNotNull(reloaded)
            assertEquals(VenFormat.PORTRAIT_4_5, reloaded!!.format)
        } finally {
            harness.close()
        }
    }

    @Test
    fun venRenderer_outputsExactExportDimensionsForAllFormats() {
        val recap = WorkoutRecapData(
            sessionId = 99L,
            programName = "Legs & Core",
            completedDate = CalendarDate.today(),
            durationSeconds = 3120,
            completedExercises = 4,
            totalExercises = 4,
            completedSets = 12,
            totalSets = 12,
            totalVolume = 6480.0,
            personalRecords = emptyList(),
            exerciseHighlights = emptyList(),
            achievementHeadline = "All 12 Sets Completed"
        )
        val photo = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(60, 72, 92))
        }

        VenFormat.entries.forEach { fmt ->
            val project = VenLayoutFactory.createInitialLayout(recap.sessionId, format = fmt)
            val rendered = VenRenderer.renderToBitmap(project, recap, "kg", photo)
            assertEquals("Exact width for ${fmt.aspectLabel}", fmt.widthPx, rendered.width)
            assertEquals("Exact height for ${fmt.aspectLabel}", fmt.heightPx, rendered.height)
            rendered.recycle()
        }
        photo.recycle()
    }

    @Test
    fun venPostWorkoutPrompt_displaysCopyAndInvokesCallbacks() {
        val recap = WorkoutRecapData(
            sessionId = 7L,
            programName = "Full Body",
            completedDate = CalendarDate.today(),
            durationSeconds = 2400,
            completedExercises = 3,
            totalExercises = 3,
            completedSets = 9,
            totalSets = 9,
            totalVolume = 3200.0,
            personalRecords = emptyList(),
            exerciseHighlights = emptyList(),
            achievementHeadline = "All 9 Sets Completed"
        )
        var createdClicked = false
        var notNowClicked = false

        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                VenPostWorkoutPrompt(
                    recap = recap,
                    weightUnit = "kg",
                    onCreateVen = { createdClicked = true },
                    onNotNow = { notNowClicked = true }
                )
            }
        }

        composeRule.onNodeWithText("Create a Ven?").assertIsDisplayed()
        composeRule.onNodeWithText("Turn this workout into a photo recap.").assertIsDisplayed()
        composeRule.onNodeWithTag("ven_prompt_create_button").performClick()
        assertTrue(createdClicked)
        composeRule.onNodeWithTag("ven_prompt_not_now_button").performClick()
        assertTrue(notNowClicked)
    }
}
