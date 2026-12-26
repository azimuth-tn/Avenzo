package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.local.ProgramExerciseEntity
import com.example.data.local.SessionExerciseEntity
import com.example.data.local.SessionRestItemEntity
import com.example.data.local.SessionSetRecordEntity
import com.example.data.local.WorkoutProgramEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.WorkoutRepository
import com.example.domain.ActiveRestTimerState
import com.example.domain.CalendarDate
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.REST_ALARM_MAX_DURATION_MS
import com.example.domain.RestTimerStatus
import com.example.domain.SessionStatus
import com.example.domain.WeightProgressionEngine
import com.example.timer.RestTimerAlertPlayer
import com.example.timer.RestTimerController
import com.example.timer.RestTimerNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RestTimerAndProgressionRobolectricTest {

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

    // ---- PART 1: BACKGROUND REST TIMER & SYNCHRONIZED NOTIFICATIONS ----

    @Test
    fun ongoingNotification_usesNativeChronometerCountdownAndPassesSessionId() {
        val now = 1_700_000_000_000L
        val end = now + 90_000L

        val runningNotification = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Bench Press",
            remainingSeconds = 90,
            isPaused = false,
            sessionId = 42L,
            endEpochMillis = end,
            isMuted = false
        )

        assertTrue(runningNotification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(end, runningNotification.`when`)
        assertTrue(runningNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(runningNotification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertTrue(runningNotification.extras.getBoolean(Notification.EXTRA_SHOW_WHEN))
        assertEquals("Rest timer", runningNotification.extras.getString(Notification.EXTRA_TITLE))

        val returnIntent = RestTimerNotifications.buildReturnToWorkoutIntent(context, sessionId = 42L)
        assertTrue(returnIntent.getBooleanExtra(RestTimerNotifications.EXTRA_OPEN_ACTIVE_WORKOUT, false))
        assertEquals(42L, returnIntent.getLongExtra(RestTimerNotifications.EXTRA_WORKOUT_SESSION_ID, -1L))

        val actionTitles = runningNotification.actions?.map { it.title.toString() }.orEmpty()
        assertTrue(actionTitles.contains("Return to Workout"))
        assertTrue(actionTitles.contains("Skip rest"))

        val pausedNotification = RestTimerNotifications.buildOngoingNotification(
            context = context,
            exerciseLabel = "Bench Press",
            remainingSeconds = 45,
            isPaused = true,
            sessionId = 42L,
            endEpochMillis = 0L,
            isMuted = false
        )
        assertFalse(pausedNotification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(pausedNotification.extras.getString(Notification.EXTRA_TITLE).orEmpty().contains("paused", ignoreCase = true))
    }

    @Test
    fun backgroundTimer_persistsAbsoluteTimestampsAndRecalculatesWithoutDrift() = runBlocking {
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val inForeground = AtomicBoolean(true)
        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { inForeground.get() },
            nowMillisProvider = { fakeClock.get() }
        )

        controller.startRestAsync(sessionId = 7L, exerciseLabel = "Squat", durationSeconds = 90, restCardId = 99L)
        val started = prefs.getActiveRestSnapshot()
        assertEquals(7L, started.sessionId)
        assertEquals(99L, started.restCardId)
        assertEquals(fakeClock.get(), started.startEpochMillis)
        assertEquals(fakeClock.get() + 90_000L, started.endEpochMillis)
        assertEquals(RestTimerStatus.RUNNING, started.resolvedStatus)

        // Simulate leaving app for 35 seconds (no UI ticker required)
        inForeground.set(false)
        fakeClock.addAndGet(35_000L)
        assertEquals(55, controller.state.value.remainingSeconds(fakeClock.get()))

        // Return to foreground: remaining time must still match absolute endEpochMillis exactly
        inForeground.set(true)
        controller.onAppEnteredForegroundAsync()
        assertEquals(55, controller.state.value.remainingSeconds(fakeClock.get()))
        assertEquals(RestTimerStatus.RUNNING, controller.state.value.resolvedStatus)

        // Simulate process restart while rest is still running
        val controller2 = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { true },
            nowMillisProvider = { fakeClock.get() }
        )
        controller2.restoreOnProcessStart()
        assertEquals(55, controller2.state.value.remainingSeconds(fakeClock.get()))
        assertEquals(started.endEpochMillis, controller2.state.value.endEpochMillis)
        controller2.skipRestAsync()
    }

    @Test
    fun expiredNotification_cancelsOngoingAndSyncsMuteAndAutoStopActions() {
        RestTimerNotifications.showOngoingNotification(
            context = context,
            exerciseLabel = "Deadlift",
            remainingSeconds = 30,
            isPaused = false,
            sessionId = 15L,
            endEpochMillis = System.currentTimeMillis() + 30_000L
        )
        val shadowNm = shadowOf(notificationManager)
        assertNotNull(shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_ONGOING))

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Deadlift",
            sessionId = 15L,
            alarmStatus = RestTimerStatus.ALARM_ACTIVE
        )
        assertNull(shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_ONGOING))
        val ringing = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(ringing)
        assertTrue(ringing.actions.map { it.title.toString() }.contains("Return to Workout"))
        assertTrue(ringing.actions.map { it.title.toString() }.contains("Mute Alarm"))

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Deadlift",
            sessionId = 15L,
            alarmStatus = RestTimerStatus.ALARM_MUTED
        )
        val muted = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertTrue(muted.extras.getString(Notification.EXTRA_TITLE).orEmpty().contains("muted", ignoreCase = true))
        assertFalse(muted.actions.map { it.title.toString() }.contains("Mute Alarm"))

        RestTimerNotifications.showExpiredNotification(
            context = context,
            exerciseLabel = "Deadlift",
            sessionId = 15L,
            alarmStatus = RestTimerStatus.ALARM_AUTO_STOPPED
        )
        val autoStopped = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertTrue(autoStopped.actions.map { it.title.toString() }.contains("Return to Workout"))
        assertFalse(autoStopped.actions.map { it.title.toString() }.contains("Mute Alarm"))
    }

    // ---- PART 2: AUTOMATIC 10-SECOND ALARM, MUTE & REST CARD SEPARATION ----

    @Test
    fun restAlarm_autoStopsAfterTenSecondsWithoutCompletingRestCard() = runBlocking {
        prefs.setAlarmSoundEnabled(true)
        prefs.setVibrationEnabled(true)
        prefs.setFocusPeriodSeconds(15)

        val sessionId = db.workoutDao().insertSession(
            WorkoutSessionEntity(
                sourceProgramId = null,
                programName = "Upper",
                scheduledDateEpochDay = CalendarDate.today().epochDay,
                startedAtMillis = 1_000L,
                lastResumedAtMillis = 1_000L,
                status = SessionStatus.ACTIVE.name
            )
        )
        db.workoutDao().insertSessionRestItems(
            listOf(
                SessionRestItemEntity(
                    sessionId = sessionId,
                    cardOrder = 0,
                    durationSeconds = 60,
                    nextLabel = "Row",
                    isCompleted = false
                )
            )
        )
        val restId = db.workoutDao().getSessionRestItems(sessionId).single().id

        val fakeClock = AtomicLong(1_700_000_000_000L)
        val inForeground = AtomicBoolean(false)
        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { inForeground.get() },
            nowMillisProvider = { fakeClock.get() }
        )

        controller.startRestAsync(sessionId, "Row", durationSeconds = 60, restCardId = restId)
        val expectedEnd = fakeClock.get() + 60_000L
        fakeClock.set(expectedEnd)

        // Fire concurrent duplicate expiry callbacks to ensure only one alarm session starts
        listOf(
            async { controller.handleTimerReachedZero(expectedEndMillis = expectedEnd) },
            async { controller.handleTimerReachedZero(expectedEndMillis = expectedEnd) },
            async { controller.handleTimerReachedZero(expectedEndMillis = 0L) }
        ).awaitAll()

        val ringingState = controller.state.value
        assertEquals(RestTimerStatus.ALARM_ACTIVE, ringingState.resolvedStatus)
        assertEquals(expectedEnd + REST_ALARM_MAX_DURATION_MS, ringingState.alarmEndsAtEpochMillis)
        assertTrue(ringingState.expiredUnacknowledged)

        val shadowNm = shadowOf(notificationManager)
        val expiredNotif = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(expiredNotif)
        assertTrue(expiredNotif.actions.map { it.title.toString() }.contains("Mute Alarm"))

        // Advance past 10s auto-stop cap and trigger auto-stop
        val alarmEnd = ringingState.alarmEndsAtEpochMillis
        fakeClock.set(alarmEnd)
        controller.handleAlarmAutoStopped(expectedAlarmEndMillis = alarmEnd)

        val autoStoppedState = controller.state.value
        assertEquals(RestTimerStatus.ALARM_AUTO_STOPPED, autoStoppedState.resolvedStatus)
        assertEquals(0L, autoStoppedState.alarmEndsAtEpochMillis)
        assertTrue(autoStoppedState.expiredUnacknowledged)

        // CRITICAL: Rest card must NOT be marked thrown/completed by 10s alarm auto-stop
        val persistedRest = db.workoutDao().getSessionRestItems(sessionId).single()
        assertFalse(persistedRest.isCompleted)

        // Notification must reflect stopped alarm (no Mute button)
        val updatedNotif = shadowNm.getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertFalse(updatedNotif.actions.map { it.title.toString() }.contains("Mute Alarm"))

        // Starting a new rest must NOT inherit old alarm or mute state
        controller.startRestAsync(sessionId, "Overhead Press", durationSeconds = 45, restCardId = restId)
        val restarted = controller.state.value
        assertEquals(RestTimerStatus.RUNNING, restarted.resolvedStatus)
        assertFalse(restarted.isMuted)
        assertFalse(restarted.expiredUnacknowledged)
        assertEquals(0L, restarted.alarmEndsAtEpochMillis)
        controller.skipRestAsync()
    }

    @Test
    fun muteAlarm_stopsAlarmAndUpdatesNotificationWithoutCompletingRest() = runBlocking {
        prefs.setAlarmSoundEnabled(true)
        prefs.setVibrationEnabled(true)
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { false },
            nowMillisProvider = { fakeClock.get() }
        )

        controller.startRestAsync(sessionId = 11L, exerciseLabel = "Curl", durationSeconds = 30, restCardId = 5L)
        fakeClock.addAndGet(30_000L)
        controller.handleTimerReachedZero()
        assertEquals(RestTimerStatus.ALARM_ACTIVE, controller.state.value.resolvedStatus)

        controller.muteAlarmAsync()
        val muted = controller.state.value
        assertTrue(muted.isMuted)
        assertEquals(RestTimerStatus.ALARM_MUTED, muted.resolvedStatus)
        assertEquals(0L, muted.alarmEndsAtEpochMillis)
        assertTrue(muted.expiredUnacknowledged)

        val notif = shadowOf(notificationManager).getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(notif)
        assertTrue(notif.extras.getString(Notification.EXTRA_TITLE).orEmpty().contains("muted", ignoreCase = true))
        assertFalse(notif.actions.map { it.title.toString() }.contains("Mute Alarm"))

        // Throwing/completing rest clears both notifications and timer state
        controller.skipRestAsync()
        assertFalse(controller.state.value.isActive)
        assertNull(shadowOf(notificationManager).getNotification(RestTimerNotifications.NOTIFICATION_ID_ONGOING))
        assertNull(shadowOf(notificationManager).getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED))
    }

    @Test
    fun restoreAndForeground_stopAlarmWhenTenSecondWindowElapsedInBackground() = runBlocking {
        val now = 1_700_000_000_000L
        val fakeClock = AtomicLong(now + 12_000L)
        prefs.saveRestTimerState(
            ActiveRestTimerState(
                sessionId = 20L,
                exerciseLabel = "Press",
                totalSeconds = 60,
                startEpochMillis = now - 60_000L,
                endEpochMillis = 0L,
                restCardId = 8L,
                isPaused = false,
                expiredUnacknowledged = true,
                status = RestTimerStatus.ALARM_ACTIVE,
                alarmStartedAtEpochMillis = now,
                alarmEndsAtEpochMillis = now + REST_ALARM_MAX_DURATION_MS
            )
        )

        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { false },
            nowMillisProvider = { fakeClock.get() }
        )
        controller.restoreOnProcessStart()
        assertEquals(RestTimerStatus.ALARM_AUTO_STOPPED, controller.state.value.resolvedStatus)
        assertEquals(0L, controller.state.value.alarmEndsAtEpochMillis)
        assertTrue(controller.state.value.expiredUnacknowledged)
    }

    @Test
    fun alertPlayer_autoStopsOnceAndCancelsCallbackWhenStoppedEarly() = runBlocking {
        val autoStopCount = AtomicInteger(0)
        val player = RestTimerAlertPlayer(context, testScope)

        player.playAlert(
            vibrationEnabled = true,
            soundEnabled = false,
            maxDurationMs = 80L,
            onAutoStopped = { autoStopCount.incrementAndGet() }
        )
        delay(200L)
        assertEquals(1, autoStopCount.get())
        assertFalse(player.isPlaying)

        // Manual stop before deadline must suppress auto-stop callback
        player.playAlert(
            vibrationEnabled = true,
            soundEnabled = false,
            maxDurationMs = 500L,
            onAutoStopped = { autoStopCount.incrementAndGet() }
        )
        delay(40L)
        player.stop()
        delay(600L)
        assertEquals(1, autoStopCount.get())
        assertFalse(player.isPlaying)
    }

    // ---- PART 3: SMART WEIGHT PROGRESSION ENGINE (EXACT RULES) ----

    @Test
    fun progressionRule_matchesAllRequiredExamples() {
        assertEquals(listOf(54.0, 54.0, 54.0), WeightProgressionEngine.computeSuggestedWeights(listOf(50.0, 54.0, 54.0)))
        assertEquals(listOf(57.0, 54.0, 54.0), WeightProgressionEngine.computeSuggestedWeights(listOf(57.0, 54.0, 54.0)))
        assertEquals(listOf(55.0, 55.0, 55.0), WeightProgressionEngine.computeSuggestedWeights(listOf(50.0, 52.0, 55.0)))
        assertEquals(listOf(60.0, 55.0, 57.0), WeightProgressionEngine.computeSuggestedWeights(listOf(60.0, 55.0, 57.0)))
        assertEquals(listOf(45.0, 45.0, 45.0), WeightProgressionEngine.computeSuggestedWeights(listOf(45.0, 45.0, 45.0)))
    }

    @Test
    fun progressionRule_handlesSpecialCasesCleanly() {
        // Single set stays as-is
        assertEquals(listOf(80.0), WeightProgressionEngine.computeSuggestedWeights(listOf(80.0)))

        // Empty / invalid returns empty (caller keeps prescription)
        assertTrue(WeightProgressionEngine.computeSuggestedWeights(emptyList()).isEmpty())

        // Bodyweight never invents external load
        assertEquals(listOf(0.0, 0.0, 0.0), WeightProgressionEngine.computeSuggestedWeights(listOf(0.0, 0.0, 0.0)))

        // Dropset stages never promote later weight upward across stages
        assertEquals(
            listOf(20.0, 30.0, 40.0),
            WeightProgressionEngine.computeSuggestedWeights(listOf(20.0, 30.0, 40.0), isDropset = true)
        )
        assertEquals(
            listOf(40.0, 30.0, 20.0),
            WeightProgressionEngine.computeSuggestedWeights(listOf(40.0, 30.0, 20.0), isDropset = true)
        )

        // Different set counts: carry forward last valid suggestion when expanding, trim when shrinking
        assertEquals(
            listOf(54.0, 54.0, 54.0, 54.0),
            WeightProgressionEngine.computeSuggestedWeights(listOf(50.0, 54.0, 54.0), targetSetCount = 4)
        )
        assertEquals(
            listOf(60.0, 55.0),
            WeightProgressionEngine.computeSuggestedWeights(listOf(60.0, 55.0, 57.0), targetSetCount = 2)
        )
    }

    @Test
    fun repository_appliesProgressionWithoutMutatingHistoryOrProgramPrescriptionAndSurvivesRename() = runBlocking {
        val dao = db.workoutDao()
        val today = CalendarDate.today()
        val programId = dao.insertProgram(
            WorkoutProgramEntity(dateEpochDay = today.epochDay, name = "Push Day", sortOrder = 0)
        )
        val benchId = repo.saveExercise(
            ProgramExerciseItem(
                programId = programId,
                exerciseName = "Bench Press",
                muscleGroup = "Chest",
                sortOrder = 0,
                isDropset = false,
                supersetGroupId = null,
                plannedSets = 3,
                plannedReps = 8,
                plannedWeight = 50.0,
                restSeconds = 0,
                machineSettings = emptyList(),
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 50.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 50.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 2, plannedWeight = 50.0, plannedReps = 8)
                ),
                exerciseKey = "ex_bench_stable"
            )
        )

        // Session 1: User logs 50 / 54 / 54 (completed)
        val session1Id = repo.startOrResumeSessionForProgram(programId)!!
        val s1Sets = dao.getSessionById(session1Id)!!.exercises.single().sets.sortedBy { it.setIndex }
        repo.updateSetRecord(s1Sets[0].id, actualWeight = 50.0, actualReps = 8, isCompleted = true)
        repo.updateSetRecord(s1Sets[1].id, actualWeight = 54.0, actualReps = 8, isCompleted = true)
        repo.updateSetRecord(s1Sets[2].id, actualWeight = 54.0, actualReps = 8, isCompleted = true)
        repo.completeSession(session1Id)

        // Incomplete Session 2 (must NOT corrupt progression)
        val session2Id = repo.startOrResumeSessionForProgram(programId)!!
        val s2Sets = dao.getSessionById(session2Id)!!.exercises.single().sets.sortedBy { it.setIndex }
        repo.updateSetRecord(s2Sets[0].id, actualWeight = 100.0, actualReps = 1, isCompleted = false)
        repo.discardActiveSession(session2Id)

        // Rename Bench Press -> Competition Bench while preserving exerciseKey = "ex_bench_stable"
        val existingDetail = repo.observeProgramDetail(programId).first()!!.exercises.single()
        assertEquals("ex_bench_stable", existingDetail.exerciseKey)
        repo.saveExercise(existingDetail.copy(id = benchId, exerciseName = "Competition Bench"))

        val renamedDetail = repo.observeProgramDetail(programId).first()!!.exercises.single()
        assertEquals("Competition Bench", renamedDetail.exerciseName)
        assertEquals("ex_bench_stable", renamedDetail.exerciseKey)

        // Saved program prescription must remain untouched at 50 / 50 / 50
        assertEquals(listOf(50.0, 50.0, 50.0), renamedDetail.sets.map { it.plannedWeight })

        // Session 3: Starting renamed exercise MUST receive suggested weights 54 / 54 / 54
        // while plannedWeight stays original prescription 50 / 50 / 50
        val session3Id = repo.startOrResumeSessionForProgram(programId)!!
        val s3Sets = dao.getSessionById(session3Id)!!.exercises.single().sets.sortedBy { it.setIndex }
        assertEquals(listOf(50.0, 50.0, 50.0), s3Sets.map { it.plannedWeight })
        assertEquals(listOf(54.0, 54.0, 54.0), s3Sets.map { it.actualWeight })

        // Historical Session 1 must remain strictly untouched (50 / 54 / 54)
        val s1Reloaded = dao.getSessionById(session1Id)!!.exercises.single().sets.sortedBy { it.setIndex }
        assertEquals(listOf(50.0, 54.0, 54.0), s1Reloaded.map { it.actualWeight })

        // User's manual mid-workout edit must be preserved
        repo.updateSetRecord(s3Sets[0].id, actualWeight = 52.5, actualReps = 8, isCompleted = false)
        val s3Reloaded = dao.getSessionById(session3Id)!!.exercises.single().sets.sortedBy { it.setIndex }
        assertEquals(52.5, s3Reloaded[0].actualWeight, 0.001)
    }

    @Test
    fun repository_isolatesDistinctExerciseKeysAndDropsetsFromStandardProgression() = runBlocking {
        val dao = db.workoutDao()
        val today = CalendarDate.today()
        val progId = dao.insertProgram(
            WorkoutProgramEntity(dateEpochDay = today.epochDay, name = "Isolation", sortOrder = 0)
        )

        // Completed standard "Row" with key "key_a" logged 50/55/55 -> suggests 55/55/55
        val s1 = dao.insertSession(
            WorkoutSessionEntity(
                sourceProgramId = null,
                programName = "Prev",
                scheduledDateEpochDay = today.epochDay - 1,
                startedAtMillis = 1000L,
                finishedAtMillis = 2000L,
                status = SessionStatus.COMPLETED.name
            )
        )
        val exStdId = dao.insertSessionExercise(
            SessionExerciseEntity(
                sessionId = s1,
                exerciseName = "Row",
                sortOrder = 0,
                isDropset = false,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 50.0,
                restSeconds = 0,
                isCompleted = true,
                exerciseKey = "key_a"
            )
        )
        dao.insertSessionSetRecords(
            listOf(
                SessionSetRecordEntity(sessionExerciseId = exStdId, setIndex = 0, plannedWeight = 50.0, plannedReps = 10, actualWeight = 50.0, actualReps = 10, isCompleted = true),
                SessionSetRecordEntity(sessionExerciseId = exStdId, setIndex = 1, plannedWeight = 50.0, plannedReps = 10, actualWeight = 55.0, actualReps = 10, isCompleted = true),
                SessionSetRecordEntity(sessionExerciseId = exStdId, setIndex = 2, plannedWeight = 50.0, plannedReps = 10, actualWeight = 55.0, actualReps = 10, isCompleted = true)
            )
        )

        // Program has a SEPARATE exercise also named "Row" with explicit key "key_b" (prescription 30kg)
        repo.saveExercise(
            ProgramExerciseItem(
                programId = progId,
                exerciseName = "Row",
                muscleGroup = "Back",
                sortOrder = 0,
                isDropset = false,
                supersetGroupId = null,
                plannedSets = 2,
                plannedReps = 10,
                plannedWeight = 30.0,
                restSeconds = 0,
                machineSettings = emptyList(),
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 30.0, plannedReps = 10),
                    ProgramSetItem(setIndex = 1, plannedWeight = 30.0, plannedReps = 10)
                ),
                exerciseKey = "key_b"
            )
        )

        // And a dropset "Row" with key "key_a" (must NOT inherit standard "Row" suggestions)
        repo.saveExercise(
            ProgramExerciseItem(
                programId = progId,
                exerciseName = "Row",
                muscleGroup = "Back",
                sortOrder = 1,
                isDropset = true,
                supersetGroupId = null,
                plannedSets = 2,
                plannedReps = 10,
                plannedWeight = 40.0,
                restSeconds = 0,
                machineSettings = emptyList(),
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 40.0, plannedReps = 10),
                    ProgramSetItem(setIndex = 1, plannedWeight = 25.0, plannedReps = 12)
                ),
                exerciseKey = "key_a"
            )
        )

        val newSessionId = repo.startOrResumeSessionForProgram(progId)!!
        val exList = dao.getSessionById(newSessionId)!!.exercises.sortedBy { it.exercise.sortOrder }
        assertEquals(listOf(30.0, 30.0), exList[0].sets.sortedBy { it.setIndex }.map { it.actualWeight })
        assertEquals(listOf(40.0, 25.0), exList[1].sets.sortedBy { it.setIndex }.map { it.actualWeight })

        val prevMap = repo.observePreviousPerformanceMap().first()
        val stdKeyA = prevMap["std:key_a"]
        assertNotNull(stdKeyA)
        assertEquals(listOf(55.0, 55.0, 55.0), stdKeyA!!.suggestedWeights)
    }

    @Test
    fun databaseMigration_9_to_10_backfillsExerciseKeyAndCreatesIndex() {
        val dbName = "migration_9_10_test.db"
        context.deleteDatabase(dbName)
        val helperDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(
            context.getDatabasePath(dbName),
            null
        )
        helperDb.execSQL(
            """
            CREATE TABLE `program_exercises` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `programId` INTEGER NOT NULL,
                `exerciseName` TEXT NOT NULL
            )
            """.trimIndent()
        )
        helperDb.execSQL(
            """
            CREATE TABLE `session_exercises` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `sessionId` INTEGER NOT NULL,
                `exerciseName` TEXT NOT NULL
            )
            """.trimIndent()
        )
        helperDb.execSQL("INSERT INTO `program_exercises` (`programId`, `exerciseName`) VALUES (1, '  Bench Press  ')")
        helperDb.execSQL("INSERT INTO `session_exercises` (`sessionId`, `exerciseName`) VALUES (1, 'Squat')")

        // Run MIGRATION_9_10 directly via SupportSQLiteDatabase wrapper
        val migratedDb = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(10) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                        override fun onUpgrade(
                            db: androidx.sqlite.db.SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int
                        ) {}
                    })
                    .build()
            ).writableDatabase

        CadenceDatabase.MIGRATION_9_10.migrate(migratedDb)

        migratedDb.query("SELECT `exerciseKey` FROM `program_exercises`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("bench press", c.getString(0))
        }
        migratedDb.query("SELECT `exerciseKey` FROM `session_exercises`").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("squat", c.getString(0))
        }
        migratedDb.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_session_exercises_exerciseKey'").use { c ->
            assertTrue(c.moveToFirst())
        }
        migratedDb.close()
        helperDb.close()
        context.deleteDatabase(dbName)
    }
}
