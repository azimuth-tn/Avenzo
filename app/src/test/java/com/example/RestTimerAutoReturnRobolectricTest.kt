package com.example

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.local.SessionRestItemEntity
import com.example.data.local.WorkoutSessionEntity
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.WorkoutRepository
import com.example.domain.CalendarDate
import com.example.domain.RestTimerStatus
import com.example.domain.SessionStatus
import com.example.domain.WorkoutCard
import com.example.timer.RestTimerController
import com.example.timer.RestTimerNotifications
import com.example.ui.workout.WorkoutZoneViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RestTimerAutoReturnRobolectricTest {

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
        runBlocking {
            prefs.clearRestTimerState()
            prefs.setAutoReturnOnRestEnd(true)
            prefs.setAlarmSoundEnabled(true)
            prefs.setVibrationEnabled(true)
            prefs.setFocusPeriodSeconds(15)
        }
    }

    @After
    fun tearDown() {
        testScope.cancel()
        db.close()
        notificationManager.cancelAll()
    }

    @Test
    fun backgroundExpiry_launchesAutoReturnExactlyOnceWithExactSessionAndCard() = runBlocking {
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val inForeground = AtomicBoolean(false)
        val launches = mutableListOf<Triple<Long, Long, Boolean>>()

        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { inForeground.get() },
            nowMillisProvider = { fakeClock.get() },
            autoReturnLauncher = { sid, cardId, wake ->
                launches.add(Triple(sid, cardId, wake))
                true
            }
        )

        controller.startRestAsync(sessionId = 42L, exerciseLabel = "Squat", durationSeconds = 30, restCardId = 77L)
        val expectedEnd = fakeClock.get() + 30_000L
        fakeClock.set(expectedEnd)

        listOf(
            async { controller.handleTimerReachedZero(expectedEndMillis = expectedEnd) },
            async { controller.handleTimerReachedZero(expectedEndMillis = expectedEnd) },
            async { controller.handleTimerReachedZero(expectedEndMillis = 0L) }
        ).awaitAll()

        assertEquals(1, launches.size)
        assertEquals(42L, launches.single().first)
        assertEquals(77L, launches.single().second)
        assertEquals(42L to 77L, controller.pendingReturnRestCard.value)
        assertTrue(controller.state.value.expiredUnacknowledged)
        assertEquals(RestTimerStatus.ALARM_ACTIVE, controller.state.value.resolvedStatus)

        // Direct launch succeeded on unlocked screen -> no redundant FSI attached
        val expiredNotif = shadowOf(notificationManager).getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(expiredNotif)
        val text = expiredNotif.extras.getString(Notification.EXTRA_TEXT).orEmpty()
        assertFalse(text.contains("Tap to return", ignoreCase = true))
        controller.skipRestAsync()
    }

    @Test
    fun foregroundExpiry_doesNotLaunchDuplicateActivity() = runBlocking {
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val inForeground = AtomicBoolean(false)
        val launchCount = AtomicLong(0L)

        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { inForeground.get() },
            nowMillisProvider = { fakeClock.get() },
            autoReturnLauncher = { _, _, _ ->
                launchCount.incrementAndGet()
                true
            }
        )

        controller.startRestAsync(sessionId = 10L, exerciseLabel = "Press", durationSeconds = 30, restCardId = 55L)
        // User manually returns to Avenzo before timer expires
        inForeground.set(true)
        fakeClock.addAndGet(30_000L)
        controller.handleTimerReachedZero()

        assertEquals(0L, launchCount.get())
        assertTrue(controller.state.value.expiredUnacknowledged)
        controller.skipRestAsync()
    }

    @Test
    fun consecutiveRestTimers_eachTriggerAutoReturnOnce() = runBlocking {
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val launches = mutableListOf<Pair<Long, Long>>()

        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { false },
            nowMillisProvider = { fakeClock.get() },
            autoReturnLauncher = { sid, cardId, _ ->
                launches.add(sid to cardId)
                true
            }
        )

        // First rest
        controller.startRestAsync(sessionId = 9L, exerciseLabel = "Bench", durationSeconds = 30, restCardId = 101L)
        fakeClock.addAndGet(30_000L)
        controller.handleTimerReachedZero()
        assertEquals(listOf(9L to 101L), launches)

        // Second rest
        controller.startRestAsync(sessionId = 9L, exerciseLabel = "Row", durationSeconds = 45, restCardId = 102L)
        fakeClock.addAndGet(45_000L)
        controller.handleTimerReachedZero()
        assertEquals(listOf(9L to 101L, 9L to 102L), launches)

        controller.skipRestAsync()
    }

    @Test
    fun disabledAutoReturn_doesNotLaunchActivityOrAttachFullScreenIntent() = runBlocking {
        prefs.setAutoReturnOnRestEnd(false)
        val fakeClock = AtomicLong(1_700_000_000_000L)
        val launchCount = AtomicLong(0L)

        val controller = RestTimerController(
            context = context,
            preferences = prefs,
            scope = testScope,
            isAppInForeground = { false },
            nowMillisProvider = { fakeClock.get() },
            autoReturnLauncher = { _, _, _ ->
                launchCount.incrementAndGet()
                true
            }
        )

        controller.startRestAsync(sessionId = 8L, exerciseLabel = "Curl", durationSeconds = 20, restCardId = 22L)
        fakeClock.addAndGet(20_000L)
        controller.handleTimerReachedZero()

        assertEquals(0L, launchCount.get())
        val expiredNotif = shadowOf(notificationManager).getNotification(RestTimerNotifications.NOTIFICATION_ID_EXPIRED)
        assertNotNull(expiredNotif)
        assertNull(expiredNotif.fullScreenIntent)
        controller.skipRestAsync()
    }

    @Test
    @Config(sdk = [33])
    fun silentOrMutedExpiredNotification_attachesFullScreenIntentWhenRequested() {
        val notif = RestTimerNotifications.buildExpiredNotification(
            context = context,
            exerciseLabel = "Deadlift",
            sessionId = 33L,
            alarmStatus = RestTimerStatus.ALARM_AUTO_STOPPED,
            restCardId = 88L,
            wakeLockScreen = true,
            attachFullScreenIntent = true
        )
        assertNotNull(notif.fullScreenIntent)
        val body = notif.extras.getString(Notification.EXTRA_TEXT).orEmpty()
        assertFalse(body.contains("Tap to return", ignoreCase = true))
        assertTrue(body.contains("Deadlift"))

        val returnIntent = RestTimerNotifications.buildReturnToWorkoutIntent(
            context = context,
            sessionId = 33L,
            restCardId = 88L,
            wakeLockScreen = true
        )
        assertTrue((returnIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((returnIntent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
        assertTrue((returnIntent.flags and Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0)
        assertEquals(33L, returnIntent.getLongExtra(RestTimerNotifications.EXTRA_WORKOUT_SESSION_ID, -1L))
        assertEquals(88L, returnIntent.getLongExtra(RestTimerNotifications.EXTRA_REST_CARD_ID, -1L))
        assertTrue(returnIntent.getBooleanExtra(RestTimerNotifications.EXTRA_WAKE_LOCK_SCREEN, false))
    }

    @Test
    fun workoutZoneViewModel_focusesPendingExpiredRestCardWithoutCompletingIt() = runBlocking {
        val mainDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(mainDispatcher)
        try {
            val sessionId = db.workoutDao().insertSession(
                WorkoutSessionEntity(
                    sourceProgramId = null,
                    programName = "Push",
                    scheduledDateEpochDay = CalendarDate.today().epochDay,
                    startedAtMillis = 1_000L,
                    lastResumedAtMillis = 1_000L,
                    currentExerciseIndex = 0,
                    status = SessionStatus.ACTIVE.name
                )
            )
            db.workoutDao().insertSessionRestItems(
                listOf(
                    SessionRestItemEntity(sessionId = sessionId, cardOrder = 0, durationSeconds = 30, nextLabel = "First", isCompleted = false),
                    SessionRestItemEntity(sessionId = sessionId, cardOrder = 1, durationSeconds = 60, nextLabel = "Second", isCompleted = false)
                )
            )
            val targetRest = db.workoutDao().getSessionRestItems(sessionId).first { it.cardOrder == 1 }

            val controller = RestTimerController(
                context = context,
                preferences = prefs,
                scope = testScope,
                isAppInForeground = { false },
                autoReturnLauncher = { _, _, _ -> true }
            )
            controller.requestFocusOnRestCard(sessionId, targetRest.id)

            val vm = WorkoutZoneViewModel(
                initialProgramId = null,
                initialSessionId = sessionId,
                repository = repo,
                restTimerController = controller
            )

            val collectorJob = testScope.launch { vm.uiState.collect {} }
            try {
                val deadline = System.currentTimeMillis() + 5_000L
                var matched = false
                while (System.currentTimeMillis() < deadline) {
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                    val state = vm.uiState.value
                    val activeCard = state.session?.cards?.getOrNull(state.session.currentExerciseIndex)
                    if (activeCard is WorkoutCard.RestCard &&
                        activeCard.restItem.id == targetRest.id &&
                        controller.pendingReturnRestCard.value == null
                    ) {
                        matched = true
                        break
                    }
                    kotlinx.coroutines.delay(25L)
                }
                val finalState = vm.uiState.value
                assertTrue(
                    "Expected active restCardId=${targetRest.id} and cleared pending request, got " +
                        "cards=${finalState.session?.cards?.map { it.stableKey }}, " +
                        "index=${finalState.session?.currentExerciseIndex}, " +
                        "pending=${controller.pendingReturnRestCard.value}, " +
                        "isLoading=${finalState.isLoading}",
                    matched
                )
            } finally {
                collectorJob.cancel()
            }

            val persisted = db.workoutDao().getSessionRestItems(sessionId).first { it.id == targetRest.id }
            assertFalse(persisted.isCompleted)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
