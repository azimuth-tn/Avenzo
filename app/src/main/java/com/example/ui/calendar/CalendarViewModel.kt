package com.example.ui.calendar

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ProgramSnapshot
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.CalendarDate
import com.example.domain.CalendarDayIndicatorStatus
import com.example.domain.CalendarViewMode
import com.example.domain.ClipboardMode
import com.example.domain.ClipboardProgram
import com.example.domain.MAX_PROGRAMS_PER_DAY
import com.example.domain.ProgramScheduleStatus
import com.example.domain.ProgramSummary
import com.example.domain.UserSettings
import com.example.domain.WorkoutSessionDetail
import com.example.domain.WorkoutSessionSummary
import com.example.ui.components.NoticeTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface CalendarUndoAction {
    data class RestoreDeleted(val snapshot: ProgramSnapshot) : CalendarUndoAction
    data class RevertMove(
        val programId: Long,
        val originalDate: CalendarDate,
        val originalSortOrder: Int,
        val programName: String
    ) : CalendarUndoAction
}

data class CalendarMessage(
    val text: String,
    val hasUndo: Boolean = false,
    val tone: NoticeTone = NoticeTone.INFO
)

@Immutable
data class CalendarUiState(
    val selectedDate: CalendarDate = CalendarDate.today(),
    val visibleMonthDate: CalendarDate = CalendarDate.today().firstOfMonth(),
    val viewMode: CalendarViewMode = CalendarViewMode.DAY,
    val programsByDate: Map<CalendarDate, List<ProgramSummary>> = emptyMap(),
    val savedTemplates: List<ProgramSummary> = emptyList(),
    val clipboard: ClipboardProgram? = null,
    val activeSession: WorkoutSessionDetail? = null,
    val completedSessionsByDate: Map<CalendarDate, List<WorkoutSessionSummary>> = emptyMap(),
    val completedProgramIds: Set<Long> = emptySet(),
    val dayStatusDotsByDate: Map<CalendarDate, List<CalendarDayIndicatorStatus>> = emptyMap(),
    val weightUnit: String = "kg",
    val today: CalendarDate = CalendarDate.today()
) {
    fun statusForProgram(program: ProgramSummary): ProgramScheduleStatus = when {
        activeSession?.sourceProgramId == program.id -> ProgramScheduleStatus.IN_PROGRESS
        completedProgramIds.contains(program.id) -> ProgramScheduleStatus.COMPLETED
        program.date.epochDay < today.epochDay -> ProgramScheduleStatus.MISSED
        else -> ProgramScheduleStatus.PLANNED
    }

    fun dayStatusDots(date: CalendarDate): List<CalendarDayIndicatorStatus> =
        dayStatusDotsByDate[date].orEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val repository: WorkoutRepository
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(CalendarDate.today())
    private val _visibleMonthDate = MutableStateFlow(CalendarDate.today().firstOfMonth())
    private val _viewMode = MutableStateFlow(CalendarViewMode.DAY)
    private val _clipboard = MutableStateFlow<ClipboardProgram?>(null)

    private var pendingUndo: CalendarUndoAction? = null
    private val actionMutex = Mutex()

    private val _messages = MutableSharedFlow<CalendarMessage>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val messages = _messages.asSharedFlow()

    private val programsInWindow = combine(_selectedDate, _visibleMonthDate) { selected, month ->
        val anchor = if (month.year == selected.year && month.month == selected.month) selected else month
        val start = anchor.firstOfMonth().minusDays(21)
        val end = anchor.firstOfMonth().plusMonths(1).plusDays(21)
        start to end
    }.distinctUntilChanged().flatMapLatest { (start, end) ->
        repository.observeProgramsInRange(start, end)
    }

    private data class DerivedCalendarData(
        val programs: Map<CalendarDate, List<ProgramSummary>>,
        val templates: List<ProgramSummary>,
        val activeSession: WorkoutSessionDetail?,
        val completedByDate: Map<CalendarDate, List<WorkoutSessionSummary>>,
        val completedProgramIds: Set<Long>,
        val dayStatusDotsByDate: Map<CalendarDate, List<CalendarDayIndicatorStatus>>,
        val settings: UserSettings,
        val today: CalendarDate
    )

    private val derivedCalendarData = combine(
        programsInWindow,
        repository.observeSavedProgramTemplates(),
        repository.observeActiveSession(),
        repository.observeCompletedSessionSummaries(),
        repository.preferences.userSettings
    ) { programs, templates, activeSession, completedSessions, settings ->
        val today = CalendarDate.today()
        val completedByDate = completedSessions.groupBy { it.completedDate }
        val completedProgramIds = completedSessions.mapNotNull { it.sourceProgramId }.toSet()
        val activeSourceProgramId = activeSession?.sourceProgramId

        val allDotDates = HashSet<CalendarDate>(programs.size + completedByDate.size)
        allDotDates.addAll(programs.keys)
        allDotDates.addAll(completedByDate.keys)
        val dayStatusDotsByDate = HashMap<CalendarDate, List<CalendarDayIndicatorStatus>>(allDotDates.size)
        for (date in allDotDates) {
            val scheduled = programs[date].orEmpty()
            val dots = ArrayList<CalendarDayIndicatorStatus>(MAX_PROGRAMS_PER_DAY)
            for (program in scheduled) {
                if (dots.size >= MAX_PROGRAMS_PER_DAY) break
                val status = when {
                    activeSourceProgramId == program.id -> CalendarDayIndicatorStatus.PLANNED
                    completedProgramIds.contains(program.id) -> CalendarDayIndicatorStatus.COMPLETED
                    program.date.epochDay < today.epochDay -> CalendarDayIndicatorStatus.MISSED
                    else -> CalendarDayIndicatorStatus.PLANNED
                }
                dots.add(status)
            }
            if (dots.size < MAX_PROGRAMS_PER_DAY) {
                val loggedOnDate = completedByDate[date].orEmpty()
                for (session in loggedOnDate) {
                    if (dots.size >= MAX_PROGRAMS_PER_DAY) break
                    val srcId = session.sourceProgramId
                    if (srcId == null || scheduled.none { it.id == srcId }) {
                        dots.add(CalendarDayIndicatorStatus.COMPLETED)
                    }
                }
            }
            dayStatusDotsByDate[date] = dots
        }

        DerivedCalendarData(
            programs = programs,
            templates = templates,
            activeSession = activeSession,
            completedByDate = completedByDate,
            completedProgramIds = completedProgramIds,
            dayStatusDotsByDate = dayStatusDotsByDate,
            settings = settings,
            today = today
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<CalendarUiState> = combine(
        _selectedDate,
        _visibleMonthDate,
        _viewMode,
        _clipboard,
        derivedCalendarData
    ) { selected, visibleMonth, mode, clip, data ->
        CalendarUiState(
            selectedDate = selected,
            visibleMonthDate = visibleMonth,
            viewMode = mode,
            programsByDate = data.programs,
            savedTemplates = data.templates,
            clipboard = clip,
            activeSession = data.activeSession,
            completedSessionsByDate = data.completedByDate,
            completedProgramIds = data.completedProgramIds,
            dayStatusDotsByDate = data.dayStatusDotsByDate,
            weightUnit = data.settings.weightUnit,
            today = data.today
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000),
        initialValue = CalendarUiState()
    )

    fun selectDate(date: CalendarDate) {
        _selectedDate.value = date
        _visibleMonthDate.value = date.firstOfMonth()
    }

    fun setViewMode(mode: CalendarViewMode) {
        _viewMode.value = mode
        _visibleMonthDate.value = _selectedDate.value.firstOfMonth()
    }

    fun navigatePrevious() {
        when (_viewMode.value) {
            CalendarViewMode.DAY -> selectDate(_selectedDate.value.minusDays(1))
            CalendarViewMode.WEEK -> selectDate(_selectedDate.value.minusDays(7))
            CalendarViewMode.MONTH -> {
                val prevMonth = _visibleMonthDate.value.plusMonths(-1)
                _visibleMonthDate.value = prevMonth
                // Keep selected date inside the newly viewed month while preserving day-of-month where possible
                val maxDay = prevMonth.lengthOfMonth()
                val targetDay = _selectedDate.value.dayOfMonth.coerceAtMost(maxDay)
                _selectedDate.value = CalendarDate.of(prevMonth.year, prevMonth.month, targetDay)
            }
        }
    }

    fun navigateNext() {
        when (_viewMode.value) {
            CalendarViewMode.DAY -> selectDate(_selectedDate.value.plusDays(1))
            CalendarViewMode.WEEK -> selectDate(_selectedDate.value.plusDays(7))
            CalendarViewMode.MONTH -> {
                val nextMonth = _visibleMonthDate.value.plusMonths(1)
                _visibleMonthDate.value = nextMonth
                val maxDay = nextMonth.lengthOfMonth()
                val targetDay = _selectedDate.value.dayOfMonth.coerceAtMost(maxDay)
                _selectedDate.value = CalendarDate.of(nextMonth.year, nextMonth.month, targetDay)
            }
        }
    }

    fun jumpToToday() {
        selectDate(CalendarDate.today())
    }

    fun createProgram(date: CalendarDate, name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            when (val res = repository.createProgram(date, name)) {
                is ScheduleActionResult.Success -> onCreated(res.programId)
                is ScheduleActionResult.DailyLimitReached -> {
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "${date.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                            tone = NoticeTone.WARNING
                        )
                    )
                }
                is ScheduleActionResult.NotFound -> Unit
            }
        }
    }

    fun scheduleSavedTemplate(template: ProgramSummary, date: CalendarDate) {
        viewModelScope.launch {
            when (val res = repository.scheduleSavedTemplateToDate(template.id, date)) {
                is ScheduleActionResult.Success -> {
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "Added \"${template.name}\" to ${date.formatRelativeOrShort()}",
                            tone = NoticeTone.SUCCESS
                        )
                    )
                }
                is ScheduleActionResult.DailyLimitReached -> {
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "${date.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                            tone = NoticeTone.WARNING
                        )
                    )
                }
                is ScheduleActionResult.NotFound -> {
                    _messages.tryEmit(CalendarMessage(text = res.message, tone = NoticeTone.ERROR))
                }
            }
        }
    }

    fun moveProgram(program: ProgramSummary, targetDate: CalendarDate, targetIndex: Int? = null) {
        if (program.date == targetDate && targetIndex == null) return
        viewModelScope.launch {
            actionMutex.withLock {
                val originalDate = program.date
                val originalOrder = program.sortOrder
                when (val res = repository.moveProgramToDate(program.id, targetDate, targetIndex)) {
                    is ScheduleActionResult.Success -> {
                        if (originalDate != targetDate) {
                            pendingUndo = CalendarUndoAction.RevertMove(
                                programId = program.id,
                                originalDate = originalDate,
                                originalSortOrder = originalOrder,
                                programName = program.name
                            )
                            _messages.tryEmit(
                                CalendarMessage(
                                    text = "Moved \"${program.name}\" to ${targetDate.formatRelativeOrShort()}",
                                    hasUndo = true,
                                    tone = NoticeTone.SUCCESS
                                )
                            )
                        }
                    }
                    is ScheduleActionResult.DailyLimitReached -> {
                        _messages.tryEmit(
                            CalendarMessage(
                                text = "Daily limit reached on ${targetDate.formatShortDate()} ($MAX_PROGRAMS_PER_DAY/$MAX_PROGRAMS_PER_DAY).",
                                tone = NoticeTone.WARNING
                            )
                        )
                    }
                    is ScheduleActionResult.NotFound -> {
                        _messages.tryEmit(CalendarMessage(text = res.message, tone = NoticeTone.ERROR))
                    }
                }
            }
        }
    }

    fun copyProgram(program: ProgramSummary) {
        _clipboard.value = ClipboardProgram(
            programId = program.id,
            programName = program.name,
            mode = ClipboardMode.COPY
        )
        _messages.tryEmit(
            CalendarMessage(
                text = "Copied \"${program.name}\" — pick any date to paste",
                tone = NoticeTone.INFO
            )
        )
    }

    fun cutProgram(program: ProgramSummary) {
        _clipboard.value = ClipboardProgram(
            programId = program.id,
            programName = program.name,
            mode = ClipboardMode.CUT
        )
        _messages.tryEmit(
            CalendarMessage(
                text = "Ready to move \"${program.name}\" — tap Paste on any date",
                tone = NoticeTone.INFO
            )
        )
    }

    fun clearClipboard() {
        _clipboard.value = null
    }

    fun pasteClipboard(targetDate: CalendarDate) {
        val clip = _clipboard.value ?: return
        viewModelScope.launch {
            when (clip.mode) {
                ClipboardMode.COPY -> {
                    when (val res = repository.duplicateOrPasteProgram(clip.programId, targetDate, "(Copy)")) {
                        is ScheduleActionResult.Success -> {
                            _messages.tryEmit(
                                CalendarMessage(
                                    text = "Pasted \"${clip.programName}\" to ${targetDate.formatRelativeOrShort()}",
                                    tone = NoticeTone.SUCCESS
                                )
                            )
                        }
                        is ScheduleActionResult.DailyLimitReached -> {
                            _messages.tryEmit(
                                CalendarMessage(
                                    text = "${targetDate.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                                    tone = NoticeTone.WARNING
                                )
                            )
                        }
                        is ScheduleActionResult.NotFound -> {
                            _clipboard.value = null
                            _messages.tryEmit(CalendarMessage(text = res.message, tone = NoticeTone.ERROR))
                        }
                    }
                }
                ClipboardMode.CUT -> {
                    val snapshot = repository.getProgramSnapshot(clip.programId)
                    if (snapshot == null) {
                        _clipboard.value = null
                        _messages.tryEmit(
                            CalendarMessage(
                                text = "Original program is no longer available.",
                                tone = NoticeTone.ERROR
                            )
                        )
                        return@launch
                    }
                    val origDate = CalendarDate(snapshot.program.dateEpochDay)
                    if (origDate == targetDate) {
                        _clipboard.value = null
                        _messages.tryEmit(
                            CalendarMessage(
                                text = "\"${clip.programName}\" is already on ${targetDate.formatRelativeOrShort()}.",
                                tone = NoticeTone.INFO
                            )
                        )
                        return@launch
                    }
                    actionMutex.withLock {
                        when (val res = repository.moveProgramToDate(clip.programId, targetDate)) {
                            is ScheduleActionResult.Success -> {
                                _clipboard.value = null
                                pendingUndo = CalendarUndoAction.RevertMove(
                                    programId = clip.programId,
                                    originalDate = origDate,
                                    originalSortOrder = snapshot.program.sortOrder,
                                    programName = clip.programName
                                )
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Moved \"${clip.programName}\" to ${targetDate.formatRelativeOrShort()}",
                                        hasUndo = true,
                                        tone = NoticeTone.SUCCESS
                                    )
                                )
                            }
                            is ScheduleActionResult.DailyLimitReached -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "${targetDate.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                                        tone = NoticeTone.WARNING
                                    )
                                )
                            }
                            is ScheduleActionResult.NotFound -> {
                                _clipboard.value = null
                                _messages.tryEmit(CalendarMessage(text = res.message, tone = NoticeTone.ERROR))
                            }
                        }
                    }
                }
            }
        }
    }

    fun duplicateProgram(program: ProgramSummary) {
        viewModelScope.launch {
            when (repository.duplicateOrPasteProgram(program.id, program.date, "(Copy)")) {
                is ScheduleActionResult.Success -> {
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "Duplicated \"${program.name}\"",
                            tone = NoticeTone.SUCCESS
                        )
                    )
                }
                is ScheduleActionResult.DailyLimitReached -> {
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "${program.date.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                            tone = NoticeTone.WARNING
                        )
                    )
                }
                is ScheduleActionResult.NotFound -> Unit
            }
        }
    }

    fun deleteProgram(program: ProgramSummary) {
        viewModelScope.launch {
            actionMutex.withLock {
                val snapshot = repository.deleteProgram(program.id)
                if (snapshot != null) {
                    if (_clipboard.value?.programId == program.id) {
                        _clipboard.value = null
                    }
                    pendingUndo = CalendarUndoAction.RestoreDeleted(snapshot)
                    _messages.tryEmit(
                        CalendarMessage(
                            text = "Removed \"${program.name}\"",
                            hasUndo = true,
                            tone = NoticeTone.INFO
                        )
                    )
                }
            }
        }
    }

    fun undoLastAction() {
        viewModelScope.launch {
            actionMutex.withLock {
                val action = pendingUndo ?: return@withLock
                pendingUndo = null
                when (action) {
                    is CalendarUndoAction.RestoreDeleted -> {
                        when (repository.restoreProgramSnapshot(action.snapshot)) {
                            is ScheduleActionResult.Success -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Restored \"${action.snapshot.program.name}\"",
                                        tone = NoticeTone.SUCCESS
                                    )
                                )
                            }
                            is ScheduleActionResult.DailyLimitReached -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Cannot undo: target day already has $MAX_PROGRAMS_PER_DAY programs.",
                                        tone = NoticeTone.WARNING
                                    )
                                )
                            }
                            is ScheduleActionResult.NotFound -> Unit
                        }
                    }
                    is CalendarUndoAction.RevertMove -> {
                        when (repository.moveProgramToDate(action.programId, action.originalDate, action.originalSortOrder)) {
                            is ScheduleActionResult.Success -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Moved \"${action.programName}\" back",
                                        tone = NoticeTone.SUCCESS
                                    )
                                )
                            }
                            is ScheduleActionResult.DailyLimitReached -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Cannot undo: original day now has $MAX_PROGRAMS_PER_DAY programs.",
                                        tone = NoticeTone.WARNING
                                    )
                                )
                            }
                            is ScheduleActionResult.NotFound -> {
                                _messages.tryEmit(
                                    CalendarMessage(
                                        text = "Program no longer exists.",
                                        tone = NoticeTone.ERROR
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    class Factory(private val repository: WorkoutRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CalendarViewModel(repository) as T
        }
    }
}
