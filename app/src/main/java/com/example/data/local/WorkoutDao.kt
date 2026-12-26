package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class ProgramExerciseWithStages(
    @Embedded val exercise: ProgramExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "programExerciseId"
    )
    val stages: List<DropsetStageEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "programExerciseId"
    )
    val sets: List<ProgramExerciseSetEntity>
)

data class ProgramWithExercises(
    @Embedded val program: WorkoutProgramEntity,
    @Relation(
        entity = ProgramExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "programId"
    )
    val exercises: List<ProgramExerciseWithStages>,
    @Relation(
        parentColumn = "id",
        entityColumn = "programId"
    )
    val restItems: List<ProgramRestItemEntity>
)

data class SessionExerciseWithSets(
    @Embedded val exercise: SessionExerciseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionExerciseId"
    )
    val sets: List<SessionSetRecordEntity>
)

data class SessionWithExercises(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(
        entity = SessionExerciseEntity::class,
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val exercises: List<SessionExerciseWithSets>,
    @Relation(
        parentColumn = "id",
        entityColumn = "sessionId"
    )
    val restItems: List<SessionRestItemEntity>
)

@Dao
interface WorkoutDao {

    // ---- Exercise Suggestions ----

    @Query("SELECT * FROM exercise_suggestions ORDER BY isCustom ASC, muscleGroup ASC, name ASC")
    fun observeAllSuggestions(): Flow<List<ExerciseSuggestionEntity>>

    @Query("SELECT COUNT(*) FROM exercise_suggestions")
    suspend fun getSuggestionCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSuggestions(items: List<ExerciseSuggestionEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSuggestion(item: ExerciseSuggestionEntity): Long

    // ---- Calendar Programs & Saved Templates ----

    @Transaction
    @Query("SELECT * FROM workout_programs WHERE isTemplate = 0 AND dateEpochDay BETWEEN :startEpochDay AND :endEpochDay ORDER BY dateEpochDay ASC, sortOrder ASC")
    fun observeProgramsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<ProgramWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_programs WHERE isTemplate = 1 ORDER BY updatedAt DESC, name ASC")
    fun observeSavedTemplates(): Flow<List<ProgramWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_programs WHERE isTemplate = 1 ORDER BY updatedAt DESC, name ASC")
    suspend fun getSavedTemplates(): List<ProgramWithExercises>

    @Transaction
    @Query("SELECT * FROM workout_programs WHERE id = :programId")
    fun observeProgramDetail(programId: Long): Flow<ProgramWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_programs WHERE id = :programId")
    suspend fun getProgramDetail(programId: Long): ProgramWithExercises?

    @Query("SELECT COUNT(*) FROM workout_programs WHERE isTemplate = 0 AND dateEpochDay = :dateEpochDay")
    suspend fun getProgramCountForDate(dateEpochDay: Long): Int

    @Query("SELECT * FROM workout_programs WHERE isTemplate = 0 AND dateEpochDay = :dateEpochDay ORDER BY sortOrder ASC")
    suspend fun getProgramsForDate(dateEpochDay: Long): List<WorkoutProgramEntity>

    @Insert
    suspend fun insertProgram(program: WorkoutProgramEntity): Long

    @Update
    suspend fun updateProgram(program: WorkoutProgramEntity)

    @Query("DELETE FROM workout_programs WHERE id = :programId")
    suspend fun deleteProgramById(programId: Long)

    @Query("UPDATE workout_programs SET name = :name, updatedAt = :updatedAt WHERE id = :programId")
    suspend fun renameProgram(programId: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE workout_programs SET updatedAt = :updatedAt WHERE id = :programId")
    suspend fun touchProgramUpdatedAt(programId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE workout_programs SET sourceTemplateId = :sourceTemplateId WHERE id = :programId")
    suspend fun updateProgramSourceTemplate(programId: Long, sourceTemplateId: Long?)

    @Query("UPDATE workout_programs SET sourceTemplateId = NULL WHERE sourceTemplateId = :templateId")
    suspend fun clearSourceTemplateReferences(templateId: Long)

    @Query("UPDATE workout_programs SET dateEpochDay = :dateEpochDay, sortOrder = :sortOrder, updatedAt = :updatedAt WHERE id = :programId")
    suspend fun updateProgramSchedule(programId: Long, dateEpochDay: Long, sortOrder: Int, updatedAt: Long = System.currentTimeMillis())

    // ---- Program Exercises, Individual Sets, Dropsets, and Separate Rest Items ----

    @Insert
    suspend fun insertExercise(exercise: ProgramExerciseEntity): Long

    @Update
    suspend fun updateExercise(exercise: ProgramExerciseEntity)

    @Query("DELETE FROM program_exercises WHERE id = :exerciseId")
    suspend fun deleteExerciseById(exerciseId: Long)

    @Query("DELETE FROM program_exercises WHERE programId = :programId")
    suspend fun deleteExercisesForProgram(programId: Long)

    @Query("SELECT * FROM program_exercises WHERE programId = :programId ORDER BY sortOrder ASC")
    suspend fun getExercisesForProgram(programId: Long): List<ProgramExerciseEntity>

    @Query("SELECT programId FROM program_exercises WHERE id = :exerciseId")
    suspend fun getProgramIdForExercise(exerciseId: Long): Long?

    @Query("SELECT exerciseKey FROM program_exercises WHERE id = :exerciseId")
    suspend fun getExerciseKeyById(exerciseId: Long): String?

    @Query("UPDATE program_exercises SET sortOrder = :sortOrder WHERE id = :exerciseId")
    suspend fun updateExerciseSortOrder(exerciseId: Long, sortOrder: Int)

    @Query("UPDATE program_exercises SET supersetGroupId = :groupId WHERE id = :exerciseId")
    suspend fun updateExerciseSupersetGroup(exerciseId: Long, groupId: String?)

    @Query("UPDATE program_exercises SET plannedSets = :plannedSets, plannedReps = :plannedReps, plannedWeight = :plannedWeight WHERE id = :exerciseId")
    suspend fun updateExerciseSummaryMetrics(exerciseId: Long, plannedSets: Int, plannedReps: Int, plannedWeight: Double)

    @Insert
    suspend fun insertProgramExerciseSets(sets: List<ProgramExerciseSetEntity>)

    @Query("SELECT * FROM program_exercise_sets WHERE programExerciseId = :programExerciseId ORDER BY setIndex ASC")
    suspend fun getProgramExerciseSets(programExerciseId: Long): List<ProgramExerciseSetEntity>

    @Query("DELETE FROM program_exercise_sets WHERE programExerciseId = :programExerciseId")
    suspend fun deleteSetsForExercise(programExerciseId: Long)

    @Insert
    suspend fun insertDropsetStages(stages: List<DropsetStageEntity>)

    @Query("DELETE FROM dropset_stages WHERE programExerciseId = :programExerciseId")
    suspend fun deleteDropsetStagesForExercise(programExerciseId: Long)

    @Query("UPDATE program_exercises SET autoRestBetweenSets = :enabled, autoRestDurationSeconds = :durationSeconds WHERE id = :exerciseId")
    suspend fun updateExerciseAutoRest(exerciseId: Long, enabled: Boolean, durationSeconds: Int)

    @Query("UPDATE program_exercises SET autoRestBetweenSets = :enabled WHERE id = :exerciseId")
    suspend fun updateExerciseAutoRestEnabled(exerciseId: Long, enabled: Boolean)

    @Query("UPDATE program_exercises SET autoRestDurationSeconds = :durationSeconds WHERE id = :exerciseId")
    suspend fun updateExerciseAutoRestDuration(exerciseId: Long, durationSeconds: Int)

    @Query("UPDATE program_exercises SET autoRestDurationSeconds = :durationSeconds WHERE programId = :programId AND autoRestBetweenSets = 1")
    suspend fun updateEnabledExerciseAutoRestDurationsForProgram(programId: Long, durationSeconds: Int)

    @Query("UPDATE program_rest_items SET durationSeconds = :durationSeconds WHERE id = :restItemId")
    suspend fun updateRestItemDuration(restItemId: Long, durationSeconds: Int)

    @Query("UPDATE program_rest_items SET durationSeconds = :durationSeconds WHERE programId = :programId")
    suspend fun updateAllRestItemDurationsForProgram(programId: Long, durationSeconds: Int)

    @Query("UPDATE program_rest_items SET durationSeconds = :durationSeconds, sortOrder = :sortOrder WHERE id = :restItemId")
    suspend fun updateRestItemDurationAndSort(restItemId: Long, durationSeconds: Int, sortOrder: Int)

    @Query("SELECT * FROM program_rest_items WHERE programId = :programId ORDER BY sortOrder ASC")
    suspend fun getRestItemsForProgram(programId: Long): List<ProgramRestItemEntity>

    @Insert
    suspend fun insertRestItem(item: ProgramRestItemEntity): Long

    @Update
    suspend fun updateRestItem(item: ProgramRestItemEntity)

    @Query("DELETE FROM program_rest_items WHERE id = :restItemId")
    suspend fun deleteRestItemById(restItemId: Long)

    @Query("DELETE FROM program_rest_items WHERE programId = :programId")
    suspend fun deleteRestItemsForProgram(programId: Long)

    @Query("UPDATE program_rest_items SET sortOrder = :sortOrder WHERE id = :restItemId")
    suspend fun updateRestItemSortOrder(restItemId: Long, sortOrder: Int)

    @Query(
        """
        UPDATE program_rest_items
        SET sortOrder = :sortOrder,
            targetExerciseId = :targetExerciseId,
            afterSetIndex = :afterSetIndex,
            repeatBetweenSets = :repeatBetweenSets,
            targetSupersetGroupId = :targetSupersetGroupId,
            isAutoGenerated = :isAutoGenerated
        WHERE id = :restItemId
        """
    )
    suspend fun updateRestItemPlacement(
        restItemId: Long,
        sortOrder: Int,
        targetExerciseId: Long?,
        afterSetIndex: Int?,
        repeatBetweenSets: Boolean,
        targetSupersetGroupId: String? = null,
        isAutoGenerated: Boolean = false
    )

    // ---- Workout Sessions & History ----

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAtMillis DESC LIMIT 1")
    fun observeActiveSession(): Flow<SessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'ACTIVE' ORDER BY startedAtMillis DESC LIMIT 1")
    suspend fun getActiveSession(): SessionWithExercises?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    fun observeSessionById(sessionId: Long): Flow<SessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): SessionWithExercises?

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY finishedAtMillis DESC")
    fun observeCompletedSessions(): Flow<List<SessionWithExercises>>

    @Transaction
    @Query("SELECT * FROM workout_sessions WHERE status = 'COMPLETED' ORDER BY finishedAtMillis DESC")
    suspend fun getCompletedSessions(): List<SessionWithExercises>

    @Transaction
    @Query(
        """
        SELECT se.* FROM session_exercises se
        INNER JOIN workout_sessions ws ON se.sessionId = ws.id
        WHERE ws.status = 'COMPLETED' AND LOWER(se.exerciseName) = LOWER(:exerciseName)
        ORDER BY ws.finishedAtMillis DESC
        LIMIT 1
        """
    )
    suspend fun getLastCompletedExerciseRecord(exerciseName: String): SessionExerciseWithSets?

    @Transaction
    @Query(
        """
        SELECT se.* FROM session_exercises se
        INNER JOIN workout_sessions ws ON se.sessionId = ws.id
        WHERE ws.status = 'COMPLETED'
        ORDER BY ws.finishedAtMillis DESC
        """
    )
    fun observeAllCompletedExerciseRecords(): Flow<List<SessionExerciseWithSets>>

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("UPDATE workout_sessions SET currentExerciseIndex = :index WHERE id = :sessionId")
    suspend fun updateSessionCurrentExercise(sessionId: Long, index: Int)

    @Query("UPDATE workout_sessions SET accumulatedActiveMillis = :accumulatedMillis, lastResumedAtMillis = :lastResumedAtMillis WHERE id = :sessionId")
    suspend fun updateSessionTiming(sessionId: Long, accumulatedMillis: Long, lastResumedAtMillis: Long?)

    @Insert
    suspend fun insertSessionExercise(exercise: SessionExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionExerciseExact(exercise: SessionExerciseEntity): Long

    @Update
    suspend fun updateSessionExercise(exercise: SessionExerciseEntity)

    @Query("SELECT * FROM session_exercises WHERE sessionId = :sessionId ORDER BY sortOrder ASC")
    suspend fun getSessionExercises(sessionId: Long): List<SessionExerciseEntity>

    @Query("SELECT * FROM session_exercises WHERE id = :sessionExerciseId LIMIT 1")
    suspend fun getSessionExerciseById(sessionExerciseId: Long): SessionExerciseEntity?

    @Query("DELETE FROM session_exercises WHERE id = :sessionExerciseId")
    suspend fun deleteSessionExerciseById(sessionExerciseId: Long)

    @Query("UPDATE session_exercises SET sortOrder = :sortOrder WHERE id = :sessionExerciseId")
    suspend fun updateSessionExerciseSortOrder(sessionExerciseId: Long, sortOrder: Int)

    @Query("UPDATE session_exercises SET isCompleted = :isCompleted WHERE id = :sessionExerciseId")
    suspend fun updateSessionExerciseCompleted(sessionExerciseId: Long, isCompleted: Boolean)

    @Query("UPDATE session_exercises SET supersetGroupId = :groupId WHERE id = :sessionExerciseId")
    suspend fun updateSessionExerciseSupersetGroup(sessionExerciseId: Long, groupId: String?)

    @Query("UPDATE workout_sessions SET programName = :programName WHERE id = :sessionId")
    suspend fun updateSessionProgramName(sessionId: Long, programName: String)

    @Insert
    suspend fun insertSessionSetRecords(records: List<SessionSetRecordEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionSetRecordsExact(records: List<SessionSetRecordEntity>)

    @Query("SELECT * FROM session_set_records WHERE sessionExerciseId = :sessionExerciseId ORDER BY setIndex ASC")
    suspend fun getSessionSetRecordsForExercise(sessionExerciseId: Long): List<SessionSetRecordEntity>

    @Query("UPDATE session_set_records SET cardOrder = :cardOrder WHERE id = :recordId")
    suspend fun updateSessionSetCardOrder(recordId: Long, cardOrder: Int)

    @Query("UPDATE session_set_records SET setIndex = :setIndex, cardOrder = :cardOrder WHERE id = :recordId")
    suspend fun updateSessionSetIndexAndOrder(recordId: Long, setIndex: Int, cardOrder: Int)

    @Query(
        """
        UPDATE session_set_records
        SET plannedWeight = :plannedWeight, plannedReps = :plannedReps, actualWeight = :actualWeight, actualReps = :actualReps
        WHERE id = :recordId
        """
    )
    suspend fun updateSessionSetPlanAndActual(
        recordId: Long,
        plannedWeight: Double,
        plannedReps: Int,
        actualWeight: Double,
        actualReps: Int
    )

    @Query("DELETE FROM session_set_records WHERE id = :recordId")
    suspend fun deleteSessionSetRecordById(recordId: Long)

    @Insert
    suspend fun insertSessionRestItem(item: SessionRestItemEntity): Long

    @Insert
    suspend fun insertSessionRestItems(items: List<SessionRestItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionRestItemsExact(items: List<SessionRestItemEntity>)

    @Query("SELECT * FROM session_rest_items WHERE sessionId = :sessionId ORDER BY cardOrder ASC")
    suspend fun getSessionRestItems(sessionId: Long): List<SessionRestItemEntity>

    @Query("UPDATE session_rest_items SET cardOrder = :cardOrder, durationSeconds = :durationSeconds, nextLabel = :nextLabel WHERE id = :restId")
    suspend fun updateSessionRestItem(restId: Long, cardOrder: Int, durationSeconds: Int, nextLabel: String)

    @Query("DELETE FROM session_rest_items WHERE id = :restId")
    suspend fun deleteSessionRestItemById(restId: Long)

    @Query("UPDATE session_rest_items SET isCompleted = :isCompleted WHERE id = :restId")
    suspend fun updateSessionRestCompleted(restId: Long, isCompleted: Boolean)

    @Query(
        """
        UPDATE session_set_records
        SET actualWeight = :actualWeight, actualReps = :actualReps, isCompleted = :isCompleted, completedAtMillis = :completedAtMillis
        WHERE id = :recordId
        """
    )
    suspend fun updateSetRecord(
        recordId: Long,
        actualWeight: Double,
        actualReps: Int,
        isCompleted: Boolean,
        completedAtMillis: Long?
    )

    // ---- Program Builder Drafts (Workout Zone -> Program Template) ----

    @Query("SELECT * FROM program_builder_drafts WHERE sessionId = :sessionId LIMIT 1")
    fun observeProgramBuilderDraft(sessionId: Long): Flow<ProgramBuilderDraftEntity?>

    @Query("SELECT * FROM program_builder_drafts WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getProgramBuilderDraft(sessionId: Long): ProgramBuilderDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgramBuilderDraft(entity: ProgramBuilderDraftEntity)

    @Query("DELETE FROM program_builder_drafts WHERE sessionId = :sessionId")
    suspend fun deleteProgramBuilderDraft(sessionId: Long)
}
