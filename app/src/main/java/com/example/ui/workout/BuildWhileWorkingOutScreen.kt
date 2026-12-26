package com.example.ui.workout

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.BuildWorkoutStage
import com.example.domain.DropsetStageItem
import com.example.domain.Formatters
import com.example.domain.ProgramBuilderDraft
import com.example.domain.ProgramBuilderSequenceEntry
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSequenceItem
import com.example.domain.ProgramSetItem
import com.example.domain.SessionExerciseDetail
import com.example.domain.WorkoutCard
import com.example.domain.WorkoutSessionDetail
import com.example.timer.RestTimerNotifications
import com.example.ui.calendar.TagBadge
import com.example.ui.components.AvenzoConfirmationDialog
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.NoticeTone
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.editor.DropInsertionLine
import com.example.ui.editor.EditorDisplayBlock
import com.example.ui.editor.EditorDragItem
import com.example.ui.editor.EditorDropTarget
import com.example.ui.editor.EditorScrollDragEffects
import com.example.ui.editor.ExerciseEditorSheet
import com.example.ui.editor.ExpandableExerciseCard
import com.example.ui.editor.FusedSupersetBlock
import com.example.ui.editor.ProgramEditorDragOverlay
import com.example.ui.editor.ProgramEditorDragState
import com.example.ui.editor.RestItemEditorDialog
import com.example.ui.editor.RestSequenceCard
import com.example.ui.editor.buildDisplayBlocks
import com.example.ui.editor.editorRootDragTracker
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun BuildWhileWorkingOutHost(
    session: WorkoutSessionDetail,
    uiState: WorkoutZoneUiState,
    viewModel: WorkoutZoneViewModel,
    onExitToCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val draft = uiState.programBuilderDraft
    val stage = draft?.buildStage ?: BuildWorkoutStage.TRAINING

    when (stage) {
        BuildWorkoutStage.TRAINING -> {
            SpecialWorkoutZoneScreen(
                session = session,
                uiState = uiState,
                viewModel = viewModel,
                onExitToCalendar = onExitToCalendar,
                modifier = modifier
            )
        }

        BuildWorkoutStage.DECK_FLIP -> {
            if (draft != null) {
                val deckFlipClock by viewModel.clockState.collectAsStateWithLifecycle()
                FullDeckFlipStage(
                    draft = draft,
                    elapsedSeconds = deckFlipClock.elapsedSessionSeconds,
                    onFlipFinished = { viewModel.completeDeckFlipToReview() },
                    modifier = modifier
                )
            } else {
                LaunchedEffect(session.id) {
                    viewModel.confirmSaveAndFinishBuildWorkout()
                }
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }

        BuildWorkoutStage.REVIEW -> {
            if (draft != null) {
                val reviewClock by viewModel.clockState.collectAsStateWithLifecycle()
                BuildProgramReviewScreen(
                    draft = draft,
                    suggestions = uiState.suggestions,
                    previousPerformanceMap = uiState.previousPerformanceMap,
                    weightUnit = uiState.settings.weightUnit,
                    defaultRestSeconds = uiState.settings.defaultRestSeconds,
                    elapsedSeconds = reviewClock.elapsedSessionSeconds,
                    isFinalizing = uiState.isFinalizingBuild,
                    errorMessage = uiState.builderMessage,
                    onDismissError = viewModel::dismissBuilderMessage,
                    onBackToTraining = { viewModel.returnToTrainingFromReview() },
                    onRenameProgram = viewModel::renameProgramBuilder,
                    onToggleUseActualAsPlan = viewModel::toggleBuilderUseActualAsPlan,
                    onAddExercise = viewModel::addReviewExercise,
                    onUpdateExercise = viewModel::updateReviewExercise,
                    onRemoveExercise = viewModel::removeReviewExercise,
                    onMoveExercise = viewModel::moveReviewExercise,
                    onGroupSuperset = viewModel::groupReviewSuperset,
                    onUngroupSuperset = viewModel::ungroupReviewSuperset,
                    onAddBetweenSetRest = viewModel::addReviewBetweenSetRest,
                    onUpdateBetweenSetRest = viewModel::updateReviewBetweenSetRest,
                    onRemoveBetweenSetRest = viewModel::removeReviewBetweenSetRest,
                    onAddStandaloneRest = viewModel::addBuilderStandaloneRest,
                    onUpdateStandaloneRestDuration = viewModel::updateBuilderStandaloneRestDuration,
                    onMoveStandaloneRest = viewModel::moveBuilderStandaloneRest,
                    onRemoveStandaloneRest = viewModel::removeBuilderStandaloneRest,
                    onConfirmAndFinish = { viewModel.finalConfirmBuildWorkout() },
                    modifier = modifier
                )
            } else {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Preparing program review…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = { viewModel.returnToTrainingFromReview() },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Back to Workout")
                        }
                    }
                }
            }
        }

        BuildWorkoutStage.COMPLETED -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun SpecialWorkoutZoneScreen(
    session: WorkoutSessionDetail,
    uiState: WorkoutZoneUiState,
    viewModel: WorkoutZoneViewModel,
    onExitToCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val cards = session.cards
    val currentIndex = if (cards.isEmpty()) 0 else session.currentExerciseIndex.coerceIn(0, cards.lastIndex)
    val currentCard = cards.getOrNull(currentIndex)
    val pillListState = rememberLazyListState()

    val notificationHostState = rememberCadenceNotificationHostState()
    var showExitOptionsDialog by remember { mutableStateOf(false) }
    var showSaveAndFinishDialog by remember { mutableStateOf(false) }
    var showAddExerciseSheet by remember { mutableStateOf(false) }
    var editingExerciseDetail by remember { mutableStateOf<SessionExerciseDetail?>(null) }
    var expandedMiniExerciseIds by remember { mutableStateOf(emptySet<Long>()) }
    val miniDragState = remember { ProgramEditorDragState() }
    val mainScrollState = rememberScrollState()
    var showRestDialog by remember { mutableStateOf(false) }
    var editingRestCard by remember { mutableStateOf<WorkoutCard.RestCard?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingDeleteExercise by remember { mutableStateOf<SessionExerciseDetail?>(null) }
    var finalActionsCardKey by remember { mutableStateOf<String?>(null) }
    var jumpToAppendedItem by remember { mutableStateOf(false) }
    var pendingRestAppendAfterLast by remember { mutableStateOf(false) }
    var notificationBannerDismissed by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(RestTimerNotifications.hasNotificationPermission(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        notificationBannerDismissed = true
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = RestTimerNotifications.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = !showSaveAndFinishDialog && pendingDeleteExercise == null) {
        showExitOptionsDialog = true
    }

    var flipTrigger by remember { mutableIntStateOf(0) }
    val flipRotation = remember { Animatable(0f) }

    LaunchedEffect(flipTrigger) {
        if (flipTrigger > 0 && !reducedMotion) {
            flipRotation.snapTo(-36f)
            flipRotation.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    var finalFlipTargetKey by remember { mutableStateOf<String?>(null) }
    var finalFlipTargetShow by remember { mutableStateOf<Boolean?>(null) }
    var finalFlipSeq by remember { mutableIntStateOf(0) }
    val finalCardFlipRotation = remember { Animatable(0f) }

    LaunchedEffect(finalFlipSeq) {
        val target = finalFlipTargetShow ?: return@LaunchedEffect
        val targetCardKey = finalFlipTargetKey
        if (reducedMotion) {
            finalActionsCardKey = if (target) targetCardKey else null
            finalCardFlipRotation.snapTo(0f)
        } else {
            val edgeTarget = if (target) 90f else -90f
            val currentAngle = finalCardFlipRotation.value
            val remainingToEdge = kotlin.math.abs(edgeTarget - currentAngle).coerceAtMost(180f)
            val edgeDurationMs = (175f * (remainingToEdge / 90f)).toInt().coerceIn(55, 220)
            finalCardFlipRotation.animateTo(
                targetValue = edgeTarget,
                animationSpec = tween(durationMillis = edgeDurationMs, easing = FastOutLinearInEasing)
            )
            finalActionsCardKey = if (target) targetCardKey else null
            finalCardFlipRotation.snapTo(-edgeTarget)
            finalCardFlipRotation.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        finalFlipTargetShow = null
        finalFlipTargetKey = null
    }

    LaunchedEffect(currentCard?.stableKey, cards.size) {
        val activeKey = currentCard?.stableKey
        if (cards.isEmpty() || activeKey == null || (finalActionsCardKey != null && finalActionsCardKey != activeKey)) {
            finalActionsCardKey = null
            finalFlipTargetShow = null
            finalFlipTargetKey = null
        }
    }

    fun triggerDeleteExercise(ex: SessionExerciseDetail) {
        viewModel.deleteExerciseFromBuildWorkout(ex.id) { removedName, hadCompleted ->
            finalActionsCardKey = null
            finalFlipTargetShow = null
            finalFlipTargetKey = null
            notificationHostState.show(
                text = "Removed $removedName",
                detail = if (hadCompleted) "Recorded sets removed from this workout." else null,
                tone = NoticeTone.INFO,
                actionLabel = "Undo",
                onAction = {
                    viewModel.undoLastDeletedBuildExercise { restoredName ->
                        notificationHostState.show(
                            text = "Restored $restoredName",
                            tone = NoticeTone.SUCCESS
                        )
                    }
                }
            )
        }
    }

    fun requestDeleteExercise(ex: SessionExerciseDetail) {
        if (ex.sets.any { it.isCompleted }) {
            pendingDeleteExercise = ex
        } else {
            triggerDeleteExercise(ex)
        }
    }

    LaunchedEffect(currentIndex, cards.size) {
        if (cards.isNotEmpty()) {
            pillListState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    val (completedSetCards, totalSetCards) = remember(cards) {
        var done = 0
        var total = 0
        for (c in cards) {
            if (c is WorkoutCard.ExerciseSetCard) {
                total++
                if (c.isCompleted) done++
            }
        }
        done to total.coerceAtLeast(1)
    }
    val workoutProgress by animateFloatAsState(
        targetValue = if (cards.isEmpty()) 0f else (completedSetCards.toFloat() / totalSetCards.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "build_workout_progress"
    )

    val handleMiniDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit = { dragged, target ->
        if (target != null) {
            when (dragged) {
                is EditorDragItem.SingleExercise,
                is EditorDragItem.SupersetBlock -> {
                    if (target is EditorDropTarget.TopLevel) {
                        viewModel.reorderBuildTopLevelBlocks(dragged.dragKey, target.gapIndex)
                    }
                }

                is EditorDragItem.SupersetMember -> {
                    if (target is EditorDropTarget.SupersetMemberSlot && target.groupId == dragged.groupId) {
                        viewModel.reorderBuildSupersetMembers(
                            groupId = dragged.groupId,
                            draggedExerciseId = dragged.exercise.id,
                            targetSlotIndex = target.slotIndex
                        )
                    }
                }

                is EditorDragItem.RestItem -> {
                    when (target) {
                        is EditorDropTarget.TopLevel -> {
                            viewModel.moveRestToTopLevelGapInBuildWorkout(
                                restId = dragged.rest.id,
                                targetGapIndex = target.gapIndex
                            )
                        }

                        is EditorDropTarget.BetweenSets -> {
                            viewModel.moveRestBetweenSetsInBuildWorkout(
                                restId = dragged.rest.id,
                                targetExerciseId = target.exerciseId,
                                afterSetIndex = target.afterSetIndex
                            )
                        }

                        is EditorDropTarget.SupersetMemberSlot -> Unit
                    }
                }
            }
        }
    }

    EditorScrollDragEffects(
        dragState = miniDragState,
        scrollState = mainScrollState,
        onAutoExpandExercise = { exId ->
            expandedMiniExerciseIds = expandedMiniExerciseIds + exId
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                miniDragState.containerTopLeftInRoot = bounds.topLeft
                miniDragState.containerBoundsInRoot = bounds
            }
            .editorRootDragTracker(
                dragState = miniDragState,
                onDragCommit = handleMiniDragCommit
            )
    ) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("special_workout_zone_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(hostState = notificationHostState)
        },
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(top = 8.dp, bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { showExitOptionsDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("build_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Minimize or exit program builder")
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showRenameDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = session.programName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Rename program",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                WorkoutElapsedDurationText(
                                    clockStateFlow = viewModel.clockState,
                                    modifier = Modifier.testTag("workout_total_duration")
                                )
                                Text(
                                    text = "·",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (cards.isEmpty()) "Live Builder" else "Card ${currentIndex + 1}/${cards.size}",
                                    style = NumericTextStyles.metricSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("build_card_position")
                                )
                            }
                        }

                        Button(
                            onClick = { showSaveAndFinishDialog = true },
                            enabled = session.exercises.isNotEmpty() && !uiState.isPreparingReview,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("build_save_finish_button")
                        ) {
                            if (uiState.isPreparingReview) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Preparing…",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            } else {
                                Text(
                                    text = "Save & Finish",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    LinearProgressIndicator(
                        progress = { workoutProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .align(Alignment.CenterHorizontally)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )

                    if (cards.isNotEmpty()) {
                        LazyRow(
                            state = pillListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .align(Alignment.CenterHorizontally)
                                .testTag("build_sequence_ribbon"),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(cards, key = { _, c -> c.stableKey }) { idx, card ->
                                val isSelected = idx == currentIndex
                                when (card) {
                                    is WorkoutCard.RestCard -> {
                                        Surface(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    flipTrigger++
                                                    viewModel.selectCardIndex(idx)
                                                }
                                                .testTag("build_pill_rest_${card.restItem.id}"),
                                            color = if (isSelected) semantic.restAccent else semantic.restSurface,
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSelected) semantic.restAccent else semantic.restBorder
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Timer,
                                                    contentDescription = "Rest card",
                                                    modifier = Modifier.size(13.dp),
                                                    tint = if (isSelected) MaterialTheme.colorScheme.surface else semantic.restAccent
                                                )
                                                Text(
                                                    text = Formatters.formatRestShort(card.restItem.durationSeconds),
                                                    style = NumericTextStyles.metricSmall,
                                                    color = if (isSelected) MaterialTheme.colorScheme.surface else semantic.restAccent
                                                )
                                            }
                                        }
                                    }

                                    is WorkoutCard.ExerciseSetCard -> {
                                        val isDone = card.isCompleted
                                        Surface(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    flipTrigger++
                                                    viewModel.selectCardIndex(idx)
                                                }
                                                .testTag("build_pill_set_${card.setRecord.id}"),
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                isDone -> semantic.successTone.copy(alpha = 0.14f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                when {
                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                    isDone -> semantic.successTone.copy(alpha = 0.4f)
                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                }
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                val prefix = card.sessionExercise.exerciseName.take(3).uppercase()
                                                val pillLabel = if (card.isDropset) {
                                                    if (card.dropsetStageNumber == 1) "$prefix S1" else "$prefix D${card.dropsetStageNumber}"
                                                } else {
                                                    "$prefix S${card.setNumberInExercise}"
                                                }
                                                Text(
                                                    text = pillLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        isDone -> semantic.successTone
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                if (isDone) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Completed",
                                                        modifier = Modifier.size(12.dp),
                                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else semantic.successTone
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.restTimer.isActive &&
                            !uiState.restTimer.expiredUnacknowledged &&
                            currentCard !is WorkoutCard.RestCard
                        ) {
                            Surface(
                                color = semantic.restSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, semantic.restBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = semantic.restAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        RestRunningBannerText(
                                            clockStateFlow = viewModel.clockState,
                                            color = semantic.onRestSurface
                                        )
                                    }
                                    TextButton(
                                        onClick = viewModel::skipActiveRestOnly,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Dismiss", color = semantic.restAccent)
                                    }
                                }
                            }
                        }

                        // Strictly ONLY two primary bottom actions: Add New Exercise & Add Rest
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isOnFinalActionsNow = currentCard != null &&
                                currentIndex == cards.lastIndex &&
                                finalActionsCardKey == currentCard.stableKey
                            Button(
                                onClick = {
                                    editingExerciseDetail = null
                                    if (isOnFinalActionsNow) {
                                        jumpToAppendedItem = true
                                    }
                                    showAddExerciseSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("build_add_exercise_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Add New Exercise",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    editingRestCard = null
                                    if (isOnFinalActionsNow) {
                                        pendingRestAppendAfterLast = true
                                        jumpToAppendedItem = true
                                    }
                                    showRestDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = semantic.restSurface,
                                    contentColor = semantic.restAccent
                                ),
                                border = BorderStroke(1.2.dp, semantic.restBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("build_add_rest_button")
                            ) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Add Rest",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasNotificationPermission &&
                !notificationBannerDismissed
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Enable rest timer notifications",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Enable")
                        }
                        IconButton(
                            onClick = { notificationBannerDismissed = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification banner", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            val builderError = uiState.builderMessage
            if (!builderError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("build_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = builderError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = viewModel::dismissBuilderMessage,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // Unified vertically scrollable stage: Area A (Current Activity) + Area B (Mini Program Editor)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        miniDragState.listViewportBounds = coords.boundsInRoot()
                    }
            ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(mainScrollState, enabled = !miniDragState.isDragging)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (cards.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 620.dp)
                            .testTag("build_empty_stage")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FlipToFront,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "Build your program as you train",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Add your first exercise below to start logging sets, or insert an independent rest period anywhere in your sequence.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    // AREA A: Current Activity
                    if (currentCard != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 620.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "CURRENT ACTIVITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            val isFinalCard = cards.isNotEmpty() && currentIndex == cards.lastIndex
                            val isShowingFinalBack = isFinalCard && finalActionsCardKey == currentCard.stableKey
                            val stageKey = if (isShowingFinalBack) "final_actions_${currentCard.stableKey}" else currentCard.stableKey

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        if (!reducedMotion) {
                                            rotationY = flipRotation.value + finalCardFlipRotation.value
                                            cameraDistance = 14f * density.density
                                        }
                                    }
                            ) {
                                AnimatedContent(
                                    targetState = stageKey,
                                    transitionSpec = {
                                        val isFinalSwap = targetState.startsWith("final_actions_") || initialState.startsWith("final_actions_")
                                        if (isFinalSwap) {
                                            if (reducedMotion) {
                                                fadeIn(tween(180)) togetherWith fadeOut(tween(160))
                                            } else {
                                                fadeIn(tween(1)) togetherWith fadeOut(tween(1))
                                            }
                                        } else {
                                            val dur = if (reducedMotion) 150 else 220
                                            fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                                        }
                                    },
                                    label = "build_card_flip_stage",
                                    modifier = Modifier.fillMaxWidth()
                                ) { activeStageKey ->
                                    if (activeStageKey.startsWith("final_actions_")) {
                                        BuildFinalCardActionsFace(
                                            completedSetCards = completedSetCards,
                                            totalSetCards = cards.count { it is WorkoutCard.ExerciseSetCard },
                                            onAddNewExercise = {
                                                editingExerciseDetail = null
                                                jumpToAppendedItem = true
                                                showAddExerciseSheet = true
                                            },
                                            onAddRest = {
                                                editingRestCard = null
                                                pendingRestAppendAfterLast = true
                                                jumpToAppendedItem = true
                                                showRestDialog = true
                                            },
                                            onFinishWorkout = {
                                                showSaveAndFinishDialog = true
                                            },
                                            onFlipBack = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                finalFlipTargetKey = currentCard.stableKey
                                                finalFlipTargetShow = false
                                                finalFlipSeq++
                                            }
                                        )
                                    } else {
                                        when (currentCard) {
                                            is WorkoutCard.ExerciseSetCard -> {
                                                BuildExerciseSetCard(
                                                    card = currentCard,
                                                    exerciseIndex = session.exercises.indexOfFirst { it.id == currentCard.sessionExercise.id }
                                                        .coerceAtLeast(0),
                                                    totalExercises = session.exercises.size.coerceAtLeast(1),
                                                    weightUnit = uiState.settings.weightUnit,
                                                    onUpdateValues = { w, r ->
                                                        viewModel.updateSetRecordValues(currentCard.setRecord, w, r)
                                                    },
                                                    onCompleteAndFlip = { w, r ->
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        val willCompleteNow = !currentCard.setRecord.isCompleted
                                                        viewModel.completeSetCardAndAdvance(currentIndex, currentCard, w, r)
                                                        if (isFinalCard && willCompleteNow) {
                                                            finalFlipTargetKey = currentCard.stableKey
                                                            finalFlipTargetShow = true
                                                            finalFlipSeq++
                                                        } else {
                                                            flipTrigger++
                                                        }
                                                    },
                                                    onDeleteExercise = {
                                                        requestDeleteExercise(currentCard.sessionExercise)
                                                    }
                                                )
                                            }

                                            is WorkoutCard.RestCard -> {
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    val restClock by viewModel.clockState.collectAsStateWithLifecycle()
                                                    RestCardPage(
                                                        card = currentCard,
                                                        timerState = uiState.restTimer,
                                                        remainingSeconds = restClock.restRemainingSeconds,
                                                        onStartTimer = { viewModel.startRestForCard(currentCard) },
                                                        onPauseResume = {
                                                            if (uiState.restTimer.isPaused) viewModel.resumeRest() else viewModel.pauseRest()
                                                        },
                                                        onAdd15 = { viewModel.addRestTime(15) },
                                                        onSubtract15 = { viewModel.addRestTime(-15) },
                                                        onToggleMute = {
                                                            if (uiState.restTimer.expiredUnacknowledged) {
                                                                viewModel.muteAlarm()
                                                            } else {
                                                                viewModel.toggleMute()
                                                            }
                                                        },
                                                        onSkipRest = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            viewModel.skipRestCardAndAdvance(currentIndex, currentCard)
                                                            if (isFinalCard) {
                                                                finalFlipTargetKey = currentCard.stableKey
                                                                finalFlipTargetShow = true
                                                                finalFlipSeq++
                                                            } else {
                                                                flipTrigger++
                                                            }
                                                        },
                                                        enableScroll = false,
                                                        alarmIssueMessage = uiState.alarmIssueMessage
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                editingRestCard = currentCard
                                                                showRestDialog = true
                                                            },
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .defaultMinSize(minHeight = 48.dp)
                                                                .testTag("build_edit_rest_button_${currentCard.restItem.id}")
                                                        ) {
                                                            Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("Edit Rest")
                                                        }
                                                        OutlinedButton(
                                                            onClick = {
                                                                viewModel.removeRestInBuildWorkout(currentCard.restItem.id)
                                                            },
                                                            shape = RoundedCornerShape(10.dp),
                                                            colors = ButtonDefaults.outlinedButtonColors(
                                                                contentColor = MaterialTheme.colorScheme.error
                                                            ),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .defaultMinSize(minHeight = 48.dp)
                                                                .testTag("build_remove_rest_button_${currentCard.restItem.id}")
                                                        ) {
                                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(6.dp))
                                                            Text("Remove Rest")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // AREA B: Compact Mini Program Editor (reuses normal Program Editor blocks, cards & drag engine)
                    BuildMiniSequenceEditor(
                        session = session,
                        cards = cards,
                        currentIndex = currentIndex,
                        draft = uiState.programBuilderDraft,
                        weightUnit = uiState.settings.weightUnit,
                        expandedExerciseIds = expandedMiniExerciseIds,
                        dragState = miniDragState,
                        onToggleExpand = { exId ->
                            expandedMiniExerciseIds = if (exId in expandedMiniExerciseIds) {
                                expandedMiniExerciseIds - exId
                            } else {
                                expandedMiniExerciseIds + exId
                            }
                        },
                        onSelectCard = { idx ->
                            finalActionsCardKey = null
                            finalFlipTargetShow = null
                            finalFlipTargetKey = null
                            flipTrigger++
                            viewModel.selectCardIndex(idx)
                        },
                        onEditExercise = { ex ->
                            editingExerciseDetail = ex
                            showAddExerciseSheet = true
                        },
                        onUpdateSet = { exId, setIdx, w, r ->
                            viewModel.updateBuildSetPlan(exId, setIdx, w, r)
                        },
                        onAddSet = { exId ->
                            viewModel.addSetToBuildExercise(exId)
                        },
                        onRemoveSet = { exId, setIdx ->
                            viewModel.removeSetFromBuildExercise(exId, setIdx)
                        },
                        onMoveBlock = { blockKey, targetGap ->
                            viewModel.reorderBuildTopLevelBlocks(blockKey, targetGap)
                        },
                        onEditRest = { restCard ->
                            editingRestCard = restCard
                            showRestDialog = true
                        },
                        onRemoveRest = { restId ->
                            viewModel.removeRestInBuildWorkout(restId)
                        },
                        onDeleteExercise = { ex ->
                            requestDeleteExercise(ex)
                        },
                        onDragCommit = handleMiniDragCommit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 620.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            }
        }
    }

    if (miniDragState.isDragging) {
        ProgramEditorDragOverlay(
            dragState = miniDragState,
            weightUnit = uiState.settings.weightUnit,
            compact = true
        )
    }

    if (showAddExerciseSheet) {
        val editingDetail = editingExerciseDetail
        val editingProgramEx = remember(editingDetail, uiState.programBuilderDraft) {
            editingDetail?.toProgramExerciseItem(
                programId = session.sourceProgramId ?: 0L,
                draft = uiState.programBuilderDraft
            )
        }
        ExerciseEditorSheet(
            editingExercise = editingProgramEx,
            suggestions = uiState.suggestions,
            previousPerformanceMap = uiState.previousPerformanceMap,
            weightUnit = uiState.settings.weightUnit,
            defaultRestSeconds = uiState.settings.defaultRestSeconds,
            onDismiss = {
                showAddExerciseSheet = false
                editingExerciseDetail = null
                jumpToAppendedItem = false
            },
            onSave = { name, muscleGroup, isDropset, sets, machineSettings, dropsetStages, autoRestBetween, autoRestDur, autoRestModified ->
                val shouldJump = cards.isEmpty() || jumpToAppendedItem
                val targetDetail = editingExerciseDetail
                showAddExerciseSheet = false
                editingExerciseDetail = null
                jumpToAppendedItem = false
                if (targetDetail == null) {
                    viewModel.addExerciseToBuildWorkout(
                        exerciseName = name,
                        muscleGroup = muscleGroup,
                        isDropset = isDropset,
                        sets = sets,
                        machineSettings = machineSettings,
                        dropsetStages = dropsetStages,
                        autoRestBetweenSets = autoRestBetween,
                        autoRestDurationSeconds = autoRestDur,
                        jumpToNewExercise = shouldJump,
                        onResult = { result ->
                            if (result.isSuccess && shouldJump) {
                                finalFlipTargetShow = null
                                finalFlipTargetKey = null
                                finalActionsCardKey = null
                                flipTrigger++
                            }
                        }
                    )
                } else {
                    viewModel.updateExerciseInBuildWorkout(
                        sessionExerciseId = targetDetail.id,
                        exerciseName = name,
                        muscleGroup = muscleGroup,
                        isDropset = isDropset,
                        sets = sets,
                        machineSettings = machineSettings,
                        dropsetStages = dropsetStages,
                        autoRestBetweenSets = autoRestBetween,
                        autoRestDurationSeconds = autoRestDur,
                        autoRestModified = autoRestModified
                    )
                }
            }
        )
    }
    }

    if (showRestDialog) {
        val editing = editingRestCard
        val defaultAfterIndex = if (pendingRestAppendAfterLast && cards.isNotEmpty()) cards.lastIndex else currentIndex
        val editingProgramRest = remember(editing, session.sourceProgramId) {
            editing?.let {
                ProgramRestItem(
                    id = it.restItem.id,
                    programId = session.sourceProgramId ?: 0L,
                    sortOrder = 0,
                    durationSeconds = it.restItem.durationSeconds,
                    repeatBetweenSets = false
                )
            }
        }
        RestItemEditorDialog(
            editingRest = editingProgramRest,
            defaultRestSeconds = editing?.restItem?.durationSeconds ?: uiState.settings.defaultRestSeconds,
            onDismiss = {
                showRestDialog = false
                editingRestCard = null
                jumpToAppendedItem = false
                pendingRestAppendAfterLast = false
            },
            onConfirm = { durationSec, _ ->
                val shouldJump = cards.isEmpty() || jumpToAppendedItem
                val targetAfterCardIdx = if (cards.isEmpty()) null else defaultAfterIndex
                showRestDialog = false
                editingRestCard = null
                jumpToAppendedItem = false
                pendingRestAppendAfterLast = false
                if (editing == null) {
                    viewModel.addRestToBuildWorkout(
                        durationSeconds = durationSec,
                        insertAfterCardIndex = targetAfterCardIdx,
                        jumpToRestCard = shouldJump,
                        onResult = { result ->
                            if (result.isSuccess && shouldJump) {
                                finalFlipTargetShow = null
                                finalFlipTargetKey = null
                                finalActionsCardKey = null
                                flipTrigger++
                            }
                        }
                    )
                } else {
                    viewModel.updateRestInBuildWorkout(
                        restId = editing.restItem.id,
                        durationSeconds = durationSec,
                        targetAfterCardIndex = null
                    )
                }
            },
            onDelete = editing?.let { restCard ->
                {
                    showRestDialog = false
                    editingRestCard = null
                    jumpToAppendedItem = false
                    pendingRestAppendAfterLast = false
                    viewModel.removeRestInBuildWorkout(restCard.restItem.id)
                }
            },
            showRepeatBetweenSets = false,
            helperMessage = if (editing == null) {
                if (cards.isEmpty()) {
                    "Added as your first rest card. Drag it anytime in the sequence below."
                } else if (pendingRestAppendAfterLast) {
                    "Added at the end of your workout. Drag it anytime in the sequence below."
                } else {
                    "Inserted right after your current card. Drag it anytime in the sequence below."
                }
            } else {
                "Drag this rest card in the sequence below to reposition."
            },
            confirmButtonTestTag = "build_confirm_rest_button",
            closeButtonTestTag = "close_build_rest_dialog"
        )
    }

    pendingDeleteExercise?.let { exerciseToDelete ->
        val completedCount = exerciseToDelete.sets.count { it.isCompleted }
        val groupId = exerciseToDelete.supersetGroupId
        val hasLoneSupersetSurvivor = !groupId.isNullOrBlank() &&
            session.exercises.count { it.id != exerciseToDelete.id && it.supersetGroupId == groupId } == 1
        AvenzoConfirmationDialog(
            title = "Delete ${exerciseToDelete.exerciseName}?",
            message = "This removes ${exerciseToDelete.exerciseName} and its $completedCount logged ${if (completedCount == 1) "set" else "sets"} from this in-progress workout. Auto-generated rest cards for this exercise are removed too, while manual rests stay intact.",
            eyebrow = "REMOVE EXERCISE",
            tone = AvenzoMessageTone.DESTRUCTIVE,
            calloutTitle = if (hasLoneSupersetSurvivor) "Superset link will update" else "Undo available",
            calloutText = if (hasLoneSupersetSurvivor) {
                "Its superset partner will become a regular exercise. Completed workout history is never changed."
            } else {
                "You can tap Undo right after deleting to restore the exercise and recorded sets."
            },
            confirmLabel = "Delete Exercise",
            dismissLabel = "Keep Exercise",
            confirmTestTag = "confirm_delete_build_exercise_button",
            onConfirm = {
                val target = exerciseToDelete
                pendingDeleteExercise = null
                triggerDeleteExercise(target)
            },
            onDismiss = { pendingDeleteExercise = null }
        )
    }

    if (showSaveAndFinishDialog) {
        SaveAndFinishConfirmDialog(
            programName = session.programName,
            exerciseCount = session.exercises.size,
            completedSetsCount = completedSetCards,
            totalSetsCount = cards.count { it is WorkoutCard.ExerciseSetCard },
            onContinueWorkout = { showSaveAndFinishDialog = false },
            onSaveAndFinish = {
                showSaveAndFinishDialog = false
                viewModel.confirmSaveAndFinishBuildWorkout()
            }
        )
    }

    if (showExitOptionsDialog) {
        AvenzoConfirmationDialog(
            title = "Leave Build Workout?",
            message = "Your workout progress, exercises, sets, and rest cards stay saved so you can resume anytime from the calendar.",
            eyebrow = "ACTIVE SESSION",
            tone = AvenzoMessageTone.INFO,
            calloutTitle = "Progress preserved",
            calloutText = "Keep active to resume later, or discard below if you want to erase this draft session.",
            confirmLabel = "Keep active",
            dismissLabel = "Stay here",
            onConfirm = {
                showExitOptionsDialog = false
                onExitToCalendar()
            },
            onDismiss = { showExitOptionsDialog = false },
            bodyContent = {
                TextButton(
                    onClick = {
                        showExitOptionsDialog = false
                        viewModel.discardWorkout(onExitToCalendar)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("build_workout_discard_button")
                ) {
                    Text(
                        text = "Discard session permanently",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    if (showRenameDialog) {
        var nameInput by remember(session.programName) { mutableStateOf(session.programName) }
        CadenceModalDialog(
            onDismissRequest = { showRenameDialog = false },
            maxWidth = 420.dp,
            tone = AvenzoMessageTone.INFO
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AvenzoMessageHeader(
                    title = "Rename Program",
                    subtitle = "Updates your live session and saved program name.",
                    eyebrow = "EDIT PROGRAM",
                    tone = AvenzoMessageTone.INFO,
                    onClose = { showRenameDialog = false }
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 60) nameInput = it },
                    label = { Text("Program name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    colors = cadenceOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CadenceSecondaryButton(
                        onClick = { showRenameDialog = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel", maxLines = 1)
                    }
                    CadencePrimaryButton(
                        onClick = {
                            showRenameDialog = false
                            viewModel.updateBuildSessionProgramName(nameInput)
                        },
                        enabled = nameInput.trim().isNotEmpty(),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Save Name", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun BuildFinalCardActionsFace(
    completedSetCards: Int,
    totalSetCards: Int,
    onAddNewExercise: () -> Unit,
    onAddRest: () -> Unit,
    onFinishWorkout: () -> Unit,
    onFlipBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCadenceSemanticColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .testTag("build_final_card_actions")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(semantic.successTone.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = semantic.successTone,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "FINAL CARD COMPLETE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "What would you like to do next?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$completedSetCards of $totalSetCards sets completed in this session",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddNewExercise,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("final_card_add_exercise_button")
                ) {
                    Text("+ Add New Exercise", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }

                OutlinedButton(
                    onClick = onAddRest,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = semantic.restSurface,
                        contentColor = semantic.restAccent
                    ),
                    border = BorderStroke(1.2.dp, semantic.restBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("final_card_add_rest_button")
                ) {
                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("+ Add Rest", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }

                Button(
                    onClick = onFinishWorkout,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.successTone,
                        contentColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("final_card_finish_workout_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Finish Workout", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                }
            }

            TextButton(
                onClick = onFlipBack,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("final_card_back_button")
            ) {
                Text(
                    text = "Back to completed card",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildExerciseSetCard(
    card: WorkoutCard.ExerciseSetCard,
    exerciseIndex: Int,
    totalExercises: Int,
    weightUnit: String,
    onUpdateValues: (Double, Int) -> Unit,
    onCompleteAndFlip: (Double, Int) -> Unit,
    onDeleteExercise: () -> Unit
) {
    val exercise = card.sessionExercise
    val setRecord = card.setRecord
    val semantic = LocalCadenceSemanticColors.current
    var menuExpanded by remember(exercise.id) { mutableStateOf(false) }

    var weightText by remember(setRecord.id) {
        mutableStateOf(Formatters.formatWeightNumber(setRecord.actualWeight))
    }
    var repsText by remember(setRecord.id) {
        mutableStateOf(setRecord.actualReps.toString())
    }
    var weightFocused by remember(setRecord.id) { mutableStateOf(false) }
    var repsFocused by remember(setRecord.id) { mutableStateOf(false) }

    LaunchedEffect(setRecord.actualWeight, weightFocused) {
        if (!weightFocused) {
            val current = weightText.toDoubleOrNull()
            if (current == null || abs(current - setRecord.actualWeight) > 0.001) {
                weightText = Formatters.formatWeightNumber(setRecord.actualWeight)
            }
        }
    }
    LaunchedEffect(setRecord.actualReps, repsFocused) {
        if (!repsFocused && repsText.toIntOrNull() != setRecord.actualReps) {
            repsText = setRecord.actualReps.toString()
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(
            width = if (setRecord.isCompleted) 1.5.dp else 1.dp,
            color = if (setRecord.isCompleted) semantic.successTone else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .testTag("build_set_card_${setRecord.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TagBadge(
                        text = "Exercise ${exerciseIndex + 1}/$totalExercises",
                        isAccent = true
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TagBadge(
                            text = if (card.isDropset) {
                                "Dropset Stage ${card.dropsetStageNumber}/${card.totalDropsetStages}"
                            } else {
                                "Set ${card.setNumberInExercise}/${card.totalSetsInExercise}"
                            }
                        )
                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("build_active_exercise_menu_${exercise.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Options for ${exercise.exerciseName}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete Exercise",
                                            color = MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Medium
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteExercise()
                                    },
                                    modifier = Modifier.testTag("build_active_delete_exercise_${exercise.id}")
                                )
                            }
                        }
                    }
                }

                Text(
                    text = exercise.exerciseName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )

                // Set progress strip for this exercise
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    card.allExerciseSets.forEach { s ->
                        val isCurrent = s.id == setRecord.id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        s.isCompleted -> semantic.successTone
                                        isCurrent -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    }
                                )
                        )
                    }
                }

                if (exercise.machineSettings.isNotEmpty() || exercise.previousPerformance != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (exercise.machineSettings.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    exercise.machineSettings.forEach { m ->
                                        TagBadge("${m.label}: ${m.value}")
                                    }
                                }
                            }
                            exercise.previousPerformance?.let { prev ->
                                Text(
                                    text = "Last (${prev.sessionDate.formatShortDate()}): ${prev.setsCompleted} × ${prev.repsSummary} @ ${prev.weightSummary} $weightUnit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Planned target cleanly separated from Actual performance (no embedded rest)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Planned target",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${Formatters.formatWeight(setRecord.plannedWeight, weightUnit)} × ${setRecord.plannedReps} reps",
                            style = NumericTextStyles.metricSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { input ->
                                if (input.length <= 6 && input.all { it.isDigit() || it == '.' }) {
                                    weightText = input
                                    input.toDoubleOrNull()?.let { w ->
                                        onUpdateValues(w, repsText.toIntOrNull() ?: setRecord.actualReps)
                                    }
                                }
                            },
                            label = { Text("Actual ($weightUnit)") },
                            textStyle = NumericTextStyles.metricLarge.copy(textAlign = TextAlign.Center),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focus ->
                                    weightFocused = focus.isFocused
                                    if (!focus.isFocused && weightText.toDoubleOrNull() == null) {
                                        weightText = Formatters.formatWeightNumber(setRecord.actualWeight)
                                    }
                                }
                                .testTag("build_actual_weight_input_${setRecord.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BuildStepButton(
                                label = "-2.5",
                                onClick = {
                                    val next = ((weightText.toDoubleOrNull() ?: setRecord.actualWeight) - 2.5).coerceAtLeast(0.0)
                                    weightText = Formatters.formatWeightNumber(next)
                                    onUpdateValues(next, repsText.toIntOrNull() ?: setRecord.actualReps)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            BuildStepButton(
                                label = "+2.5",
                                onClick = {
                                    val next = (weightText.toDoubleOrNull() ?: setRecord.actualWeight) + 2.5
                                    weightText = Formatters.formatWeightNumber(next)
                                    onUpdateValues(next, repsText.toIntOrNull() ?: setRecord.actualReps)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = repsText,
                            onValueChange = { input ->
                                if (input.length <= 3 && input.all { it.isDigit() }) {
                                    repsText = input
                                    input.toIntOrNull()?.let { r ->
                                        onUpdateValues(weightText.toDoubleOrNull() ?: setRecord.actualWeight, r)
                                    }
                                }
                            },
                            label = { Text("Actual reps") },
                            textStyle = NumericTextStyles.metricLarge.copy(textAlign = TextAlign.Center),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focus ->
                                    repsFocused = focus.isFocused
                                    if (!focus.isFocused && repsText.toIntOrNull() == null) {
                                        repsText = setRecord.actualReps.toString()
                                    }
                                }
                                .testTag("build_actual_reps_input_${setRecord.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BuildStepButton(
                                label = "-1",
                                onClick = {
                                    val next = ((repsText.toIntOrNull() ?: setRecord.actualReps) - 1).coerceAtLeast(0)
                                    repsText = next.toString()
                                    onUpdateValues(weightText.toDoubleOrNull() ?: setRecord.actualWeight, next)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            BuildStepButton(
                                label = "+1",
                                onClick = {
                                    val next = ((repsText.toIntOrNull() ?: setRecord.actualReps) + 1).coerceAtMost(200)
                                    repsText = next.toString()
                                    onUpdateValues(weightText.toDoubleOrNull() ?: setRecord.actualWeight, next)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f, fill = false))

                Button(
                    onClick = {
                        val w = weightText.toDoubleOrNull() ?: setRecord.actualWeight
                        val r = repsText.toIntOrNull() ?: setRecord.actualReps
                        onCompleteAndFlip(w, r)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (setRecord.isCompleted) semantic.successTone else MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .testTag("build_complete_set_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (setRecord.isCompleted) "Set completed (tap to undo)" else "Complete Set",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
}

private data class BuildSessionSequenceModel(
    val topLevelSequence: List<ProgramSequenceItem>,
    val inlineRestsByExAndSet: Map<Pair<Long, Int>, List<ProgramRestItem>>,
    val supersetRoundRestsByGroupAndRound: Map<Pair<String, Int>, List<ProgramRestItem>>,
    val cardIndexBySetId: Map<Long, Int>,
    val cardIndexByRestId: Map<Long, Int>,
    val activeSetByExerciseId: Map<Long, Int>,
    val completedSetsByExerciseId: Map<Long, Set<Int>>,
    val sessionExById: Map<Long, SessionExerciseDetail>,
    val restCardById: Map<Long, WorkoutCard.RestCard>
)

private fun SessionExerciseDetail.toProgramExerciseItem(
    programId: Long,
    draft: ProgramBuilderDraft?
): ProgramExerciseItem {
    val sortedSets = sets.sortedBy { it.setIndex }
    val trackedAutoIds = draft?.autoRestIdsBySessionExId?.get(id).orEmpty()
    val hasAutoRest = trackedAutoIds.isNotEmpty()
    return ProgramExerciseItem(
        id = id,
        programId = programId,
        exerciseName = exerciseName,
        muscleGroup = draft?.muscleGroupsBySessionExId?.get(id),
        sortOrder = sortOrder,
        isDropset = isDropset,
        supersetGroupId = supersetGroupId,
        plannedSets = sortedSets.size.coerceAtLeast(plannedSets).coerceAtLeast(1),
        plannedReps = sortedSets.firstOrNull()?.plannedReps ?: plannedReps,
        plannedWeight = sortedSets.firstOrNull()?.plannedWeight ?: plannedWeight,
        restSeconds = restSeconds,
        machineSettings = machineSettings,
        sets = sortedSets.map {
            ProgramSetItem(
                id = it.id,
                setIndex = it.setIndex,
                plannedWeight = it.plannedWeight,
                plannedReps = it.plannedReps
            )
        },
        dropsetStages = if (isDropset) {
            sortedSets.map {
                DropsetStageItem(
                    id = it.id,
                    stageIndex = it.setIndex,
                    plannedWeight = it.plannedWeight,
                    plannedReps = it.plannedReps
                )
            }
        } else {
            emptyList()
        },
        previousPerformance = previousPerformance,
        autoRestBetweenSets = hasAutoRest,
        autoRestDurationSeconds = restSeconds,
        exerciseKey = exerciseKey
    )
}

private fun buildSessionSequenceModel(
    session: WorkoutSessionDetail,
    cards: List<WorkoutCard>,
    currentIndex: Int,
    draft: ProgramBuilderDraft?
): BuildSessionSequenceModel {
    val programId = session.sourceProgramId ?: 0L
    val sessionExById = session.exercises.associateBy { it.id }
    val programExById = session.exercises.associate { ex ->
        ex.id to ex.toProgramExerciseItem(programId, draft)
    }

    val cardIndexBySetId = mutableMapOf<Long, Int>()
    val cardIndexByRestId = mutableMapOf<Long, Int>()
    val activeSetByExId = mutableMapOf<Long, Int>()
    val completedSetsByExId = mutableMapOf<Long, MutableSet<Int>>()
    val restCardById = mutableMapOf<Long, WorkoutCard.RestCard>()

    cards.forEachIndexed { idx, card ->
        when (card) {
            is WorkoutCard.ExerciseSetCard -> {
                cardIndexBySetId[card.setRecord.id] = idx
                if (idx == currentIndex) {
                    activeSetByExId[card.sessionExercise.id] = card.setRecord.setIndex
                }
                if (card.isCompleted) {
                    completedSetsByExId.getOrPut(card.sessionExercise.id) { mutableSetOf() }
                        .add(card.setRecord.setIndex)
                }
            }

            is WorkoutCard.RestCard -> {
                cardIndexByRestId[card.restItem.id] = idx
                restCardById[card.restItem.id] = card
            }
        }
    }

    val topLevel = mutableListOf<ProgramSequenceItem>()
    val inlineRests = mutableMapOf<Pair<Long, Int>, MutableList<ProgramRestItem>>()
    val roundRests = mutableMapOf<Pair<String, Int>, MutableList<ProgramRestItem>>()
    val emittedExerciseIds = mutableSetOf<Long>()
    val trackedAutoIdsAll = draft?.autoRestIdsBySessionExId?.values?.flatten()?.toSet().orEmpty()

    cards.forEachIndexed { idx, card ->
        when (card) {
            is WorkoutCard.ExerciseSetCard -> {
                val exId = card.sessionExercise.id
                if (emittedExerciseIds.add(exId)) {
                    programExById[exId]?.let { topLevel.add(ProgramSequenceItem.ExerciseItem(it)) }
                }
            }

            is WorkoutCard.RestCard -> {
                val prevSet = cards.take(idx).lastOrNull { it is WorkoutCard.ExerciseSetCard } as? WorkoutCard.ExerciseSetCard
                val nextSet = cards.drop(idx + 1).firstOrNull { it is WorkoutCard.ExerciseSetCard } as? WorkoutCard.ExerciseSetCard
                val isAuto = card.restItem.id in trackedAutoIdsAll

                if (prevSet != null && nextSet != null &&
                    prevSet.sessionExercise.id == nextSet.sessionExercise.id &&
                    prevSet.sessionExercise.supersetGroupId == null &&
                    !prevSet.isDropset
                ) {
                    val key = prevSet.sessionExercise.id to prevSet.setRecord.setIndex
                    inlineRests.getOrPut(key) { mutableListOf() }.add(
                        ProgramRestItem(
                            id = card.restItem.id,
                            programId = programId,
                            sortOrder = card.cardOrder,
                            durationSeconds = card.restItem.durationSeconds,
                            targetExerciseId = prevSet.sessionExercise.id,
                            afterSetIndex = prevSet.setRecord.setIndex,
                            isAutoGenerated = isAuto
                        )
                    )
                } else if (prevSet != null && nextSet != null &&
                    prevSet.sessionExercise.supersetGroupId != null &&
                    prevSet.sessionExercise.supersetGroupId == nextSet.sessionExercise.supersetGroupId
                ) {
                    val gid = prevSet.sessionExercise.supersetGroupId!!
                    val key = gid to prevSet.setRecord.setIndex
                    roundRests.getOrPut(key) { mutableListOf() }.add(
                        ProgramRestItem(
                            id = card.restItem.id,
                            programId = programId,
                            sortOrder = card.cardOrder,
                            durationSeconds = card.restItem.durationSeconds,
                            targetSupersetGroupId = gid,
                            afterSetIndex = prevSet.setRecord.setIndex,
                            isAutoGenerated = isAuto
                        )
                    )
                } else {
                    topLevel.add(
                        ProgramSequenceItem.RestItem(
                            ProgramRestItem(
                                id = card.restItem.id,
                                programId = programId,
                                sortOrder = card.cardOrder,
                                durationSeconds = card.restItem.durationSeconds,
                                isAutoGenerated = isAuto
                            )
                        )
                    )
                }
            }
        }
    }

    return BuildSessionSequenceModel(
        topLevelSequence = topLevel,
        inlineRestsByExAndSet = inlineRests,
        supersetRoundRestsByGroupAndRound = roundRests,
        cardIndexBySetId = cardIndexBySetId,
        cardIndexByRestId = cardIndexByRestId,
        activeSetByExerciseId = activeSetByExId,
        completedSetsByExerciseId = completedSetsByExId,
        sessionExById = sessionExById,
        restCardById = restCardById
    )
}

@Composable
private fun BuildMiniSequenceEditor(
    session: WorkoutSessionDetail,
    cards: List<WorkoutCard>,
    currentIndex: Int,
    draft: ProgramBuilderDraft?,
    weightUnit: String,
    expandedExerciseIds: Set<Long>,
    dragState: ProgramEditorDragState,
    onToggleExpand: (Long) -> Unit,
    onSelectCard: (Int) -> Unit,
    onEditExercise: (SessionExerciseDetail) -> Unit,
    onUpdateSet: (sessionExerciseId: Long, setIndex: Int, weight: Double, reps: Int) -> Unit,
    onAddSet: (sessionExerciseId: Long) -> Unit,
    onRemoveSet: (sessionExerciseId: Long, setIndex: Int) -> Unit,
    onMoveBlock: (blockKey: String, targetGapIndex: Int) -> Unit,
    onEditRest: (WorkoutCard.RestCard) -> Unit,
    onRemoveRest: (Long) -> Unit,
    onDeleteExercise: (SessionExerciseDetail) -> Unit,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit,
    modifier: Modifier = Modifier
) {
    val model = remember(session, cards, currentIndex, draft) {
        buildSessionSequenceModel(session, cards, currentIndex, draft)
    }
    val blocks = remember(model.topLevelSequence) {
        buildDisplayBlocks(model.topLevelSequence)
    }
    val semantic = LocalCadenceSemanticColors.current
    val totalSets = remember(cards) { cards.count { it is WorkoutCard.ExerciseSetCard } }
    val totalRests = remember(cards) { cards.count { it is WorkoutCard.RestCard } }
    val activeTopGap = (dragState.dropTarget as? EditorDropTarget.TopLevel)?.gapIndex
    val dragAccent = if (dragState.draggedItem is EditorDragItem.RestItem) {
        semantic.restAccent
    } else {
        MaterialTheme.colorScheme.primary
    }

    fun jumpToSet(exId: Long, setIndex: Int) {
        val setRec = model.sessionExById[exId]?.sets?.firstOrNull { it.setIndex == setIndex } ?: return
        val cardIdx = model.cardIndexBySetId[setRec.id] ?: return
        onSelectCard(cardIdx)
    }

    Column(
        modifier = modifier.testTag("build_readable_sequence"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = "WORKOUT SEQUENCE",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Drag to reorder · tap to edit or jump",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
            Text(
                text = "${session.exercises.size} ex · $totalSets sets · $totalRests rests",
                style = NumericTextStyles.metricSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            blocks.forEachIndexed { blockIdx, block ->
                DisposableEffect(block.blockKey) {
                    onDispose {
                        dragState.topLevelBlockBounds.remove(block.blockKey)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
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
                            val exInlineRests = model.inlineRestsByExAndSet
                                .filterKeys { it.first == block.exercise.id }
                                .mapKeys { it.key.second }
                            ExpandableExerciseCard(
                                exercise = block.exercise,
                                weightUnit = weightUnit,
                                isExpanded = block.exercise.id in expandedExerciseIds,
                                insideSuperset = false,
                                supersetIndexLabel = null,
                                canMoveUp = blockIdx > 0,
                                canMoveDown = blockIdx < blocks.lastIndex,
                                canGroupSuperset = false,
                                selectionMode = false,
                                isSelected = false,
                                dragItem = EditorDragItem.SingleExercise(block.exercise),
                                dragState = dragState,
                                inlineRestsBySet = exInlineRests,
                                onToggleExpand = { onToggleExpand(block.exercise.id) },
                                onToggleSelect = {},
                                onEditDetails = {
                                    model.sessionExById[block.exercise.id]?.let(onEditExercise)
                                },
                                onUpdateSet = { setIdx, w, r ->
                                    onUpdateSet(block.exercise.id, setIdx, w, r)
                                },
                                onAddSet = { onAddSet(block.exercise.id) },
                                onRemoveSet = { setIdx -> onRemoveSet(block.exercise.id, setIdx) },
                                onMoveUp = { onMoveBlock(block.blockKey, blockIdx - 1) },
                                onMoveDown = { onMoveBlock(block.blockKey, blockIdx + 2) },
                                onRemoveFromSuperset = null,
                                onDelete = {
                                    model.sessionExById[block.exercise.id]?.let(onDeleteExercise)
                                },
                                onEditRest = { rest ->
                                    model.restCardById[rest.id]?.let(onEditRest)
                                },
                                onDeleteRest = { restId -> onRemoveRest(restId) },
                                onDragCommit = onDragCommit,
                                compact = true,
                                activeSetIndex = model.activeSetByExerciseId[block.exercise.id],
                                completedSetIndices = model.completedSetsByExerciseId[block.exercise.id].orEmpty(),
                                onJumpToSet = { setIdx -> jumpToSet(block.exercise.id, setIdx) },
                                showDuplicateAction = false,
                                showReorderButtonsInMenu = true
                            )
                        }

                        is EditorDisplayBlock.SupersetBlock -> {
                            val roundRests = model.supersetRoundRestsByGroupAndRound
                                .filterKeys { it.first == block.groupId }
                                .mapKeys { it.key.second }
                            FusedSupersetBlock(
                                groupId = block.groupId,
                                exercises = block.exercises,
                                supersetRoundRests = roundRests,
                                expandedExerciseIds = expandedExerciseIds,
                                weightUnit = weightUnit,
                                canMoveUp = blockIdx > 0,
                                canMoveDown = blockIdx < blocks.lastIndex,
                                hasAvailableStandaloneExercises = false,
                                selectionMode = false,
                                selectedForSuperset = emptySet(),
                                dragState = dragState,
                                onToggleExpand = onToggleExpand,
                                onToggleSelect = {},
                                onEditExercise = { progEx ->
                                    model.sessionExById[progEx.id]?.let(onEditExercise)
                                },
                                onUpdateSet = { progEx, setIdx, w, r ->
                                    onUpdateSet(progEx.id, setIdx, w, r)
                                },
                                onAddSet = { progEx -> onAddSet(progEx.id) },
                                onRemoveSet = { progEx, setIdx -> onRemoveSet(progEx.id, setIdx) },
                                onRemoveFromSuperset = {},
                                onDeleteExercise = { exId ->
                                    model.sessionExById[exId]?.let(onDeleteExercise)
                                },
                                onAddExerciseToGroup = {},
                                onMoveBlockUp = { onMoveBlock(block.blockKey, blockIdx - 1) },
                                onMoveBlockDown = { onMoveBlock(block.blockKey, blockIdx + 2) },
                                onDissolveSuperset = {},
                                onEditRest = { rest ->
                                    model.restCardById[rest.id]?.let(onEditRest)
                                },
                                onDeleteRest = { restId -> onRemoveRest(restId) },
                                onDragCommit = onDragCommit,
                                compact = true,
                                activeSetByExerciseId = model.activeSetByExerciseId,
                                completedSetsByExerciseId = model.completedSetsByExerciseId,
                                onJumpToSet = { exId, setIdx -> jumpToSet(exId, setIdx) },
                                showDissolveAction = false,
                                showReorderButtons = true,
                                showDuplicateAction = false
                            )
                        }

                        is EditorDisplayBlock.RestBlock -> {
                            val restCard = model.restCardById[block.restItem.id]
                            val cardIdx = model.cardIndexByRestId[block.restItem.id]
                            RestSequenceCard(
                                restItem = block.restItem,
                                canMoveUp = blockIdx > 0,
                                canMoveDown = blockIdx < blocks.lastIndex,
                                dragState = dragState,
                                onEdit = { restCard?.let(onEditRest) },
                                onMoveUp = { onMoveBlock(block.blockKey, blockIdx - 1) },
                                onMoveDown = { onMoveBlock(block.blockKey, blockIdx + 2) },
                                onDelete = { onRemoveRest(block.restItem.id) },
                                onDragCommit = onDragCommit,
                                compact = true,
                                isCurrent = cardIdx != null && cardIdx == currentIndex,
                                isCompleted = restCard?.restItem?.isCompleted == true,
                                onSelectCard = cardIdx?.let { idx -> { onSelectCard(idx) } },
                                modifier = Modifier.testTag("build_seq_rest_${block.restItem.id}")
                            )
                        }
                    }
                }
            }

            if (activeTopGap == blocks.size && blocks.isNotEmpty()) {
                DropInsertionLine(accentColor = dragAccent)
            }
        }
    }
}

@Composable
private fun BuildStepButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        modifier = modifier.defaultMinSize(minHeight = 48.dp)
    ) {
        Text(
            text = label,
            style = NumericTextStyles.metricSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SaveAndFinishConfirmDialog(
    programName: String,
    exerciseCount: Int,
    completedSetsCount: Int,
    totalSetsCount: Int,
    onContinueWorkout: () -> Unit,
    onSaveAndFinish: () -> Unit
) {
    CadenceModalDialog(
        onDismissRequest = {},
        dismissOnBackPress = false,
        dismissOnClickOutside = false,
        maxWidth = 430.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_and_finish_confirm_dialog"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlipToFront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Finish and save your program?",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$programName · $exerciseCount ${if (exerciseCount == 1) "exercise" else "exercises"} · $completedSetsCount/$totalSetsCount sets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Your workout will be saved and your exercise sequence will be assembled for review.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CadenceSecondaryButton(
                    onClick = onContinueWorkout,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("build_continue_workout_button")
                ) {
                    Text(
                        text = "Continue Workout",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CadencePrimaryButton(
                    onClick = onSaveAndFinish,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("build_confirm_save_finish_button")
                ) {
                    Text(
                        text = "Save & Finish",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun FullDeckFlipStage(
    draft: ProgramBuilderDraft,
    elapsedSeconds: Int,
    onFlipFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val semantic = LocalCadenceSemanticColors.current
    val deckFlip = remember { Animatable(0f) }

    // Prevent hardware back from skipping the deck flip stage abruptly
    BackHandler(enabled = true) {}

    LaunchedEffect(draft.sessionId) {
        if (!reducedMotion) {
            deckFlip.snapTo(0f)
            deckFlip.animateTo(
                targetValue = 360f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
            delay(280L)
        } else {
            delay(220L)
        }
        onFlipFinished()
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("build_deck_flip_stage"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.Center
        ) {
            val rotation = deckFlip.value
            val showOrganizedFront = reducedMotion || rotation >= 180f

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 8.dp,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 20.dp)
                    .graphicsLayer {
                        if (!reducedMotion) {
                            rotationY = rotation
                            cameraDistance = 14f * density.density
                        }
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                        .graphicsLayer {
                            // Keep text right-way-around on back half of 360 flip
                            if (!reducedMotion && rotation in 90f..270f) {
                                rotationY = 180f
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlipToFront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Text(
                        text = if (showOrganizedFront) "Program Sequence Assembled" else "Flipping Your Deck…",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "${draft.programName} · ${Formatters.formatDurationSeconds(elapsedSeconds)}",
                        style = NumericTextStyles.metricSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    // Strict forward chronological order starting with Exercise A -> Sets/Rests -> Exercise B -> Exercise C
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            var exIdx = 0
                            draft.entries.take(6).forEach { entry ->
                                when (entry) {
                                    is ProgramBuilderSequenceEntry.ExerciseEntry -> {
                                        val letter = ('A' + (exIdx % 26))
                                        exIdx++
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "$letter. ${entry.exerciseName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "${entry.sets.size} sets",
                                                style = NumericTextStyles.metricSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    is ProgramBuilderSequenceEntry.StandaloneRestEntry -> {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Timer,
                                                contentDescription = null,
                                                tint = semantic.restAccent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Rest · ${Formatters.formatRestShort(entry.durationSeconds)}",
                                                style = NumericTextStyles.metricSmall,
                                                color = semantic.onRestSurface
                                            )
                                        }
                                    }
                                }
                            }
                            if (draft.entries.size > 6) {
                                Text(
                                    text = "+${draft.entries.size - 6} more entries",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = onFlipFinished,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("skip_deck_flip_to_review_button")
                    ) {
                        Text("Open Review")
                    }
                }
            }
        }
    }
}
