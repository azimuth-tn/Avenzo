package com.example.ui.workout

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ActiveRestTimerState
import com.example.domain.Formatters
import com.example.domain.WorkoutCard
import com.example.ui.calendar.TagBadge
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseSetCardPage(
    card: WorkoutCard.ExerciseSetCard,
    weightUnit: String,
    isFinalCard: Boolean,
    layerState: DeckLayerVisualState = DeckLayerVisualState(isTopCard = true, layerOffsetFromTop = 0),
    onUpdateValues: (weight: Double, reps: Int) -> Unit,
    onCompleteSet: (weight: Double, reps: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val exercise = card.sessionExercise
    val setRecord = card.setRecord
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()

    // Background and exiting 3D-flipping layers render a featherlight snapshot with zero text fields,
    // focus observers, shadows, or scroll states so rapid consecutive throws stay locked at 60 FPS.
    if (!layerState.isTopCard || layerState.isExiting) {
        ExerciseSetCardSnapshot(
            card = card,
            weightUnit = weightUnit,
            modifier = modifier
        )
        return
    }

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
            if (current == null || kotlin.math.abs(current - setRecord.actualWeight) > 0.001) {
                weightText = Formatters.formatWeightNumber(setRecord.actualWeight)
            }
        }
    }
    LaunchedEffect(setRecord.actualReps, repsFocused) {
        if (!repsFocused) {
            if (repsText.toIntOrNull() != setRecord.actualReps) {
                repsText = setRecord.actualReps.toString()
            }
        }
    }

    val targetBorderColor = when {
        setRecord.isCompleted -> semantic.successTone
        card.supersetLabel != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val cardBorderColor by if (layerState.isTopCard && !reducedMotion) {
        animateColorAsState(
            targetValue = targetBorderColor,
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "set_card_border"
        )
    } else {
        remember(targetBorderColor) { mutableStateOf(targetBorderColor) }
    }

    val cardScrollState = rememberScrollState()

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = if (setRecord.isCompleted || card.supersetLabel != null) 1.5.dp else 1.dp,
            color = cardBorderColor
        ),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .testTag("workout_set_card_${setRecord.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(cardScrollState, enabled = cardScrollState.maxValue > 0)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                // Superset Context Banner (when grouped)
                card.supersetLabel?.let { ssLabel ->
                    Surface(
                        color = semantic.supersetSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, semantic.supersetBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ssLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                card.supersetNextExerciseName?.let { nextName ->
                                    Text(
                                        text = "Next without rest: $nextName",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Exercise Title & Set Number Header
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TagBadge(
                            text = if (card.isDropset) {
                                if (card.dropsetStageNumber == 1) {
                                    "Set 1 of ${card.totalDropsetStages} · Dropset"
                                } else {
                                    "Dropset stage ${card.dropsetStageNumber} of ${card.totalDropsetStages}"
                                }
                            } else {
                                "Set ${card.setNumberInExercise} of ${card.totalSetsInExercise}"
                            },
                            isAccent = true
                        )

                        if (setRecord.isCompleted) {
                            Surface(
                                color = semantic.successTone.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Set completed",
                                        tint = semantic.successTone,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Completed",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.successTone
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

                    // Connected Dropset Stage Progress Strip (keeps stages visually united)
                    if (card.isDropset && card.allExerciseSets.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            card.allExerciseSets.forEachIndexed { idx, st ->
                                val isCurrent = st.id == setRecord.id
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isCurrent -> MaterialTheme.colorScheme.primaryContainer
                                        st.isCompleted -> semantic.successTone.copy(alpha = 0.14f)
                                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    border = if (isCurrent) {
                                        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = if (idx == 0) "Set 1" else "Stage ${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isCurrent) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${Formatters.formatWeightNumber(st.plannedWeight)}×${st.plannedReps}",
                                            style = NumericTextStyles.metricSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Planned Target Box + Machine Settings + Previous Reference
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                style = NumericTextStyles.metricMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = if (prev.isDropset && prev.stageSummaries.isNotEmpty()) {
                                    "Last (${prev.sessionDate.formatShortDate()}): ${prev.stageSummaries.joinToString(" · ")}"
                                } else {
                                    "Last (${prev.sessionDate.formatShortDate()}): ${prev.setsCompleted} × ${prev.repsSummary} @ ${prev.weightSummary} $weightUnit"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Actual Performance Entry (Weight & Reps with quick +/- steppers + direct input)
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
                                        val r = repsText.toIntOrNull() ?: setRecord.actualReps
                                        onUpdateValues(w, r)
                                    }
                                }
                            },
                            label = { Text("Actual ($weightUnit)") },
                            textStyle = NumericTextStyles.metricLarge.copy(textAlign = TextAlign.Center),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    weightFocused = focusState.isFocused
                                    if (!focusState.isFocused && weightText.toDoubleOrNull() == null) {
                                        weightText = Formatters.formatWeightNumber(setRecord.actualWeight)
                                    }
                                }
                                .testTag("actual_weight_input_${setRecord.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StepAdjustButton(
                                label = "-2.5",
                                onClick = {
                                    val curr = weightText.toDoubleOrNull() ?: setRecord.actualWeight
                                    val next = (curr - 2.5).coerceAtLeast(0.0)
                                    weightText = Formatters.formatWeightNumber(next)
                                    onUpdateValues(next, repsText.toIntOrNull() ?: setRecord.actualReps)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            StepAdjustButton(
                                label = "+2.5",
                                onClick = {
                                    val curr = weightText.toDoubleOrNull() ?: setRecord.actualWeight
                                    val next = curr + 2.5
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
                                        val w = weightText.toDoubleOrNull() ?: setRecord.actualWeight
                                        onUpdateValues(w, r)
                                    }
                                }
                            },
                            label = { Text("Actual reps") },
                            textStyle = NumericTextStyles.metricLarge.copy(textAlign = TextAlign.Center),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    repsFocused = focusState.isFocused
                                    if (!focusState.isFocused && repsText.toIntOrNull() == null) {
                                        repsText = setRecord.actualReps.toString()
                                    }
                                }
                                .testTag("actual_reps_input_${setRecord.id}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StepAdjustButton(
                                label = "-1",
                                onClick = {
                                    val curr = repsText.toIntOrNull() ?: setRecord.actualReps
                                    val next = (curr - 1).coerceAtLeast(0)
                                    repsText = next.toString()
                                    onUpdateValues(weightText.toDoubleOrNull() ?: setRecord.actualWeight, next)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            StepAdjustButton(
                                label = "+1",
                                onClick = {
                                    val curr = repsText.toIntOrNull() ?: setRecord.actualReps
                                    val next = (curr + 1).coerceAtMost(200)
                                    repsText = next.toString()
                                    onUpdateValues(weightText.toDoubleOrNull() ?: setRecord.actualWeight, next)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Intentional Complete Set CTA (swiping/throwing this card ALSO completes it immediately)
                val btnContainer by animateColorAsState(
                    targetValue = if (setRecord.isCompleted) semantic.successTone else MaterialTheme.colorScheme.primary,
                    animationSpec = if (reducedMotion) spring(stiffness = Spring.StiffnessHigh)
                    else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "complete_btn_bg"
                )

                Button(
                    onClick = {
                        val w = weightText.toDoubleOrNull() ?: setRecord.actualWeight
                        val r = repsText.toIntOrNull() ?: setRecord.actualReps
                        onCompleteSet(w, r)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = btnContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 15.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .testTag("complete_set_button_${setRecord.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            setRecord.isCompleted -> "Completed (tap to undo)"
                            isFinalCard -> "Complete Set"
                            else -> "Complete Set & Continue"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!setRecord.isCompleted) {
                    Text(
                        text = "Throw card in any direction or tap to complete",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
        }
    }
}

@Composable
private fun ExerciseSetCardSnapshot(
    card: WorkoutCard.ExerciseSetCard,
    weightUnit: String,
    modifier: Modifier = Modifier
) {
    val exercise = card.sessionExercise
    val setRecord = card.setRecord
    val semantic = LocalCadenceSemanticColors.current
    val borderColor = when {
        setRecord.isCompleted -> semantic.successTone
        card.supersetLabel != null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = if (setRecord.isCompleted || card.supersetLabel != null) 1.5.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TagBadge(
                    text = if (card.isDropset) {
                        if (card.dropsetStageNumber == 1) "Set 1 of ${card.totalDropsetStages} · Dropset"
                        else "Dropset stage ${card.dropsetStageNumber} of ${card.totalDropsetStages}"
                    } else {
                        "Set ${card.setNumberInExercise} of ${card.totalSetsInExercise}"
                    },
                    isAccent = true
                )
                if (setRecord.isCompleted) {
                    Surface(
                        color = semantic.successTone.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = semantic.successTone,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Completed",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.successTone
                            )
                        }
                    }
                }
            }

            Text(
                text = exercise.exerciseName,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                        style = NumericTextStyles.metricMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SnapshotMetricBox(
                    label = "Actual ($weightUnit)",
                    value = Formatters.formatWeightNumber(setRecord.actualWeight),
                    modifier = Modifier.weight(1f)
                )
                SnapshotMetricBox(
                    label = "Actual reps",
                    value = setRecord.actualReps.toString(),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SnapshotMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = NumericTextStyles.metricLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun StepAdjustButton(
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
fun RestCardPage(
    card: WorkoutCard.RestCard,
    timerState: ActiveRestTimerState,
    remainingSeconds: Int,
    onStartTimer: () -> Unit,
    onPauseResume: () -> Unit,
    onAdd15: () -> Unit,
    onSubtract15: () -> Unit,
    onToggleMute: () -> Unit,
    onSkipRest: () -> Unit,
    modifier: Modifier = Modifier,
    layerState: DeckLayerVisualState = DeckLayerVisualState(isTopCard = true, layerOffsetFromTop = 0),
    enableScroll: Boolean = true,
    alarmIssueMessage: String? = null
) {
    val semantic = LocalCadenceSemanticColors.current
    if (!layerState.isTopCard || layerState.isExiting) {
        RestCardSnapshot(card = card, modifier = modifier)
        return
    }
    val reducedMotion = rememberReducedMotion()
    val isTimerRunningHere = timerState.isActive && !timerState.expiredUnacknowledged
    val isExpiredHere = timerState.isActive && timerState.expiredUnacknowledged
    val alarmStatus = timerState.resolvedStatus

    val displaySeconds = when {
        isExpiredHere -> 0
        isTimerRunningHere -> remainingSeconds
        else -> card.restItem.durationSeconds
    }
    val totalSeconds = if (isTimerRunningHere || isExpiredHere) {
        timerState.totalSeconds.coerceAtLeast(1)
    } else {
        card.restItem.durationSeconds.coerceAtLeast(1)
    }
    val rawProgress = (displaySeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (reducedMotion) spring(stiffness = Spring.StiffnessHigh)
        else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "rest_ring_progress"
    )

    val cardScrollState = rememberScrollState()

    Surface(
        color = semantic.restSurface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(1.5.dp, semantic.restBorder),
        modifier = modifier
            .then(if (enableScroll) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .widthIn(max = 620.dp)
            .testTag("workout_rest_card_${card.restItem.id}")
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (enableScroll) {
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(cardScrollState, enabled = cardScrollState.maxValue > 0)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
        ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = semantic.restAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    val restHeader = when {
                        isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_ACTIVE -> "REST COMPLETE · ALARM"
                        isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_MUTED -> "REST COMPLETE · MUTED"
                        isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_AUTO_STOPPED -> "REST COMPLETE"
                        isTimerRunningHere && timerState.isPaused -> "REST · PAUSED"
                        else -> "REST"
                    }
                    Text(
                        text = restHeader,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = semantic.restAccent
                    )
                }

                // Large Countdown Progress Ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(188.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 6.dp,
                        strokeCap = StrokeCap.Round,
                        color = semantic.restAccent,
                        trackColor = semantic.restBorder.copy(alpha = 0.45f)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = Formatters.formatDurationSeconds(displaySeconds),
                            style = NumericTextStyles.timerDisplay,
                            color = semantic.onRestSurface,
                            modifier = Modifier.testTag("rest_card_countdown")
                        )
                        Text(
                            text = when {
                                isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_ACTIVE -> "alarm ringing"
                                isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_MUTED -> "alarm muted"
                                isExpiredHere -> "complete"
                                isTimerRunningHere -> "remaining"
                                else -> "planned rest"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.onRestSurface.copy(alpha = 0.72f)
                        )
                    }
                }

                if (card.restItem.nextLabel.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, semantic.restBorder.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = "Up next: ${card.restItem.nextLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.onRestSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                if (isExpiredHere && !alarmIssueMessage.isNullOrBlank()) {
                    com.example.ui.components.AvenzoInlineBanner(
                        title = "Alarm playback limited",
                        message = alarmIssueMessage,
                        tone = com.example.ui.components.AvenzoMessageTone.WARNING,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rest_alarm_issue_banner")
                    )
                }

                // Timer Action Controls
                if (!isTimerRunningHere) {
                    Button(
                        onClick = onStartTimer,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.restAccent,
                            contentColor = MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 52.dp)
                            .testTag("rest_card_start_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start Rest Timer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSubtract15,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.restBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("15s", style = NumericTextStyles.metricSmall)
                        }

                        Button(
                            onClick = onPauseResume,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.restAccent,
                                contentColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .weight(1.4f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("rest_pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (timerState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (timerState.isPaused) "Resume" else "Pause", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = onAdd15,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.restBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("15s", style = NumericTextStyles.metricSmall)
                        }
                    }
                }

                // Skip & Mute Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTimerRunningHere || isExpiredHere) {
                        val isAlarmRinging = isExpiredHere && alarmStatus == com.example.domain.RestTimerStatus.ALARM_ACTIVE
                        OutlinedButton(
                            onClick = onToggleMute,
                            enabled = isTimerRunningHere || isAlarmRinging,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, semantic.restBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("rest_card_mute_button")
                        ) {
                            Icon(
                                imageVector = if (timerState.isMuted || alarmStatus == com.example.domain.RestTimerStatus.ALARM_AUTO_STOPPED) {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    isAlarmRinging -> "Mute Alarm"
                                    timerState.isMuted || alarmStatus == com.example.domain.RestTimerStatus.ALARM_MUTED -> "Muted"
                                    alarmStatus == com.example.domain.RestTimerStatus.ALARM_AUTO_STOPPED -> "Stopped"
                                    else -> "Alarm on"
                                }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSkipRest,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, semantic.restBorder),
                        modifier = Modifier
                            .weight(1.3f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("rest_skip_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Complete Rest", style = MaterialTheme.typography.labelLarge)
                    }
                }
        }
    }
}

@Composable
private fun RestCardSnapshot(
    card: WorkoutCard.RestCard,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCadenceSemanticColors.current
    Surface(
        color = semantic.restSurface,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 0.dp,
        border = BorderStroke(1.5.dp, semantic.restBorder),
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = semantic.restAccent,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "REST",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = semantic.restAccent
            )
            Text(
                text = Formatters.formatDurationSeconds(card.restItem.durationSeconds),
                style = NumericTextStyles.timerDisplay,
                color = semantic.onRestSurface
            )
            if (card.restItem.nextLabel.isNotBlank()) {
                Text(
                    text = "Up next: ${card.restItem.nextLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.onRestSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
