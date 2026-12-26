package com.example.ui.workout

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DropsetStageItem
import com.example.domain.ExerciseSuggestion
import com.example.domain.Formatters
import com.example.domain.MachineSetting
import com.example.domain.PreviousPerformance
import com.example.domain.ProgramBuilderDraft
import com.example.domain.ProgramBuilderEngine
import com.example.domain.ProgramBuilderSequenceEntry
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramSetItem
import com.example.ui.calendar.TagBadge
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.editor.ExerciseEditorSheet
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BuildProgramReviewScreen(
    draft: ProgramBuilderDraft,
    suggestions: List<ExerciseSuggestion>,
    previousPerformanceMap: Map<String, PreviousPerformance>,
    weightUnit: String,
    defaultRestSeconds: Int,
    elapsedSeconds: Int,
    isFinalizing: Boolean,
    onBackToTraining: () -> Unit,
    onRenameProgram: (String) -> Unit,
    onToggleUseActualAsPlan: (Boolean) -> Unit,
    onAddExercise: (
        name: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int
    ) -> Unit,
    onUpdateExercise: (
        entryId: String,
        name: String,
        muscleGroup: String?,
        isDropset: Boolean,
        sets: List<ProgramSetItem>,
        machineSettings: List<MachineSetting>,
        dropsetStages: List<DropsetStageItem>,
        autoRestBetweenSets: Boolean,
        autoRestDurationSeconds: Int,
        autoRestModified: Boolean
    ) -> Unit,
    onRemoveExercise: (String) -> Unit,
    onMoveExercise: (String, Int) -> Unit,
    onGroupSuperset: (Set<String>) -> Unit,
    onUngroupSuperset: (String) -> Unit,
    onAddBetweenSetRest: (entryId: String, setIndex: Int, durationSeconds: Int) -> Unit,
    onUpdateBetweenSetRest: (entryId: String, setIndex: Int, restIndex: Int, durationSeconds: Int) -> Unit,
    onRemoveBetweenSetRest: (entryId: String, setIndex: Int, restIndex: Int) -> Unit,
    onAddStandaloneRest: (afterEntryId: String?, durationSeconds: Int) -> Unit,
    onUpdateStandaloneRestDuration: (entryId: String, durationSeconds: Int) -> Unit,
    onMoveStandaloneRest: (entryId: String, delta: Int) -> Unit,
    onRemoveStandaloneRest: (entryId: String) -> Unit,
    onConfirmAndFinish: () -> Unit,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {}
) {
    val semantic = LocalCadenceSemanticColors.current
    var editableName by remember(draft.sessionId) { mutableStateOf(draft.programName) }
    var supersetSelectionMode by remember { mutableStateOf(false) }
    var selectedForSuperset by remember { mutableStateOf(emptySet<String>()) }

    var showExerciseSheet by remember { mutableStateOf(false) }
    var editingExerciseEntry by remember { mutableStateOf<ProgramBuilderSequenceEntry.ExerciseEntry?>(null) }

    var showAddStandaloneRestDialog by remember { mutableStateOf(false) }
    var betweenRestEditTarget by remember { mutableStateOf<BetweenSetRestDialogTarget?>(null) }

    BackHandler(enabled = !isFinalizing) {
        onBackToTraining()
    }

    val exerciseLetters = remember(draft.entries) {
        val map = mutableMapOf<String, String>()
        var exCount = 0
        draft.entries.forEach { e ->
            if (e is ProgramBuilderSequenceEntry.ExerciseEntry) {
                map[e.entryId] = ('A' + (exCount % 26)).toString()
                exCount++
            }
        }
        map
    }

    Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("build_program_review_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        topBar = {
            TopAppBar(
                windowInsets = cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBackToTraining,
                        enabled = !isFinalizing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("review_back_to_training_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to workout"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Review Your Program",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${draft.gatheredExerciseCount} ex · ${draft.totalGatheredSets} sets · ${draft.totalRestCount} rests · ${Formatters.formatDurationSeconds(elapsedSeconds)}",
                            style = NumericTextStyles.metricSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    if (draft.exerciseEntries.size >= 2) {
                        TextButton(
                            onClick = {
                                supersetSelectionMode = !supersetSelectionMode
                                selectedForSuperset = emptySet()
                            },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("review_superset_mode_button")
                        ) {
                            Text(if (supersetSelectionMode) "Cancel" else "Superset")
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
                        .windowInsetsPadding(
                            cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (supersetSelectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    supersetSelectionMode = false
                                    selectedForSuperset = emptySet()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 52.dp)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    onGroupSuperset(selectedForSuperset)
                                    supersetSelectionMode = false
                                    selectedForSuperset = emptySet()
                                },
                                enabled = selectedForSuperset.size >= 2,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .defaultMinSize(minHeight = 52.dp)
                                    .testTag("review_combine_superset_button")
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Group Superset (${selectedForSuperset.size})")
                            }
                        }
                    } else {
                        Button(
                            onClick = onConfirmAndFinish,
                            enabled = draft.canSave && !isFinalizing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .defaultMinSize(minHeight = 54.dp)
                                .testTag("review_confirm_finish_button")
                        ) {
                            if (isFinalizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Saving Program…")
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Save Workout & Program",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!errorMessage.isNullOrBlank()) {
                item(key = "review_error_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onConfirmAndFinish,
                                    enabled = !isFinalizing && draft.canSave,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("review_retry_save_button")
                                ) {
                                    Text("Retry")
                                }
                                TextButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
                                }
                            }
                        }
                    }
                }
            }
            item(key = "review_name_and_targets") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editableName,
                        onValueChange = { input ->
                            if (input.length <= 60) {
                                editableName = input
                                onRenameProgram(input)
                            }
                        },
                        label = { Text("Program name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        colors = cadenceOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_program_name_input")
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
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Use actual performance as plan",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (draft.useActualAsPlan) {
                                        "Saving your lifted weights & reps as future targets."
                                    } else {
                                        "Keeping original planned weights & reps distinct from actuals."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Switch(
                                checked = draft.useActualAsPlan,
                                onCheckedChange = onToggleUseActualAsPlan,
                                modifier = Modifier.testTag("review_use_actual_toggle")
                            )
                        }
                    }

                    // Review Sequence Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                editingExerciseEntry = null
                                showExerciseSheet = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("review_add_exercise_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Exercise")
                        }
                        OutlinedButton(
                            onClick = { showAddStandaloneRestDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = semantic.restSurface,
                                contentColor = semantic.restAccent
                            ),
                            border = BorderStroke(1.dp, semantic.restBorder),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("review_add_rest_button")
                        ) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Rest")
                        }
                    }
                }
            }

            if (draft.entries.isEmpty()) {
                item(key = "review_empty_notice") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Add at least one exercise to save this program.",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Tap Add Exercise above or go back to continue your workout.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(draft.entries, key = { _, e -> e.entryId }) { idx, entry ->
                    when (entry) {
                        is ProgramBuilderSequenceEntry.ExerciseEntry -> {
                            val letter = exerciseLetters[entry.entryId] ?: ""
                            ReviewExerciseCard(
                                entry = entry,
                                letterLabel = letter,
                                weightUnit = weightUnit,
                                useActualAsPlan = draft.useActualAsPlan,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < draft.entries.lastIndex,
                                selectionMode = supersetSelectionMode,
                                isSelectedForSuperset = entry.entryId in selectedForSuperset,
                                onToggleSupersetSelection = {
                                    selectedForSuperset = if (entry.entryId in selectedForSuperset) {
                                        selectedForSuperset - entry.entryId
                                    } else {
                                        selectedForSuperset + entry.entryId
                                    }
                                },
                                onMoveUp = { onMoveExercise(entry.entryId, -1) },
                                onMoveDown = { onMoveExercise(entry.entryId, +1) },
                                onEditExercise = {
                                    editingExerciseEntry = entry
                                    showExerciseSheet = true
                                },
                                onRemoveExercise = { onRemoveExercise(entry.entryId) },
                                onUngroupSuperset = {
                                    entry.supersetGroupId?.let(onUngroupSuperset)
                                },
                                onAddBetweenSetRest = { setIdx ->
                                    betweenRestEditTarget = BetweenSetRestDialogTarget(
                                        entryId = entry.entryId,
                                        exerciseName = entry.exerciseName,
                                        setIndex = setIdx,
                                        restIndex = null,
                                        initialDurationSeconds = defaultRestSeconds
                                    )
                                },
                                onEditBetweenSetRest = { setIdx, restIdx, currentDur ->
                                    betweenRestEditTarget = BetweenSetRestDialogTarget(
                                        entryId = entry.entryId,
                                        exerciseName = entry.exerciseName,
                                        setIndex = setIdx,
                                        restIndex = restIdx,
                                        initialDurationSeconds = currentDur
                                    )
                                },
                                onRemoveBetweenSetRest = { setIdx, restIdx ->
                                    onRemoveBetweenSetRest(entry.entryId, setIdx, restIdx)
                                }
                            )
                        }

                        is ProgramBuilderSequenceEntry.StandaloneRestEntry -> {
                            ReviewStandaloneRestCard(
                                entry = entry,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < draft.entries.lastIndex,
                                onAdjustDuration = { newDur ->
                                    onUpdateStandaloneRestDuration(entry.entryId, newDur)
                                },
                                onMoveUp = { onMoveStandaloneRest(entry.entryId, -1) },
                                onMoveDown = { onMoveStandaloneRest(entry.entryId, +1) },
                                onRemove = { onRemoveStandaloneRest(entry.entryId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExerciseSheet) {
        val currentEntry = editingExerciseEntry
        ExerciseEditorSheet(
            editingExercise = currentEntry?.toEditableProgramExercise(draft.useActualAsPlan),
            suggestions = suggestions,
            previousPerformanceMap = previousPerformanceMap,
            weightUnit = weightUnit,
            defaultRestSeconds = defaultRestSeconds,
            onDismiss = {
                showExerciseSheet = false
                editingExerciseEntry = null
            },
            onSave = { name, muscleGroup, isDropset, sets, machineSettings, dropsetStages, autoRestBetween, autoRestDur, autoRestModified ->
                showExerciseSheet = false
                val target = editingExerciseEntry
                editingExerciseEntry = null
                if (target == null) {
                    onAddExercise(
                        name,
                        muscleGroup,
                        isDropset,
                        sets,
                        machineSettings,
                        dropsetStages,
                        autoRestBetween,
                        autoRestDur
                    )
                } else {
                    onUpdateExercise(
                        target.entryId,
                        name,
                        muscleGroup,
                        isDropset,
                        sets,
                        machineSettings,
                        dropsetStages,
                        autoRestBetween,
                        autoRestDur,
                        autoRestModified
                    )
                }
            }
        )
    }
    }

    if (showAddStandaloneRestDialog) {
        ReviewAddStandaloneRestDialog(
            draft = draft,
            defaultRestSeconds = defaultRestSeconds,
            onDismiss = { showAddStandaloneRestDialog = false },
            onConfirm = { afterEntryId, durationSeconds ->
                showAddStandaloneRestDialog = false
                onAddStandaloneRest(afterEntryId, durationSeconds)
            }
        )
    }

    betweenRestEditTarget?.let { target ->
        ReviewBetweenSetRestDialog(
            target = target,
            onDismiss = { betweenRestEditTarget = null },
            onConfirm = { durationSec ->
                betweenRestEditTarget = null
                if (target.restIndex == null) {
                    onAddBetweenSetRest(target.entryId, target.setIndex, durationSec)
                } else {
                    onUpdateBetweenSetRest(target.entryId, target.setIndex, target.restIndex, durationSec)
                }
            },
            onDelete = target.restIndex?.let { rIdx ->
                {
                    betweenRestEditTarget = null
                    onRemoveBetweenSetRest(target.entryId, target.setIndex, rIdx)
                }
            }
        )
    }
}

private data class BetweenSetRestDialogTarget(
    val entryId: String,
    val exerciseName: String,
    val setIndex: Int,
    val restIndex: Int?,
    val initialDurationSeconds: Int
)

private fun ProgramBuilderSequenceEntry.ExerciseEntry.toEditableProgramExercise(
    useActualAsPlan: Boolean
): ProgramExerciseItem {
    val orderedSets = sets.sortedBy { it.setIndex }
    val firstTargetWeight = orderedSets.firstOrNull()?.targetWeight(useActualAsPlan) ?: 20.0
    val firstTargetReps = orderedSets.firstOrNull()?.targetReps(useActualAsPlan) ?: 10
    val hasBetweenRests = orderedSets.dropLast(1).any { it.resolvedRestsAfter().isNotEmpty() }
    val firstRestDur = orderedSets.firstOrNull { it.resolvedRestsAfter().isNotEmpty() }
        ?.resolvedRestsAfter()?.firstOrNull() ?: defaultRestSeconds
    return ProgramExerciseItem(
        id = sourceSessionExerciseId,
        programId = 0L,
        exerciseName = exerciseName,
        muscleGroup = muscleGroup,
        sortOrder = gatheredOrder,
        isDropset = isDropset,
        supersetGroupId = supersetGroupId,
        plannedSets = orderedSets.size.coerceAtLeast(1),
        plannedReps = firstTargetReps,
        plannedWeight = firstTargetWeight,
        restSeconds = defaultRestSeconds,
        machineSettings = machineSettings,
        sets = if (isDropset) emptyList() else orderedSets.mapIndexed { idx, s ->
            ProgramSetItem(
                id = s.sessionSetId,
                setIndex = idx,
                plannedWeight = s.targetWeight(useActualAsPlan),
                plannedReps = s.targetReps(useActualAsPlan)
            )
        },
        dropsetStages = if (isDropset) orderedSets.mapIndexed { idx, s ->
            DropsetStageItem(
                id = s.sessionSetId,
                stageIndex = idx,
                plannedWeight = s.targetWeight(useActualAsPlan),
                plannedReps = s.targetReps(useActualAsPlan)
            )
        } else emptyList(),
        autoRestBetweenSets = hasBetweenRests,
        autoRestDurationSeconds = firstRestDur
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewExerciseCard(
    entry: ProgramBuilderSequenceEntry.ExerciseEntry,
    letterLabel: String,
    weightUnit: String,
    useActualAsPlan: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    selectionMode: Boolean,
    isSelectedForSuperset: Boolean,
    onToggleSupersetSelection: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEditExercise: () -> Unit,
    onRemoveExercise: () -> Unit,
    onUngroupSuperset: () -> Unit,
    onAddBetweenSetRest: (setIndex: Int) -> Unit,
    onEditBetweenSetRest: (setIndex: Int, restIndex: Int, durationSeconds: Int) -> Unit,
    onRemoveBetweenSetRest: (setIndex: Int, restIndex: Int) -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelectedForSuperset) 1.6.dp else 1.dp,
            color = when {
                isSelectedForSuperset -> MaterialTheme.colorScheme.primary
                entry.supersetGroupId != null -> semantic.supersetBorder
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selectionMode) {
                    Modifier.clickable { onToggleSupersetSelection() }
                } else Modifier
            )
            .testTag("review_exercise_card_${entry.entryId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelectedForSuperset,
                            onCheckedChange = { onToggleSupersetSelection() }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letterLabel,
                                style = NumericTextStyles.metricSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.exerciseName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            entry.muscleGroup?.takeIf { it.isNotBlank() }?.let { mg ->
                                TagBadge(mg)
                            }
                            if (entry.isDropset) {
                                TagBadge("Dropset", isAccent = true)
                            }
                            if (entry.supersetGroupId != null) {
                                TagBadge("Superset", isAccent = true)
                            }
                            entry.machineSettings.forEach { ms ->
                                TagBadge("${ms.label}: ${ms.value}")
                            }
                        }
                    }
                }

                if (!selectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("review_move_up_${entry.entryId}")
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move exercise up", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("review_move_down_${entry.entryId}")
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move exercise down", modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onEditExercise,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("review_edit_ex_${entry.entryId}")
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "Edit exercise",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onRemoveExercise,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("review_remove_ex_${entry.entryId}")
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove exercise",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (entry.supersetGroupId != null && !selectionMode) {
                OutlinedButton(
                    onClick = onUngroupSuperset,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ungroup Superset")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Forward chronological sets & between-set rests: Set 1 -> Rest -> Set 2 -> ...
            val orderedSets = entry.sets.sortedBy { it.setIndex }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedSets.forEachIndexed { idx, s ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (entry.isDropset) "Stage ${idx + 1}" else "Set ${idx + 1}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val planStr = "${Formatters.formatWeight(s.plannedWeight, weightUnit)} × ${s.plannedReps}"
                                val actualStr = "${Formatters.formatWeight(s.actualWeight, weightUnit)} × ${s.actualReps}"
                                val effectiveLabel = if (useActualAsPlan) {
                                    "Saved plan: $actualStr (orig plan: $planStr)"
                                } else {
                                    "Plan: $planStr · Logged: $actualStr"
                                }
                                Text(
                                    text = effectiveLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (!entry.isDropset && entry.supersetGroupId == null && idx < orderedSets.lastIndex) {
                                OutlinedButton(
                                    onClick = { onAddBetweenSetRest(idx) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("review_add_set_rest_${entry.entryId}_$idx")
                                ) {
                                    Icon(Icons.Rounded.Timer, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+ Rest", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    // Independent rest indicators chronologically between Set idx and Set idx+1
                    if (!entry.isDropset && entry.supersetGroupId == null && idx < orderedSets.lastIndex) {
                        val rests = s.resolvedRestsAfter()
                        rests.forEachIndexed { rIdx, durSec ->
                            Surface(
                                color = semantic.restSurface,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, semantic.restBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp)
                                    .testTag("review_between_rest_${entry.entryId}_${idx}_$rIdx")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Timer,
                                            contentDescription = null,
                                            tint = semantic.restAccent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Rest · ${Formatters.formatRestShort(durSec)}",
                                            style = NumericTextStyles.metricSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = semantic.onRestSurface
                                        )
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { onEditBetweenSetRest(idx, rIdx, durSec) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Edit,
                                                contentDescription = "Edit between-set rest",
                                                tint = semantic.restAccent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveBetweenSetRest(idx, rIdx) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = "Remove between-set rest",
                                                tint = MaterialTheme.colorScheme.error,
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
        }
    }
}

@Composable
private fun ReviewStandaloneRestCard(
    entry: ProgramBuilderSequenceEntry.StandaloneRestEntry,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onAdjustDuration: (Int) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    Surface(
        color = semantic.restSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, semantic.restBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_rest_card_${entry.entryId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = semantic.restAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Rest · ${Formatters.formatRestShort(entry.durationSeconds)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = semantic.onRestSurface
                        )
                        if (entry.label.isNotBlank() && entry.label != "Rest") {
                            Text(
                                text = entry.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onRestSurface.copy(alpha = 0.78f)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = canMoveUp,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move rest up", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = canMoveDown,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move rest down", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("review_remove_rest_${entry.entryId}")
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = "Remove rest",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onAdjustDuration((entry.durationSeconds - 15).coerceAtLeast(10)) },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, semantic.restBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("-15s", style = NumericTextStyles.metricSmall)
                }
                OutlinedButton(
                    onClick = { onAdjustDuration((entry.durationSeconds + 15).coerceAtMost(600)) },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, semantic.restBorder),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("+15s", style = NumericTextStyles.metricSmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewAddStandaloneRestDialog(
    draft: ProgramBuilderDraft,
    defaultRestSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (afterEntryId: String?, durationSeconds: Int) -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    var durationSeconds by remember { mutableIntStateOf(defaultRestSeconds.coerceIn(10, 600)) }
    var selectedAfterId by remember { mutableStateOf<String?>(null) }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.REST
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AvenzoMessageHeader(
                title = "Insert Rest Card",
                subtitle = "Place an independent recovery period in your sequence.",
                eyebrow = "RECOVERY INTERVAL",
                tone = AvenzoMessageTone.REST,
                onClose = onDismiss
            )

            Surface(
                color = semantic.restSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, semantic.restBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = { durationSeconds = (durationSeconds - 15).coerceAtLeast(10) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease 15s", modifier = Modifier.size(16.dp))
                        Text("15s", style = NumericTextStyles.metricSmall)
                    }
                    Text(
                        text = Formatters.formatDurationSeconds(durationSeconds),
                        style = NumericTextStyles.metricLarge,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onRestSurface
                    )
                    OutlinedButton(
                        onClick = { durationSeconds = (durationSeconds + 15).coerceAtMost(600) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase 15s", modifier = Modifier.size(16.dp))
                        Text("15s", style = NumericTextStyles.metricSmall)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(30, 60, 90, 120, 180).forEach { preset ->
                    OutlinedButton(
                        onClick = { durationSeconds = preset },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(
                            1.dp,
                            if (durationSeconds == preset) semantic.restAccent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(Formatters.formatRestShort(preset), style = NumericTextStyles.metricSmall)
                    }
                }
            }

            if (draft.entries.isNotEmpty()) {
                Text(
                    text = "Position",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val options = buildList<Pair<String?, String>> {
                        add(null to "At end of program")
                        draft.entries.forEach { entry ->
                            if (ProgramBuilderEngine.canPlaceStandaloneRestAfter(draft, entry.entryId)) {
                                val label = when (entry) {
                                    is ProgramBuilderSequenceEntry.ExerciseEntry -> "After ${entry.exerciseName}"
                                    is ProgramBuilderSequenceEntry.StandaloneRestEntry -> "After Rest (${Formatters.formatRestShort(entry.durationSeconds)})"
                                }
                                add(entry.entryId to label)
                            }
                        }
                        add(ProgramBuilderEngine.INSERT_AT_START_ID to "At start of program")
                    }
                    options.forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedAfterId = id }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedAfterId == id,
                                onClick = { selectedAfterId = id }
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CadenceSecondaryButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                CadencePrimaryButton(
                    onClick = { onConfirm(selectedAfterId, durationSeconds) },
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text("Add Rest")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewBetweenSetRestDialog(
    target: BetweenSetRestDialogTarget,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    onDelete: (() -> Unit)?
) {
    val semantic = LocalCadenceSemanticColors.current
    var durationSeconds by remember(target) {
        mutableIntStateOf(target.initialDurationSeconds.coerceIn(10, 600))
    }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        tone = AvenzoMessageTone.REST
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AvenzoMessageHeader(
                title = if (target.restIndex == null) "Add Between-Set Rest" else "Edit Between-Set Rest",
                subtitle = "${target.exerciseName} · After Set ${target.setIndex + 1}",
                eyebrow = "RECOVERY INTERVAL",
                tone = AvenzoMessageTone.REST,
                onClose = onDismiss
            )

            Surface(
                color = semantic.restSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, semantic.restBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = { durationSeconds = (durationSeconds - 15).coerceAtLeast(10) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease 15s", modifier = Modifier.size(16.dp))
                        Text("15s", style = NumericTextStyles.metricSmall)
                    }
                    Text(
                        text = Formatters.formatDurationSeconds(durationSeconds),
                        style = NumericTextStyles.metricLarge,
                        fontWeight = FontWeight.Bold,
                        color = semantic.onRestSurface
                    )
                    OutlinedButton(
                        onClick = { durationSeconds = (durationSeconds + 15).coerceAtMost(600) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase 15s", modifier = Modifier.size(16.dp))
                        Text("15s", style = NumericTextStyles.metricSmall)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(30, 60, 90, 120).forEach { preset ->
                    OutlinedButton(
                        onClick = { durationSeconds = preset },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(
                            1.dp,
                            if (durationSeconds == preset) semantic.restAccent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(Formatters.formatRestShort(preset), style = NumericTextStyles.metricSmall)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CadenceSecondaryButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    CadencePrimaryButton(onClick = { onConfirm(durationSeconds) }) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
