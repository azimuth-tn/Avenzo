package com.example.domain

sealed interface PlannedCardBlueprint {
    val cardOrder: Int

    data class ExerciseSetBlueprint(
        override val cardOrder: Int,
        val programExerciseId: Long,
        val setIndex: Int,
        val plannedWeight: Double,
        val plannedReps: Int
    ) : PlannedCardBlueprint

    data class RestBlueprint(
        override val cardOrder: Int,
        val durationSeconds: Int,
        val nextLabel: String
    ) : PlannedCardBlueprint
}

data class SupersetExecutionStep(
    val stepNumber: Int,
    val exerciseName: String,
    val setLabel: String,
    val plannedWeight: Double,
    val plannedReps: Int
)

data class SupersetExecutionRound(
    val roundNumber: Int,
    val steps: List<SupersetExecutionStep>
)

data class AutoRestSlotSpec(
    val targetExerciseId: Long?,
    val targetSupersetGroupId: String?,
    val afterSetIndex: Int,
    val durationSeconds: Int
)

object WorkoutSequenceBuilder {

    /**
     * Pure deterministic specification of which automatic between-set or between-round
     * rest items must exist for an ordered list of exercises:
     * - Standard standalone exercise with autoRestBetweenSets enabled and N sets -> N-1 rests after Set 0..N-2 (never after final set).
     * - Dropset exercise -> 0 auto-rests between stages (dropset stages always run back-to-back).
     * - Contiguous superset group (2+ exercises sharing supersetGroupId) -> if any non-dropset member enables autoRestBetweenSets,
     *   0..(maxRounds-2) round rests placed after each complete round (never mid-round, never after final round).
     */
    fun computeAutoRestSlotSpecs(exercisesSorted: List<ProgramExerciseItem>): List<AutoRestSlotSpec> {
        if (exercisesSorted.isEmpty()) return emptyList()
        val specs = mutableListOf<AutoRestSlotSpec>()
        var i = 0
        while (i < exercisesSorted.size) {
            val current = exercisesSorted[i]
            val gid = current.supersetGroupId
            if (gid != null) {
                val group = mutableListOf(current)
                var j = i + 1
                while (j < exercisesSorted.size && exercisesSorted[j].supersetGroupId == gid) {
                    group.add(exercisesSorted[j])
                    j++
                }
                if (group.size >= 2) {
                    val autoMember = group.firstOrNull { !it.isDropset && it.autoRestBetweenSets }
                    val maxRounds = group.maxOfOrNull { member ->
                        if (member.isDropset) 1 else member.resolvedSets().size.coerceAtLeast(member.plannedSets)
                    }?.coerceAtLeast(1) ?: 1
                    if (autoMember != null && maxRounds >= 2) {
                        val dur = autoMember.autoRestDurationSeconds.coerceIn(5, 900)
                        for (roundIdx in 0 until (maxRounds - 1)) {
                            specs.add(
                                AutoRestSlotSpec(
                                    targetExerciseId = null,
                                    targetSupersetGroupId = gid,
                                    afterSetIndex = roundIdx,
                                    durationSeconds = dur
                                )
                            )
                        }
                    }
                    i = j
                    continue
                }
            }

            if (!current.isDropset && current.autoRestBetweenSets && current.id > 0L) {
                val setCount = current.resolvedSets().size.coerceAtLeast(current.plannedSets)
                if (setCount >= 2) {
                    val dur = current.autoRestDurationSeconds.coerceIn(5, 900)
                    for (setIdx in 0 until (setCount - 1)) {
                        specs.add(
                            AutoRestSlotSpec(
                                targetExerciseId = current.id,
                                targetSupersetGroupId = null,
                                afterSetIndex = setIdx,
                                durationSeconds = dur
                            )
                        )
                    }
                }
            }
            i++
        }
        return specs
    }

    /**
     * Converts a program's ordered sequence of exercises and separate rest items into
     * the flat list of swipeable cards used by Workout Zone:
     * - Standalone exercise: individual Set cards; inline RestItems targeting
     *   (exercise.id, setIndex) are inserted immediately after that specific set;
     *   if an immediately following top-level RestItem has repeatBetweenSets == true,
     *   it inserts a RestCard after each set without an explicit inline rest.
     * - Superset group (2+ consecutive exercises sharing supersetGroupId): interleaves rounds
     *   across exercises with NO rest between exercises in the group; any configured trailing
     *   RestItem appears after the superset finishes.
     * - Dropset exercise: Set 1 + Dropset stages 2..N play consecutively with NO rest between stages.
     * - Top-level standalone RestItem: generates a RestCard at its exact sequence position.
     */
    fun buildSessionBlueprint(sequence: List<ProgramSequenceItem>): List<PlannedCardBlueprint> {
        val inlineRestsByExAndSet = sequence
            .filterIsInstance<ProgramSequenceItem.RestItem>()
            .map { it.rest }
            .filter { it.isInlineBetweenSets && it.durationSeconds > 0 }
            .groupBy { it.targetExerciseId!! to it.afterSetIndex!! }

        val supersetRoundRestsByGroupAndRound = sequence
            .filterIsInstance<ProgramSequenceItem.RestItem>()
            .map { it.rest }
            .filter { it.isSupersetRoundRest && it.durationSeconds > 0 }
            .groupBy { it.targetSupersetGroupId!! to it.afterSetIndex!! }

        val topLevel = sequence
            .filterNot { it is ProgramSequenceItem.RestItem && it.rest.isTargetedInlineRest }
            .sortedWith(
                compareBy<ProgramSequenceItem> { it.sortOrder }.thenBy {
                    when (it) {
                        is ProgramSequenceItem.ExerciseItem -> 0
                        is ProgramSequenceItem.RestItem -> 1
                    }
                }
            )

        val result = mutableListOf<PlannedCardBlueprint>()
        var nextCardOrder = 0
        var i = 0

        fun findNextExerciseName(fromIndex: Int): String {
            for (j in fromIndex until topLevel.size) {
                val item = topLevel[j]
                if (item is ProgramSequenceItem.ExerciseItem) {
                    return item.exercise.exerciseName
                }
            }
            return ""
        }

        while (i < topLevel.size) {
            when (val current = topLevel[i]) {
                is ProgramSequenceItem.RestItem -> {
                    val rest = current.rest
                    if (rest.durationSeconds > 0) {
                        result.add(
                            PlannedCardBlueprint.RestBlueprint(
                                cardOrder = nextCardOrder++,
                                durationSeconds = rest.durationSeconds,
                                nextLabel = findNextExerciseName(i + 1)
                            )
                        )
                    }
                    i++
                }

                is ProgramSequenceItem.ExerciseItem -> {
                    val ex = current.exercise
                    val gid = ex.supersetGroupId

                    // Detect contiguous superset group of 2+ exercises
                    if (gid != null) {
                        val group = mutableListOf(ex)
                        var j = i + 1
                        while (j < topLevel.size) {
                            val nextItem = topLevel[j]
                            if (nextItem is ProgramSequenceItem.ExerciseItem &&
                                nextItem.exercise.supersetGroupId == gid
                            ) {
                                group.add(nextItem.exercise)
                                j++
                            } else {
                                break
                            }
                        }

                        if (group.size >= 2) {
                            val trailingRestItem = topLevel.getOrNull(j) as? ProgramSequenceItem.RestItem
                            val repeatBetweenRounds = trailingRestItem?.rest?.repeatBetweenSets == true &&
                                trailingRestItem.rest.durationSeconds > 0
                            val resolvedByEx = group.map { it to it.resolvedSets() }
                            val maxRounds = resolvedByEx.maxOfOrNull { (member, sets) ->
                                if (member.isDropset) 1 else sets.size
                            }?.coerceAtLeast(1) ?: 1

                            for (roundIdx in 0 until maxRounds) {
                                for ((member, sets) in resolvedByEx) {
                                    if (member.isDropset) {
                                        if (roundIdx == 0) {
                                            sets.forEachIndexed { sIdx, set ->
                                                result.add(
                                                    PlannedCardBlueprint.ExerciseSetBlueprint(
                                                        cardOrder = nextCardOrder++,
                                                        programExerciseId = member.id,
                                                        setIndex = sIdx,
                                                        plannedWeight = set.plannedWeight,
                                                        plannedReps = set.plannedReps
                                                    )
                                                )
                                            }
                                        }
                                    } else if (roundIdx < sets.size) {
                                        val set = sets[roundIdx]
                                        result.add(
                                            PlannedCardBlueprint.ExerciseSetBlueprint(
                                                cardOrder = nextCardOrder++,
                                                programExerciseId = member.id,
                                                setIndex = roundIdx,
                                                plannedWeight = set.plannedWeight,
                                                plannedReps = set.plannedReps
                                            )
                                        )
                                    }
                                }

                                // Auto / round rest fires after the complete superset round (never mid-round, never after final round)
                                if (roundIdx < maxRounds - 1) {
                                    val roundRests = supersetRoundRestsByGroupAndRound[gid to roundIdx]
                                        .orEmpty()
                                        .sortedBy { it.sortOrder }
                                    if (roundRests.isNotEmpty()) {
                                        val nextMember = resolvedByEx.firstOrNull { (m, sets) ->
                                            !m.isDropset && (roundIdx + 1) < sets.size
                                        }?.first
                                        val nextRoundLabel = if (nextMember != null) {
                                            "${nextMember.exerciseName} · ${nextMember.setOrStageLabel(roundIdx + 1)}"
                                        } else {
                                            findNextExerciseName(j)
                                        }
                                        roundRests.forEach { roundRest ->
                                            result.add(
                                                PlannedCardBlueprint.RestBlueprint(
                                                    cardOrder = nextCardOrder++,
                                                    durationSeconds = roundRest.durationSeconds,
                                                    nextLabel = nextRoundLabel
                                                )
                                            )
                                        }
                                    }
                                }

                                if (repeatBetweenRounds && trailingRestItem != null && roundIdx == maxRounds - 1) {
                                    // Trailing rest item fires only after the entire superset completes
                                    result.add(
                                        PlannedCardBlueprint.RestBlueprint(
                                            cardOrder = nextCardOrder++,
                                            durationSeconds = trailingRestItem.rest.durationSeconds,
                                            nextLabel = findNextExerciseName(j + 1)
                                        )
                                    )
                                }
                            }
                            i = if (repeatBetweenRounds) j + 1 else j
                            continue
                        }
                    }

                    // Standalone exercise (standard or dropset)
                    val sets = ex.resolvedSets()
                    val trailingRestItem = topLevel.getOrNull(i + 1) as? ProgramSequenceItem.RestItem
                    val repeatBetweenSets = !ex.isDropset &&
                        trailingRestItem != null &&
                        trailingRestItem.rest.repeatBetweenSets &&
                        trailingRestItem.rest.durationSeconds > 0

                    sets.forEachIndexed { sIdx, set ->
                        result.add(
                            PlannedCardBlueprint.ExerciseSetBlueprint(
                                cardOrder = nextCardOrder++,
                                programExerciseId = ex.id,
                                setIndex = sIdx,
                                plannedWeight = set.plannedWeight,
                                plannedReps = set.plannedReps
                            )
                        )

                        val explicitInlineRests = if (!ex.isDropset) {
                            inlineRestsByExAndSet[ex.id to sIdx].orEmpty().sortedBy { it.sortOrder }
                        } else {
                            emptyList()
                        }

                        if (explicitInlineRests.isNotEmpty()) {
                            explicitInlineRests.forEach { inlineRest ->
                                val nextName = if (sIdx < sets.lastIndex) {
                                    "${ex.exerciseName} · ${ex.setOrStageLabel(sIdx + 1)}"
                                } else {
                                    findNextExerciseName(i + 1)
                                }
                                result.add(
                                    PlannedCardBlueprint.RestBlueprint(
                                        cardOrder = nextCardOrder++,
                                        durationSeconds = inlineRest.durationSeconds,
                                        nextLabel = nextName
                                    )
                                )
                            }
                        } else if (repeatBetweenSets && trailingRestItem != null) {
                            val nextName = if (sIdx < sets.lastIndex) {
                                "${ex.exerciseName} · ${ex.setOrStageLabel(sIdx + 1)}"
                            } else {
                                findNextExerciseName(i + 2)
                            }
                            result.add(
                                PlannedCardBlueprint.RestBlueprint(
                                    cardOrder = nextCardOrder++,
                                    durationSeconds = trailingRestItem.rest.durationSeconds,
                                    nextLabel = nextName
                                )
                            )
                        }
                    }
                    i = if (repeatBetweenSets) i + 2 else i + 1
                }
            }
        }
        return result
    }

    /**
     * Produces the round-by-round alternating execution preview shown inside fused
     * Superset blocks in the Program Editor.
     */
    fun buildSupersetExecutionRounds(exercises: List<ProgramExerciseItem>): List<SupersetExecutionRound> {
        if (exercises.isEmpty()) return emptyList()
        val resolved = exercises.map { it to it.resolvedSets() }
        val maxRounds = resolved.maxOfOrNull { (ex, sets) ->
            if (ex.isDropset) 1 else sets.size
        }?.coerceAtLeast(1) ?: 1

        var stepNum = 1
        return (0 until maxRounds).map { roundIdx ->
            val steps = mutableListOf<SupersetExecutionStep>()
            for ((ex, sets) in resolved) {
                if (ex.isDropset) {
                    if (roundIdx == 0) {
                        sets.forEachIndexed { sIdx, s ->
                            steps.add(
                                SupersetExecutionStep(
                                    stepNumber = stepNum++,
                                    exerciseName = ex.exerciseName,
                                    setLabel = ex.setOrStageLabel(sIdx),
                                    plannedWeight = s.plannedWeight,
                                    plannedReps = s.plannedReps
                                )
                            )
                        }
                    }
                } else if (roundIdx < sets.size) {
                    val s = sets[roundIdx]
                    steps.add(
                        SupersetExecutionStep(
                            stepNumber = stepNum++,
                            exerciseName = ex.exerciseName,
                            setLabel = ex.setOrStageLabel(roundIdx),
                            plannedWeight = s.plannedWeight,
                            plannedReps = s.plannedReps
                        )
                    )
                }
            }
            SupersetExecutionRound(roundNumber = roundIdx + 1, steps = steps)
        }.filter { it.steps.isNotEmpty() }
    }
}
