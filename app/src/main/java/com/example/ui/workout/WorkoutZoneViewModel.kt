package com.example.ui.workout

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.WorkoutRepository
import com.example.domain.ActiveRestTimerState
import com.example.domain.BuildWorkoutStage
import com.example.domain.DropsetStageItem
import com.example.domain.ExerciseSuggestion
import com.example.domain.MachineSetting
import com.example.domain.PreviousPerformance
import com.example.domain.ProgramBuilderDraft
import com.example.domain.ProgramBuilderEngine
import com.example.domain.ProgramSetItem
import com.example.domain.SessionSetRecordItem
import com.example.domain.UserSettings
import com.example.domain.WorkoutCard
import com.example.domain.WorkoutRecapData
import com.example.domain.WorkoutSessionDetail
import com.example.domain.WorkoutSessionSummary
import com.example.timer.RestTimerController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class WorkoutClockState(
    val elapsedSessionSeconds: Int = 0,
    val restRemainingSeconds: Int = 0,
    val focusRemainingSeconds: Int = 0,
    val showFocusOverlay: Boolean = false
)

@Immutable
data class WorkoutZoneUiState(
    val session: WorkoutSessionDetail? = null,
    val settings: UserSettings = UserSettings(),
    val restTimer: ActiveRestTimerState = ActiveRestTimerState(),
    val completedSummary: WorkoutSessionSummary? = null,
    val completedRecap: WorkoutRecapData? = null,
    val programBuilderDraft: ProgramBuilderDraft? = null,
    val suggestions: List<ExerciseSuggestion> = emptyList(),
    val previousPerformanceMap: Map<String, PreviousPerformance> = emptyMap(),
    val isFinalizingBuild: Boolean = false,
    val isPreparingReview: Boolean = false,
    val builderMessage: String? = null,
    val alarmIssueMessage: String? = null,
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutZoneViewModel(
    private val initialProgramId: Long?,
    private val initialSessionId: Long?,
    private val repository: WorkoutRepository,
    private val restTimerController: RestTimerController,
    private val isBuildMode: Boolean = false,
    private val nowMillisProvider: () -> Long = System::currentTimeMillis
) : ViewModel() {

    private val _sessionId = MutableStateFlow<Long?>(initialSessionId)
    private val _completedSummary = MutableStateFlow<WorkoutSessionSummary?>(null)
    private val _completedRecap = MutableStateFlow<WorkoutRecapData?>(null)
    private val _builderMessage = MutableStateFlow<String?>(null)
    private val _isFinalizingBuild = MutableStateFlow(false)
    private val _isPreparingReview = MutableStateFlow(false)
    private val _optimisticCardIndex = MutableStateFlow<Pair<Long, Int>?>(null)
    private val _optimisticActiveCardKey = MutableStateFlow<Pair<Long, String>?>(null)
    private val _optimisticSetCompletions = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    private val _optimisticRestCompletions = MutableStateFlow<Set<Long>>(emptySet())
    private val _builderStageOverride = MutableStateFlow<BuildWorkoutStage?>(null)

    private var cardIndexWriteSeq = 0L
    private var activeCardKeyWriteSeq = 0L

    // Synchronous cache of user-edited actual values so instant throws never save stale/planned data
    private val pendingActualSetValues = ConcurrentHashMap<Long, Pair<Double, Int>>()

    // Atomic duplicate-completion guards against rapid consecutive throws or double-taps
    private val inFlightSetCompletionIds = ConcurrentHashMap.newKeySet<Long>()
    private val inFlightRestCompletionIds = ConcurrentHashMap.newKeySet<Long>()
    private val completedRestIdsLocal = ConcurrentHashMap.newKeySet<Long>()
    private val inFlightAddBuildItem = java.util.concurrent.atomic.AtomicBoolean(false)
    private var lastDeletedBuildExercise: WorkoutRepository.DeletedBuildExerciseSnapshot? = null

    private val sessionFlow = _sessionId.filterNotNull().flatMapLatest { id ->
        repository.observeSessionById(id)
    }

    // Derive build-mode from the actual session entity as well as the nav argument so resumed
    // Build While Working Out sessions NEVER lose their draft, suggestions, or review stage!
    private val isEffectiveBuildModeFlow = sessionFlow
        .map { session -> isBuildMode || session?.isBuildWhileWorkingOut == true }
        .distinctUntilChanged()

    private val builderDraftFlow = combine(_sessionId.filterNotNull(), isEffectiveBuildModeFlow) { id, active ->
        id to active
    }.distinctUntilChanged().flatMapLatest { (id, active) ->
        if (active) repository.observeProgramBuilderDraft(id) else flowOf(null)
    }

    private val previousPerformanceFlow = repository.observePreviousPerformanceMap()

    private val suggestionsFlow = isEffectiveBuildModeFlow.flatMapLatest { active ->
        if (active) repository.observeExerciseSuggestions() else flowOf(emptyList())
    }

    private val overlayFlow = combine(
        combine(_optimisticCardIndex, _optimisticActiveCardKey) { idx, key -> idx to key },
        _optimisticSetCompletions,
        _optimisticRestCompletions,
        _builderStageOverride,
        _isPreparingReview
    ) { idxAndKey, optSets, optRests, stageOverride, preparing ->
        OptimisticOverlayState(
            cardIndex = idxAndKey.first,
            activeCardKey = idxAndKey.second,
            setCompletions = optSets,
            restCompletions = optRests,
            stageOverride = stageOverride,
            isPreparingReview = preparing
        )
    }

    val uiState: StateFlow<WorkoutZoneUiState> = combine(
        sessionFlow,
        repository.preferences.userSettings,
        restTimerController.state,
        _completedSummary,
        _completedRecap,
        overlayFlow,
        builderDraftFlow,
        _builderMessage,
        suggestionsFlow,
        previousPerformanceFlow,
        _isFinalizingBuild,
        restTimerController.alarmIssueMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val rawSession = values[0] as WorkoutSessionDetail?
        val settings = values[1] as UserSettings
        val restTimer = values[2] as ActiveRestTimerState
        val summary = values[3] as WorkoutSessionSummary?
        val recap = values[4] as WorkoutRecapData?
        val overlay = values[5] as OptimisticOverlayState
        val rawBuilderDraft = values[6] as ProgramBuilderDraft?
        val builderMsg = values[7] as String?
        @Suppress("UNCHECKED_CAST")
        val suggestions = values[8] as List<ExerciseSuggestion>
        @Suppress("UNCHECKED_CAST")
        val prevMap = values[9] as Map<String, PreviousPerformance>
        val finalizing = values[10] as Boolean
        val alarmIssue = values[11] as String?

        val effectiveSession = if (rawSession != null) {
            var session = rawSession
            val optKey = overlay.activeCardKey
            val optIdx = overlay.cardIndex
            val keyResolvedIdx = if (optKey != null && optKey.first == rawSession.id) {
                rawSession.cards.indexOfFirst { it.stableKey == optKey.second }.takeIf { it >= 0 }
            } else {
                null
            }
            if (keyResolvedIdx != null) {
                if (session.currentExerciseIndex != keyResolvedIdx) {
                    session = session.copy(currentExerciseIndex = keyResolvedIdx)
                }
            } else if (optIdx != null && optIdx.first == rawSession.id && rawSession.cards.isNotEmpty()) {
                val clampedOpt = optIdx.second.coerceIn(0, rawSession.cards.lastIndex)
                if (session.currentExerciseIndex != clampedOpt) {
                    session = session.copy(currentExerciseIndex = clampedOpt)
                }
            }
            if (overlay.setCompletions.isNotEmpty() || pendingActualSetValues.isNotEmpty()) {
                val updatedExercises = session.exercises.map { ex ->
                    var exChanged = false
                    val updatedSets = ex.sets.map { s ->
                        val optDone = overlay.setCompletions[s.id]
                        val pendingVals = pendingActualSetValues[s.id]
                        val nextDone = optDone ?: s.isCompleted
                        val nextW = pendingVals?.first ?: s.actualWeight
                        val nextR = pendingVals?.second ?: s.actualReps
                        if (nextDone != s.isCompleted || nextW != s.actualWeight || nextR != s.actualReps) {
                            exChanged = true
                            s.copy(actualWeight = nextW, actualReps = nextR, isCompleted = nextDone)
                        } else {
                            s
                        }
                    }
                    if (exChanged) {
                        ex.copy(sets = updatedSets, isCompleted = updatedSets.all { it.isCompleted })
                    } else {
                        ex
                    }
                }
                val exById = updatedExercises.associateBy { it.id }
                val updatedCards = session.cards.map { c ->
                    when (c) {
                        is WorkoutCard.ExerciseSetCard -> {
                            val updatedEx = exById[c.sessionExercise.id] ?: c.sessionExercise
                            val updatedSet = updatedEx.sets.firstOrNull { it.id == c.setRecord.id } ?: c.setRecord
                            if (updatedEx !== c.sessionExercise || updatedSet !== c.setRecord) {
                                c.copy(
                                    sessionExercise = updatedEx,
                                    setRecord = updatedSet,
                                    allExerciseSets = updatedEx.sets
                                )
                            } else {
                                c
                            }
                        }
                        is WorkoutCard.RestCard -> {
                            if (c.restItem.id in overlay.restCompletions && !c.restItem.isCompleted) {
                                c.copy(restItem = c.restItem.copy(isCompleted = true))
                            } else {
                                c
                            }
                        }
                    }
                }
                session = session.copy(exercises = updatedExercises, cards = updatedCards)
            }
            session
        } else {
            null
        }

        val effectiveDraft = when {
            rawBuilderDraft != null && overlay.stageOverride != null && rawBuilderDraft.buildStage != overlay.stageOverride ->
                rawBuilderDraft.copy(buildStage = overlay.stageOverride)
            rawBuilderDraft != null -> rawBuilderDraft
            else -> null
        }

        WorkoutZoneUiState(
            session = effectiveSession,
            settings = settings,
            restTimer = restTimer,
            completedSummary = summary,
            completedRecap = recap,
            programBuilderDraft = effectiveDraft,
            suggestions = suggestions,
            previousPerformanceMap = prevMap,
            isFinalizingBuild = finalizing,
            isPreparingReview = overlay.isPreparingReview,
            builderMessage = builderMsg,
            alarmIssueMessage = alarmIssue,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WorkoutZoneUiState()
    )

    private val clockTicker = flow {
        while (true) {
            val now = nowMillisProvider()
            val rest = restTimerController.state.value
            if (rest.isActive && !rest.isPaused && !rest.expiredUnacknowledged && rest.endEpochMillis in 1..now) {
                restTimerController.handleTimerReachedZero(expectedEndMillis = rest.endEpochMillis)
            } else if (rest.expiredUnacknowledged && rest.focusExpiresAtEpochMillis in 1..now) {
                restTimerController.dismissFocusOverlay()
            }
            emit(now)
            val delayMs = if (rest.isActive || rest.expiredUnacknowledged) 500L else 1000L
            delay(delayMs)
        }
    }

    val clockState: StateFlow<WorkoutClockState> = combine(
        uiState,
        clockTicker
    ) { state, now ->
        val elapsedSec = ((state.session?.currentElapsedMillis(now) ?: 0L) / 1000L).toInt().coerceAtLeast(0)
        val restRemaining = state.restTimer.remainingSeconds(now)
        val focusRemaining = if (
            !state.restTimer.expiredUnacknowledged || state.restTimer.focusExpiresAtEpochMillis <= 0L
        ) {
            0
        } else {
            val diff = state.restTimer.focusExpiresAtEpochMillis - now
            ((diff + 999L) / 1000L).toInt().coerceAtLeast(0)
        }
        WorkoutClockState(
            elapsedSessionSeconds = elapsedSec,
            restRemainingSeconds = restRemaining,
            focusRemainingSeconds = focusRemaining,
            showFocusOverlay = state.restTimer.expiredUnacknowledged &&
                state.restTimer.focusExpiresAtEpochMillis > 0L &&
                focusRemaining > 0
        )
    }.distinctUntilChanged().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = WorkoutClockState()
    )

    init {
        viewModelScope.launch {
            if (initialSessionId != null) {
                _sessionId.value = initialSessionId
            } else if (initialProgramId != null) {
                val startedId = withContext(Dispatchers.IO) {
                    if (isBuildMode) {
                        repository.startOrResumeBuildWorkoutSession(initialProgramId)
                    } else {
                        repository.startOrResumeSessionForProgram(initialProgramId)
                    }
                }
                _sessionId.value = startedId
            }
        }
        viewModelScope.launch {
            combine(
                sessionFlow.filterNotNull(),
                restTimerController.pendingReturnRestCard.filterNotNull()
            ) { session, target ->
                session to target
            }.collect { (session, target) ->
                val (targetSessionId, targetRestCardId) = target
                if (session.id != targetSessionId) return@collect
                val cardIndex = session.cards.indexOfFirst { card ->
                    card is WorkoutCard.RestCard && card.restItem.id == targetRestCardId
                }
                if (cardIndex >= 0) {
                    val targetKey = session.cards[cardIndex].stableKey
                    ++activeCardKeyWriteSeq
                    _optimisticActiveCardKey.value = session.id to targetKey
                    val seq = ++cardIndexWriteSeq
                    _optimisticCardIndex.value = session.id to cardIndex
                    withContext(Dispatchers.IO) {
                        repository.updateSessionCurrentCardIndex(session.id, cardIndex)
                    }
                    if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to cardIndex)) {
                        _optimisticCardIndex.value = null
                    }
                }
                restTimerController.consumePendingReturnRestCard(targetSessionId, targetRestCardId)
            }
        }
    }

    fun selectCardIndex(index: Int) {
        val session = uiState.value.session ?: return
        if (index !in session.cards.indices) return
        ++activeCardKeyWriteSeq
        _optimisticActiveCardKey.value = null
        val seq = ++cardIndexWriteSeq
        _optimisticCardIndex.value = session.id to index
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateSessionCurrentCardIndex(session.id, index)
            if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to index)) {
                _optimisticCardIndex.value = null
            }
        }
    }

    fun updateSetRecordValues(
        record: SessionSetRecordItem,
        newWeight: Double,
        newReps: Int
    ) {
        pendingActualSetValues[record.id] = newWeight to newReps
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateSetRecord(
                recordId = record.id,
                actualWeight = newWeight,
                actualReps = newReps,
                isCompleted = record.isCompleted || (_optimisticSetCompletions.value[record.id] == true)
            )
            // Keep draft actual values synced safely without blocking UI
            val currentDraft = uiState.value.programBuilderDraft
            if (currentDraft != null) {
                val updated = ProgramBuilderEngine.updateSetActualValues(
                    draft = currentDraft,
                    sessionExerciseId = record.sessionExerciseId,
                    sessionSetId = record.id,
                    actualWeight = newWeight,
                    actualReps = newReps
                )
                repository.saveProgramBuilderDraft(updated)
            }
        }
    }

    /**
     * Called immediately when a card is thrown off the Workout Zone deck.
     * Throwing ALWAYS completes the card (never skips or leaves unfinished),
     * saves live actual values, prevents duplicate completion, updates progress on frame 0,
     * and advances to [nextIndex] without blocking the next gesture.
     */
    fun completeCardOnThrow(
        thrownIndex: Int,
        thrownCard: WorkoutCard,
        nextIndex: Int
    ) {
        val session = uiState.value.session ?: return
        val safeNext = nextIndex.coerceIn(0, session.cards.lastIndex)
        ++activeCardKeyWriteSeq
        _optimisticActiveCardKey.value = null
        val seq = ++cardIndexWriteSeq
        _optimisticCardIndex.value = session.id to safeNext

        when (thrownCard) {
            is WorkoutCard.ExerciseSetCard -> {
                val setId = thrownCard.setRecord.id
                val alreadyDone = thrownCard.setRecord.isCompleted || (_optimisticSetCompletions.value[setId] == true)
                val (actualWeight, actualReps) = pendingActualSetValues[setId]
                    ?: (thrownCard.setRecord.actualWeight to thrownCard.setRecord.actualReps)

                // Guard against duplicate completions during ultra-rapid gestures
                val shouldComplete = !alreadyDone && inFlightSetCompletionIds.add(setId)
                if (shouldComplete) {
                    _optimisticSetCompletions.update { it + (setId to true) }
                }

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        if (shouldComplete) {
                            repository.updateSetRecord(
                                recordId = setId,
                                actualWeight = actualWeight,
                                actualReps = actualReps,
                                isCompleted = true
                            )
                            val otherSetsComplete = thrownCard.allExerciseSets
                                .filter { it.id != setId }
                                .all { it.isCompleted || (_optimisticSetCompletions.value[it.id] == true) }
                            if (otherSetsComplete) {
                                repository.setExerciseCompleted(thrownCard.sessionExercise.id, true)
                            }
                            syncDraftActualIfPresent(thrownCard.sessionExercise.id, setId, actualWeight, actualReps)
                        }
                        repository.updateSessionCurrentCardIndex(session.id, safeNext)
                        if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to safeNext)) {
                            _optimisticCardIndex.value = null
                        }
                        val nextCard = session.cards.getOrNull(safeNext)
                        if (nextCard is WorkoutCard.RestCard && nextCard.restItem.durationSeconds > 0 && shouldComplete) {
                            withContext(Dispatchers.Main) {
                                restTimerController.startRest(
                                    sessionId = session.id,
                                    exerciseLabel = nextCard.restItem.nextLabel,
                                    durationSeconds = nextCard.restItem.durationSeconds,
                                    restCardId = nextCard.restItem.id
                                )
                            }
                        }
                    } finally {
                        if (shouldComplete) {
                            inFlightSetCompletionIds.remove(setId)
                            _optimisticSetCompletions.update { it - setId }
                        }
                    }
                }
            }

            is WorkoutCard.RestCard -> {
                val restId = thrownCard.restItem.id
                restTimerController.skipRest()
                val shouldCompleteRest = !thrownCard.restItem.isCompleted &&
                    !completedRestIdsLocal.contains(restId) &&
                    inFlightRestCompletionIds.add(restId)
                if (shouldCompleteRest) {
                    completedRestIdsLocal.add(restId)
                    _optimisticRestCompletions.update { it + restId }
                }

                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        if (shouldCompleteRest) {
                            repository.markSessionRestCompleted(restId, true)
                        }
                        repository.updateSessionCurrentCardIndex(session.id, safeNext)
                        if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to safeNext)) {
                            _optimisticCardIndex.value = null
                        }
                    } finally {
                        inFlightRestCompletionIds.remove(restId)
                    }
                }
            }
        }
    }

    /**
     * Completes the final card when the user performs a deliberate throw gesture on it
     * while the card rubber-bands back in place at the end of the deck.
     */
    fun completeFinalCardOnThrow(finalIndex: Int, finalCard: WorkoutCard) {
        val session = uiState.value.session ?: return
        completeCardOnThrow(finalIndex, finalCard, session.cards.lastIndex)
    }

    private suspend fun syncDraftActualIfPresent(
        sessionExerciseId: Long,
        sessionSetId: Long,
        actualWeight: Double,
        actualReps: Int
    ) {
        val currentDraft = uiState.value.programBuilderDraft ?: return
        val updatedDraft = ProgramBuilderEngine.updateSetActualValues(
            draft = currentDraft,
            sessionExerciseId = sessionExerciseId,
            sessionSetId = sessionSetId,
            actualWeight = actualWeight,
            actualReps = actualReps
        )
        repository.saveProgramBuilderDraft(updatedDraft)
    }

    fun completeSetCardAndAdvance(
        cardIndex: Int,
        card: WorkoutCard.ExerciseSetCard,
        actualWeight: Double,
        actualReps: Int
    ) {
        val session = uiState.value.session ?: return
        val setId = card.setRecord.id
        pendingActualSetValues[setId] = actualWeight to actualReps

        val wasAlreadyCompleted = _optimisticSetCompletions.value[setId] ?: card.setRecord.isCompleted
        val nextCompleted = !wasAlreadyCompleted

        val willAdvance = nextCompleted && cardIndex < session.cards.lastIndex
        val nextIndex = (cardIndex + 1).coerceAtMost(session.cards.lastIndex)
        val seq = if (willAdvance) {
            ++activeCardKeyWriteSeq
            _optimisticActiveCardKey.value = null
            _optimisticCardIndex.value = session.id to nextIndex
            ++cardIndexWriteSeq
        } else {
            cardIndexWriteSeq
        }

        _optimisticSetCompletions.update { it + (setId to nextCompleted) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateSetRecord(
                    recordId = setId,
                    actualWeight = actualWeight,
                    actualReps = actualReps,
                    isCompleted = nextCompleted
                )

                syncDraftActualIfPresent(card.sessionExercise.id, setId, actualWeight, actualReps)

                val otherSetsComplete = card.allExerciseSets
                    .filter { it.id != setId }
                    .all { it.isCompleted || (_optimisticSetCompletions.value[it.id] == true) }
                if (nextCompleted && otherSetsComplete) {
                    repository.setExerciseCompleted(card.sessionExercise.id, true)
                } else if (!nextCompleted) {
                    repository.setExerciseCompleted(card.sessionExercise.id, false)
                }

                if (willAdvance) {
                    repository.updateSessionCurrentCardIndex(session.id, nextIndex)
                    if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to nextIndex)) {
                        _optimisticCardIndex.value = null
                    }
                    val nextCard = session.cards.getOrNull(nextIndex)
                    if (nextCard is WorkoutCard.RestCard && nextCard.restItem.durationSeconds > 0) {
                        withContext(Dispatchers.Main) {
                            restTimerController.startRest(
                                sessionId = session.id,
                                exerciseLabel = nextCard.restItem.nextLabel,
                                durationSeconds = nextCard.restItem.durationSeconds,
                                restCardId = nextCard.restItem.id
                            )
                        }
                    }
                }
            } finally {
                _optimisticSetCompletions.update { it - setId }
            }
        }
    }

    // ---- Special Workout Zone Mode: Build While Working Out Actions ----

    fun addExerciseToBuildWorkout(
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        jumpToNewExercise: Boolean = false,
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        val session = uiState.value.session ?: run {
            val err = IllegalStateException("No active workout session found.")
            _builderMessage.value = err.message
            onResult?.invoke(Result.failure(err))
            return
        }
        if (exerciseName.trim().isEmpty()) {
            val err = IllegalStateException("Could not add exercise. Please check the name and try again.")
            _builderMessage.value = err.message
            onResult?.invoke(Result.failure(err))
            return
        }
        if (!inFlightAddBuildItem.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            var lockReleased = false
            fun releaseLock() {
                if (!lockReleased) {
                    lockReleased = true
                    inFlightAddBuildItem.set(false)
                }
            }
            try {
                val added = repository.addExerciseToBuildSessionWithResult(
                    sessionId = session.id,
                    exerciseName = exerciseName,
                    muscleGroup = muscleGroup,
                    isDropset = isDropset,
                    sets = sets,
                    machineSettings = machineSettings,
                    dropsetStages = dropsetStages,
                    autoRestBetweenSets = autoRestBetweenSets,
                    autoRestDurationSeconds = autoRestDurationSeconds,
                    selectNewCard = jumpToNewExercise
                )
                if (added == null) {
                    releaseLock()
                    val err = IllegalStateException("Could not add exercise. Please check the name and try again.")
                    _builderMessage.value = err.message
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.failure(err))
                    }
                    return@launch
                }
                _builderMessage.value = null
                if (jumpToNewExercise) {
                    val keySeq = ++activeCardKeyWriteSeq
                    ++cardIndexWriteSeq
                    _optimisticCardIndex.value = null
                    _optimisticActiveCardKey.value = session.id to added.stableKey
                    releaseLock()
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.success(added.stableKey))
                    }
                    // Keep the stable-key override locked until Room emits the matching active card
                    withTimeoutOrNull(1_500L) {
                        sessionFlow.first { s ->
                            s != null && s.id == session.id &&
                                s.cards.getOrNull(s.currentExerciseIndex)?.stableKey == added.stableKey
                        }
                    }
                    if (activeCardKeyWriteSeq == keySeq &&
                        _optimisticActiveCardKey.value == (session.id to added.stableKey)
                    ) {
                        _optimisticActiveCardKey.value = null
                    }
                } else {
                    releaseLock()
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.success(added.stableKey))
                    }
                }
            } catch (t: Throwable) {
                releaseLock()
                val msg = t.message?.takeIf { it.isNotBlank() }
                    ?: "Failed to add exercise. Your existing workout sequence is unchanged."
                _builderMessage.value = msg
                withContext(Dispatchers.Main) {
                    onResult?.invoke(Result.failure(t))
                }
            } finally {
                releaseLock()
            }
        }
    }

    fun addRestToBuildWorkout(
        durationSeconds: Int,
        insertAfterCardIndex: Int?,
        jumpToRestCard: Boolean = false,
        onResult: ((Result<String>) -> Unit)? = null
    ) {
        val session = uiState.value.session ?: run {
            val err = IllegalStateException("No active workout session found.")
            _builderMessage.value = err.message
            onResult?.invoke(Result.failure(err))
            return
        }
        if (!inFlightAddBuildItem.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            var lockReleased = false
            fun releaseLock() {
                if (!lockReleased) {
                    lockReleased = true
                    inFlightAddBuildItem.set(false)
                }
            }
            try {
                val added = repository.addRestCardToBuildSessionWithResult(
                    sessionId = session.id,
                    durationSeconds = durationSeconds,
                    insertAfterCardIndex = insertAfterCardIndex,
                    selectNewCard = jumpToRestCard
                )
                if (added == null) {
                    releaseLock()
                    val err = IllegalStateException("Could not add rest card. Please try again.")
                    _builderMessage.value = err.message
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.failure(err))
                    }
                    return@launch
                }
                _builderMessage.value = null
                if (jumpToRestCard) {
                    val keySeq = ++activeCardKeyWriteSeq
                    ++cardIndexWriteSeq
                    _optimisticCardIndex.value = null
                    _optimisticActiveCardKey.value = session.id to added.stableKey
                    releaseLock()
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.success(added.stableKey))
                    }
                    withTimeoutOrNull(1_500L) {
                        sessionFlow.first { s ->
                            s != null && s.id == session.id &&
                                s.cards.getOrNull(s.currentExerciseIndex)?.stableKey == added.stableKey
                        }
                    }
                    if (activeCardKeyWriteSeq == keySeq &&
                        _optimisticActiveCardKey.value == (session.id to added.stableKey)
                    ) {
                        _optimisticActiveCardKey.value = null
                    }
                } else {
                    releaseLock()
                    withContext(Dispatchers.Main) {
                        onResult?.invoke(Result.success(added.stableKey))
                    }
                }
            } catch (t: Throwable) {
                releaseLock()
                val msg = t.message?.takeIf { it.isNotBlank() }
                    ?: "Failed to add rest card. Your existing workout sequence is unchanged."
                _builderMessage.value = msg
                withContext(Dispatchers.Main) {
                    onResult?.invoke(Result.failure(t))
                }
            } finally {
                releaseLock()
            }
        }
    }

    fun deleteExerciseFromBuildWorkout(
        sessionExerciseId: Long,
        onDeleted: (exerciseName: String, hadCompletedSets: Boolean) -> Unit = { _, _ -> }
    ) {
        val session = uiState.value.session ?: return
        val targetExercise = session.exercises.firstOrNull { it.id == sessionExerciseId } ?: return
        val hadCompletedSets = targetExercise.sets.any { it.isCompleted }
        val activeRestCardId = uiState.value.restTimer.restCardId

        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                repository.removeExerciseFromBuildSession(session.id, sessionExerciseId)
            } ?: return@launch

            lastDeletedBuildExercise = snapshot
            ++activeCardKeyWriteSeq
            _optimisticActiveCardKey.value = null
            _optimisticCardIndex.value = null
            if (activeRestCardId != null && snapshot.removedAutoRests.any { it.id == activeRestCardId }) {
                restTimerController.skipRest()
            }
            onDeleted(snapshot.exercise.exerciseName, hadCompletedSets)
        }
    }

    fun undoLastDeletedBuildExercise(onRestored: (exerciseName: String) -> Unit = {}) {
        val snapshot = lastDeletedBuildExercise ?: return
        lastDeletedBuildExercise = null
        viewModelScope.launch {
            val restored = withContext(Dispatchers.IO) {
                repository.restoreDeletedBuildExercise(snapshot)
            }
            if (restored) {
                _optimisticCardIndex.value = null
                onRestored(snapshot.exercise.exerciseName)
            }
        }
    }

    fun updateRestInBuildWorkout(
        restId: Long,
        durationSeconds: Int,
        targetAfterCardIndex: Int? = null
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateRestCardInBuildSession(
                sessionId = session.id,
                restId = restId,
                durationSeconds = durationSeconds,
                targetAfterCardIndex = targetAfterCardIndex
            )
        }
    }

    fun removeRestInBuildWorkout(restId: Long) {
        val session = uiState.value.session ?: return
        restTimerController.skipRest()
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeRestCardInBuildSession(session.id, restId)
            ++activeCardKeyWriteSeq
            _optimisticActiveCardKey.value = null
            _optimisticCardIndex.value = null
        }
    }

    fun updateExerciseInBuildWorkout(
        sessionExerciseId: Long,
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateExerciseInBuildSession(
                sessionId = session.id,
                sessionExerciseId = sessionExerciseId,
                exerciseName = exerciseName,
                muscleGroup = muscleGroup,
                isDropset = isDropset,
                sets = sets,
                machineSettings = machineSettings,
                dropsetStages = dropsetStages,
                autoRestBetweenSets = autoRestBetweenSets,
                autoRestDurationSeconds = autoRestDurationSeconds,
                autoRestModified = autoRestModified
            )
            _optimisticCardIndex.value = null
        }
    }

    fun updateBuildSetPlan(
        sessionExerciseId: Long,
        setIndex: Int,
        plannedWeight: Double,
        plannedReps: Int
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateBuildSessionSetPlan(
                sessionId = session.id,
                sessionExerciseId = sessionExerciseId,
                setIndex = setIndex,
                plannedWeight = plannedWeight,
                plannedReps = plannedReps
            )
        }
    }

    fun addSetToBuildExercise(sessionExerciseId: Long) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.addSetToBuildSessionExercise(session.id, sessionExerciseId)
            _optimisticCardIndex.value = null
        }
    }

    fun removeSetFromBuildExercise(sessionExerciseId: Long, setIndex: Int) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeSetFromBuildSessionExercise(session.id, sessionExerciseId, setIndex)
            _optimisticCardIndex.value = null
        }
    }

    fun reorderBuildTopLevelBlocks(draggedBlockKey: String, targetGapIndex: Int) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderBuildSessionTopLevelBlocks(session.id, draggedBlockKey, targetGapIndex)
            _optimisticCardIndex.value = null
        }
    }

    fun reorderBuildSupersetMembers(
        groupId: String,
        draggedExerciseId: Long,
        targetSlotIndex: Int
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderBuildSessionSupersetMembers(
                sessionId = session.id,
                groupId = groupId,
                draggedExerciseId = draggedExerciseId,
                targetSlotIndex = targetSlotIndex
            )
            _optimisticCardIndex.value = null
        }
    }

    fun moveRestBetweenSetsInBuildWorkout(
        restId: Long,
        targetExerciseId: Long,
        afterSetIndex: Int
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.moveRestBetweenSetsInBuildSession(
                sessionId = session.id,
                restId = restId,
                targetExerciseId = targetExerciseId,
                afterSetIndex = afterSetIndex
            )
            _optimisticCardIndex.value = null
        }
    }

    fun moveRestToTopLevelGapInBuildWorkout(
        restId: Long,
        targetGapIndex: Int
    ) {
        val session = uiState.value.session ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.moveRestToTopLevelGapInBuildSession(
                sessionId = session.id,
                restId = restId,
                targetGapIndex = targetGapIndex
            )
            _optimisticCardIndex.value = null
        }
    }

    fun updateBuildSessionProgramName(name: String) {
        val sessionId = uiState.value.session?.id ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateBuildSessionProgramName(sessionId, name)
        }
    }

    /**
     * Assembles the completed workout sequence into the Review & Confirmation screen.
     * Goes straight to REVIEW reliably with clear error feedback if assembly ever fails.
     */
    fun confirmSaveAndFinishBuildWorkout() {
        val session = uiState.value.session ?: return
        if (session.exercises.isEmpty()) {
            _builderMessage.value = "Add at least one exercise before saving."
            return
        }
        if (_isPreparingReview.value) return
        _isPreparingReview.value = true
        _builderMessage.value = null
        restTimerController.skipRest()

        viewModelScope.launch {
            try {
                val assembled = withContext(Dispatchers.IO) {
                    repository.enterBuildReviewStage(session.id)
                }
                if (assembled == null) {
                    _builderMessage.value = "Could not prepare workout review. Please try again."
                } else {
                    _builderStageOverride.value = BuildWorkoutStage.REVIEW
                }
            } catch (t: Throwable) {
                _builderMessage.value = t.message?.takeIf { it.isNotBlank() }
                    ?: "Could not prepare workout review. Your data is safe—please retry."
            } finally {
                _isPreparingReview.value = false
            }
        }
    }

    fun completeDeckFlipToReview() {
        val sessionId = uiState.value.session?.id ?: return
        _builderStageOverride.value = BuildWorkoutStage.REVIEW
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBuildStage(sessionId, BuildWorkoutStage.REVIEW)
        }
    }

    fun returnToTrainingFromReview() {
        val sessionId = uiState.value.session?.id ?: return
        _builderStageOverride.value = BuildWorkoutStage.TRAINING
        viewModelScope.launch(Dispatchers.IO) {
            repository.setBuildStage(sessionId, BuildWorkoutStage.TRAINING)
        }
    }

    // ---- Program Review & Editing Screen Actions ----

    fun renameProgramBuilder(name: String) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.renameDraft(draft, name))
        }
    }

    fun toggleBuilderUseActualAsPlan(enabled: Boolean) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.toggleUseActualAsPlan(draft, enabled))
        }
    }

    fun addReviewExercise(
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int
    ) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.addPlannedExerciseToDraft(
                    draft = draft,
                    exerciseName = exerciseName,
                    muscleGroup = muscleGroup,
                    isDropset = isDropset,
                    sets = sets,
                    machineSettings = machineSettings,
                    dropsetStages = dropsetStages,
                    autoRestBetweenSets = autoRestBetweenSets,
                    autoRestDurationSeconds = autoRestDurationSeconds
                )
            )
        }
    }

    fun updateReviewExercise(
        entryId: String,
        exerciseName: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean
    ) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.updateExerciseInDraft(
                    draft = draft,
                    entryId = entryId,
                    exerciseName = exerciseName,
                    muscleGroup = muscleGroup,
                    isDropset = isDropset,
                    sets = sets,
                    machineSettings = machineSettings,
                    dropsetStages = dropsetStages,
                    autoRestBetweenSets = autoRestBetweenSets,
                    autoRestDurationSeconds = autoRestDurationSeconds,
                    autoRestModified = autoRestModified
                )
            )
        }
    }

    fun removeReviewExercise(entryId: String) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.removeExerciseFromDraft(draft, entryId))
        }
    }

    fun moveReviewExercise(entryId: String, delta: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.moveExerciseInDraft(draft, entryId, delta))
        }
    }

    fun groupReviewSuperset(selectedEntryIds: Set<String>) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.groupSupersetInDraft(draft, selectedEntryIds))
        }
    }

    fun ungroupReviewSuperset(supersetGroupId: String) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(ProgramBuilderEngine.ungroupSupersetInDraft(draft, supersetGroupId))
        }
    }

    fun addReviewBetweenSetRest(entryId: String, setIndex: Int, durationSeconds: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.addBetweenSetRestInDraft(draft, entryId, setIndex, durationSeconds)
            )
        }
    }

    fun updateReviewBetweenSetRest(entryId: String, setIndex: Int, restIndex: Int, durationSeconds: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.updateBetweenSetRestInDraft(draft, entryId, setIndex, restIndex, durationSeconds)
            )
        }
    }

    fun removeReviewBetweenSetRest(entryId: String, setIndex: Int, restIndex: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.removeBetweenSetRestInDraft(draft, entryId, setIndex, restIndex)
            )
        }
    }

    fun addBuilderStandaloneRest(afterEntryId: String?, durationSeconds: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.addStandaloneRest(draft, afterEntryId, durationSeconds)
            )
        }
    }

    fun updateBuilderStandaloneRestDuration(entryId: String, durationSeconds: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.updateStandaloneRestDuration(draft, entryId, durationSeconds)
            )
        }
    }

    fun moveBuilderStandaloneRest(entryId: String, delta: Int) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.moveStandaloneRest(draft, entryId, delta)
            )
        }
    }

    fun removeBuilderStandaloneRest(entryId: String) {
        val draft = uiState.value.programBuilderDraft ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveProgramBuilderDraft(
                ProgramBuilderEngine.removeStandaloneRest(draft, entryId)
            )
        }
    }

    fun finalConfirmBuildWorkout() {
        val session = uiState.value.session ?: return
        val draft = uiState.value.programBuilderDraft
        if (draft != null && draft.exerciseEntries.isEmpty()) {
            _builderMessage.value = "Add at least one exercise before saving your workout and program."
            return
        }
        if (_isFinalizingBuild.value) return
        _isFinalizingBuild.value = true
        _builderMessage.value = null
        restTimerController.skipRest()

        viewModelScope.launch {
            try {
                val (summary, recap) = withContext(Dispatchers.IO) {
                    val savedSummary = repository.finalizeBuildWorkoutSession(session.id)
                        ?: error("Workout session could not be finalized.")
                    val builtRecap = repository.buildWorkoutRecap(session.id)
                    savedSummary to builtRecap
                }
                _completedRecap.value = recap
                _completedSummary.value = summary
            } catch (t: Throwable) {
                _builderMessage.value = t.message?.takeIf { it.isNotBlank() }
                    ?: "Failed to save workout and program. Your data is preserved—please retry."
            } finally {
                _isFinalizingBuild.value = false
            }
        }
    }

    fun dismissBuilderMessage() {
        _builderMessage.value = null
    }

    fun startRestForCard(card: WorkoutCard.RestCard) {
        val session = uiState.value.session ?: return
        if (card.restItem.durationSeconds <= 0) return
        restTimerController.startRest(
            sessionId = session.id,
            exerciseLabel = card.restItem.nextLabel,
            durationSeconds = card.restItem.durationSeconds,
            restCardId = card.restItem.id
        )
    }

    fun skipRestCardAndAdvance(cardIndex: Int, card: WorkoutCard.RestCard) {
        val session = uiState.value.session ?: return
        restTimerController.skipRest()
        val willAdvance = cardIndex < session.cards.lastIndex
        val nextIdx = (cardIndex + 1).coerceAtMost(session.cards.lastIndex)
        val seq = if (willAdvance) {
            ++activeCardKeyWriteSeq
            _optimisticActiveCardKey.value = null
            _optimisticCardIndex.value = session.id to nextIdx
            ++cardIndexWriteSeq
        } else {
            cardIndexWriteSeq
        }
        completedRestIdsLocal.add(card.restItem.id)
        _optimisticRestCompletions.update { it + card.restItem.id }
        viewModelScope.launch(Dispatchers.IO) {
            repository.markSessionRestCompleted(card.restItem.id, true)
            if (willAdvance) {
                repository.updateSessionCurrentCardIndex(session.id, nextIdx)
                if (cardIndexWriteSeq == seq && _optimisticCardIndex.value == (session.id to nextIdx)) {
                    _optimisticCardIndex.value = null
                }
            }
        }
    }

    fun pauseRest() = restTimerController.pauseRest()
    fun resumeRest() = restTimerController.resumeRest()
    fun addRestTime(seconds: Int) = restTimerController.addTime(seconds)
    fun skipActiveRestOnly() = restTimerController.skipRest()
    fun toggleMute() = restTimerController.toggleMute()
    fun muteAlarm() = restTimerController.muteAlarm()
    fun dismissFocusOverlay() = restTimerController.dismissFocusOverlay()

    fun finishWorkout() {
        val sessionId = uiState.value.session?.id ?: return
        restTimerController.skipRest()
        viewModelScope.launch {
            val (summary, recap) = withContext(Dispatchers.IO) {
                val savedSummary = repository.completeSession(sessionId)
                val builtRecap = repository.buildWorkoutRecap(sessionId)
                savedSummary to builtRecap
            }
            _completedRecap.value = recap
            _completedSummary.value = summary
        }
    }

    fun discardWorkout(onDiscarded: () -> Unit) {
        val sessionId = uiState.value.session?.id
        restTimerController.skipRest()
        viewModelScope.launch {
            if (sessionId != null) {
                withContext(Dispatchers.IO) {
                    repository.discardActiveSession(sessionId)
                }
            }
            onDiscarded()
        }
    }

    class Factory(
        private val programId: Long?,
        private val sessionId: Long?,
        private val repository: WorkoutRepository,
        private val restTimerController: RestTimerController,
        private val isBuildMode: Boolean = false
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WorkoutZoneViewModel(
                initialProgramId = programId,
                initialSessionId = sessionId,
                repository = repository,
                restTimerController = restTimerController,
                isBuildMode = isBuildMode
            ) as T
        }
    }
}

private data class OptimisticOverlayState(
    val cardIndex: Pair<Long, Int>?,
    val activeCardKey: Pair<Long, String>?,
    val setCompletions: Map<Long, Boolean>,
    val restCompletions: Set<Long>,
    val stageOverride: BuildWorkoutStage?,
    val isPreparingReview: Boolean
)
