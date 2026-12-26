package com.example.ui.editor

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ProgramSnapshot
import com.example.data.repository.RestDurationsUndoSnapshot
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.SequenceUndoSnapshot
import com.example.data.repository.WorkoutRepository
import com.example.domain.CalendarDate
import com.example.domain.DropsetStageItem
import com.example.domain.ExerciseSuggestion
import com.example.domain.Formatters
import com.example.domain.MAX_PROGRAMS_PER_DAY
import com.example.domain.MachineSetting
import com.example.domain.PreviousPerformance
import com.example.domain.ProgramDetail
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSequenceItem
import com.example.domain.ProgramSetItem
import com.example.domain.ProgramSummary
import com.example.domain.UserSettings
import com.example.ui.components.NoticeTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class EditorMessage(
    val text: String,
    val detail: String? = null,
    val tone: NoticeTone = NoticeTone.INFO,
    val hasUndo: Boolean = false
)

@Immutable
data class ProgramEditorUiState(
    val program: ProgramDetail? = null,
    val suggestions: List<ExerciseSuggestion> = emptyList(),
    val previousPerformanceMap: Map<String, PreviousPerformance> = emptyMap(),
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = true,
    val supersetSelectionMode: Boolean = false,
    val selectedForSuperset: Set<Long> = emptySet(),
    val expandedExerciseIds: Set<Long> = emptySet(),
    val canUndoReorder: Boolean = false,
    val savedTemplates: List<ProgramSummary> = emptyList(),
    val scheduledProgramsByDate: Map<CalendarDate, List<ProgramSummary>> = emptyMap(),
    val linkedTemplate: ProgramSummary? = null,
    val topLevelSequence: List<ProgramSequenceItem> = emptyList(),
    val inlineRestsByExerciseAndSet: Map<Pair<Long, Int>, List<ProgramRestItem>> = emptyMap(),
    val supersetRoundRestsByGroupAndRound: Map<Pair<String, Int>, List<ProgramRestItem>> = emptyMap(),
    val displayedExercises: List<ProgramExerciseItem> = emptyList(),
    val bulkRestSummary: BulkRestSummary = BulkRestSummary()
) {
    val displayedSequence: List<ProgramSequenceItem>
        get() = program?.sequence.orEmpty()
}

@Immutable
data class BulkRestSummary(
    val totalRestItemsCount: Int = 0,
    val autoRestExerciseCount: Int = 0,
    val distinctDurations: List<Int> = emptyList(),
    val suggestedInitialDuration: Int = 60
) {
    val hasEditableRests: Boolean
        get() = totalRestItemsCount > 0 || autoRestExerciseCount > 0

    val isMixed: Boolean
        get() = distinctDurations.size > 1

    val uniformDurationSeconds: Int?
        get() = distinctDurations.singleOrNull()
}

class ProgramEditorViewModel(
    private val programId: Long,
    private val repository: WorkoutRepository
) : ViewModel() {

    private sealed interface EditorUndoAction {
        val actionLabel: String

        data class SequenceRestore(
            val snapshot: SequenceUndoSnapshot,
            override val actionLabel: String = snapshot.actionLabel
        ) : EditorUndoAction

        data class ProgramRestore(
            val snapshot: ProgramSnapshot,
            override val actionLabel: String
        ) : EditorUndoAction

        data class BulkRestRestore(
            val snapshot: RestDurationsUndoSnapshot,
            override val actionLabel: String = "Rest times restored"
        ) : EditorUndoAction
    }

    private val _supersetSelectionMode = MutableStateFlow(false)
    private val _selectedForSuperset = MutableStateFlow<Set<Long>>(emptySet())
    private val _expandedExerciseIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _undoStack = MutableStateFlow<List<EditorUndoAction>>(emptyList())
    private val sequenceMutex = Mutex()

    private val _messages = MutableSharedFlow<EditorMessage>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val messages = _messages.asSharedFlow()

    private val scheduleWindowStart = CalendarDate.today().minusDays(60)
    private val scheduleWindowEnd = CalendarDate.today().plusDays(180)

    private val libraryState = combine(
        repository.observeSavedProgramTemplates(),
        repository.observeProgramsInRange(scheduleWindowStart, scheduleWindowEnd)
    ) { templates, byDate ->
        templates to byDate
    }

    private val editorControlState = combine(
        _supersetSelectionMode,
        _selectedForSuperset,
        _expandedExerciseIds,
        _undoStack
    ) { selMode, selected, expandedIds, undoStack ->
        EditorControlSnapshot(selMode, selected, expandedIds, undoStack)
    }

    private data class EditorControlSnapshot(
        val supersetSelectionMode: Boolean,
        val selectedForSuperset: Set<Long>,
        val expandedExerciseIds: Set<Long>,
        val undoStack: List<EditorUndoAction>
    )

    val uiState: StateFlow<ProgramEditorUiState> = combine(
        repository.observeProgramDetail(programId),
        repository.observeExerciseSuggestions(),
        repository.observePreviousPerformanceMap(),
        repository.preferences.userSettings,
        editorControlState,
        libraryState
    ) { values ->
        val program = values[0] as ProgramDetail?
        @Suppress("UNCHECKED_CAST")
        val suggestions = values[1] as List<ExerciseSuggestion>
        @Suppress("UNCHECKED_CAST")
        val prevMap = values[2] as Map<String, PreviousPerformance>
        val settings = values[3] as UserSettings
        val controls = values[4] as EditorControlSnapshot
        @Suppress("UNCHECKED_CAST")
        val library = values[5] as Pair<List<ProgramSummary>, Map<CalendarDate, List<ProgramSummary>>>

        val sequence = program?.sequence.orEmpty()
        val linkedTemplate = program?.sourceTemplateId?.let { tid ->
            library.first.firstOrNull { it.id == tid }
        }
        val topLevelSequence = ArrayList<ProgramSequenceItem>(sequence.size)
        val inlineRests = HashMap<Pair<Long, Int>, MutableList<ProgramRestItem>>()
        val supersetRoundRests = HashMap<Pair<String, Int>, MutableList<ProgramRestItem>>()
        val displayedExercises = ArrayList<ProgramExerciseItem>(sequence.size)

        for (item in sequence) {
            when (item) {
                is ProgramSequenceItem.ExerciseItem -> {
                    topLevelSequence.add(item)
                    displayedExercises.add(item.exercise)
                }
                is ProgramSequenceItem.RestItem -> {
                    val rest = item.rest
                    if (!rest.isTargetedInlineRest) {
                        topLevelSequence.add(item)
                    }
                    if (rest.isInlineBetweenSets) {
                        inlineRests.getOrPut(rest.targetExerciseId!! to rest.afterSetIndex!!) { ArrayList(2) }
                            .add(rest)
                    } else if (rest.isSupersetRoundRest) {
                        supersetRoundRests.getOrPut(rest.targetSupersetGroupId!! to rest.afterSetIndex!!) { ArrayList(2) }
                            .add(rest)
                    }
                }
            }
        }

        val restItems = program?.restItems.orEmpty()
        val autoRestExercises = displayedExercises.filter { it.autoRestBetweenSets && !it.isDropset }
        val activeDurations = if (restItems.isNotEmpty()) {
            restItems.map { it.durationSeconds }
        } else {
            autoRestExercises.map { it.autoRestDurationSeconds }
        }
        val distinct = (restItems.map { it.durationSeconds } +
            autoRestExercises.map { it.autoRestDurationSeconds })
            .distinct()
            .sorted()
        val initial = distinct.singleOrNull()
            ?: activeDurations.firstOrNull()
            ?: settings.defaultRestSeconds
        val bulkRestSummary = BulkRestSummary(
            totalRestItemsCount = restItems.size,
            autoRestExerciseCount = autoRestExercises.size,
            distinctDurations = distinct,
            suggestedInitialDuration = initial.coerceIn(5, 900)
        )

        ProgramEditorUiState(
            program = program,
            suggestions = suggestions,
            previousPerformanceMap = prevMap,
            userSettings = settings,
            isLoading = false,
            supersetSelectionMode = controls.supersetSelectionMode,
            selectedForSuperset = controls.selectedForSuperset,
            expandedExerciseIds = controls.expandedExerciseIds,
            canUndoReorder = controls.undoStack.isNotEmpty(),
            savedTemplates = library.first,
            scheduledProgramsByDate = library.second,
            linkedTemplate = linkedTemplate,
            topLevelSequence = topLevelSequence,
            inlineRestsByExerciseAndSet = inlineRests,
            supersetRoundRestsByGroupAndRound = supersetRoundRests,
            displayedExercises = displayedExercises,
            bulkRestSummary = bulkRestSummary
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(15_000),
        initialValue = ProgramEditorUiState()
    )

    fun renameProgram(newName: String) {
        viewModelScope.launch {
            repository.renameProgram(programId, newName)
        }
    }

    fun confirmSaveTemplate(onSaved: () -> Unit) {
        viewModelScope.launch {
            val currentName = uiState.value.program?.name ?: "Saved Program"
            repository.renameProgram(programId, currentName)
            onSaved()
        }
    }

    fun scheduleTemplateToDate(targetDate: CalendarDate) {
        val current = uiState.value.program ?: return
        viewModelScope.launch {
            when (val res = repository.scheduleSavedTemplateToDate(programId, targetDate)) {
                is ScheduleActionResult.Success -> {
                    _messages.tryEmit(
                        EditorMessage(
                            text = "Scheduled \"${current.name}\" on ${targetDate.formatRelativeOrShort()}",
                            tone = NoticeTone.SUCCESS
                        )
                    )
                }
                is ScheduleActionResult.DailyLimitReached -> {
                    _messages.tryEmit(
                        EditorMessage(
                            text = "${targetDate.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                            tone = NoticeTone.WARNING
                        )
                    )
                }
                is ScheduleActionResult.NotFound -> {
                    _messages.tryEmit(
                        EditorMessage(
                            text = res.message,
                            tone = NoticeTone.ERROR
                        )
                    )
                }
            }
        }
    }

    fun saveAsNewTemplate(templateName: String) {
        viewModelScope.launch {
            val id = repository.saveProgramAsNewTemplate(programId, templateName)
            if (id != null) {
                val clean = templateName.trim().ifEmpty { uiState.value.program?.name ?: "Saved Program" }
                _messages.tryEmit(EditorMessage("Saved \"$clean\" to Saved Programs", tone = NoticeTone.SUCCESS))
            }
        }
    }

    fun updateLinkedTemplate(targetTemplate: ProgramSummary) {
        viewModelScope.launch {
            val updated = repository.overwriteSavedTemplateFromProgram(programId, targetTemplate.id)
            if (updated) {
                _messages.tryEmit(EditorMessage("Updated template \"${targetTemplate.name}\"", tone = NoticeTone.SUCCESS))
            }
        }
    }

    fun toggleExerciseExpanded(exerciseId: Long) {
        val current = _expandedExerciseIds.value.toMutableSet()
        if (exerciseId in current) current.remove(exerciseId) else current.add(exerciseId)
        _expandedExerciseIds.value = current
    }

    fun setExerciseExpanded(exerciseId: Long, expanded: Boolean) {
        val current = _expandedExerciseIds.value.toMutableSet()
        val changed = if (expanded) current.add(exerciseId) else current.remove(exerciseId)
        if (changed) {
            _expandedExerciseIds.value = current
        }
    }

    fun saveExercise(
        existingId: Long,
        existingSortOrder: Int,
        existingSupersetGroupId: String?,
        name: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean
    ) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                val firstSet = sets.firstOrNull()
                val savedId = repository.saveExercise(
                    item = ProgramExerciseItem(
                        id = existingId,
                        programId = programId,
                        exerciseName = name,
                        muscleGroup = muscleGroup,
                        sortOrder = existingSortOrder,
                        isDropset = isDropset,
                        supersetGroupId = existingSupersetGroupId,
                        plannedSets = if (isDropset) dropsetStages.size.coerceAtLeast(1) else sets.size.coerceAtLeast(1),
                        plannedReps = firstSet?.plannedReps ?: 10,
                        plannedWeight = firstSet?.plannedWeight ?: 20.0,
                        restSeconds = 0,
                        machineSettings = machineSettings,
                        sets = sets,
                        dropsetStages = dropsetStages,
                        autoRestBetweenSets = !isDropset && autoRestBetweenSets,
                        autoRestDurationSeconds = autoRestDurationSeconds.coerceIn(5, 900)
                    ),
                    syncSupersetAutoRest = autoRestModified
                )
                if (!isDropset && autoRestBetweenSets && existingSupersetGroupId == null && sets.size >= 2) {
                    setExerciseExpanded(savedId, true)
                }
            }
        }
    }

    fun updateIndividualSet(
        exercise: ProgramExerciseItem,
        setIndex: Int,
        newWeight: Double,
        newReps: Int
    ) {
        val current = exercise.resolvedSets().toMutableList()
        if (setIndex !in current.indices) return
        current[setIndex] = current[setIndex].copy(
            plannedWeight = newWeight.coerceAtLeast(0.0),
            plannedReps = newReps.coerceIn(1, 200)
        )
        viewModelScope.launch {
            sequenceMutex.withLock {
                repository.saveIndividualSets(exercise.id, current, exercise.isDropset)
            }
        }
    }

    fun addSetToExercise(exercise: ProgramExerciseItem) {
        val current = exercise.resolvedSets().toMutableList()
        if (current.size >= 20) return
        val last = current.lastOrNull()
        val nextWeight = if (exercise.isDropset) {
            ((last?.plannedWeight ?: 20.0) - 5.0).coerceAtLeast(0.0)
        } else {
            last?.plannedWeight ?: 20.0
        }
        current.add(
            ProgramSetItem(
                id = 0L,
                setIndex = current.size,
                plannedWeight = nextWeight,
                plannedReps = last?.plannedReps ?: 10
            )
        )
        viewModelScope.launch {
            sequenceMutex.withLock {
                repository.saveIndividualSets(exercise.id, current, exercise.isDropset)
            }
        }
    }

    fun removeSetFromExercise(exercise: ProgramExerciseItem, setIndex: Int) {
        val current = exercise.resolvedSets().toMutableList()
        if (current.size <= 1 || setIndex !in current.indices) return
        current.removeAt(setIndex)
        val reindexed = current.mapIndexed { idx, s -> s.copy(setIndex = idx) }
        viewModelScope.launch {
            sequenceMutex.withLock {
                repository.saveIndividualSets(exercise.id, reindexed, exercise.isDropset)
            }
        }
    }

    fun duplicateExercise(exerciseId: Long) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                val preSnapshot = repository.getProgramSnapshot(programId)
                val newId = repository.duplicateExercise(programId, exerciseId)
                if (newId != null && preSnapshot != null) {
                    _undoStack.value = (_undoStack.value + EditorUndoAction.ProgramRestore(
                        snapshot = preSnapshot,
                        actionLabel = "Duplicate undone"
                    )).takeLast(10)
                    _messages.tryEmit(EditorMessage("Exercise duplicated", tone = NoticeTone.SUCCESS, hasUndo = true))
                }
            }
        }
    }

    fun deleteExercise(exerciseId: Long) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                val preSnapshot = repository.getProgramSnapshot(programId)
                repository.deleteExercise(programId, exerciseId)
                if (preSnapshot != null) {
                    _undoStack.value = (_undoStack.value + EditorUndoAction.ProgramRestore(
                        snapshot = preSnapshot,
                        actionLabel = "Exercise restored"
                    )).takeLast(10)
                }
                _messages.tryEmit(EditorMessage("Exercise deleted", tone = NoticeTone.INFO, hasUndo = preSnapshot != null))
            }
        }
    }

    // ---- Separate Rest Sequence Items ----

    fun addRestItem(durationSeconds: Int? = null, repeatBetweenSets: Boolean = false) {
        val dur = durationSeconds ?: uiState.value.userSettings.defaultRestSeconds
        viewModelScope.launch {
            sequenceMutex.withLock {
                repository.addRestItem(programId, dur, repeatBetweenSets)
            }
        }
    }

    fun updateRestItem(restItem: ProgramRestItem) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                repository.updateRestItem(restItem)
            }
        }
    }

    fun deleteRestItem(restItemId: Long) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                val preSnapshot = repository.getProgramSnapshot(programId)
                repository.deleteRestItem(programId, restItemId)
                if (preSnapshot != null) {
                    _undoStack.value = (_undoStack.value + EditorUndoAction.ProgramRestore(
                        snapshot = preSnapshot,
                        actionLabel = "Rest restored"
                    )).takeLast(10)
                }
                _messages.tryEmit(EditorMessage("Rest removed", tone = NoticeTone.INFO, hasUndo = preSnapshot != null))
            }
        }
    }

    fun applyAllRestTimes(durationSeconds: Int) {
        val cleanDuration = durationSeconds.coerceIn(5, 900)
        viewModelScope.launch {
            sequenceMutex.withLock {
                val snapshot = repository.applyRestDurationToAllInProgram(programId, cleanDuration)
                    ?: return@withLock
                _undoStack.value = (_undoStack.value + EditorUndoAction.BulkRestRestore(snapshot)).takeLast(10)
                _messages.tryEmit(
                    EditorMessage(
                        text = "All rest times updated",
                        detail = "Set to ${Formatters.formatDurationVerbose(cleanDuration)}",
                        tone = NoticeTone.SUCCESS,
                        hasUndo = true
                    )
                )
            }
        }
    }

    // ---- Drag-and-Drop & Sequence Reordering ----

    private suspend fun pushUndoSnapshot(actionLabel: String) {
        val snap = repository.getSequenceUndoSnapshot(programId, actionLabel = actionLabel)
        _undoStack.value = (_undoStack.value + EditorUndoAction.SequenceRestore(snap)).takeLast(10)
    }

    fun undoLastReorder() {
        viewModelScope.launch {
            sequenceMutex.withLock {
                val stack = _undoStack.value
                val last = stack.lastOrNull() ?: return@withLock
                _undoStack.value = stack.dropLast(1)
                when (last) {
                    is EditorUndoAction.SequenceRestore -> {
                        repository.restoreSequenceUndoSnapshot(programId, last.snapshot)
                    }
                    is EditorUndoAction.ProgramRestore -> {
                        repository.restoreProgramSequenceSnapshot(programId, last.snapshot)
                    }
                    is EditorUndoAction.BulkRestRestore -> {
                        repository.restoreRestDurationsSnapshot(last.snapshot)
                    }
                }
                _messages.tryEmit(EditorMessage(text = last.actionLabel, tone = NoticeTone.INFO, hasUndo = false))
            }
        }
    }

    fun reorderTopLevelBlocks(
        draggedKeys: List<String>,
        targetGapIndex: Int,
        currentBlockKeys: List<List<String>>
    ) {
        val draggedKeySet = draggedKeys.toSet()
        val oldFlat = currentBlockKeys.flatten()
        val filteredBlocks = currentBlockKeys.filter { block -> block.none { it in draggedKeySet } }

        // Map gap index from pre-removal blocks to post-removal index
        var removedBeforeGap = 0
        for (i in 0 until targetGapIndex.coerceIn(0, currentBlockKeys.size)) {
            if (currentBlockKeys[i].any { it in draggedKeySet }) {
                removedBeforeGap++
            }
        }
        val insertIdx = (targetGapIndex - removedBeforeGap).coerceIn(0, filteredBlocks.size)
        val updatedBlocks = filteredBlocks.toMutableList().apply {
            add(insertIdx, draggedKeys)
        }
        val newFlat = updatedBlocks.flatten()
        val wasInlineRest = uiState.value.displayedSequence
            .filterIsInstance<ProgramSequenceItem.RestItem>()
            .any { it.stableKey in draggedKeySet && it.rest.isInlineBetweenSets }

        if (newFlat == oldFlat && !wasInlineRest) return

        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Order restored")
                repository.reorderSequence(programId, newFlat)
                _messages.tryEmit(EditorMessage("Order updated", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun moveRestBetweenSets(
        restId: Long,
        targetExerciseId: Long,
        afterSetIndex: Int
    ) {
        val currentRest = uiState.value.displayedSequence
            .filterIsInstance<ProgramSequenceItem.RestItem>()
            .firstOrNull { it.rest.id == restId }?.rest
        if (currentRest != null &&
            currentRest.targetExerciseId == targetExerciseId &&
            currentRest.afterSetIndex == afterSetIndex
        ) {
            return
        }

        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Rest placement undone")
                repository.moveRestBetweenSets(
                    programId = programId,
                    restId = restId,
                    targetExerciseId = targetExerciseId,
                    afterSetIndex = afterSetIndex
                )
                setExerciseExpanded(targetExerciseId, true)
                _messages.tryEmit(
                    EditorMessage(
                        text = "Rest placed after Set ${afterSetIndex + 1}",
                        tone = NoticeTone.SUCCESS,
                        hasUndo = true
                    )
                )
            }
        }
    }

    fun reorderWithinSuperset(
        groupId: String,
        draggedExerciseId: Long,
        targetSlotIndex: Int,
        currentMemberIds: List<Long>
    ) {
        val fromIdx = currentMemberIds.indexOf(draggedExerciseId)
        if (fromIdx == -1) return
        val adjustedTarget = if (targetSlotIndex > fromIdx) targetSlotIndex - 1 else targetSlotIndex
        val boundedTarget = adjustedTarget.coerceIn(0, currentMemberIds.lastIndex)
        if (boundedTarget == fromIdx) return

        val updated = currentMemberIds.toMutableList().apply {
            removeAt(fromIdx)
            add(boundedTarget, draggedExerciseId)
        }

        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Superset order restored")
                repository.reorderWithinSuperset(programId, groupId, updated)
                _messages.tryEmit(EditorMessage("Superset order updated", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun moveSequenceItemUp(index: Int) {
        val list = uiState.value.topLevelSequence.toMutableList()
        if (index <= 0 || index >= list.size) return
        val item = list.removeAt(index)
        list.add(index - 1, item)
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Order restored")
                repository.reorderSequence(programId, list.map { it.stableKey })
                _messages.tryEmit(EditorMessage("Order updated", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun moveSequenceItemDown(index: Int) {
        val list = uiState.value.topLevelSequence.toMutableList()
        if (index < 0 || index >= list.size - 1) return
        val item = list.removeAt(index)
        list.add(index + 1, item)
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Order restored")
                repository.reorderSequence(programId, list.map { it.stableKey })
                _messages.tryEmit(EditorMessage("Order updated", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun moveSequenceBlockUp(startIndex: Int, endIndex: Int) {
        val list = uiState.value.topLevelSequence.toMutableList()
        if (startIndex <= 0 || endIndex >= list.size || startIndex > endIndex) return
        val block = list.subList(startIndex, endIndex + 1).toList()
        repeat(endIndex - startIndex + 1) { list.removeAt(startIndex) }
        list.addAll(startIndex - 1, block)
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Superset position restored")
                repository.reorderSequence(programId, list.map { it.stableKey })
                _messages.tryEmit(EditorMessage("Superset moved", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun moveSequenceBlockDown(startIndex: Int, endIndex: Int) {
        val list = uiState.value.topLevelSequence.toMutableList()
        if (startIndex < 0 || endIndex >= list.size - 1 || startIndex > endIndex) return
        val block = list.subList(startIndex, endIndex + 1).toList()
        repeat(endIndex - startIndex + 1) { list.removeAt(startIndex) }
        list.addAll(startIndex + 1, block)
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Superset position restored")
                repository.reorderSequence(programId, list.map { it.stableKey })
                _messages.tryEmit(EditorMessage("Superset moved", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    // ---- Superset Management ----

    fun toggleSupersetSelectionMode() {
        val next = !_supersetSelectionMode.value
        _supersetSelectionMode.value = next
        if (!next) {
            _selectedForSuperset.value = emptySet()
        }
    }

    fun startSupersetWithExercise(exerciseId: Long) {
        _supersetSelectionMode.value = true
        _selectedForSuperset.value = setOf(exerciseId)
    }

    fun toggleExerciseSelection(exerciseId: Long) {
        val current = _selectedForSuperset.value.toMutableSet()
        if (exerciseId in current) current.remove(exerciseId) else current.add(exerciseId)
        _selectedForSuperset.value = current
    }

    fun combineSelectedIntoSuperset() {
        val selected = _selectedForSuperset.value
        if (selected.size < 2) return
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Superset undone")
                repository.groupSuperset(programId, selected)
                _selectedForSuperset.value = emptySet()
                _supersetSelectionMode.value = false
                _messages.tryEmit(
                    EditorMessage(
                        text = "Superset created",
                        detail = "${selected.size} exercises combined",
                        tone = NoticeTone.SUCCESS,
                        hasUndo = true
                    )
                )
            }
        }
    }

    fun addExerciseToSuperset(exerciseId: Long, groupId: String) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Removed exercise from superset")
                repository.addExerciseToSuperset(programId, exerciseId, groupId)
                _messages.tryEmit(EditorMessage("Added to superset", tone = NoticeTone.SUCCESS, hasUndo = true))
            }
        }
    }

    fun removeExerciseFromSuperset(exerciseId: Long) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Restored to superset")
                repository.removeExerciseFromSuperset(programId, exerciseId)
                _messages.tryEmit(EditorMessage("Removed from superset", tone = NoticeTone.INFO, hasUndo = true))
            }
        }
    }

    fun dissolveSuperset(groupId: String) {
        viewModelScope.launch {
            sequenceMutex.withLock {
                pushUndoSnapshot("Superset restored")
                repository.dissolveSuperset(programId, groupId)
                _messages.tryEmit(EditorMessage("Superset ungrouped", tone = NoticeTone.INFO, hasUndo = true))
            }
        }
    }

    class Factory(
        private val programId: Long,
        private val repository: WorkoutRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProgramEditorViewModel(programId, repository) as T
        }
    }
}
