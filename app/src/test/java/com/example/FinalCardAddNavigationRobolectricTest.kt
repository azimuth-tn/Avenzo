package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.ProgramSetItem
import com.example.domain.WorkoutCard
import com.example.timer.RestTimerController
import com.example.ui.theme.CadenceTheme
import com.example.ui.workout.WorkoutZoneScreen
import com.example.ui.workout.WorkoutZoneViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class FinalCardAddNavigationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createInMemoryRepository(): Pair<CadenceDatabase, WorkoutRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context)
        return db to WorkoutRepository(db, db.workoutDao(), prefs)
    }

    private fun setupBuildSessionWithSingleCompletedFinalCard(
        repo: WorkoutRepository,
        exerciseName: String = "Bench Press"
    ): Pair<Long, WorkoutZoneViewModel> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val timer = RestTimerController(context, repo.preferences, scope, isAppInForeground = { true })
        val programId = runBlocking {
            (repo.createProgram(CalendarDate.today(), "Final Card Flow") as ScheduleActionResult.Success).programId
        }
        val vm = WorkoutZoneViewModel(programId, null, repo, timer, isBuildMode = true)
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.DARK) {
                WorkoutZoneScreen(viewModel = vm, onExitToCalendar = {})
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("special_workout_zone_screen")).fetchSemanticsNodes().isNotEmpty()
        }
        vm.addExerciseToBuildWorkout(
            exerciseName = exerciseName,
            muscleGroup = "Chest",
            isDropset = false,
            sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8)),
            machineSettings = emptyList(),
            dropsetStages = emptyList(),
            autoRestBetweenSets = false,
            autoRestDurationSeconds = 90
        )
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("build_complete_set_button")).fetchSemanticsNodes().isNotEmpty()
        }
        return programId to vm
    }

    @Test
    fun finalCard_addNewExercise_navigatesToNewFirstSetAndPreservesCompletedCard() {
        val (db, repo) = createInMemoryRepository()
        try {
            val (_, vm) = setupBuildSessionWithSingleCompletedFinalCard(repo)
            val firstSetId = vm.uiState.value.session!!.cards
                .filterIsInstance<WorkoutCard.ExerciseSetCard>().first().setRecord.id

            // Record custom actual values and complete the final card
            vm.updateSetRecordValues(
                vm.uiState.value.session!!.exercises.first().sets.first(),
                newWeight = 82.5,
                newReps = 10
            )
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                val s = vm.uiState.value.session?.exercises?.firstOrNull()?.sets?.firstOrNull()
                s != null && kotlin.math.abs(s.actualWeight - 82.5) < 0.001 && s.actualReps == 10
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("build_complete_set_button").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("final_card_add_exercise_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Tap Add New Exercise from the final card action face
            composeRule.onNodeWithTag("final_card_add_exercise_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("exercise_editor_sheet")).fetchSemanticsNodes().isNotEmpty()
            }

            composeRule.onNodeWithTag("exercise_name_input").performTextReplacement("Incline DB Press")
            composeRule.onNodeWithTag("save_exercise_button").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                (vm.uiState.value.session?.exercises?.size ?: 0) == 2 &&
                    composeRule.onAllNodes(hasTestTag("final_card_add_exercise_button")).fetchSemanticsNodes().isEmpty()
            }

            val updatedSession = vm.uiState.value.session!!
            val newEx = updatedSession.exercises.first { it.exerciseName == "Incline DB Press" }
            val newFirstSetId = newEx.sets.first().id

            // Newly inserted exercise's first set card MUST be active and displayed
            assertEquals(1, updatedSession.currentExerciseIndex)
            assertEquals("set_$newFirstSetId", updatedSession.cards[updatedSession.currentExerciseIndex].stableKey)
            composeRule.onNodeWithTag("build_set_card_$newFirstSetId").assertIsDisplayed()
            assertFalse(newEx.sets.first().isCompleted)

            // Previous completed card remains completed with its actual performance and exits the active slot
            val oldFirstSet = updatedSession.exercises.first { it.exerciseName == "Bench Press" }.sets.first { it.id == firstSetId }
            assertTrue(oldFirstSet.isCompleted)
            assertEquals(82.5, oldFirstSet.actualWeight, 0.001)
            assertEquals(10, oldFirstSet.actualReps)
            composeRule.waitUntil(timeoutMillis = 3_000L) {
                composeRule.onAllNodes(hasTestTag("build_set_card_$firstSetId")).fetchSemanticsNodes().isEmpty()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun finalCard_addRest_navigatesToNewRestCardAndDoesNotLeaveCompletedCardOnScreen() {
        val (db, repo) = createInMemoryRepository()
        try {
            val (_, vm) = setupBuildSessionWithSingleCompletedFinalCard(repo)
            val firstSetId = vm.uiState.value.session!!.cards
                .filterIsInstance<WorkoutCard.ExerciseSetCard>().first().setRecord.id

            // Complete the final card -> flips to final card actions
            composeRule.onNodeWithTag("build_complete_set_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("final_card_add_rest_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Tap Add Rest from the final card action face
            composeRule.onNodeWithTag("final_card_add_rest_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("build_confirm_rest_button").assertIsDisplayed().performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                (vm.uiState.value.session?.restItems?.size ?: 0) == 1 &&
                    composeRule.onAllNodes(hasTestTag("rest_skip_button")).fetchSemanticsNodes().isNotEmpty()
            }

            val updatedSession = vm.uiState.value.session!!
            val addedRest = updatedSession.restItems.first()
            assertEquals(1, updatedSession.currentExerciseIndex)
            assertEquals("rest_${addedRest.id}", updatedSession.cards[updatedSession.currentExerciseIndex].stableKey)
            assertFalse(addedRest.isCompleted)

            // Completed exercise card must NOT remain on screen; rest card controls are displayed
            assertTrue(composeRule.onAllNodes(hasTestTag("build_set_card_$firstSetId")).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodes(hasTestTag("final_card_add_rest_button")).fetchSemanticsNodes().isEmpty())
            composeRule.onNodeWithTag("rest_skip_button").assertIsDisplayed()
            composeRule.onNodeWithTag("build_edit_rest_button_${addedRest.id}").assertIsDisplayed()

            // First set remains completed
            assertTrue(updatedSession.exercises.first().sets.first().isCompleted)
        } finally {
            db.close()
        }
    }

    @Test
    fun finalCard_cancelExerciseOrRest_keepsFinalCardActionsWithoutChangingSequence() {
        val (db, repo) = createInMemoryRepository()
        try {
            val (_, vm) = setupBuildSessionWithSingleCompletedFinalCard(repo)

            composeRule.onNodeWithTag("build_complete_set_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("final_card_add_exercise_button")).fetchSemanticsNodes().isNotEmpty()
            }
            val beforeKeys = vm.uiState.value.session!!.cards.map { it.stableKey }

            // Open Add New Exercise and cancel
            composeRule.onNodeWithTag("final_card_add_exercise_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("exercise_editor_close_button")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("exercise_editor_close_button").performClick()
            composeRule.waitForIdle()

            // Final card action screen must remain visible and sequence unchanged
            composeRule.onNodeWithTag("final_card_add_exercise_button").assertIsDisplayed()
            assertEquals(beforeKeys, vm.uiState.value.session!!.cards.map { it.stableKey })

            // Open Add Rest and cancel
            composeRule.onNodeWithTag("final_card_add_rest_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("close_build_rest_dialog")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("close_build_rest_dialog").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("final_card_add_rest_button").assertIsDisplayed()
            composeRule.onNodeWithTag("final_card_finish_workout_button").assertIsDisplayed()
            assertEquals(beforeKeys, vm.uiState.value.session!!.cards.map { it.stableKey })
        } finally {
            db.close()
        }
    }

    @Test
    fun repository_consecutiveExerciseThenRestAndIndexAtomicityPreserveOrderAndPerformance() = runBlocking {
        val (db, repo) = createInMemoryRepository()
        try {
            val programId = (repo.createProgram(CalendarDate.today(), "Sequential Adds") as ScheduleActionResult.Success).programId
            val sessionId = repo.startOrResumeBuildWorkoutSession(programId)!!

            // Initial exercise (1 set), completed with actuals 60 x 12
            val ex1 = repo.addExerciseToBuildSessionWithResult(
                sessionId = sessionId,
                exerciseName = "Squat",
                muscleGroup = "Legs",
                isDropset = false,
                sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 60.0, plannedReps = 10)),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                selectNewCard = true
            )!!
            val s0 = repo.observeSessionById(sessionId).first()!!.exercises.first().sets.first()
            repo.updateSetRecord(s0.id, actualWeight = 60.0, actualReps = 12, isCompleted = true)

            // Add Exercise 2 with selectNewCard = true -> atomically active at index 1
            val ex2 = repo.addExerciseToBuildSessionWithResult(
                sessionId = sessionId,
                exerciseName = "RDL",
                muscleGroup = "Legs",
                isDropset = false,
                sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 70.0, plannedReps = 8)),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                selectNewCard = true
            )!!
            val afterEx2 = repo.observeSessionById(sessionId).first()!!
            assertEquals(ex2.cardIndex, afterEx2.currentExerciseIndex)
            assertEquals(ex2.stableKey, afterEx2.cards[afterEx2.currentExerciseIndex].stableKey)

            // Immediately add a Rest card after Ex 2 with selectNewCard = true -> atomically active at index 2
            val rest1 = repo.addRestCardToBuildSessionWithResult(
                sessionId = sessionId,
                durationSeconds = 90,
                insertAfterCardIndex = afterEx2.cards.lastIndex,
                selectNewCard = true
            )!!
            val afterRest1 = repo.observeSessionById(sessionId).first()!!
            assertEquals(rest1.cardIndex, afterRest1.currentExerciseIndex)
            assertEquals(rest1.stableKey, afterRest1.cards[afterRest1.currentExerciseIndex].stableKey)

            // Verify order, completion preservation, and no duplicates
            assertEquals(listOf(ex1.stableKey, ex2.stableKey, rest1.stableKey), afterRest1.cards.map { it.stableKey })
            val squatSet = afterRest1.exercises.first { it.exerciseName == "Squat" }.sets.first()
            assertTrue(squatSet.isCompleted)
            assertEquals(60.0, squatSet.actualWeight, 0.001)
            assertEquals(12, squatSet.actualReps)
            assertFalse((afterRest1.cards[1] as WorkoutCard.ExerciseSetCard).isCompleted)
            assertFalse((afterRest1.cards[2] as WorkoutCard.RestCard).restItem.isCompleted)
        } finally {
            db.close()
        }
    }

    @Test
    fun viewModel_failedAddExerciseReportsErrorAndPreservesSequence() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (db, repo) = createInMemoryRepository()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val timer = RestTimerController(context, repo.preferences, scope, isAppInForeground = { true })
        try {
            val programId = runBlocking {
                (repo.createProgram(CalendarDate.today(), "Error Guard") as ScheduleActionResult.Success).programId
            }
            val vm = WorkoutZoneViewModel(programId, null, repo, timer, isBuildMode = true)
            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.DARK) {
                    WorkoutZoneScreen(viewModel = vm, onExitToCalendar = {})
                }
            }
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("special_workout_zone_screen")).fetchSemanticsNodes().isNotEmpty()
            }
            val firstResult = java.util.concurrent.atomic.AtomicReference<Result<String>?>(null)
            vm.addExerciseToBuildWorkout(
                exerciseName = "Curl",
                muscleGroup = "Arms",
                isDropset = false,
                sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 15.0, plannedReps = 12)),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false,
                autoRestDurationSeconds = 60,
                jumpToNewExercise = true,
                onResult = { firstResult.set(it) }
            )
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                firstResult.get()?.isSuccess == true && (vm.uiState.value.session?.cards?.size ?: 0) == 1
            }

            // Blank exercise name triggers graceful failure without modifying sequence
            val callbackResult = java.util.concurrent.atomic.AtomicReference<Result<String>?>(null)
            vm.addExerciseToBuildWorkout(
                exerciseName = "   ",
                muscleGroup = "Arms",
                isDropset = false,
                sets = emptyList(),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false,
                autoRestDurationSeconds = 60,
                jumpToNewExercise = true,
                onResult = { callbackResult.set(it) }
            )
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                callbackResult.get() != null
            }

            assertTrue(callbackResult.get()!!.isFailure)
            assertNotNull(vm.uiState.value.builderMessage)
            assertEquals(1, vm.uiState.value.session!!.cards.size)
            composeRule.onNodeWithTag("build_error_banner").assertIsDisplayed()
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
