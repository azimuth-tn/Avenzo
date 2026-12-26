package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.Formatters
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSequenceItem
import com.example.domain.ProgramSummary
import com.example.ui.calendar.TagBadge
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.TitleTextFieldTrailingActions
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.programs.ScheduleTemplateDateDialog
import com.example.ui.theme.LocalCadenceSemanticColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProgramEditorScreen(
    viewModel: ProgramEditorViewModel,
    onNavigateBack: () -> Unit,
    onStartWorkout: (Long) -> Unit,
    onStartBuildWhileWorkingOut: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val program = uiState.program
    val topLevelSequence = uiState.topLevelSequence
    val inlineRestsByExAndSet = uiState.inlineRestsByExerciseAndSet
    val exercises = uiState.displayedExercises
    val blocks = remember(topLevelSequence) { buildDisplayBlocks(topLevelSequence) }
    val semantic = LocalCadenceSemanticColors.current

    val notificationHostState = rememberCadenceNotificationHostState()
    val listState = rememberLazyListState()
    val dragState = remember { ProgramEditorDragState() }

    var showRenameDialog by remember { mutableStateOf(false) }
    var showExerciseSheet by remember { mutableStateOf(false) }
    var editingExercise by remember { mutableStateOf<ProgramExerciseItem?>(null) }

    var showRestDialog by remember { mutableStateOf(false) }
    var editingRestItem by remember { mutableStateOf<ProgramRestItem?>(null) }
    var showBulkRestDialog by remember { mutableStateOf(false) }

    var addToSupersetGroupId by remember { mutableStateOf<String?>(null) }
    var showSaveToLibraryDialog by remember { mutableStateOf(false) }
    var showScheduleTemplateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            notificationHostState.show(
                text = msg.text,
                tone = msg.tone,
                detail = msg.detail,
                actionLabel = if (msg.hasUndo) "Undo" else null,
                onAction = if (msg.hasUndo) {
                    { viewModel.undoLastReorder() }
                } else null
            )
        }
    }

    LaunchedEffect(blocks) {
        val validKeys = blocks.map { it.blockKey }.toSet()
        dragState.topLevelBlockBounds.keys.filter { it !in validKeys }.forEach {
            dragState.topLevelBlockBounds.remove(it)
        }
    }

    EditorDragEffects(
        dragState = dragState,
        listState = listState,
        onAutoExpandExercise = { exId -> viewModel.setExerciseExpanded(exId, true) }
    )

    val handleDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit = { dragged, target ->
        val currentBlockKeys = blocks.map { it.sequenceKeys }
        when (target) {
            is EditorDropTarget.BetweenSets -> {
                if (dragged is EditorDragItem.RestItem) {
                    viewModel.moveRestBetweenSets(
                        restId = dragged.rest.id,
                        targetExerciseId = target.exerciseId,
                        afterSetIndex = target.afterSetIndex
                    )
                }
            }

            is EditorDropTarget.SupersetMemberSlot -> {
                if (dragged is EditorDragItem.SupersetMember && dragged.groupId == target.groupId) {
                    val memberIds = blocks
                        .filterIsInstance<EditorDisplayBlock.SupersetBlock>()
                        .firstOrNull { it.groupId == target.groupId }
                        ?.exercises
                        ?.map { it.id }
                        .orEmpty()
                    if (memberIds.size >= 2) {
                        viewModel.reorderWithinSuperset(
                            groupId = target.groupId,
                            draggedExerciseId = dragged.exercise.id,
                            targetSlotIndex = target.slotIndex,
                            currentMemberIds = memberIds
                        )
                    }
                }
            }

            is EditorDropTarget.TopLevel -> {
                val draggedKeys = when (dragged) {
                    is EditorDragItem.SingleExercise -> listOf("ex_${dragged.exercise.id}")
                    is EditorDragItem.SupersetBlock -> dragged.exercises.map { "ex_${it.id}" }
                    is EditorDragItem.RestItem -> listOf("rest_${dragged.rest.id}")
                    is EditorDragItem.SupersetMember -> emptyList()
                }
                if (draggedKeys.isNotEmpty()) {
                    viewModel.reorderTopLevelBlocks(
                        draggedKeys = draggedKeys,
                        targetGapIndex = target.gapIndex,
                        currentBlockKeys = currentBlockKeys
                    )
                }
            }

            null -> Unit
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(
                hostState = notificationHostState,
                modifier = Modifier.imePadding()
            )
        },
        topBar = {
            TopAppBar(
                windowInsets = cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to calendar"
                        )
                    }
                },
                title = {
                    if (program != null) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showRenameDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .testTag("program_title_rename")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = program.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Rename program",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = if (program.isTemplate) {
                                    "Saved Program · Reusable template"
                                } else {
                                    "${program.date.fullWeekdayLabel()}, ${program.date.formatShortDate()}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (program.isTemplate) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.canUndoReorder) {
                        IconButton(
                            onClick = viewModel::undoLastReorder,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("editor_undo_reorder_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo sequence change",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (program != null) {
                        if (program.isTemplate) {
                            IconButton(
                                onClick = { showScheduleTemplateDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_schedule_template_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EventAvailable,
                                    contentDescription = "Schedule saved program to date",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Button(
                                onClick = {
                                    viewModel.confirmSaveTemplate {
                                        onNavigateBack()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("editor_save_program_button")
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save", style = MaterialTheme.typography.labelLarge)
                            }
                        } else {
                            IconButton(
                                onClick = { showSaveToLibraryDialog = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("editor_save_to_library_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Save,
                                    contentDescription = "Save program to Saved Programs",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (exercises.isNotEmpty()) {
                                Button(
                                    onClick = { onStartWorkout(program.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("editor_start_workout_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Start", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (uiState.supersetSelectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.toggleSupersetSelectionMode() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = { viewModel.combineSelectedIntoSuperset() },
                                enabled = uiState.selectedForSuperset.size >= 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.5f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("confirm_superset_button")
                            ) {
                                Text("Combine (${uiState.selectedForSuperset.size})")
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    editingExercise = null
                                    showExerciseSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("add_exercise_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Exercise", style = MaterialTheme.typography.labelLarge)
                            }

                            OutlinedButton(
                                onClick = {
                                    editingRestItem = null
                                    showRestDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = semantic.restSurface,
                                    contentColor = semantic.restAccent
                                ),
                                border = BorderStroke(1.2.dp, semantic.restBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("add_rest_button")
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Rest", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInRoot()
                    dragState.containerTopLeftInRoot = bounds.topLeft
                    dragState.containerBoundsInRoot = bounds
                }
                .editorRootDragTracker(
                    dragState = dragState,
                    onDragCommit = handleDragCommit
                )
        ) {
            if (program == null && !uiState.isLoading) {
                Text(
                    text = "Program not found.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val activeTopGap = (dragState.dropTarget as? EditorDropTarget.TopLevel)?.gapIndex
                val dragAccent = if (dragState.draggedItem is EditorDragItem.RestItem) {
                    semantic.restAccent
                } else {
                    MaterialTheme.colorScheme.primary
                }

                LazyColumn(
                    state = listState,
                    userScrollEnabled = !dragState.isDragging,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                        .align(Alignment.TopCenter)
                        .onGloballyPositioned { coords ->
                            dragState.listViewportBounds = coords.boundsInRoot()
                        },
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val restSummary = uiState.bulkRestSummary
                    if (exercises.size >= 2 || restSummary.hasEditableRests) {
                        item(key = "sequence_toolbar") {
                            val restCount = uiState.displayedSequence.count { it is ProgramSequenceItem.RestItem }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        if (exercises.isNotEmpty()) {
                                            append("${exercises.size} ${if (exercises.size == 1) "exercise" else "exercises"}")
                                        }
                                        if (restCount > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("$restCount ${if (restCount == 1) "rest" else "rests"}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (restSummary.hasEditableRests) {
                                        OutlinedButton(
                                            onClick = { showBulkRestDialog = true },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = semantic.restSurface,
                                                contentColor = semantic.restAccent
                                            ),
                                            border = BorderStroke(1.dp, semantic.restBorder),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("edit_all_rests_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Timer,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "Edit All Rest Times",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    if (exercises.size >= 2) {
                                        OutlinedButton(
                                            onClick = { viewModel.toggleSupersetSelectionMode() },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .testTag("toggle_superset_mode_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Link,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (uiState.supersetSelectionMode) "Done selecting" else "Group superset",
                                                style = MaterialTheme.typography.labelMedium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (blocks.isEmpty()) {
                        item(key = "empty_program") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Empty workout sequence",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = "Add exercises with custom sets below, insert rests, or build your program live as you train.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (program != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(16.dp),
                                        border = BorderStroke(
                                            1.2.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("build_while_working_out_card")
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.FlipToFront,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Build While Working Out",
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = "Build your program as you train. Add exercises, sets and rests as you go.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            Button(
                                                onClick = { onStartBuildWhileWorkingOut(program.id) },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.primary,
                                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                                ),
                                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("start_building_program_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Start Building",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        itemsIndexed(blocks, key = { _, b -> b.blockKey }) { blockIdx, block ->
                            DisposableEffect(block.blockKey) {
                                onDispose {
                                    dragState.topLevelBlockBounds.remove(block.blockKey)
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .onGloballyPositioned { coords ->
                                        dragState.topLevelBlockBounds[block.blockKey] =
                                            blockIdx to coords.boundsInRoot()
                                    },
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (activeTopGap == blockIdx) {
                                    DropInsertionLine(accentColor = dragAccent)
                                }

                                when (block) {
                                    is EditorDisplayBlock.SingleExercise -> {
                                        val exInlineRests = inlineRestsByExAndSet
                                            .filterKeys { it.first == block.exercise.id }
                                            .mapKeys { it.key.second }
                                        ExpandableExerciseCard(
                                            exercise = block.exercise,
                                            weightUnit = uiState.userSettings.weightUnit,
                                            isExpanded = block.exercise.id in uiState.expandedExerciseIds,
                                            insideSuperset = false,
                                            supersetIndexLabel = null,
                                            canMoveUp = block.startIndex > 0,
                                            canMoveDown = block.endIndex < topLevelSequence.lastIndex,
                                            canGroupSuperset = exercises.size >= 2,
                                            selectionMode = uiState.supersetSelectionMode,
                                            isSelected = block.exercise.id in uiState.selectedForSuperset,
                                            dragItem = EditorDragItem.SingleExercise(block.exercise),
                                            dragState = dragState,
                                            inlineRestsBySet = exInlineRests,
                                            onToggleExpand = { viewModel.toggleExerciseExpanded(block.exercise.id) },
                                            onToggleSelect = { viewModel.toggleExerciseSelection(block.exercise.id) },
                                            onEditDetails = {
                                                editingExercise = block.exercise
                                                showExerciseSheet = true
                                            },
                                            onDuplicate = { viewModel.duplicateExercise(block.exercise.id) },
                                            onUpdateSet = { setIdx, w, r ->
                                                viewModel.updateIndividualSet(block.exercise, setIdx, w, r)
                                            },
                                            onAddSet = { viewModel.addSetToExercise(block.exercise) },
                                            onRemoveSet = { setIdx -> viewModel.removeSetFromExercise(block.exercise, setIdx) },
                                            onMoveUp = { viewModel.moveSequenceItemUp(block.startIndex) },
                                            onMoveDown = { viewModel.moveSequenceItemDown(block.startIndex) },
                                            onGroupSuperset = { viewModel.startSupersetWithExercise(block.exercise.id) },
                                            onRemoveFromSuperset = null,
                                            onDelete = { viewModel.deleteExercise(block.exercise.id) },
                                            onEditRest = { rest ->
                                                editingRestItem = rest
                                                showRestDialog = true
                                            },
                                            onDeleteRest = viewModel::deleteRestItem,
                                            onDragCommit = handleDragCommit
                                        )
                                    }

                                    is EditorDisplayBlock.RestBlock -> {
                                        RestSequenceCard(
                                            restItem = block.restItem,
                                            canMoveUp = block.startIndex > 0,
                                            canMoveDown = block.endIndex < topLevelSequence.lastIndex,
                                            dragState = dragState,
                                            onEdit = {
                                                editingRestItem = block.restItem
                                                showRestDialog = true
                                            },
                                            onMoveUp = { viewModel.moveSequenceItemUp(block.startIndex) },
                                            onMoveDown = { viewModel.moveSequenceItemDown(block.startIndex) },
                                            onDelete = { viewModel.deleteRestItem(block.restItem.id) },
                                            onDragCommit = handleDragCommit
                                        )
                                    }

                                    is EditorDisplayBlock.SupersetBlock -> {
                                        val standaloneExercises = exercises.filter { it.supersetGroupId == null }
                                        val roundRestsForBlock = uiState.supersetRoundRestsByGroupAndRound
                                            .filterKeys { it.first == block.groupId }
                                            .mapKeys { it.key.second }
                                        FusedSupersetBlock(
                                            groupId = block.groupId,
                                            exercises = block.exercises,
                                            supersetRoundRests = roundRestsForBlock,
                                            expandedExerciseIds = uiState.expandedExerciseIds,
                                            weightUnit = uiState.userSettings.weightUnit,
                                            canMoveUp = blockIdx > 0,
                                            canMoveDown = blockIdx < blocks.lastIndex,
                                            hasAvailableStandaloneExercises = standaloneExercises.isNotEmpty(),
                                            selectionMode = uiState.supersetSelectionMode,
                                            selectedForSuperset = uiState.selectedForSuperset,
                                            dragState = dragState,
                                            onToggleExpand = viewModel::toggleExerciseExpanded,
                                            onToggleSelect = viewModel::toggleExerciseSelection,
                                            onEditExercise = { ex ->
                                                editingExercise = ex
                                                showExerciseSheet = true
                                            },
                                            onDuplicateExercise = viewModel::duplicateExercise,
                                            onUpdateSet = viewModel::updateIndividualSet,
                                            onAddSet = viewModel::addSetToExercise,
                                            onRemoveSet = viewModel::removeSetFromExercise,
                                            onRemoveFromSuperset = viewModel::removeExerciseFromSuperset,
                                            onDeleteExercise = viewModel::deleteExercise,
                                            onAddExerciseToGroup = { addToSupersetGroupId = block.groupId },
                                            onMoveBlockUp = { viewModel.moveSequenceBlockUp(block.startIndex, block.endIndex) },
                                            onMoveBlockDown = { viewModel.moveSequenceBlockDown(block.startIndex, block.endIndex) },
                                            onDissolveSuperset = viewModel::dissolveSuperset,
                                            onEditRest = { rest ->
                                                editingRestItem = rest
                                                showRestDialog = true
                                            },
                                            onDeleteRest = viewModel::deleteRestItem,
                                            onDragCommit = handleDragCommit
                                        )
                                    }
                                }
                            }
                        }

                        if (activeTopGap == blocks.size) {
                            item(key = "end_drop_indicator") {
                                DropInsertionLine(accentColor = dragAccent)
                            }
                        }
                    }
                }
            }

            if (dragState.isDragging) {
                ProgramEditorDragOverlay(
                    dragState = dragState,
                    weightUnit = uiState.userSettings.weightUnit
                )
            }
        }
    }

    if (showRenameDialog && program != null) {
        RenameProgramDialog(
            currentName = program.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                viewModel.renameProgram(newName)
            }
        )
    }

    if (showExerciseSheet) {
        ExerciseEditorSheet(
            editingExercise = editingExercise,
            suggestions = uiState.suggestions,
            previousPerformanceMap = uiState.previousPerformanceMap,
            weightUnit = uiState.userSettings.weightUnit,
            defaultRestSeconds = uiState.userSettings.defaultRestSeconds,
            onDismiss = { showExerciseSheet = false },
            onSave = { name, muscleGroup, isDropset, sets, machine, stages, autoRestBetween, autoRestDur, autoRestModified ->
                showExerciseSheet = false
                viewModel.saveExercise(
                    existingId = editingExercise?.id ?: 0L,
                    existingSortOrder = editingExercise?.sortOrder ?: topLevelSequence.size,
                    existingSupersetGroupId = editingExercise?.supersetGroupId,
                    name = name,
                    muscleGroup = muscleGroup,
                    isDropset = isDropset,
                    sets = sets,
                    machineSettings = machine,
                    dropsetStages = stages,
                    autoRestBetweenSets = autoRestBetween,
                    autoRestDurationSeconds = autoRestDur,
                    autoRestModified = autoRestModified
                )
            }
        )
    }
    }

    if (showRestDialog) {
        val currentRest = editingRestItem
        RestItemEditorDialog(
            editingRest = currentRest,
            defaultRestSeconds = uiState.userSettings.defaultRestSeconds,
            onDismiss = { showRestDialog = false },
            onConfirm = { durationSec, repeatBetween ->
                showRestDialog = false
                if (currentRest == null) {
                    viewModel.addRestItem(durationSec, repeatBetween)
                } else {
                    viewModel.updateRestItem(
                        currentRest.copy(
                            durationSeconds = durationSec,
                            repeatBetweenSets = repeatBetween
                        )
                    )
                }
            },
            onDelete = currentRest?.let { item ->
                {
                    showRestDialog = false
                    viewModel.deleteRestItem(item.id)
                }
            }
        )
    }

    if (showBulkRestDialog && program != null) {
        EditAllRestTimesDialog(
            programName = program.name,
            summary = uiState.bulkRestSummary,
            onDismiss = { showBulkRestDialog = false },
            onConfirm = { newDuration ->
                showBulkRestDialog = false
                viewModel.applyAllRestTimes(newDuration)
            }
        )
    }

    addToSupersetGroupId?.let { targetGroupId ->
        val candidates = exercises.filter { it.supersetGroupId == null }
        CadenceModalDialog(
            onDismissRequest = { addToSupersetGroupId = null },
            maxWidth = 440.dp,
            tone = AvenzoMessageTone.INFO
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AvenzoMessageHeader(
                    title = "Add to Superset",
                    subtitle = "Choose an exercise to pair in this alternating group.",
                    eyebrow = "SUPERSET GROUP",
                    tone = AvenzoMessageTone.INFO,
                    onClose = { addToSupersetGroupId = null }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    candidates.forEach { ex ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    addToSupersetGroupId = null
                                    viewModel.addExerciseToSuperset(ex.id, targetGroupId)
                                },
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ex.exerciseName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = ex.compactSummary(uiState.userSettings.weightUnit),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { addToSupersetGroupId = null },
                        modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
    if (showSaveToLibraryDialog && program != null) {
        SaveToLibraryDialog(
            defaultName = program.name,
            linkedTemplate = uiState.linkedTemplate,
            onDismiss = { showSaveToLibraryDialog = false },
            onSaveAsNew = { customName ->
                showSaveToLibraryDialog = false
                viewModel.saveAsNewTemplate(customName)
            },
            onUpdateLinked = { template ->
                showSaveToLibraryDialog = false
                viewModel.updateLinkedTemplate(template)
            }
        )
    }

    if (showScheduleTemplateDialog && program != null && program.isTemplate) {
        val summary = ProgramSummary(
            id = program.id,
            date = program.date,
            name = program.name,
            sortOrder = program.sortOrder,
            exerciseCount = exercises.size,
            muscleSummary = "",
            hasSuperset = exercises.any { it.supersetGroupId != null },
            hasDropset = exercises.any { it.isDropset },
            exercisePreviewNames = exercises.take(3).map { it.exerciseName },
            restCount = program.restItems.size,
            isTemplate = true
        )
        ScheduleTemplateDateDialog(
            template = summary,
            programsByDate = uiState.scheduledProgramsByDate,
            onDismiss = { showScheduleTemplateDialog = false },
            onSelectDate = { date ->
                showScheduleTemplateDialog = false
                viewModel.scheduleTemplateToDate(date)
            }
        )
    }
}

@Composable
private fun SaveToLibraryDialog(
    defaultName: String,
    linkedTemplate: ProgramSummary?,
    onDismiss: () -> Unit,
    onSaveAsNew: (String) -> Unit,
    onUpdateLinked: (ProgramSummary) -> Unit
) {
    var templateName by remember(defaultName) { mutableStateOf(defaultName) }
    var updateExistingSelected by remember(linkedTemplate?.id) { mutableStateOf(linkedTemplate != null) }

    val saveTone = if (linkedTemplate != null && updateExistingSelected) {
        AvenzoMessageTone.WARNING
    } else {
        AvenzoMessageTone.INFO
    }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = saveTone
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AvenzoMessageHeader(
                        title = when {
                            linkedTemplate != null && updateExistingSelected -> "Update saved program?"
                            linkedTemplate != null -> "Save as new program"
                            else -> "Save program"
                        },
                        subtitle = when {
                            linkedTemplate != null && updateExistingSelected ->
                                "Replaces this saved template for future workouts. Already scheduled calendar workouts and history will stay unchanged."
                            linkedTemplate != null ->
                                "Create an independent reusable program in Saved Programs without overwriting the original template."
                            else ->
                                "Add a reusable copy to Saved Programs. Assigning it later will not alter today's workout or completed history."
                        },
                        eyebrow = if (linkedTemplate != null && updateExistingSelected) "TEMPLATE UPDATE" else "SAVED PROGRAMS",
                        icon = Icons.Rounded.Save,
                        tone = saveTone
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (linkedTemplate != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            true to "Update saved",
                            false to "Save as new"
                        ).forEach { (isUpdateMode, label) ->
                            val selected = updateExistingSelected == isUpdateMode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { updateExistingSelected = isUpdateMode },
                                color = if (selected) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(9.dp),
                                border = if (selected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                } else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (linkedTemplate != null && updateExistingSelected) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Saved program to update",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TagBadge("Library", isAccent = true)
                        }
                        Text(
                            text = linkedTemplate.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = templateName,
                    onValueChange = { templateName = it },
                    label = { Text(if (linkedTemplate != null) "New saved program name" else "Saved program name") },
                    placeholder = { Text("e.g. Push Day") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        TitleTextFieldTrailingActions(
                            text = templateName,
                            onApplyTitleCase = { templateName = Formatters.formatTitleCase(templateName) },
                            onClear = { templateName = "" }
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_to_library_name_input")
                )
            }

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
                Spacer(Modifier.width(8.dp))
                if (linkedTemplate != null && updateExistingSelected) {
                    Button(
                        onClick = { onUpdateLinked(linkedTemplate) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("update_linked_template_button")
                    ) {
                        Text("Update program")
                    }
                } else {
                    Button(
                        onClick = { onSaveAsNew(templateName) },
                        enabled = templateName.trim().isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("confirm_save_to_library_button")
                    ) {
                        Text("Save program")
                    }
                }
            }
        }
    }
}

@Composable
private fun RenameProgramDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(currentName) }
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AvenzoMessageHeader(
                title = "Rename Program",
                subtitle = "Updates the title on your schedule and workout recap.",
                eyebrow = "EDIT PROGRAM",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Program name") },
                singleLine = true,
                colors = cadenceOutlinedTextFieldColors(),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                trailingIcon = {
                    TitleTextFieldTrailingActions(
                        text = name,
                        onApplyTitleCase = { name = Formatters.formatTitleCase(name) },
                        onClear = { name = "" }
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CadenceSecondaryButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel", maxLines = 1)
                }
                CadencePrimaryButton(
                    onClick = { onConfirm(name) },
                    enabled = name.trim().isNotEmpty(),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Text("Save Name", maxLines = 1)
                }
            }
        }
    }
}
