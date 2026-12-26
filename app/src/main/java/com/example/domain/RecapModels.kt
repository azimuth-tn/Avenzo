package com.example.domain

import androidx.compose.runtime.Immutable
import kotlin.math.abs

enum class RecapFormat(
    val label: String,
    val aspectLabel: String,
    val widthPx: Int,
    val heightPx: Int,
    val fileSlug: String
) {
    STORY_9_16(
        label = "Story",
        aspectLabel = "9:16",
        widthPx = 1080,
        heightPx = 1920,
        fileSlug = "story_9x16"
    ),
    PORTRAIT_4_5(
        label = "Portrait",
        aspectLabel = "4:5",
        widthPx = 1080,
        heightPx = 1350,
        fileSlug = "portrait_4x5"
    ),
    SQUARE_1_1(
        label = "Square",
        aspectLabel = "1:1",
        widthPx = 1080,
        heightPx = 1080,
        fileSlug = "square_1x1"
    );

    val aspectRatio: Float get() = widthPx.toFloat() / heightPx.toFloat()
}

enum class RecapThemeFinish(val label: String) {
    OBSIDIAN("Obsidian"),
    ALABASTER("Alabaster")
}

enum class RecapPhotoLayout(
    val label: String,
    val description: String
) {
    LOWER_EDITORIAL("Lower Band", "Keeps upper photo clear"),
    SPLIT_FRAME("Split Frame", "Keeps center open"),
    MINIMAL_ANCHOR("Corner Anchor", "Minimalist lower frame")
}

@Immutable
data class RecapPhotoTransform(
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f
)

enum class PersonalRecordKind {
    WEIGHT_PR,
    REP_PR
}

@Immutable
data class RecapPersonalRecord(
    val exerciseName: String,
    val bestWeight: Double,
    val bestReps: Int,
    val previousBestWeight: Double,
    val previousBestRepsAtWeight: Int,
    val kind: PersonalRecordKind
) {
    fun formatHighlight(weightUnit: String): String {
        val weightStr = Formatters.formatWeight(bestWeight, weightUnit)
        return when (kind) {
            PersonalRecordKind.WEIGHT_PR -> {
                val delta = (bestWeight - previousBestWeight).coerceAtLeast(0.0)
                val deltaText = if (delta >= 0.05) " (+${Formatters.formatWeight(delta, weightUnit)})" else ""
                "$weightStr × $bestReps$deltaText"
            }
            PersonalRecordKind.REP_PR -> {
                val repDelta = (bestReps - previousBestRepsAtWeight).coerceAtLeast(0)
                val deltaText = if (repDelta > 0) " (+$repDelta reps)" else ""
                "$weightStr × $bestReps$deltaText"
            }
        }
    }
}

@Immutable
data class RecapExerciseHighlight(
    val exerciseName: String,
    val completedSetsCount: Int,
    val topWeight: Double?,
    val topReps: Int,
    val isDropset: Boolean,
    val volumeContribution: Double,
    val isPr: Boolean
) {
    fun formatCompactLedger(weightUnit: String): String {
        val setPart = "${completedSetsCount}×"
        return if (topWeight != null && topWeight > 0.0 && topReps > 0) {
            "$setPart · ${Formatters.formatWeight(topWeight, weightUnit)}"
        } else if (completedSetsCount == 1) {
            "1 set"
        } else {
            "$completedSetsCount sets"
        }
    }
}

@Immutable
data class WorkoutRecapData(
    val sessionId: Long,
    val programName: String,
    val completedDate: CalendarDate,
    val durationSeconds: Int,
    val completedExercises: Int,
    val totalExercises: Int,
    val completedSets: Int,
    val totalSets: Int,
    val totalVolume: Double?,
    val personalRecords: List<RecapPersonalRecord>,
    val exerciseHighlights: List<RecapExerciseHighlight>,
    val achievementHeadline: String?
)

@Immutable
data class RecapCustomization(
    val includeDuration: Boolean = true,
    val includeVolume: Boolean = true,
    val includePersonalRecords: Boolean = true,
    val includeExercises: Boolean = true,
    val includeDate: Boolean = true,
    val finish: RecapThemeFinish = RecapThemeFinish.OBSIDIAN,
    val photoLayout: RecapPhotoLayout = RecapPhotoLayout.LOWER_EDITORIAL
)

/**
 * Pure domain calculator producing verifiable workout recap telemetry strictly
 * from recorded session data and prior completed sessions in the local database.
 * Never invents PRs, calories, volume, or machine settings, and excludes weekly/app branding counts.
 */
object RecapAnalyticsCalculator {

    private const val WEIGHT_EPSILON = 0.01

    fun compute(
        session: WorkoutSessionDetail,
        allCompletedSessions: List<WorkoutSessionDetail>
    ): WorkoutRecapData {
        val finishedMillis = session.finishedAtMillis ?: session.startedAtMillis
        val completedDate = CalendarDate.fromEpochMillis(finishedMillis)
        val durationSeconds = (session.accumulatedActiveMillis / 1000L).toInt().coerceAtLeast(0)

        // Prior sessions strictly older than (or separate from) the current session
        val priorSessions = allCompletedSessions.filter { other ->
            other.id != session.id &&
                other.status == SessionStatus.COMPLETED &&
                (other.finishedAtMillis ?: other.startedAtMillis) <= finishedMillis
        }

        // Map normalized exercise name -> all previously completed weighted sets
        val priorWeightedSetsByExercise = mutableMapOf<String, MutableList<SessionSetRecordItem>>()
        for (prior in priorSessions) {
            for (ex in prior.exercises) {
                val key = ex.exerciseName.trim().lowercase()
                val validSets = ex.sets.filter { it.isCompleted && it.actualWeight > 0.0 && it.actualReps > 0 }
                if (validSets.isNotEmpty()) {
                    priorWeightedSetsByExercise.getOrPut(key) { mutableListOf() }.addAll(validSets)
                }
            }
        }

        val personalRecords = mutableListOf<RecapPersonalRecord>()
        val prExerciseKeys = mutableSetOf<String>()

        // Detect strict, verifiable Personal Records against prior completed history
        for (ex in session.exercises) {
            val key = ex.exerciseName.trim().lowercase()
            if (key in prExerciseKeys) continue

            val currentWeighted = ex.sets.filter { it.isCompleted && it.actualWeight > 0.0 && it.actualReps > 0 }
            if (currentWeighted.isEmpty()) continue

            val priorWeighted = priorWeightedSetsByExercise[key].orEmpty()
            if (priorWeighted.isEmpty()) continue

            val priorMaxWeight = priorWeighted.maxOf { it.actualWeight }
            val bestCurrentByWeight = currentWeighted.maxWithOrNull(
                compareBy<SessionSetRecordItem> { it.actualWeight }.thenBy { it.actualReps }
            ) ?: continue

            when {
                bestCurrentByWeight.actualWeight > priorMaxWeight + WEIGHT_EPSILON -> {
                    val priorBestReps = priorWeighted
                        .filter { abs(it.actualWeight - priorMaxWeight) <= WEIGHT_EPSILON }
                        .maxOfOrNull { it.actualReps } ?: 0
                    personalRecords.add(
                        RecapPersonalRecord(
                            exerciseName = ex.exerciseName.trim(),
                            bestWeight = bestCurrentByWeight.actualWeight,
                            bestReps = bestCurrentByWeight.actualReps,
                            previousBestWeight = priorMaxWeight,
                            previousBestRepsAtWeight = priorBestReps,
                            kind = PersonalRecordKind.WEIGHT_PR
                        )
                    )
                    prExerciseKeys.add(key)
                }

                abs(bestCurrentByWeight.actualWeight - priorMaxWeight) <= WEIGHT_EPSILON -> {
                    val priorMaxRepsAtTop = priorWeighted
                        .filter { abs(it.actualWeight - priorMaxWeight) <= WEIGHT_EPSILON }
                        .maxOfOrNull { it.actualReps } ?: 0
                    if (priorMaxRepsAtTop > 0 && bestCurrentByWeight.actualReps > priorMaxRepsAtTop) {
                        personalRecords.add(
                            RecapPersonalRecord(
                                exerciseName = ex.exerciseName.trim(),
                                bestWeight = bestCurrentByWeight.actualWeight,
                                bestReps = bestCurrentByWeight.actualReps,
                                previousBestWeight = priorMaxWeight,
                                previousBestRepsAtWeight = priorMaxRepsAtTop,
                                kind = PersonalRecordKind.REP_PR
                            )
                        )
                        prExerciseKeys.add(key)
                    }
                }
            }
        }

        val completedSetsAll = session.exercises.flatMap { ex -> ex.sets.filter { it.isCompleted } }
        val weightedCompletedSets = completedSetsAll.filter { it.actualWeight > 0.0 && it.actualReps > 0 }
        val totalVolume = if (weightedCompletedSets.isNotEmpty()) {
            weightedCompletedSets.sumOf { it.actualWeight * it.actualReps }
        } else {
            null
        }

        val completedExercisesCount = session.exercises.count { ex ->
            ex.isCompleted || ex.sets.any { it.isCompleted }
        }
        val totalSetsCount = session.exercises.sumOf { it.sets.size }
        val completedSetsCount = completedSetsAll.size

        // Exercise highlights exclude machine settings and keep order of completed execution
        val highlights = session.exercises.mapNotNull { ex ->
            val exCompletedSets = ex.sets.filter { it.isCompleted }
            if (exCompletedSets.isEmpty()) return@mapNotNull null

            val weighted = exCompletedSets.filter { it.actualWeight > 0.0 && it.actualReps > 0 }
            val topSet = weighted.maxWithOrNull(
                compareBy<SessionSetRecordItem> { it.actualWeight }.thenBy { it.actualReps }
            ) ?: exCompletedSets.maxByOrNull { it.actualReps }
            val vol = weighted.sumOf { it.actualWeight * it.actualReps }

            RecapExerciseHighlight(
                exerciseName = ex.exerciseName.trim(),
                completedSetsCount = exCompletedSets.size,
                topWeight = topSet?.actualWeight?.takeIf { it > 0.0 },
                topReps = topSet?.actualReps ?: 0,
                isDropset = ex.isDropset,
                volumeContribution = vol,
                isPr = ex.exerciseName.trim().lowercase() in prExerciseKeys
            )
        }

        val headline = when {
            personalRecords.size == 1 -> "New Personal Record"
            personalRecords.size > 1 -> "${personalRecords.size} Personal Records"
            totalSetsCount > 0 && completedSetsCount == totalSetsCount ->
                "All $totalSetsCount Sets Completed"
            completedSetsCount > 0 && completedExercisesCount > 1 ->
                "$completedSetsCount Sets Across $completedExercisesCount Exercises"
            completedSetsCount > 0 ->
                "$completedSetsCount ${if (completedSetsCount == 1) "Set" else "Sets"} Completed"
            completedExercisesCount > 0 ->
                "$completedExercisesCount ${if (completedExercisesCount == 1) "Exercise" else "Exercises"} Completed"
            else -> "Workout Completed"
        }

        return WorkoutRecapData(
            sessionId = session.id,
            programName = session.programName,
            completedDate = completedDate,
            durationSeconds = durationSeconds,
            completedExercises = completedExercisesCount,
            totalExercises = session.exercises.size,
            completedSets = completedSetsCount,
            totalSets = totalSetsCount,
            totalVolume = totalVolume,
            personalRecords = personalRecords,
            exerciseHighlights = highlights,
            achievementHeadline = headline
        )
    }
}
