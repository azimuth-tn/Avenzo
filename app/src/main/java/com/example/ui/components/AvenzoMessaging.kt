package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.rememberReducedMotion

/**
 * Semantic tone vocabulary for the Avenzo Messaging Design System.
 * Keeps confirmations, warnings, successes, errors, rest alerts, and permission rationales
 * visually distinct and scannable while respecting Quiet Precision aesthetics.
 */
enum class AvenzoMessageTone(val defaultEyebrow: String) {
    NEUTRAL("NOTICE"),
    INFO("INFORMATION"),
    SUCCESS("COMPLETE"),
    WARNING("HEADS UP"),
    DESTRUCTIVE("CONFIRM ACTION"),
    REST("REST TIMER"),
    PERMISSION("PERMISSION")
}

@Immutable
data class AvenzoMessagePalette(
    val accent: Color,
    val container: Color,
    val border: Color,
    val iconBackground: Color,
    val onContainer: Color,
    val eyebrow: Color,
    val defaultIcon: ImageVector
)

@Composable
fun rememberAvenzoMessagePalette(tone: AvenzoMessageTone): AvenzoMessagePalette {
    val scheme = MaterialTheme.colorScheme
    val semantic = LocalCadenceSemanticColors.current
    val isDark = semantic.isDark

    return remember(tone, scheme, semantic) {
        when (tone) {
            AvenzoMessageTone.NEUTRAL -> AvenzoMessagePalette(
                accent = scheme.outline,
                container = if (isDark) scheme.surfaceContainer else scheme.surfaceContainerLow,
                border = scheme.outlineVariant,
                iconBackground = if (isDark) scheme.surfaceContainerHigh else scheme.surfaceContainer,
                onContainer = scheme.onSurface,
                eyebrow = scheme.onSurfaceVariant,
                defaultIcon = Icons.Rounded.Info
            )
            AvenzoMessageTone.INFO -> AvenzoMessagePalette(
                accent = scheme.primary,
                container = if (isDark) scheme.primaryContainer.copy(alpha = 0.42f) else scheme.primaryContainer.copy(alpha = 0.55f),
                border = scheme.primary.copy(alpha = if (isDark) 0.40f else 0.28f),
                iconBackground = scheme.primary.copy(alpha = if (isDark) 0.22f else 0.14f),
                onContainer = scheme.onSurface,
                eyebrow = scheme.primary,
                defaultIcon = Icons.Rounded.Info
            )
            AvenzoMessageTone.SUCCESS -> {
                val c = semantic.successTone
                AvenzoMessagePalette(
                    accent = c,
                    container = c.copy(alpha = if (isDark) 0.16f else 0.10f),
                    border = c.copy(alpha = if (isDark) 0.42f else 0.30f),
                    iconBackground = c.copy(alpha = if (isDark) 0.24f else 0.15f),
                    onContainer = scheme.onSurface,
                    eyebrow = c,
                    defaultIcon = Icons.Rounded.CheckCircle
                )
            }
            AvenzoMessageTone.WARNING -> {
                val c = semantic.warningTone
                AvenzoMessagePalette(
                    accent = c,
                    container = c.copy(alpha = if (isDark) 0.16f else 0.10f),
                    border = c.copy(alpha = if (isDark) 0.42f else 0.32f),
                    iconBackground = c.copy(alpha = if (isDark) 0.24f else 0.15f),
                    onContainer = scheme.onSurface,
                    eyebrow = c,
                    defaultIcon = Icons.Rounded.WarningAmber
                )
            }
            AvenzoMessageTone.DESTRUCTIVE -> AvenzoMessagePalette(
                accent = scheme.error,
                container = if (isDark) scheme.errorContainer.copy(alpha = 0.65f) else scheme.errorContainer.copy(alpha = 0.72f),
                border = scheme.error.copy(alpha = if (isDark) 0.46f else 0.30f),
                iconBackground = scheme.error.copy(alpha = if (isDark) 0.24f else 0.14f),
                onContainer = scheme.onSurface,
                eyebrow = scheme.error,
                defaultIcon = Icons.Rounded.DeleteOutline
            )
            AvenzoMessageTone.REST -> {
                val c = semantic.restAccent
                AvenzoMessagePalette(
                    accent = c,
                    container = semantic.restSurface,
                    border = semantic.restBorder,
                    iconBackground = c.copy(alpha = if (isDark) 0.24f else 0.15f),
                    onContainer = semantic.onRestSurface,
                    eyebrow = c,
                    defaultIcon = Icons.Rounded.Timer
                )
            }
            AvenzoMessageTone.PERMISSION -> AvenzoMessagePalette(
                accent = scheme.primary,
                container = if (isDark) scheme.primaryContainer.copy(alpha = 0.36f) else scheme.primaryContainer.copy(alpha = 0.46f),
                border = scheme.primary.copy(alpha = if (isDark) 0.36f else 0.26f),
                iconBackground = scheme.primary.copy(alpha = if (isDark) 0.20f else 0.12f),
                onContainer = scheme.onSurface,
                eyebrow = scheme.primary,
                defaultIcon = Icons.Rounded.Security
            )
        }
    }
}

/**
 * Architectural top-edge accent bar used subtly on dialogs and priority cards
 * to signal message severity and type at a glance without loud fills.
 */
@Composable
fun AvenzoDialogAccentBar(
    tone: AvenzoMessageTone,
    modifier: Modifier = Modifier
) {
    if (tone == AvenzoMessageTone.NEUTRAL) return
    val palette = rememberAvenzoMessagePalette(tone)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .background(palette.accent.copy(alpha = 0.90f))
    )
}

/**
 * Layered rounded-square icon badge tuned to the message's semantic tone.
 */
@Composable
fun AvenzoIconContainer(
    icon: ImageVector,
    tone: AvenzoMessageTone,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null
) {
    val palette = rememberAvenzoMessagePalette(tone)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.iconBackground)
            .border(1.dp, palette.border, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.accent,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Expressive dialog/sheet header with optional tracked eyebrow label, semantic icon container,
 * clear title typography hierarchy, calm supporting copy, and a ≥48dp close control.
 */
@Composable
fun AvenzoMessageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    eyebrow: String? = null,
    icon: ImageVector? = null,
    tone: AvenzoMessageTone = AvenzoMessageTone.NEUTRAL,
    onClose: (() -> Unit)? = null,
    closeButtonTestTag: String? = null
) {
    val palette = rememberAvenzoMessagePalette(tone)
    val semantic = LocalCadenceSemanticColors.current
    val reducedMotion = rememberReducedMotion()

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null || tone != AvenzoMessageTone.NEUTRAL) {
            AvenzoIconContainer(
                icon = icon ?: palette.defaultIcon,
                tone = tone,
                size = 44.dp,
                iconSize = 22.dp
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            val resolvedEyebrow = eyebrow ?: tone.defaultEyebrow.takeIf { tone != AvenzoMessageTone.NEUTRAL }
            if (!resolvedEyebrow.isNullOrBlank()) {
                Text(
                    text = resolvedEyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.eyebrow,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.25).sp,
                    lineHeight = 26.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (onClose != null) {
            val closeInteraction = remember { MutableInteractionSource() }
            val closePressed by closeInteraction.collectIsPressedAsState()
            val closeScale by animateFloatAsState(
                targetValue = if (closePressed && !reducedMotion) 0.92f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
                label = "avenzo_msg_close_scale"
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(38.dp)
                    .graphicsLayer {
                        scaleX = closeScale
                        scaleY = closeScale
                    }
                    .clip(CircleShape)
                    .background(
                        if (semantic.isDark) MaterialTheme.colorScheme.surfaceContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow
                    )
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = ripple(bounded = true),
                        onClick = onClose
                    )
                    .let { mod ->
                        if (closeButtonTestTag != null) mod.testTag(closeButtonTestTag) else mod
                    }
                    .semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * High-signal callout strip inside dialogs or sheets for critical consequences,
 * preserved data guarantees, or next-step context.
 */
@Composable
fun AvenzoConsequenceCallout(
    text: String,
    tone: AvenzoMessageTone,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: ImageVector? = null
) {
    val palette = rememberAvenzoMessagePalette(tone)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = palette.container,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(if (title.isNullOrBlank()) 44.dp else 56.dp)
                    .background(palette.accent)
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon ?: palette.defaultIcon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(17.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (!title.isNullOrBlank()) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.onContainer
                        )
                    }
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                        color = if (title.isNullOrBlank()) {
                            palette.onContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun AvenzoDestructiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "destructive_btn_scale"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        contentPadding = contentPadding,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        content = content
    )
}

@Composable
fun AvenzoSuccessButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val semantic = LocalCadenceSemanticColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "success_btn_scale"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = semantic.successTone,
            contentColor = if (semantic.isDark) Color(0xFF062117) else Color.White,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        contentPadding = contentPadding,
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        content = content
    )
}

/**
 * Standard, unmistakable Avenzo confirmation dialog used for destructive actions,
 * completion prompts, warnings, permission rationales, and focused decisions.
 */
@Composable
fun AvenzoConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = "Cancel",
    eyebrow: String? = null,
    tone: AvenzoMessageTone = AvenzoMessageTone.INFO,
    icon: ImageVector? = null,
    calloutText: String? = null,
    calloutTitle: String? = null,
    calloutTone: AvenzoMessageTone = tone,
    confirmTestTag: String? = null,
    dismissTestTag: String? = null,
    showCloseButton: Boolean = true,
    bodyContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    CadenceModalDialog(
        onDismissRequest = onDismiss,
        tone = tone,
        modifier = modifier
    ) {
        AvenzoMessageHeader(
            title = title,
            subtitle = message,
            eyebrow = eyebrow,
            icon = icon,
            tone = tone,
            onClose = if (showCloseButton) onDismiss else null
        )

        if (!calloutText.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            AvenzoConsequenceCallout(
                text = calloutText,
                title = calloutTitle,
                tone = calloutTone
            )
        }

        if (bodyContent != null) {
            Spacer(Modifier.height(14.dp))
            bodyContent()
        }

        Spacer(Modifier.height(20.dp))

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useStacked = maxWidth < 300.dp || confirmLabel.length > 16 || dismissLabel.length > 14
            if (useStacked) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AvenzoConfirmActionButton(
                        label = confirmLabel,
                        tone = tone,
                        onClick = onConfirm,
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (confirmTestTag != null) it.testTag(confirmTestTag) else it }
                    )
                    CadenceSecondaryButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .let { if (dismissTestTag != null) it.testTag(dismissTestTag) else it }
                    ) {
                        Text(dismissLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CadenceSecondaryButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .let { if (dismissTestTag != null) it.testTag(dismissTestTag) else it }
                    ) {
                        Text(dismissLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    AvenzoConfirmActionButton(
                        label = confirmLabel,
                        tone = tone,
                        onClick = onConfirm,
                        modifier = Modifier
                            .weight(1f)
                            .let { if (confirmTestTag != null) it.testTag(confirmTestTag) else it }
                    )
                }
            }
        }
    }
}

@Composable
private fun AvenzoConfirmActionButton(
    label: String,
    tone: AvenzoMessageTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (tone) {
        AvenzoMessageTone.DESTRUCTIVE -> AvenzoDestructiveButton(
            onClick = onClick,
            modifier = modifier
        ) {
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AvenzoMessageTone.SUCCESS -> AvenzoSuccessButton(
            onClick = onClick,
            modifier = modifier
        ) {
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        else -> CadencePrimaryButton(
            onClick = onClick,
            modifier = modifier
        ) {
            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Reusable in-page banner for contextual tips, warnings, rest states, errors, and confirmations.
 * Keeps copy scannable with a crisp left semantic rule, tinted icon badge, and optional CTA.
 */
@Composable
fun AvenzoInlineBanner(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    eyebrow: String? = null,
    tone: AvenzoMessageTone = AvenzoMessageTone.INFO,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    val palette = rememberAvenzoMessagePalette(tone)
    val reducedMotion = rememberReducedMotion()

    AnimatedVisibility(
        visible = true,
        enter = fadeIn(tween(if (reducedMotion) 0 else 160)),
        exit = fadeOut(tween(if (reducedMotion) 0 else 120))
    ) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.container,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .defaultMinSize(minHeight = 58.dp)
                        .background(palette.accent)
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(
                            start = 12.dp,
                            end = if (onDismiss != null) 4.dp else 12.dp,
                            top = 11.dp,
                            bottom = 11.dp
                        ),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    AvenzoIconContainer(
                        icon = icon ?: palette.defaultIcon,
                        tone = tone,
                        size = 34.dp,
                        iconSize = 18.dp
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (!eyebrow.isNullOrBlank()) {
                            Text(
                                text = eyebrow.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.0.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = palette.eyebrow,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = palette.onContainer
                        )
                        if (!message.isNullOrBlank()) {
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!actionLabel.isNullOrBlank() && onAction != null) {
                            Spacer(Modifier.height(2.dp))
                            TextButton(
                                onClick = onAction,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .let { if (actionTestTag != null) it.testTag(actionTestTag) else it }
                            ) {
                                Text(
                                    text = actionLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accent
                                )
                            }
                        }
                    }

                    if (onDismiss != null) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onDismiss)
                                .semantics { contentDescription = "Dismiss message" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Distinctive empty state encouraging action without clutter.
 */
@Composable
fun AvenzoEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    tone: AvenzoMessageTone = AvenzoMessageTone.NEUTRAL,
    eyebrow: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    val palette = rememberAvenzoMessagePalette(tone)
    val semantic = LocalCadenceSemanticColors.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = if (semantic.isDark) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AvenzoIconContainer(
                icon = icon,
                tone = if (tone == AvenzoMessageTone.NEUTRAL) AvenzoMessageTone.INFO else tone,
                size = 52.dp,
                iconSize = 25.dp
            )
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = palette.eyebrow,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(4.dp))
                CadencePrimaryButton(
                    onClick = onAction,
                    modifier = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
                ) {
                    Text(actionLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Convenience mapping from NoticeTone to AvenzoMessageTone for unified styling.
 */
fun NoticeTone.toMessageTone(): AvenzoMessageTone = when (this) {
    NoticeTone.INFO -> AvenzoMessageTone.INFO
    NoticeTone.SUCCESS -> AvenzoMessageTone.SUCCESS
    NoticeTone.WARNING -> AvenzoMessageTone.WARNING
    NoticeTone.ERROR -> AvenzoMessageTone.DESTRUCTIVE
}

/**
 * Default semantic notification icon for alert banners.
 */
fun AvenzoMessageTone.alertIcon(): ImageVector = when (this) {
    AvenzoMessageTone.REST -> Icons.Rounded.NotificationsActive
    AvenzoMessageTone.WARNING -> Icons.Rounded.WarningAmber
    AvenzoMessageTone.DESTRUCTIVE -> Icons.Rounded.ErrorOutline
    AvenzoMessageTone.SUCCESS -> Icons.Rounded.CheckCircle
    AvenzoMessageTone.PERMISSION -> Icons.Rounded.Security
    AvenzoMessageTone.INFO, AvenzoMessageTone.NEUTRAL -> Icons.Rounded.Info
}
