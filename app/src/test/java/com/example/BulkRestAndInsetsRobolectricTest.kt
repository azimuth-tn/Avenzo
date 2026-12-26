package com.example

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.ui.components.MenuSafeInsetsPx
import com.example.ui.components.NoticeTone
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.computeAnchoredMenuPlacement
import com.example.ui.editor.BulkRestSummary
import com.example.ui.editor.EditAllRestTimesDialog
import com.example.ui.editor.EditorMessage
import com.example.ui.editor.ProgramEditorScreen
import com.example.ui.editor.ProgramEditorViewModel
import com.example.ui.theme.CadenceTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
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
class BulkRestAndInsetsRobolectricTest {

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

    private fun testExercise(
        programId: Long,
        exerciseName: String,
        muscleGroup: String,
        sortOrder: Int,
        sets: List<ProgramSetItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int
    ) = ProgramExerciseItem(
        programId = programId,
        exerciseName = exerciseName,
        muscleGroup = muscleGroup,
        sortOrder = sortOrder,
        isDropset = false,
        supersetGroupId = null,
        plannedSets = sets.size,
        plannedReps = sets.first().plannedReps,
        plannedWeight = sets.first().plannedWeight,
        restSeconds = 0,
        machineSettings = emptyList(),
        sets = sets,
        autoRestBetweenSets = autoRestBetweenSets,
        autoRestDurationSeconds = autoRestDurationSeconds
    )

    @Test
    fun `applyRestDurationToAllInProgram updates all rest types, preserves flags and metrics, isolates other programs, and restores via Undo`() = runTest {
        val (db, repo) = createInMemoryRepository()
        try {
            val today = CalendarDate.of(2026, 12, 16)
            val otherDay = CalendarDate.of(2026, 12, 17)

            val programAId = (repo.createProgram(today, "Push Day") as ScheduleActionResult.Success).programId
            val programBId = (repo.createProgram(otherDay, "Pull Day") as ScheduleActionResult.Success).programId
            val templateId = repo.createSavedTemplate("Leg Template")

            // Ex 1 in Program A: 3 sets with auto-rest = 45s -> 2 auto-generated inline rests
            val ex1Id = repo.saveExercise(
                testExercise(
                    programId = programAId,
                    exerciseName = "Bench Press",
                    muscleGroup = "Chest",
                    sortOrder = 0,
                    sets = listOf(
                        ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8),
                        ProgramSetItem(setIndex = 1, plannedWeight = 82.5, plannedReps = 8),
                        ProgramSetItem(setIndex = 2, plannedWeight = 85.0, plannedReps = 6)
                    ),
                    autoRestBetweenSets = true,
                    autoRestDurationSeconds = 45
                )
            )

            // Superset pair in Program A: 2 sets each with auto-rest = 120s -> 1 superset round rest
            val ss1Id = repo.saveExercise(
                testExercise(
                    programId = programAId,
                    exerciseName = "Cable Fly",
                    muscleGroup = "Chest",
                    sortOrder = 1,
                    sets = listOf(
                        ProgramSetItem(setIndex = 0, plannedWeight = 20.0, plannedReps = 12),
                        ProgramSetItem(setIndex = 1, plannedWeight = 20.0, plannedReps = 12)
                    ),
                    autoRestBetweenSets = true,
                    autoRestDurationSeconds = 120
                )
            )
            val ss2Id = repo.saveExercise(
                testExercise(
                    programId = programAId,
                    exerciseName = "Push-Up",
                    muscleGroup = "Chest",
                    sortOrder = 2,
                    sets = listOf(
                        ProgramSetItem(setIndex = 0, plannedWeight = 0.0, plannedReps = 15),
                        ProgramSetItem(setIndex = 1, plannedWeight = 0.0, plannedReps = 15)
                    ),
                    autoRestBetweenSets = true,
                    autoRestDurationSeconds = 120
                )
            )
            repo.groupSuperset(programAId, setOf(ss1Id, ss2Id))

            // Manual repeating rest item in Program A: 75s
            val manualRestId = repo.addRestItem(programAId, durationSeconds = 75, repeatBetweenSets = true)

            // Separate Program B rest (60s) and Template rest (150s) must remain isolated
            repo.addRestItem(programBId, durationSeconds = 60, repeatBetweenSets = false)
            repo.addRestItem(templateId, durationSeconds = 150, repeatBetweenSets = false)

            val beforeA = repo.getProgramSnapshot(programAId)!!
            assertEquals(setOf(45, 75, 120), beforeA.restItems.map { it.durationSeconds }.toSet())

            val undoSnapshot = repo.applyRestDurationToAllInProgram(programAId, 95)
            assertNotNull(undoSnapshot)

            val afterA = repo.getProgramSnapshot(programAId)!!
            assertTrue(afterA.restItems.isNotEmpty())
            assertTrue(afterA.restItems.all { it.durationSeconds == 95 })

            // Flags, placements, sets, reps, weights, and sort order remain untouched
            val afterManual = afterA.restItems.first { it.id == manualRestId }
            assertFalse(afterManual.isAutoGenerated)
            assertTrue(afterManual.repeatBetweenSets)

            val afterAutoInline = afterA.restItems.filter { it.targetExerciseId == ex1Id }
            assertEquals(2, afterAutoInline.size)
            assertTrue(afterAutoInline.all { it.isAutoGenerated })

            val afterSupersetRound = afterA.restItems.filter { it.isSupersetRoundRest }
            assertEquals(1, afterSupersetRound.size)
            assertTrue(afterSupersetRound.all { it.isAutoGenerated })

            val afterEx1 = afterA.exercises.first { it.id == ex1Id }
            assertEquals(95, afterEx1.autoRestDurationSeconds)
            assertEquals(listOf(80.0, 82.5, 85.0), afterEx1.resolvedSets().map { it.plannedWeight })
            assertEquals(listOf(8, 8, 6), afterEx1.resolvedSets().map { it.plannedReps })

            // Adding another set to Ex 1 should inherit updated autoRestDurationSeconds (95s)
            repo.saveIndividualSets(
                programExerciseId = ex1Id,
                sets = afterEx1.resolvedSets() + ProgramSetItem(setIndex = 3, plannedWeight = 85.0, plannedReps = 6),
                isDropset = false
            )
            val afterAddedSet = repo.getProgramSnapshot(programAId)!!
            val ex1AutoRests = afterAddedSet.restItems.filter { it.targetExerciseId == ex1Id }
            assertEquals(3, ex1AutoRests.size)
            assertTrue(ex1AutoRests.all { it.durationSeconds == 95 })

            // Other program & saved template untouched
            assertEquals(listOf(60), repo.getProgramSnapshot(programBId)!!.restItems.map { it.durationSeconds })
            assertEquals(listOf(150), repo.getProgramSnapshot(templateId)!!.restItems.map { it.durationSeconds })

            // Undo restores all prior mixed durations cleanly
            repo.restoreRestDurationsSnapshot(undoSnapshot!!)
            val restoredA = repo.getProgramSnapshot(programAId)!!
            val restoredManual = restoredA.restItems.first { it.id == manualRestId }
            assertEquals(75, restoredManual.durationSeconds)
            assertEquals(120, restoredA.restItems.first { it.isSupersetRoundRest }.durationSeconds)
            assertEquals(45, restoredA.exercises.first { it.id == ex1Id }.autoRestDurationSeconds)
        } finally {
            db.close()
        }
    }

    @Test
    fun `workout session and template snapshot reflect bulk-updated rest durations`() = runTest {
        val (db, repo) = createInMemoryRepository()
        try {
            val today = CalendarDate.of(2026, 12, 16)
            val programId = (repo.createProgram(today, "Upper Body") as ScheduleActionResult.Success).programId

            repo.saveExercise(
                testExercise(
                    programId = programId,
                    exerciseName = "Overhead Press",
                    muscleGroup = "Shoulders",
                    sortOrder = 0,
                    sets = listOf(
                        ProgramSetItem(setIndex = 0, plannedWeight = 50.0, plannedReps = 8),
                        ProgramSetItem(setIndex = 1, plannedWeight = 50.0, plannedReps = 8)
                    ),
                    autoRestBetweenSets = true,
                    autoRestDurationSeconds = 60
                )
            )
            repo.addRestItem(programId, durationSeconds = 120, repeatBetweenSets = false)

            repo.applyRestDurationToAllInProgram(programId, 110)

            val sessionId = repo.startOrResumeSessionForProgram(programId)!!
            val session = repo.observeSessionById(sessionId).first { it != null }!!
            assertEquals(2, session.restItems.size)
            assertTrue(session.restItems.all { it.durationSeconds == 110 })

            val templateId = repo.saveProgramAsNewTemplate(programId, "Upper Body Saved")!!
            val templateSnap = repo.getProgramSnapshot(templateId)!!
            assertTrue(templateSnap.restItems.all { it.durationSeconds == 110 })
        } finally {
            db.close()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `ProgramEditorViewModel applyAllRestTimes emits undoable notice and undoLastReorder reverts`() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val (db, repo) = createInMemoryRepository()
        val store = ViewModelStore()
        try {
            val today = CalendarDate.of(2026, 12, 16)
            val programId = (repo.createProgram(today, "Pull Day") as ScheduleActionResult.Success).programId

            repo.saveExercise(
                testExercise(
                    programId = programId,
                    exerciseName = "Barbell Row",
                    muscleGroup = "Back",
                    sortOrder = 0,
                    sets = listOf(
                        ProgramSetItem(setIndex = 0, plannedWeight = 70.0, plannedReps = 10),
                        ProgramSetItem(setIndex = 1, plannedWeight = 70.0, plannedReps = 10)
                    ),
                    autoRestBetweenSets = true,
                    autoRestDurationSeconds = 45
                )
            )
            repo.addRestItem(programId, durationSeconds = 120, repeatBetweenSets = false)

            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProgramEditorViewModel(programId, repo) as T
            }
            val viewModel = ViewModelProvider(store, factory)[ProgramEditorViewModel::class.java]

            withContext(Dispatchers.Default) {
                withTimeout(10_000L) {
                    val loadedState = viewModel.uiState.first { !it.isLoading && it.program != null }
                    assertTrue(loadedState.bulkRestSummary.isMixed)

                    val emittedMessage = async(start = CoroutineStart.UNDISPATCHED) {
                        viewModel.messages.first { it.text == "All rest times updated" }
                    }
                    viewModel.applyAllRestTimes(90)

                    val msg: EditorMessage = emittedMessage.await()
                    assertEquals(NoticeTone.SUCCESS, msg.tone)
                    assertTrue(msg.hasUndo)

                    val uniformState = viewModel.uiState.first {
                        !it.bulkRestSummary.isMixed && it.bulkRestSummary.uniformDurationSeconds == 90
                    }
                    assertEquals(90, uniformState.bulkRestSummary.uniformDurationSeconds)
                    assertTrue(uniformState.canUndoReorder)

                    viewModel.undoLastReorder()
                    val revertedState = viewModel.uiState.first { it.bulkRestSummary.isMixed }
                    assertEquals(listOf(45, 120), revertedState.bulkRestSummary.distinctDurations)
                }
            }
        } finally {
            store.clear()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(60)
            db.close()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun `EditAllRestTimesDialog renders mixed badge and applies chosen preset`() {
        var confirmedDuration: Int? = null
        composeRule.setContent {
            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                EditAllRestTimesDialog(
                    programName = "Push Day",
                    summary = BulkRestSummary(
                        totalRestItemsCount = 4,
                        autoRestExerciseCount = 2,
                        distinctDurations = listOf(45, 90, 120),
                        suggestedInitialDuration = 60
                    ),
                    onDismiss = {},
                    onConfirm = { confirmedDuration = it }
                )
            }
        }

        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(400)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()

        val node = composeRule.onNodeWithTag("bulk_rest_current_summary").fetchSemanticsNode()
        assertTrue(
            "Dialog summary bounds should be non-empty: boundsInWindow=${node.boundsInWindow}, boundsInRoot=${node.boundsInRoot}, size=${node.size}",
            node.size.width > 0 && node.size.height > 0
        )
        composeRule.onNodeWithTag("bulk_rest_current_summary").assertIsDisplayed()
        composeRule.onNodeWithText("Mixed").assertIsDisplayed()
        composeRule.onNodeWithTag("bulk_rest_preset_90").performClick()
        composeRule.onNodeWithTag("confirm_bulk_rest_button").performClick()

        assertEquals(90, confirmedDuration)
    }

    @Test
    fun `anchored menu flips above three-button navigation bar when triggered near bottom`() {
        val placement = computeAnchoredMenuPlacement(
            anchorBounds = IntRect(left = 900, top = 2120, right = 1040, bottom = 2220),
            windowSize = IntSize(width = 1080, height = 2400),
            popupSize = IntSize(width = 560, height = 640),
            safeInsets = MenuSafeInsetsPx(left = 24, top = 120, right = 24, bottom = 144),
            anchorGapPx = 12,
            layoutDirection = LayoutDirection.Ltr
        )

        assertTrue(placement.opensUpward)
        assertTrue(placement.offset.y + 640 <= 2400 - 144)
    }

    @Test
    fun `scaffold with cadenceSystemBarAndCutoutInsets keeps bottom action above Android navigation bar`() {
        val simulatedNavBarPx = 144
        val simulatedStatusBarPx = 96

        composeRule.setContent {
            val targetView: View = LocalView.current
            LaunchedEffect(targetView) {
                val activity = targetView.context as? android.app.Activity
                activity?.window?.let { win ->
                    androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, false)
                }
                val simulatedInsets = WindowInsetsCompat.Builder()
                    .setInsets(
                        WindowInsetsCompat.Type.systemBars(),
                        Insets.of(0, simulatedStatusBarPx, 0, simulatedNavBarPx)
                    )
                    .setInsets(
                        WindowInsetsCompat.Type.navigationBars(),
                        Insets.of(0, 0, 0, simulatedNavBarPx)
                    )
                    .setInsets(
                        WindowInsetsCompat.Type.statusBars(),
                        Insets.of(0, simulatedStatusBarPx, 0, 0)
                    )
                    .build()
                val contentRoot = activity?.findViewById<View>(android.R.id.content)
                val dispatchTarget = (targetView.parent as? View) ?: targetView
                if (contentRoot != null) {
                    ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { _, _ ->
                        ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
                        simulatedInsets
                    }
                    ViewCompat.requestApplyInsets(contentRoot)
                }
                ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
                ViewCompat.dispatchApplyWindowInsets(targetView, simulatedInsets)
            }

            CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("root_viewport")
                ) {
                    Scaffold(
                        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
                        bottomBar = {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .windowInsetsPadding(cadenceSystemBarAndCutoutInsets())
                            ) {
                                Button(
                                    onClick = {},
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("bottom_action_button")
                                ) {
                                    Text("Next Set")
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )
                    }
                }
            }
        }

        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        composeRule.waitForIdle()
        val rootBounds = composeRule.onNodeWithTag("root_viewport").getUnclippedBoundsInRoot()
        val buttonBounds = composeRule.onNodeWithTag("bottom_action_button").getUnclippedBoundsInRoot()

        val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
        val buttonBottomPx = with(composeRule.density) { buttonBounds.bottom.toPx() }

        assertTrue(
            "Bottom action ($buttonBottomPx px) must stay above nav bar (${rootBottomPx - simulatedNavBarPx} px)",
            buttonBottomPx <= rootBottomPx - simulatedNavBarPx + 1f
        )
    }

    @Test
    fun `ProgramEditorScreen Add Exercise and ExerciseEditorSheet Save stay above Android 3-button nav bar`() {
        val simulatedNavBarPx = 144
        val simulatedStatusBarPx = 96
        val (db, repo) = createInMemoryRepository()
        val store = ViewModelStore()

        try {
            val programId = kotlinx.coroutines.runBlocking {
                (repo.createProgram(CalendarDate.of(2026, 12, 18), "Pull Day") as ScheduleActionResult.Success).programId
            }
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ProgramEditorViewModel(programId, repo) as T
            }
            val vm = ViewModelProvider(store, factory)[ProgramEditorViewModel::class.java]

            composeRule.setContent {
                val targetView: View = LocalView.current
                LaunchedEffect(targetView) {
                    val activity = targetView.context as? android.app.Activity
                    activity?.window?.let { win ->
                        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(win, false)
                    }
                    val simulatedInsets = WindowInsetsCompat.Builder()
                        .setInsets(
                            WindowInsetsCompat.Type.systemBars(),
                            Insets.of(0, simulatedStatusBarPx, 0, simulatedNavBarPx)
                        )
                        .setInsets(
                            WindowInsetsCompat.Type.navigationBars(),
                            Insets.of(0, 0, 0, simulatedNavBarPx)
                        )
                        .setInsets(
                            WindowInsetsCompat.Type.tappableElement(),
                            Insets.of(0, simulatedStatusBarPx, 0, simulatedNavBarPx)
                        )
                        .setInsets(
                            WindowInsetsCompat.Type.statusBars(),
                            Insets.of(0, simulatedStatusBarPx, 0, 0)
                        )
                        .build()
                    val contentRoot = activity?.findViewById<View>(android.R.id.content)
                    val dispatchTarget = (targetView.parent as? View) ?: targetView
                    if (contentRoot != null) {
                        ViewCompat.setOnApplyWindowInsetsListener(contentRoot) { _, _ ->
                            ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
                            simulatedInsets
                        }
                        ViewCompat.requestApplyInsets(contentRoot)
                    }
                    ViewCompat.dispatchApplyWindowInsets(dispatchTarget, simulatedInsets)
                    ViewCompat.dispatchApplyWindowInsets(targetView, simulatedInsets)
                }

                CadenceTheme(themeMode = AppThemeMode.LIGHT) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("editor_root_viewport")
                    ) {
                        ProgramEditorScreen(
                            viewModel = vm,
                            onNavigateBack = {},
                            onStartWorkout = {}
                        )
                    }
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasTestTag("add_exercise_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitForIdle()

            val rootBounds = composeRule.onNodeWithTag("editor_root_viewport").getUnclippedBoundsInRoot()
            val addExerciseBounds = composeRule.onNodeWithTag("add_exercise_button").getUnclippedBoundsInRoot()
            val rootBottomPx = with(composeRule.density) { rootBounds.bottom.toPx() }
            val addBtnBottomPx = with(composeRule.density) { addExerciseBounds.bottom.toPx() }

            assertTrue(
                "Add Exercise ($addBtnBottomPx px) must stay above 3-button nav bar (${rootBottomPx - simulatedNavBarPx} px)",
                addBtnBottomPx <= rootBottomPx - simulatedNavBarPx + 1f
            )

            // Open ExerciseEditorSheet via Add Exercise & confirm Save CTA sits strictly above the 3-button nav bar
            composeRule.onNodeWithTag("add_exercise_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("exercise_editor_sheet").assertIsDisplayed()
            composeRule.onNodeWithTag("save_exercise_button").assertIsDisplayed()
            val sheetBounds = composeRule.onNodeWithTag("exercise_editor_sheet").getUnclippedBoundsInRoot()
            val saveBounds = composeRule.onNodeWithTag("save_exercise_button").getUnclippedBoundsInRoot()
            val sheetTopPx = with(composeRule.density) { sheetBounds.top.toPx() }
            val saveBottomPx = with(composeRule.density) { saveBounds.bottom.toPx() }
            assertTrue(saveBounds.bottom > saveBounds.top && saveBounds.right > saveBounds.left)
            assertTrue(
                "Sheet top ($sheetTopPx px) must stay below status bar ($simulatedStatusBarPx px)",
                sheetTopPx >= simulatedStatusBarPx - 1f
            )
            assertTrue(
                "Save button bottom ($saveBottomPx px) must stay above 3-button nav bar (${rootBottomPx - simulatedNavBarPx} px)",
                saveBottomPx <= rootBottomPx - simulatedNavBarPx + 1f
            )
        } finally {
            store.clear()
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            db.close()
        }
    }
}
