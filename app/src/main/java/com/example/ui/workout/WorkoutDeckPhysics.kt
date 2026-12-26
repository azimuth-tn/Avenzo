package com.example.ui.workout

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min

sealed interface DeckThrowDecision {
    data class CommitThrow(
        val exitX: Float,
        val exitY: Float,
        val dirX: Float,
        val dirY: Float,
        val flipTargetDeg: Float
    ) : DeckThrowDecision

    data object ReturnToCenter : DeckThrowDecision
}

data class OrganicDeckPose(
    val offsetXDp: Float,
    val offsetYDp: Float,
    val rotationDeg: Float,
    val scale: Float,
    val alpha: Float
)

/**
 * Apple Designing Fluid Interfaces exponential momentum projection:
 * `(initialVelocity / 1000f) * d / (1f - d)`
 */
fun projectMomentumPx(
    velocityPxPerSec: Float,
    decelerationRate: Float = 0.995f
): Float = (velocityPxPerSec / 1000f) * decelerationRate / (1f - decelerationRate)

/**
 * Apple progressive rubber-band boundary curve.
 */
fun appleRubberBand(
    overshoot: Float,
    dimension: Float,
    constant: Float = 0.34f
): Float {
    if (dimension <= 0f) return 0f
    return (overshoot * dimension * constant) / (dimension + constant * abs(overshoot))
}

/**
 * Evaluates a free-direction 2D finger drag/flick in any direction (Left, Right, Up, Down, Diagonal).
 * Always projects momentum along the user's actual gesture trajectory and throws off-screen
 * with a controlled 3D flip direction matching the gesture.
 */
fun evaluateFreeDirectionThrow(
    offsetX: Float,
    offsetY: Float,
    velocityX: Float,
    velocityY: Float,
    deckWidthPx: Float,
    deckHeightPx: Float,
    hasNext: Boolean
): DeckThrowDecision {
    if (!hasNext) return DeckThrowDecision.ReturnToCenter

    val w = deckWidthPx.coerceAtLeast(320f)
    val h = deckHeightPx.coerceAtLeast(360f)
    val minDim = min(w, h)

    val projectedX = offsetX + projectMomentumPx(velocityX, 0.995f)
    val projectedY = offsetY + projectMomentumPx(velocityY, 0.995f)

    val dragDistance = hypot(offsetX, offsetY)
    val projectedDistance = hypot(projectedX, projectedY)
    val releaseSpeed = hypot(velocityX, velocityY)

    val commitProjectedRadius = minDim * 0.25f
    val commitDirectRadius = minDim * 0.31f

    val shouldCommit =
        (projectedDistance >= commitProjectedRadius && (dragDistance >= minDim * 0.065f || releaseSpeed >= 320f)) ||
            dragDistance >= commitDirectRadius

    if (!shouldCommit) {
        return DeckThrowDecision.ReturnToCenter
    }

    val useProjectedTrajectory = projectedDistance > 24f && (
        (offsetX * projectedX + offsetY * projectedY) >= 0f || releaseSpeed >= 500f
        )
    val rawDirX = if (useProjectedTrajectory) projectedX else offsetX
    val rawDirY = if (useProjectedTrajectory) projectedY else offsetY
    val rawLen = hypot(rawDirX, rawDirY).coerceAtLeast(1f)

    val dirX = rawDirX / rawLen
    val dirY = rawDirY / rawLen

    val exitDistance = hypot(w, h) * 1.16f
    // Controlled 3D Y-axis rotation matching throw side (never flips backwards randomly)
    val flipSign = when {
        abs(dirX) >= 0.15f -> if (dirX >= 0f) 1f else -1f
        offsetX >= 0f -> 1f
        else -> -1f
    }
    return DeckThrowDecision.CommitThrow(
        exitX = dirX * exitDistance,
        exitY = dirY * exitDistance,
        dirX = dirX,
        dirY = dirY,
        flipTargetDeg = flipSign * 108f
    )
}

/**
 * Checks whether a gesture on the final card exceeded the deliberate throw threshold
 * (used to complete the final set card cleanly while rubber-banding back in place).
 */
fun isDeliberateFinalCardThrow(
    offsetX: Float,
    offsetY: Float,
    velocityX: Float,
    velocityY: Float,
    deckWidthPx: Float,
    deckHeightPx: Float
): Boolean {
    return evaluateFreeDirectionThrow(
        offsetX = offsetX,
        offsetY = offsetY,
        velocityX = velocityX,
        velocityY = velocityY,
        deckWidthPx = deckWidthPx,
        deckHeightPx = deckHeightPx,
        hasNext = true
    ) is DeckThrowDecision.CommitThrow
}

/**
 * Subtle, physical card tilt during 2D dragging that reacts naturally to lateral
 * and vertical/diagonal movement.
 */
fun computeCardDragRotationDeg(
    offsetX: Float,
    offsetY: Float,
    deckWidthPx: Float,
    deckHeightPx: Float
): Float {
    val w = deckWidthPx.coerceAtLeast(320f)
    val h = deckHeightPx.coerceAtLeast(360f)
    val lateralTilt = (offsetX / w) * 8.5f
    val verticalSign = if (offsetX >= 0f) 1f else -1f
    val diagonalLift = (offsetY / h) * 2.1f * verticalSign
    return (lateralTilt + diagonalLift).coerceIn(-12.5f, 12.5f)
}

/**
 * Subtle 3D Y-axis perspective lean during dragging so the transition into the
 * controlled 3D exit flip feels seamless with zero sudden jumps.
 */
fun computeCardDragFlipDeg(
    offsetX: Float,
    deckWidthPx: Float
): Float {
    val w = deckWidthPx.coerceAtLeast(320f)
    return ((offsetX / w) * 16f).coerceIn(-18f, 18f)
}

/**
 * Computes a deterministic, organic resting pose for a card at stack depth [slotDepth] (1, 2, 3...)
 * beneath the active upright card (0).
 */
fun organicRestingPoseForSlot(
    stableKey: String,
    slotDepth: Int
): OrganicDeckPose {
    if (slotDepth <= 0) {
        return ZERO_DECK_POSE
    }

    val hash = stableKey.hashCode()
    val u1 = ((hash ushr 1) and 0xFF) / 255f
    val u2 = ((hash ushr 9) and 0xFF) / 255f
    val u3 = ((hash ushr 17) and 0xFF) / 255f

    val baseSignX = if ((hash and 1) == 0) 1f else -1f
    val baseSignRot = if (((hash ushr 3) and 1) == 0) 1f else -1f

    val slotSignX = when (slotDepth % 3) {
        1 -> baseSignX
        2 -> -baseSignX
        else -> if (u1 > 0.5f) baseSignX else -baseSignX
    }
    val slotSignRot = when (slotDepth % 3) {
        1 -> baseSignRot
        2 -> -baseSignRot
        else -> if (u2 > 0.45f) baseSignRot else -baseSignRot
    }

    val xMag = when (slotDepth) {
        1 -> 4.0f + u1 * 3.8f
        2 -> 5.5f + (1f - u2) * 4.8f
        else -> 4.5f + u3 * 6.5f
    }
    val rotMag = when (slotDepth) {
        1 -> 1.1f + u2 * 1.1f
        2 -> 1.6f + u1 * 1.3f
        else -> 1.4f + (1f - u3) * 1.9f
    }
    val yVariance = (u3 - 0.5f) * 3.2f
    val yBase = when (slotDepth) {
        1 -> 12.0f + yVariance
        2 -> 23.0f - yVariance * 0.8f
        3 -> 33.5f + yVariance
        else -> 42.0f
    }

    val scale = when (slotDepth) {
        1 -> 0.964f
        2 -> 0.928f
        3 -> 0.892f
        else -> 0.860f
    }
    val alpha = when (slotDepth) {
        1 -> 0.965f
        2 -> 0.90f
        3 -> 0.81f
        else -> 0f
    }

    return OrganicDeckPose(
        offsetXDp = slotSignX * xMag,
        offsetYDp = yBase,
        rotationDeg = slotSignRot * rotMag,
        scale = scale,
        alpha = alpha
    )
}

private val ZERO_DECK_POSE = OrganicDeckPose(
    offsetXDp = 0f,
    offsetYDp = 0f,
    rotationDeg = 0f,
    scale = 1.0f,
    alpha = 1.0f
)

fun interpolateOrganicPose(
    stableKey: String,
    effectiveDepth: Float
): OrganicDeckPose {
    val clamped = effectiveDepth.coerceAtLeast(0f)
    if (clamped <= 0.0001f) return ZERO_DECK_POSE
    val lowSlot = floor(clamped).toInt()
    val highSlot = ceil(clamped).toInt()
    val frac = clamped - lowSlot

    val lowPose = organicRestingPoseForSlot(stableKey, lowSlot)
    if (lowSlot == highSlot || frac <= 0.0001f) return lowPose
    val highPose = organicRestingPoseForSlot(stableKey, highSlot)

    return OrganicDeckPose(
        offsetXDp = lerpFloat(lowPose.offsetXDp, highPose.offsetXDp, frac),
        offsetYDp = lerpFloat(lowPose.offsetYDp, highPose.offsetYDp, frac),
        rotationDeg = lerpFloat(lowPose.rotationDeg, highPose.rotationDeg, frac),
        scale = lerpFloat(lowPose.scale, highPose.scale, frac),
        alpha = lerpFloat(lowPose.alpha, highPose.alpha, frac)
    )
}

internal fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
