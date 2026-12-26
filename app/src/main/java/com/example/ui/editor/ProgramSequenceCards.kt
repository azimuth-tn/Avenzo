package com.example.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.Formatters
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSetItem
import com.example.domain.WorkoutSequenceBuilder
import com.example.ui.calendar.TagBadge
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
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion

@Composable
private fun SequenceDragHandle(
    dragItem: EditorDragItem,
    dragState: ProgramEditorDragState,
    itemTopLeftInRoot: Offset,
    tint: Color,
    contentDescription: String,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Int = 48
) {
    val haptic = LocalHapticFeedback.current
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(10.dp))
            .onGloballyPositioned { coords ->
                handleCoords = coords
            }
            .pointerInput(dragItem) {
                var lastTarget: EditorDropTarget? = null
                detectDragGestures(
                    onDragStart = { localOffset ->
                        val coords = handleCoords
                        val pointerInRoot = if (coords != null && coords.isAttached) {
                            coords.localToRoot(localOffset)
                        } else {
                            itemTopLeftInRoot + localOffset
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragState.startDrag(
                            item = dragItem,
                            pointerInRoot = pointerInRoot,
                            itemTopLeftInRoot = itemTopLeftInRoot
                        )
                        lastTarget = dragState.dropTarget
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (!dragState.rootOwnsActivePointer) {
                            val coords = handleCoords
                            val next = if (coords != null && coords.isAttached) {
                                dragState.updatePointerAbsolute(coords.localToRoot(change.position))
                            } else {
                                dragState.updatePointer(dragAmount)
                            }
                            if (next != null && next != lastTarget) {
                                lastTarget = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            val result = dragState.endDrag()
                            if (result != null) {
                                if (result.second != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDragCommit(result.first, result.second)
                            }
                        }
                    },
                    onDragCancel = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            dragState.cancel()
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.DragIndicator,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(if (sizeDp <= 44) 18.dp else 20.dp)
        )
    }
}

@Composable
fun ExpandableExerciseCard(
    exercise: ProgramExerciseItem,
    weightUnit: String,
    isExpanded: Boolean,
    insideSuperset: Boolean,
    supersetIndexLabel: String?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canGroupSuperset: Boolean = false,
    selectionMode: Boolean,
    isSelected: Boolean,
    dragItem: EditorDragItem,
    dragState: ProgramEditorDragState,
    inlineRestsBySet: Map<Int, List<ProgramRestItem>>,
    onToggleExpand: () -> Unit,
    onToggleSelect: () -> Unit,
    onEditDetails: () -> Unit,
    onDuplicate: () -> Unit = {},
    onUpdateSet: (setIndex: Int, weight: Double, reps: Int) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (setIndex: Int) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onGroupSuperset: () -> Unit = {},
    onRemoveFromSuperset: (() -> Unit)?,
    onDelete: () -> Unit,
    onEditRest: (ProgramRestItem) -> Unit,
    onDeleteRest: (Long) -> Unit,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    activeSetIndex: Int? = null,
    completedSetIndices: Set<Int> = emptySet(),
    onJumpToSet: ((Int) -> Unit)? = null,
    showDuplicateAction: Boolean = true,
    showReorderButtonsInMenu: Boolean = true
) {
    val reducedMotion = rememberReducedMotion()
    val semantic = LocalCadenceSemanticColors.current
    var showMenu by remember { mutableStateOf(false) }
    var cardTopLeft by remember { mutableStateOf(Offset.Zero) }
    val resolvedSets = remember(exercise) { exercise.resolvedSets() }

    val isBeingDragged = dragState.draggedItem?.dragKey == dragItem.dragKey
    val dragAlpha by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.28f else 1f,
        label = "exercise_drag_alpha"
    )
    val isRestHoveringCollapsed = dragState.isDragging &&
        dragState.draggedItem is EditorDragItem.RestItem &&
        dragState.hoveredCollapsedExerciseId == exercise.id

    // Track collapsed multi-set standalone exercise bounds so dragging a Rest over it auto-expands
    val canAcceptInlineRests = !insideSuperset && !exercise.isDropset && resolvedSets.size >= 2
    DisposableEffect(exercise.id, isExpanded, canAcceptInlineRests) {
        onDispose {
            dragState.collapsedMultiSetExerciseBounds.remove(exercise.id)
            if (!isExpanded || !canAcceptInlineRests) {
                for (i in 0 until 20) {
                    dragState.betweenSetBounds.remove(exercise.id to i)
                }
            }
        }
    }

    val arrowRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "exercise_expand_arrow"
    )

    val containerColor = when {
        isRestHoveringCollapsed -> semantic.restSurface.copy(alpha = 0.5f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        insideSuperset -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isRestHoveringCollapsed -> semantic.restAccent
        isSelected -> MaterialTheme.colorScheme.primary
        isExpanded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = dragAlpha }
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                cardTopLeft = bounds.topLeft
                if (canAcceptInlineRests && !isExpanded) {
                    dragState.collapsedMultiSetExerciseBounds[exercise.id] = bounds
                } else {
                    dragState.collapsedMultiSetExerciseBounds.remove(exercise.id)
                }
            }
            .testTag("editor_exercise_card_${exercise.id}"),
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            if (isSelected || isExpanded || isRestHoveringCollapsed) 1.4.dp else 1.dp,
            borderColor
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Collapsed Header Row (Only DragHandle triggers drag, never the whole card)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (selectionMode) onToggleSelect() else onToggleExpand()
                    }
                    .padding(
                        start = 2.dp,
                        end = 2.dp,
                        top = if (compact) 4.dp else 8.dp,
                        bottom = if (compact) 4.dp else 8.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectionMode) {
                    IconButton(
                        onClick = onToggleSelect,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("select_exercise_checkbox_${exercise.id}")
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = "Select ${exercise.exerciseName}",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    SequenceDragHandle(
                        dragItem = dragItem,
                        dragState = dragState,
                        itemTopLeftInRoot = cardTopLeft,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        contentDescription = "Drag to reorder ${exercise.exerciseName}",
                        onDragCommit = onDragCommit,
                        sizeDp = 48,
                        modifier = Modifier.testTag("drag_handle_exercise_${exercise.id}")
                    )
                }

                Spacer(Modifier.width(if (compact) 0.dp else 2.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = exercise.exerciseName,
                            style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (supersetIndexLabel != null) {
                            TagBadge(supersetIndexLabel, isAccent = true)
                        }
                        if (exercise.isDropset) {
                            TagBadge("Dropset")
                        }
                    }
                    Spacer(Modifier.height(if (compact) 1.dp else 3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = exercise.compactSummary(weightUnit),
                            style = NumericTextStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (completedSetIndices.isNotEmpty()) {
                            Text(
                                text = "· ${completedSetIndices.size}/${resolvedSets.size} done",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.successTone,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    val inlineCount = inlineRestsBySet.values.sumOf { it.size }
                    if (inlineCount > 0 && !isExpanded) {
                        Spacer(Modifier.height(3.dp))
                        val autoCount = inlineRestsBySet.values.flatten().count { it.isAutoGenerated }
                        val restSummaryText = if (autoCount == inlineCount && exercise.autoRestBetweenSets) {
                            "Auto rest · ${Formatters.formatDurationVerbose(exercise.autoRestDurationSeconds)} ×$inlineCount"
                        } else {
                            "$inlineCount between-set rest${if (inlineCount > 1) "s" else ""}"
                        }
                        Text(
                            text = restSummaryText,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.restAccent
                        )
                    }
                }

                // Expand / Collapse Arrow
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("expand_exercise_${exercise.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "Collapse ${exercise.exerciseName}" else "Expand ${exercise.exerciseName}",
                        tint = if (isExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer {
                            rotationZ = if (reducedMotion) (if (isExpanded) 180f else 0f) else arrowRotation
                        }
                    )
                }

                // Overflow Actions
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("exercise_menu_${exercise.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More actions for ${exercise.exerciseName}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    CadenceAnchoredMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        CadenceMenuItem(
                            text = "Edit details",
                            icon = Icons.Outlined.Edit,
                            onClick = {
                                showMenu = false
                                onEditDetails()
                            }
                        )
                        if (showDuplicateAction) {
                            CadenceMenuItem(
                                text = "Duplicate exercise",
                                icon = Icons.Outlined.FileCopy,
                                onClick = {
                                    showMenu = false
                                    onDuplicate()
                                }
                            )
                        }
                        if (showReorderButtonsInMenu && !insideSuperset && canMoveUp) {
                            CadenceMenuItem(
                                text = "Move up",
                                icon = Icons.Rounded.ArrowUpward,
                                onClick = {
                                    showMenu = false
                                    onMoveUp()
                                }
                            )
                        }
                        if (showReorderButtonsInMenu && !insideSuperset && canMoveDown) {
                            CadenceMenuItem(
                                text = "Move down",
                                icon = Icons.Rounded.ArrowDownward,
                                onClick = {
                                    showMenu = false
                                    onMoveDown()
                                }
                            )
                        }
                        if (onRemoveFromSuperset != null) {
                            CadenceMenuItem(
                                text = "Remove from superset",
                                icon = Icons.Rounded.LinkOff,
                                onClick = {
                                    showMenu = false
                                    onRemoveFromSuperset()
                                }
                            )
                        } else if (!insideSuperset && canGroupSuperset) {
                            CadenceMenuItem(
                                text = "Group into superset",
                                icon = Icons.Rounded.Link,
                                accent = true,
                                onClick = {
                                    showMenu = false
                                    onGroupSuperset()
                                }
                            )
                        }
                        CadenceMenuDivider()
                        CadenceMenuItem(
                            text = "Delete exercise",
                            icon = Icons.Outlined.DeleteOutline,
                            destructive = true,
                            onClick = {
                                showMenu = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            // Smoothly Expandable Individual Sets / Dropset Stages + Inline Between-Set Rest Drops
            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reducedMotion) fadeIn() else fadeIn() + expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
                exit = if (reducedMotion) fadeOut() else fadeOut() + shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(2.dp))

                    resolvedSets.forEachIndexed { idx, setItem ->
                        InlineEditableSetRow(
                            exerciseId = exercise.id,
                            label = exercise.setOrStageLabel(idx),
                            isDropset = exercise.isDropset,
                            setItem = setItem,
                            weightUnit = weightUnit,
                            canDelete = resolvedSets.size > 1,
                            isActive = activeSetIndex == idx,
                            isCompleted = idx in completedSetIndices,
                            onJumpToSet = onJumpToSet?.let { jump -> { jump(idx) } },
                            onUpdate = { w, r -> onUpdateSet(idx, w, r) },
                            onDelete = { onRemoveSet(idx) }
                        )

                        // Dropset stage transition connector (never allows rest between stages)
                        if (exercise.isDropset && idx < resolvedSets.lastIndex) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.South,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Immediate weight drop · No rest",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // Between-set rest slots & existing inline rests for standalone multi-set exercises
                        if (canAcceptInlineRests && idx < resolvedSets.lastIndex) {
                            val inlineRestsHere = inlineRestsBySet[idx].orEmpty()
                            val currentTarget = dragState.dropTarget
                            val isHoveredHere = currentTarget is EditorDropTarget.BetweenSets &&
                                currentTarget.exerciseId == exercise.id &&
                                currentTarget.afterSetIndex == idx
                            val isDraggingRest = dragState.isDragging && dragState.draggedItem is EditorDragItem.RestItem

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = if (isDraggingRest || inlineRestsHere.isNotEmpty()) 14.dp else 4.dp)
                                    .onGloballyPositioned { coords ->
                                        dragState.betweenSetBounds[exercise.id to idx] =
                                            coords.boundsInRoot() to exercise.exerciseName
                                    },
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (isHoveredHere) {
                                    DropInsertionLine(
                                        accentColor = semantic.restAccent,
                                        label = "Drop rest between Set ${idx + 1} & Set ${idx + 2}"
                                    )
                                }

                                inlineRestsHere.forEach { inlineRest ->
                                    InlineBetweenSetRestRow(
                                        restItem = inlineRest,
                                        dragState = dragState,
                                        onEdit = { onEditRest(inlineRest) },
                                        onDelete = { onDeleteRest(inlineRest.id) },
                                        onDragCommit = onDragCommit
                                    )
                                }
                            }
                        }
                    }

                    if (canAcceptInlineRests && inlineRestsBySet.isEmpty()) {
                        Text(
                            text = "Tip: Drag a Rest item between sets to schedule rest after a specific set.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    // Machine settings pills & previous performance when available
                    if (exercise.machineSettings.isNotEmpty()) {
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            exercise.machineSettings.forEach { setting ->
                                TagBadge("${setting.label}: ${setting.value}")
                            }
                        }
                    }

                    exercise.previousPerformance?.let { prev ->
                        Text(
                            text = if (prev.isDropset && prev.stageSummaries.isNotEmpty()) {
                                "Last (${prev.sessionDate.formatShortDate()}): ${prev.stageSummaries.joinToString(" · ")}"
                            } else {
                                "Last (${prev.sessionDate.formatShortDate()}): ${prev.setsCompleted} × ${prev.repsSummary} @ ${prev.weightSummary} $weightUnit"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onAddSet,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("inline_add_set_${exercise.id}")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (exercise.isDropset) "Add dropset stage" else "Add set",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        TextButton(
                            onClick = onEditDetails,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit details")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineBetweenSetRestRow(
    restItem: ProgramRestItem,
    dragState: ProgramEditorDragState,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val dragItem = remember(restItem) { EditorDragItem.RestItem(restItem) }
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var rowTopLeft by remember { mutableStateOf(Offset.Zero) }

    val isBeingDragged = dragState.draggedItem?.dragKey == dragItem.dragKey
    val alpha by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.28f else 1f,
        label = "inline_rest_drag_alpha"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
            .onGloballyPositioned { coords ->
                rowCoords = coords
                rowTopLeft = coords.boundsInRoot().topLeft
            }
            .pointerInput(restItem) {
                var lastTarget: EditorDropTarget? = null
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        val coords = rowCoords
                        val pointerInRoot = if (coords != null && coords.isAttached) {
                            coords.localToRoot(localOffset)
                        } else {
                            rowTopLeft + localOffset
                        }
                        val topLeft = if (coords != null && coords.isAttached) {
                            coords.localToRoot(Offset.Zero)
                        } else {
                            rowTopLeft
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragState.startDrag(
                            item = dragItem,
                            pointerInRoot = pointerInRoot,
                            itemTopLeftInRoot = topLeft
                        )
                        lastTarget = dragState.dropTarget
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (!dragState.rootOwnsActivePointer) {
                            val coords = rowCoords
                            val next = if (coords != null && coords.isAttached) {
                                dragState.updatePointerAbsolute(coords.localToRoot(change.position))
                            } else {
                                dragState.updatePointer(dragAmount)
                            }
                            if (next != null && next != lastTarget) {
                                lastTarget = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            val result = dragState.endDrag()
                            if (result != null) {
                                if (result.second != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDragCommit(result.first, result.second)
                            }
                        }
                    },
                    onDragCancel = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            dragState.cancel()
                        }
                    }
                )
            }
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onEdit)
            .testTag("inline_between_rest_${restItem.id}"),
        color = semantic.restSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, semantic.restBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (restItem.isAutoGenerated) 12.dp else 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!restItem.isAutoGenerated) {
                SequenceDragHandle(
                    dragItem = dragItem,
                    dragState = dragState,
                    itemTopLeftInRoot = rowTopLeft,
                    tint = semantic.restAccent,
                    contentDescription = "Drag to move between-set rest",
                    onDragCommit = onDragCommit
                )
            }
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = semantic.restAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Rest · ${Formatters.formatDurationVerbose(restItem.durationSeconds)}",
                style = NumericTextStyles.metricSmall,
                fontWeight = FontWeight.SemiBold,
                color = semantic.onRestSurface,
                modifier = Modifier.weight(1f)
            )
            if (restItem.isAutoGenerated) {
                Surface(
                    color = semantic.restAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.restAccent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove between-set rest",
                    tint = semantic.restAccent,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun SupersetBetweenRoundRestRow(
    restItem: ProgramRestItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onEdit)
            .testTag("superset_round_rest_${restItem.id}"),
        color = semantic.restSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, semantic.restBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = semantic.restAccent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Rest · ${Formatters.formatDurationVerbose(restItem.durationSeconds)}",
                style = NumericTextStyles.metricSmall,
                fontWeight = FontWeight.SemiBold,
                color = semantic.onRestSurface,
                modifier = Modifier.weight(1f)
            )
            if (restItem.isAutoGenerated) {
                Surface(
                    color = semantic.restAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Auto",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.restAccent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove round rest",
                    tint = semantic.restAccent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineEditableSetRow(
    exerciseId: Long,
    label: String,
    isDropset: Boolean,
    setItem: ProgramSetItem,
    weightUnit: String,
    canDelete: Boolean,
    onUpdate: (Double, Int) -> Unit,
    onDelete: () -> Unit,
    isActive: Boolean = false,
    isCompleted: Boolean = false,
    onJumpToSet: (() -> Unit)? = null
) {
    val semantic = LocalCadenceSemanticColors.current
    var repsText by remember(exerciseId, setItem.setIndex) {
        mutableStateOf(setItem.plannedReps.toString())
    }
    var weightText by remember(exerciseId, setItem.setIndex) {
        mutableStateOf(Formatters.formatWeightNumber(setItem.plannedWeight))
    }
    var repsFocused by remember { mutableStateOf(false) }
    var weightFocused by remember { mutableStateOf(false) }

    LaunchedEffect(setItem.plannedReps, repsFocused) {
        if (!repsFocused && repsText.toIntOrNull() != setItem.plannedReps) {
            repsText = setItem.plannedReps.toString()
        }
    }
    LaunchedEffect(setItem.plannedWeight, weightFocused) {
        val currentParsed = weightText.toDoubleOrNull()
        if (!weightFocused && (currentParsed == null || kotlin.math.abs(currentParsed - setItem.plannedWeight) > 0.001)) {
            weightText = Formatters.formatWeightNumber(setItem.plannedWeight)
        }
    }

    val rowBg = when {
        isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
        isCompleted -> semantic.successTone.copy(alpha = 0.09f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val rowBorder = when {
        isActive -> MaterialTheme.colorScheme.primary
        isCompleted -> semantic.successTone.copy(alpha = 0.42f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = rowBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(if (isActive) 1.3.dp else 1.dp, rowBorder),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onJumpToSet != null) {
                    Modifier.clickable(onClick = onJumpToSet)
                } else {
                    Modifier
                }
            )
            .testTag("inline_set_row_${exerciseId}_${setItem.setIndex}")
    ) {
        if (isDropset) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove $label",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactMetricInput(
                        value = weightText,
                        suffix = weightUnit,
                        isDecimal = true,
                        isFocused = weightFocused,
                        onFocusChanged = { weightFocused = it },
                        onValueChange = { input ->
                            if (input.length <= 6 && input.all { it.isDigit() || it == '.' }) {
                                weightText = input
                                input.toDoubleOrNull()?.let { w ->
                                    onUpdate(w, repsText.toIntOrNull()?.takeIf { it > 0 } ?: setItem.plannedReps)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.1f)
                            .testTag("inline_set_weight_${exerciseId}_${setItem.setIndex}")
                    )
                    CompactMetricInput(
                        value = repsText,
                        suffix = "reps",
                        isDecimal = false,
                        isFocused = repsFocused,
                        onFocusChanged = { repsFocused = it },
                        onValueChange = { input ->
                            if (input.length <= 3 && input.all { it.isDigit() }) {
                                repsText = input
                                input.toIntOrNull()?.takeIf { it > 0 }?.let { r ->
                                    onUpdate(weightText.toDoubleOrNull() ?: setItem.plannedWeight, r)
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inline_set_reps_${exerciseId}_${setItem.setIndex}")
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .width(56.dp)
                        .then(
                            if (onJumpToSet != null) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onJumpToSet)
                                    .padding(vertical = 2.dp)
                            } else Modifier
                        )
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isCompleted && !isActive) semantic.successTone else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (isActive) {
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    } else if (isCompleted) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.successTone,
                            maxLines = 1
                        )
                    }
                }

                CompactMetricInput(
                    value = repsText,
                    suffix = "reps",
                    isDecimal = false,
                    isFocused = repsFocused,
                    onFocusChanged = { repsFocused = it },
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all { it.isDigit() }) {
                            repsText = input
                            input.toIntOrNull()?.takeIf { it > 0 }?.let { r ->
                                onUpdate(weightText.toDoubleOrNull() ?: setItem.plannedWeight, r)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inline_set_reps_${exerciseId}_${setItem.setIndex}")
                )

                CompactMetricInput(
                    value = weightText,
                    suffix = weightUnit,
                    isDecimal = true,
                    isFocused = weightFocused,
                    onFocusChanged = { weightFocused = it },
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() || it == '.' }) {
                            weightText = input
                            input.toDoubleOrNull()?.let { w ->
                                onUpdate(w, repsText.toIntOrNull()?.takeIf { it > 0 } ?: setItem.plannedReps)
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1.1f)
                        .testTag("inline_set_weight_${exerciseId}_${setItem.setIndex}")
                )

                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove $label",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactMetricInput(
    value: String,
    suffix: String,
    isDecimal: Boolean,
    isFocused: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.defaultMinSize(minHeight = 44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = NumericTextStyles.metricSmall.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isDecimal) KeyboardType.Decimal else KeyboardType.Number
                ),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { onFocusChanged(it.isFocused) }
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = suffix,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RestSequenceCard(
    restItem: ProgramRestItem,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    dragState: ProgramEditorDragState,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isCurrent: Boolean = false,
    isCompleted: Boolean = false,
    subtitleOverride: String? = null,
    onSelectCard: (() -> Unit)? = null
) {
    val semantic = LocalCadenceSemanticColors.current
    val haptic = LocalHapticFeedback.current
    var showMenu by remember { mutableStateOf(false) }
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var cardTopLeft by remember { mutableStateOf(Offset.Zero) }
    val dragItem = remember(restItem) { EditorDragItem.RestItem(restItem) }

    val isBeingDragged = dragState.draggedItem?.dragKey == dragItem.dragKey
    val dragAlpha by animateFloatAsState(
        targetValue = if (isBeingDragged) 0.28f else 1f,
        label = "rest_drag_alpha"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = dragAlpha }
            .onGloballyPositioned { coords ->
                cardCoords = coords
                cardTopLeft = coords.boundsInRoot().topLeft
            }
            .pointerInput(restItem) {
                var lastTarget: EditorDropTarget? = null
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        val coords = cardCoords
                        val pointerInRoot = if (coords != null && coords.isAttached) {
                            coords.localToRoot(localOffset)
                        } else {
                            cardTopLeft + localOffset
                        }
                        val topLeft = if (coords != null && coords.isAttached) {
                            coords.localToRoot(Offset.Zero)
                        } else {
                            cardTopLeft
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragState.startDrag(
                            item = dragItem,
                            pointerInRoot = pointerInRoot,
                            itemTopLeftInRoot = topLeft
                        )
                        lastTarget = dragState.dropTarget
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        if (!dragState.rootOwnsActivePointer) {
                            val coords = cardCoords
                            val next = if (coords != null && coords.isAttached) {
                                dragState.updatePointerAbsolute(coords.localToRoot(change.position))
                            } else {
                                dragState.updatePointer(dragAmount)
                            }
                            if (next != null && next != lastTarget) {
                                lastTarget = next
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            val result = dragState.endDrag()
                            if (result != null) {
                                if (result.second != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onDragCommit(result.first, result.second)
                            }
                        }
                    },
                    onDragCancel = {
                        if (dragState.isDragging && !dragState.rootOwnsActivePointer) {
                            dragState.cancel()
                        }
                    }
                )
            }
            .clip(RoundedCornerShape(if (compact) 12.dp else 14.dp))
            .clickable(onClick = { onSelectCard?.invoke() ?: onEdit() })
            .testTag("editor_rest_card_${restItem.id}"),
        color = if (isCurrent) semantic.restAccent.copy(alpha = 0.16f) else semantic.restSurface,
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        border = BorderStroke(
            if (isCurrent) 1.5.dp else 1.2.dp,
            if (isCurrent) semantic.restAccent else semantic.restBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 2.dp,
                    end = 2.dp,
                    top = if (compact) 4.dp else 8.dp,
                    bottom = if (compact) 4.dp else 8.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SequenceDragHandle(
                dragItem = dragItem,
                dragState = dragState,
                itemTopLeftInRoot = cardTopLeft,
                tint = semantic.restAccent,
                contentDescription = "Drag to move rest item",
                onDragCommit = onDragCommit,
                sizeDp = 48,
                modifier = Modifier.testTag("drag_handle_rest_${restItem.id}")
            )

            Box(
                modifier = Modifier
                    .size(if (compact) 30.dp else 34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(semantic.restAccent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = "Rest period",
                    tint = semantic.restAccent,
                    modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                )
            }

            Spacer(Modifier.width(if (compact) 8.dp else 10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "REST",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = semantic.restAccent
                    )
                    Text(
                        text = Formatters.formatDurationVerbose(restItem.durationSeconds),
                        style = if (compact) NumericTextStyles.metricSmall else NumericTextStyles.metricMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.onRestSurface
                    )
                    if (isCurrent) {
                        Text(
                            text = "Current",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.restAccent
                        )
                    } else if (isCompleted) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.successTone
                        )
                    }
                }
                if (!compact || subtitleOverride != null) {
                    Text(
                        text = subtitleOverride ?: if (restItem.repeatBetweenSets) {
                            "Repeats between sets · Drag onto any set gap"
                        } else {
                            "Drag anywhere in sequence or between sets"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.onRestSurface.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("rest_menu_${restItem.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Rest actions",
                        tint = semantic.restAccent
                    )
                }
                CadenceAnchoredMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    CadenceMenuItem(
                        text = "Edit duration",
                        icon = Icons.Outlined.Edit,
                        onClick = {
                            showMenu = false
                            onEdit()
                        }
                    )
                    if (canMoveUp) {
                        CadenceMenuItem(
                            text = "Move up",
                            icon = Icons.Rounded.ArrowUpward,
                            onClick = {
                                showMenu = false
                                onMoveUp()
                            }
                        )
                    }
                    if (canMoveDown) {
                        CadenceMenuItem(
                            text = "Move down",
                            icon = Icons.Rounded.ArrowDownward,
                            onClick = {
                                showMenu = false
                                onMoveDown()
                            }
                        )
                    }
                    CadenceMenuDivider()
                    CadenceMenuItem(
                        text = "Remove rest",
                        icon = Icons.Outlined.DeleteOutline,
                        destructive = true,
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun FusedSupersetBlock(
    groupId: String,
    exercises: List<ProgramExerciseItem>,
    supersetRoundRests: Map<Int, List<ProgramRestItem>> = emptyMap(),
    expandedExerciseIds: Set<Long>,
    weightUnit: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    hasAvailableStandaloneExercises: Boolean,
    selectionMode: Boolean,
    selectedForSuperset: Set<Long>,
    dragState: ProgramEditorDragState,
    onToggleExpand: (Long) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onEditExercise: (ProgramExerciseItem) -> Unit,
    onDuplicateExercise: (Long) -> Unit = {},
    onUpdateSet: (ProgramExerciseItem, Int, Double, Int) -> Unit,
    onAddSet: (ProgramExerciseItem) -> Unit,
    onRemoveSet: (ProgramExerciseItem, Int) -> Unit,
    onRemoveFromSuperset: (Long) -> Unit,
    onDeleteExercise: (Long) -> Unit,
    onAddExerciseToGroup: () -> Unit,
    onMoveBlockUp: () -> Unit,
    onMoveBlockDown: () -> Unit,
    onDissolveSuperset: (String) -> Unit,
    onEditRest: (ProgramRestItem) -> Unit,
    onDeleteRest: (Long) -> Unit,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    activeSetByExerciseId: Map<Long, Int> = emptyMap(),
    completedSetsByExerciseId: Map<Long, Set<Int>> = emptyMap(),
    onJumpToSet: ((Long, Int) -> Unit)? = null,
    showDissolveAction: Boolean = true,
    showReorderButtons: Boolean = true,
    showDuplicateAction: Boolean = true
) {
    val semantic = LocalCadenceSemanticColors.current
    var blockTopLeft by remember { mutableStateOf(Offset.Zero) }
    var showAllRounds by remember(groupId) { mutableStateOf(false) }
    val blockDragItem = remember(groupId, exercises) {
        EditorDragItem.SupersetBlock(groupId, exercises)
    }

    val isBlockDragged = dragState.draggedItem?.dragKey == blockDragItem.dragKey
    val blockAlpha by animateFloatAsState(
        targetValue = if (isBlockDragged) 0.28f else 1f,
        label = "superset_drag_alpha"
    )
    val executionRounds = remember(exercises) {
        WorkoutSequenceBuilder.buildSupersetExecutionRounds(exercises)
    }

    DisposableEffect(groupId, exercises.size) {
        onDispose {
            for (i in 0 until 12) {
                dragState.supersetMemberBounds.remove(groupId to i)
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = blockAlpha }
            .onGloballyPositioned { coords ->
                blockTopLeft = coords.boundsInRoot().topLeft
            }
            .testTag("fused_superset_container_$groupId"),
        color = semantic.supersetSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.5.dp, semantic.supersetBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Combined Superset Header with Whole-Block Drag Handle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    SequenceDragHandle(
                        dragItem = blockDragItem,
                        dragState = dragState,
                        itemTopLeftInRoot = blockTopLeft,
                        tint = MaterialTheme.colorScheme.primary,
                        contentDescription = "Drag to move superset block",
                        onDragCommit = onDragCommit,
                        modifier = Modifier.testTag("drag_handle_superset_$groupId")
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "SUPERSET · ${exercises.size} EXERCISES",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${executionRounds.size} alternating round${if (executionRounds.size == 1) "" else "s"} · No mid-rest",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showReorderButtons && canMoveUp) {
                        IconButton(onClick = onMoveBlockUp, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Move superset up",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (showReorderButtons && canMoveDown) {
                        IconButton(onClick = onMoveBlockDown, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "Move superset down",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (showDissolveAction) {
                        TextButton(
                            onClick = { onDissolveSuperset(groupId) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("dissolve_superset_button")
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Dissolve", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Member Exercises (draggable inside this superset without breaking the group)
            val currentMemberTarget = dragState.dropTarget as? EditorDropTarget.SupersetMemberSlot
            val activeMemberDropSlot = if (currentMemberTarget?.groupId == groupId) {
                currentMemberTarget.slotIndex
            } else {
                null
            }

            exercises.forEachIndexed { idx, exercise ->
                if (activeMemberDropSlot == idx) {
                    DropInsertionLine(accentColor = MaterialTheme.colorScheme.primary)
                }

                ExpandableExerciseCard(
                    exercise = exercise,
                    weightUnit = weightUnit,
                    isExpanded = exercise.id in expandedExerciseIds,
                    insideSuperset = true,
                    supersetIndexLabel = "${idx + 1}/${exercises.size}",
                    canMoveUp = false,
                    canMoveDown = false,
                    canGroupSuperset = false,
                    selectionMode = selectionMode,
                    isSelected = exercise.id in selectedForSuperset,
                    dragItem = EditorDragItem.SupersetMember(groupId, exercise),
                    dragState = dragState,
                    inlineRestsBySet = emptyMap(),
                    onToggleExpand = { onToggleExpand(exercise.id) },
                    onToggleSelect = { onToggleSelect(exercise.id) },
                    onEditDetails = { onEditExercise(exercise) },
                    onDuplicate = { onDuplicateExercise(exercise.id) },
                    onUpdateSet = { setIdx, w, r -> onUpdateSet(exercise, setIdx, w, r) },
                    onAddSet = { onAddSet(exercise) },
                    onRemoveSet = { setIdx -> onRemoveSet(exercise, setIdx) },
                    onMoveUp = {},
                    onMoveDown = {},
                    onRemoveFromSuperset = { onRemoveFromSuperset(exercise.id) },
                    onDelete = { onDeleteExercise(exercise.id) },
                    onEditRest = onEditRest,
                    onDeleteRest = onDeleteRest,
                    onDragCommit = onDragCommit,
                    compact = compact,
                    activeSetIndex = activeSetByExerciseId[exercise.id],
                    completedSetIndices = completedSetsByExerciseId[exercise.id].orEmpty(),
                    onJumpToSet = onJumpToSet?.let { jump -> { setIdx -> jump(exercise.id, setIdx) } },
                    showDuplicateAction = showDuplicateAction,
                    showReorderButtonsInMenu = showReorderButtons,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        dragState.supersetMemberBounds[groupId to idx] = coords.boundsInRoot()
                    }
                )

                if (idx < exercises.lastIndex) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(14.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Direct transition · No rest",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (activeMemberDropSlot == exercises.size) {
                DropInsertionLine(accentColor = MaterialTheme.colorScheme.primary)
            }

            // Alternating Execution Order Preview inside the Fused Container
            if (executionRounds.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("superset_execution_order_$groupId")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Execution order",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (executionRounds.size > 2) {
                                Text(
                                    text = if (showAllRounds) "Show less" else "All ${executionRounds.size} rounds",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showAllRounds = !showAllRounds }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        val visibleRounds = if (showAllRounds) executionRounds else executionRounds.take(2)
                        visibleRounds.forEach { round ->
                            val roundIdx = round.roundNumber - 1
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "R${round.roundNumber}",
                                    style = NumericTextStyles.metricSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(24.dp)
                                )
                                Text(
                                    text = round.steps.joinToString("  →  ") { step ->
                                        "${step.exerciseName} (${step.setLabel})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (roundIdx < executionRounds.lastIndex) {
                                supersetRoundRests[roundIdx].orEmpty().forEach { roundRest ->
                                    SupersetBetweenRoundRestRow(
                                        restItem = roundRest,
                                        onEdit = { onEditRest(roundRest) },
                                        onDelete = { onDeleteRest(roundRest.id) }
                                    )
                                }
                            }
                        }

                        if (!showAllRounds && executionRounds.size > 2) {
                            Text(
                                text = "+${executionRounds.size - 2} more alternating round${if (executionRounds.size - 2 > 1) "s" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (supersetRoundRests.isNotEmpty()) {
                                "Auto rest runs only after each complete round — never between paired exercises."
                            } else {
                                "Rest runs only after the full superset finishes."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (hasAvailableStandaloneExercises) {
                OutlinedButton(
                    onClick = onAddExerciseToGroup,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add exercise to superset", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun RestItemEditorDialog(
    editingRest: ProgramRestItem?,
    defaultRestSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (durationSeconds: Int, repeatBetweenSets: Boolean) -> Unit,
    onDelete: (() -> Unit)? = null,
    showRepeatBetweenSets: Boolean = true,
    helperMessage: String? = null,
    titleOverride: String? = null,
    confirmLabelOverride: String? = null,
    confirmButtonTestTag: String = "confirm_rest_item_button",
    closeButtonTestTag: String = "close_rest_dialog_button"
) {
    val semantic = LocalCadenceSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val presets = remember { listOf(30, 60, 90, 120, 180) }

    var seconds by remember(editingRest) {
        mutableIntStateOf((editingRest?.durationSeconds ?: defaultRestSeconds).coerceIn(5, 900))
    }
    var repeatBetweenSets by remember(editingRest) {
        mutableStateOf(editingRest?.repeatBetweenSets ?: false)
    }
    var showCustomInput by remember(editingRest) { mutableStateOf(false) }
    var customSecondsDraft by remember(editingRest, showCustomInput) {
        mutableStateOf(seconds.toString())
    }

    val isInlineBetweenSets = editingRest?.isInlineBetweenSets == true
    val isSupersetRoundRest = editingRest?.isSupersetRoundRest == true
    val isTargetedInline = isInlineBetweenSets || isSupersetRoundRest
    val isPresetMatched = seconds in presets

    val headerSubtitle = when {
        helperMessage != null -> helperMessage
        editingRest == null -> "Insert a timed recovery block into your workout sequence."
        editingRest.isAutoGenerated && isSupersetRoundRest ->
            "Updates automatic recovery after each completed superset round."
        editingRest.isAutoGenerated ->
            "Updates automatic between-set recovery for this exercise."
        isTargetedInline ->
            "Adjust recovery placed directly after Set ${(editingRest.afterSetIndex ?: 0) + 1}."
        else -> "Adjust rest timer duration and set-repetition behavior."
    }

    fun applyValidatedCustomSeconds() {
        val parsed = customSecondsDraft.trim().toIntOrNull()
        if (parsed != null) {
            seconds = parsed.coerceIn(5, 900)
            customSecondsDraft = seconds.toString()
        }
        showCustomInput = false
    }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.REST,
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CadenceSecondaryButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                    CadencePrimaryButton(
                        onClick = {
                            onConfirm(seconds, if (isTargetedInline || !showRepeatBetweenSets) false else repeatBetweenSets)
                        },
                        modifier = Modifier
                            .weight(1.35f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag(confirmButtonTestTag)
                    ) {
                        Text(
                            text = confirmLabelOverride ?: if (editingRest == null) "Add Rest" else "Save",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Remove rest",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AvenzoMessageHeader(
                title = titleOverride ?: if (editingRest == null) "Add Rest" else "Edit Rest",
                subtitle = headerSubtitle,
                eyebrow = "RECOVERY INTERVAL",
                tone = AvenzoMessageTone.REST,
                onClose = onDismiss,
                closeButtonTestTag = closeButtonTestTag
            )

            Spacer(Modifier.height(18.dp))

            // Hero Duration Focal Stage
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RestDurationStepButton(
                            deltaLabel = "15s",
                            icon = Icons.Rounded.Remove,
                            contentDescription = "Subtract 15 seconds",
                            enabled = seconds > 5,
                            onClick = {
                                seconds = (seconds - 15).coerceAtLeast(5)
                                customSecondsDraft = seconds.toString()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.testTag("rest_minus_15_button")
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    customSecondsDraft = seconds.toString()
                                    showCustomInput = !showCustomInput
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedContent(
                                targetState = seconds,
                                transitionSpec = {
                                    val dur = if (reducedMotion) 0 else 130
                                    fadeIn(tween(dur)) togetherWith fadeOut(tween((dur * 0.8f).toInt()))
                                },
                                label = "rest_duration_readout"
                            ) { targetSeconds ->
                                Text(
                                    text = Formatters.formatDurationVerbose(targetSeconds),
                                    style = NumericTextStyles.timerDisplay.copy(
                                        fontSize = 32.sp,
                                        lineHeight = 36.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.testTag("rest_duration_display")
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (showCustomInput) {
                                    "Editing exact seconds"
                                } else if (seconds >= 60) {
                                    "${seconds}s total · Tap for exact"
                                } else {
                                    "Tap duration for exact"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showCustomInput) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        RestDurationStepButton(
                            deltaLabel = "15s",
                            icon = Icons.Rounded.Add,
                            contentDescription = "Add 15 seconds",
                            enabled = seconds < 900,
                            onClick = {
                                seconds = (seconds + 15).coerceAtMost(900)
                                customSecondsDraft = seconds.toString()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.testTag("rest_plus_15_button")
                        )
                    }

                    AnimatedVisibility(
                        visible = showCustomInput,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customSecondsDraft,
                                    onValueChange = { input ->
                                        if (input.length <= 3 && input.all { it.isDigit() }) {
                                            customSecondsDraft = input
                                            input.toIntOrNull()?.let { v ->
                                                if (v in 5..900) seconds = v
                                            }
                                        }
                                    },
                                    label = { Text("Seconds (5–900)") },
                                    singleLine = true,
                                    textStyle = NumericTextStyles.metricMedium,
                                    colors = cadenceOutlinedTextFieldColors(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { applyValidatedCustomSeconds() }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("rest_custom_seconds_input")
                                )
                                CadencePrimaryButton(
                                    onClick = { applyValidatedCustomSeconds() },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text("Set", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isPresetMatched) {
                        Formatters.formatRestShort(seconds)
                    } else {
                        "Custom · ${Formatters.formatDurationVerbose(seconds)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPresetMatched) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            Spacer(Modifier.height(8.dp))

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSingleRow = maxWidth >= 296.dp
                if (useSingleRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        presets.forEach { preset ->
                            val selected = seconds == preset
                            CadenceSelectableOptionChip(
                                text = Formatters.formatRestShort(preset),
                                selected = selected,
                                horizontalPadding = 4.dp,
                                textStyle = NumericTextStyles.metricSmall.copy(fontSize = 12.sp),
                                minHeight = 44.dp,
                                onClick = {
                                    seconds = preset
                                    customSecondsDraft = preset.toString()
                                    showCustomInput = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rest_preset_$preset")
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.chunked(3).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPresets.forEach { preset ->
                                    val selected = seconds == preset
                                    CadenceSelectableOptionChip(
                                        text = Formatters.formatRestShort(preset),
                                        selected = selected,
                                        horizontalPadding = 6.dp,
                                        textStyle = NumericTextStyles.metricSmall,
                                        minHeight = 44.dp,
                                        onClick = {
                                            seconds = preset
                                            customSecondsDraft = preset.toString()
                                            showCustomInput = false
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("rest_preset_$preset")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            if (showRepeatBetweenSets && !isTargetedInline) {
                val toggleBg by animateColorAsState(
                    targetValue = if (repeatBetweenSets) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (semantic.isDark) 0.42f else 0.5f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    animationSpec = tween(if (reducedMotion) 0 else 150),
                    label = "repeat_toggle_bg"
                )
                val toggleBorder by animateColorAsState(
                    targetValue = if (repeatBetweenSets) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    animationSpec = tween(if (reducedMotion) 0 else 150),
                    label = "repeat_toggle_border"
                )

                Surface(
                    color = toggleBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, toggleBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            repeatBetweenSets = !repeatBetweenSets
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        .testTag("repeat_between_sets_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (repeatBetweenSets) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = null,
                                tint = if (repeatBetweenSets) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Repeat between sets",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Optional",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (repeatBetweenSets) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Insert this rest between every set of the previous exercise.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Switch(
                            checked = repeatBetweenSets,
                            onCheckedChange = { checked ->
                                repeatBetweenSets = checked
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("repeat_between_sets_switch")
                        )
                    }
                }
            } else if (isTargetedInline) {
                val helperNote = when {
                    editingRest?.isAutoGenerated == true && isSupersetRoundRest ->
                        "Automatic rest after Superset Round ${(editingRest.afterSetIndex ?: 0) + 1}. Saving updates all automatic round rests for this superset."
                    editingRest?.isAutoGenerated == true ->
                        "Automatic rest after Set ${(editingRest.afterSetIndex ?: 0) + 1}. Saving updates all automatic rests for this exercise."
                    else ->
                        "Placed directly after Set ${(editingRest?.afterSetIndex ?: 0) + 1}. Drag to reposition anywhere."
                }
                Surface(
                    color = semantic.restSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, semantic.restBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = semantic.restAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = helperNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onRestSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestDurationStepButton(
    deltaLabel: String,
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val semantic = LocalCadenceSemanticColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "rest_step_scale"
    )

    Surface(
        modifier = modifier
            .defaultMinSize(minWidth = 70.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.42f
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = onClick
            ),
        color = if (semantic.isDark) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = deltaLabel,
                style = NumericTextStyles.metricSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun EditAllRestTimesDialog(
    programName: String,
    summary: BulkRestSummary,
    onDismiss: () -> Unit,
    onConfirm: (durationSeconds: Int) -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    val haptic = LocalHapticFeedback.current
    val reducedMotion = rememberReducedMotion()
    val presets = remember { listOf(30, 60, 90, 120, 180) }

    var seconds by remember(summary.suggestedInitialDuration) {
        mutableIntStateOf(summary.suggestedInitialDuration.coerceIn(5, 900))
    }
    var showCustomInput by remember { mutableStateOf(false) }
    var customSecondsDraft by remember(showCustomInput) {
        mutableStateOf(seconds.toString())
    }

    val isPresetMatched = seconds in presets

    fun applyValidatedCustomSeconds() {
        val parsed = customSecondsDraft.trim().toIntOrNull()
        if (parsed != null) {
            seconds = parsed.coerceIn(5, 900)
            customSecondsDraft = seconds.toString()
        }
        showCustomInput = false
    }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.REST
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            AvenzoMessageHeader(
                title = "Edit All Rest Times",
                subtitle = programName.ifBlank { "Update all rests in this program" },
                eyebrow = "BULK RECOVERY UPDATE",
                tone = AvenzoMessageTone.REST,
                onClose = onDismiss,
                closeButtonTestTag = "close_bulk_rest_dialog_button"
            )

            Spacer(Modifier.height(16.dp))

            // Current State Summary Card (Uniform vs Mixed)
            Surface(
                color = semantic.restSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, semantic.restBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_rest_current_summary")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = semantic.restAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        val headline = when {
                            summary.isMixed -> {
                                val shown = summary.distinctDurations.take(4).joinToString(" · ") {
                                    Formatters.formatRestShort(it)
                                }
                                val extra = (summary.distinctDurations.size - 4).coerceAtLeast(0)
                                if (extra > 0) "Mixed ($shown +$extra)" else "Mixed ($shown)"
                            }
                            summary.uniformDurationSeconds != null -> {
                                "Currently ${Formatters.formatDurationVerbose(summary.uniformDurationSeconds!!)}"
                            }
                            else -> "Set program rest duration"
                        }
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.onRestSurface
                        )
                        val detail = if (summary.totalRestItemsCount > 0) {
                            "${summary.totalRestItemsCount} rest item${if (summary.totalRestItemsCount == 1) "" else "s"} in this program"
                        } else {
                            "${summary.autoRestExerciseCount} auto-rest exercise setting${if (summary.autoRestExerciseCount == 1) "" else "s"}"
                        }
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = if (summary.isMixed) {
                            semantic.warningTone.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (summary.isMixed) semantic.warningTone.copy(alpha = 0.4f) else semantic.restBorder
                        )
                    ) {
                        Text(
                            text = if (summary.isMixed) "Mixed" else "Uniform",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (summary.isMixed) semantic.warningTone else semantic.restAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Hero Duration Focal Stage
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RestDurationStepButton(
                            deltaLabel = "15s",
                            icon = Icons.Rounded.Remove,
                            contentDescription = "Subtract 15 seconds",
                            enabled = seconds > 5,
                            onClick = {
                                seconds = (seconds - 15).coerceAtLeast(5)
                                customSecondsDraft = seconds.toString()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.testTag("bulk_rest_minus_15_button")
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    customSecondsDraft = seconds.toString()
                                    showCustomInput = !showCustomInput
                                }
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AnimatedContent(
                                targetState = seconds,
                                transitionSpec = {
                                    val dur = if (reducedMotion) 0 else 130
                                    fadeIn(tween(dur)) togetherWith fadeOut(tween((dur * 0.8f).toInt()))
                                },
                                label = "bulk_rest_duration_readout"
                            ) { targetSeconds ->
                                Text(
                                    text = Formatters.formatDurationVerbose(targetSeconds),
                                    style = NumericTextStyles.timerDisplay.copy(
                                        fontSize = 32.sp,
                                        lineHeight = 36.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.testTag("bulk_rest_duration_display")
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (showCustomInput) {
                                    "Editing exact seconds"
                                } else if (seconds >= 60) {
                                    "${seconds}s total · Tap for exact"
                                } else {
                                    "Tap duration for exact"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (showCustomInput) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        RestDurationStepButton(
                            deltaLabel = "15s",
                            icon = Icons.Rounded.Add,
                            contentDescription = "Add 15 seconds",
                            enabled = seconds < 900,
                            onClick = {
                                seconds = (seconds + 15).coerceAtMost(900)
                                customSecondsDraft = seconds.toString()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            modifier = Modifier.testTag("bulk_rest_plus_15_button")
                        )
                    }

                    AnimatedVisibility(
                        visible = showCustomInput,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customSecondsDraft,
                                    onValueChange = { input ->
                                        if (input.length <= 3 && input.all { it.isDigit() }) {
                                            customSecondsDraft = input
                                            input.toIntOrNull()?.let { v ->
                                                if (v in 5..900) seconds = v
                                            }
                                        }
                                    },
                                    label = { Text("Seconds (5–900)") },
                                    singleLine = true,
                                    textStyle = NumericTextStyles.metricMedium,
                                    colors = cadenceOutlinedTextFieldColors(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = { applyValidatedCustomSeconds() }
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("bulk_rest_custom_seconds_input")
                                )
                                CadencePrimaryButton(
                                    onClick = { applyValidatedCustomSeconds() },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Text("Set", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isPresetMatched) {
                        Formatters.formatRestShort(seconds)
                    } else {
                        "Custom · ${Formatters.formatDurationVerbose(seconds)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isPresetMatched) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            Spacer(Modifier.height(8.dp))

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val useSingleRow = maxWidth >= 296.dp
                if (useSingleRow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        presets.forEach { preset ->
                            val selected = seconds == preset
                            CadenceSelectableOptionChip(
                                text = Formatters.formatRestShort(preset),
                                selected = selected,
                                horizontalPadding = 4.dp,
                                textStyle = NumericTextStyles.metricSmall.copy(fontSize = 12.sp),
                                minHeight = 44.dp,
                                onClick = {
                                    seconds = preset
                                    customSecondsDraft = preset.toString()
                                    showCustomInput = false
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bulk_rest_preset_$preset")
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.chunked(3).forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPresets.forEach { preset ->
                                    val selected = seconds == preset
                                    CadenceSelectableOptionChip(
                                        text = Formatters.formatRestShort(preset),
                                        selected = selected,
                                        horizontalPadding = 6.dp,
                                        textStyle = NumericTextStyles.metricSmall,
                                        minHeight = 44.dp,
                                        onClick = {
                                            seconds = preset
                                            customSecondsDraft = preset.toString()
                                            showCustomInput = false
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("bulk_rest_preset_$preset")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Applies to every rest in this program only (manual, between-set, and superset round rests). Sets, weights, reps, and order stay unchanged.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CadenceSecondaryButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cancel_bulk_rest_button")
                ) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
                CadencePrimaryButton(
                    onClick = { onConfirm(seconds) },
                    modifier = Modifier
                        .weight(1.45f)
                        .testTag("confirm_bulk_rest_button")
                ) {
                    Text(
                        text = "Apply to All Rests",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

