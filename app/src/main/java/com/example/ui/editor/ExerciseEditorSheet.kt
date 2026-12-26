package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.domain.DropsetStageItem
import com.example.domain.ExerciseSuggestion
import com.example.domain.Formatters
import com.example.domain.MAX_MACHINE_SETTINGS
import com.example.domain.MachineSetting
import com.example.domain.PreviousPerformance
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.domain.WeightProgressionEngine
import com.example.ui.components.TitleTextFieldTrailingActions
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

private enum class RestDurationInputUnit {
    SECONDS,
    MINUTES
}

private val AUTO_REST_PRESETS = listOf(30, 60, 90, 120)

@Composable
fun ExerciseEditorSheet(
    editingExercise: ProgramExerciseItem?,
    suggestions: List<ExerciseSuggestion>,
    previousPerformanceMap: Map<String, PreviousPerformance>,
    weightUnit: String,
    defaultRestSeconds: Int,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean
    ) -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val haptic = LocalHapticFeedback.current
    val semantic = LocalCadenceSemanticColors.current
    val visibleState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }

    var name by remember(editingExercise) { mutableStateOf(editingExercise?.exerciseName ?: "") }
    var muscleGroup by remember(editingExercise) { mutableStateOf(editingExercise?.muscleGroup) }
    var showSuggestions by remember(editingExercise) { mutableStateOf(editingExercise == null) }
    var selectedFilterGroup by remember { mutableStateOf("All") }

    var isDropset by remember(editingExercise) { mutableStateOf(editingExercise?.isDropset ?: false) }

    val editableSets = remember(editingExercise) {
        mutableStateListOf<EditableSetOrStage>().apply {
            val existingSets = editingExercise?.takeIf { !it.isDropset }?.resolvedSets().orEmpty()
            if (existingSets.isNotEmpty()) {
                existingSets.forEach {
                    add(
                        EditableSetOrStage(
                            id = it.id,
                            weightText = Formatters.formatWeightNumber(it.plannedWeight),
                            repsText = it.plannedReps.toString()
                        )
                    )
                }
            } else {
                add(EditableSetOrStage(0L, "40", "10"))
                add(EditableSetOrStage(0L, "40", "10"))
                add(EditableSetOrStage(0L, "40", "10"))
            }
        }
    }

    val stages = remember(editingExercise) {
        mutableStateListOf<EditableSetOrStage>().apply {
            val initial = editingExercise?.dropsetStages.orEmpty()
            if (initial.isNotEmpty()) {
                initial.forEach {
                    add(
                        EditableSetOrStage(
                            id = it.id,
                            weightText = Formatters.formatWeightNumber(it.plannedWeight),
                            repsText = it.plannedReps.toString()
                        )
                    )
                }
            } else {
                add(EditableSetOrStage(0L, "30", "10"))
                add(EditableSetOrStage(0L, "22.5", "10"))
                add(EditableSetOrStage(0L, "15", "12"))
            }
        }
    }

    val machineSettings = remember(editingExercise) {
        mutableStateListOf<EditableMachineSetting>().apply {
            editingExercise?.machineSettings?.forEach {
                add(EditableMachineSetting(it.label, it.value))
            }
        }
    }

    val initialAutoRestSec = remember(editingExercise, defaultRestSeconds) {
        (editingExercise?.autoRestDurationSeconds ?: defaultRestSeconds).coerceIn(5, 900)
    }
    var autoRestBetweenSets by remember(editingExercise) {
        mutableStateOf(editingExercise?.autoRestBetweenSets ?: false)
    }
    var autoRestDurationSeconds by remember(editingExercise) {
        mutableIntStateOf(initialAutoRestSec)
    }
    var isCustomRestSelected by remember(editingExercise) {
        mutableStateOf(initialAutoRestSec !in AUTO_REST_PRESETS)
    }
    var customRestUnit by remember(editingExercise) {
        mutableStateOf(
            if (initialAutoRestSec >= 60 && initialAutoRestSec % 60 == 0 && initialAutoRestSec !in AUTO_REST_PRESETS) {
                RestDurationInputUnit.MINUTES
            } else {
                RestDurationInputUnit.SECONDS
            }
        )
    }
    var customRestInput by remember(editingExercise) {
        mutableStateOf(
            if (initialAutoRestSec >= 60 && initialAutoRestSec % 60 == 0 && initialAutoRestSec !in AUTO_REST_PRESETS) {
                (initialAutoRestSec / 60).toString()
            } else {
                initialAutoRestSec.toString()
            }
        )
    }
    var autoRestModified by remember(editingExercise) { mutableStateOf(false) }
    var weightsManuallyEdited by remember(editingExercise) { mutableStateOf(editingExercise != null) }
    var selectedSourceSetIndex by remember(editingExercise, isDropset) { mutableIntStateOf(0) }
    var applyAllConfirmation by remember(editingExercise, isDropset) { mutableStateOf<String?>(null) }

    val matchedPrevious = remember(name, isDropset, previousPerformanceMap, editingExercise) {
        val norm = WeightProgressionEngine.normalizeKey(name)
        if (norm.isEmpty()) return@remember null
        val modePrefix = if (isDropset) "drop:" else "std:"
        val explicitKey = editingExercise?.exerciseKey?.trim().orEmpty()
        if (explicitKey.isNotEmpty()) {
            previousPerformanceMap["$modePrefix$explicitKey"]?.let { return@remember it }
        }
        previousPerformanceMap["$modePrefix$norm"]
            ?: previousPerformanceMap[norm]?.takeIf { it.isDropset == isDropset }
    }

    fun applySuggestedWeightsIfUntouched(targetPrevious: PreviousPerformance?, targetDropset: Boolean) {
        if (editingExercise != null || weightsManuallyEdited) return
        val perf = targetPrevious ?: return
        if (perf.isDropset != targetDropset) return
        val suggested = perf.suggestedWeights
        if (suggested.isEmpty()) return
        val targetList = if (targetDropset) stages else editableSets
        val expanded = WeightProgressionEngine.computeSuggestedWeights(
            completedWeights = perf.actualWeights.ifEmpty { suggested },
            isDropset = targetDropset,
            targetSetCount = targetList.size
        )
        expanded.forEachIndexed { idx, w ->
            if (idx < targetList.size) {
                targetList[idx] = targetList[idx].copy(weightText = Formatters.formatWeightNumber(w))
            }
        }
    }

    androidx.compose.runtime.LaunchedEffect(matchedPrevious, isDropset) {
        applySuggestedWeightsIfUntouched(matchedPrevious, isDropset)
    }

    val muscleGroups = remember(suggestions) {
        listOf("All", "Chest", "Back", "Shoulders", "Arms", "Legs", "Core")
    }

    val filteredSuggestions = remember(name, selectedFilterGroup, suggestions) {
        val query = name.trim().lowercase()
        suggestions.filter { s ->
            val matchesGroup = selectedFilterGroup == "All" || s.muscleGroup.equals(selectedFilterGroup, ignoreCase = true)
            val matchesQuery = query.isEmpty() || s.name.lowercase().contains(query) || s.muscleGroup.lowercase().contains(query)
            matchesGroup && matchesQuery
        }.take(24)
    }

    val exactMatchExists = remember(name, suggestions) {
        val trimmed = name.trim()
        trimmed.isNotEmpty() && suggestions.any { it.name.equals(trimmed, ignoreCase = true) }
    }

    val formScrollState = rememberScrollState()
    val scrimInteraction = remember { MutableInteractionSource() }

    // Consume system back & predictive back gestures while open (closes only via X or Save)
    BackHandler(enabled = true) { /* Do not close on Back; keep edits intact */ }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
            .semantics { isTraversalGroup = true },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Sibling backdrop blocks background taps/scrolls without wrapping the sheet's scroll gestures
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = { /* Intentionally ignored: outside tap must not dismiss */ }
                )
        )

        // Bound available height inside the Activity window after top/horizontal system bar & cutout insets
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    cadenceSystemBarAndCutoutInsets().only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    )
                )
                .padding(top = 12.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            val availableSheetHeight = maxHeight

            AnimatedVisibility(
                visibleState = visibleState,
                enter = if (reducedMotion) {
                    fadeIn(tween(120))
                } else {
                    fadeIn(tween(180)) + slideInVertically(
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        initialOffsetY = { it / 2 }
                    )
                }
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .heightIn(max = availableSheetHeight)
                        .testTag("exercise_editor_sheet"),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingExercise == null) "Add exercise" else "Edit exercise",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("exercise_editor_close_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close editor")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(formScrollState)
                                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp)
                                .testTag("exercise_editor_scroll_container"),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {

                        OutlinedTextField(
                            value = name,
                            onValueChange = {
                                name = it
                                showSuggestions = true
                            },
                            label = { Text("Exercise name") },
                            placeholder = { Text("Search library or type custom exercise") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done
                            ),
                            trailingIcon = {
                                TitleTextFieldTrailingActions(
                                    text = name,
                                    onApplyTitleCase = { name = Formatters.formatTitleCase(name) },
                                    onClear = {
                                        name = ""
                                        showSuggestions = true
                                    }
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exercise_name_input")
                        )

            AnimatedVisibility(visible = showSuggestions) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        muscleGroups.forEach { group ->
                            val isSelected = selectedFilterGroup == group
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    )
                                    .clickable { selectedFilterGroup = group }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = group,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (name.trim().isNotEmpty() && !exactMatchExists) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    muscleGroup = selectedFilterGroup.takeIf { it != "All" } ?: "Custom"
                                    showSuggestions = false
                                }
                                .testTag("use_custom_exercise_option"),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Use custom: \"${name.trim()}\"",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            if (filteredSuggestions.isEmpty()) {
                                Text(
                                    text = "No matching suggestions. Your custom name above will be saved.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp)
                                )
                            } else {
                                filteredSuggestions.take(6).forEachIndexed { idx, suggestion ->
                                    if (idx > 0) {
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                name = suggestion.name
                                                muscleGroup = suggestion.muscleGroup
                                                showSuggestions = false
                                                val norm = WeightProgressionEngine.normalizeKey(suggestion.name)
                                                val modePrefix = if (isDropset) "drop:" else "std:"
                                                val prev = previousPerformanceMap["$modePrefix$norm"]
                                                    ?: previousPerformanceMap[norm]?.takeIf { it.isDropset == isDropset }
                                                applySuggestedWeightsIfUntouched(prev, isDropset)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = suggestion.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = suggestion.muscleGroup,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (matchedPrevious != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("previous_performance_reference")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Last session reference",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = matchedPrevious.sessionDate.formatShortDate(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        if (matchedPrevious.isDropset && matchedPrevious.stageSummaries.isNotEmpty()) {
                            Text(
                                text = matchedPrevious.stageSummaries.joinToString("  ·  ") + " ($weightUnit)",
                                style = NumericTextStyles.metricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "${matchedPrevious.setsCompleted} sets · ${matchedPrevious.repsSummary} reps · ${matchedPrevious.weightSummary} $weightUnit",
                                style = NumericTextStyles.metricSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val suggestedText = WeightProgressionEngine.formatSuggestedSummary(
                                matchedPrevious.suggestedWeights,
                                weightUnit
                            )
                            if (suggestedText.isNotBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Suggested next: $suggestedText",
                                    style = NumericTextStyles.metricSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("previous_performance_suggested")
                                )
                            }
                        }
                    }
                }
            }

            // Exercise Structure Selector: Standard Sets vs Dropset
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
                    listOf(false to "Standard sets", true to "Dropset").forEach { (dropsetMode, label) ->
                        val selected = isDropset == dropsetMode
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { isDropset = dropsetMode }
                                .testTag("structure_${if (dropsetMode) "dropset" else "standard"}"),
                            color = if (selected) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(9.dp),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null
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

            // Individually Editable Sets OR Dropset Stages (Rest is NEVER embedded inside exercises)
            val activeList = if (isDropset) stages else editableSets
            val safeSourceIdx = selectedSourceSetIndex.coerceIn(0, (activeList.size - 1).coerceAtLeast(0))
            val sourceRow = activeList.getOrNull(safeSourceIdx)
            val sourceLabel = when {
                isDropset && safeSourceIdx == 0 -> "Set 1"
                isDropset -> "Drop ${safeSourceIdx + 1}"
                else -> "Set ${safeSourceIdx + 1}"
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (isDropset) "Dropset stages" else "Planned sets",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isDropset) {
                                    "Consecutive weight drops without rest"
                                } else {
                                    "Each set can have its own weight and reps"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        OutlinedButton(
                            onClick = {
                                if (activeList.size < 20) {
                                    val last = activeList.lastOrNull()
                                    val lastWeight = last?.weightText?.toDoubleOrNull() ?: 20.0
                                    val nextWeight = if (isDropset) {
                                        (lastWeight - 5.0).coerceAtLeast(2.5)
                                    } else {
                                        lastWeight
                                    }
                                    activeList.add(
                                        EditableSetOrStage(
                                            id = 0L,
                                            weightText = Formatters.formatWeightNumber(nextWeight),
                                            repsText = last?.repsText ?: "10"
                                        )
                                    )
                                    applyAllConfirmation = null
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag(if (isDropset) "add_dropset_stage_button" else "add_set_sheet_button")
                        ) {
                            Text(
                                text = if (isDropset) "+ Add Stage" else "+ Add Set",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }

                    activeList.forEachIndexed { idx, row ->
                        val isSource = activeList.size >= 2 && idx == safeSourceIdx
                        val rowLabel = when {
                            isDropset && idx == 0 -> "Set 1"
                            isDropset -> "Drop ${idx + 1}"
                            else -> "Set ${idx + 1}"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (isSource) MaterialTheme.colorScheme.primaryContainer
                                else Color.Transparent,
                                shape = RoundedCornerShape(8.dp),
                                border = if (isSource) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .width(62.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedSourceSetIndex = idx
                                        applyAllConfirmation = null
                                    }
                                    .testTag("set_source_badge_$idx")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = rowLabel,
                                        style = NumericTextStyles.metricSmall,
                                        color = if (isSource) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (isSource) {
                                        Text(
                                            text = "Source",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = row.repsText,
                                onValueChange = { input ->
                                    if (input.length <= 3 && input.all { it.isDigit() }) {
                                        selectedSourceSetIndex = idx
                                        applyAllConfirmation = null
                                        activeList[idx] = row.copy(repsText = input)
                                    }
                                },
                                label = { Text("Reps") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) selectedSourceSetIndex = idx }
                                    .testTag("set_reps_input_$idx")
                            )
                            OutlinedTextField(
                                value = row.weightText,
                                onValueChange = { input ->
                                    if (input.length <= 6 && input.all { it.isDigit() || it == '.' }) {
                                        weightsManuallyEdited = true
                                        selectedSourceSetIndex = idx
                                        applyAllConfirmation = null
                                        activeList[idx] = row.copy(weightText = input)
                                    }
                                },
                                label = { Text(weightUnit) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { if (it.isFocused) selectedSourceSetIndex = idx }
                                    .testTag("set_weight_input_$idx")
                            )
                            if (activeList.size > 1) {
                                IconButton(
                                    onClick = {
                                        activeList.removeAt(idx)
                                        selectedSourceSetIndex = when {
                                            selectedSourceSetIndex >= activeList.size -> (activeList.size - 1).coerceAtLeast(0)
                                            idx < selectedSourceSetIndex -> (selectedSourceSetIndex - 1).coerceAtLeast(0)
                                            else -> selectedSourceSetIndex
                                        }
                                        applyAllConfirmation = null
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove ${if (isDropset) "stage" else "set"} ${idx + 1}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (activeList.size >= 2 && sourceRow != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val src = activeList.getOrNull(safeSourceIdx) ?: return@OutlinedButton
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    weightsManuallyEdited = true
                                    for (i in activeList.indices) {
                                        if (i != safeSourceIdx) {
                                            activeList[i] = activeList[i].copy(
                                                weightText = src.weightText,
                                                repsText = src.repsText
                                            )
                                        }
                                    }
                                    val wDisplay = src.weightText.ifBlank { "0" }
                                    val rDisplay = src.repsText.ifBlank { "0" }
                                    val targetWord = if (isDropset) "stages" else "sets"
                                    applyAllConfirmation = "Applied $sourceLabel ($wDisplay $weightUnit × $rDisplay) to ${activeList.size} $targetWord"
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("apply_to_all_sets_button")
                            ) {
                                Text(
                                    text = if (isDropset) "Apply to All Stages" else "Apply to All Sets",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = applyAllConfirmation
                                    ?: "Using $sourceLabel (${sourceRow.weightText.ifBlank { "0" }} $weightUnit × ${sourceRow.repsText.ifBlank { "0" }} reps) · copies planned weight & reps",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (applyAllConfirmation != null) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .testTag("apply_to_all_sets_summary")
                            )
                        }
                    }
                }
            }

            // Optional Automatic Rest Between Sets
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (!isDropset && autoRestBetweenSets) {
                        semantic.restBorder
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("exercise_auto_rest_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (!isDropset && autoRestBetweenSets) semantic.restSurface
                                        else MaterialTheme.colorScheme.surfaceContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = if (!isDropset && autoRestBetweenSets) semantic.restAccent
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Rest between sets",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        isDropset -> "Dropset stages run back-to-back without rest"
                                        editingExercise?.supersetGroupId != null && autoRestBetweenSets ->
                                            "Runs ${Formatters.formatDurationVerbose(autoRestDurationSeconds)} after each superset round"
                                        autoRestBetweenSets ->
                                            "${Formatters.formatDurationVerbose(autoRestDurationSeconds)} auto rest after each set"
                                        else -> "Off · Enable to insert Rest items automatically"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!isDropset && autoRestBetweenSets) semantic.restAccent
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = !isDropset && autoRestBetweenSets,
                            enabled = !isDropset,
                            onCheckedChange = { enabled ->
                                autoRestBetweenSets = enabled
                                autoRestModified = true
                            },
                            modifier = Modifier.testTag("exercise_auto_rest_switch")
                        )
                    }

                    AnimatedVisibility(
                        visible = !isDropset && autoRestBetweenSets,
                        enter = if (reducedMotion) fadeIn(tween(100)) else fadeIn(tween(140)) + expandVertically(),
                        exit = if (reducedMotion) fadeOut(tween(80)) else fadeOut(tween(110)) + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AUTO_REST_PRESETS.forEach { presetSec ->
                                    val selected = !isCustomRestSelected && autoRestDurationSeconds == presetSec
                                    Surface(
                                        modifier = Modifier
                                            .defaultMinSize(minWidth = 58.dp, minHeight = 44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                isCustomRestSelected = false
                                                autoRestDurationSeconds = presetSec
                                                customRestUnit = RestDurationInputUnit.SECONDS
                                                customRestInput = presetSec.toString()
                                                autoRestModified = true
                                            }
                                            .testTag("auto_rest_preset_$presetSec"),
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outlineVariant
                                        )
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "${presetSec}s",
                                                style = NumericTextStyles.metricSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 76.dp, minHeight = 44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            isCustomRestSelected = true
                                            customRestInput = if (customRestUnit == RestDurationInputUnit.MINUTES) {
                                                val mins = autoRestDurationSeconds / 60.0
                                                if (autoRestDurationSeconds % 60 == 0) (autoRestDurationSeconds / 60).toString()
                                                else Formatters.formatWeightNumber(mins)
                                            } else {
                                                autoRestDurationSeconds.toString()
                                            }
                                            autoRestModified = true
                                        }
                                        .testTag("auto_rest_preset_custom"),
                                    color = if (isCustomRestSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCustomRestSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Custom",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isCustomRestSelected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (isCustomRestSelected) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(3.dp),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            listOf(
                                                RestDurationInputUnit.SECONDS to "Seconds",
                                                RestDurationInputUnit.MINUTES to "Minutes"
                                            ).forEach { (unitOption, unitLabel) ->
                                                val unitSelected = customRestUnit == unitOption
                                                Surface(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .defaultMinSize(minHeight = 40.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable {
                                                            if (customRestUnit != unitOption) {
                                                                customRestUnit = unitOption
                                                                customRestInput = when (unitOption) {
                                                                    RestDurationInputUnit.SECONDS ->
                                                                        autoRestDurationSeconds.toString()
                                                                    RestDurationInputUnit.MINUTES ->
                                                                        if (autoRestDurationSeconds % 60 == 0) {
                                                                            (autoRestDurationSeconds / 60).toString()
                                                                        } else {
                                                                            String.format(
                                                                                java.util.Locale.US,
                                                                                "%.1f",
                                                                                autoRestDurationSeconds / 60.0
                                                                            )
                                                                        }
                                                                }
                                                            }
                                                        }
                                                        .testTag("auto_rest_unit_${unitOption.name.lowercase()}"),
                                                    color = if (unitSelected) MaterialTheme.colorScheme.surface
                                                    else MaterialTheme.colorScheme.surfaceContainer,
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = if (unitSelected) {
                                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                                                    } else null
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = unitLabel,
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = if (unitSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                            color = if (unitSelected) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val stepSeconds = if (customRestUnit == RestDurationInputUnit.MINUTES) 30 else 5
                                        OutlinedButton(
                                            onClick = {
                                                val next = (autoRestDurationSeconds - stepSeconds).coerceIn(5, 900)
                                                autoRestDurationSeconds = next
                                                customRestInput = if (customRestUnit == RestDurationInputUnit.MINUTES) {
                                                    if (next % 60 == 0) (next / 60).toString()
                                                    else String.format(java.util.Locale.US, "%.1f", next / 60.0)
                                                } else {
                                                    next.toString()
                                                }
                                                autoRestModified = true
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Remove, contentDescription = "Decrease rest", modifier = Modifier.size(16.dp))
                                        }

                                        OutlinedTextField(
                                            value = customRestInput,
                                            onValueChange = { raw ->
                                                val allowDot = customRestUnit == RestDurationInputUnit.MINUTES
                                                if (raw.length <= 5 && raw.all { it.isDigit() || (allowDot && it == '.') }) {
                                                    customRestInput = raw
                                                    val parsedSeconds = when (customRestUnit) {
                                                        RestDurationInputUnit.SECONDS -> raw.toIntOrNull()
                                                        RestDurationInputUnit.MINUTES -> raw.toDoubleOrNull()?.let { (it * 60.0).roundToInt() }
                                                    }
                                                    if (parsedSeconds != null && parsedSeconds > 0) {
                                                        autoRestDurationSeconds = parsedSeconds.coerceIn(5, 900)
                                                        autoRestModified = true
                                                    }
                                                }
                                            },
                                            label = {
                                                Text(
                                                    if (customRestUnit == RestDurationInputUnit.MINUTES) "Minutes (max 15)" else "Seconds (5–900)"
                                                )
                                            },
                                            suffix = {
                                                Text(
                                                    if (customRestUnit == RestDurationInputUnit.MINUTES) "min" else "sec",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            },
                                            singleLine = true,
                                            textStyle = NumericTextStyles.metricMedium.copy(textAlign = TextAlign.Center),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = if (customRestUnit == RestDurationInputUnit.MINUTES) {
                                                    KeyboardType.Decimal
                                                } else {
                                                    KeyboardType.Number
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("auto_rest_custom_input")
                                        )

                                        OutlinedButton(
                                            onClick = {
                                                val next = (autoRestDurationSeconds + stepSeconds).coerceIn(5, 900)
                                                autoRestDurationSeconds = next
                                                customRestInput = if (customRestUnit == RestDurationInputUnit.MINUTES) {
                                                    if (next % 60 == 0) (next / 60).toString()
                                                    else String.format(java.util.Locale.US, "%.1f", next / 60.0)
                                                } else {
                                                    next.toString()
                                                }
                                                autoRestModified = true
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = "Increase rest", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }

                            val setCount = editableSets.size
                            val helperMessage = when {
                                editingExercise?.supersetGroupId != null ->
                                    "Applied after each complete superset round — never between paired exercises or after the final round."
                                setCount >= 2 ->
                                    "Inserts ${setCount - 1} separate ${Formatters.formatDurationVerbose(autoRestDurationSeconds)} Rest item${if (setCount - 1 > 1) "s" else ""} between sets (none after Set $setCount)."
                                else ->
                                    "Saved on this exercise. Automatic rest items appear between sets whenever 2 or more sets are planned."
                            }
                            Text(
                                text = helperMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Optional Machine Adjustment Settings (up to 3)
            if (machineSettings.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Machine settings (${machineSettings.size}/$MAX_MACHINE_SETTINGS)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (machineSettings.size < MAX_MACHINE_SETTINGS) {
                                TextButton(onClick = { machineSettings.add(EditableMachineSetting("", "")) }) {
                                    Text("Add")
                                }
                            }
                        }
                        machineSettings.forEachIndexed { idx, setting ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = setting.label,
                                    onValueChange = { machineSettings[idx] = setting.copy(label = it) },
                                    label = { Text("Setting") },
                                    placeholder = { Text("Seat height") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f)
                                )
                                OutlinedTextField(
                                    value = setting.value,
                                    onValueChange = { machineSettings[idx] = setting.copy(value = it) },
                                    label = { Text("Value") },
                                    placeholder = { Text("4") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.8f)
                                )
                                IconButton(
                                    onClick = { machineSettings.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove machine setting",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { machineSettings.add(EditableMachineSetting("Seat height", "")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("add_machine_setting_button")
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add machine or seat settings (optional)")
                }
            }
                        }

                        // Pinned Bottom Save Bar — stays above 3-button nav, gesture bar, cutout, and IME
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("exercise_editor_footer")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                val canSave = name.trim().isNotEmpty()
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(
                                            WindowInsets.navigationBars
                                                .union(WindowInsets.tappableElement)
                                                .union(WindowInsets.displayCutout)
                                                .union(WindowInsets.ime)
                                                .only(WindowInsetsSides.Bottom)
                                        )
                                        .padding(horizontal = 20.dp, vertical = 12.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val cleanName = name.trim()
                                            if (cleanName.isEmpty()) return@Button
                                            val finalSets = editableSets.mapIndexed { i, row ->
                                                ProgramSetItem(
                                                    id = row.id,
                                                    setIndex = i,
                                                    plannedWeight = row.weightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                                    plannedReps = row.repsText.toIntOrNull()?.coerceIn(1, 200) ?: 10
                                                )
                                            }
                                            val finalStages = if (isDropset) {
                                                stages.mapIndexed { i, st ->
                                                    DropsetStageItem(
                                                        id = st.id,
                                                        stageIndex = i,
                                                        plannedWeight = st.weightText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                                        plannedReps = st.repsText.toIntOrNull()?.coerceIn(1, 200) ?: 8
                                                    )
                                                }
                                            } else emptyList()

                                            val finalMachine = machineSettings
                                                .filter { it.label.isNotBlank() || it.value.isNotBlank() }
                                                .take(MAX_MACHINE_SETTINGS)
                                                .map { MachineSetting(it.label.trim().ifEmpty { "Setting" }, it.value.trim()) }

                                            onSave(
                                                cleanName,
                                                muscleGroup,
                                                isDropset,
                                                finalSets,
                                                finalMachine,
                                                finalStages,
                                                !isDropset && autoRestBetweenSets,
                                                autoRestDurationSeconds.coerceIn(5, 900),
                                                autoRestModified
                                            )
                                        },
                                        enabled = canSave,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        contentPadding = PaddingValues(vertical = 14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 52.dp)
                                            .testTag("save_exercise_button")
                                    ) {
                                        Text(
                                            text = if (editingExercise == null) "Add to program" else "Save changes",
                                            style = MaterialTheme.typography.labelLarge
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

private data class EditableSetOrStage(
    val id: Long = 0L,
    val weightText: String,
    val repsText: String
)

private data class EditableMachineSetting(
    val label: String,
    val value: String
)
