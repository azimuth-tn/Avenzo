package com.example.ui.workout

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.Formatters
import com.example.domain.WorkoutCard
import com.example.domain.WorkoutSessionSummary
import com.example.timer.RestTimerNotifications
import com.example.ui.components.AvenzoConfirmationDialog
import com.example.ui.components.AvenzoConsequenceCallout
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.recap.WorkoutRecapStudio
import com.example.ui.ven.VenEditorScreen
import com.example.ui.ven.VenPostWorkoutPrompt
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.flow.StateFlow

@Composable
fun WorkoutZoneScreen(
    viewModel: WorkoutZoneViewModel,
    onExitToCalendar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()

    val lifecycleOwner = LocalLifecycleOwner.current

    var showFinishConfirmDialog by remember { mutableStateOf(false) }
    var showExitOptionsDialog by remember { mutableStateOf(false) }
    var showOverlayRationaleDialog by remember { mutableStateOf(false) }
    var notificationBannerDismissed by remember { mutableStateOf(false) }
    var overlayBannerDismissed by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(RestTimerNotifications.hasNotificationPermission(context))
    }
    var canAutoReturnOverApps by remember {
        mutableStateOf(RestTimerNotifications.canAutoReturnOverApps(context))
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
                canAutoReturnOverApps = RestTimerNotifications.canAutoReturnOverApps(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = uiState.completedSummary == null && uiState.completedRecap == null) {
        showExitOptionsDialog = true
    }

    val completedRecap = uiState.completedRecap
    if (completedRecap != null) {
        var postDestination by remember(completedRecap.sessionId) {
            mutableStateOf(PostWorkoutDestination.PROMPT)
        }
        when (postDestination) {
            PostWorkoutDestination.PROMPT -> {
                VenPostWorkoutPrompt(
                    recap = completedRecap,
                    weightUnit = uiState.settings.weightUnit,
                    onCreateVen = { postDestination = PostWorkoutDestination.VEN },
                    onNotNow = { postDestination = PostWorkoutDestination.RECAP },
                    modifier = modifier
                )
            }
            PostWorkoutDestination.VEN -> {
                VenEditorScreen(
                    recap = completedRecap,
                    weightUnit = uiState.settings.weightUnit,
                    onExit = onExitToCalendar,
                    modifier = modifier
                )
            }
            PostWorkoutDestination.RECAP -> {
                WorkoutRecapStudio(
                    recap = completedRecap,
                    weightUnit = uiState.settings.weightUnit,
                    isCompletedFlow = true,
                    onDone = onExitToCalendar,
                    onOpenVen = { postDestination = PostWorkoutDestination.VEN },
                    modifier = modifier
                )
            }
        }
        return
    }

    val completedSummary = uiState.completedSummary
    if (completedSummary != null) {
        SessionCompleteScreen(
            summary = completedSummary,
            weightUnit = uiState.settings.weightUnit,
            onDone = onExitToCalendar,
            modifier = modifier
        )
        return
    }

    val session = uiState.session
    if (session == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator()
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No exercises in this program.", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onExitToCalendar) { Text("Back to Calendar") }
                }
            }
        }
        return
    }

    if (session.isBuildWhileWorkingOut) {
        BuildWhileWorkingOutHost(
            session = session,
            uiState = uiState,
            viewModel = viewModel,
            onExitToCalendar = onExitToCalendar,
            modifier = modifier
        )
        return
    }

    val cards = session.cards
    if (cards.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No sets in this program.", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onExitToCalendar) { Text("Back to Calendar") }
            }
        }
        return
    }

    val initialCardIndex = session.currentExerciseIndex.coerceIn(0, cards.lastIndex)
    val deckState = rememberWorkoutDeckState(initialIndex = initialCardIndex)
    val pillListState = rememberLazyListState()

    val currentIndex = deckState.displayedIndex.coerceIn(0, cards.lastIndex)

    LaunchedEffect(currentIndex) {
        pillListState.animateScrollToItem((currentIndex - 1).coerceAtLeast(0))
    }

    val (completedSetCardsCount, totalSetCardsCount) = remember(cards) {
        var done = 0
        var total = 0
        for (card in cards) {
            if (card is WorkoutCard.ExerciseSetCard) {
                total++
                if (card.isCompleted) done++
            }
        }
        done to total.coerceAtLeast(1)
    }
    val workoutProgress by animateFloatAsState(
        targetValue = (completedSetCardsCount.toFloat() / totalSetCardsCount.toFloat()).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "overall_workout_progress"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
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
                                    .testTag("workout_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Minimize or exit workout")
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = session.programName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                        text = "Card ${currentIndex + 1} of ${cards.size}",
                                        style = NumericTextStyles.metricSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("workout_exercise_position")
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val anyIncomplete = session.exercises.any { ex -> ex.sets.any { !it.isCompleted } }
                                    if (anyIncomplete) showFinishConfirmDialog = true else viewModel.finishWorkout()
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("finish_workout_button")
                            ) {
                                Text("Finish", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        // Overall Set Progress Bar (Subtle Electric Blue)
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

                        // Sequence Stepper Pills (Sets + Distinct Rest Cards)
                        LazyRow(
                            state = pillListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .align(Alignment.CenterHorizontally),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = cards,
                                key = { _, c -> c.stableKey },
                                contentType = { _, c -> if (c is WorkoutCard.RestCard) "rest_pill" else "set_pill" }
                            ) { idx, card ->
                                val isSelected = idx == currentIndex
                                when (card) {
                                    is WorkoutCard.RestCard -> {
                                        Surface(
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.selectCardIndex(idx)
                                                },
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
                                                .defaultMinSize(minHeight = 36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    viewModel.selectCardIndex(idx)
                                                },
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
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                        // Compact background rest status pill if user swiped away from Rest card while timer ticks
                        val currentCard = cards.getOrNull(currentIndex)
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
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Dismiss", color = semantic.restAccent)
                                    }
                                }
                            }
                        }

                        // Visible Previous & Next / Finish Controls alongside swipe
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (currentIndex > 0) {
                                        viewModel.selectCardIndex(currentIndex - 1)
                                    }
                                },
                                enabled = currentIndex > 0,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 50.dp)
                                    .testTag("workout_prev_card_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Previous")
                            }

                            if (currentIndex < cards.lastIndex) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectCardIndex(currentIndex + 1)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 50.dp)
                                        .testTag("workout_next_card_button")
                                ) {
                                    Text("Next", color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                Button(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val anyIncomplete = session.exercises.any { ex -> ex.sets.any { !it.isCompleted } }
                                        if (anyIncomplete) showFinishConfirmDialog = true else viewModel.finishWorkout()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .defaultMinSize(minHeight = 50.dp)
                                        .testTag("workout_complete_session_button")
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Finish workout", style = MaterialTheme.typography.labelLarge)
                                }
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable rest timer notifications",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Alerts notify you if your screen locks or you switch apps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            ) {
                                Text("Enable")
                            }
                            IconButton(
                                onClick = { notificationBannerDismissed = true },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification banner", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                } else if (uiState.settings.autoReturnOnRestEnd &&
                    !canAutoReturnOverApps &&
                    !overlayBannerDismissed
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("auto_return_permission_banner"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Timer,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-return from other apps",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Allow Display over other apps to jump straight back when rest ends.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { showOverlayRationaleDialog = true },
                                modifier = Modifier.testTag("allow_auto_return_button")
                            ) {
                                Text("Allow")
                            }
                            IconButton(
                                onClick = { overlayBannerDismissed = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss auto-return banner",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Physical 3D flip-exit Stacked Card Deck — throw ALWAYS completes set/rest and promotes next card
                StackedWorkoutCardDeck(
                    cards = cards,
                    currentIndex = session.currentExerciseIndex,
                    deckState = deckState,
                    reducedMotion = reducedMotion,
                    onIndexCommitted = { committedIdx ->
                        viewModel.selectCardIndex(committedIdx)
                    },
                    onCardThrown = { thrownIdx, thrownCard, nextIdx ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.completeCardOnThrow(thrownIdx, thrownCard, nextIdx)
                    },
                    onFinalCardThrown = { finalIdx, finalCard ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.completeFinalCardOnThrow(finalIdx, finalCard)
                    },
                    modifier = Modifier.weight(1f)
                ) { pageIndex, card, layerState ->
                        when (card) {
                            is WorkoutCard.ExerciseSetCard -> {
                                ExerciseSetCardPage(
                                    card = card,
                                    weightUnit = uiState.settings.weightUnit,
                                    isFinalCard = pageIndex == cards.lastIndex,
                                    layerState = layerState,
                                    onUpdateValues = { weight, reps ->
                                        viewModel.updateSetRecordValues(card.setRecord, weight, reps)
                                    },
                                    onCompleteSet = { weight, reps ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.completeSetCardAndAdvance(pageIndex, card, weight, reps)
                                    }
                                )
                            }

                            is WorkoutCard.RestCard -> {
                                val clock by viewModel.clockState.collectAsStateWithLifecycle()
                                RestCardPage(
                                    card = card,
                                    timerState = uiState.restTimer,
                                    remainingSeconds = clock.restRemainingSeconds,
                                    layerState = layerState,
                                    onStartTimer = { viewModel.startRestForCard(card) },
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
                                        viewModel.skipRestCardAndAdvance(pageIndex, card)
                                    },
                                    alarmIssueMessage = uiState.alarmIssueMessage
                                )
                            }
                        }
                    }
            }
        }

        // In-App Focus Period Overlay when rest expires
        FocusPeriodOverlayHost(
            clockStateFlow = viewModel.clockState,
            exerciseLabel = uiState.restTimer.exerciseLabel,
            totalFocusSeconds = uiState.settings.focusPeriodSeconds.coerceAtLeast(1),
            isMuted = uiState.restTimer.isMuted,
            alarmStatus = uiState.restTimer.resolvedStatus,
            onMute = viewModel::muteAlarm,
            onAddRest15 = { viewModel.addRestTime(15) },
            onContinue = viewModel::dismissFocusOverlay
        )
    }

    if (showFinishConfirmDialog) {
        val totalSessionSets = session.exercises.sumOf { it.sets.size }.coerceAtLeast(totalSetCardsCount)
        val completedSessionSets = session.exercises.sumOf { ex -> ex.sets.count { it.isCompleted } }
        val finishClock by viewModel.clockState.collectAsStateWithLifecycle()

        CadenceModalDialog(
            onDismissRequest = { showFinishConfirmDialog = false },
            maxWidth = 420.dp,
            tone = AvenzoMessageTone.WARNING
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AvenzoMessageHeader(
                    title = "Finish workout early?",
                    subtitle = "${session.programName} · ${Formatters.formatDurationSeconds(finishClock.elapsedSessionSeconds)}",
                    eyebrow = "UNFINISHED SETS",
                    tone = AvenzoMessageTone.WARNING,
                    onClose = { showFinishConfirmDialog = false },
                    closeButtonTestTag = "close_finish_workout_dialog_button"
                )

                Spacer(Modifier.height(16.dp))

                AvenzoConsequenceCallout(
                    title = "Some sets are still unchecked ($completedSessionSets/$totalSessionSets)",
                    text = "Completed sets will be saved to your workout history.",
                    tone = AvenzoMessageTone.WARNING
                )

                Spacer(Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CadenceSecondaryButton(
                        onClick = { showFinishConfirmDialog = false },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("finish_workout_keep_training_button")
                    ) {
                        Text(
                            text = "Keep training",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                    CadencePrimaryButton(
                        onClick = {
                            showFinishConfirmDialog = false
                            viewModel.finishWorkout()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("finish_workout_confirm_button")
                    ) {
                        Text(
                            text = "Finish & Save",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showExitOptionsDialog) {
        AvenzoConfirmationDialog(
            title = "Leave Workout Zone?",
            message = "Your workout and active rest timer keep running if you return to the calendar.",
            eyebrow = "ACTIVE SESSION",
            tone = AvenzoMessageTone.WARNING,
            calloutTitle = "Session protection",
            calloutText = "Tap Keep active to resume later, or discard to erase this session permanently.",
            calloutTone = AvenzoMessageTone.INFO,
            confirmLabel = "Keep active",
            dismissLabel = "Stay here",
            onConfirm = {
                showExitOptionsDialog = false
                onExitToCalendar()
            },
            onDismiss = { showExitOptionsDialog = false },
            showCloseButton = true,
            bodyContent = {
                TextButton(
                    onClick = {
                        showExitOptionsDialog = false
                        viewModel.discardWorkout(onExitToCalendar)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("workout_discard_session_button")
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

    if (showOverlayRationaleDialog) {
        AvenzoConfirmationDialog(
            title = "Return automatically?",
            message = "Display over other apps lets AVENZO bring you straight back to Workout Zone when your rest timer reaches zero.",
            eyebrow = "AUTO-RETURN PERMISSION",
            tone = AvenzoMessageTone.PERMISSION,
            icon = Icons.Outlined.NotificationsActive,
            calloutText = "Only used when a rest interval ends while you are in another app.",
            confirmLabel = "Open settings",
            dismissLabel = "Not now",
            onConfirm = {
                showOverlayRationaleDialog = false
                RestTimerNotifications.openOverlayPermissionSettings(context)
            },
            onDismiss = { showOverlayRationaleDialog = false }
        )
    }
}

@Composable
internal fun WorkoutElapsedDurationText(
    clockStateFlow: StateFlow<WorkoutClockState>,
    modifier: Modifier = Modifier
) {
    val clock by clockStateFlow.collectAsStateWithLifecycle()
    Text(
        text = Formatters.formatDurationSeconds(clock.elapsedSessionSeconds),
        style = NumericTextStyles.metricSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

@Composable
internal fun RestRunningBannerText(
    clockStateFlow: StateFlow<WorkoutClockState>,
    color: Color
) {
    val clock by clockStateFlow.collectAsStateWithLifecycle()
    Text(
        text = "Rest running · ${Formatters.formatDurationSeconds(clock.restRemainingSeconds)}",
        style = NumericTextStyles.metricSmall,
        color = color,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun FocusPeriodOverlayHost(
    clockStateFlow: StateFlow<WorkoutClockState>,
    exerciseLabel: String,
    totalFocusSeconds: Int,
    isMuted: Boolean,
    alarmStatus: com.example.domain.RestTimerStatus,
    onMute: () -> Unit,
    onAddRest15: () -> Unit,
    onContinue: () -> Unit
) {
    val clock by clockStateFlow.collectAsStateWithLifecycle()
    AnimatedVisibility(
        visible = clock.showFocusOverlay,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        FocusPeriodOverlay(
            exerciseLabel = exerciseLabel,
            remainingFocusSeconds = clock.focusRemainingSeconds,
            totalFocusSeconds = totalFocusSeconds,
            isMuted = isMuted,
            alarmStatus = alarmStatus,
            onMute = onMute,
            onAddRest15 = onAddRest15,
            onContinue = onContinue
        )
    }
}

@Composable
private fun FocusPeriodOverlay(
    exerciseLabel: String,
    remainingFocusSeconds: Int,
    totalFocusSeconds: Int,
    isMuted: Boolean,
    alarmStatus: com.example.domain.RestTimerStatus,
    onMute: () -> Unit,
    onAddRest15: () -> Unit,
    onContinue: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("focus_period_overlay"),
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(cadenceSystemBarAndCutoutInsets()),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
            val statusLabel = when (alarmStatus) {
                com.example.domain.RestTimerStatus.ALARM_ACTIVE -> "REST COMPLETE · ALARM RINGING"
                com.example.domain.RestTimerStatus.ALARM_MUTED -> "REST COMPLETE · ALARM MUTED"
                com.example.domain.RestTimerStatus.ALARM_AUTO_STOPPED -> "REST COMPLETE · ALARM STOPPED"
                else -> "REST COMPLETE"
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("focus_overlay_status_text")
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (exerciseLabel.isNotBlank()) "Up next: $exerciseLabel" else "Ready for next set",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(28.dp))

            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(168.dp)) {
                CircularProgressIndicator(
                    progress = { (remainingFocusSeconds.toFloat() / totalFocusSeconds.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxSize(),
                    strokeWidth = 5.dp,
                    strokeCap = StrokeCap.Round,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${remainingFocusSeconds}s",
                        style = NumericTextStyles.timerDisplay
                    )
                    Text(
                        text = "Focus window",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val canMute = alarmStatus == com.example.domain.RestTimerStatus.ALARM_ACTIVE && !isMuted
                OutlinedButton(
                    onClick = onMute,
                    enabled = canMute,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("focus_overlay_mute_button")
                ) {
                    Text(
                        when {
                            isMuted || alarmStatus == com.example.domain.RestTimerStatus.ALARM_MUTED -> "Alarm muted"
                            alarmStatus == com.example.domain.RestTimerStatus.ALARM_AUTO_STOPPED -> "Alarm stopped"
                            else -> "Mute alarm"
                        }
                    )
                }
                OutlinedButton(
                    onClick = onAddRest15,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("+15s Rest")
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("dismiss_focus_overlay_button")
            ) {
                Text("Continue training", style = MaterialTheme.typography.labelLarge)
            }
            }
        }
    }
}

@Composable
private fun SessionCompleteScreen(
    summary: WorkoutSessionSummary,
    weightUnit: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCadenceSemanticColors.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(semantic.successTone.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Session complete",
                    tint = semantic.successTone,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Session Complete",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${summary.programName} · ${summary.completedDate.formatDayHeader()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SummaryMetricRow(
                        label = "Duration",
                        value = Formatters.formatDurationVerbose(summary.durationSeconds)
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SummaryMetricRow(
                        label = "Exercises completed",
                        value = "${summary.completedExercises} / ${summary.totalExercises}"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SummaryMetricRow(
                        label = "Sets completed",
                        value = "${summary.completedSets} / ${summary.totalSets}"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SummaryMetricRow(
                        label = "Total volume",
                        value = Formatters.formatWeight(summary.totalVolume, weightUnit)
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            Button(
                onClick = onDone,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("session_complete_done_button")
            ) {
                Text("Return to calendar", style = MaterialTheme.typography.labelLarge)
            }
        }
        }
    }
}

@Composable
private fun SummaryMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = NumericTextStyles.metricMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private enum class PostWorkoutDestination {
    PROMPT,
    VEN,
    RECAP
}
