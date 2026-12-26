package com.example.ui.programs

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ProgramSnapshot
import com.example.data.repository.ScheduleActionResult
import com.example.data.repository.WorkoutRepository
import com.example.domain.CalendarDate
import com.example.domain.MAX_PROGRAMS_PER_DAY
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
import java.util.Locale

data class SavedProgramsMessage(
    val text: String,
    val hasUndo: Boolean = false,
    val tone: NoticeTone = NoticeTone.INFO
)

@Immutable
data class SavedProgramsUiState(
    val templates: List<ProgramSummary> = emptyList(),
    val filteredTemplates: List<ProgramSummary> = emptyList(),
    val searchQuery: String = "",
    val programsByDate: Map<CalendarDate, List<ProgramSummary>> = emptyMap(),
    val userSettings: UserSettings = UserSettings(),
    val isLoading: Boolean = true
)

class SavedProgramsViewModel(
    private val repository: WorkoutRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private var pendingUndoDelete: ProgramSnapshot? = null
    private val actionMutex = Mutex()

    private val _messages = MutableSharedFlow<SavedProgramsMessage>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val messages = _messages.asSharedFlow()

    private val scheduleWindowStart = CalendarDate.today().minusDays(60)
    private val scheduleWindowEnd = CalendarDate.today().plusDays(180)

    val uiState: StateFlow<SavedProgramsUiState> = combine(
        repository.observeSavedProgramTemplates(),
        _searchQuery,
        repository.observeProgramsInRange(scheduleWindowStart, scheduleWindowEnd),
        repository.preferences.userSettings
    ) { templates, query, byDate, settings ->
        val cleanQuery = query.trim().lowercase(Locale.US)
        val filtered = if (cleanQuery.isEmpty()) {
            templates
        } else {
            templates.filter { t ->
                t.name.lowercase(Locale.US).contains(cleanQuery) ||
                    t.muscleSummary.lowercase(Locale.US).contains(cleanQuery) ||
                    t.exercisePreviewNames.any { it.lowercase(Locale.US).contains(cleanQuery) }
            }
        }
        SavedProgramsUiState(
            templates = templates,
            filteredTemplates = filtered,
            searchQuery = query,
            programsByDate = byDate,
            userSettings = settings,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(30_000),
        initialValue = SavedProgramsUiState()
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun createTemplate(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = repository.createSavedTemplate(name)
            onCreated(id)
        }
    }

    fun renameTemplate(templateId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameProgram(templateId, newName)
            _messages.tryEmit(
                SavedProgramsMessage(
                    text = "Renamed saved program",
                    tone = NoticeTone.SUCCESS
                )
            )
        }
    }

    fun duplicateTemplate(template: ProgramSummary) {
        viewModelScope.launch {
            val newId = repository.duplicateSavedTemplate(template.id)
            if (newId != null) {
                _messages.tryEmit(
                    SavedProgramsMessage(
                        text = "Duplicated \"${template.name}\"",
                        tone = NoticeTone.SUCCESS
                    )
                )
            }
        }
    }

    fun deleteTemplate(template: ProgramSummary) {
        viewModelScope.launch {
            actionMutex.withLock {
                val snapshot = repository.deleteProgram(template.id)
                if (snapshot != null) {
                    pendingUndoDelete = snapshot
                    _messages.tryEmit(
                        SavedProgramsMessage(
                            text = "Removed \"${template.name}\"",
                            hasUndo = true,
                            tone = NoticeTone.INFO
                        )
                    )
                }
            }
        }
    }

    fun undoDeleteTemplate() {
        viewModelScope.launch {
            actionMutex.withLock {
                val snapshot = pendingUndoDelete ?: return@withLock
                pendingUndoDelete = null
                if (repository.restoreProgramSnapshot(snapshot) is ScheduleActionResult.Success) {
                    _messages.tryEmit(
                        SavedProgramsMessage(
                            text = "Restored \"${snapshot.program.name}\"",
                            tone = NoticeTone.SUCCESS
                        )
                    )
                }
            }
        }
    }

    fun scheduleTemplateToDate(template: ProgramSummary, date: CalendarDate) {
        viewModelScope.launch {
            when (repository.scheduleSavedTemplateToDate(template.id, date)) {
                is ScheduleActionResult.Success -> {
                    _messages.tryEmit(
                        SavedProgramsMessage(
                            text = "Scheduled \"${template.name}\" for ${date.formatRelativeOrShort()}",
                            tone = NoticeTone.SUCCESS
                        )
                    )
                }
                is ScheduleActionResult.DailyLimitReached -> {
                    _messages.tryEmit(
                        SavedProgramsMessage(
                            text = "${date.formatShortDate()} already has $MAX_PROGRAMS_PER_DAY programs.",
                            tone = NoticeTone.WARNING
                        )
                    )
                }
                is ScheduleActionResult.NotFound -> {
                    _messages.tryEmit(
                        SavedProgramsMessage(
                            text = "Saved program no longer exists.",
                            tone = NoticeTone.ERROR
                        )
                    )
                }
            }
        }
    }

    class Factory(private val repository: WorkoutRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SavedProgramsViewModel(repository) as T
        }
    }
}
