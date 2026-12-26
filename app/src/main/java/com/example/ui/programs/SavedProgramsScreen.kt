package com.example.ui.programs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CalendarDate
import com.example.domain.Formatters
import com.example.domain.MAX_PROGRAMS_PER_DAY
import com.example.domain.ProgramSummary
import com.example.ui.calendar.TagBadge
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceAnchoredMenu
import com.example.ui.components.CadenceMenuDivider
import com.example.ui.components.CadenceMenuItem
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader
import com.example.ui.components.CadenceNotificationHost
import com.example.ui.components.CadencePrimaryButton
import com.example.ui.components.CadenceSecondaryButton
import com.example.ui.components.CadenceSelectableOptionChip
import com.example.ui.components.TitleTextFieldTrailingActions
import com.example.ui.components.cadenceOutlinedTextFieldColors
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.components.rememberCadenceNotificationHostState
import com.example.ui.theme.NumericTextStyles
import com.example.ui.theme.rememberReducedMotion
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring

@Composable
fun SavedProgramsScreen(
    viewModel: SavedProgramsViewModel,
    onOpenTemplate: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val notificationHostState = rememberCadenceNotificationHostState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProgramSummary?>(null) }
    var scheduleTarget by remember { mutableStateOf<ProgramSummary?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            notificationHostState.show(
                text = msg.text,
                tone = msg.tone,
                actionLabel = if (msg.hasUndo) "Undo" else null,
                onAction = if (msg.hasUndo) {
                    { viewModel.undoDeleteTemplate() }
                } else null
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = cadenceSystemBarAndCutoutInsets(),
        snackbarHost = {
            CadenceNotificationHost(hostState = notificationHostState)
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                },
                text = {
                    Text("New Program", style = MaterialTheme.typography.labelLarge)
                },
                modifier = Modifier.testTag("create_saved_program_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved Programs",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Reusable workouts you can assign to any date",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "${uiState.templates.size}",
                            style = NumericTextStyles.metricMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (uiState.templates.isNotEmpty() || uiState.searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::updateSearchQuery,
                        placeholder = { Text("Search saved programs or exercises") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (uiState.searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.updateSearchQuery("") },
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
                            .testTag("saved_programs_search")
                    )
                    Spacer(Modifier.height(12.dp))
                }

                val filtered = uiState.filteredTemplates
                if (filtered.isEmpty() && !uiState.isLoading) {
                    EmptySavedProgramsCard(
                        hasSearchQuery = uiState.searchQuery.isNotBlank(),
                        onCreateNew = { showCreateDialog = true },
                        onClearSearch = { viewModel.updateSearchQuery("") }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { it.id },
                            contentType = { "saved_template" }
                        ) { template ->
                            SavedTemplateCard(
                                template = template,
                                onOpen = { onOpenTemplate(template.id) },
                                onSchedule = { scheduleTarget = template },
                                onRename = { renameTarget = template },
                                onDuplicate = { viewModel.duplicateTemplate(template) },
                                onDelete = { viewModel.deleteTemplate(template) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSavedProgramDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                viewModel.createTemplate(name) { createdId ->
                    onOpenTemplate(createdId)
                }
            }
        )
    }

    renameTarget?.let { template ->
        RenameSavedProgramDialog(
            currentName = template.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                viewModel.renameTemplate(template.id, newName)
            }
        )
    }

    scheduleTarget?.let { template ->
        ScheduleTemplateDateDialog(
            template = template,
            programsByDate = uiState.programsByDate,
            onDismiss = { scheduleTarget = null },
            onSelectDate = { date ->
                scheduleTarget = null
                viewModel.scheduleTemplateToDate(template, date)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedTemplateCard(
    template: ProgramSummary,
    onOpen: () -> Unit,
    onSchedule: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    var showMenu by remember { mutableStateOf(false) }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.985f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "saved_template_press"
    )

    Box {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(RoundedCornerShape(16.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple()
                ) { onOpen() }
                .testTag("saved_template_card_${template.id}"),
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
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FitnessCenter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = template.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            add(if (template.exerciseCount == 1) "1 exercise" else "${template.exerciseCount} exercises")
                            if (template.restCount > 0) {
                                add(if (template.restCount == 1) "1 rest" else "${template.restCount} rests")
                            }
                            if (template.muscleSummary.isNotBlank()) add(template.muscleSummary)
                        }
                        Text(
                            text = meta.joinToString(" · "),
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
                                .testTag("saved_template_menu_${template.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "Actions for ${template.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        CadenceAnchoredMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            CadenceMenuItem(
                                text = "Open & edit template",
                                icon = Icons.Outlined.Edit,
                                onClick = {
                                    showMenu = false
                                    onOpen()
                                }
                            )
                            CadenceMenuItem(
                                text = "Schedule to date...",
                                icon = Icons.Outlined.EventAvailable,
                                accent = true,
                                onClick = {
                                    showMenu = false
                                    onSchedule()
                                }
                            )
                            CadenceMenuItem(
                                text = "Rename",
                                icon = Icons.Outlined.BookmarkAdded,
                                onClick = {
                                    showMenu = false
                                    onRename()
                                }
                            )
                            CadenceMenuItem(
                                text = "Duplicate",
                                icon = Icons.Outlined.FileCopy,
                                onClick = {
                                    showMenu = false
                                    onDuplicate()
                                }
                            )
                            CadenceMenuDivider()
                            CadenceMenuItem(
                                text = "Delete",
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

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (template.exercisePreviewNames.isNotEmpty()) {
                            val more = (template.exerciseCount - template.exercisePreviewNames.size).coerceAtLeast(0)
                            val preview = template.exercisePreviewNames.joinToString(", ") +
                                if (more > 0) " +$more" else ""
                            Text(
                                text = preview,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "Tap to add exercises, rests, and sets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (template.hasSuperset || template.hasDropset || template.restCount > 0) {
                            Spacer(Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (template.hasSuperset) TagBadge("Superset", isAccent = true)
                                if (template.hasDropset) TagBadge("Dropset")
                                if (template.restCount > 0) TagBadge("Rest", isRest = true)
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Button(
                        onClick = onSchedule,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("schedule_template_button_${template.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Schedule", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySavedProgramsCard(
    hasSearchQuery: Boolean,
    onCreateNew: () -> Unit,
    onClearSearch: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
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
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FitnessCenter,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (hasSearchQuery) "No matching saved programs" else "Build your program library",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (hasSearchQuery) {
                    "Try a different name or exercise keyword."
                } else {
                    "Save workout templates once and assign independent copies to any training day."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            if (hasSearchQuery) {
                OutlinedButton(onClick = onClearSearch) { Text("Clear search") }
            } else {
                Button(onClick = onCreateNew) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create saved program")
                }
            }
        }
    }
}

@Composable
fun CreateSavedProgramDialog(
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
                title = "New Saved Program",
                subtitle = "Create a reusable template you can assign to any calendar date.",
                eyebrow = "PROGRAM TEMPLATE",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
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
                        text = "e.g. Upper Hypertrophy",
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
                    onDone = { onConfirm(name.trim().ifEmpty { "Saved Program" }) }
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
                    .testTag("saved_program_name_input")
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
                                modifier = Modifier.weight(1f)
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
                    onClick = { onConfirm(name.trim().ifEmpty { "Saved Program" }) },
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("confirm_create_saved_program_button")
                ) {
                    Text("Create Program", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun RenameSavedProgramDialog(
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
                title = "Rename Saved Program",
                subtitle = "Choose a clear name so this template is easy to recognize.",
                eyebrow = "EDIT TEMPLATE",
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

@Composable
fun ScheduleTemplateDateDialog(
    template: ProgramSummary,
    programsByDate: Map<CalendarDate, List<ProgramSummary>>,
    onDismiss: () -> Unit,
    onSelectDate: (CalendarDate) -> Unit
) {
    val today = remember { CalendarDate.today() }
    var displayMonth by remember { mutableStateOf(today.firstOfMonth()) }
    val dates = remember(displayMonth) { displayMonth.monthGridDates() }

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 440.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AvenzoMessageHeader(
                title = "Schedule \"${template.name}\"",
                subtitle = "Assigns an independent copy to the selected date.",
                eyebrow = "CALENDAR SCHEDULE",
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
                            val isToday = day == today
                            val isFull = count >= MAX_PROGRAMS_PER_DAY

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable(enabled = !isFull) { onSelectDate(day) },
                                color = when {
                                    isFull -> MaterialTheme.colorScheme.surfaceContainerLow
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(9.dp),
                                border = if (isToday && !isFull) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = day.dayOfMonth.toString(),
                                            style = NumericTextStyles.metricSmall,
                                            color = when {
                                                isFull -> MaterialTheme.colorScheme.outline
                                                isToday -> MaterialTheme.colorScheme.primary
                                                inMonth -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            }
                                        )
                                        if (count > 0) {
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
