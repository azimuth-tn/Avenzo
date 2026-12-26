package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.domain.Formatters
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

enum class NoticeTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

/**
 * Combined system bar (status + navigation), display cutout, and tappable system bar insets
 * excluding IME, preventing fixed top/bottom bars from jumping when the software keyboard opens
 * while guaranteeing clearance above both 3-button and gesture navigation bars.
 */
@Composable
fun cadenceSystemBarAndCutoutInsets(): WindowInsets =
    WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .union(WindowInsets.tappableElement)

/**
 * Ensures full-bleed edge-to-edge WindowInsets dispatch inside Compose Dialog windows
 * across Android versions (3-button nav bar, gesture nav bar, cutouts, and IME resize).
 */
@Composable
fun ConfigureEdgeToEdgeDialogWindow() {
    val view = LocalView.current
    val semantic = LocalCadenceSemanticColors.current
    if (!view.isInEditMode) {
        SideEffect {
            var node: Any? = view
            var dialogWindow: android.view.Window? = null
            while (node != null) {
                if (node is DialogWindowProvider) {
                    dialogWindow = node.window
                    break
                }
                node = (node as? View)?.parent
            }
            if (dialogWindow == null) return@SideEffect

            WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
            dialogWindow.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(AndroidColor.TRANSPARENT))
            dialogWindow.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT
            )
            @Suppress("DEPRECATION")
            dialogWindow.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            @Suppress("DEPRECATION")
            run {
                dialogWindow.statusBarColor = AndroidColor.TRANSPARENT
                dialogWindow.navigationBarColor = AndroidColor.TRANSPARENT
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val attrs = dialogWindow.attributes
                attrs.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                dialogWindow.attributes = attrs
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                dialogWindow.isNavigationBarContrastEnforced = false
                dialogWindow.isStatusBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(dialogWindow, view).apply {
                isAppearanceLightStatusBars = !semantic.isDark
                isAppearanceLightNavigationBars = !semantic.isDark
            }
            ViewCompat.requestApplyInsets(dialogWindow.decorView)
            ViewCompat.requestApplyInsets(view)
            view.post {
                ViewCompat.requestApplyInsets(dialogWindow.decorView)
                ViewCompat.requestApplyInsets(view)
            }
        }
    }
}

object CadenceNotificationConstants {
    const val ACTION_DURATION_MS: Long = 3500L
    const val DEFAULT_DURATION_MS: Long = 3200L
}

private val nextNoticeId = AtomicLong(0L)

@Immutable
data class CadenceNotice(
    val id: Long = nextNoticeId.incrementAndGet(),
    val text: String,
    val tone: NoticeTone = NoticeTone.INFO,
    val detail: String? = null,
    val actionLabel: String? = null,
    val durationMillis: Long = if (actionLabel != null) {
        CadenceNotificationConstants.ACTION_DURATION_MS
    } else {
        CadenceNotificationConstants.DEFAULT_DURATION_MS
    },
    val onAction: (() -> Unit)? = null
)

@Stable
class CadenceNotificationHostState {
    var currentNotice by mutableStateOf<CadenceNotice?>(null)
        private set

    fun show(
        text: String,
        tone: NoticeTone = NoticeTone.INFO,
        detail: String? = null,
        actionLabel: String? = null,
        durationMillis: Long = if (actionLabel != null) {
            CadenceNotificationConstants.ACTION_DURATION_MS
        } else {
            CadenceNotificationConstants.DEFAULT_DURATION_MS
        },
        onAction: (() -> Unit)? = null
    ): Long {
        val id = nextNoticeId.incrementAndGet()
        currentNotice = CadenceNotice(
            id = id,
            text = text,
            tone = tone,
            detail = detail,
            actionLabel = actionLabel,
            durationMillis = durationMillis,
            onAction = onAction
        )
        return id
    }

    /**
     * Dismisses the notification if [expectedNoticeId] is null or still matches the active notice,
     * guaranteeing an expired timer for a replaced notice can never dismiss a newer notice.
     */
    fun dismiss(expectedNoticeId: Long? = null) {
        val active = currentNotice ?: return
        if (expectedNoticeId == null || active.id == expectedNoticeId) {
            currentNotice = null
        }
    }
}

@Composable
fun rememberCadenceNotificationHostState(): CadenceNotificationHostState {
    return remember { CadenceNotificationHostState() }
}

/**
 * Compact, Quiet Precision bottom snackbar host designed for Scaffold(snackbarHost = ...).
 * Automatically positions cleanly above Android navigation bars, bottom nav bars,
 * bottom action bars, and FABs while staying lightweight, calm, and swipe-dismissible.
 */
@Composable
fun CadenceNotificationHost(
    hostState: CadenceNotificationHostState,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val notice = hostState.currentNotice

    LaunchedEffect(notice?.id) {
        val activeId = notice?.id ?: return@LaunchedEffect
        delay(notice.durationMillis)
        hostState.dismiss(activeId)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = notice != null,
            enter = if (reducedMotion) {
                fadeIn(tween(100))
            } else {
                fadeIn(tween(150)) +
                    slideInVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        initialOffsetY = { it / 2 }
                    )
            },
            exit = if (reducedMotion) {
                fadeOut(tween(80))
            } else {
                fadeOut(tween(110)) +
                    slideOutVertically(
                        animationSpec = tween(120),
                        targetOffsetY = { it / 2 }
                    )
            }
        ) {
            AnimatedContent(
                targetState = notice,
                contentKey = { it?.id },
                transitionSpec = {
                    val dur = if (reducedMotion) 0 else 90
                    fadeIn(tween(dur)) togetherWith fadeOut(tween((dur * 0.8f).toInt()))
                },
                label = "cadence_snackbar_swap"
            ) { activeNotice ->
                if (activeNotice != null) {
                    CadenceNotificationBanner(
                        notice = activeNotice,
                        onDismiss = { hostState.dismiss(activeNotice.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CadenceNotificationBanner(
    notice: CadenceNotice,
    onDismiss: () -> Unit
) {
    val semantic = LocalCadenceSemanticColors.current
    val msgTone = notice.tone.toMessageTone()
    val palette = rememberAvenzoMessagePalette(msgTone)
    var dragOffsetX by remember(notice.id) { mutableFloatStateOf(0f) }
    var dragOffsetY by remember(notice.id) { mutableFloatStateOf(0f) }

    val hasAction = notice.actionLabel != null && notice.onAction != null
    val leadingIcon: ImageVector = if (hasAction) {
        Icons.AutoMirrored.Rounded.Undo
    } else {
        when (notice.tone) {
            NoticeTone.SUCCESS -> Icons.Rounded.CheckCircle
            NoticeTone.WARNING -> Icons.Rounded.WarningAmber
            NoticeTone.ERROR -> Icons.Rounded.ErrorOutline
            NoticeTone.INFO -> Icons.Rounded.Info
        }
    }
    val accentTint = palette.accent

    val dragProgress = (abs(dragOffsetX) / 200f + dragOffsetY.coerceAtLeast(0f) / 96f).coerceIn(0f, 1f)

    Surface(
        modifier = Modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .graphicsLayer {
                translationX = dragOffsetX
                translationY = dragOffsetY.coerceAtLeast(-10f)
                alpha = (1f - dragProgress * 0.55f).coerceIn(0.35f, 1f)
            }
            .pointerInput(notice.id) {
                detectDragGestures(
                    onDragEnd = {
                        if (abs(dragOffsetX) > 100f || dragOffsetY > 40f) {
                            onDismiss()
                        } else {
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                        }
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                    }
                ) { change, dragAmount ->
                    change.consume()
                    dragOffsetX += dragAmount.x
                    dragOffsetY = (dragOffsetY + dragAmount.y).coerceAtLeast(-12f)
                }
            }
            .testTag("cadence_notification_banner"),
        shape = RoundedCornerShape(16.dp),
        color = if (semantic.isDark) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = if (semantic.isDark) 10.dp else 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .defaultMinSize(minHeight = 52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Crisp vertical semantic accent rule
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(accentTint)
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(
                        start = 11.dp,
                        end = if (hasAction) 8.dp else 14.dp,
                        top = 9.dp,
                        bottom = 9.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.iconBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = notice.text,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = if (notice.detail.isNullOrBlank()) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!notice.detail.isNullOrBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = notice.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (hasAction) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.iconBackground,
                        border = BorderStroke(1.dp, palette.border),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(color = accentTint)
                            ) {
                                val act = notice.onAction!!
                                onDismiss()
                                act()
                            }
                            .testTag("cadence_notification_action")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = notice.actionLabel!!,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = accentTint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pure geometry helper for safe-area-aware anchored contextual menu positioning.
 * Guarantees menus never clip screen edges and never overlap status bars, camera cutouts,
 * or Android system navigation bars, flipping cleanly above the trigger when near the bottom.
 */
@Immutable
data class MenuSafeInsetsPx(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

@Immutable
data class AnchoredMenuPlacement(
    val offset: IntOffset,
    val opensUpward: Boolean,
    val transformOriginX: Float
)

fun computeAnchoredMenuPlacement(
    anchorBounds: IntRect,
    windowSize: IntSize,
    popupSize: IntSize,
    safeInsets: MenuSafeInsetsPx,
    anchorGapPx: Int,
    layoutDirection: LayoutDirection
): AnchoredMenuPlacement {
    val minX = safeInsets.left
    val maxX = (windowSize.width - safeInsets.right - popupSize.width).coerceAtLeast(minX)
    val preferredX = if (layoutDirection == LayoutDirection.Rtl) {
        anchorBounds.left
    } else {
        anchorBounds.right - popupSize.width
    }
    val x = preferredX.coerceIn(minX, maxX)

    val minY = safeInsets.top
    val safeBottomLimit = (windowSize.height - safeInsets.bottom).coerceAtLeast(minY)
    val maxY = (safeBottomLimit - popupSize.height).coerceAtLeast(minY)

    val spaceBelow = safeBottomLimit - (anchorBounds.bottom + anchorGapPx)
    val spaceAbove = (anchorBounds.top - anchorGapPx) - safeInsets.top

    val opensUpward = when {
        spaceBelow >= popupSize.height -> false
        spaceAbove >= popupSize.height -> true
        else -> spaceAbove > spaceBelow
    }

    val rawY = if (opensUpward) {
        anchorBounds.top - anchorGapPx - popupSize.height
    } else {
        anchorBounds.bottom + anchorGapPx
    }
    val y = rawY.coerceIn(minY, maxY)

    val anchorCenterX = (anchorBounds.left + anchorBounds.right) / 2f
    val originX = if (popupSize.width > 0) {
        ((anchorCenterX - x) / popupSize.width.toFloat()).coerceIn(0.12f, 0.92f)
    } else {
        0.85f
    }

    return AnchoredMenuPlacement(
        offset = IntOffset(x, y),
        opensUpward = opensUpward,
        transformOriginX = originX
    )
}

/**
 * Refined, compact, safe-area-aware contextual popup menu anchored cleanly to its trigger button.
 * Respects status bar, display cutout, and system navigation bar insets on all phone sizes.
 */
@Composable
fun CadenceAnchoredMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    minWidth: Dp = 216.dp,
    maxWidth: Dp = 264.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing
    val view = LocalView.current
    val rootCompatInsets = ViewCompat.getRootWindowInsets(view)?.getInsets(
        WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime()
    )

    val expandedStates = remember { MutableTransitionState(false) }
    expandedStates.targetState = expanded

    if (expandedStates.currentState || expandedStates.targetState) {
        val edgeMarginPx = with(density) { 12.dp.roundToPx() }
        val anchorGapPx = with(density) { 6.dp.roundToPx() }
        val safeInsetsPx = MenuSafeInsetsPx(
            left = maxOf(
                safeDrawing.getLeft(density, layoutDirection),
                rootCompatInsets?.left ?: 0
            ) + edgeMarginPx,
            top = maxOf(
                safeDrawing.getTop(density),
                rootCompatInsets?.top ?: 0
            ) + edgeMarginPx,
            right = maxOf(
                safeDrawing.getRight(density, layoutDirection),
                rootCompatInsets?.right ?: 0
            ) + edgeMarginPx,
            bottom = maxOf(
                safeDrawing.getBottom(density),
                rootCompatInsets?.bottom ?: 0
            ) + edgeMarginPx
        )

        var opensUpward by remember { mutableStateOf(false) }
        var originX by remember { mutableFloatStateOf(0.88f) }

        val positionProvider = remember(safeInsetsPx, anchorGapPx) {
            object : PopupPositionProvider {
                override fun calculatePosition(
                    anchorBounds: IntRect,
                    windowSize: IntSize,
                    layoutDirection: LayoutDirection,
                    popupContentSize: IntSize
                ): IntOffset {
                    val placement = computeAnchoredMenuPlacement(
                        anchorBounds = anchorBounds,
                        windowSize = windowSize,
                        popupSize = popupContentSize,
                        safeInsets = safeInsetsPx,
                        anchorGapPx = anchorGapPx,
                        layoutDirection = layoutDirection
                    )
                    opensUpward = placement.opensUpward
                    originX = placement.transformOriginX
                    return placement.offset
                }
            }
        }

        val transition = updateTransition(expandedStates, label = "cadence_menu_transition")
        val scale by transition.animateFloat(
            transitionSpec = {
                if (targetState) {
                    spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
                } else {
                    tween(115)
                }
            },
            label = "cadence_menu_scale"
        ) { isOpen ->
            if (isOpen) 1f else if (reducedMotion) 1f else 0.92f
        }
        val alpha by transition.animateFloat(
            transitionSpec = {
                if (targetState) tween(150) else tween(110)
            },
            label = "cadence_menu_alpha"
        ) { isOpen ->
            if (isOpen) 1f else 0f
        }

        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                clippingEnabled = true
            )
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(min = minWidth, max = maxWidth)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        transformOrigin = TransformOrigin(originX, if (opensUpward) 1f else 0f)
                    }
                    .testTag("cadence_anchored_menu"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun CadenceMenuItem(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
    accent: Boolean = false
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.98f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "menu_item_scale"
    )

    val contentColor = when {
        destructive -> MaterialTheme.colorScheme.error
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val iconColor = when {
        destructive -> MaterialTheme.colorScheme.error
        accent -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val pressedBg = when {
        destructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        accent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(if (isPressed) pressedBg else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                ),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(11.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (destructive || accent) FontWeight.Medium else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CadenceMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

/**
 * Refined Quiet Precision modal container for focused dialogs and selection sheets.
 * Enforces consistent corner geometry, Light/Dark contrast separation, safe-area padding,
 * IME awareness, vertical scroll fallback on compact screens, and critically damped entry.
 */
@Composable
fun CadenceModalDialog(
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 440.dp,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    tone: AvenzoMessageTone = AvenzoMessageTone.NEUTRAL,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val semantic = LocalCadenceSemanticColors.current
    val palette = rememberAvenzoMessagePalette(tone)
    val visibleState = remember {
        MutableTransitionState(false).apply { targetState = true }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ConfigureEdgeToEdgeDialogWindow()

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (dismissOnClickOutside) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(onDismissRequest) {
                            detectTapGestures { onDismissRequest() }
                        }
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing
                            .union(WindowInsets.tappableElement)
                            .union(WindowInsets.navigationBars)
                            .union(WindowInsets.ime)
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visibleState = visibleState,
                    enter = if (reducedMotion) {
                        fadeIn(tween(120))
                    } else {
                        fadeIn(tween(180)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) +
                            slideInVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                ),
                                initialOffsetY = { it / 20 }
                            )
                    },
                    exit = fadeOut(tween(110))
                ) {
                    Surface(
                        modifier = modifier
                            .fillMaxWidth()
                            .widthIn(max = maxWidth)
                            .pointerInput(Unit) {
                                detectTapGestures { }
                            },
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (tone != AvenzoMessageTone.NEUTRAL) {
                                palette.border
                            } else if (semantic.isDark) {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        shadowElevation = if (semantic.isDark) 20.dp else 16.dp
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AvenzoDialogAccentBar(tone = tone)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                                    .padding(
                                        start = 22.dp,
                                        end = 22.dp,
                                        top = 22.dp,
                                        bottom = if (footer != null) 14.dp else 22.dp
                                    ),
                                content = content
                            )
                            if (footer != null) {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 22.dp, vertical = 14.dp)
                                ) {
                                    footer()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared modal header ensuring consistent title/subtitle scale, spacing,
 * optional tracked eyebrow, and tactile top-right close button across Avenzo modal windows.
 */
@Composable
fun CadenceModalHeader(
    title: String,
    subtitle: String? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    tone: AvenzoMessageTone = AvenzoMessageTone.NEUTRAL,
    closeButtonTestTag: String? = null,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val semantic = LocalCadenceSemanticColors.current
    val palette = rememberAvenzoMessagePalette(tone)
    val reducedMotion = rememberReducedMotion()
    val closeInteraction = remember { MutableInteractionSource() }
    val closePressed by closeInteraction.collectIsPressedAsState()
    val closeScale by animateFloatAsState(
        targetValue = if (closePressed && !reducedMotion) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "modal_close_scale"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingContent != null) {
            leadingContent()
        } else if (tone != AvenzoMessageTone.NEUTRAL) {
            AvenzoIconContainer(
                icon = palette.defaultIcon,
                tone = tone,
                size = 42.dp,
                iconSize = 20.dp
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            val resolvedEyebrow = eyebrow ?: tone.defaultEyebrow.takeIf { tone != AvenzoMessageTone.NEUTRAL }
            if (!resolvedEyebrow.isNullOrBlank()) {
                Text(
                    text = resolvedEyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.1.sp,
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
                    letterSpacing = (-0.25).sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .graphicsLayer {
                    scaleX = closeScale
                    scaleY = closeScale
                }
                .clip(CircleShape)
                .background(
                    if (semantic.isDark) {
                        MaterialTheme.colorScheme.surfaceContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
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

@Composable
fun CadencePrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "primary_btn_scale"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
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
fun CadenceSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    content: @Composable RowScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotion()
    val semantic = LocalCadenceSemanticColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "secondary_btn_scale"
    )

    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (semantic.isDark) {
                MaterialTheme.colorScheme.surfaceContainerLow
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
fun CadenceSelectableOptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = 44.dp,
    horizontalPadding: Dp = 10.dp,
    showCheckmark: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge
) {
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.97f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh),
        label = "option_chip_scale"
    )

    val animDuration = if (reducedMotion) 0 else 150
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(animDuration),
        label = "option_chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(animDuration),
        label = "option_chip_border"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(animDuration),
        label = "option_chip_fg"
    )

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = onClick
            ),
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showCheckmark && selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = textStyle,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun cadenceOutlinedTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f),
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
)

/**
 * Compact trailing actions for program and exercise title fields:
 * provides an explicit "Aa" Title Case formatter plus an optional clear action.
 */
@Composable
fun TitleTextFieldTrailingActions(
    text: String,
    onApplyTitleCase: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    if (text.isEmpty()) return
    val hasLetters = text.any { it.isLetter() }
    val isFormatted = Formatters.isTitleCaseFormatted(text)

    Row(
        modifier = Modifier.padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (hasLetters) {
            Surface(
                modifier = Modifier
                    .defaultMinSize(minWidth = 40.dp, minHeight = 36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(onClick = onApplyTitleCase)
                    .semantics { contentDescription = "Format title case" }
                    .testTag("title_case_format_button"),
                color = if (isFormatted) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                shape = RoundedCornerShape(9.dp),
                border = if (!isFormatted) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                } else null
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Aa",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isFormatted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }
        }

        if (onClear != null) {
            IconButton(
                onClick = onClear,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear text",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
