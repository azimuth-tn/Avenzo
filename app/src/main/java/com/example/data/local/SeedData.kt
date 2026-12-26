package com.example.data.local

import com.example.domain.CalendarDate

object SeedData {

    val predefinedExercises: List<ExerciseSuggestionEntity> = listOf(
        // Chest
        ExerciseSuggestionEntity(name = "Barbell Bench Press", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Incline Dumbbell Press", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Dumbbell Bench Press", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Cable Chest Fly", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Machine Chest Press", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Pec Deck Fly", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Weighted Dip", muscleGroup = "Chest"),
        ExerciseSuggestionEntity(name = "Push-Up", muscleGroup = "Chest"),

        // Back
        ExerciseSuggestionEntity(name = "Lat Pulldown", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Barbell Bent-Over Row", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Seated Cable Row", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Pull-Up", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Single-Arm Dumbbell Row", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Chest-Supported Row", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Straight-Arm Pulldown", muscleGroup = "Back"),
        ExerciseSuggestionEntity(name = "Face Pull", muscleGroup = "Back"),

        // Shoulders
        ExerciseSuggestionEntity(name = "Overhead Barbell Press", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Seated Dumbbell Shoulder Press", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Dumbbell Lateral Raise", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Cable Lateral Raise", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Reverse Pec Deck", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Machine Shoulder Press", muscleGroup = "Shoulders"),
        ExerciseSuggestionEntity(name = "Arnold Press", muscleGroup = "Shoulders"),

        // Arms
        ExerciseSuggestionEntity(name = "EZ-Bar Bicep Curl", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Incline Dumbbell Curl", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Hammer Curl", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Cable Rope Triceps Pushdown", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Overhead Cable Triceps Extension", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Skull Crusher", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Preacher Curl", muscleGroup = "Arms"),
        ExerciseSuggestionEntity(name = "Cable Curl", muscleGroup = "Arms"),

        // Legs
        ExerciseSuggestionEntity(name = "Barbell Back Squat", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Romanian Deadlift", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Leg Press", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Hack Squat", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Seated Leg Curl", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Lying Leg Curl", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Leg Extension", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Bulgarian Split Squat", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Standing Calf Raise", muscleGroup = "Legs"),
        ExerciseSuggestionEntity(name = "Hip Thrust", muscleGroup = "Legs"),

        // Core
        ExerciseSuggestionEntity(name = "Cable Crunch", muscleGroup = "Core"),
        ExerciseSuggestionEntity(name = "Hanging Leg Raise", muscleGroup = "Core"),
        ExerciseSuggestionEntity(name = "Ab Wheel Rollout", muscleGroup = "Core"),
        ExerciseSuggestionEntity(name = "Pallof Press", muscleGroup = "Core"),
        ExerciseSuggestionEntity(name = "Plank", muscleGroup = "Core"),
        ExerciseSuggestionEntity(name = "Decline Sit-Up", muscleGroup = "Core")
    )

    private suspend fun insertExerciseWithSets(
        dao: WorkoutDao,
        entity: ProgramExerciseEntity,
        sets: List<Pair<Double, Int>>
    ): Long {
        val exId = dao.insertExercise(entity)
        dao.insertProgramExerciseSets(
            sets.mapIndexed { idx, (weight, reps) ->
                ProgramExerciseSetEntity(
                    programExerciseId = exId,
                    setIndex = idx,
                    plannedWeight = weight,
                    plannedReps = reps
                )
            }
        )
        return exId
    }

    suspend fun seedInitialSampleWorkouts(dao: WorkoutDao, today: CalendarDate) {
        // Seed reusable starter Saved Program templates
        val pushTemplateId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = 0L,
                name = "Push Day",
                sortOrder = 0,
                isTemplate = true
            )
        )
        populatePushDay(dao, pushTemplateId)

        val pullTemplateId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = 0L,
                name = "Pull Day",
                sortOrder = 0,
                isTemplate = true
            )
        )
        populatePullDay(dao, pullTemplateId)

        val legTemplateId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = 0L,
                name = "Leg Day",
                sortOrder = 0,
                isTemplate = true
            )
        )
        populateLegDay(dao, legTemplateId)

        // Schedule independent initial calendar instances linked to the starter templates
        val pushId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = today.epochDay,
                name = "Push Day",
                sortOrder = 0,
                isTemplate = false,
                sourceTemplateId = pushTemplateId
            )
        )
        populatePushDay(dao, pushId)

        val pullId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = today.plusDays(2).epochDay,
                name = "Pull Day",
                sortOrder = 0,
                isTemplate = false,
                sourceTemplateId = pullTemplateId
            )
        )
        populatePullDay(dao, pullId)

        val legId = dao.insertProgram(
            WorkoutProgramEntity(
                dateEpochDay = today.plusDays(4).epochDay,
                name = "Leg Day",
                sortOrder = 0,
                isTemplate = false,
                sourceTemplateId = legTemplateId
            )
        )
        populateLegDay(dao, legId)
    }

    private suspend fun populatePushDay(dao: WorkoutDao, programId: Long) {
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Barbell Bench Press",
                muscleGroup = "Chest",
                sortOrder = 0,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 60.0,
                restSeconds = 0
            ),
            sets = listOf(60.0 to 10, 70.0 to 8, 75.0 to 6)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 1,
                durationSeconds = 90,
                repeatBetweenSets = true
            )
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Incline Dumbbell Press",
                muscleGroup = "Chest",
                sortOrder = 2,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 26.0,
                restSeconds = 0,
                machineSetting1Label = "Bench angle",
                machineSetting1Value = "30 deg"
            ),
            sets = listOf(24.0 to 10, 26.0 to 10, 26.0 to 8)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 3,
                durationSeconds = 90,
                repeatBetweenSets = false
            )
        )
        val ssId = "superset-push-shoulders-$programId"
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Machine Shoulder Press",
                muscleGroup = "Shoulders",
                sortOrder = 4,
                supersetGroupId = ssId,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 45.0,
                restSeconds = 0,
                machineSetting1Label = "Seat height",
                machineSetting1Value = "4",
                machineSetting2Label = "Backrest",
                machineSetting2Value = "2"
            ),
            sets = listOf(45.0 to 10, 45.0 to 10, 45.0 to 10)
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Dumbbell Lateral Raise",
                muscleGroup = "Shoulders",
                sortOrder = 5,
                supersetGroupId = ssId,
                plannedSets = 3,
                plannedReps = 12,
                plannedWeight = 10.0,
                restSeconds = 0
            ),
            sets = listOf(10.0 to 12, 10.0 to 12, 10.0 to 12)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 6,
                durationSeconds = 90,
                repeatBetweenSets = false
            )
        )
        val dropExerciseId = dao.insertExercise(
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Cable Rope Triceps Pushdown",
                muscleGroup = "Arms",
                sortOrder = 7,
                isDropset = true,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 30.0,
                restSeconds = 0,
                machineSetting1Label = "Pulley height",
                machineSetting1Value = "Top"
            )
        )
        dao.insertDropsetStages(
            listOf(
                DropsetStageEntity(programExerciseId = dropExerciseId, stageIndex = 0, plannedWeight = 30.0, plannedReps = 10),
                DropsetStageEntity(programExerciseId = dropExerciseId, stageIndex = 1, plannedWeight = 22.5, plannedReps = 10),
                DropsetStageEntity(programExerciseId = dropExerciseId, stageIndex = 2, plannedWeight = 15.0, plannedReps = 12)
            )
        )
    }

    private suspend fun populatePullDay(dao: WorkoutDao, programId: Long) {
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Lat Pulldown",
                muscleGroup = "Back",
                sortOrder = 0,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 55.0,
                restSeconds = 0,
                machineSetting1Label = "Thigh pad",
                machineSetting1Value = "3"
            ),
            sets = listOf(55.0 to 10, 55.0 to 10, 60.0 to 8)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 1,
                durationSeconds = 90,
                repeatBetweenSets = false
            )
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Seated Cable Row",
                muscleGroup = "Back",
                sortOrder = 2,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 50.0,
                restSeconds = 0,
                machineSetting1Label = "Chest pad",
                machineSetting1Value = "4"
            ),
            sets = listOf(50.0 to 10, 50.0 to 10, 50.0 to 10)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 3,
                durationSeconds = 60,
                repeatBetweenSets = false
            )
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Face Pull",
                muscleGroup = "Back",
                sortOrder = 4,
                plannedSets = 3,
                plannedReps = 15,
                plannedWeight = 20.0,
                restSeconds = 0
            ),
            sets = listOf(20.0 to 15, 20.0 to 15, 20.0 to 15)
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Hammer Curl",
                muscleGroup = "Arms",
                sortOrder = 5,
                plannedSets = 3,
                plannedReps = 12,
                plannedWeight = 14.0,
                restSeconds = 0
            ),
            sets = listOf(14.0 to 12, 14.0 to 12, 14.0 to 12)
        )
    }

    private suspend fun populateLegDay(dao: WorkoutDao, programId: Long) {
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Barbell Back Squat",
                muscleGroup = "Legs",
                sortOrder = 0,
                plannedSets = 4,
                plannedReps = 6,
                plannedWeight = 90.0,
                restSeconds = 0
            ),
            sets = listOf(80.0 to 8, 90.0 to 6, 90.0 to 6, 95.0 to 5)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 1,
                durationSeconds = 120,
                repeatBetweenSets = true
            )
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Leg Press",
                muscleGroup = "Legs",
                sortOrder = 2,
                plannedSets = 3,
                plannedReps = 10,
                plannedWeight = 140.0,
                restSeconds = 0,
                machineSetting1Label = "Backrest",
                machineSetting1Value = "3",
                machineSetting2Label = "Safety stop",
                machineSetting2Value = "5"
            ),
            sets = listOf(140.0 to 10, 140.0 to 10, 150.0 to 8)
        )
        dao.insertRestItem(
            ProgramRestItemEntity(
                programId = programId,
                sortOrder = 3,
                durationSeconds = 90,
                repeatBetweenSets = false
            )
        )
        insertExerciseWithSets(
            dao,
            ProgramExerciseEntity(
                programId = programId,
                exerciseName = "Seated Leg Curl",
                muscleGroup = "Legs",
                sortOrder = 4,
                plannedSets = 3,
                plannedReps = 12,
                plannedWeight = 45.0,
                restSeconds = 0,
                machineSetting1Label = "Seat",
                machineSetting1Value = "4",
                machineSetting2Label = "Ankle pad",
                machineSetting2Value = "2"
            ),
            sets = listOf(45.0 to 12, 45.0 to 12, 45.0 to 12)
        )
    }
}
