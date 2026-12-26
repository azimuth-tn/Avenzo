package com.example

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSetItem
import com.example.domain.WorkoutCard
import com.example.timer.RestTimerController
import com.example.ui.editor.EditorDragItem
import com.example.ui.editor.EditorDropTarget
import com.example.ui.editor.ProgramEditorDragState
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class SequenceEditorAndDragFixesRobolectricTest {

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

    @Test
    fun dragState_keepsPointerGluedDuringSimulatedAutoScrollAndSelectsScrolledTarget() {
        val state = ProgramEditorDragState().apply {
            containerTopLeftInRoot = Offset(0f, 100f)
            listViewportBounds = Rect(left = 0f, top = 100f, right = 400f, bottom = 700f)
            horizontalCancelMarginPx = 56f
            topLevelBlockBounds["rest_1"] = 0 to Rect(16f, 120f, 384f, 200f)
            topLevelBlockBounds["ex_1"] = 1 to Rect(16f, 210f, 384f, 310f)
            topLevelBlockBounds["ex_2"] = 2 to Rect(16f, 320f, 384f, 420f)
            topLevelBlockBounds["ex_3"] = 3 to Rect(16f, 430f, 384f, 530f)
        }
        val rest = ProgramRestItem(id = 1L, programId = 1L, sortOrder = 0, durationSeconds = 60)
        val stationaryFinger = Offset(200f, 660f)

        state.startDrag(
            item = EditorDragItem.RestItem(rest),
            pointerInRoot = stationaryFinger,
            itemTopLeftInRoot = Offset(16f, 120f)
        )
        // Simulate auto-scroll shifting list items upward underneath the stationary finger
        state.topLevelBlockBounds["rest_1"] = 0 to Rect(16f, -280f, 384f, -200f)
        state.topLevelBlockBounds["ex_1"] = 1 to Rect(16f, -190f, 384f, -90f)
        state.topLevelBlockBounds["ex_2"] = 2 to Rect(16f, 40f, 384f, 140f)
        state.topLevelBlockBounds["ex_3"] = 3 to Rect(16f, 150f, 384f, 250f)
        state.topLevelBlockBounds["ex_4"] = 4 to Rect(16f, 620f, 384f, 720f)

        state.refreshTargetFromBounds()
        assertEquals(stationaryFinger, state.pointerPositionInRoot)
        assertFalse(state.isOutsideValidDropZone)
        assertEquals(EditorDropTarget.TopLevel(4), state.dropTarget)

        // Finger held above viewport top while still scrolled down stays valid and targets first visible gap (2)
        val topEdgeFinger = Offset(200f, 60f)
        val midScrollTopTarget = state.updatePointerAbsolute(topEdgeFinger)
        assertFalse(state.isOutsideValidDropZone)
        assertEquals(EditorDropTarget.TopLevel(2), midScrollTopTarget)

        // Simulate auto-scroll pulling the list all the way back to y=0 underneath the stationary finger
        state.topLevelBlockBounds["rest_1"] = 0 to Rect(16f, 120f, 384f, 200f)
        state.topLevelBlockBounds["ex_1"] = 1 to Rect(16f, 210f, 384f, 310f)
        state.topLevelBlockBounds["ex_2"] = 2 to Rect(16f, 320f, 384f, 420f)
        state.topLevelBlockBounds["ex_3"] = 3 to Rect(16f, 430f, 384f, 530f)
        state.topLevelBlockBounds["ex_4"] = 4 to Rect(16f, 540f, 384f, 640f)
        state.refreshTargetFromBounds()
        assertEquals(topEdgeFinger, state.pointerPositionInRoot)
        assertEquals(EditorDropTarget.TopLevel(0), state.dropTarget)

        val committed = state.endDrag()
        assertNotNull(committed)
        assertEquals(EditorDropTarget.TopLevel(0), committed?.second)
        assertFalse(state.isDragging)
    }

    @Test
    fun dragState_horizontalOutOfBoundsCancelsDropAndRapidDragsResetCleanly() {
        val state = ProgramEditorDragState().apply {
            listViewportBounds = Rect(left = 40f, top = 100f, right = 360f, bottom = 700f)
            horizontalCancelMarginPx = 56f
            topLevelBlockBounds["rest_1"] = 0 to Rect(48f, 120f, 352f, 200f)
            topLevelBlockBounds["rest_2"] = 1 to Rect(48f, 220f, 352f, 300f)
        }
        val rest1 = ProgramRestItem(id = 1L, programId = 1L, sortOrder = 0, durationSeconds = 60)

        state.startDrag(EditorDragItem.RestItem(rest1), Offset(180f, 160f), Offset(48f, 120f))
        state.updatePointerAbsolute(Offset(-40f, 260f))
        assertTrue(state.isOutsideValidDropZone)
        assertNull(state.dropTarget)
        val cancelledResult = state.endDrag()
        assertNotNull(cancelledResult)
        assertNull(cancelledResult?.second)
        assertFalse(state.isDragging)
        assertFalse(state.isOutsideValidDropZone)

        repeat(10) { i ->
            state.startDrag(EditorDragItem.RestItem(rest1), Offset(180f, 160f), Offset(48f, 120f))
            state.updatePointerAbsolute(Offset(180f, if (i % 2 == 0) 290f else 130f))
            if (i % 3 == 0) {
                state.cancel()
            } else {
                state.endDrag()
            }
            assertFalse(state.isDragging)
            assertNull(state.dropTarget)
            assertNull(state.draggedItem)
            assertNull(state.activePointerId)
        }
    }

    @Test
    fun repository_miniEditor_reordersBlocksPreservesInlineRestsAndCompletedSets() = runBlocking {
        val (db, repo) = createInMemoryRepository()
        try {
            val programId = (repo.createProgram(CalendarDate.today(), "Push Live") as ScheduleActionResult.Success).programId
            val sessionId = repo.startOrResumeBuildWorkoutSession(programId)!!

            // Add Bench Press with 2 sets + 60s auto-rest between sets
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Bench Press",
                muscleGroup = "Chest",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 85.0, plannedReps = 6)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = true,
                autoRestDurationSeconds = 60
            )
            // Add Incline DB Press with 2 sets (no auto-rest)
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Incline DB Press",
                muscleGroup = "Chest",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 30.0, plannedReps = 10),
                    ProgramSetItem(setIndex = 1, plannedWeight = 30.0, plannedReps = 10)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false,
                autoRestDurationSeconds = 90
            )

            val initial = repo.observeSessionById(sessionId).first()!!
            val bench = initial.exercises.first { it.exerciseName == "Bench Press" }
            val incline = initial.exercises.first { it.exerciseName == "Incline DB Press" }

            // Complete Bench Set 1 with actual 82.5 x 9
            val benchSet1 = bench.sets.first { it.setIndex == 0 }
            repo.updateSetRecord(benchSet1.id, actualWeight = 82.5, actualReps = 9, isCompleted = true)

            // Add standalone 90s manual rest at end
            val endRestIdx = repo.addRestCardToBuildSession(
                sessionId = sessionId,
                durationSeconds = 90,
                insertAfterCardIndex = initial.cards.lastIndex
            )
            assertNotNull(endRestIdx)

            // Move Bench Press block (must carry its inline 60s auto-rest together) AFTER Incline DB Press
            repo.reorderBuildSessionTopLevelBlocks(
                sessionId = sessionId,
                draggedBlockKey = "ex_${bench.id}",
                targetGapIndex = 2
            )

            val afterReorder = repo.observeSessionById(sessionId).first()!!
            val cardSequence = afterReorder.cards.map { card ->
                when (card) {
                    is WorkoutCard.ExerciseSetCard -> "${card.sessionExercise.exerciseName}#${card.setRecord.setIndex + 1}"
                    is WorkoutCard.RestCard -> "REST:${card.restItem.durationSeconds}"
                }
            }
            assertEquals(
                listOf(
                    "Incline DB Press#1",
                    "Incline DB Press#2",
                    "Bench Press#1",
                    "REST:60",
                    "Bench Press#2",
                    "REST:90"
                ),
                cardSequence
            )
            val benchSet1After = afterReorder.exercises.first { it.id == bench.id }.sets.first { it.setIndex == 0 }
            assertTrue(benchSet1After.isCompleted)
            assertEquals(82.5, benchSet1After.actualWeight, 0.001)
            assertEquals(9, benchSet1After.actualReps)

            // Inline set edit, add set, remove set
            repo.updateBuildSessionSetPlan(sessionId, incline.id, setIndex = 1, plannedWeight = 32.5, plannedReps = 12)
            repo.addSetToBuildSessionExercise(sessionId, incline.id)
            val afterAddSet = repo.observeSessionById(sessionId).first()!!.exercises.first { it.id == incline.id }
            assertEquals(3, afterAddSet.sets.size)
            assertEquals(32.5, afterAddSet.sets[1].plannedWeight, 0.001)
            assertEquals(12, afterAddSet.sets[1].plannedReps)

            repo.removeSetFromBuildSessionExercise(sessionId, incline.id, setIndex = 2)
            assertEquals(2, repo.observeSessionById(sessionId).first()!!.exercises.first { it.id == incline.id }.sets.size)

            // Update Bench exercise via ExerciseEditorSheet backend while preserving completed actuals & manual rest
            val manualRestId = afterReorder.restItems.first { it.durationSeconds == 90 }.id
            repo.updateExerciseInBuildSession(
                sessionId = sessionId,
                sessionExerciseId = bench.id,
                exerciseName = "Flat Barbell Bench",
                muscleGroup = "Chest",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 87.5, plannedReps = 6)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = true,
                autoRestDurationSeconds = 60,
                autoRestModified = false
            )
            val afterEdit = repo.observeSessionById(sessionId).first()!!
            val editedBench = afterEdit.exercises.first { it.id == bench.id }
            assertEquals("Flat Barbell Bench", editedBench.exerciseName)
            assertEquals(82.5, editedBench.sets[0].actualWeight, 0.001)
            assertEquals(87.5, editedBench.sets[1].plannedWeight, 0.001)
            assertTrue(afterEdit.restItems.any { it.id == manualRestId })

            // Drag standalone 90s manual rest between Incline Set 1 and Set 2, then back out to top-level gap 0
            repo.moveRestBetweenSetsInBuildSession(sessionId, manualRestId, incline.id, afterSetIndex = 0)
            val afterMoveInline = repo.observeSessionById(sessionId).first()!!
            assertEquals(
                listOf("Incline DB Press#1", "REST:90", "Incline DB Press#2", "Flat Barbell Bench#1", "REST:60", "Flat Barbell Bench#2"),
                afterMoveInline.cards.map {
                    when (it) {
                        is WorkoutCard.ExerciseSetCard -> "${it.sessionExercise.exerciseName}#${it.setRecord.setIndex + 1}"
                        is WorkoutCard.RestCard -> "REST:${it.restItem.durationSeconds}"
                    }
                }
            )
            repo.moveRestToTopLevelGapInBuildSession(sessionId, manualRestId, targetGapIndex = 0)
            val afterMoveTop = repo.observeSessionById(sessionId).first()!!
            assertEquals(
                listOf("REST:90", "Incline DB Press#1", "Incline DB Press#2", "Flat Barbell Bench#1", "REST:60", "Flat Barbell Bench#2"),
                afterMoveTop.cards.map {
                    when (it) {
                        is WorkoutCard.ExerciseSetCard -> "${it.sessionExercise.exerciseName}#${it.setRecord.setIndex + 1}"
                        is WorkoutCard.RestCard -> "REST:${it.restItem.durationSeconds}"
                    }
                }
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun buildMode_reusesUnifiedRestDialogWithoutPositionListAndRendersMiniEditorCards() {
        val (db, repo) = createInMemoryRepository()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val timer = RestTimerController(context, repo.preferences, scope, isAppInForeground = { true })

        try {
            val programId = runBlocking {
                (repo.createProgram(CalendarDate.today(), "Upper Live") as ScheduleActionResult.Success).programId
            }
            val vm = WorkoutZoneViewModel(programId, null, repo, timer, isBuildMode = true)

            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                    WorkoutZoneScreen(viewModel = vm, onExitToCalendar = {})
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("build_add_exercise_button")).fetchSemanticsNodes().isNotEmpty()
            }

            vm.addExerciseToBuildWorkout(
                exerciseName = "Overhead Press",
                muscleGroup = "Shoulders",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 50.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 50.0, plannedReps = 8)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false,
                autoRestDurationSeconds = 90
            )
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("build_complete_set_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Open unified Add Rest dialog
            composeRule.onNodeWithTag("build_add_rest_button").performClick()
            composeRule.waitForIdle()

            // Must NOT show the old confusing "Position in workout" radio list
            assertTrue(composeRule.onAllNodesWithText("Position in workout").fetchSemanticsNodes().isEmpty())
            // Primary confirm button must be visible and clickable
            composeRule.onNodeWithTag("build_confirm_rest_button").assertIsDisplayed().performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                (vm.uiState.value.session?.restItems?.size ?: 0) == 1
            }

            // Verify the mini sequence editor renders the shared ExpandableExerciseCard
            val addedRestId = vm.uiState.value.session!!.restItems.first().id
            val addedExId = vm.uiState.value.session!!.exercises.first().id
            assertTrue(composeRule.onAllNodes(hasTestTag("build_readable_sequence")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(composeRule.onAllNodes(hasTestTag("editor_exercise_card_$addedExId")).fetchSemanticsNodes().isNotEmpty())

            // Rest added while on Set 1 must sit right between Set 1 and Set 2; expand exercise to verify inline row
            composeRule.onNodeWithTag("expand_exercise_$addedExId").performClick()
            composeRule.waitForIdle()
            assertTrue(
                composeRule.onAllNodes(hasTestTag("inline_between_rest_$addedRestId")).fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodes(hasTestTag("build_seq_rest_$addedRestId")).fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodes(hasTestTag("editor_rest_card_$addedRestId")).fetchSemanticsNodes().isNotEmpty()
            )
            // Confirm it is strictly between Set 1 (index 0) and Set 2 (index 2)
            val cards = vm.uiState.value.session!!.cards
            assertEquals(3, cards.size)
            assertTrue(cards[0] is WorkoutCard.ExerciseSetCard)
            assertTrue(cards[1] is WorkoutCard.RestCard)
            assertTrue(cards[2] is WorkoutCard.ExerciseSetCard)
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
