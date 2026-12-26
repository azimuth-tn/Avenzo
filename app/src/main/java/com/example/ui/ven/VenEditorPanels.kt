package com.example.ui.ven

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.VenElementKind
import com.example.domain.VenFormat
import com.example.domain.VenMetricResolver
import com.example.domain.VenPhotoFitMode
import com.example.domain.VenProject
import com.example.domain.VenProjectSummary
import com.example.domain.VenTemplateId
import com.example.domain.WorkoutRecapData
import com.example.ui.components.AvenzoMessageHeader
import com.example.ui.components.AvenzoMessageTone
import com.example.ui.components.CadenceModalDialog
import com.example.ui.components.CadenceModalHeader

/**
 * Refined Templates picker showing 6 genuinely distinct wireframe previews,
 * clear active highlight, and a direct "Original Layout" restore action.
 */
@Composable
internal fun VenTemplatesModal(
    selectedTemplateId: VenTemplateId?,
    onSelectTemplate: (VenTemplateId) -> Unit,
    onRestoreOriginal: () -> Unit,
    onDismiss: () -> Unit
) {
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 480.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AvenzoMessageHeader(
                title = "Templates",
                subtitle = "Applies curated layout & AVENZO signature · keeps your photo",
                eyebrow = "VEN COMPOSITIONS",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(370.dp)
            ) {
                items(VenTemplateId.entries, key = { it.name }) { template ->
                    val isSelected = selectedTemplateId == template
                    VenTemplateCard(
                        template = template,
                        selected = isSelected,
                        onClick = { onSelectTemplate(template) }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRestoreOriginal)
                    .testTag("ven_restore_original_layout_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Return to Original Layout",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun VenTemplateCard(
    template: VenTemplateId,
    selected: Boolean,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (selected) primary else MaterialTheme.colorScheme.outlineVariant

    Surface(
        color = container,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 112.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("ven_template_card_${template.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mini composition wireframe preview
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF10141D))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(8.dp))
            ) {
                VenTemplateWireframe(
                    template = template,
                    accentColor = primary,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = template.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = template.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VenTemplateWireframe(
    template: VenTemplateId,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.padding(5.dp)) {
        val w = size.width
        val h = size.height
        val ink = Color(0xE6F8F9FB)
        val dim = Color(0x80F8F9FB)

        fun bar(x: Float, y: Float, bw: Float, bh: Float, color: Color = ink) {
            drawRoundRect(
                color = color,
                topLeft = Offset(x * w, y * h),
                size = Size(bw * w, bh * h),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }

        when (template) {
            VenTemplateId.MINIMAL -> {
                bar(0.05f, 0.06f, 0.28f, 0.032f, dim)
                bar(0.60f, 0.055f, 0.35f, 0.04f, ink)
                bar(0.76f, 0.105f, 0.19f, 0.015f, accentColor)
                bar(0.05f, 0.82f, 0.36f, 0.06f, ink)
                bar(0.58f, 0.82f, 0.36f, 0.06f, ink)
            }
            VenTemplateId.EDITORIAL -> {
                bar(0.05f, 0.06f, 0.24f, 0.03f, dim)
                bar(0.66f, 0.045f, 0.28f, 0.018f, dim)
                bar(0.58f, 0.072f, 0.36f, 0.042f, ink)
                bar(0.05f, 0.16f, 0.72f, 0.08f, ink)
                bar(0.05f, 0.27f, 0.48f, 0.05f, ink)
                bar(0.05f, 0.38f, 0.62f, 0.03f, dim)
                bar(0.05f, 0.82f, 0.34f, 0.055f, ink)
                bar(0.60f, 0.82f, 0.34f, 0.055f, ink)
            }
            VenTemplateId.ATHLETIC -> {
                bar(0.05f, 0.07f, 0.48f, 0.065f, ink)
                bar(0.58f, 0.055f, 0.38f, 0.055f, accentColor)
                bar(0.05f, 0.58f, 0.62f, 0.10f, accentColor)
                bar(0.05f, 0.79f, 0.38f, 0.06f, ink)
                bar(0.60f, 0.79f, 0.34f, 0.06f, dim)
            }
            VenTemplateId.STATS_FOCUS -> {
                bar(0.20f, 0.08f, 0.60f, 0.055f, ink)
                bar(0.06f, 0.52f, 0.40f, 0.09f, ink)
                bar(0.54f, 0.52f, 0.40f, 0.09f, accentColor)
                bar(0.06f, 0.68f, 0.40f, 0.09f, ink)
                bar(0.54f, 0.68f, 0.40f, 0.09f, ink)
                bar(0.22f, 0.885f, 0.56f, 0.055f, accentColor)
            }
            VenTemplateId.PHOTO_FIRST -> {
                bar(0.05f, 0.05f, 0.24f, 0.028f, dim)
                bar(0.05f, 0.82f, 0.26f, 0.035f, ink)
                bar(0.69f, 0.82f, 0.26f, 0.035f, ink)
                bar(0.30f, 0.905f, 0.40f, 0.045f, accentColor)
            }
            VenTemplateId.BALANCED -> {
                bar(0.18f, 0.09f, 0.64f, 0.06f, ink)
                bar(0.06f, 0.76f, 0.38f, 0.07f, ink)
                bar(0.56f, 0.76f, 0.38f, 0.07f, ink)
                bar(0.16f, 0.905f, 0.12f, 0.015f, accentColor)
                bar(0.32f, 0.89f, 0.36f, 0.045f, ink)
                bar(0.72f, 0.905f, 0.12f, 0.015f, accentColor)
            }
        }
    }
}

/**
 * Add Elements selector obeying the strict blue highlight rule:
 * - Already added elements -> electric blue accent fill, border, and check indicator.
 * - Not yet added elements -> strictly neutral surface and border (zero blue).
 * Tapping toggles presence immediately so state always reflects the live Ven canvas.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VenAddElementsModal(
    project: VenProject,
    recap: WorkoutRecapData,
    weightUnit: String,
    onToggleKind: (VenElementKind) -> Unit,
    onDismiss: () -> Unit
) {
    val available = VenMetricResolver.availableKinds(recap)
    val addedKinds = project.elements.map { it.kind }.toSet()

    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 460.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AvenzoMessageHeader(
                title = "Elements",
                subtitle = "Highlighted in blue when added · tap to toggle",
                eyebrow = "WORKOUT STATS",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                available.forEach { kind ->
                    val isAdded = kind in addedKinds
                    val metric = VenMetricResolver.resolve(kind, recap, weightUnit)

                    val container = if (isAdded) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val border = if (isAdded) {
                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    }
                    val titleColor = if (isAdded) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val subtitleColor = if (isAdded) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        color = container,
                        shape = RoundedCornerShape(14.dp),
                        border = border,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onToggleKind(kind) }
                            .testTag("ven_add_kind_${kind.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isAdded) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isAdded) Icons.Outlined.Check else Icons.Outlined.Add,
                                    contentDescription = if (isAdded) "Added" else "Add",
                                    tint = if (isAdded) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = kind.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = titleColor
                                )
                                Text(
                                    text = metric.primaryValue,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subtitleColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Text(
                text = "The AVENZO signature is always included and can be repositioned in Element mode.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun VenPhotoSourceModal(
    hasPhoto: Boolean,
    fitMode: VenPhotoFitMode,
    showAdjustAction: Boolean = true,
    onTakePhoto: () -> Unit,
    onChooseGallery: () -> Unit,
    onAdjustPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AvenzoMessageHeader(
                title = if (hasPhoto) "Change Photo" else "Add Photo",
                subtitle = "Stored locally on device · Never uploaded",
                eyebrow = "LOCAL MEDIA",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )
            Button(
                onClick = onChooseGallery,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("ven_sheet_gallery_button")
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose from Gallery", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onTakePhoto,
                shape = CircleShape,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
                    .testTag("ven_sheet_take_photo_button")
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Take Photo")
            }
            if (hasPhoto && showAdjustAction) {
                OutlinedButton(
                    onClick = onAdjustPhoto,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 50.dp)
                        .testTag("ven_adjust_crop_button")
                ) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Position & Zoom (${fitMode.label})")
                }
            }
            if (hasPhoto) {
                TextButton(
                    onClick = onRemovePhoto,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Remove photo", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
internal fun VenFormatModal(
    selectedFormat: VenFormat,
    onSelectFormat: (VenFormat) -> Unit,
    onDismiss: () -> Unit
) {
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AvenzoMessageHeader(
                title = "Canvas Format",
                subtitle = "High-resolution export dimensions",
                eyebrow = "ASPECT RATIO",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )
            VenFormat.entries.forEach { fmt ->
                val selected = selectedFormat == fmt
                Surface(
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectFormat(fmt) }
                        .testTag("ven_format_option_${fmt.aspectLabel}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${fmt.label} · ${fmt.aspectLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = "${fmt.widthPx} × ${fmt.heightPx}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lets users keep and switch between multiple distinct Ven designs for the exact same workout session.
 */
@Composable
internal fun VenDesignsModal(
    designs: List<VenProjectSummary>,
    currentProjectId: String,
    onSelectDesign: (String) -> Unit,
    onCreateNewDesign: () -> Unit,
    onDismiss: () -> Unit
) {
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        maxWidth = 420.dp,
        tone = AvenzoMessageTone.INFO
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AvenzoMessageHeader(
                title = "Ven Designs",
                subtitle = "Create multiple versions for this workout",
                eyebrow = "SAVED VERSIONS",
                tone = AvenzoMessageTone.INFO,
                onClose = onDismiss
            )
            designs.forEach { summary ->
                val active = summary.projectId == currentProjectId
                Surface(
                    color = if (active) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        if (active) 1.5.dp else 1.dp,
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectDesign(summary.projectId) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.designName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${summary.templateId?.label ?: "Custom"} · ${summary.format.aspectLabel}${if (summary.hasPhoto) " · Photo" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (active) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Active design",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Button(
                onClick = onCreateNewDesign,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 50.dp)
                    .testTag("ven_new_design_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New Design for This Workout", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
