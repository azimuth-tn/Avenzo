package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CadenceDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.AppThemeMode
import com.example.domain.BuildWorkoutStage
import com.example.domain.CalendarDate
import com.example.domain.DropsetStageItem
import com.example.domain.ProgramBuilderEngine
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSequenceItem
import com.example.domain.ProgramSetItem
import com.example.domain.WorkoutCard
import com.example.timer.RestTimerController
import com.example.ui.editor.ProgramEditorScreen
import com.example.ui.editor.ProgramEditorViewModel
import com.example.ui.theme.CadenceTheme
import com.example.ui.workout.WorkoutZoneScreen
import com.example.ui.workout.WorkoutZoneViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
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
class ProgramFromWorkoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createInMemoryRepository(): Pair<CadenceDatabase, WorkoutRepository> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, CadenceDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val prefs = UserPreferencesRepository(context)
        val repo = WorkoutRepository(db, db.workoutDao(), prefs)
        return db to repo
    }

    @Test
    fun `chronological A-B-C assembly preserves Set-Rest-Set order, planned vs actual, review edits, and single finalize`() = runTest {
        val (db, repo) = createInMemoryRepository()
        try {
            val today = CalendarDate.today()
            val programId = (repo.createProgram(today, "Full Session Live") as ScheduleActionResult.Success).programId
            val sessionId = repo.startOrResumeBuildWorkoutSession(programId)!!

            // Exercise A: Barbell Squat (3 sets)
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Barbell Squat",
                muscleGroup = "Legs",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 100.0, plannedReps = 5),
                    ProgramSetItem(setIndex = 1, plannedWeight = 105.0, plannedReps = 5),
                    ProgramSetItem(setIndex = 2, plannedWeight = 110.0, plannedReps = 5)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false
            )
            // Rest after Set 2 of Exercise A (index 1 -> Exercise A Set 1 (0), Set 2 (1), Rest (2), Set 3 (3))
            repo.addRestCardToBuildSession(sessionId, durationSeconds = 90, insertAfterCardIndex = 1)

            // Exercise B: Incline Press (2 sets)
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Incline Press",
                muscleGroup = "Chest",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 60.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 65.0, plannedReps = 8)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false
            )
            // Standalone rest between Exercise B and Exercise C (at end of cards so far)
            repo.addRestCardToBuildSession(sessionId, durationSeconds = 120, insertAfterCardIndex = null)

            // Exercise C: Lateral Raise Dropset (2 stages)
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Lateral Raise",
                muscleGroup = "Shoulders",
                isDropset = true,
                sets = emptyList(),
                machineSettings = emptyList(),
                dropsetStages = listOf(
                    DropsetStageItem(stageIndex = 0, plannedWeight = 12.0, plannedReps = 12),
                    DropsetStageItem(stageIndex = 1, plannedWeight = 8.0, plannedReps = 15)
                )
            )

            // Log actual performance higher than planned on Squat Set 1
            val liveSession = repo.observeSessionById(sessionId).first { it != null }!!
            val firstSquatSet = (liveSession.cards.first() as WorkoutCard.ExerciseSetCard).setRecord
            repo.updateSetRecord(
                recordId = firstSquatSet.id,
                actualWeight = 115.0,
                actualReps = 6,
                isCompleted = true
            )

            // Assemble deck flip -> strict forward chronological order A -> B -> C (never reversed!)
            val assembled = repo.enterBuildDeckFlipStage(sessionId)!!
            assertEquals(BuildWorkoutStage.DECK_FLIP, assembled.buildStage)
            assertEquals(
                listOf("Barbell Squat", "Incline Press", "Lateral Raise"),
                assembled.exerciseEntries.map { it.exerciseName }
            )

            // Exercise A: Set 1 -> Set 2 -> 90s Rest -> Set 3
            val squatEntry = assembled.exerciseEntries[0]
            assertEquals(3, squatEntry.sets.size)
            assertEquals(emptyList<Int>(), squatEntry.sets[0].resolvedRestsAfter())
            assertEquals(listOf(90), squatEntry.sets[1].resolvedRestsAfter())
            assertEquals(emptyList<Int>(), squatEntry.sets[2].resolvedRestsAfter())
            // Planned vs actual remained distinct!
            assertEquals(100.0, squatEntry.sets[0].plannedWeight, 0.01)
            assertEquals(115.0, squatEntry.sets[0].actualWeight, 0.01)

            // Standalone 120s Rest sits strictly between Incline Press (idx 1) and Lateral Raise (idx 3)
            assertEquals(4, assembled.entries.size)
            assertEquals("Incline Press", (assembled.entries[1] as com.example.domain.ProgramBuilderSequenceEntry.ExerciseEntry).exerciseName)
            assertEquals(120, (assembled.entries[2] as com.example.domain.ProgramBuilderSequenceEntry.StandaloneRestEntry).durationSeconds)
            assertEquals("Lateral Raise", (assembled.entries[3] as com.example.domain.ProgramBuilderSequenceEntry.ExerciseEntry).exerciseName)

            // Review stage edits: rename, add extra between-set rest, dropset guard, toggle useActualAsPlan
            repo.setBuildStage(sessionId, BuildWorkoutStage.REVIEW)
            var edited = ProgramBuilderEngine.renameDraft(assembled.copy(buildStage = BuildWorkoutStage.REVIEW), "Avenzo Push Legs")
            val dropsetEntry = edited.exerciseEntries[2]
            val afterInvalidDropsetRest = ProgramBuilderEngine.addBetweenSetRestInDraft(edited, dropsetEntry.entryId, 0, 45)
            assertTrue(afterInvalidDropsetRest.exerciseEntries[2].sets.all { it.resolvedRestsAfter().isEmpty() })

            // Toggle actual targets as saved plan
            edited = ProgramBuilderEngine.toggleUseActualAsPlan(edited, true)
            repo.saveProgramBuilderDraft(edited)

            // Finalize once -> completes session once, saves template + populates scheduled program
            val summary = repo.finalizeBuildWorkoutSession(sessionId)
            assertNotNull(summary)
            assertEquals("Avenzo Push Legs", summary!!.programName)

            // Calling finalize again is strictly idempotent (no duplicate completed session).
            repo.finalizeBuildWorkoutSession(sessionId)
            val completedSessions = repo.observeCompletedSessionSummaries().first()
            assertEquals(1, completedSessions.size)

            val savedTemplates = repo.observeSavedProgramTemplates().first()
            val savedTemplate = savedTemplates.firstOrNull { it.name == "Avenzo Push Legs" }
            assertNotNull(savedTemplate)
            val savedDetail = repo.observeProgramDetail(savedTemplate!!.id).first { it != null }!!
            val savedSquat = savedDetail.exercises.first { it.exerciseName == "Barbell Squat" }
            assertEquals(115.0, savedSquat.resolvedSets().first().plannedWeight, 0.01)
            assertTrue(
                savedDetail.sequence.any {
                    it is ProgramSequenceItem.RestItem &&
                        it.rest.targetExerciseId == savedSquat.id &&
                        it.rest.afterSetIndex == 1 &&
                        it.rest.durationSeconds == 90
                }
            )
            // Scheduled Calendar program was also populated & linked to template
            val scheduledDetail = repo.observeProgramDetail(programId).first { it != null }!!
            assertEquals(savedTemplate.id, scheduledDetail.sourceTemplateId)
            assertEquals(3, scheduledDetail.exercises.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `adding exercise mid-workout preserves current progress and rest edit-reposition-remove works`() = runTest {
        val (db, repo) = createInMemoryRepository()
        try {
            val programId = (repo.createProgram(CalendarDate.today(), "Mid Add Flow") as ScheduleActionResult.Success).programId
            val sessionId = repo.startOrResumeBuildWorkoutSession(programId)!!

            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Pull-Up",
                muscleGroup = "Back",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 0.0, plannedReps = 10),
                    ProgramSetItem(setIndex = 1, plannedWeight = 0.0, plannedReps = 10)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList()
            )
            var session = repo.observeSessionById(sessionId).first { it != null }!!
            val set0 = (session.cards[0] as WorkoutCard.ExerciseSetCard).setRecord
            repo.updateSetRecord(set0.id, 0.0, 11, isCompleted = true)
            repo.updateSessionCurrentCardIndex(sessionId, 1)

            // Add Exercise B BEFORE completing Set 2 of Pull-Up
            repo.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Barbell Row",
                muscleGroup = "Back",
                isDropset = false,
                sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 70.0, plannedReps = 8)),
                machineSettings = emptyList(),
                dropsetStages = emptyList()
            )

            session = repo.observeSessionById(sessionId).first { it != null }!!
            // Current card stays at Set 2 of Pull-Up (index 1) and Set 1 stays completed!
            assertEquals(1, session.currentExerciseIndex)
            assertTrue((session.cards[0] as WorkoutCard.ExerciseSetCard).isCompleted)
            assertEquals(3, session.cards.size)

            // Add RestCard after current card (index 1), edit duration & reposition to start (-1), then remove
            val restIdx = repo.addRestCardToBuildSession(sessionId, durationSeconds = 75, insertAfterCardIndex = 1)!!
            assertEquals(2, restIdx)
            session = repo.observeSessionById(sessionId).first { it != null }!!
            val restId = (session.cards[2] as WorkoutCard.RestCard).restItem.id
            repo.updateRestCardInBuildSession(sessionId, restId, durationSeconds = 105, targetAfterCardIndex = -1)

            session = repo.observeSessionById(sessionId).first { it != null }!!
            val movedRest = session.cards.first() as WorkoutCard.RestCard
            assertEquals(105, movedRest.restItem.durationSeconds)
            assertEquals("Pull-Up", movedRest.restItem.nextLabel)

            repo.removeRestCardInBuildSession(sessionId, restId)
            session = repo.observeSessionById(sessionId).first { it != null }!!
            assertTrue(session.cards.none { it is WorkoutCard.RestCard })
        } finally {
            db.close()
        }
    }

    @Test
    fun `offline Room v8 to v9 migration and crash recovery restores mid-review build state`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "test_build_v8_v9_${System.nanoTime()}.db"
        val dbPath = context.getDatabasePath(dbName)
        dbPath.parentFile?.mkdirs()
        context.deleteDatabase(dbName)

        try {
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbPath, null)
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `exercise_suggestions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `muscleGroup` TEXT NOT NULL, `isCustom` INTEGER NOT NULL)")
            rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_exercise_suggestions_name` ON `exercise_suggestions` (`name`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `workout_programs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dateEpochDay` INTEGER NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isTemplate` INTEGER NOT NULL DEFAULT 0, `sourceTemplateId` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_programs_dateEpochDay_sortOrder` ON `workout_programs` (`dateEpochDay`, `sortOrder`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_programs_isTemplate_dateEpochDay_sortOrder` ON `workout_programs` (`isTemplate`, `dateEpochDay`, `sortOrder`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `program_exercises` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programId` INTEGER NOT NULL, `exerciseName` TEXT NOT NULL, `muscleGroup` TEXT, `sortOrder` INTEGER NOT NULL, `isDropset` INTEGER NOT NULL, `supersetGroupId` TEXT, `plannedSets` INTEGER NOT NULL, `plannedReps` INTEGER NOT NULL, `plannedWeight` REAL NOT NULL, `restSeconds` INTEGER NOT NULL, `autoRestBetweenSets` INTEGER NOT NULL DEFAULT 0, `autoRestDurationSeconds` INTEGER NOT NULL DEFAULT 90, `machineSetting1Label` TEXT NOT NULL, `machineSetting1Value` TEXT NOT NULL, `machineSetting2Label` TEXT NOT NULL, `machineSetting2Value` TEXT NOT NULL, `machineSetting3Label` TEXT NOT NULL, `machineSetting3Value` TEXT NOT NULL, FOREIGN KEY(`programId`) REFERENCES `workout_programs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_program_exercises_programId_sortOrder` ON `program_exercises` (`programId`, `sortOrder`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `program_exercise_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programExerciseId` INTEGER NOT NULL, `setIndex` INTEGER NOT NULL, `plannedWeight` REAL NOT NULL, `plannedReps` INTEGER NOT NULL, FOREIGN KEY(`programExerciseId`) REFERENCES `program_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_program_exercise_sets_programExerciseId_setIndex` ON `program_exercise_sets` (`programExerciseId`, `setIndex`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `program_rest_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programId` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `repeatBetweenSets` INTEGER NOT NULL DEFAULT 0, `targetExerciseId` INTEGER DEFAULT NULL, `afterSetIndex` INTEGER DEFAULT NULL, `isAutoGenerated` INTEGER NOT NULL DEFAULT 0, `targetSupersetGroupId` TEXT DEFAULT NULL, FOREIGN KEY(`programId`) REFERENCES `workout_programs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_program_rest_items_programId_sortOrder` ON `program_rest_items` (`programId`, `sortOrder`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `dropset_stages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `programExerciseId` INTEGER NOT NULL, `stageIndex` INTEGER NOT NULL, `plannedWeight` REAL NOT NULL, `plannedReps` INTEGER NOT NULL, FOREIGN KEY(`programExerciseId`) REFERENCES `program_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_dropset_stages_programExerciseId_stageIndex` ON `dropset_stages` (`programExerciseId`, `stageIndex`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `workout_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sourceProgramId` INTEGER, `programName` TEXT NOT NULL, `scheduledDateEpochDay` INTEGER NOT NULL, `startedAtMillis` INTEGER NOT NULL, `finishedAtMillis` INTEGER, `accumulatedActiveMillis` INTEGER NOT NULL, `lastResumedAtMillis` INTEGER, `currentExerciseIndex` INTEGER NOT NULL, `status` TEXT NOT NULL, `unlockedQuoteId` TEXT, `unlockedQuoteCycle` INTEGER DEFAULT NULL)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_status` ON `workout_sessions` (`status`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_finishedAtMillis` ON `workout_sessions` (`finishedAtMillis`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `session_exercises` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `sourceProgramExerciseId` INTEGER, `exerciseName` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `isDropset` INTEGER NOT NULL, `supersetGroupId` TEXT, `plannedSets` INTEGER NOT NULL, `plannedReps` INTEGER NOT NULL, `plannedWeight` REAL NOT NULL, `restSeconds` INTEGER NOT NULL, `machineSetting1Label` TEXT NOT NULL, `machineSetting1Value` TEXT NOT NULL, `machineSetting2Label` TEXT NOT NULL, `machineSetting2Value` TEXT NOT NULL, `machineSetting3Label` TEXT NOT NULL, `machineSetting3Value` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercises_sessionId_sortOrder` ON `session_exercises` (`sessionId`, `sortOrder`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercises_exerciseName` ON `session_exercises` (`exerciseName`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `session_set_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionExerciseId` INTEGER NOT NULL, `setIndex` INTEGER NOT NULL, `cardOrder` INTEGER NOT NULL DEFAULT 0, `plannedWeight` REAL NOT NULL, `plannedReps` INTEGER NOT NULL, `actualWeight` REAL NOT NULL, `actualReps` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `completedAtMillis` INTEGER, FOREIGN KEY(`sessionExerciseId`) REFERENCES `session_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_set_records_sessionExerciseId_setIndex` ON `session_set_records` (`sessionExerciseId`, `setIndex`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `session_rest_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, `cardOrder` INTEGER NOT NULL, `durationSeconds` INTEGER NOT NULL, `nextLabel` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_session_rest_items_sessionId_cardOrder` ON `session_rest_items` (`sessionId`, `cardOrder`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `unlocked_quotes` (`quoteId` TEXT NOT NULL PRIMARY KEY, `unlockedAtMillis` INTEGER NOT NULL, `unlockedSessionId` INTEGER DEFAULT NULL, `unlockedWorkoutName` TEXT DEFAULT NULL, `isFavorite` INTEGER NOT NULL DEFAULT 0, `firstCycleUnlocked` INTEGER NOT NULL DEFAULT 1, `lastCycleUnlocked` INTEGER NOT NULL DEFAULT 1, `unlockCount` INTEGER NOT NULL DEFAULT 1, `lastUnlockedAtMillis` INTEGER NOT NULL DEFAULT 0)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_unlocked_quotes_unlockedAtMillis` ON `unlocked_quotes` (`unlockedAtMillis`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_unlocked_quotes_unlockedSessionId` ON `unlocked_quotes` (`unlockedSessionId`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `quote_collection_state` (`id` INTEGER NOT NULL PRIMARY KEY, `currentCycle` INTEGER NOT NULL DEFAULT 1, `updatedAtMillis` INTEGER NOT NULL DEFAULT 0)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `quote_cycle_unlocks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cycleNumber` INTEGER NOT NULL, `quoteId` TEXT NOT NULL, `unlockedAtMillis` INTEGER NOT NULL, `sessionId` INTEGER NOT NULL)")
            rawDb.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_quote_cycle_unlocks_cycleNumber_quoteId` ON `quote_cycle_unlocks` (`cycleNumber`, `quoteId`)")
            rawDb.execSQL("CREATE INDEX IF NOT EXISTS `index_quote_cycle_unlocks_sessionId` ON `quote_cycle_unlocks` (`sessionId`)")
            rawDb.execSQL("CREATE TABLE IF NOT EXISTS `program_builder_drafts` (`sessionId` INTEGER NOT NULL PRIMARY KEY, `programName` TEXT NOT NULL, `isBuilderActive` INTEGER NOT NULL DEFAULT 0, `useActualAsPlan` INTEGER NOT NULL DEFAULT 0, `draftJson` TEXT NOT NULL, `savedTemplateId` INTEGER DEFAULT NULL, `createdAtMillis` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL, FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
            rawDb.version = 8
            rawDb.close()

            val prefs = UserPreferencesRepository(context)
            val db1 = Room.databaseBuilder(context, CadenceDatabase::class.java, dbName)
                .addMigrations(
                    CadenceDatabase.MIGRATION_8_9,
                    CadenceDatabase.MIGRATION_9_10,
                    CadenceDatabase.MIGRATION_10_11
                )
                .allowMainThreadQueries()
                .build()
            val repo1 = WorkoutRepository(db1, db1.workoutDao(), prefs)
            val progId = (repo1.createProgram(CalendarDate.today(), "Recovery Program") as ScheduleActionResult.Success).programId
            val sessionId = repo1.startOrResumeBuildWorkoutSession(progId)!!
            repo1.addExerciseToBuildSession(
                sessionId = sessionId,
                exerciseName = "Romanian Deadlift",
                muscleGroup = "Legs",
                isDropset = false,
                sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 90.0, plannedReps = 8)),
                machineSettings = emptyList(),
                dropsetStages = emptyList()
            )
            repo1.enterBuildDeckFlipStage(sessionId)
            repo1.setBuildStage(sessionId, BuildWorkoutStage.REVIEW)
            db1.close()

            val db2 = Room.databaseBuilder(context, CadenceDatabase::class.java, dbName)
                .addMigrations(
                    CadenceDatabase.MIGRATION_8_9,
                    CadenceDatabase.MIGRATION_9_10,
                    CadenceDatabase.MIGRATION_10_11
                )
                .allowMainThreadQueries()
                .build()
            val repo2 = WorkoutRepository(db2, db2.workoutDao(), prefs)
            val restoredSession = repo2.observeSessionById(sessionId).first { it != null }!!
            val restoredDraft = repo2.getProgramBuilderDraft(sessionId)!!
            assertTrue(restoredSession.isBuildWhileWorkingOut)
            assertEquals(BuildWorkoutStage.REVIEW, restoredDraft.buildStage)
            assertEquals(1, restoredDraft.gatheredExerciseCount)
            assertEquals("Romanian Deadlift", restoredDraft.exerciseEntries.first().exerciseName)
            db2.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `fresh ProgramEditorScreen displays Build While Working Out CTA and launches live build`() {
        val (db, repo) = createInMemoryRepository()
        try {
            val programId = runBlocking {
                (repo.createProgram(CalendarDate.today(), "Fresh Program") as ScheduleActionResult.Success).programId
            }
            val editorVm = ProgramEditorViewModel(programId, repo)
            var launchedBuildForId: Long? = null

            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.DARK) {
                    ProgramEditorScreen(
                        viewModel = editorVm,
                        onNavigateBack = {},
                        onStartWorkout = {},
                        onStartBuildWhileWorkingOut = { id -> launchedBuildForId = id }
                    )
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("start_building_program_button"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Build While Working Out").assertIsDisplayed()
            composeRule.onNodeWithText("Build your program as you train. Add exercises, sets and rests as you go.")
                .assertIsDisplayed()
            composeRule.onNodeWithTag("start_building_program_button").performClick()
            assertEquals(programId, launchedBuildForId)
        } finally {
            db.close()
        }
    }

    @Test
    fun `normal WorkoutZoneScreen does not expose Create Program From Workout`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (db, repo) = createInMemoryRepository()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val timerController = RestTimerController(context, repo.preferences, scope, isAppInForeground = { true })

        try {
            val programId = runBlocking {
                val pid = (repo.createProgram(CalendarDate.today(), "Standard Workout") as ScheduleActionResult.Success).programId
                repo.saveExercise(
                    ProgramExerciseItem(
                        programId = pid,
                        exerciseName = "Bench Press",
                        muscleGroup = "Chest",
                        sortOrder = 0,
                        isDropset = false,
                        supersetGroupId = null,
                        plannedSets = 1,
                        plannedReps = 8,
                        plannedWeight = 80.0,
                        restSeconds = 60,
                        machineSettings = emptyList(),
                        sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8))
                    )
                )
                pid
            }

            val vm = WorkoutZoneViewModel(programId, null, repo, timerController, isBuildMode = false)
            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.DARK) {
                    WorkoutZoneScreen(viewModel = vm, onExitToCalendar = {})
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("finish_workout_button")).fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(
                composeRule.onAllNodes(hasTestTag("create_program_from_workout_button")).fetchSemanticsNodes().isEmpty()
            )
            assertTrue(
                composeRule.onAllNodes(hasText("Create Program From Workout")).fetchSemanticsNodes().isEmpty()
            )
        } finally {
            scope.cancel()
            db.close()
        }
    }

    @Test
    fun `end to end Special Workout Zone, Save & Finish dialog, Deck Flip, Review screen, and Recap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val (db, repo) = createInMemoryRepository()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val timerController = RestTimerController(context, repo.preferences, scope, isAppInForeground = { true })

        try {
            val programId = runBlocking {
                (repo.createProgram(CalendarDate.today(), "Live Push Build") as ScheduleActionResult.Success).programId
            }
            val vm = WorkoutZoneViewModel(programId, null, repo, timerController, isBuildMode = true)

            composeRule.setContent {
                CadenceTheme(themeMode = AppThemeMode.DARK) {
                    WorkoutZoneScreen(viewModel = vm, onExitToCalendar = {})
                }
            }

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("special_workout_zone_screen")).fetchSemanticsNodes().isNotEmpty()
            }

            // Bottom bar has ONLY Add New Exercise & Add Rest; no normal Previous or Finish workout buttons
            composeRule.onNodeWithTag("build_add_exercise_button").assertIsDisplayed()
            composeRule.onNodeWithTag("build_add_rest_button").assertIsDisplayed()
            composeRule.onNodeWithTag("build_save_finish_button").assertIsDisplayed()
            assertTrue(composeRule.onAllNodes(hasTestTag("workout_prev_card_button")).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodes(hasTestTag("workout_complete_session_button")).fetchSemanticsNodes().isEmpty())

            // Add Exercise A and an independent RestCard
            vm.addExerciseToBuildWorkout(
                exerciseName = "Bench Press",
                muscleGroup = "Chest",
                isDropset = false,
                sets = listOf(
                    ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8),
                    ProgramSetItem(setIndex = 1, plannedWeight = 85.0, plannedReps = 6)
                ),
                machineSettings = emptyList(),
                dropsetStages = emptyList(),
                autoRestBetweenSets = false,
                autoRestDurationSeconds = 90
            )
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("build_complete_set_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Add an independent Rest card via UI button
            composeRule.onNodeWithTag("build_add_rest_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("build_confirm_rest_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                (vm.uiState.value.session?.restItems?.size ?: 0) == 1
            }

            // Complete Set 1 -> flips smoothly forward cleanly onto the RestCard!
            composeRule.onNodeWithTag("build_complete_set_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("rest_skip_button")).fetchSemanticsNodes().isNotEmpty()
            }

            // Tap Save & Finish Workout -> opens confirmation dialog
            composeRule.onNodeWithTag("build_save_finish_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("save_and_finish_confirm_dialog")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Finish and save your program?").assertIsDisplayed()

            // Continue Workout keeps user right in Special Workout Zone with existing state intact
            composeRule.onNodeWithTag("build_continue_workout_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("special_workout_zone_screen").assertIsDisplayed()
            assertEquals(1, vm.uiState.value.session?.cards?.count { it is WorkoutCard.ExerciseSetCard && it.isCompleted })

            // Tap Save & Finish Workout -> Confirm Save & Finish -> Deck Flip -> Review Screen
            composeRule.onNodeWithTag("build_save_finish_button").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("build_confirm_save_finish_button").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("build_program_review_screen")).fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodes(hasTestTag("skip_deck_flip_to_review_button")).fetchSemanticsNodes().isNotEmpty()
            }
            if (composeRule.onAllNodes(hasTestTag("build_program_review_screen")).fetchSemanticsNodes().isEmpty()) {
                composeRule.onNodeWithTag("skip_deck_flip_to_review_button").performClick()
            }
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("build_program_review_screen")).fetchSemanticsNodes().isNotEmpty()
            }

            // Rename program on Review screen and confirm workout
            composeRule.onNodeWithTag("review_program_name_input").performTextReplacement("Bench Mastery Built")
            composeRule.onNodeWithTag("review_use_actual_toggle").performClick()
            composeRule.onNodeWithTag("review_confirm_finish_button").performClick()

            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("ven_post_workout_prompt")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("ven_prompt_not_now_button").performClick()
            composeRule.waitUntil(timeoutMillis = 5_000L) {
                composeRule.onAllNodes(hasTestTag("workout_recap_studio")).fetchSemanticsNodes().isNotEmpty()
            }

            val savedTemplates = runBlocking { repo.observeSavedProgramTemplates().first() }
            assertTrue(savedTemplates.any { it.name == "Bench Mastery Built" })
            val completed = runBlocking { repo.observeCompletedSessionSummaries().first() }
            assertEquals(1, completed.size)
        } finally {
            scope.cancel()
            db.close()
        }
    }
}
