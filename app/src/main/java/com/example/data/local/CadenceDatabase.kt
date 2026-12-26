package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseSuggestionEntity::class,
        WorkoutProgramEntity::class,
        ProgramExerciseEntity::class,
        ProgramExerciseSetEntity::class,
        ProgramRestItemEntity::class,
        DropsetStageEntity::class,
        WorkoutSessionEntity::class,
        SessionExerciseEntity::class,
        SessionSetRecordEntity::class,
        SessionRestItemEntity::class,
        ProgramBuilderDraftEntity::class
    ],
    version = 11,
    exportSchema = false
)
abstract class CadenceDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao

    companion object {
        @Volatile
        private var INSTANCE: CadenceDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Individual per-set planning table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `program_exercise_sets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `programExerciseId` INTEGER NOT NULL,
                        `setIndex` INTEGER NOT NULL,
                        `plannedWeight` REAL NOT NULL,
                        `plannedReps` INTEGER NOT NULL,
                        FOREIGN KEY(`programExerciseId`) REFERENCES `program_exercises`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_program_exercise_sets_programExerciseId_setIndex` ON `program_exercise_sets` (`programExerciseId`, `setIndex`)"
                )

                // Backfill per-set rows from existing v1 program_exercises
                db.execSQL(
                    """
                    WITH RECURSIVE set_seq(pe_id, idx, max_sets, w, r) AS (
                        SELECT id, 0, CASE WHEN plannedSets < 1 THEN 1 ELSE plannedSets END, plannedWeight, plannedReps
                        FROM program_exercises
                        WHERE isDropset = 0
                        UNION ALL
                        SELECT pe_id, idx + 1, max_sets, w, r
                        FROM set_seq
                        WHERE idx + 1 < max_sets
                    )
                    INSERT INTO `program_exercise_sets` (`programExerciseId`, `setIndex`, `plannedWeight`, `plannedReps`)
                    SELECT pe_id, idx, w, r FROM set_seq
                    """.trimIndent()
                )

                // 2. First-class separate rest items table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `program_rest_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `programId` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `repeatBetweenSets` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`programId`) REFERENCES `workout_programs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_program_rest_items_programId_sortOrder` ON `program_rest_items` (`programId`, `sortOrder`)"
                )

                // Safely migrate existing non-superset-mid rest periods into explicit separate Rest items
                db.execSQL(
                    """
                    INSERT INTO `program_rest_items` (`programId`, `sortOrder`, `durationSeconds`, `repeatBetweenSets`)
                    SELECT pe.programId,
                           pe.sortOrder * 2 + 1,
                           pe.restSeconds,
                           CASE WHEN pe.supersetGroupId IS NULL AND pe.isDropset = 0 THEN 1 ELSE 0 END
                    FROM program_exercises pe
                    WHERE pe.restSeconds > 0
                      AND NOT EXISTS (
                          SELECT 1 FROM program_exercises nxt
                          WHERE nxt.programId = pe.programId
                            AND nxt.sortOrder = pe.sortOrder + 1
                            AND pe.supersetGroupId IS NOT NULL
                            AND nxt.supersetGroupId = pe.supersetGroupId
                      )
                    """.trimIndent()
                )
                db.execSQL("UPDATE `program_exercises` SET `sortOrder` = `sortOrder` * 2")

                // 3. Session card ordering and rest cards
                db.execSQL(
                    "ALTER TABLE `session_set_records` ADD COLUMN `cardOrder` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `session_rest_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sessionId` INTEGER NOT NULL,
                        `cardOrder` INTEGER NOT NULL,
                        `durationSeconds` INTEGER NOT NULL,
                        `nextLabel` TEXT NOT NULL,
                        `isCompleted` INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_session_rest_items_sessionId_cardOrder` ON `session_rest_items` (`sessionId`, `cardOrder`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `program_rest_items` ADD COLUMN `targetExerciseId` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `program_rest_items` ADD COLUMN `afterSetIndex` INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_programs` ADD COLUMN `isTemplate` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `workout_programs` ADD COLUMN `sourceTemplateId` INTEGER DEFAULT NULL")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_workout_programs_isTemplate_dateEpochDay_sortOrder` ON `workout_programs` (`isTemplate`, `dateEpochDay`, `sortOrder`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `program_exercises` ADD COLUMN `autoRestBetweenSets` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `program_exercises` ADD COLUMN `autoRestDurationSeconds` INTEGER NOT NULL DEFAULT 90")
                db.execSQL("ALTER TABLE `program_rest_items` ADD COLUMN `isAutoGenerated` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `program_rest_items` ADD COLUMN `targetSupersetGroupId` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sessions` ADD COLUMN `unlockedQuoteId` TEXT DEFAULT NULL")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `unlocked_quotes` (
                        `quoteId` TEXT NOT NULL PRIMARY KEY,
                        `unlockedAtMillis` INTEGER NOT NULL,
                        `unlockedSessionId` INTEGER DEFAULT NULL,
                        `unlockedWorkoutName` TEXT DEFAULT NULL,
                        `isFavorite` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_unlocked_quotes_unlockedAtMillis` ON `unlocked_quotes` (`unlockedAtMillis`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_unlocked_quotes_unlockedSessionId` ON `unlocked_quotes` (`unlockedSessionId`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sessions` ADD COLUMN `unlockedQuoteCycle` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `unlocked_quotes` ADD COLUMN `firstCycleUnlocked` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `unlocked_quotes` ADD COLUMN `lastCycleUnlocked` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `unlocked_quotes` ADD COLUMN `unlockCount` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `unlocked_quotes` ADD COLUMN `lastUnlockedAtMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `unlocked_quotes` SET `lastUnlockedAtMillis` = `unlockedAtMillis` WHERE `lastUnlockedAtMillis` = 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quote_collection_state` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `currentCycle` INTEGER NOT NULL DEFAULT 1,
                        `updatedAtMillis` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `quote_collection_state` (`id`, `currentCycle`, `updatedAtMillis`) VALUES (1, 1, 0)"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quote_cycle_unlocks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cycleNumber` INTEGER NOT NULL,
                        `quoteId` TEXT NOT NULL,
                        `unlockedAtMillis` INTEGER NOT NULL,
                        `sessionId` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_quote_cycle_unlocks_cycleNumber_quoteId` ON `quote_cycle_unlocks` (`cycleNumber`, `quoteId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_quote_cycle_unlocks_sessionId` ON `quote_cycle_unlocks` (`sessionId`)"
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `quote_cycle_unlocks` (`cycleNumber`, `quoteId`, `unlockedAtMillis`, `sessionId`)
                    SELECT 1, `quoteId`, `unlockedAtMillis`, COALESCE(`unlockedSessionId`, 0)
                    FROM `unlocked_quotes`
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `program_builder_drafts` (
                        `sessionId` INTEGER NOT NULL PRIMARY KEY,
                        `programName` TEXT NOT NULL,
                        `isBuilderActive` INTEGER NOT NULL DEFAULT 0,
                        `useActualAsPlan` INTEGER NOT NULL DEFAULT 0,
                        `draftJson` TEXT NOT NULL,
                        `savedTemplateId` INTEGER DEFAULT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`sessionId`) REFERENCES `workout_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workout_sessions` ADD COLUMN `isBuildWhileWorkingOut` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `program_builder_drafts` ADD COLUMN `buildStage` TEXT NOT NULL DEFAULT 'TRAINING'")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `program_exercises` ADD COLUMN `exerciseKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `session_exercises` ADD COLUMN `exerciseKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `program_exercises` SET `exerciseKey` = LOWER(TRIM(`exerciseName`)) WHERE `exerciseKey` = ''")
                db.execSQL("UPDATE `session_exercises` SET `exerciseKey` = LOWER(TRIM(`exerciseName`)) WHERE `exerciseKey` = ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_session_exercises_exerciseKey` ON `session_exercises` (`exerciseKey`)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Drop quote-specific tables safely
                db.execSQL("DROP TABLE IF EXISTS `unlocked_quotes`")
                db.execSQL("DROP TABLE IF EXISTS `quote_collection_state`")
                db.execSQL("DROP TABLE IF EXISTS `quote_cycle_unlocks`")

                // Backup child rows into TEMP tables because SQLite ignores PRAGMA foreign_keys = OFF
                // while inside Room's migration transaction; dropping workout_sessions would otherwise
                // CASCADE-delete workout history, sets, rest cards, and builder drafts.
                db.execSQL("CREATE TEMP TABLE `_bak_session_exercises` AS SELECT * FROM `session_exercises`")
                db.execSQL("CREATE TEMP TABLE `_bak_session_set_records` AS SELECT * FROM `session_set_records`")
                db.execSQL("CREATE TEMP TABLE `_bak_session_rest_items` AS SELECT * FROM `session_rest_items`")
                db.execSQL("CREATE TEMP TABLE `_bak_program_builder_drafts` AS SELECT * FROM `program_builder_drafts`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `workout_sessions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceProgramId` INTEGER,
                        `programName` TEXT NOT NULL,
                        `scheduledDateEpochDay` INTEGER NOT NULL,
                        `startedAtMillis` INTEGER NOT NULL,
                        `finishedAtMillis` INTEGER,
                        `accumulatedActiveMillis` INTEGER NOT NULL,
                        `lastResumedAtMillis` INTEGER,
                        `currentExerciseIndex` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `isBuildWhileWorkingOut` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `workout_sessions_new` (
                        `id`, `sourceProgramId`, `programName`, `scheduledDateEpochDay`,
                        `startedAtMillis`, `finishedAtMillis`, `accumulatedActiveMillis`,
                        `lastResumedAtMillis`, `currentExerciseIndex`, `status`,
                        `isBuildWhileWorkingOut`
                    )
                    SELECT
                        `id`, `sourceProgramId`, `programName`, `scheduledDateEpochDay`,
                        `startedAtMillis`, `finishedAtMillis`, `accumulatedActiveMillis`,
                        `lastResumedAtMillis`, `currentExerciseIndex`, `status`,
                        `isBuildWhileWorkingOut`
                    FROM `workout_sessions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `workout_sessions`")
                db.execSQL("ALTER TABLE `workout_sessions_new` RENAME TO `workout_sessions`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_status` ON `workout_sessions` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workout_sessions_finishedAtMillis` ON `workout_sessions` (`finishedAtMillis`)")

                // Restore child rows (no-op for rows still present if FK was off; restores all rows if CASCADE ran)
                db.execSQL("INSERT OR IGNORE INTO `session_exercises` SELECT * FROM `_bak_session_exercises`")
                db.execSQL("INSERT OR IGNORE INTO `session_set_records` SELECT * FROM `_bak_session_set_records`")
                db.execSQL("INSERT OR IGNORE INTO `session_rest_items` SELECT * FROM `_bak_session_rest_items`")
                db.execSQL("INSERT OR IGNORE INTO `program_builder_drafts` SELECT * FROM `_bak_program_builder_drafts`")

                db.execSQL("DROP TABLE IF EXISTS `_bak_program_builder_drafts`")
                db.execSQL("DROP TABLE IF EXISTS `_bak_session_rest_items`")
                db.execSQL("DROP TABLE IF EXISTS `_bak_session_set_records`")
                db.execSQL("DROP TABLE IF EXISTS `_bak_session_exercises`")
            }
        }

        fun getInstance(context: Context): CadenceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CadenceDatabase::class.java,
                    "cadence_workout.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
