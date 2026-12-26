package com.example.ui.workout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.domain.WorkoutCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

private const val FLIP_EXIT_DURATION_MS = 400
private const val PROMOTION_SETTLE_DURATION_MS = 380
private val SmoothFlipEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

internal enum class DeckMotionMode {
    IDLE,
    THROW_NEXT,
    PULL_PREVIOUS
}

@Immutable
data class DeckLayerVisualState(
    val isTopCard: Boolean,
    val layerOffsetFromTop: Int,
    val isExiting: Boolean = false
)

@Stable
internal class ExitingDeckCard(
    val exitId: Long,
    val cardIndex: Int,
    val card: WorkoutCard,
    val startX: Float,
    val startY: Float,
    val exitX: Float,
    val exitY: Float,
    val startFlipDeg: Float,
    val targetFlipDeg: Float,
    val progress: Animatable<Float, AnimationVector1D>,
    val deckWidthPx: Float,
    val deckHeightPx: Float
)

@Stable
class WorkoutDeckState(initialIndex: Int) {
    var displayedIndex by mutableIntStateOf(initialIndex)
        internal set

    internal var motionMode by mutableStateOf(DeckMotionMode.IDLE)
    internal var overrideIncomingIndex by mutableStateOf<Int?>(null)
    internal var pendingCommittedIndex by mutableStateOf<Int?>(null)
    internal var isUserDragging by mutableStateOf(false)

    // Synchronous 1:1 pointer tracking coordinates (updated with 0 coroutines inside awaitPointerEventScope)
    internal var liveDragX by mutableFloatStateOf(0f)
    internal var liveDragY by mutableFloatStateOf(0f)

    // Independent X and Y Animatables for interruptible 2D spring settle/return physics
    internal val throwOffsetX = Animatable(0f)
    internal val throwOffsetY = Animatable(0f)

    // Smooth non-blocking promotion from Layer +1 pose -> Layer 0 upright pose (~380ms)
    internal val layerPromotionProgress = Animatable(1f)
    internal var promotionJob: Job? = null

    // Overlapping cards currently executing their independent 3D flip-exit animation
    internal val exitingCards = mutableStateListOf<ExitingDeckCard>()
    internal var nextExitId = 1L

    // For PULL_PREVIOUS (when user navigates back via Previous / Stepper Pill)
    internal val pullProgress = Animatable(0f)

    // For programmatic Next / Complete Set button transitions
    internal var programmaticExitFlipDeg by mutableFloatStateOf(-108f)

    internal fun currentOffsetX(): Float = if (isUserDragging) liveDragX else throwOffsetX.value
    internal fun currentOffsetY(): Float = if (isUserDragging) liveDragY else throwOffsetY.value

    internal suspend fun settleToIdle() {
        motionMode = DeckMotionMode.IDLE
        overrideIncomingIndex = null
        isUserDragging = false
        liveDragX = 0f
        liveDragY = 0f
        throwOffsetX.snapTo(0f)
        throwOffsetY.snapTo(0f)
        pullProgress.snapTo(0f)
        layerPromotionProgress.snapTo(1f)
    }

    internal suspend fun animateToTarget(
        targetIndex: Int,
        deckWidthPx: Float,
        deckHeightPx: Float,
        cards: List<WorkoutCard>,
        reducedMotion: Boolean
    ) {
        if (targetIndex == displayedIndex) {
            if (motionMode != DeckMotionMode.IDLE ||
                throwOffsetX.value != 0f ||
                throwOffsetY.value != 0f ||
                pullProgress.value != 0f
            ) {
                if (reducedMotion) {
                    settleToIdle()
                } else {
                    when (motionMode) {
                        DeckMotionMode.THROW_NEXT -> {
                            coroutineScope {
                                launch {
                                    throwOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                                launch {
                                    throwOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        }
                        DeckMotionMode.PULL_PREVIOUS -> {
                            pullProgress.animateTo(
                                targetValue = 0f,
                                animationSpec = tween(
                                    durationMillis = PROMOTION_SETTLE_DURATION_MS,
                                    easing = SmoothFlipEasing
                                )
                            )
                        }
                        DeckMotionMode.IDLE -> Unit
                    }
                    settleToIdle()
                }
            }
            return
        }

        if (reducedMotion) {
            displayedIndex = targetIndex
            settleToIdle()
            return
        }

        if (targetIndex > displayedIndex) {
            // Spawn a non-blocking 3D flip exiting card so programmatic Complete Set & Next feel identical to throws
            val fromIdx = displayedIndex.coerceIn(0, cards.lastIndex)
            val departingCard = cards[fromIdx]
            val exitDistance = hypot(deckWidthPx, deckHeightPx) * 0.92f
            val exiting = ExitingDeckCard(
                exitId = nextExitId++,
                cardIndex = fromIdx,
                card = departingCard,
                startX = 0f,
                startY = 0f,
                exitX = -exitDistance * 0.85f,
                exitY = -exitDistance * 0.12f,
                startFlipDeg = 0f,
                targetFlipDeg = programmaticExitFlipDeg,
                progress = Animatable(0f),
                deckWidthPx = deckWidthPx,
                deckHeightPx = deckHeightPx
            )
            while (exitingCards.size >= 4) {
                exitingCards.removeAt(0)
            }
            exitingCards.add(exiting)

            displayedIndex = targetIndex
            throwOffsetX.snapTo(0f)
            throwOffsetY.snapTo(0f)
            pullProgress.snapTo(0f)
            motionMode = DeckMotionMode.IDLE
            overrideIncomingIndex = null

            coroutineScope {
                launch {
                    layerPromotionProgress.snapTo(0f)
                    layerPromotionProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                launch {
                    try {
                        exiting.progress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = FLIP_EXIT_DURATION_MS,
                                easing = SmoothFlipEasing
                            )
                        )
                    } finally {
                        exitingCards.remove(exiting)
                    }
                }
            }
        } else {
            overrideIncomingIndex = targetIndex
            motionMode = DeckMotionMode.PULL_PREVIOUS
            if (pullProgress.value <= 0f) {
                pullProgress.snapTo(0f)
            }
            pullProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = PROMOTION_SETTLE_DURATION_MS,
                    easing = SmoothFlipEasing
                )
            )
            displayedIndex = targetIndex
            settleToIdle()
        }
    }
}

@Composable
fun rememberWorkoutDeckState(initialIndex: Int): WorkoutDeckState {
    return remember { WorkoutDeckState(initialIndex = initialIndex.coerceAtLeast(0)) }
}

/**
 * High-performance 4-layer organic Workout Zone card deck with:
 * - Free-direction 2D finger tracking in the draw phase (`graphicsLayer {}`)
 * - Controlled 3D Y-axis flip exit (~400ms SmoothFlipEasing) with perspective stability
 * - Non-blocking consecutive throws (next card is interactive on the very next frame)
 * - Immediate completion callbacks on throw (`onCardThrown` / `onFinalCardThrown`)
 */
@Composable
fun StackedWorkoutCardDeck(
    cards: List<WorkoutCard>,
    currentIndex: Int,
    deckState: WorkoutDeckState,
    reducedMotion: Boolean,
    onIndexCommitted: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCardThrown: ((thrownIndex: Int, thrownCard: WorkoutCard, nextIndex: Int) -> Unit)? = null,
    onFinalCardThrown: ((finalIndex: Int, finalCard: WorkoutCard) -> Unit)? = null,
    cardContent: @Composable (cardIndex: Int, card: WorkoutCard, layerState: DeckLayerVisualState) -> Unit
) {
    if (cards.isEmpty()) return

    val clampedTarget = currentIndex.coerceIn(0, cards.lastIndex)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val densityValue = density.density
    val latestOnIndexCommitted by rememberUpdatedState(onIndexCommitted)
    val latestOnCardThrown by rememberUpdatedState(onCardThrown)
    val latestOnFinalCardThrown by rememberUpdatedState(onFinalCardThrown)
    val latestCards by rememberUpdatedState(cards)

    LaunchedEffect(cards.size) {
        if (deckState.displayedIndex > cards.lastIndex) {
            deckState.displayedIndex = cards.lastIndex
            deckState.settleToIdle()
        }
    }

    if (reducedMotion) {
        LaunchedEffect(clampedTarget) {
            deckState.exitingCards.clear()
            deckState.displayedIndex = clampedTarget
            deckState.settleToIdle()
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp)
                .testTag("workout_card_deck"),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = clampedTarget,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "reduced_motion_card_swap",
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
            ) { idx ->
                val safeIdx = idx.coerceIn(0, cards.lastIndex)
                cardContent(safeIdx, cards[safeIdx], DeckLayerVisualState(isTopCard = true, layerOffsetFromTop = 0))
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 44.dp)
            .testTag("workout_card_deck"),
        contentAlignment = Alignment.TopCenter
    ) {
        val deckWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(320f) }
        val deckHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(360f) }
        val exitDistancePx = hypot(deckWidthPx, deckHeightPx) * 1.16f
        val promotionRadius = (min(deckWidthPx, deckHeightPx) * 0.48f).coerceAtLeast(160f)
        val stableCameraDist = 14f * densityValue

        // Trigger smooth 3D flip animation when external state changes currentIndex
        LaunchedEffect(clampedTarget, deckWidthPx, cards.size) {
            val pending = deckState.pendingCommittedIndex
            if (pending != null) {
                if (clampedTarget == pending) {
                    deckState.pendingCommittedIndex = null
                }
                return@LaunchedEffect
            }
            if (!deckState.isUserDragging && deckState.displayedIndex != clampedTarget) {
                deckState.animateToTarget(
                    targetIndex = clampedTarget,
                    deckWidthPx = deckWidthPx,
                    deckHeightPx = deckHeightPx,
                    cards = latestCards,
                    reducedMotion = false
                )
            }
        }

        val activeIdx = deckState.displayedIndex.coerceIn(0, cards.lastIndex)
        val hasNext = activeIdx < cards.lastIndex

        var returnJob by remember { mutableStateOf<Job?>(null) }

        val gestureModifier = Modifier
            .fillMaxSize()
            .widthIn(max = 620.dp)
            .pointerInput(deckWidthPx, deckHeightPx) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    var activePointerId = down.id
                    var totalDx = 0f
                    var totalDy = 0f
                    var dragStarted = false
                    var dragCancelled = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                                ?: event.changes.firstOrNull { it.pressed }?.also { activePointerId = it.id }
                                ?: break

                            if (change.changedToUpIgnoreConsumed()) {
                                break
                            }

                            if (change.isConsumed) {
                                dragCancelled = true
                                break
                            }

                            val delta = change.positionChange()
                            if (!dragStarted) {
                                totalDx += delta.x
                                totalDy += delta.y
                                if (hypot(totalDx, totalDy) >= touchSlop) {
                                    dragStarted = true
                                    change.consume()
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)

                                    // Interrupt any in-flight return or promotion animation immediately
                                    returnJob?.cancel()
                                    returnJob = null
                                    deckState.promotionJob?.cancel()
                                    deckState.promotionJob = null

                                    deckState.liveDragX = deckState.throwOffsetX.value + totalDx
                                    deckState.liveDragY = deckState.throwOffsetY.value + totalDy
                                    deckState.isUserDragging = true
                                    deckState.motionMode = DeckMotionMode.THROW_NEXT
                                    deckState.overrideIncomingIndex = null
                                }
                            } else {
                                change.consume()
                                if (delta != Offset.Zero) {
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    deckState.liveDragX += delta.x
                                    deckState.liveDragY += delta.y
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        dragCancelled = true
                    }

                    if (!dragStarted) {
                        deckState.isUserDragging = false
                        return@awaitEachGesture
                    }

                    val releaseVelocity = if (dragCancelled) {
                        androidx.compose.ui.unit.Velocity.Zero
                    } else {
                        velocityTracker.calculateVelocity()
                    }

                    val currentCards = latestCards
                    if (currentCards.isEmpty()) {
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { deckState.settleToIdle() }
                        return@awaitEachGesture
                    }

                    val idxNow = deckState.displayedIndex.coerceIn(0, currentCards.lastIndex)
                    val canGoNext = idxNow < currentCards.lastIndex
                    val releaseX = deckState.liveDragX
                    val releaseY = deckState.liveDragY
                    val releaseFlipDeg = computeCardDragFlipDeg(releaseX, deckWidthPx)

                    val decision = if (dragCancelled) {
                        DeckThrowDecision.ReturnToCenter
                    } else {
                        evaluateFreeDirectionThrow(
                            offsetX = releaseX,
                            offsetY = releaseY,
                            velocityX = releaseVelocity.x,
                            velocityY = releaseVelocity.y,
                            deckWidthPx = deckWidthPx,
                            deckHeightPx = deckHeightPx,
                            hasNext = canGoNext
                        )
                    }

                    when (decision) {
                        is DeckThrowDecision.CommitThrow -> {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                            val thrownCard = currentCards[idxNow]
                            val exiting = ExitingDeckCard(
                                exitId = deckState.nextExitId++,
                                cardIndex = idxNow,
                                card = thrownCard,
                                startX = releaseX,
                                startY = releaseY,
                                exitX = decision.exitX,
                                exitY = decision.exitY,
                                startFlipDeg = releaseFlipDeg,
                                targetFlipDeg = decision.flipTargetDeg,
                                progress = Animatable(0f),
                                deckWidthPx = deckWidthPx,
                                deckHeightPx = deckHeightPx
                            )
                            while (deckState.exitingCards.size >= 4) {
                                deckState.exitingCards.removeAt(0)
                            }
                            deckState.exitingCards.add(exiting)

                            val releaseProgress = (hypot(releaseX, releaseY) / promotionRadius).coerceIn(0f, 1f)

                            // Immediately advance displayedIndex so the next card is interactive on the very next frame
                            val nextIdx = (idxNow + 1).coerceIn(0, currentCards.lastIndex)
                            deckState.liveDragX = 0f
                            deckState.liveDragY = 0f
                            deckState.isUserDragging = false
                            deckState.displayedIndex = nextIdx
                            deckState.pendingCommittedIndex = nextIdx
                            deckState.motionMode = DeckMotionMode.IDLE
                            deckState.overrideIncomingIndex = null

                            val thrownHandler = latestOnCardThrown
                            if (thrownHandler != null) {
                                thrownHandler(idxNow, thrownCard, nextIdx)
                            } else {
                                latestOnIndexCommitted(nextIdx)
                            }

                            // Smooth non-blocking Layer +1 -> Layer 0 promotion (~380ms)
                            deckState.promotionJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                deckState.throwOffsetX.snapTo(0f)
                                deckState.throwOffsetY.snapTo(0f)
                                deckState.pullProgress.snapTo(0f)
                                if (releaseProgress < 0.99f) {
                                    deckState.layerPromotionProgress.snapTo(releaseProgress)
                                    deckState.layerPromotionProgress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                } else {
                                    deckState.layerPromotionProgress.snapTo(1f)
                                }
                            }

                            // Controlled 400ms 3D throw + Y-axis flip exit animation (never blocks next gesture)
                            scope.launch {
                                try {
                                    exiting.progress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(
                                            durationMillis = FLIP_EXIT_DURATION_MS,
                                            easing = SmoothFlipEasing
                                        )
                                    )
                                } finally {
                                    deckState.exitingCards.remove(exiting)
                                }
                            }
                        }

                        DeckThrowDecision.ReturnToCenter -> {
                            // If user deliberately threw the final card, still complete it while rubber-banding back!
                            if (!canGoNext && !dragCancelled && isDeliberateFinalCardThrow(
                                    offsetX = releaseX,
                                    offsetY = releaseY,
                                    velocityX = releaseVelocity.x,
                                    velocityY = releaseVelocity.y,
                                    deckWidthPx = deckWidthPx,
                                    deckHeightPx = deckHeightPx
                                )
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnFinalCardThrown?.invoke(idxNow, currentCards[idxNow])
                            }

                            val speed = hypot(releaseVelocity.x, releaseVelocity.y)
                            val returnDamping = if (speed > 550f) 0.82f else Spring.DampingRatioNoBouncy
                            returnJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                deckState.throwOffsetX.snapTo(releaseX)
                                deckState.throwOffsetY.snapTo(releaseY)
                                deckState.isUserDragging = false
                                deckState.liveDragX = 0f
                                deckState.liveDragY = 0f
                                coroutineScope {
                                    launch {
                                        deckState.throwOffsetX.animateTo(
                                            targetValue = 0f,
                                            initialVelocity = releaseVelocity.x,
                                            animationSpec = spring(
                                                dampingRatio = returnDamping,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                    launch {
                                        deckState.throwOffsetY.animateTo(
                                            targetValue = 0f,
                                            initialVelocity = releaseVelocity.y,
                                            animationSpec = spring(
                                                dampingRatio = returnDamping,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                                deckState.settleToIdle()
                            }
                        }
                    }
                }
            }

        Box(modifier = gestureModifier) {
            val motionMode = deckState.motionMode
            val overrideIdx = deckState.overrideIncomingIndex

            val nextIdx1 = (overrideIdx?.takeIf { motionMode == DeckMotionMode.THROW_NEXT }
                ?: (activeIdx + 1)).takeIf { it in cards.indices && it > activeIdx }
            val nextIdx2 = nextIdx1?.plus(1)?.takeIf { it in cards.indices }
            val nextIdx3 = nextIdx2?.plus(1)?.takeIf { it in cards.indices }

            val incomingPrevIdx = if (motionMode == DeckMotionMode.PULL_PREVIOUS) {
                (overrideIdx?.takeIf { it < activeIdx } ?: (activeIdx - 1))
                    .takeIf { it in cards.indices && it < activeIdx }
            } else {
                null
            }

            // LAYER +3 (deepest resting card — lightweight non-interactive)
            if (nextIdx3 != null) {
                val card3 = cards[nextIdx3]
                key(card3.stableKey) {
                    DeckLayerWrapper(
                        isInteractive = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1f)
                            .graphicsLayer {
                                val effectiveDepth = when (deckState.motionMode) {
                                    DeckMotionMode.THROW_NEXT -> {
                                        val tp = if (hasNext) {
                                            (hypot(deckState.currentOffsetX(), deckState.currentOffsetY()) / promotionRadius).coerceIn(0f, 1f)
                                        } else 0f
                                        3f - tp
                                    }
                                    DeckMotionMode.PULL_PREVIOUS -> 3f + deckState.pullProgress.value.coerceIn(0f, 1f)
                                    DeckMotionMode.IDLE -> 4f - deckState.layerPromotionProgress.value.coerceIn(0f, 1f)
                                }
                                val pose = interpolateOrganicPose(card3.stableKey, effectiveDepth)
                                transformOrigin = TransformOrigin(0.5f, 0.92f)
                                translationX = pose.offsetXDp.dp.toPx()
                                translationY = pose.offsetYDp.dp.toPx()
                                rotationZ = pose.rotationDeg
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                            }
                    ) {
                        cardContent(
                            nextIdx3,
                            card3,
                            DeckLayerVisualState(isTopCard = false, layerOffsetFromTop = 3)
                        )
                    }
                }
            }

            // LAYER +2 (middle underlying card)
            if (nextIdx2 != null) {
                val card2 = cards[nextIdx2]
                key(card2.stableKey) {
                    DeckLayerWrapper(
                        isInteractive = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2f)
                            .graphicsLayer {
                                val effectiveDepth = when (deckState.motionMode) {
                                    DeckMotionMode.THROW_NEXT -> {
                                        val tp = if (hasNext) {
                                            (hypot(deckState.currentOffsetX(), deckState.currentOffsetY()) / promotionRadius).coerceIn(0f, 1f)
                                        } else 0f
                                        2f - tp
                                    }
                                    DeckMotionMode.PULL_PREVIOUS -> 2f + deckState.pullProgress.value.coerceIn(0f, 1f)
                                    DeckMotionMode.IDLE -> 3f - deckState.layerPromotionProgress.value.coerceIn(0f, 1f)
                                }
                                val pose = interpolateOrganicPose(card2.stableKey, effectiveDepth)
                                transformOrigin = TransformOrigin(0.5f, 0.92f)
                                translationX = pose.offsetXDp.dp.toPx()
                                translationY = pose.offsetYDp.dp.toPx()
                                rotationZ = pose.rotationDeg
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                            }
                    ) {
                        cardContent(
                            nextIdx2,
                            card2,
                            DeckLayerVisualState(isTopCard = false, layerOffsetFromTop = 2)
                        )
                    }
                }
            }

            // LAYER +1 (next upcoming card directly beneath Layer 0, promoting smoothly)
            if (nextIdx1 != null) {
                val card1 = cards[nextIdx1]
                key(card1.stableKey) {
                    DeckLayerWrapper(
                        isInteractive = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(3f)
                            .graphicsLayer {
                                val effectiveDepth = when (deckState.motionMode) {
                                    DeckMotionMode.THROW_NEXT -> {
                                        val tp = if (hasNext) {
                                            (hypot(deckState.currentOffsetX(), deckState.currentOffsetY()) / promotionRadius).coerceIn(0f, 1f)
                                        } else 0f
                                        1f - tp
                                    }
                                    DeckMotionMode.PULL_PREVIOUS -> 1f + deckState.pullProgress.value.coerceIn(0f, 1f)
                                    DeckMotionMode.IDLE -> 2f - deckState.layerPromotionProgress.value.coerceIn(0f, 1f)
                                }
                                val pose = interpolateOrganicPose(card1.stableKey, effectiveDepth)
                                transformOrigin = TransformOrigin(0.5f, 0.92f)
                                translationX = pose.offsetXDp.dp.toPx()
                                translationY = pose.offsetYDp.dp.toPx()
                                rotationZ = pose.rotationDeg
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                            }
                    ) {
                        cardContent(
                            nextIdx1,
                            card1,
                            DeckLayerVisualState(isTopCard = false, layerOffsetFromTop = 1)
                        )
                    }
                }
            }

            // LAYER 0 (active top card — 1:1 2D tracking + subtle 3D perspective lean)
            val activeCard = cards[activeIdx]
            key(activeCard.stableKey) {
                DeckLayerWrapper(
                    isInteractive = incomingPrevIdx == null,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(4f)
                        .graphicsLayer {
                            cameraDistance = stableCameraDist
                            if (deckState.motionMode == DeckMotionMode.PULL_PREVIOUS) {
                                val pull = deckState.pullProgress.value.coerceIn(0f, 1f)
                                val pullPose = interpolateOrganicPose(activeCard.stableKey, pull)
                                transformOrigin = TransformOrigin(0.5f, 0.92f)
                                translationX = pullPose.offsetXDp.dp.toPx()
                                translationY = pullPose.offsetYDp.dp.toPx()
                                scaleX = pullPose.scale
                                scaleY = pullPose.scale
                                rotationZ = pullPose.rotationDeg
                                alpha = pullPose.alpha
                            } else {
                                val rawThrowX = deckState.currentOffsetX()
                                val rawThrowY = deckState.currentOffsetY()
                                val promo = deckState.layerPromotionProgress.value.coerceIn(0f, 1f)

                                val visualThrowX = if (!hasNext) {
                                    val sign = if (rawThrowX >= 0f) 1f else -1f
                                    sign * appleRubberBand(abs(rawThrowX), deckWidthPx, 0.34f)
                                } else {
                                    rawThrowX
                                }
                                val visualThrowY = if (!hasNext) {
                                    val sign = if (rawThrowY >= 0f) 1f else -1f
                                    sign * appleRubberBand(abs(rawThrowY), deckHeightPx, 0.34f)
                                } else {
                                    rawThrowY
                                }

                                if (promo < 0.999f && !deckState.isUserDragging) {
                                    val pose = interpolateOrganicPose(activeCard.stableKey, 1f - promo)
                                    transformOrigin = TransformOrigin(0.5f, 0.54f)
                                    translationX = visualThrowX + pose.offsetXDp.dp.toPx()
                                    translationY = visualThrowY + pose.offsetYDp.dp.toPx()
                                    scaleX = pose.scale
                                    scaleY = pose.scale
                                    rotationZ = pose.rotationDeg +
                                        computeCardDragRotationDeg(visualThrowX, visualThrowY, deckWidthPx, deckHeightPx)
                                    rotationY = computeCardDragFlipDeg(visualThrowX, deckWidthPx)
                                    alpha = pose.alpha
                                } else {
                                    transformOrigin = TransformOrigin(0.5f, 0.54f)
                                    translationX = visualThrowX
                                    translationY = visualThrowY
                                    rotationZ = computeCardDragRotationDeg(visualThrowX, visualThrowY, deckWidthPx, deckHeightPx)
                                    rotationY = computeCardDragFlipDeg(visualThrowX, deckWidthPx)
                                }
                            }
                        }
                ) {
                    cardContent(
                        activeIdx,
                        activeCard,
                        DeckLayerVisualState(isTopCard = incomingPrevIdx == null, layerOffsetFromTop = 0)
                    )
                }
            }

            // INCOMING PREVIOUS LAYER (triggered by Previous button or earlier Stepper Pill)
            if (incomingPrevIdx != null) {
                val prevCard = cards[incomingPrevIdx]
                key(prevCard.stableKey) {
                    DeckLayerWrapper(
                        isInteractive = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(5f)
                            .graphicsLayer {
                                cameraDistance = stableCameraDist
                                val pull = deckState.pullProgress.value.coerceIn(0f, 1f)
                                val incomingX = -exitDistancePx * 0.65f * (1f - pull)
                                val incomingRotZ = -8f * (1f - pull)
                                val incomingRotY = -65f * (1f - pull)
                                val incomingY = abs(incomingX) * 0.04f
                                transformOrigin = TransformOrigin(0.5f, 0.54f)
                                translationX = incomingX
                                translationY = incomingY
                                rotationZ = incomingRotZ
                                rotationY = incomingRotY
                                alpha = (pull * 1.4f).coerceIn(0f, 1f)
                            }
                    ) {
                        cardContent(
                            incomingPrevIdx,
                            prevCard,
                            DeckLayerVisualState(isTopCard = true, layerOffsetFromTop = 0)
                        )
                    }
                }
            }

            // EXITING OVERLAY CARDS (independent 400ms 3D throw + flip — never blocks next card!)
            deckState.exitingCards.forEachIndexed { stackOrder, exiting ->
                key(exiting.exitId) {
                    DeckLayerWrapper(
                        isInteractive = false,
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(6f + stackOrder * 0.01f)
                            .graphicsLayer {
                                cameraDistance = stableCameraDist
                                val t = exiting.progress.value.coerceIn(0f, 1f)
                                val tx = lerpFloat(exiting.startX, exiting.exitX, t)
                                val ty = lerpFloat(exiting.startY, exiting.exitY, t)
                                val rotY = lerpFloat(exiting.startFlipDeg, exiting.targetFlipDeg, t)
                                val scale = lerpFloat(1f, 0.92f, t)
                                // Stay crisp through the 3D flip and fade smoothly only during the final 30%
                                val exitAlpha = if (t < 0.70f) 1f else (1f - (t - 0.70f) / 0.30f).coerceIn(0f, 1f)

                                transformOrigin = TransformOrigin(0.5f, 0.54f)
                                translationX = tx
                                translationY = ty
                                scaleX = scale
                                scaleY = scale
                                rotationZ = computeCardDragRotationDeg(
                                    tx,
                                    ty,
                                    exiting.deckWidthPx,
                                    exiting.deckHeightPx
                                )
                                rotationY = rotY
                                alpha = exitAlpha
                            }
                    ) {
                        cardContent(
                            exiting.cardIndex,
                            exiting.card,
                            DeckLayerVisualState(isTopCard = false, layerOffsetFromTop = 0, isExiting = true)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckLayerWrapper(
    isInteractive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = if (isInteractive) {
            modifier
        } else {
            modifier
                .focusProperties { canFocus = false }
                .clearAndSetSemantics {}
        }
    ) {
        content()
        if (!isInteractive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    }
            )
        }
    }
}
