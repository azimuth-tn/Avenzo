package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.CalendarDate
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.SessionExerciseDetail
import com.example.domain.SessionSetRecordItem
import com.example.domain.WorkoutCard
import com.example.timer.RestTimerController
import com.example.ui.theme.CadenceTheme
import com.example.ui.workout.StackedWorkoutCardDeck
import com.example.ui.workout.WorkoutZoneViewModel
import com.example.ui.workout.rememberWorkoutDeckState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PerformanceAndGestureRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleSetCards(count: Int): List<WorkoutCard.ExerciseSetCard> {
        val sets = (0 until count).map { idx ->
            SessionSetRecordItem(
                id = 100L + idx,
                sessionExerciseId = 10L,
                setIndex = idx,
                cardOrder = idx,
                plannedWeight = 80.0,
                plannedReps = 8,
                actualWeight = 80.0,
                actualReps = 8,
                isCompleted = false
            )
        }
        val exercise = SessionExerciseDetail(
            id = 10L,
            sessionId = 1L,
            exerciseName = "Barbell Row",
            sortOrder = 0,
            isDropset = false,
            supersetGroupId = null,
            plannedSets = count,
            plannedReps = 8,
            plannedWeight = 80.0,
            restSeconds = 90,
            machineSettings = emptyList(),
            isCompleted = false,
            sets = sets
        )
        return sets.mapIndexed { idx, setRecord ->
            WorkoutCard.ExerciseSetCard(
                cardOrder = idx,
                sessionExercise = exercise,
                setRecord = setRecord,
                setNumberInExercise = idx + 1,
                totalSetsInExercise = count,
                supersetLabel = null,
                supersetNextExerciseName = null,
                allExerciseSets = sets
            )
        }
    }

    @Test
    fun `rapid consecutive card throws advance strictly in order without waiting for exit animations`() {
        val cards = sampleSetCards(6)
        val committed = mutableListOf<Int>()
        var currentIndexState by androidx.compose.runtime.mutableIntStateOf(0)
        var capturedDeckState: com.example.ui.workout.WorkoutDeckState? = null

        composeRule.setContent {
            CadenceTheme {
                val deckState = rememberWorkoutDeckState(initialIndex = 0)
                capturedDeckState = deckState
                StackedWorkoutCardDeck(
                    cards = cards,
                    currentIndex = currentIndexState,
                    deckState = deckState,
                    reducedMotion = false,
                    onIndexCommitted = { idx ->
                        committed.add(idx)
                        currentIndexState = idx
                    },
                    modifier = Modifier.fillMaxSize()
                ) { cardIndex, card, layerState ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(if (layerState.isTopCard) "top_card_$cardIndex" else "bg_card_$cardIndex")
                    ) {
                        Text("Card ${card.stableKey}")
                    }
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(0, capturedDeckState?.displayedIndex)

        // Disable auto-advance so we explicitly test throwing consecutive cards inside <20ms gaps
        // while previous cards' ~350ms exit springs are still running simultaneously!
        composeRule.mainClock.autoAdvance = false

        for (step in 0 until 5) {
            composeRule.onNodeWithTag("workout_card_deck").performTouchInput {
                swipeLeft(
                    startX = width * 0.8f,
                    endX = width * 0.15f,
                    durationMillis = 50L
                )
            }
            // Advance only 1 frame (16ms), far shorter than exit spring duration (~350ms)
            composeRule.mainClock.advanceTimeBy(16L)
            assertEquals(
                "Card must advance immediately to ${step + 1} without awaiting previous card exit",
                step + 1,
                capturedDeckState?.displayedIndex
            )
        }

        assertEquals(listOf(1, 2, 3, 4, 5), committed)
        assertTrue(
            "Multiple thrown cards should be animating off-screen concurrently",
            (capturedDeckState?.exitingCards?.size ?: 0) >= 2
        )

        // Attempt another strong throw on the final card (index 5): must rubber-band back and NOT skip past end
        composeRule.onNodeWithTag("workout_card_deck").performTouchInput {
            swipeLeft(
                startX = width * 0.8f,
                endX = width * 0.15f,
                durationMillis = 50L
            )
        }
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()

        assertEquals(5, capturedDeckState?.displayedIndex)
        assertEquals(listOf(1, 2, 3, 4, 5), committed)
        assertEquals(
            "All exiting cards should clean up once springs settle",
            0,
            capturedDeckState?.exitingCards?.size
        )
    }

    @Test
    fun `continuous 2D card dragging runs in graphicsLayer without recomposing cards per move`() {
        val cards = sampleSetCards(4)
        var card0Compositions = 0
        var currentIndexState by androidx.compose.runtime.mutableIntStateOf(0)

        composeRule.setContent {
            CadenceTheme {
                val deckState = rememberWorkoutDeckState(initialIndex = 0)
                StackedWorkoutCardDeck(
                    cards = cards,
                    currentIndex = currentIndexState,
                    deckState = deckState,
                    reducedMotion = false,
                    onIndexCommitted = { currentIndexState = it },
                    modifier = Modifier.fillMaxSize()
                ) { cardIndex, _, layerState ->
                    if (cardIndex == 0 && layerState.isTopCard) {
                        SideEffect { card0Compositions++ }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text("Card $cardIndex")
                    }
                }
            }
        }

        composeRule.waitForIdle()
        val initialCompositions = card0Compositions

        composeRule.onNodeWithTag("workout_card_deck").performTouchInput {
            down(Offset(width * 0.5f, height * 0.5f))
            repeat(12) {
                moveBy(Offset(-18f, -4f))
                advanceEventTime(16L)
            }
            cancel()
        }
        composeRule.waitForIdle()

        // Drag start/cancel may flip at most once for Layer +4 mount, NOT once per pointer move!
        assertTrue(
            "Expected draw-phase drag with minimal compositions (initial=$initialCompositions, after=$card0Compositions)",
            card0Compositions - initialCompositions <= 2
        )
    }

    @Test
    fun `workout timer ticks update clockState without re-emitting WorkoutZoneUiState`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = WorkoutRepository(db, db.workoutDao(), prefs)
        val timerScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val restController = RestTimerController(context, prefs, timerScope, isAppInForeground = { true })

        try {
            val programId = (repo.createProgram(CalendarDate.today(), "Bench Focus") as ScheduleActionResult.Success).programId
            repo.saveExercise(
                item = ProgramExerciseItem(
                    id = 0L,
                    programId = programId,
                    exerciseName = "Bench Press",
                    muscleGroup = "Chest",
                    sortOrder = 0,
                    isDropset = false,
                    supersetGroupId = null,
                    plannedSets = 2,
                    plannedReps = 8,
                    plannedWeight = 80.0,
                    restSeconds = 60,
                    machineSettings = emptyList(),
                    sets = listOf(
                        ProgramSetItem(0L, 0, 80.0, 8),
                        ProgramSetItem(0L, 1, 80.0, 8)
                    ),
                    dropsetStages = emptyList(),
                    autoRestBetweenSets = false,
                    autoRestDurationSeconds = 60
                )
            )
            var fakeNowMillis = System.currentTimeMillis()
            val vm = WorkoutZoneViewModel(
                initialProgramId = programId,
                initialSessionId = null,
                repository = repo,
                restTimerController = restController,
                isBuildMode = false,
                nowMillisProvider = { fakeNowMillis }
            )

            // Keep active collectors open on both flows and pump Robolectric's Main Looper
            val mainLooper = org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            val collectorJob = launch(Dispatchers.Unconfined) {
                launch { vm.uiState.collect {} }
                launch { vm.clockState.collect {} }
            }
            try {
                val loadDeadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5)
                while ((vm.uiState.value.isLoading || vm.uiState.value.session == null) && System.nanoTime() < loadDeadline) {
                    mainLooper.idle()
                    if (vm.uiState.value.isLoading || vm.uiState.value.session == null) {
                        Thread.sleep(10L)
                    }
                }
                val loadedState = vm.uiState.value
                assertTrue("Expected workout session to finish loading", !loadedState.isLoading && loadedState.session != null)

                val baseStart = loadedState.session?.lastResumedAtMillis ?: System.currentTimeMillis()
                fakeNowMillis = baseStart
                val initialClock = vm.clockState.value

                fakeNowMillis = baseStart + 2_500L
                mainLooper.idleFor(1_200L, java.util.concurrent.TimeUnit.MILLISECONDS)
                val laterClock = vm.clockState.value
                val laterState = vm.uiState.value

                assertTrue(
                    "Clock state should advance independently (initial=${initialClock.elapsedSessionSeconds}, later=${laterClock.elapsedSessionSeconds})",
                    laterClock.elapsedSessionSeconds >= initialClock.elapsedSessionSeconds + 2
                )
                assertSame(
                    "WorkoutZoneUiState instance must remain identical across pure timer ticks",
                    loadedState,
                    laterState
                )
            } finally {
                collectorJob.cancel()
            }
        } finally {
            timerScope.cancel()
            db.close()
        }
    }

}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class MainActivityTabNavigationPerfRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `rapid bottom tab switches respond immediately across all 3 tabs`() {
        composeRule.mainClock.advanceTimeBy(1_600L)
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodes(hasTestTag("nav_calendar")).fetchSemanticsNodes().isNotEmpty()
        }

        // Rapidly cycle across all 3 tabs multiple rounds
        val tabs = listOf("nav_settings", "nav_saved_programs", "nav_calendar")
        repeat(2) {
            tabs.forEach { tag ->
                composeRule.onNodeWithTag(tag).performClick()
            }
        }

        composeRule.onNodeWithTag("nav_calendar").assertIsDisplayed()
        assertTrue(
            "Quote Museum navigation item must not exist",
            composeRule.onAllNodes(hasTestTag("nav_quote_museum")).fetchSemanticsNodes().isEmpty()
        )
    }
}
