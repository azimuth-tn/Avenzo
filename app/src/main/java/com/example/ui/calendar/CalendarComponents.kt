package com.example.ui.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.domain.CalendarDate
import com.example.domain.CalendarViewMode
import com.example.domain.ClipboardMode
import com.example.domain.ClipboardProgram
import com.example.domain.Formatters
import com.example.domain.MAX_PROGRAMS_PER_DAY
import com.example.domain.ProgramScheduleStatus
import com.example.domain.ProgramSummary
import com.example.domain.WorkoutSessionSummary
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceAnchoredMenu
import com.example.ui.components.CadenceMenuDivider
import com.example.ui.components.CadenceMenuItem
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.CadenceSelectableOptionChip
import com.example.ui.components.TitleTextFieldTrailingActions
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

@Stable
class CalendarDragState {
    var draggedProgram by mutableStateOf<ProgramSummary?>(null)
    var pointerPositionInRoot by mutableStateOf(Offset.Zero)
    var grabOffset by mutableStateOf(Offset.Zero)
    var hoveredDate by mutableStateOf<CalendarDate?>(null)
    var hoveredSlotIndex by mutableStateOf<Int?>(null)

    val dateDropBounds = mutableStateMapOf<CalendarDate, Rect>()
    val slotDropBounds = mutableStateMapOf<Pair<CalendarDate, Int>, Rect>()

    val isDragging: Boolean get() = draggedProgram != null

    fun startDrag(program: ProgramSummary, pointerInRoot: Offset, itemTopLeftInRoot: Offset) {
        draggedProgram = program
        pointerPositionInRoot = pointerInRoot
        grabOffset = pointerInRoot - itemTopLeftInRoot
        hoveredDate = program.date
        hoveredSlotIndex = program.sortOrder
    }

    fun updatePointer(delta: Offset): CalendarDate? {
        pointerPositionInRoot += delta
        val pt = pointerPositionInRoot
        val matchedSlot = slotDropBounds.entries.firstOrNull { it.value.contains(pt) }?.key
        if (matchedSlot != null) {
            hoveredDate = matchedSlot.first
            hoveredSlotIndex = matchedSlot.second
            return matchedSlot.first
        }
        val matchedDate = dateDropBounds.entries.firstOrNull { it.value.contains(pt) }?.key
        hoveredDate = matchedDate
        hoveredSlotIndex = null
        return matchedDate
    }

    fun endDrag(): Triple<ProgramSummary, CalendarDate?, Int?>? {
        val prog = draggedProgram ?: return null
        val target = hoveredDate
        val slot = hoveredSlotIndex
        draggedProgram = null
        hoveredDate = null
        hoveredSlotIndex = null
        return Triple(prog, target, slot)
    }

    fun cancel() {
        draggedProgram = null
        hoveredDate = null
        hoveredSlotIndex = null
    }
}

@Composable
fun CalendarModeSelector(
    selectedMode: CalendarViewMode,
    onModeSelected: (CalendarViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalendarViewMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                val label = when (mode) {
                    CalendarViewMode.DAY -> "Day"
                    CalendarViewMode.WEEK -> "Week"
                    CalendarViewMode.MONTH -> "Month"
                }
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.surfaceContainer,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "mode_pill_bg"
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onModeSelected(mode) }
                        .testTag("calendar_mode_${mode.name.lowercase()}"),
                    color = bgColor,
                    shape = RoundedCornerShape(9.dp),
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                    } else null
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ClipboardBanner(
    clipboard: ClipboardProgram?,
    targetDate: CalendarDate,
    targetCount: Int,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = clipboard != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        if (clipboard != null) {
            val canPaste = targetCount < MAX_PROGRAMS_PER_DAY
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (clipboard.mode == ClipboardMode.COPY) {
                            Icons.Outlined.ContentCopy
                        } else {
                            Icons.Outlined.ContentCut
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (clipboard.mode == ClipboardMode.COPY) {
                                "Copied: ${clipboard.programName}"
                            } else {
                                "Moving: ${clipboard.programName}"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (canPaste) {
                                "Tap Paste to place on ${targetDate.formatRelativeOrShort()}"
                            } else {
                                "${targetDate.formatShortDate()} has 3/3 programs"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onPaste,
                        modifier = Modifier.testTag("paste_clipboard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Paste")
                    }
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear clipboard",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProgramCard(
    program: ProgramSummary,
    positionNumber: Int,
    dragState: CalendarDragState,
    allDatesProgramsCount: Map<CalendarDate, Int>,
    onOpenProgram: (Long) -> Unit,
    onStartWorkout: (Long) -> Unit,
    onCopy: (ProgramSummary) -> Unit,
    onCut: (ProgramSummary) -> Unit,
    onDuplicate: (ProgramSummary) -> Unit,
    onRequestMoveDate: (ProgramSummary) -> Unit,
    onDelete: (ProgramSummary) -> Unit,
    onDropCompleted: (ProgramSummary, CalendarDate?, Int?) -> Unit,
    modifier: Modifier = Modifier,
    scheduleStatus: ProgramScheduleStatus? = null
) {
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    var showMenu by remember { mutableStateOf(false) }
    var cardTopLeft by remember { mutableStateOf(Offset.Zero) }
    var lastHoveredDate by remember { mutableStateOf<CalendarDate?>(null) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "program_press_scale"
    )

    val isBeingDragged = dragState.draggedProgram?.id == program.id
    val alpha by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.28f else 1f,
        label = "program_drag_alpha"
    )

    Box(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    this.alpha = alpha
                }
                .onGloballyPositioned { coords ->
                    cardTopLeft = coords.boundsInRoot().topLeft
                }
                .pointerInput(program) {
                    var totalMovement = 0f
                    detectDragGesturesAfterLongPress(
                        onDragStart = { localOffset ->
                            totalMovement = 0f
                            lastHoveredDate = program.date
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            dragState.startDrag(
                                program = program,
                                pointerInRoot = cardTopLeft + localOffset,
                                itemTopLeftInRoot = cardTopLeft
                            )
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalMovement += dragAmount.getDistance()
                            val hovered = dragState.updatePointer(dragAmount)
                            if (hovered != null && hovered != lastHoveredDate) {
                                lastHoveredDate = hovered
                                val count = allDatesProgramsCount[hovered] ?: 0
                                if (hovered == program.date || count < MAX_PROGRAMS_PER_DAY) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onDragEnd = {
                            val result = dragState.endDrag()
                            if (totalMovement < 14f) {
                                showMenu = true
                            } else if (result != null) {
                                onDropCompleted(result.first, result.second, result.third)
                            }
                        },
                        onDragCancel = {
                            dragState.cancel()
                        }
                    )
                }
                .clip(RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple()
                ) { onOpenProgram(program.id) }
                .testTag("program_card_${program.id}"),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = String.format("%02d", positionNumber),
                            style = NumericTextStyles.metricSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = program.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            scheduleStatus?.let { status ->
                                ProgramStatusBadge(
                                    status = status,
                                    modifier = Modifier.testTag("program_status_${program.id}")
                                )
                            }
                        }
                        val summaryParts = buildList {
                            val countText = if (program.exerciseCount == 1) "1 exercise" else "${program.exerciseCount} exercises"
                            add(countText)
                            if (program.muscleSummary.isNotBlank()) add(program.muscleSummary)
                        }
                        Text(
                            text = summaryParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("program_menu_${program.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "Program actions for ${program.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        CadenceAnchoredMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            CadenceMenuItem(
                                text = "Open editor",
                                icon = Icons.Outlined.Edit,
                                onClick = {
                                    showMenu = false
                                    onOpenProgram(program.id)
                                }
                            )
                            CadenceMenuItem(
                                text = "Copy",
                                icon = Icons.Outlined.ContentCopy,
                                onClick = {
                                    showMenu = false
                                    onCopy(program)
                                }
                            )
                            CadenceMenuItem(
                                text = "Cut / Move",
                                icon = Icons.Outlined.ContentCut,
                                onClick = {
                                    showMenu = false
                                    onCut(program)
                                }
                            )
                            CadenceMenuItem(
                                text = "Move to date...",
                                icon = Icons.Outlined.DriveFileMove,
                                onClick = {
                                    showMenu = false
                                    onRequestMoveDate(program)
                                }
                            )
                            CadenceMenuItem(
                                text = "Duplicate",
                                icon = Icons.Outlined.FileCopy,
                                onClick = {
                                    showMenu = false
                                    onDuplicate(program)
                                }
                            )
                            CadenceMenuDivider()
                            CadenceMenuItem(
                                text = "Delete",
                                icon = Icons.Outlined.DeleteOutline,
                                destructive = true,
                                onClick = {
                                    showMenu = false
                                    onDelete(program)
                                }
                            )
                        }
                    }
                }

                if (program.exercisePreviewNames.isNotEmpty() || program.hasSuperset || program.hasDropset) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (program.exercisePreviewNames.isNotEmpty()) {
                                val more = (program.exerciseCount - program.exercisePreviewNames.size).coerceAtLeast(0)
                                val previewLine = program.exercisePreviewNames.joinToString(", ") +
                                    if (more > 0) " +$more" else ""
                                Text(
                                    text = previewLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (program.hasSuperset || program.hasDropset) {
                                Spacer(Modifier.height(5.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (program.hasSuperset) {
                                        TagBadge("Superset", isAccent = true)
                                    }
                                    if (program.hasDropset) {
                                        TagBadge("Dropset")
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        if (program.exerciseCount > 0) {
                            Button(
                                onClick = { onStartWorkout(program.id) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(
                                    horizontal = 14.dp,
                                    vertical = 8.dp
                                ),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("start_program_${program.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Start", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onOpenProgram(program.id) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(
                                    horizontal = 12.dp,
                                    vertical = 8.dp
                                ),
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text("Edit", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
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
fun TagBadge(
    text: String,
    modifier: Modifier = Modifier,
    isAccent: Boolean = false,
    isRest: Boolean = false
) {
    val semantic = LocalCadenceSemanticColors.current
    val bgColor = when {
        isRest -> semantic.restSurface
        isAccent -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val textColor = when {
        isRest -> semantic.restAccent
        isAccent -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isAccent || isRest) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
fun ProgramStatusBadge(
    status: ProgramScheduleStatus,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCadenceSemanticColors.current
    val (dotColor, bgColor, textColor, label) = when (status) {
        ProgramScheduleStatus.COMPLETED -> Quadruple(
            semantic.successTone,
            semantic.successTone.copy(alpha = 0.13f),
            semantic.successTone,
            "Completed"
        )
        ProgramScheduleStatus.IN_PROGRESS -> Quadruple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "In progress"
        )
        ProgramScheduleStatus.MISSED -> Quadruple(
            semantic.warningTone,
            semantic.warningTone.copy(alpha = 0.14f),
            semantic.warningTone,
            "Missed"
        )
        ProgramScheduleStatus.PLANNED -> Quadruple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Planned"
        )
    }

    Row(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .clip(RoundedCornerShape(7.dp))
            .background(bgColor)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = textColor,
            maxLines = 1
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@Composable
fun CompletedWorkoutSummaryCard(
    summary: WorkoutSessionSummary,
    weightUnit: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCadenceSemanticColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("calendar_completed_session_${summary.id}"),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, semantic.successTone.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(semantic.successTone.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Completed workout",
                    tint = semantic.successTone,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.programName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${Formatters.formatDurationVerbose(summary.durationSeconds)} · ${summary.completedSets}/${summary.totalSets} sets · ${
                        Formatters.formatWeight(summary.totalVolume, weightUnit)
                    }",
                    style = NumericTextStyles.metricSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open completed workout",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun DragFloatingOverlay(
    dragState: CalendarDragState,
    programsByDate: Map<CalendarDate, List<ProgramSummary>>,
    modifier: Modifier = Modifier
) {
    val dragged = dragState.draggedProgram ?: return
    val targetDate = dragState.hoveredDate
    val targetCount = if (targetDate != null) (programsByDate[targetDate]?.size ?: 0) else 0
    val isInvalidFull = targetDate != null && targetDate != dragged.date && targetCount >= MAX_PROGRAMS_PER_DAY

    val elevation by animateDpAsState(
        targetValue = 10.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "drag_elevation"
    )

    val offsetX = (dragState.pointerPositionInRoot.x - dragState.grabOffset.x).roundToInt()
    val offsetY = (dragState.pointerPositionInRoot.y - dragState.grabOffset.y).roundToInt()

    Surface(
        modifier = modifier
            .offset { IntOffset(offsetX, offsetY) }
            .width(240.dp)
            .graphicsLayer {
                scaleX = 0.96f
                scaleY = 0.96f
            },
        shape = RoundedCornerShape(14.dp),
        shadowElevation = elevation,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (isInvalidFull) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.DragIndicator,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dragged.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusText = when {
                    targetDate == null -> "Drag onto a date"
                    isInvalidFull -> "${targetDate.formatShortDate()} full (3/3)"
                    targetDate == dragged.date -> "Reorder on ${targetDate.formatShortDate()}"
                    else -> "Move to ${targetDate.formatShortDate()}"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isInvalidFull) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun CreateProgramDialog(
    targetDate: CalendarDate,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val presets = listOf("Push Day", "Pull Day", "Leg Day", "Upper Body", "Lower Body", "Full Body")
    val hasPresetMatch = presets.any { it.equals(name.trim(), ignoreCase = true) }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AvenzoMessageHeader(
                title = "New Program",
                subtitle = "Scheduled for ${targetDate.fullWeekdayLabel()}, ${targetDate.formatShortDate()}",
                eyebrow = "SCHEDULE WORKOUT",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss,
                closeButtonTestTag = "close_create_program_button"
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Program name",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = {
                    Text(
                        text = "e.g. Push Day",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                colors = cadenceOutlinedTextFieldColors(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { onConfirm(name.trim().ifEmpty { "Workout" }) }
                ),
                trailingIcon = {
                    TitleTextFieldTrailingActions(
                        text = name,
                        onApplyTitleCase = { name = Formatters.formatTitleCase(name) },
                        onClear = { name = "" }
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_program_name_input")
            )

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick suggestions",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (hasPresetMatch) "Selected" else "Tap to fill",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasPresetMatch) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    }
                )
            }
            Spacer(Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            val isSelected = name.trim().equals(preset, ignoreCase = true)
                            CadenceSelectableOptionChip(
                                text = preset,
                                selected = isSelected,
                                showCheckmark = true,
                                onClick = { name = preset },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("program_suggestion_${preset.lowercase().replace(' ', '_')}")
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CadenceSecondaryButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
                CadencePrimaryButton(
                    onClick = { onConfirm(name.trim().ifEmpty { "Workout" }) },
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("confirm_create_program_button")
                ) {
                    Text("Create Program", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun MoveToDateDialog(
    program: ProgramSummary,
    programsByDate: Map<CalendarDate, List<ProgramSummary>>,
    onDismiss: () -> Unit,
    onSelectDate: (CalendarDate) -> Unit
) {
    var displayMonth by remember { mutableStateOf(program.date.firstOfMonth()) }
    val dates = remember(displayMonth) { displayMonth.monthGridDates() }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AvenzoMessageHeader(
                title = "Move \"${program.name}\"",
                subtitle = "Select a destination day",
                eyebrow = "RESCHEDULE",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { displayMonth = displayMonth.plusMonths(-1) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous month"
                    )
                }
                Text(
                    text = displayMonth.formatMonthYear(),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = { displayMonth = displayMonth.plusMonths(1) },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next month"
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = d,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                dates.chunked(7).forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { day ->
                            val inMonth = day.month == displayMonth.month
                            val count = programsByDate[day]?.size ?: 0
                            val isCurrent = day == program.date
                            val isFull = count >= MAX_PROGRAMS_PER_DAY && !isCurrent
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(
                                        when {
                                            isCurrent -> MaterialTheme.colorScheme.primary
                                            isFull -> MaterialTheme.colorScheme.surfaceContainerLow
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .clickable(enabled = !isFull && !isCurrent) {
                                        onSelectDate(day)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = day.dayOfMonth.toString(),
                                        style = NumericTextStyles.metricSmall,
                                        color = when {
                                            isCurrent -> MaterialTheme.colorScheme.onPrimary
                                            isFull -> MaterialTheme.colorScheme.outline
                                            inMonth -> MaterialTheme.colorScheme.onSurface
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        }
                                    )
                                    if (count > 0 && !isCurrent) {
                                        Spacer(Modifier.height(1.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isFull) MaterialTheme.colorScheme.error
                                                    else MaterialTheme.colorScheme.primary
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Days with 3 of 3 programs are full.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
fun AddProgramChoiceDialog(
    targetDate: CalendarDate,
    dayProgramCount: Int,
    savedTemplateCount: Int,
    onDismiss: () -> Unit,
    onCreateNew: () -> Unit,
    onChooseSaved: () -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    val isDayFull = dayProgramCount >= MAX_PROGRAMS_PER_DAY

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AvenzoMessageHeader(
                        title = "Add Program",
                        eyebrow = "CALENDAR DAY",
                        tone = AvenzoMessageTone.INFO
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TagBadge(
                            text = "${targetDate.fullWeekdayLabel()}, ${targetDate.formatShortDate()}"
                        )
                        TagBadge(
                            text = "$dayProgramCount / $MAX_PROGRAMS_PER_DAY scheduled",
                            isAccent = !isDayFull
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("add_program_choice_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isDayFull) {
                Surface(
                    color = semantic.warningTone.copy(alpha = if (semantic.isDark) 0.14f else 0.10f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantic.warningTone.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = semantic.warningTone,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "This day already has 3 of 3 programs. Move or delete one to add another.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AddProgramOptionCard(
                    title = "Create New Program",
                    description = "Create a workout from scratch with your own exercises, sets, and settings.",
                    icon = Icons.Rounded.Add,
                    emphasized = false,
                    enabled = !isDayFull,
                    badgeText = null,
                    onClick = onCreateNew,
                    modifier = Modifier.testTag("choice_create_new_program")
                )

                AddProgramOptionCard(
                    title = "Choose Saved Program",
                    description = "Reuse a workout program from your personal saved library.",
                    icon = Icons.Rounded.FitnessCenter,
                    emphasized = true,
                    enabled = !isDayFull,
                    badgeText = if (savedTemplateCount > 0) "$savedTemplateCount saved" else "Library",
                    onClick = onChooseSaved,
                    modifier = Modifier.testTag("choice_choose_saved_program")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun AddProgramOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    emphasized: Boolean,
    enabled: Boolean,
    badgeText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "add_choice_scale"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = MaterialTheme.colorScheme.primary),
                onClick = onClick
            ),
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (emphasized) 1.2.dp else 1.dp,
            color = if (emphasized) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (emphasized) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (emphasized) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badgeText != null) {
                        TagBadge(badgeText, isAccent = emphasized)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.width(8.dp))

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (emphasized) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun ChooseSavedProgramDialog(
    targetDate: CalendarDate,
    dayProgramCount: Int,
    templates: List<ProgramSummary>,
    onDismiss: () -> Unit,
    onSelectTemplate: (ProgramSummary) -> Unit,
    onFallbackCreateNew: () -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()
    var search by remember { mutableStateOf("") }
    var selectedTemplateId by remember(templates) { mutableStateOf<Long?>(null) }

    val isDayFull = dayProgramCount >= MAX_PROGRAMS_PER_DAY
    val openSlots = (MAX_PROGRAMS_PER_DAY - dayProgramCount).coerceAtLeast(0)

    val filtered = remember(templates, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) templates else templates.filter { t ->
            t.name.lowercase().contains(q) ||
                t.muscleSummary.lowercase().contains(q) ||
                t.exercisePreviewNames.any { it.lowercase().contains(q) }
        }
    }

    val selectedTemplate = remember(templates, selectedTemplateId) {
        templates.firstOrNull { it.id == selectedTemplateId }
    }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    AvenzoMessageHeader(
                        title = "Choose Saved Program",
                        eyebrow = "SAVED LIBRARY",
                        tone = AvenzoMessageTone.INFO
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TagBadge("${targetDate.fullWeekdayLabel()}, ${targetDate.formatShortDate()}")
                        TagBadge(
                            text = if (isDayFull) "Day full (3/3)" else "$openSlots of $MAX_PROGRAMS_PER_DAY open",
                            isAccent = !isDayFull
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isDayFull) {
                Surface(
                    color = semantic.warningTone.copy(alpha = if (semantic.isDark) 0.15f else 0.10f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, semantic.warningTone.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = semantic.warningTone,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${targetDate.formatShortDate()} already has 3 of 3 programs. Move or delete a program on this day before assigning another.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (templates.isNotEmpty()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search saved programs or exercises") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(
                                onClick = { search = "" },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("choose_saved_program_search")
                )
            }

            if (templates.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No saved programs yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Save a program from any workout editor or Saved Programs tab to reuse it across dates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!isDayFull) {
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onFallbackCreateNew,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Create New Program")
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No saved programs match \"$search\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = { search = "" }) {
                            Text("Clear search")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered.size, key = { idx -> filtered[idx].id }) { idx ->
                        val template = filtered[idx]
                        val isSelected = template.id == selectedTemplateId
                        val cardBorderColor by animateColorAsState(
                            targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            label = "saved_pick_border"
                        )
                        val cardBgColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            label = "saved_pick_bg"
                        )

                        val interactionSource = remember { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        val pressScale by animateFloatAsState(
                            targetValue = if (isPressed && !isDayFull && !reducedMotion) 0.985f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessHigh
                            ),
                            label = "saved_pick_scale"
                        )

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = pressScale
                                    scaleY = pressScale
                                    alpha = if (isDayFull) 0.58f else 1f
                                }
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(
                                    enabled = !isDayFull,
                                    interactionSource = interactionSource,
                                    indication = androidx.compose.material3.ripple(
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    selectedTemplateId = template.id
                                }
                                .testTag("pick_saved_template_${template.id}"),
                            color = cardBgColor,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, cardBorderColor)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = template.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        TagBadge(
                                            text = if (template.exerciseCount == 1) "1 ex" else "${template.exerciseCount} ex",
                                            isAccent = isSelected
                                        )
                                    }

                                    val summaryParts = buildList {
                                        if (template.muscleSummary.isNotBlank()) add(template.muscleSummary)
                                        if (template.exercisePreviewNames.isNotEmpty()) {
                                            val more = (template.exerciseCount - template.exercisePreviewNames.size).coerceAtLeast(0)
                                            val preview = template.exercisePreviewNames.joinToString(", ") +
                                                if (more > 0) " +$more" else ""
                                            add(preview)
                                        }
                                    }
                                    Text(
                                        text = summaryParts.joinToString(" · ").ifBlank { "Empty template" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    if (template.hasSuperset || template.hasDropset || template.restCount > 0) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (template.hasSuperset) TagBadge("Superset", isAccent = true)
                                            if (template.hasDropset) TagBadge("Dropset")
                                            if (template.restCount > 0) TagBadge("Rest", isRest = true)
                                        }
                                    }
                                }

                                Spacer(Modifier.width(12.dp))

                                // Selection Ring / Check Indicator
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surface
                                        )
                                        .border(
                                            width = if (isSelected) 0.dp else 1.5.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                ) {
                    Text("Cancel")
                }
                if (templates.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { selectedTemplate?.let(onSelectTemplate) },
                        enabled = selectedTemplate != null && !isDayFull,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("confirm_choose_saved_program_button")
                    ) {
                        Text(
                            text = if (selectedTemplate != null) {
                                "Add \"${selectedTemplate.name}\""
                            } else {
                                "Add Program"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
