package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.CalendarDate
import com.example.domain.CalendarDayIndicatorStatus
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramScheduleStatus
import com.example.ui.calendar.CalendarScreen
import com.example.ui.calendar.CalendarViewModel
import com.example.ui.theme.CadenceTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class CalendarUnifiedHistoryRobolectricTest {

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

    private suspend fun addExercise(repo: WorkoutRepository, programId: Long, name: String) {
        repo.saveExercise(
            ProgramExerciseItem(
                programId = programId,
                exerciseName = name,
                muscleGroup = "Chest",
                sortOrder = 0,
                isDropset = false,
                supersetGroupId = null,
                plannedSets = 1,
                plannedReps = 8,
                plannedWeight = 60.0,
                restSeconds = 60,
                machineSettings = emptyList()
            )
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `CalendarUiState tracks planned, completed, and missed statuses accurately`() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val (db, repo) = createInMemoryRepository()
        val store = ViewModelStore()
        try {
            val today = CalendarDate.today()
            val pastDate = CalendarDate(today.epochDay - 2L)
            val futureDate = CalendarDate(today.epochDay + 2L)

            val completedId = (repo.createProgram(today, "Push Day") as ScheduleActionResult.Success).programId
            addExercise(repo, completedId, "Bench Press")
            val sessionId = repo.startOrResumeSessionForProgram(completedId)!!
            repo.completeSession(sessionId)

            val missedId = (repo.createProgram(pastDate, "Missed Pull") as ScheduleActionResult.Success).programId
            addExercise(repo, missedId, "Barbell Row")

            val plannedId = (repo.createProgram(futureDate, "Planned Legs") as ScheduleActionResult.Success).programId
            addExercise(repo, plannedId, "Back Squat")

            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CalendarViewModel(repo) as T
            }
            val vm = ViewModelProvider(store, factory)[CalendarViewModel::class.java]

            val state = withContext(Dispatchers.Default) {
                withTimeout(10_000L) {
                    vm.uiState.first { ui ->
                        ui.completedProgramIds.contains(completedId) &&
                            ui.programsByDate[pastDate]?.any { it.id == missedId } == true &&
                            ui.programsByDate[futureDate]?.any { it.id == plannedId } == true
                    }
                }
            }

            val completedProg = state.programsByDate[today]!!.first { it.id == completedId }
            val missedProg = state.programsByDate[pastDate]!!.first { it.id == missedId }
            val plannedProg = state.programsByDate[futureDate]!!.first { it.id == plannedId }

            assertEquals(ProgramScheduleStatus.COMPLETED, state.statusForProgram(completedProg))
            assertEquals(ProgramScheduleStatus.MISSED, state.statusForProgram(missedProg))
            assertEquals(ProgramScheduleStatus.PLANNED, state.statusForProgram(plannedProg))

            assertEquals(listOf(CalendarDayIndicatorStatus.COMPLETED), state.dayStatusDots(today))
            assertEquals(listOf(CalendarDayIndicatorStatus.MISSED), state.dayStatusDots(pastDate))
            assertEquals(listOf(CalendarDayIndicatorStatus.PLANNED), state.dayStatusDots(futureDate))
            assertEquals(1, state.completedSessionsByDate[today]?.size)
        } finally {
            store.clear()
            ShadowLooper.idleMainLooper()
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `CalendarScreen renders status badges and contextual completed workouts opening detail across views`() {
        val (db, repo) = createInMemoryRepository()
        val store = ViewModelStore()
        try {
            val today = CalendarDate.today()
            val pastDate = CalendarDate(today.epochDay - 1L)
            var openedDetailSessionId: Long? = null

            val (completedProgId, sessionId, missedProgId) = runBlocking {
                val cid = (repo.createProgram(today, "Morning Push") as ScheduleActionResult.Success).programId
                addExercise(repo, cid, "Bench Press")
                val sid = repo.startOrResumeSessionForProgram(cid)!!
                repo.completeSession(sid)

                val mid = (repo.createProgram(pastDate, "Yesterday Pull") as ScheduleActionResult.Success).programId
                addExercise(repo, mid, "Pull-Up")
                Triple(cid, sid, mid)
            }

            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CalendarViewModel(repo) as T
            }
            val vm = ViewModelProvider(store, factory)[CalendarViewModel::class.java]

            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                    CalendarScreen(
                        viewModel = vm,
                        onOpenProgram = {},
                        onStartWorkout = {},
                        onResumeActiveSession = {},
                        onOpenHistoryDetail = { openedDetailSessionId = it }
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("program_status_$completedProgId"))
                    .fetchSemanticsNodes().isNotEmpty()
            }

            // Day view: Completed badge + contextual Completed workouts card -> opens detail
            composeRule.onNodeWithTag("program_status_$completedProgId").assertIsDisplayed()
            composeRule.onNodeWithText("Completed").assertIsDisplayed()
            composeRule.onNodeWithTag("calendar_completed_section_header").assertIsDisplayed()
            composeRule.onNodeWithTag("calendar_completed_session_$sessionId").assertIsDisplayed()
            composeRule.onNodeWithTag("calendar_completed_session_$sessionId").performClick()
            composeRule.waitForIdle()
            assertEquals(sessionId, openedDetailSessionId)

            // Week view: shows completed session card cleanly
            composeRule.onNodeWithTag("calendar_mode_week").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("calendar_completed_session_$sessionId").assertIsDisplayed()

            // Month view: displays status & completed workout card for selected date
            composeRule.onNodeWithTag("calendar_mode_month").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("calendar_completed_session_$sessionId").assertIsDisplayed()

            // Select yesterday in Day view to verify Missed status indicator
            composeRule.onNodeWithTag("calendar_mode_day").performClick()
            composeRule.waitForIdle()
            vm.selectDate(pastDate)
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("program_status_$missedProgId"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("program_status_$missedProgId").assertIsDisplayed()
            composeRule.onNodeWithText("Missed").assertIsDisplayed()
            assertTrue(openedDetailSessionId == sessionId)
        } finally {
            store.clear()
            ShadowLooper.idleMainLooper()
            db.close()
        }
    }
}
