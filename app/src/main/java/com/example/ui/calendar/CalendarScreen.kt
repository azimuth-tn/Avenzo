package com.example.ui.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CalendarDate
import com.example.domain.CalendarDayIndicatorStatus
import com.example.domain.CalendarViewMode
import com.example.domain.MAX_PROGRAMS_PER_DAY
import com.example.domain.ProgramScheduleStatus
import com.example.domain.ProgramSummary
import com.example.domain.WorkoutSessionDetail
import com.example.domain.WorkoutSessionSummary
import com.example.ui.components.AvenzoBrandLockup
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onOpenProgram: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onResumeActiveSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenHistoryDetail: (Long) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val notificationHostState = rememberCadenceNotificationHostState()
    val dragState = remember { CalendarDragState() }
    val reducedMotion = rememberReducedMotion()

    var addChoiceTargetDate by remember { mutableStateOf<CalendarDate?>(null) }
    var createDialogTargetDate by remember { mutableStateOf<CalendarDate?>(null) }
    var chooseSavedTargetDate by remember { mutableStateOf<CalendarDate?>(null) }
    var moveDialogProgram by remember { mutableStateOf<ProgramSummary?>(null) }

    val countsByDate = remember(uiState.programsByDate) {
        uiState.programsByDate.mapValues { it.value.size }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            notificationHostState.show(
                text = msg.text,
                tone = msg.tone,
                actionLabel = if (msg.hasUndo) "Undo" else null,
                onAction = if (msg.hasUndo) {
                    { viewModel.undoLastAction() }
                } else null
            )
        }
    }

    // Clear stale drop bounds when view mode or dates change
    LaunchedEffect(uiState.viewMode, uiState.selectedDate, uiState.visibleMonthDate) {
        dragState.dateDropBounds.clear()
        dragState.slotDropBounds.clear()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(hostState = notificationHostState)
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(12.dp))

                // Top Header: Title + Today button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        AvenzoBrandLockup(
                            badgeSize = 20.dp,
                            fontSize = 11.sp,
                            letterSpacing = 2.1.sp,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .testTag("home_avenzo_brand")
                        )
                        Text(
                            text = "Training",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when (uiState.viewMode) {
                                CalendarViewMode.DAY -> uiState.selectedDate.formatMonthYear()
                                CalendarViewMode.WEEK -> {
                                    val week = uiState.selectedDate.weekDays()
                                    "${week.first().formatShortDate()} – ${week.last().formatShortDate()}"
                                }
                                CalendarViewMode.MONTH -> uiState.visibleMonthDate.formatMonthYear()
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (uiState.selectedDate != uiState.today) {
                            OutlinedButton(
                                onClick = { viewModel.jumpToToday() },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("calendar_today_button")
                            ) {
                                Text(
                                    text = "Today",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        IconButton(
                            onClick = { viewModel.navigatePrevious() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("calendar_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous"
                            )
                        }
                        IconButton(
                            onClick = { viewModel.navigateNext() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("calendar_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next"
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Day / Week / Month Selector
                CalendarModeSelector(
                    selectedMode = uiState.viewMode,
                    onModeSelected = { viewModel.setViewMode(it) }
                )

                // Active interrupted workout banner
                AnimatedVisibility(visible = uiState.activeSession != null) {
                    uiState.activeSession?.let { active ->
                        ActiveWorkoutBanner(
                            session = active,
                            onResume = { onResumeActiveSession(active.id) },
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                }

                // Clipboard Banner
                val selectedDayCount = uiState.programsByDate[uiState.selectedDate]?.size ?: 0
                ClipboardBanner(
                    clipboard = uiState.clipboard,
                    targetDate = uiState.selectedDate,
                    targetCount = selectedDayCount,
                    onPaste = { viewModel.pasteClipboard(uiState.selectedDate) },
                    onClear = { viewModel.clearClipboard() },
                    modifier = Modifier.padding(top = 10.dp)
                )

                Spacer(Modifier.height(12.dp))

                // Calendar Body
                AnimatedContent(
                    targetState = uiState.viewMode,
                    transitionSpec = {
                        val duration = if (reducedMotion) 0 else 200
                        fadeIn(tween(duration)) togetherWith fadeOut(tween(duration))
                    },
                    label = "calendar_view_mode",
                    modifier = Modifier.weight(1f)
                ) { mode ->
                    when (mode) {
                        CalendarViewMode.DAY -> DayCalendarView(
                            uiState = uiState,
                            countsByDate = countsByDate,
                            dragState = dragState,
                            onSelectDate = { viewModel.selectDate(it) },
                            onAddProgram = { addChoiceTargetDate = uiState.selectedDate },
                            onOpenProgram = onOpenProgram,
                            onStartWorkout = onStartWorkout,
                            onOpenHistoryDetail = onOpenHistoryDetail,
                            onCopy = viewModel::copyProgram,
                            onCut = viewModel::cutProgram,
                            onDuplicate = viewModel::duplicateProgram,
                            onRequestMoveDate = { moveDialogProgram = it },
                            onDelete = viewModel::deleteProgram,
                            onDropCompleted = { prog, targetDate, targetSlot ->
                                if (targetDate != null) {
                                    viewModel.moveProgram(prog, targetDate, targetSlot)
                                }
                            }
                        )

                        CalendarViewMode.WEEK -> WeekCalendarView(
                            uiState = uiState,
                            countsByDate = countsByDate,
                            dragState = dragState,
                            onSelectDate = { viewModel.selectDate(it) },
                            onAddProgram = { date -> addChoiceTargetDate = date },
                            onOpenProgram = onOpenProgram,
                            onStartWorkout = onStartWorkout,
                            onOpenHistoryDetail = onOpenHistoryDetail,
                            onCopy = viewModel::copyProgram,
                            onCut = viewModel::cutProgram,
                            onDuplicate = viewModel::duplicateProgram,
                            onRequestMoveDate = { moveDialogProgram = it },
                            onDelete = viewModel::deleteProgram,
                            onDropCompleted = { prog, targetDate, targetSlot ->
                                if (targetDate != null) {
                                    viewModel.moveProgram(prog, targetDate, targetSlot)
                                }
                            }
                        )

                        CalendarViewMode.MONTH -> MonthCalendarView(
                            uiState = uiState,
                            countsByDate = countsByDate,
                            dragState = dragState,
                            onSelectDate = { viewModel.selectDate(it) },
                            onAddProgram = { addChoiceTargetDate = uiState.selectedDate },
                            onOpenProgram = onOpenProgram,
                            onStartWorkout = onStartWorkout,
                            onOpenHistoryDetail = onOpenHistoryDetail,
                            onCopy = viewModel::copyProgram,
                            onCut = viewModel::cutProgram,
                            onDuplicate = viewModel::duplicateProgram,
                            onRequestMoveDate = { moveDialogProgram = it },
                            onDelete = viewModel::deleteProgram,
                            onDropCompleted = { prog, targetDate, targetSlot ->
                                if (targetDate != null) {
                                    viewModel.moveProgram(prog, targetDate, targetSlot)
                                }
                            }
                        )
                    }
                }
            }

            // Floating Ghost Card while dragging
            if (dragState.isDragging) {
                DragFloatingOverlay(
                    dragState = dragState,
                    programsByDate = uiState.programsByDate
                )
            }
        }
    }

    addChoiceTargetDate?.let { date ->
        AddProgramChoiceDialog(
            targetDate = date,
            dayProgramCount = uiState.programsByDate[date]?.size ?: 0,
            savedTemplateCount = uiState.savedTemplates.size,
            onDismiss = { addChoiceTargetDate = null },
            onCreateNew = {
                addChoiceTargetDate = null
                createDialogTargetDate = date
            },
            onChooseSaved = {
                addChoiceTargetDate = null
                chooseSavedTargetDate = date
            }
        )
    }

    chooseSavedTargetDate?.let { date ->
        ChooseSavedProgramDialog(
            targetDate = date,
            dayProgramCount = uiState.programsByDate[date]?.size ?: 0,
            templates = uiState.savedTemplates,
            onDismiss = { chooseSavedTargetDate = null },
            onSelectTemplate = { template ->
                chooseSavedTargetDate = null
                viewModel.scheduleSavedTemplate(template, date)
            },
            onFallbackCreateNew = {
                chooseSavedTargetDate = null
                createDialogTargetDate = date
            }
        )
    }

    createDialogTargetDate?.let { date ->
        CreateProgramDialog(
            targetDate = date,
            onDismiss = { createDialogTargetDate = null },
            onConfirm = { name ->
                createDialogTargetDate = null
                viewModel.createProgram(date, name) { createdId ->
                    onOpenProgram(createdId)
                }
            }
        )
    }

    moveDialogProgram?.let { prog ->
        MoveToDateDialog(
            program = prog,
            programsByDate = uiState.programsByDate,
            onDismiss = { moveDialogProgram = null },
            onSelectDate = { targetDate ->
                moveDialogProgram = null
                viewModel.moveProgram(prog, targetDate)
            }
        )
    }
}

@Composable
private fun ActiveWorkoutBanner(
    session: WorkoutSessionDetail,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onResume)
            .testTag("resume_active_workout_banner"),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Workout in progress",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                )
                Text(
                    text = session.programName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Resume", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Resume active workout",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DayCalendarView(
    uiState: CalendarUiState,
    countsByDate: Map<CalendarDate, Int>,
    dragState: CalendarDragState,
    onSelectDate: (CalendarDate) -> Unit,
    onAddProgram: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onOpenHistoryDetail: (Long) -> Unit,
    onCopy: (ProgramSummary) -> Unit,
    onCut: (ProgramSummary) -> Unit,
    onDuplicate: (ProgramSummary) -> Unit,
    onRequestMoveDate: (ProgramSummary) -> Unit,
    onDelete: (ProgramSummary) -> Unit,
    onDropCompleted: (ProgramSummary, CalendarDate?, Int?) -> Unit
) {
    val selectedDate = uiState.selectedDate
    val today = uiState.today
    val programs = uiState.programsByDate[selectedDate].orEmpty()
    val completedSessions = uiState.completedSessionsByDate[selectedDate].orEmpty()
    val weekDays = remember(selectedDate) { selectedDate.weekDays() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Compact 7-day strip (always helpful for orientation & also serves as live drag drop targets)
        item(key = "day_week_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                weekDays.forEach { day ->
                    val isSelected = day == selectedDate
                    val isToday = day == today
                    val count = countsByDate[day] ?: 0
                    val statusDots = uiState.dayStatusDots(day)
                    val isHovered = dragState.isDragging && dragState.hoveredDate == day
                    val isFull = count >= MAX_PROGRAMS_PER_DAY && dragState.draggedProgram?.date != day

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { coords ->
                                dragState.dateDropBounds[day] = coords.boundsInRoot()
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDate(day) }
                            .testTag("day_strip_${day.epochDay}"),
                        color = when {
                            isHovered && isFull -> MaterialTheme.colorScheme.errorContainer
                            isHovered -> MaterialTheme.colorScheme.primaryContainer
                            isSelected -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (isHovered || (isToday && !isSelected)) 1.5.dp else 1.dp,
                            color = when {
                                isHovered && isFull -> MaterialTheme.colorScheme.error
                                isHovered -> MaterialTheme.colorScheme.primary
                                isToday && !isSelected -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = day.narrowWeekdayLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    isSelected && !isHovered -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = day.dayOfMonth.toString(),
                                style = NumericTextStyles.metricSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isSelected && !isHovered -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Spacer(Modifier.height(4.dp))
                            CalendarStatusDotsRow(
                                dots = statusDots,
                                invertedOnPrimary = isSelected && !isHovered
                            )
                        }
                    }
                }
            }
        }

        // Prominent Selected Date Header
        item(key = "day_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (selectedDate == today) "Today · ${selectedDate.fullWeekdayLabel()}" else selectedDate.fullWeekdayLabel(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = selectedDate.formatDayHeader(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${programs.size} / $MAX_PROGRAMS_PER_DAY",
                    style = NumericTextStyles.metricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (programs.isEmpty() && completedSessions.isEmpty()) {
            item(key = "day_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EventAvailable,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Rest or open day",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Add up to three workout programs to train on this date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (programs.isNotEmpty()) {
            itemsIndexed(
                items = programs,
                key = { _, p -> p.id },
                contentType = { _, _ -> "program_card" }
            ) { index, program ->
                val isSlotHovered = dragState.isDragging &&
                    dragState.hoveredDate == selectedDate &&
                    dragState.hoveredSlotIndex == index &&
                    dragState.draggedProgram?.id != program.id

                Column {
                    if (isSlotHovered) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .padding(bottom = 4.dp)
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                        )
                    }
                    ProgramCard(
                        program = program,
                        positionNumber = index + 1,
                        dragState = dragState,
                        allDatesProgramsCount = countsByDate,
                        onOpenProgram = onOpenProgram,
                        onStartWorkout = onStartWorkout,
                        onCopy = onCopy,
                        onCut = onCut,
                        onDuplicate = onDuplicate,
                        onRequestMoveDate = onRequestMoveDate,
                        onDelete = onDelete,
                        onDropCompleted = onDropCompleted,
                        scheduleStatus = uiState.statusForProgram(program),
                        modifier = Modifier.onGloballyPositioned { coords ->
                            dragState.slotDropBounds[selectedDate to index] = coords.boundsInRoot()
                        }
                    )
                }
            }
        }

        if (completedSessions.isNotEmpty()) {
            item(key = "day_completed_header") {
                Text(
                    text = "Completed workouts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .testTag("calendar_completed_section_header")
                )
            }
            itemsIndexed(
                items = completedSessions,
                key = { _, s -> "completed_${s.id}" },
                contentType = { _, _ -> "completed_session_card" }
            ) { _, summary ->
                CompletedWorkoutSummaryCard(
                    summary = summary,
                    weightUnit = uiState.weightUnit,
                    onClick = { onOpenHistoryDetail(summary.id) }
                )
            }
        }

        // Add Program or Daily Limit Notice
        item(key = "day_footer_action") {
            DayLimitOrAddFooter(
                count = programs.size,
                onAddProgram = onAddProgram
            )
        }
    }
}

@Composable
private fun WeekCalendarView(
    uiState: CalendarUiState,
    countsByDate: Map<CalendarDate, Int>,
    dragState: CalendarDragState,
    onSelectDate: (CalendarDate) -> Unit,
    onAddProgram: (CalendarDate) -> Unit,
    onOpenProgram: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onOpenHistoryDetail: (Long) -> Unit,
    onCopy: (ProgramSummary) -> Unit,
    onCut: (ProgramSummary) -> Unit,
    onDuplicate: (ProgramSummary) -> Unit,
    onRequestMoveDate: (ProgramSummary) -> Unit,
    onDelete: (ProgramSummary) -> Unit,
    onDropCompleted: (ProgramSummary, CalendarDate?, Int?) -> Unit
) {
    val selectedDate = uiState.selectedDate
    val today = uiState.today
    val weekDays = remember(selectedDate) { selectedDate.weekDays() }
    val selectedDayIndex = remember(weekDays, selectedDate) { weekDays.indexOf(selectedDate) }
    val listState = rememberLazyListState()
    var listBounds by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(selectedDayIndex) {
        if (selectedDayIndex < 0) return@LaunchedEffect
        val info = listState.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == selectedDayIndex }
        val isFullyVisible = item != null &&
            item.offset >= info.viewportStartOffset &&
            (item.offset + item.size) <= info.viewportEndOffset
        if (!isFullyVisible) {
            listState.scrollToItem(selectedDayIndex)
        }
    }

    // Natural edge auto-scrolling during drag-and-drop
    DragEdgeAutoScroll(
        listState = listState,
        listBounds = listBounds,
        dragState = dragState
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { listBounds = it.boundsInRoot() },
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = weekDays,
            key = { _, d -> d.epochDay },
            contentType = { _, _ -> "week_day_row" }
        ) { _, day ->
            val dayPrograms = uiState.programsByDate[day].orEmpty()
            val dayCompleted = uiState.completedSessionsByDate[day].orEmpty()
            val statusDots = uiState.dayStatusDots(day)
            val isSelected = day == selectedDate
            val isToday = day == today
            val isHovered = dragState.isDragging && dragState.hoveredDate == day
            val isFullForDrop = dayPrograms.size >= MAX_PROGRAMS_PER_DAY && dragState.draggedProgram?.date != day

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        dragState.dateDropBounds[day] = coords.boundsInRoot()
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectDate(day) }
                    .testTag("week_day_row_${day.epochDay}"),
                color = when {
                    isHovered && isFullForDrop -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                    isHovered -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    isSelected -> MaterialTheme.colorScheme.surface
                    else -> MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = if (isSelected || isHovered) 1.5.dp else 1.dp,
                    color = when {
                        isHovered && isFullForDrop -> MaterialTheme.colorScheme.error
                        isHovered -> MaterialTheme.colorScheme.primary
                        isSelected -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outlineVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = day.shortWeekdayLabel(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = day.formatShortDate(),
                                style = NumericTextStyles.metricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (statusDots.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                CalendarStatusDotsRow(
                                    dots = statusDots,
                                    invertedOnPrimary = false
                                )
                            }
                            if (isToday) {
                                Spacer(Modifier.width(8.dp))
                                TagBadge("Today", isAccent = true)
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isHovered) {
                                Text(
                                    text = if (isFullForDrop) "Full (3/3)" else "Drop here",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isFullForDrop) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            if (dayPrograms.size < MAX_PROGRAMS_PER_DAY) {
                                IconButton(
                                    onClick = {
                                        onSelectDate(day)
                                        onAddProgram(day)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Add program to ${day.formatShortDate()}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "3/3",
                                    style = NumericTextStyles.metricSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (dayPrograms.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            dayPrograms.forEachIndexed { idx, program ->
                                ProgramCard(
                                    program = program,
                                    positionNumber = idx + 1,
                                    dragState = dragState,
                                    allDatesProgramsCount = countsByDate,
                                    onOpenProgram = onOpenProgram,
                                    onStartWorkout = onStartWorkout,
                                    onCopy = onCopy,
                                    onCut = onCut,
                                    onDuplicate = onDuplicate,
                                    onRequestMoveDate = onRequestMoveDate,
                                    onDelete = onDelete,
                                    onDropCompleted = onDropCompleted,
                                    scheduleStatus = uiState.statusForProgram(program),
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        dragState.slotDropBounds[day to idx] = coords.boundsInRoot()
                                    }
                                )
                            }
                        }
                    } else if (isSelected && dayCompleted.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No programs scheduled — tap + to add",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (dayCompleted.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isSelected) {
                                Text(
                                    text = "Completed workouts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            dayCompleted.forEach { summary ->
                                CompletedWorkoutSummaryCard(
                                    summary = summary,
                                    weightUnit = uiState.weightUnit,
                                    onClick = { onOpenHistoryDetail(summary.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCalendarView(
    uiState: CalendarUiState,
    countsByDate: Map<CalendarDate, Int>,
    dragState: CalendarDragState,
    onSelectDate: (CalendarDate) -> Unit,
    onAddProgram: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onOpenHistoryDetail: (Long) -> Unit,
    onCopy: (ProgramSummary) -> Unit,
    onCut: (ProgramSummary) -> Unit,
    onDuplicate: (ProgramSummary) -> Unit,
    onRequestMoveDate: (ProgramSummary) -> Unit,
    onDelete: (ProgramSummary) -> Unit,
    onDropCompleted: (ProgramSummary, CalendarDate?, Int?) -> Unit
) {
    val visibleMonthDate = uiState.visibleMonthDate
    val selectedDate = uiState.selectedDate
    val today = uiState.today
    val gridDates = remember(visibleMonthDate) { visibleMonthDate.monthGridDates() }
    val selectedDayPrograms = uiState.programsByDate[selectedDate].orEmpty()
    val selectedDayCompleted = uiState.completedSessionsByDate[selectedDate].orEmpty()
    val listState = rememberLazyListState()
    var listBounds by remember { mutableStateOf(Rect.Zero) }

    DragEdgeAutoScroll(
        listState = listState,
        listBounds = listBounds,
        dragState = dragState
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { listBounds = it.boundsInRoot() },
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month Grid Card
        item(key = "month_grid") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    gridDates.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            week.forEach { day ->
                                val inCurrentMonth = day.month == visibleMonthDate.month
                                val isSelected = day == selectedDate
                                val isToday = day == today
                                val count = countsByDate[day] ?: 0
                                val statusDots = uiState.dayStatusDots(day)
                                val isHovered = dragState.isDragging && dragState.hoveredDate == day
                                val isFull = count >= MAX_PROGRAMS_PER_DAY && dragState.draggedProgram?.date != day

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .onGloballyPositioned { coords ->
                                            dragState.dateDropBounds[day] = coords.boundsInRoot()
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            when {
                                                isHovered && isFull -> MaterialTheme.colorScheme.errorContainer
                                                isHovered -> MaterialTheme.colorScheme.primaryContainer
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .then(
                                            if (isHovered || (isToday && !isSelected)) {
                                                Modifier.border(
                                                    width = 1.5.dp,
                                                    color = when {
                                                        isHovered && isFull -> MaterialTheme.colorScheme.error
                                                        isHovered -> MaterialTheme.colorScheme.primary
                                                        else -> MaterialTheme.colorScheme.primary
                                                    },
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onSelectDate(day) }
                                        .testTag("month_cell_${day.epochDay}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = day.dayOfMonth.toString(),
                                            style = NumericTextStyles.metricSmall,
                                            fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when {
                                                isSelected && !isHovered -> MaterialTheme.colorScheme.onPrimary
                                                isToday -> MaterialTheme.colorScheme.primary
                                                inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            }
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        CalendarStatusDotsRow(
                                            dots = statusDots,
                                            invertedOnPrimary = isSelected && !isHovered
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }
        }

        // Agenda Detail Panel for Selected Date
        item(key = "month_agenda_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${selectedDate.fullWeekdayLabel()}, ${selectedDate.formatShortDate()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${selectedDayPrograms.size} / $MAX_PROGRAMS_PER_DAY",
                    style = NumericTextStyles.metricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (selectedDayPrograms.isEmpty() && selectedDayCompleted.isEmpty()) {
            item(key = "month_agenda_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No programs scheduled for ${selectedDate.formatShortDate()}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else if (selectedDayPrograms.isNotEmpty()) {
            itemsIndexed(selectedDayPrograms, key = { _, p -> p.id }) { idx, program ->
                ProgramCard(
                    program = program,
                    positionNumber = idx + 1,
                    dragState = dragState,
                    allDatesProgramsCount = countsByDate,
                    onOpenProgram = onOpenProgram,
                    onStartWorkout = onStartWorkout,
                    onCopy = onCopy,
                    onCut = onCut,
                    onDuplicate = onDuplicate,
                    onRequestMoveDate = onRequestMoveDate,
                    onDelete = onDelete,
                    onDropCompleted = onDropCompleted,
                    scheduleStatus = uiState.statusForProgram(program)
                )
            }
        }

        if (selectedDayCompleted.isNotEmpty()) {
            item(key = "month_completed_header") {
                Text(
                    text = "Completed workouts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            itemsIndexed(selectedDayCompleted, key = { _, s -> "month_completed_${s.id}" }) { _, summary ->
                CompletedWorkoutSummaryCard(
                    summary = summary,
                    weightUnit = uiState.weightUnit,
                    onClick = { onOpenHistoryDetail(summary.id) }
                )
            }
        }

        item(key = "month_agenda_footer") {
            DayLimitOrAddFooter(
                count = selectedDayPrograms.size,
                onAddProgram = onAddProgram
            )
        }
    }
}

@Composable
private fun CalendarStatusDotsRow(
    dots: List<CalendarDayIndicatorStatus>,
    invertedOnPrimary: Boolean
) {
    val semantic = LocalCadenceSemanticColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        dots.forEach { dot ->
            val color = when {
                invertedOnPrimary && dot == CalendarDayIndicatorStatus.MISSED ->
                    MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f)
                invertedOnPrimary ->
                    MaterialTheme.colorScheme.onPrimary
                dot == CalendarDayIndicatorStatus.COMPLETED ->
                    semantic.successTone
                dot == CalendarDayIndicatorStatus.MISSED ->
                    semantic.warningTone
                else ->
                    MaterialTheme.colorScheme.primary
            }
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        if (dots.isEmpty()) {
            Spacer(Modifier.height(5.dp))
        }
    }
}

@Composable
private fun DayLimitOrAddFooter(
    count: Int,
    onAddProgram: () -> Unit
) {
    if (count < MAX_PROGRAMS_PER_DAY) {
        Button(
            onClick = onAddProgram,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 50.dp)
                .testTag("add_program_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Add program", style = MaterialTheme.typography.labelLarge)
        }
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("daily_limit_notice")
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Daily limit reached (3 of 3)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Each day holds up to 3 workout programs. Move or delete a program to add another.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DragEdgeAutoScroll(
    listState: LazyListState,
    listBounds: Rect,
    dragState: CalendarDragState
) {
    LaunchedEffect(dragState.isDragging) {
        while (dragState.isDragging) {
            if (listBounds.height > 0f) {
                val y = dragState.pointerPositionInRoot.y
                val edgeZone = 140f
                when {
                    y < listBounds.top + edgeZone -> listState.scrollBy(-18f)
                    y > listBounds.bottom - edgeZone -> listState.scrollBy(18f)
                }
            }
            delay(16L)
        }
    }
}
