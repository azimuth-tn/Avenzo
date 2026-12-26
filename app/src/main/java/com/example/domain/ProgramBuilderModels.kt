package com.example.domain

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class BuildWorkoutStage {
    TRAINING,
    DECK_FLIP,
    REVIEW,
    COMPLETED;

    companion object {
        fun fromString(value: String?): BuildWorkoutStage =
            entries.firstOrNull { it.name == value } ?: TRAINING
    }
}

data class BuilderSetEntry(
    val sessionSetId: Long,
    val setIndex: Int,
    val plannedWeight: Double,
    val plannedReps: Int,
    val actualWeight: Double,
    val actualReps: Int,
    val isCompleted: Boolean,
    val restAfterSeconds: Int? = null,
    val restsAfterSeconds: List<Int> = emptyList()
) {
    fun resolvedRestsAfter(): List<Int> = when {
        restsAfterSeconds.isNotEmpty() -> restsAfterSeconds.map { it.coerceIn(5, 900) }
        restAfterSeconds != null && restAfterSeconds > 0 -> listOf(restAfterSeconds.coerceIn(5, 900))
        else -> emptyList()
    }

    fun targetWeight(useActualAsPlan: Boolean): Double =
        if (useActualAsPlan) actualWeight else plannedWeight

    fun targetReps(useActualAsPlan: Boolean): Int =
        if (useActualAsPlan) actualReps else plannedReps
}

sealed interface ProgramBuilderSequenceEntry {
    val entryId: String
    val gatheredOrder: Int

    data class ExerciseEntry(
        override val entryId: String,
        override val gatheredOrder: Int,
        val sourceSessionExerciseId: Long,
        val exerciseName: String,
        val muscleGroup: String? = null,
        val isDropset: Boolean = false,
        val supersetGroupId: String? = null,
        val machineSettings: List<MachineSetting> = emptyList(),
        val defaultRestSeconds: Int = 90,
        val sets: List<BuilderSetEntry> = emptyList()
    ) : ProgramBuilderSequenceEntry {
        val completedSetsCount: Int get() = sets.count { it.isCompleted }
    }

    data class StandaloneRestEntry(
        override val entryId: String,
        override val gatheredOrder: Int,
        val durationSeconds: Int,
        val label: String = "Rest"
    ) : ProgramBuilderSequenceEntry
}

data class ProgramBuilderDraft(
    val sessionId: Long,
    val programName: String,
    val useActualAsPlan: Boolean = false,
    val isBuilderActive: Boolean = false,
    val buildStage: BuildWorkoutStage = BuildWorkoutStage.TRAINING,
    val sourceProgramId: Long? = null,
    val sourceProgramIsTemplate: Boolean = false,
    val entries: List<ProgramBuilderSequenceEntry> = emptyList(),
    val muscleGroupsBySessionExId: Map<Long, String> = emptyMap(),
    val autoRestIdsBySessionExId: Map<Long, Set<Long>> = emptyMap(),
    val savedTemplateId: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val exerciseEntries: List<ProgramBuilderSequenceEntry.ExerciseEntry>
        get() = entries.filterIsInstance<ProgramBuilderSequenceEntry.ExerciseEntry>()

    val restEntries: List<ProgramBuilderSequenceEntry.StandaloneRestEntry>
        get() = entries.filterIsInstance<ProgramBuilderSequenceEntry.StandaloneRestEntry>()

    val gatheredExerciseCount: Int
        get() = exerciseEntries.size

    val totalGatheredSets: Int
        get() = exerciseEntries.sumOf { it.sets.size }

    val totalRestCount: Int
        get() = restEntries.size + exerciseEntries.sumOf { ex ->
            ex.sets.sumOf { it.resolvedRestsAfter().size }
        }

    val canSave: Boolean
        get() = programName.trim().isNotEmpty() && exerciseEntries.isNotEmpty()
}

object ProgramBuilderEngine {

    const val INSERT_AT_START_ID = "__START__"

    private fun normalizeOrder(entries: List<ProgramBuilderSequenceEntry>): List<ProgramBuilderSequenceEntry> {
        return entries.mapIndexed { idx, entry ->
            when (entry) {
                is ProgramBuilderSequenceEntry.ExerciseEntry -> entry.copy(
                    gatheredOrder = idx,
                    sets = entry.sets.sortedBy { it.setIndex }.mapIndexed { sIdx, s ->
                        val rests = s.resolvedRestsAfter()
                        s.copy(
                            setIndex = sIdx,
                            restAfterSeconds = rests.firstOrNull(),
                            restsAfterSeconds = rests
                        )
                    }
                )
                is ProgramBuilderSequenceEntry.StandaloneRestEntry -> entry.copy(
                    gatheredOrder = idx,
                    durationSeconds = entry.durationSeconds.coerceIn(5, 900)
                )
            }
        }
    }

    /**
     * Assembles the complete chronological forward-order program sequence directly from a
     * live Build-While-Working-Out [WorkoutSessionDetail]:
     * - Preserves strict forward chronological order starting with Exercise A (never reversed).
     * - Attaches rest cards situated between sets of the same standard exercise onto the preceding set
     *   (e.g., Exercise A -> Set 1 -> Set 2 -> Rest -> Set 3).
     * - Preserves rest cards between exercises (or at the start/end) as independent [StandaloneRestEntry] items.
     * - Preserves plannedWeight/plannedReps separately from actualWeight/actualReps.
     */
    fun assembleChronologicalDraftFromSession(
        session: WorkoutSessionDetail,
        existingDraft: ProgramBuilderDraft? = null,
        muscleGroupLookup: Map<String, String> = emptyMap(),
        targetStage: BuildWorkoutStage = existingDraft?.buildStage ?: BuildWorkoutStage.TRAINING,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val orderedCards = session.cards.sortedBy { it.cardOrder }
        val exerciseById = session.exercises.associateBy { it.id }
        val recordedMuscleByEx = existingDraft?.muscleGroupsBySessionExId.orEmpty()

        // First appearance index in orderedCards determines chronological Exercise A -> B -> C order
        val firstCardPosByExId = mutableMapOf<Long, Int>()
        val lastCardPosByExId = mutableMapOf<Long, Int>()
        val setsByExId = mutableMapOf<Long, MutableList<Pair<Int, SessionSetRecordItem>>>()

        orderedCards.forEachIndexed { pos, card ->
            if (card is WorkoutCard.ExerciseSetCard) {
                val exId = card.sessionExercise.id
                if (!firstCardPosByExId.containsKey(exId)) {
                    firstCardPosByExId[exId] = pos
                }
                lastCardPosByExId[exId] = pos
                setsByExId.getOrPut(exId) { mutableListOf() }.add(pos to card.setRecord)
            }
        }

        // Also include any SessionExerciseDetail that somehow had no cards (ordered by sortOrder)
        val orderedExercises = session.exercises.sortedWith(
            compareBy<SessionExerciseDetail> { firstCardPosByExId[it.id] ?: (100_000 + it.sortOrder) }
                .thenBy { it.sortOrder }
        )

        // Classify RestCards:
        // If a RestCard sits strictly between two consecutive sets of the SAME non-dropset, non-superset exercise,
        // bind it as an inline between-set rest after the earlier set; otherwise emit it as a standalone rest
        // in strict forward chronological order!
        val inlineRestsBySetId = mutableMapOf<Long, MutableList<Int>>()
        val standaloneRestsWithPos = mutableListOf<Pair<Int, ProgramBuilderSequenceEntry.StandaloneRestEntry>>()

        orderedCards.forEachIndexed { pos, card ->
            if (card is WorkoutCard.RestCard) {
                val prevSetCard = orderedCards.take(pos).lastOrNull { it is WorkoutCard.ExerciseSetCard }
                    as? WorkoutCard.ExerciseSetCard
                val nextSetCard = orderedCards.drop(pos + 1).firstOrNull { it is WorkoutCard.ExerciseSetCard }
                    as? WorkoutCard.ExerciseSetCard

                val sameStandaloneExercise = prevSetCard != null &&
                    nextSetCard != null &&
                    prevSetCard.sessionExercise.id == nextSetCard.sessionExercise.id &&
                    !prevSetCard.sessionExercise.isDropset &&
                    prevSetCard.sessionExercise.supersetGroupId == null

                if (sameStandaloneExercise && prevSetCard != null) {
                    inlineRestsBySetId.getOrPut(prevSetCard.setRecord.id) { mutableListOf() }
                        .add(card.restItem.durationSeconds.coerceIn(5, 900))
                } else {
                    val label = nextSetCard?.let { "Rest before ${it.sessionExercise.exerciseName}" }
                        ?: card.restItem.nextLabel.takeIf { it.isNotBlank() }?.let { "Rest before $it" }
                        ?: "Rest"
                    standaloneRestsWithPos.add(
                        pos to ProgramBuilderSequenceEntry.StandaloneRestEntry(
                            entryId = "rest_card_${card.restItem.id}",
                            gatheredOrder = pos,
                            durationSeconds = card.restItem.durationSeconds.coerceIn(5, 900),
                            label = label
                        )
                    )
                }
            }
        }

        // Merge exercises and standalone rests in chronological forward order
        val tagged = mutableListOf<Pair<Int, ProgramBuilderSequenceEntry>>()
        orderedExercises.forEachIndexed { exIdx, ex ->
            val anchorPos = firstCardPosByExId[ex.id] ?: (100_000 + exIdx)
            val resolvedSets = ex.sets.sortedBy { it.setIndex }.map { s ->
                val restsAfter = inlineRestsBySetId[s.id].orEmpty()
                BuilderSetEntry(
                    sessionSetId = s.id,
                    setIndex = s.setIndex,
                    plannedWeight = s.plannedWeight,
                    plannedReps = s.plannedReps,
                    actualWeight = s.actualWeight,
                    actualReps = s.actualReps,
                    isCompleted = s.isCompleted,
                    restAfterSeconds = restsAfter.firstOrNull(),
                    restsAfterSeconds = restsAfter
                )
            }
            val mg = recordedMuscleByEx[ex.id] ?: muscleGroupLookup[ex.exerciseName.lowercase()]
            tagged.add(
                anchorPos to ProgramBuilderSequenceEntry.ExerciseEntry(
                    entryId = "ex_${ex.id}",
                    gatheredOrder = anchorPos,
                    sourceSessionExerciseId = ex.id,
                    exerciseName = ex.exerciseName,
                    muscleGroup = mg,
                    isDropset = ex.isDropset,
                    supersetGroupId = ex.supersetGroupId,
                    machineSettings = ex.machineSettings,
                    defaultRestSeconds = ex.restSeconds.coerceIn(15, 900),
                    sets = resolvedSets
                )
            )
        }
        standaloneRestsWithPos.forEach { (pos, restEntry) ->
            tagged.add(pos to restEntry)
        }

        val sortedEntries = tagged.sortedBy { it.first }.map { it.second }
        val cleanName = (existingDraft?.programName?.takeIf { it.isNotBlank() } ?: session.programName).trim()
            .ifEmpty { "Custom Program" }

        return ProgramBuilderDraft(
            sessionId = session.id,
            programName = cleanName,
            useActualAsPlan = existingDraft?.useActualAsPlan ?: false,
            isBuilderActive = targetStage != BuildWorkoutStage.COMPLETED,
            buildStage = targetStage,
            sourceProgramId = existingDraft?.sourceProgramId ?: session.sourceProgramId,
            sourceProgramIsTemplate = existingDraft?.sourceProgramIsTemplate ?: false,
            entries = normalizeOrder(sortedEntries),
            muscleGroupsBySessionExId = recordedMuscleByEx,
            savedTemplateId = existingDraft?.savedTemplateId,
            createdAtMillis = existingDraft?.createdAtMillis ?: nowMillis,
            updatedAtMillis = nowMillis
        )
    }

    // ---- Legacy/Compatibility Card-Gathering Helpers (still unit-safe) ----

    fun initializeDraft(
        session: WorkoutSessionDetail,
        programName: String,
        existingDraft: ProgramBuilderDraft? = null,
        muscleGroupLookup: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val cleanName = programName.trim().ifEmpty { "${session.programName} Custom" }
        if (existingDraft != null && existingDraft.sessionId == session.id) {
            return existingDraft.copy(
                programName = cleanName,
                isBuilderActive = true,
                updatedAtMillis = nowMillis
            )
        }
        return assembleChronologicalDraftFromSession(
            session = session,
            existingDraft = ProgramBuilderDraft(
                sessionId = session.id,
                programName = cleanName,
                isBuilderActive = true,
                buildStage = BuildWorkoutStage.TRAINING,
                createdAtMillis = nowMillis,
                updatedAtMillis = nowMillis
            ),
            muscleGroupLookup = muscleGroupLookup,
            targetStage = BuildWorkoutStage.TRAINING,
            nowMillis = nowMillis
        )
    }

    // ---- Review & Editing Operations ----

    fun addPlannedExerciseToDraft(
        draft: ProgramBuilderDraft,
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean = false,
        autoRestDurationSeconds: Int = 90,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val list = draft.entries.toMutableList()
        val builderSets = if (isDropset && dropsetStages.isNotEmpty()) {
            dropsetStages.sortedBy { it.stageIndex }.mapIndexed { idx, st ->
                BuilderSetEntry(
                    sessionSetId = -System.nanoTime() - idx,
                    setIndex = idx,
                    plannedWeight = st.plannedWeight.coerceAtLeast(0.0),
                    plannedReps = st.plannedReps.coerceIn(1, 200),
                    actualWeight = st.plannedWeight.coerceAtLeast(0.0),
                    actualReps = st.plannedReps.coerceIn(1, 200),
                    isCompleted = false
                )
            }
        } else {
            sets.sortedBy { it.setIndex }.mapIndexed { idx, s ->
                val inlineRest = if (!isDropset && autoRestBetweenSets && idx < sets.lastIndex) {
                    listOf(autoRestDurationSeconds.coerceIn(5, 900))
                } else emptyList()
                BuilderSetEntry(
                    sessionSetId = -System.nanoTime() - idx,
                    setIndex = idx,
                    plannedWeight = s.plannedWeight.coerceAtLeast(0.0),
                    plannedReps = s.plannedReps.coerceIn(1, 200),
                    actualWeight = s.plannedWeight.coerceAtLeast(0.0),
                    actualReps = s.plannedReps.coerceIn(1, 200),
                    isCompleted = false,
                    restAfterSeconds = inlineRest.firstOrNull(),
                    restsAfterSeconds = inlineRest
                )
            }
        }

        val entry = ProgramBuilderSequenceEntry.ExerciseEntry(
            entryId = "rev_ex_${UUID.randomUUID()}",
            gatheredOrder = list.size,
            sourceSessionExerciseId = -((list.size + 1).toLong() * 1000L + (nowMillis % 1000L)),
            exerciseName = exerciseName.trim(),
            muscleGroup = muscleGroup,
            isDropset = isDropset,
            supersetGroupId = null,
            machineSettings = machineSettings,
            defaultRestSeconds = autoRestDurationSeconds.coerceIn(5, 900),
            sets = builderSets
        )
        list.add(entry)
        return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
    }

    fun updateExerciseInDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry && entry.entryId == entryId) {
                val oldSetsByIndex = entry.sets.associateBy { it.setIndex }
                val sourceList = if (isDropset && dropsetStages.isNotEmpty()) {
                    dropsetStages.sortedBy { it.stageIndex }.mapIndexed { idx, st ->
                        ProgramSetItem(id = st.id, setIndex = idx, plannedWeight = st.plannedWeight, plannedReps = st.plannedReps)
                    }
                } else {
                    sets.sortedBy { it.setIndex }
                }

                val newBuilderSets = sourceList.mapIndexed { idx, s ->
                    val prev = oldSetsByIndex[idx]
                    val preservedRests = when {
                        isDropset || entry.supersetGroupId != null || idx >= sourceList.lastIndex -> emptyList()
                        autoRestModified -> if (autoRestBetweenSets) listOf(autoRestDurationSeconds.coerceIn(5, 900)) else emptyList()
                        else -> prev?.resolvedRestsAfter().orEmpty()
                    }
                    BuilderSetEntry(
                        sessionSetId = prev?.sessionSetId ?: (-System.nanoTime() - idx),
                        setIndex = idx,
                        plannedWeight = s.plannedWeight.coerceAtLeast(0.0),
                        plannedReps = s.plannedReps.coerceIn(1, 200),
                        actualWeight = prev?.actualWeight ?: s.plannedWeight.coerceAtLeast(0.0),
                        actualReps = prev?.actualReps ?: s.plannedReps.coerceIn(1, 200),
                        isCompleted = prev?.isCompleted ?: false,
                        restAfterSeconds = preservedRests.firstOrNull(),
                        restsAfterSeconds = preservedRests
                    )
                }

                entry.copy(
                    exerciseName = exerciseName.trim(),
                    muscleGroup = muscleGroup ?: entry.muscleGroup,
                    isDropset = isDropset,
                    machineSettings = machineSettings,
                    defaultRestSeconds = autoRestDurationSeconds.coerceIn(5, 900),
                    sets = newBuilderSets
                )
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun removeExerciseFromDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val filtered = draft.entries.filterNot { it.entryId == entryId }.toMutableList()
        // Dissolve single-member superset groups left behind
        val groupCounts = filtered.filterIsInstance<ProgramBuilderSequenceEntry.ExerciseEntry>()
            .mapNotNull { it.supersetGroupId }
            .groupingBy { it }
            .eachCount()
        val cleaned = filtered.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry &&
                entry.supersetGroupId != null &&
                (groupCounts[entry.supersetGroupId] ?: 0) < 2
            ) {
                entry.copy(supersetGroupId = null)
            } else entry
        }
        return draft.copy(entries = normalizeOrder(cleaned), updatedAtMillis = nowMillis)
    }

    fun moveExerciseInDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        delta: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        if (delta == 0) return draft
        val list = draft.entries.toMutableList()
        val index = list.indexOfFirst { it.entryId == entryId }
        if (index < 0 || list[index] !is ProgramBuilderSequenceEntry.ExerciseEntry) return draft
        val targetEx = list[index] as ProgramBuilderSequenceEntry.ExerciseEntry

        // If inside a superset, move the whole contiguous superset block (or swap within if needed)
        val gid = targetEx.supersetGroupId
        if (gid != null) {
            val blockIndices = list.indices.filter { idx ->
                val item = list[idx]
                item is ProgramBuilderSequenceEntry.ExerciseEntry && item.supersetGroupId == gid
            }
            val blockStart = blockIndices.first()
            val blockEnd = blockIndices.last()
            val blockItems = blockIndices.map { list[it] }
            if (delta < 0 && blockStart > 0) {
                val prevItem = list[blockStart - 1]
                // If previous item is also part of another superset, skip past that whole group
                val dest = if (prevItem is ProgramBuilderSequenceEntry.ExerciseEntry && prevItem.supersetGroupId != null) {
                    val prevGid = prevItem.supersetGroupId
                    list.indexOfFirst { it is ProgramBuilderSequenceEntry.ExerciseEntry && it.supersetGroupId == prevGid }
                        .coerceAtLeast(0)
                } else {
                    blockStart - 1
                }
                for (i in blockEnd downTo blockStart) list.removeAt(i)
                list.addAll(dest, blockItems)
                return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
            } else if (delta > 0 && blockEnd < list.lastIndex) {
                val nextItem = list[blockEnd + 1]
                val afterEnd = if (nextItem is ProgramBuilderSequenceEntry.ExerciseEntry && nextItem.supersetGroupId != null) {
                    val nextGid = nextItem.supersetGroupId
                    list.indexOfLast { it is ProgramBuilderSequenceEntry.ExerciseEntry && it.supersetGroupId == nextGid }
                } else {
                    blockEnd + 1
                }
                val shiftCount = afterEnd - blockEnd
                for (i in blockEnd downTo blockStart) list.removeAt(i)
                val dest = (blockStart + shiftCount).coerceIn(0, list.size)
                list.addAll(dest, blockItems)
                return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
            }
            return draft
        }

        val targetIndex = if (delta < 0) {
            val prev = list.getOrNull(index - 1)
            if (prev is ProgramBuilderSequenceEntry.ExerciseEntry && prev.supersetGroupId != null) {
                list.indexOfFirst { it is ProgramBuilderSequenceEntry.ExerciseEntry && it.supersetGroupId == prev.supersetGroupId }
                    .coerceAtLeast(0)
            } else {
                (index - 1).coerceAtLeast(0)
            }
        } else {
            val next = list.getOrNull(index + 1)
            if (next is ProgramBuilderSequenceEntry.ExerciseEntry && next.supersetGroupId != null) {
                list.indexOfLast { it is ProgramBuilderSequenceEntry.ExerciseEntry && it.supersetGroupId == next.supersetGroupId }
                    .coerceAtMost(list.lastIndex)
            } else {
                (index + 1).coerceAtMost(list.lastIndex)
            }
        }
        if (targetIndex == index) return draft
        val item = list.removeAt(index)
        list.add(targetIndex, item)
        return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
    }

    fun groupSupersetInDraft(
        draft: ProgramBuilderDraft,
        selectedEntryIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        if (selectedEntryIds.size < 2) return draft
        val list = draft.entries
        val firstIdx = list.indexOfFirst {
            it is ProgramBuilderSequenceEntry.ExerciseEntry && it.entryId in selectedEntryIds
        }
        if (firstIdx < 0) return draft
        val selected = list.filterIsInstance<ProgramBuilderSequenceEntry.ExerciseEntry>()
            .filter { it.entryId in selectedEntryIds }
        if (selected.size < 2) return draft

        val newGroupId = UUID.randomUUID().toString()
        val groupedSelected = selected.map { ex ->
            ex.copy(
                supersetGroupId = newGroupId,
                sets = ex.sets.map { s -> s.copy(restAfterSeconds = null, restsAfterSeconds = emptyList()) }
            )
        }
        val before = list.take(firstIdx).filterNot { it.entryId in selectedEntryIds }
        val after = list.drop(firstIdx).filterNot { it.entryId in selectedEntryIds }
        val combined = (before + groupedSelected + after).toMutableList()

        // Clean up any leftover single-exercise superset groups
        val counts = combined.filterIsInstance<ProgramBuilderSequenceEntry.ExerciseEntry>()
            .mapNotNull { it.supersetGroupId }.groupingBy { it }.eachCount()
        val finalEntries = combined.map { e ->
            if (e is ProgramBuilderSequenceEntry.ExerciseEntry && e.supersetGroupId != null && (counts[e.supersetGroupId] ?: 0) < 2) {
                e.copy(supersetGroupId = null)
            } else e
        }
        return draft.copy(entries = normalizeOrder(finalEntries), updatedAtMillis = nowMillis)
    }

    fun ungroupSupersetInDraft(
        draft: ProgramBuilderDraft,
        supersetGroupId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry && entry.supersetGroupId == supersetGroupId) {
                entry.copy(supersetGroupId = null)
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun addBetweenSetRestInDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        setIndex: Int,
        durationSeconds: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val dur = durationSeconds.coerceIn(5, 900)
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry && entry.entryId == entryId &&
                !entry.isDropset && entry.supersetGroupId == null
            ) {
                entry.copy(
                    sets = entry.sets.map { s ->
                        if (s.setIndex == setIndex && s.setIndex < entry.sets.lastIndex) {
                            val nextList = s.resolvedRestsAfter() + dur
                            s.copy(restAfterSeconds = nextList.firstOrNull(), restsAfterSeconds = nextList)
                        } else s
                    }
                )
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun updateBetweenSetRestInDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        setIndex: Int,
        restIndex: Int,
        durationSeconds: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val dur = durationSeconds.coerceIn(5, 900)
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry && entry.entryId == entryId &&
                !entry.isDropset && entry.supersetGroupId == null
            ) {
                entry.copy(
                    sets = entry.sets.map { s ->
                        if (s.setIndex == setIndex) {
                            val list = s.resolvedRestsAfter().toMutableList()
                            if (restIndex in list.indices) {
                                list[restIndex] = dur
                            }
                            s.copy(restAfterSeconds = list.firstOrNull(), restsAfterSeconds = list)
                        } else s
                    }
                )
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun removeBetweenSetRestInDraft(
        draft: ProgramBuilderDraft,
        entryId: String,
        setIndex: Int,
        restIndex: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry && entry.entryId == entryId) {
                entry.copy(
                    sets = entry.sets.map { s ->
                        if (s.setIndex == setIndex) {
                            val list = s.resolvedRestsAfter().toMutableList()
                            if (restIndex in list.indices) list.removeAt(restIndex)
                            s.copy(restAfterSeconds = list.firstOrNull(), restsAfterSeconds = list)
                        } else s
                    }
                )
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun updateSetActualValues(
        draft: ProgramBuilderDraft,
        sessionExerciseId: Long,
        sessionSetId: Long,
        actualWeight: Double,
        actualReps: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry &&
                entry.sourceSessionExerciseId == sessionExerciseId
            ) {
                entry.copy(
                    sets = entry.sets.map { s ->
                        if (s.sessionSetId == sessionSetId) {
                            s.copy(actualWeight = actualWeight, actualReps = actualReps)
                        } else s
                    }
                )
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun addStandaloneRest(
        draft: ProgramBuilderDraft,
        afterEntryId: String?,
        durationSeconds: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val list = draft.entries.toMutableList()
        val insertIndex = when {
            afterEntryId == INSERT_AT_START_ID -> 0
            afterEntryId == null -> list.size
            else -> {
                val idx = list.indexOfFirst { it.entryId == afterEntryId }
                if (idx >= 0) idx + 1 else list.size
            }
        }

        // Guard: do not insert standalone rest directly between two exercises sharing a superset group
        val prevEx = list.take(insertIndex).lastOrNull() as? ProgramBuilderSequenceEntry.ExerciseEntry
        val nextEx = list.drop(insertIndex).firstOrNull() as? ProgramBuilderSequenceEntry.ExerciseEntry
        if (prevEx != null && nextEx != null &&
            prevEx.supersetGroupId != null &&
            prevEx.supersetGroupId == nextEx.supersetGroupId
        ) {
            return draft
        }

        val label = if (nextEx != null) "Rest before ${nextEx.exerciseName}" else "Rest"
        val newRest = ProgramBuilderSequenceEntry.StandaloneRestEntry(
            entryId = "rest_${UUID.randomUUID()}",
            gatheredOrder = insertIndex,
            durationSeconds = durationSeconds.coerceIn(5, 900),
            label = label
        )
        list.add(insertIndex, newRest)
        return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
    }

    fun updateStandaloneRestDuration(
        draft: ProgramBuilderDraft,
        entryId: String,
        durationSeconds: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.StandaloneRestEntry && entry.entryId == entryId) {
                entry.copy(durationSeconds = durationSeconds.coerceIn(5, 900))
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun moveStandaloneRest(
        draft: ProgramBuilderDraft,
        entryId: String,
        delta: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        if (delta == 0) return draft
        val list = draft.entries.toMutableList()
        val index = list.indexOfFirst { it.entryId == entryId }
        if (index < 0 || list[index] !is ProgramBuilderSequenceEntry.StandaloneRestEntry) return draft
        val targetIndex = (index + delta).coerceIn(0, list.lastIndex)
        if (targetIndex == index) return draft

        val item = list.removeAt(index)
        list.add(targetIndex, item)

        // Guard against placing rest inside paired superset exercises
        val prevEx = list.getOrNull(targetIndex - 1) as? ProgramBuilderSequenceEntry.ExerciseEntry
        val nextEx = list.getOrNull(targetIndex + 1) as? ProgramBuilderSequenceEntry.ExerciseEntry
        if (prevEx != null && nextEx != null &&
            prevEx.supersetGroupId != null &&
            prevEx.supersetGroupId == nextEx.supersetGroupId
        ) {
            return draft
        }

        return draft.copy(entries = normalizeOrder(list), updatedAtMillis = nowMillis)
    }

    fun removeStandaloneRest(
        draft: ProgramBuilderDraft,
        entryId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val filtered = draft.entries.filterNot { it.entryId == entryId }
        return draft.copy(entries = normalizeOrder(filtered), updatedAtMillis = nowMillis)
    }

    fun updateBetweenSetRest(
        draft: ProgramBuilderDraft,
        sourceSessionExerciseId: Long,
        setIndex: Int,
        durationSeconds: Int?,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft {
        val updated = draft.entries.map { entry ->
            if (entry is ProgramBuilderSequenceEntry.ExerciseEntry &&
                entry.sourceSessionExerciseId == sourceSessionExerciseId
            ) {
                if (entry.isDropset || entry.supersetGroupId != null) {
                    entry
                } else {
                    entry.copy(
                        sets = entry.sets.map { s ->
                            if (s.setIndex == setIndex) {
                                val nextList = if (durationSeconds != null) {
                                    listOf(durationSeconds.coerceIn(5, 900))
                                } else emptyList()
                                s.copy(
                                    restAfterSeconds = nextList.firstOrNull(),
                                    restsAfterSeconds = nextList
                                )
                            } else s
                        }
                    )
                }
            } else entry
        }
        return draft.copy(entries = normalizeOrder(updated), updatedAtMillis = nowMillis)
    }

    fun toggleUseActualAsPlan(
        draft: ProgramBuilderDraft,
        enabled: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft = draft.copy(useActualAsPlan = enabled, updatedAtMillis = nowMillis)

    fun renameDraft(
        draft: ProgramBuilderDraft,
        name: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ProgramBuilderDraft = draft.copy(programName = name, updatedAtMillis = nowMillis)

    fun canPlaceStandaloneRestAfter(
        draft: ProgramBuilderDraft,
        afterEntryId: String?
    ): Boolean {
        if (afterEntryId == null) return draft.entries.isNotEmpty()
        if (afterEntryId == INSERT_AT_START_ID) return true
        val idx = draft.entries.indexOfFirst { it.entryId == afterEntryId }
        if (idx < 0) return false
        val current = draft.entries[idx]
        if (current is ProgramBuilderSequenceEntry.StandaloneRestEntry) return true
        val prevEx = current as? ProgramBuilderSequenceEntry.ExerciseEntry ?: return false
        val next = draft.entries.getOrNull(idx + 1)
        if (next is ProgramBuilderSequenceEntry.ExerciseEntry &&
            prevEx.supersetGroupId != null &&
            prevEx.supersetGroupId == next.supersetGroupId
        ) {
            return false
        }
        return true
    }

    /**
     * Converts the draft into domain [ProgramExerciseItem] and [ProgramRestItem] lists
     * ready to be persisted as a saved program, preserving:
     * - Strict chronological forward order (`0, 1, 2...`)
     * - Separate planned vs actual targets (unless `useActualAsPlan` is enabled)
     * - Dropset stages & Superset group bindings
     * - Both standalone Rest items and inline between-set Rest items (including multiple rests!)
     */
    fun toProgramEntitiesInput(
        draft: ProgramBuilderDraft,
        targetProgramId: Long = 0L
    ): Pair<List<ProgramExerciseItem>, List<ProgramRestItem>> {
        val ordered = normalizeOrder(draft.entries)
        val exercises = mutableListOf<ProgramExerciseItem>()
        val rests = mutableListOf<ProgramRestItem>()

        var syntheticExId = -1L

        ordered.forEachIndexed { sortIdx, entry ->
            when (entry) {
                is ProgramBuilderSequenceEntry.ExerciseEntry -> {
                    val tempId = syntheticExId--
                    val resolvedSets = entry.sets.sortedBy { it.setIndex }
                    val firstSet = resolvedSets.firstOrNull()
                    val plannedWeight = firstSet?.targetWeight(draft.useActualAsPlan) ?: 20.0
                    val plannedReps = firstSet?.targetReps(draft.useActualAsPlan) ?: 10

                    val programSets = if (entry.isDropset) {
                        emptyList()
                    } else {
                        resolvedSets.mapIndexed { idx, s ->
                            ProgramSetItem(
                                id = 0L,
                                setIndex = idx,
                                plannedWeight = s.targetWeight(draft.useActualAsPlan),
                                plannedReps = s.targetReps(draft.useActualAsPlan)
                            )
                        }
                    }

                    val dropsetStages = if (entry.isDropset) {
                        resolvedSets.mapIndexed { idx, s ->
                            DropsetStageItem(
                                id = 0L,
                                stageIndex = idx,
                                plannedWeight = s.targetWeight(draft.useActualAsPlan),
                                plannedReps = s.targetReps(draft.useActualAsPlan)
                            )
                        }
                    } else {
                        emptyList()
                    }

                    exercises.add(
                        ProgramExerciseItem(
                            id = tempId,
                            programId = targetProgramId,
                            exerciseName = entry.exerciseName,
                            muscleGroup = entry.muscleGroup,
                            sortOrder = sortIdx,
                            isDropset = entry.isDropset,
                            supersetGroupId = entry.supersetGroupId,
                            plannedSets = resolvedSets.size.coerceAtLeast(1),
                            plannedReps = plannedReps,
                            plannedWeight = plannedWeight,
                            restSeconds = entry.defaultRestSeconds,
                            machineSettings = entry.machineSettings,
                            sets = programSets,
                            dropsetStages = dropsetStages,
                            autoRestBetweenSets = false,
                            autoRestDurationSeconds = entry.defaultRestSeconds
                        )
                    )

                    if (!entry.isDropset && entry.supersetGroupId == null) {
                        resolvedSets.forEachIndexed { idx, s ->
                            if (idx < resolvedSets.lastIndex) {
                                s.resolvedRestsAfter().forEach { restSec ->
                                    rests.add(
                                        ProgramRestItem(
                                            id = 0L,
                                            programId = targetProgramId,
                                            sortOrder = sortIdx,
                                            durationSeconds = restSec.coerceIn(5, 900),
                                            repeatBetweenSets = false,
                                            targetExerciseId = tempId,
                                            afterSetIndex = idx,
                                            isAutoGenerated = false,
                                            targetSupersetGroupId = null
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                is ProgramBuilderSequenceEntry.StandaloneRestEntry -> {
                    rests.add(
                        ProgramRestItem(
                            id = 0L,
                            programId = targetProgramId,
                            sortOrder = sortIdx,
                            durationSeconds = entry.durationSeconds.coerceIn(5, 900),
                            repeatBetweenSets = false,
                            targetExerciseId = null,
                            afterSetIndex = null,
                            isAutoGenerated = false,
                            targetSupersetGroupId = null
                        )
                    )
                }
            }
        }

        return exercises to rests
    }

    fun serialize(draft: ProgramBuilderDraft): String {
        val root = JSONObject()
        root.put("sessionId", draft.sessionId)
        root.put("programName", draft.programName)
        root.put("useActualAsPlan", draft.useActualAsPlan)
        root.put("isBuilderActive", draft.isBuilderActive)
        root.put("buildStage", draft.buildStage.name)
        if (draft.sourceProgramId != null) root.put("sourceProgramId", draft.sourceProgramId)
        root.put("sourceProgramIsTemplate", draft.sourceProgramIsTemplate)
        if (draft.savedTemplateId != null) root.put("savedTemplateId", draft.savedTemplateId)
        root.put("createdAtMillis", draft.createdAtMillis)
        root.put("updatedAtMillis", draft.updatedAtMillis)

        val mgObj = JSONObject()
        draft.muscleGroupsBySessionExId.forEach { (exId, mg) ->
            mgObj.put(exId.toString(), mg)
        }
        root.put("muscleGroupsBySessionExId", mgObj)

        val autoRestsObj = JSONObject()
        draft.autoRestIdsBySessionExId.forEach { (exId, restIds) ->
            val arr = JSONArray()
            restIds.forEach { arr.put(it) }
            autoRestsObj.put(exId.toString(), arr)
        }
        root.put("autoRestIdsBySessionExId", autoRestsObj)

        val entriesArr = JSONArray()
        normalizeOrder(draft.entries).forEach { entry ->
            val obj = JSONObject()
            obj.put("entryId", entry.entryId)
            obj.put("gatheredOrder", entry.gatheredOrder)
            when (entry) {
                is ProgramBuilderSequenceEntry.ExerciseEntry -> {
                    obj.put("type", "EXERCISE")
                    obj.put("sourceSessionExerciseId", entry.sourceSessionExerciseId)
                    obj.put("exerciseName", entry.exerciseName)
                    if (entry.muscleGroup != null) obj.put("muscleGroup", entry.muscleGroup)
                    obj.put("isDropset", entry.isDropset)
                    if (entry.supersetGroupId != null) obj.put("supersetGroupId", entry.supersetGroupId)
                    obj.put("defaultRestSeconds", entry.defaultRestSeconds)

                    val settingsArr = JSONArray()
                    entry.machineSettings.forEach { ms ->
                        settingsArr.put(
                            JSONObject()
                                .put("label", ms.label)
                                .put("value", ms.value)
                        )
                    }
                    obj.put("machineSettings", settingsArr)

                    val setsArr = JSONArray()
                    entry.sets.forEach { s ->
                        val restsList = s.resolvedRestsAfter()
                        val sObj = JSONObject()
                            .put("sessionSetId", s.sessionSetId)
                            .put("setIndex", s.setIndex)
                            .put("plannedWeight", s.plannedWeight)
                            .put("plannedReps", s.plannedReps)
                            .put("actualWeight", s.actualWeight)
                            .put("actualReps", s.actualReps)
                            .put("isCompleted", s.isCompleted)
                        if (restsList.isNotEmpty()) {
                            sObj.put("restAfterSeconds", restsList.first())
                            val rArr = JSONArray()
                            restsList.forEach { rArr.put(it) }
                            sObj.put("restsAfterSeconds", rArr)
                        }
                        setsArr.put(sObj)
                    }
                    obj.put("sets", setsArr)
                }

                is ProgramBuilderSequenceEntry.StandaloneRestEntry -> {
                    obj.put("type", "REST")
                    obj.put("durationSeconds", entry.durationSeconds)
                    obj.put("label", entry.label)
                }
            }
            entriesArr.put(obj)
        }
        root.put("entries", entriesArr)
        return root.toString()
    }

    fun deserialize(json: String): ProgramBuilderDraft? {
        return try {
            val root = JSONObject(json)
            val entriesArr = root.optJSONArray("entries") ?: JSONArray()
            val entries = mutableListOf<ProgramBuilderSequenceEntry>()
            for (i in 0 until entriesArr.length()) {
                val obj = entriesArr.getJSONObject(i)
                val entryId = obj.getString("entryId")
                val order = obj.optInt("gatheredOrder", i)
                when (obj.getString("type")) {
                    "EXERCISE" -> {
                        val settingsArr = obj.optJSONArray("machineSettings") ?: JSONArray()
                        val settings = buildList {
                            for (j in 0 until settingsArr.length()) {
                                val msObj = settingsArr.getJSONObject(j)
                                add(
                                    MachineSetting(
                                        label = msObj.optString("label", ""),
                                        value = msObj.optString("value", "")
                                    )
                                )
                            }
                        }
                        val setsArr = obj.optJSONArray("sets") ?: JSONArray()
                        val sets = buildList {
                            for (j in 0 until setsArr.length()) {
                                val sObj = setsArr.getJSONObject(j)
                                val restsList = if (sObj.has("restsAfterSeconds")) {
                                    val arr = sObj.getJSONArray("restsAfterSeconds")
                                    (0 until arr.length()).map { idx -> arr.getInt(idx) }
                                } else if (sObj.has("restAfterSeconds")) {
                                    listOf(sObj.optInt("restAfterSeconds"))
                                } else {
                                    emptyList()
                                }
                                add(
                                    BuilderSetEntry(
                                        sessionSetId = sObj.getLong("sessionSetId"),
                                        setIndex = sObj.getInt("setIndex"),
                                        plannedWeight = sObj.getDouble("plannedWeight"),
                                        plannedReps = sObj.getInt("plannedReps"),
                                        actualWeight = sObj.getDouble("actualWeight"),
                                        actualReps = sObj.getInt("actualReps"),
                                        isCompleted = sObj.optBoolean("isCompleted", true),
                                        restAfterSeconds = restsList.firstOrNull(),
                                        restsAfterSeconds = restsList
                                    )
                                )
                            }
                        }
                        entries.add(
                            ProgramBuilderSequenceEntry.ExerciseEntry(
                                entryId = entryId,
                                gatheredOrder = order,
                                sourceSessionExerciseId = obj.getLong("sourceSessionExerciseId"),
                                exerciseName = obj.getString("exerciseName"),
                                muscleGroup = if (obj.has("muscleGroup")) obj.optString("muscleGroup") else null,
                                isDropset = obj.optBoolean("isDropset", false),
                                supersetGroupId = if (obj.has("supersetGroupId")) obj.optString("supersetGroupId") else null,
                                machineSettings = settings,
                                defaultRestSeconds = obj.optInt("defaultRestSeconds", 90),
                                sets = sets
                            )
                        )
                    }
                    "REST" -> {
                        entries.add(
                            ProgramBuilderSequenceEntry.StandaloneRestEntry(
                                entryId = entryId,
                                gatheredOrder = order,
                                durationSeconds = obj.optInt("durationSeconds", 90),
                                label = obj.optString("label", "Rest")
                            )
                        )
                    }
                }
            }

            val mgMap = mutableMapOf<Long, String>()
            val mgObj = root.optJSONObject("muscleGroupsBySessionExId")
            if (mgObj != null) {
                val keys = mgObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val exId = k.toLongOrNull()
                    val mgVal = mgObj.optString(k, "")
                    if (exId != null && mgVal.isNotBlank()) {
                        mgMap[exId] = mgVal
                    }
                }
            }

            val autoRestsMap = mutableMapOf<Long, Set<Long>>()
            val autoRestsObj = root.optJSONObject("autoRestIdsBySessionExId")
            if (autoRestsObj != null) {
                val keys = autoRestsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val exId = k.toLongOrNull() ?: continue
                    val arr = autoRestsObj.optJSONArray(k) ?: continue
                    val ids = mutableSetOf<Long>()
                    for (j in 0 until arr.length()) {
                        ids.add(arr.getLong(j))
                    }
                    if (ids.isNotEmpty()) {
                        autoRestsMap[exId] = ids
                    }
                }
            }

            ProgramBuilderDraft(
                sessionId = root.getLong("sessionId"),
                programName = root.getString("programName"),
                useActualAsPlan = root.optBoolean("useActualAsPlan", false),
                isBuilderActive = root.optBoolean("isBuilderActive", false),
                buildStage = BuildWorkoutStage.fromString(root.optString("buildStage", "TRAINING")),
                sourceProgramId = if (root.has("sourceProgramId")) root.getLong("sourceProgramId") else null,
                sourceProgramIsTemplate = root.optBoolean("sourceProgramIsTemplate", false),
                entries = normalizeOrder(entries),
                muscleGroupsBySessionExId = mgMap,
                autoRestIdsBySessionExId = autoRestsMap,
                savedTemplateId = if (root.has("savedTemplateId")) root.getLong("savedTemplateId") else null,
                createdAtMillis = root.optLong("createdAtMillis", System.currentTimeMillis()),
                updatedAtMillis = root.optLong("updatedAtMillis", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }
}
