package com.example.ui.editor

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.domain.Formatters
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSequenceItem
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.NumericTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Shared top-level sequence block representation reused by both the normal
 * Program Editor and the compact mini sequence editor in Create While Training.
 */
sealed interface EditorDisplayBlock {
    val blockKey: String
    val startIndex: Int
    val endIndex: Int
    val sequenceKeys: List<String>

    data class SingleExercise(
        override val startIndex: Int,
        val exercise: ProgramExerciseItem
    ) : EditorDisplayBlock {
        override val blockKey: String get() = "ex_${exercise.id}"
        override val endIndex: Int get() = startIndex
        override val sequenceKeys: List<String> get() = listOf("ex_${exercise.id}")
    }

    data class SupersetBlock(
        override val startIndex: Int,
        override val endIndex: Int,
        val groupId: String,
        val exercises: List<ProgramExerciseItem>
    ) : EditorDisplayBlock {
        override val blockKey: String get() = "ss_$groupId"
        override val sequenceKeys: List<String> get() = exercises.map { "ex_${it.id}" }
    }

    data class RestBlock(
        override val startIndex: Int,
        val restItem: ProgramRestItem
    ) : EditorDisplayBlock {
        override val blockKey: String get() = "rest_${restItem.id}"
        override val endIndex: Int get() = startIndex
        override val sequenceKeys: List<String> get() = listOf("rest_${restItem.id}")
    }
}

fun buildDisplayBlocks(sequence: List<ProgramSequenceItem>): List<EditorDisplayBlock> {
    val blocks = mutableListOf<EditorDisplayBlock>()
    var i = 0
    while (i < sequence.size) {
        when (val item = sequence[i]) {
            is ProgramSequenceItem.RestItem -> {
                blocks.add(EditorDisplayBlock.RestBlock(i, item.rest))
                i++
            }

            is ProgramSequenceItem.ExerciseItem -> {
                val gid = item.exercise.supersetGroupId
                if (gid != null) {
                    val grouped = mutableListOf(item.exercise)
                    var j = i + 1
                    while (j < sequence.size) {
                        val next = sequence[j]
                        if (next is ProgramSequenceItem.ExerciseItem && next.exercise.supersetGroupId == gid) {
                            grouped.add(next.exercise)
                            j++
                        } else {
                            break
                        }
                    }
                    if (grouped.size >= 2) {
                        blocks.add(EditorDisplayBlock.SupersetBlock(i, j - 1, gid, grouped))
                        i = j
                        continue
                    }
                }
                blocks.add(EditorDisplayBlock.SingleExercise(i, item.exercise))
                i++
            }
        }
    }
    return blocks
}

sealed interface EditorDragItem {
    val dragKey: String

    data class SingleExercise(
        val exercise: ProgramExerciseItem
    ) : EditorDragItem {
        override val dragKey: String get() = "ex_${exercise.id}"
    }

    data class SupersetBlock(
        val groupId: String,
        val exercises: List<ProgramExerciseItem>
    ) : EditorDragItem {
        override val dragKey: String get() = "ss_$groupId"
    }

    data class RestItem(
        val rest: ProgramRestItem
    ) : EditorDragItem {
        override val dragKey: String get() = "rest_${rest.id}"
    }

    data class SupersetMember(
        val groupId: String,
        val exercise: ProgramExerciseItem
    ) : EditorDragItem {
        override val dragKey: String get() = "member_${groupId}_${exercise.id}"
    }
}

sealed interface EditorDropTarget {
    data class TopLevel(val gapIndex: Int) : EditorDropTarget
    data class BetweenSets(
        val exerciseId: Long,
        val afterSetIndex: Int,
        val exerciseName: String
    ) : EditorDropTarget
    data class SupersetMemberSlot(
        val groupId: String,
        val slotIndex: Int
    ) : EditorDropTarget
}

/**
 * Pure root-coordinate drag state shared by the normal Program Editor and
 * the compact mini editor in Create While Training.
 *
 * Pointer position is ALWAYS stored in the stationary root container's coordinate
 * space (`containerTopLeftInRoot + localPointer`), never accumulated from local
 * `dragAmount` deltas inside a scrolling list item. This guarantees the dragged
 * card stays glued to the user's finger during continuous auto-scroll and even
 * after the source item scrolls off-screen inside a `LazyColumn`.
 */
@Stable
class ProgramEditorDragState {
    var draggedItem by mutableStateOf<EditorDragItem?>(null)
    var pointerPositionInRoot by mutableStateOf(Offset.Zero)
    var grabOffset by mutableStateOf(Offset.Zero)
    var containerTopLeftInRoot by mutableStateOf(Offset.Zero)
    var containerBoundsInRoot by mutableStateOf(Rect.Zero)
    var listViewportBounds by mutableStateOf(Rect.Zero)
    var horizontalCancelMarginPx by mutableStateOf(160f)

    var dropTarget by mutableStateOf<EditorDropTarget?>(null)
    var isOutsideValidDropZone by mutableStateOf(false)
    var hoveredCollapsedExerciseId by mutableStateOf<Long?>(null)
    var activePointerId: PointerId? = null
    var rootOwnsActivePointer: Boolean = false

    val topLevelBlockBounds = mutableStateMapOf<String, Pair<Int, Rect>>()
    val betweenSetBounds = mutableStateMapOf<Pair<Long, Int>, Pair<Rect, String>>()
    val collapsedMultiSetExerciseBounds = mutableStateMapOf<Long, Rect>()
    val supersetMemberBounds = mutableStateMapOf<Pair<String, Int>, Rect>()

    val isDragging: Boolean get() = draggedItem != null

    fun startDrag(
        item: EditorDragItem,
        pointerInRoot: Offset,
        itemTopLeftInRoot: Offset,
        pointerId: PointerId? = null
    ) {
        draggedItem = item
        activePointerId = pointerId
        rootOwnsActivePointer = false
        pointerPositionInRoot = pointerInRoot
        grabOffset = pointerInRoot - itemTopLeftInRoot
        hoveredCollapsedExerciseId = null
        isOutsideValidDropZone = checkOutsideValidDropZone(pointerInRoot)
        dropTarget = if (isOutsideValidDropZone) null else computeTarget(item, pointerInRoot)
    }

    /**
     * Authoritative update from the stationary root-space pointer tracker or a
     * live `LayoutCoordinates.localToRoot(...)` conversion.
     */
    fun updatePointerAbsolute(pointerInRoot: Offset): EditorDropTarget? {
        val current = draggedItem ?: return null
        pointerPositionInRoot = pointerInRoot
        val outside = checkOutsideValidDropZone(pointerInRoot)
        isOutsideValidDropZone = outside
        val next = if (outside) {
            hoveredCollapsedExerciseId = null
            null
        } else {
            computeTarget(current, pointerInRoot)
        }
        dropTarget = next
        return next
    }

    /**
     * Backwards-compatible fallback delta update (only used if absolute root
     * coordinates are unavailable, e.g. unit tests without a root tracker).
     */
    fun updatePointer(delta: Offset): EditorDropTarget? {
        val current = draggedItem ?: return null
        return updatePointerAbsolute(pointerPositionInRoot + delta)
    }

    fun refreshTargetFromBounds() {
        val current = draggedItem ?: return
        val outside = checkOutsideValidDropZone(pointerPositionInRoot)
        isOutsideValidDropZone = outside
        dropTarget = if (outside) {
            hoveredCollapsedExerciseId = null
            null
        } else {
            computeTarget(current, pointerPositionInRoot)
        }
    }

    fun endDrag(): Pair<EditorDragItem, EditorDropTarget?>? {
        val item = draggedItem ?: return null
        val target = if (isOutsideValidDropZone) null else dropTarget
        resetInternal()
        return item to target
    }

    fun cancel() {
        resetInternal()
    }

    private fun resetInternal() {
        draggedItem = null
        dropTarget = null
        isOutsideValidDropZone = false
        hoveredCollapsedExerciseId = null
        activePointerId = null
        rootOwnsActivePointer = false
    }

    private fun checkOutsideValidDropZone(pt: Offset): Boolean {
        val vp = listViewportBounds
        if (vp.width <= 0f || vp.height <= 0f) return false
        val margin = horizontalCancelMarginPx.coerceAtLeast(48f)
        // Dragging slightly above/below the list viewport is INTENTIONALLY valid so
        // users can push into the top/bottom edge to auto-scroll to the ends.
        // Dragging far outside horizontally cancels and returns the item to its slot.
        return pt.x < (vp.left - margin) || pt.x > (vp.right + margin)
    }

    private fun computeTarget(item: EditorDragItem, pt: Offset): EditorDropTarget? {
        return when (item) {
            is EditorDragItem.SupersetMember -> {
                val members = supersetMemberBounds.entries
                    .filter { it.key.first == item.groupId }
                    .sortedBy { it.key.second }
                if (members.isEmpty()) return null
                var slot = members.size
                for (entry in members) {
                    val midY = (entry.value.top + entry.value.bottom) / 2f
                    if (pt.y < midY) {
                        slot = entry.key.second
                        break
                    }
                }
                EditorDropTarget.SupersetMemberSlot(item.groupId, slot)
            }

            is EditorDragItem.RestItem -> {
                val hoveredCollapsed = collapsedMultiSetExerciseBounds.entries.firstOrNull { (_, rect) ->
                    pt.x in rect.left..rect.right && pt.y in (rect.top + 12f)..(rect.bottom - 12f)
                }?.key
                hoveredCollapsedExerciseId = hoveredCollapsed

                val matchedBetweenSets = betweenSetBounds.entries.firstOrNull { (_, pair) ->
                    val rect = pair.first
                    pt.x in (rect.left - 12f)..(rect.right + 12f) &&
                        pt.y in (rect.top - 18f)..(rect.bottom + 18f)
                }
                if (matchedBetweenSets != null) {
                    val (exId, afterIdx) = matchedBetweenSets.key
                    return EditorDropTarget.BetweenSets(
                        exerciseId = exId,
                        afterSetIndex = afterIdx,
                        exerciseName = matchedBetweenSets.value.second
                    )
                }
                computeTopLevelGap(pt)
            }

            is EditorDragItem.SingleExercise, is EditorDragItem.SupersetBlock -> {
                hoveredCollapsedExerciseId = null
                computeTopLevelGap(pt)
            }
        }
    }

    private fun computeTopLevelGap(pt: Offset): EditorDropTarget.TopLevel {
        val sortedBlocks = topLevelBlockBounds.values.sortedBy { it.first }
        if (sortedBlocks.isEmpty()) return EditorDropTarget.TopLevel(0)
        var gap = sortedBlocks.last().first + 1
        for ((index, rect) in sortedBlocks) {
            val midY = (rect.top + rect.bottom) / 2f
            if (pt.y < midY) {
                gap = index
                break
            }
        }
        return EditorDropTarget.TopLevel(gap)
    }
}

/**
 * Stationary root-container pointer tracker.
 *
 * Observes `PointerEventPass.Initial` on a non-scrolling parent `Box` outside the
 * `LazyColumn` / `ScrollState` column so that:
 * 1. Pointer coordinates are ALWAYS in the stationary root container space (auto-scroll
 *    cannot corrupt or drift `pointerPositionInRoot`).
 * 2. Even if `LazyColumn` scrolls the original dragged card completely off-screen and
 *    disposes its composable/gesture detector, the drag remains alive, smooth, and
 *    continuously glued to the user's finger until release or cancel.
 */
@Composable
fun Modifier.editorRootDragTracker(
    dragState: ProgramEditorDragState,
    onDragCommit: (EditorDragItem, EditorDropTarget?) -> Unit
): Modifier {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val marginPx = with(density) { 56.dp.toPx() }
    LaunchedEffect(marginPx) {
        dragState.horizontalCancelMarginPx = marginPx
    }

    return this.pointerInput(dragState) {
        awaitPointerEventScope {
            var lastTarget: EditorDropTarget? = null
            var lastOutside = false
            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                if (!dragState.isDragging) {
                    lastTarget = null
                    lastOutside = false
                    continue
                }

                // Prefer the pointer that initiated the drag; otherwise pick the first active pointer
                val trackedChange = dragState.activePointerId?.let { id ->
                    event.changes.firstOrNull { it.id == id }
                } ?: event.changes.firstOrNull()

                if (trackedChange == null) continue

                if (dragState.activePointerId == null && trackedChange.pressed) {
                    dragState.activePointerId = trackedChange.id
                }
                dragState.rootOwnsActivePointer = true

                val pointerInRoot = dragState.containerTopLeftInRoot + trackedChange.position

                if (trackedChange.pressed) {
                    val next = dragState.updatePointerAbsolute(pointerInRoot)
                    val outsideNow = dragState.isOutsideValidDropZone
                    if (outsideNow != lastOutside) {
                        lastOutside = outsideNow
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (next != null && next != lastTarget) {
                        lastTarget = next
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    // Consume move so the underlying scroll container never fights the drag
                    trackedChange.consume()
                } else {
                    // Release (or cancel) inside root tracker — guaranteed even if source item disposed
                    dragState.updatePointerAbsolute(pointerInRoot)
                    val result = dragState.endDrag()
                    lastTarget = null
                    lastOutside = false
                    if (result != null) {
                        if (result.second != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onDragCommit(result.first, result.second)
                    }
                    trackedChange.consume()
                }
            }
        }
    }
}

private fun computeAutoScrollDeltaPx(
    pointerY: Float,
    viewport: Rect,
    edgeZonePx: Float,
    maxSpeedPxPerFrame: Float,
    dtScale: Float
): Float {
    if (viewport.height <= 0f || edgeZonePx <= 0f) return 0f
    return when {
        pointerY < viewport.top + edgeZonePx -> {
            val penetration = ((viewport.top + edgeZonePx - pointerY) / edgeZonePx).coerceIn(0f, 1.35f)
            val eased = (0.22f + 0.78f * (penetration * penetration)).coerceIn(0.22f, 1.4f)
            -maxSpeedPxPerFrame * eased * dtScale
        }

        pointerY > viewport.bottom - edgeZonePx -> {
            val penetration = ((pointerY - (viewport.bottom - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1.35f)
            val eased = (0.22f + 0.78f * (penetration * penetration)).coerceIn(0.22f, 1.4f)
            maxSpeedPxPerFrame * eased * dtScale
        }

        else -> 0f
    }
}

@Composable
fun EditorDragEffects(
    dragState: ProgramEditorDragState,
    listState: LazyListState,
    onAutoExpandExercise: (Long) -> Unit
) {
    val density = LocalDensity.current
    val edgeZonePx = with(density) { 88.dp.toPx() }
    val maxSpeedPxPerFrame = with(density) { 12.dp.toPx() }

    // Frame-synced smooth edge auto-scroll for LazyColumn while keeping pointer glued to finger
    LaunchedEffect(dragState.isDragging, listState) {
        var lastFrameNanos = 0L
        while (dragState.isDragging) {
            withFrameNanos { frameNanos ->
                val dtScale = if (lastFrameNanos == 0L) 1f
                else ((frameNanos - lastFrameNanos) / 16_666_667f).coerceIn(0.25f, 2.5f)
                lastFrameNanos = frameNanos

                val viewport = dragState.listViewportBounds
                if (viewport.height > 0f && !dragState.isOutsideValidDropZone) {
                    val delta = computeAutoScrollDeltaPx(
                        pointerY = dragState.pointerPositionInRoot.y,
                        viewport = viewport,
                        edgeZonePx = edgeZonePx,
                        maxSpeedPxPerFrame = maxSpeedPxPerFrame,
                        dtScale = dtScale
                    )
                    if (delta != 0f) {
                        val consumed = listState.dispatchRawDelta(delta)
                        if (consumed != 0f) {
                            dragState.refreshTargetFromBounds()
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(dragState.hoveredCollapsedExerciseId, dragState.draggedItem) {
        val targetId = dragState.hoveredCollapsedExerciseId
        if (targetId != null && dragState.draggedItem is EditorDragItem.RestItem) {
            delay(320L)
            if (dragState.hoveredCollapsedExerciseId == targetId) {
                onAutoExpandExercise(targetId)
            }
        }
    }
}

@Composable
fun EditorScrollDragEffects(
    dragState: ProgramEditorDragState,
    scrollState: ScrollState,
    onAutoExpandExercise: (Long) -> Unit
) {
    val density = LocalDensity.current
    val edgeZonePx = with(density) { 88.dp.toPx() }
    val maxSpeedPxPerFrame = with(density) { 12.dp.toPx() }

    LaunchedEffect(dragState.isDragging, scrollState) {
        var lastFrameNanos = 0L
        while (dragState.isDragging) {
            var pendingDelta = 0f
            withFrameNanos { frameNanos ->
                val dtScale = if (lastFrameNanos == 0L) 1f
                else ((frameNanos - lastFrameNanos) / 16_666_667f).coerceIn(0.25f, 2.5f)
                lastFrameNanos = frameNanos

                val viewport = dragState.listViewportBounds
                if (viewport.height > 0f && !dragState.isOutsideValidDropZone) {
                    pendingDelta = computeAutoScrollDeltaPx(
                        pointerY = dragState.pointerPositionInRoot.y,
                        viewport = viewport,
                        edgeZonePx = edgeZonePx,
                        maxSpeedPxPerFrame = maxSpeedPxPerFrame,
                        dtScale = dtScale
                    )
                }
            }
            if (pendingDelta != 0f) {
                val scrolled = scrollState.scrollBy(pendingDelta)
                if (scrolled != 0f) {
                    dragState.refreshTargetFromBounds()
                }
            }
        }
    }

    LaunchedEffect(dragState.hoveredCollapsedExerciseId, dragState.draggedItem) {
        val targetId = dragState.hoveredCollapsedExerciseId
        if (targetId != null && dragState.draggedItem is EditorDragItem.RestItem) {
            delay(320L)
            if (dragState.hoveredCollapsedExerciseId == targetId) {
                onAutoExpandExercise(targetId)
            }
        }
    }
}

@Composable
fun DropInsertionLine(
    accentColor: Color,
    label: String? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(2.5.dp)
                    .background(accentColor, RoundedCornerShape(2.dp))
            )
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
    }
}

@Composable
fun ProgramEditorDragOverlay(
    dragState: ProgramEditorDragState,
    weightUnit: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val dragged = dragState.draggedItem ?: return
    val semantic = LocalCadenceSemanticColors.current

    val elevation by animateDpAsState(
        targetValue = 12.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "editor_drag_elevation"
    )

    // True finger-attached overlay coordinates in stationary container space.
    // Never prematurely clamped to the top/bottom edges so auto-scroll never pins or stalls the card.
    val relX = (dragState.pointerPositionInRoot.x - dragState.grabOffset.x - dragState.containerTopLeftInRoot.x)
        .roundToInt()
    val relY = (dragState.pointerPositionInRoot.y - dragState.grabOffset.y - dragState.containerTopLeftInRoot.y)
        .roundToInt()

    val isRestDrag = dragged is EditorDragItem.RestItem
    val isOutside = dragState.isOutsideValidDropZone
    val borderColor = when {
        isOutside -> MaterialTheme.colorScheme.error
        isRestDrag -> semantic.restAccent
        else -> MaterialTheme.colorScheme.primary
    }
    val containerColor = when {
        isOutside -> MaterialTheme.colorScheme.errorContainer
        isRestDrag -> semantic.restSurface
        else -> MaterialTheme.colorScheme.surface
    }

    val hintText = if (isOutside) {
        "Release to return to original position"
    } else when (val t = dragState.dropTarget) {
        is EditorDropTarget.BetweenSets -> "Drop between Set ${t.afterSetIndex + 1} & Set ${t.afterSetIndex + 2}"
        is EditorDropTarget.SupersetMemberSlot -> "Reorder inside superset"
        is EditorDropTarget.TopLevel -> when {
            isRestDrag && dragState.hoveredCollapsedExerciseId != null -> "Hold to open sets & place rest inside"
            isRestDrag -> "Drop at position ${t.gapIndex + 1}"
            else -> "Drop at position ${t.gapIndex + 1}"
        }
        null -> "Drag to reorder"
    }

    Surface(
        modifier = modifier
            .offset { IntOffset(relX, relY) }
            .fillMaxWidth(0.88f)
            .graphicsLayer {
                scaleX = if (isOutside) 0.94f else 0.98f
                scaleY = if (isOutside) 0.94f else 0.98f
                alpha = if (isOutside) 0.88f else 0.98f
            },
        shape = RoundedCornerShape(if (compact) 12.dp else 14.dp),
        shadowElevation = elevation,
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 12.dp else 14.dp,
                vertical = if (compact) 9.dp else 12.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.DragIndicator,
                contentDescription = null,
                tint = borderColor,
                modifier = Modifier.size(if (compact) 18.dp else 20.dp)
            )
            Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
            when (dragged) {
                is EditorDragItem.SingleExercise -> {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dragged.exercise.exerciseName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dragged.exercise.compactSummary(weightUnit)} · $hintText",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOutside) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                is EditorDragItem.SupersetMember -> {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dragged.exercise.exerciseName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOutside) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                }

                is EditorDragItem.SupersetBlock -> {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = borderColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Superset · ${dragged.exercises.size} exercises",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isOutside) hintText else dragged.exercises.joinToString(" + ") { it.exerciseName },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOutside) MaterialTheme.colorScheme.onErrorContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                is EditorDragItem.RestItem -> {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = if (isOutside) MaterialTheme.colorScheme.error else semantic.restAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "REST · ${Formatters.formatDurationVerbose(dragged.rest.durationSeconds)}",
                            style = NumericTextStyles.metricSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isOutside) MaterialTheme.colorScheme.onErrorContainer else semantic.onRestSurface
                        )
                        Text(
                            text = hintText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isOutside) MaterialTheme.colorScheme.onErrorContainer else semantic.restAccent
                        )
                    }
                }
            }
        }
    }
}
