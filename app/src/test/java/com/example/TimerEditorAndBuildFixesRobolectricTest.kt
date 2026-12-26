package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.local.WorkoutSessionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.WorkoutRepository
import com.example.domain.ActiveRestTimerState
import com.example.domain.BuildWorkoutStage
import com.example.domain.CalendarDate
import com.example.domain.ProgramBuilderDraft
import com.example.domain.ProgramBuilderEngine
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.REST_ALARM_MAX_DURATION_MS
import com.example.domain.RestTimerStatus
import com.example.domain.SessionStatus
import com.example.timer.RestTimerAlertPlayer
import com.example.timer.RestTimerController
import com.example.timer.RestTimerNotifications
import com.example.ui.editor.ExerciseEditorSheet
import com.example.ui.theme.CadenceTheme
import com.example.ui.workout.BuildFinalCardActionsFace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimerEditorAndBuildFixesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: CadenceDatabase
    private lateinit var prefs: UserPreferencesRepository
    private lateinit var repo: WorkoutRepository
    private lateinit var testScope: CoroutineScope
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setup() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        context = app
        db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = UserPreferencesRepository(context)
        repo = WorkoutRepository(db, db.workoutDao(), prefs)
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        runBlocking { prefs.clearRestTimerState() }
    }

    @After
    fun tearDown() {
        testScope.cancel()
        db.close()
        notificationManager.cancelAll()
    }

    // ---- PART 5–8: REST TIMER COUNT-UP FIX & COLD-START ALARM RELIABILITY ----

    @Test
    fun ongoingNotification_disablesChronometerWhenDeadlineReachedOrPassed() {
        val now = 1_700_000_060_000L

        val expiredNotification = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Squat",
            remainingSeconds = 0,
            isPaused = false,
            sessionId = 7L,
            endEpochMillis = now - 5_000L,
            isMuted = false,
            nowEpochMillis = now
        )

        assertFalse(expiredNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertEquals("Rest complete · 00:00", expiredNotification.extras.getString(Notification.EXTRA_TITLE))

        val futureNotification = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Squat",
            remainingSeconds = 45,
            isPaused = false,
            sessionId = 7L,
            endEpochMillis = now + 45_000L,
            isMuted = false,
            nowEpochMillis = now
        )

        assertTrue(futureNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(futureNotification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(futureNotification.timeoutAfter > 0L)
    }

    @Test
    fun coldProcessReceiver_hydratesFromDataStoreAndFiresExpiryOnce() = runBlocking {
        val clock = AtomicLong(1_700_000_000_000L)
        val endMillis = clock.get() + 60_000L

        prefs.saveRestTimerState(
            ActiveRestTimerState(
                sessionId = 99L,
                restCardId = 12L,
                exerciseLabel = "Overhead Press",
                totalSeconds = 60,
                startEpochMillis = clock.get(),
                endEpochMillis = endMillis,
                isPaused = false,
                pausedRemainingSeconds = 0,
                isMuted = false,
                expiredUnacknowledged = false,
                status = RestTimerStatus.RUNNING
            )
        )

        // Fresh controller simulating a killed process woken up by AlarmManager
        val coldController = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { false },
            nowMillisProvider = { clock.get() }
        )

        // Move time past deadline (even if AlarmManager fired late)
        clock.set(endMillis + 15_000L)
        coldController.handleTimerReachedZero(expectedEndMillis = endMillis)

        val stateAfterExpiry = coldController.state.value
        assertTrue(stateAfterExpiry.isActive)
        assertTrue(stateAfterExpiry.expiredUnacknowledged)
        assertEquals(0, stateAfterExpiry.remainingSeconds(clock.get()))
        assertEquals(0, stateAfterExpiry.remainingSeconds(clock.get() + 120_000L))
        assertEquals(RestTimerStatus.ALARM_ACTIVE, stateAfterExpiry.resolvedStatus)

        // Second duplicate call for the same end timestamp must remain idempotent
        coldController.handleTimerReachedZero(expectedEndMillis = endMillis)
        assertEquals(0, coldController.state.value.remainingSeconds(clock.get() + 300_000L))
    }

    @Test
    fun alertPlayer_returnsTruthfulResultWhenSoundAndVibrationDisabled() {
        val player = RestTimerAlertPlayer(context, testScope)
        val result = player.playAlert(
            vibrationEnabled = false,
            soundEnabled = false,
            maxDurationMs = REST_ALARM_MAX_DURATION_MS
        )
        assertFalse(result.playedSound)
        assertFalse(result.playedVibration)
        assertNotNull(result.issueMessage)
        player.stop()
        assertFalse(player.isPlaying)
    }

    @Test
    fun expiredNotification_neverUsesChronometer() {
        val expired = RestTimerNotifications.buildExpiredNotification(
            context = context,
            exerciseLabel = "Deadlift",
            sessionId = 5L,
            alarmStatus = RestTimerStatus.ALARM_ACTIVE,
            issueMessage = null
        )
        assertFalse(expired.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertFalse(expired.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
    }

    // ---- PART 1 & PART 2: EXERCISE EDITOR APPLY TO ALL SETS & SINGLE-LINE + ADD SET ----

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
    fun exerciseEditor_applyToAllSetsCopiesSelectedSourceSetAndUpdatesWhenSourceChanges() {
        var savedSets: List<ProgramSetItem> = emptyList()
        var savedAutoRest = false
        var savedAutoRestDuration = 0

        val initialExercise = ProgramExerciseItem(
            id = 1L,
            programId = 10L,
            exerciseName = "Barbell Row",
            muscleGroup = "Back",
            sortOrder = 0,
            isDropset = false,
            supersetGroupId = null,
            plannedSets = 3,
            plannedReps = 8,
            plannedWeight = 60.0,
            restSeconds = 120,
            machineSettings = emptyList(),
            sets = listOf(
                ProgramSetItem(id = 11L, setIndex = 0, plannedWeight = 60.0, plannedReps = 8),
                ProgramSetItem(id = 12L, setIndex = 1, plannedWeight = 70.0, plannedReps = 10),
                ProgramSetItem(id = 13L, setIndex = 2, plannedWeight = 50.0, plannedReps = 12)
            ),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 120
        )

        composeRule.setContent {
            CadenceTheme {
                MaterialTheme {
                    ExerciseEditorSheet(
                        editingExercise = initialExercise,
                        suggestions = emptyList(),
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = {},
                        onSave = { _, _, _, sets, _, _, autoRest, autoRestDur, _ ->
                            savedSets = sets
                            savedAutoRest = autoRest
                            savedAutoRestDuration = autoRestDur
                        }
                    )
                }
            }
        }

        // Select Set 2 as source and apply its values to all sets
        composeRule.onNodeWithTag("set_source_badge_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("apply_to_all_sets_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("apply_to_all_sets_summary").performScrollTo().assertTextContains("Set 2", substring = true)

        // Change Set 3 values, select Set 3 as source, and apply again
        composeRule.onNodeWithTag("set_weight_input_2").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("set_weight_input_2").performTextInput("82.5")
        composeRule.onNodeWithTag("set_reps_input_2").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("set_reps_input_2").performTextInput("6")
        composeRule.onNodeWithTag("set_source_badge_2").performScrollTo().performClick()
        composeRule.onNodeWithTag("apply_to_all_sets_button").performScrollTo().performClick()

        composeRule.onNodeWithTag("save_exercise_button").performClick()

        assertEquals(3, savedSets.size)
        assertEquals(listOf(11L, 12L, 13L), savedSets.map { it.id })
        savedSets.forEach { set ->
            assertEquals(82.5, set.plannedWeight, 0.001)
            assertEquals(6, set.plannedReps)
        }
        // Exercise-level settings untouched
        assertTrue(savedAutoRest)
        assertEquals(120, savedAutoRestDuration)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h740dp-xxhdpi")
    fun exerciseEditor_addSetButtonStaysSingleLineOnNarrowScreen() {
        composeRule.setContent {
            CadenceTheme {
                MaterialTheme {
                    ExerciseEditorSheet(
                        editingExercise = null,
                        suggestions = emptyList(),
                        previousPerformanceMap = emptyMap(),
                        weightUnit = "kg",
                        defaultRestSeconds = 90,
                        onDismiss = {},
                        onSave = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        val addSetTextNode = composeRule.onNodeWithText("+ Add Set", useUnmergedTree = true)
        addSetTextNode.assertIsDisplayed()

        val textLayouts = mutableListOf<TextLayoutResult>()
        val action = addSetTextNode.fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)
        assertNotNull("Expected TextLayoutResult semantics on '+ Add Set'", action)
        action!!.action?.invoke(textLayouts)
        assertTrue("Expected non-empty text layout for '+ Add Set'", textLayouts.isNotEmpty())
        assertEquals("'+ Add Set' must stay on one single line", 1, textLayouts.first().lineCount)
    }

    // ---- PART 3: FINAL CARD ACTION BACK FACE ----

    @Test
    fun finalCardBackFace_exposesAllThreeActionsAndFinishCallback() {
        val addedExercise = AtomicBoolean(false)
        val addedRest = AtomicBoolean(false)
        val finished = AtomicBoolean(false)
        val flippedBack = AtomicBoolean(false)

        composeRule.setContent {
            CadenceTheme {
                MaterialTheme {
                    BuildFinalCardActionsFace(
                        completedSetCards = 6,
                        totalSetCards = 6,
                        onAddNewExercise = { addedExercise.set(true) },
                        onAddRest = { addedRest.set(true) },
                        onFinishWorkout = { finished.set(true) },
                        onFlipBack = { flippedBack.set(true) }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("final_card_add_exercise_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("final_card_add_rest_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("final_card_finish_workout_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("final_card_back_button").assertIsDisplayed().performClick()

        assertTrue(addedExercise.get())
        assertTrue(addedRest.get())
        assertTrue(finished.get())
        assertTrue(flippedBack.get())
    }

    // ---- PART 4: DELETE EXERCISE + AUTO VS MANUAL REST + SUPERSET CLEANUP + UNDO ----

    @Test
    fun deleteBuildExercise_removesOnlyTrackedAutoRestsPreservesManualRestCleansSupersetAndUndoesCleanly() = runBlocking {
        val sessionId = db.workoutDao().insertSession(
            WorkoutSessionEntity(
                sourceProgramId = null,
                programName = "Live Build Test",
                scheduledDateEpochDay = CalendarDate.today().epochDay,
                startedAtMillis = 1_700_000_000_000L,
                accumulatedActiveMillis = 0L,
                lastResumedAtMillis = 1_700_000_000_000L,
                status = SessionStatus.ACTIVE.name,
                currentExerciseIndex = 0
            )
        )

        // Exercise 1 with 2 sets + 1 auto-generated rest card between them
        repo.addExerciseToBuildSession(
            sessionId = sessionId,
            exerciseName = "Bench Press",
            muscleGroup = "Chest",
            isDropset = false,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 60.0, plannedReps = 8),
                ProgramSetItem(setIndex = 1, plannedWeight = 60.0, plannedReps = 8)
            ),
            machineSettings = emptyList(),
            dropsetStages = emptyList(),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 90
        )

        // Manual rest added by user (must be preserved when Bench Press is deleted)
        repo.addRestCardToBuildSession(
            sessionId = sessionId,
            durationSeconds = 120,
            insertAfterCardIndex = 2
        )

        // Exercise 2 with 1 set
        repo.addExerciseToBuildSession(
            sessionId = sessionId,
            exerciseName = "Pull Up",
            muscleGroup = "Back",
            isDropset = false,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 0.0, plannedReps = 10)
            ),
            machineSettings = emptyList(),
            dropsetStages = emptyList(),
            autoRestBetweenSets = false,
            autoRestDurationSeconds = 90
        )

        val before = repo.observeSessionById(sessionId).first()!!
        val benchEx = before.exercises.first { it.exerciseName == "Bench Press" }
        val pullUpEx = before.exercises.first { it.exerciseName == "Pull Up" }

        // Link Bench Press and Pull Up into a superset and complete Bench set 1
        db.workoutDao().updateSessionExerciseSupersetGroup(benchEx.id, "ss-1")
        db.workoutDao().updateSessionExerciseSupersetGroup(pullUpEx.id, "ss-1")
        repo.updateSetRecord(benchEx.sets.first().id, actualWeight = 65.0, actualReps = 9, isCompleted = true)

        // Verify draft JSON round-trips autoRestIdsBySessionExId cleanly
        val draftBefore = repo.getProgramBuilderDraft(sessionId)!!
        assertEquals(1, draftBefore.autoRestIdsBySessionExId[benchEx.id]?.size)
        val roundTripped = ProgramBuilderEngine.deserialize(ProgramBuilderEngine.serialize(draftBefore))!!
        assertEquals(draftBefore.autoRestIdsBySessionExId, roundTripped.autoRestIdsBySessionExId)

        // Delete Bench Press
        val snapshot = repo.removeExerciseFromBuildSession(sessionId, benchEx.id)
        assertNotNull(snapshot)

        val afterDelete = repo.observeSessionById(sessionId).first()!!
        assertEquals(1, afterDelete.exercises.size)
        assertEquals("Pull Up", afterDelete.exercises.first().exerciseName)
        // Lone survivor's superset group must be cleared
        assertNull(afterDelete.exercises.first().supersetGroupId)
        // Auto-rest (90s) deleted; manual rest (120s) preserved
        val remainingRests = db.workoutDao().getSessionRestItems(sessionId)
        assertEquals(1, remainingRests.size)
        assertEquals(120, remainingRests.first().durationSeconds)

        // Undo deletion restores Bench Press, its completed set values, its auto-rest, and superset links
        assertTrue(repo.restoreDeletedBuildExercise(snapshot!!))

        val afterUndo = repo.observeSessionById(sessionId).first()!!
        assertEquals(2, afterUndo.exercises.size)
        val restoredBench = afterUndo.exercises.first { it.exerciseName == "Bench Press" }
        val restoredPullUp = afterUndo.exercises.first { it.exerciseName == "Pull Up" }
        assertEquals("ss-1", restoredBench.supersetGroupId)
        assertEquals("ss-1", restoredPullUp.supersetGroupId)
        assertTrue(restoredBench.sets.first().isCompleted)
        assertEquals(65.0, restoredBench.sets.first().actualWeight, 0.001)
        assertEquals(9, restoredBench.sets.first().actualReps)
        assertEquals(2, db.workoutDao().getSessionRestItems(sessionId).size)
    }

    @Test
    fun programBuilderDraft_deserializeLegacyJsonWithoutAutoRestIdsSucceeds() {
        val legacyDraft = ProgramBuilderDraft(
            sessionId = 1L,
            programName = "Legacy",
            isBuilderActive = true,
            buildStage = BuildWorkoutStage.TRAINING
        )
        val legacyJson = ProgramBuilderEngine.serialize(legacyDraft)
            .replace(Regex("\"autoRestIdsBySessionExId\":\\{[^}]*\\},?"), "")
        val parsed = ProgramBuilderEngine.deserialize(legacyJson)
        assertNotNull(parsed)
        assertTrue(parsed!!.autoRestIdsBySessionExId.isEmpty())
    }
}
