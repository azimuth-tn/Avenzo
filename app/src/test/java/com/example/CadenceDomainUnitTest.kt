package com.example

import com.example.domain.ActiveRestTimerState
import com.example.domain.CalendarDate
import com.example.domain.Formatters
import com.example.domain.DropsetStageItem
import com.example.domain.PlannedCardBlueprint
import com.example.domain.ProgramExerciseItem
import com.example.domain.ProgramRestItem
import com.example.domain.ProgramSequenceItem
import com.example.domain.ProgramSetItem
import com.example.domain.SessionStatus
import com.example.domain.WorkoutSequenceBuilder
import com.example.domain.WorkoutSessionDetail
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.example.data.repository.SequenceUndoSnapshot
import com.example.ui.components.CadenceNotificationConstants
import com.example.ui.components.CadenceNotificationHostState
import com.example.ui.components.MenuSafeInsetsPx
import com.example.ui.components.NoticeTone
import com.example.ui.components.computeAnchoredMenuPlacement
import com.example.ui.workout.DeckThrowDecision
import com.example.ui.workout.appleRubberBand
import com.example.ui.workout.computeCardDragRotationDeg
import com.example.ui.workout.evaluateFreeDirectionThrow
import com.example.ui.workout.interpolateOrganicPose
import com.example.ui.workout.organicRestingPoseForSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CadenceDomainUnitTest {

    @Test
    fun `calendar date leap year and week math is exact`() {
        val feb28Leap = CalendarDate.of(2024, 2, 28)
        val feb29Leap = feb28Leap.plusDays(1)
        assertEquals(2024, feb29Leap.year)
        assertEquals(2, feb29Leap.month)
        assertEquals(29, feb29Leap.dayOfMonth)

        val mar1NonLeap = CalendarDate.of(2025, 2, 28).plusDays(1)
        assertEquals(3, mar1NonLeap.month)
        assertEquals(1, mar1NonLeap.dayOfMonth)

        val dec5 = CalendarDate.of(2026, 12, 5)
        assertEquals(6, dec5.dayOfWeekIso) // Saturday
        val week = dec5.weekDays()
        assertEquals(7, week.size)
        assertEquals(1, week.first().dayOfWeekIso) // Monday
        assertEquals(7, week.last().dayOfWeekIso)  // Sunday

        val grid = dec5.monthGridDates()
        assertTrue(grid.size == 35 || grid.size == 42)
        assertTrue(grid.contains(dec5))
    }

    @Test
    fun `formatters format duration and weight cleanly`() {
        assertEquals("01:30", Formatters.formatDurationSeconds(90))
        assertEquals("1:05:00", Formatters.formatDurationSeconds(3900))
        assertEquals("1m 30s", Formatters.formatDurationVerbose(90))
        assertEquals("70 kg", Formatters.formatWeight(70.0, "kg"))
        assertEquals("22.5 kg", Formatters.formatWeight(22.5, "kg"))
    }

    @Test
    fun `active rest timer tracks remaining time accurately across states`() {
        val now = 1_700_000_000_000L
        val running = ActiveRestTimerState(
            sessionId = 1L,
            exerciseLabel = "Bench Press",
            totalSeconds = 90,
            endEpochMillis = now + 45_200L
        )
        assertTrue(running.isActive)
        assertEquals(46, running.remainingSeconds(now))

        val paused = running.copy(isPaused = true, pausedRemainingSeconds = 30, endEpochMillis = 0L)
        assertTrue(paused.isActive)
        assertEquals(30, paused.remainingSeconds(now))

        val expired = running.copy(expiredUnacknowledged = true, endEpochMillis = 0L)
        assertTrue(expired.isActive)
        assertEquals(0, expired.remainingSeconds(now))

        val idle = ActiveRestTimerState()
        assertFalse(idle.isActive)
    }

    @Test
    fun `workout session elapsed duration computes active accumulation`() {
        val now = 1_700_000_100_000L
        val session = WorkoutSessionDetail(
            id = 1L,
            sourceProgramId = 10L,
            programName = "Push Day",
            scheduledDate = CalendarDate.of(2026, 12, 5),
            startedAtMillis = now - 60_000L,
            finishedAtMillis = null,
            accumulatedActiveMillis = 120_000L,
            lastResumedAtMillis = now - 30_000L,
            currentExerciseIndex = 0,
            status = SessionStatus.ACTIVE,
            exercises = emptyList()
        )
        assertEquals(150_000L, session.currentElapsedMillis(now))
    }

    @Test
    fun `theme mode defaults to system and parses all values safely`() {
        val defaults = com.example.domain.UserSettings()
        assertEquals(com.example.domain.AppThemeMode.SYSTEM, defaults.themeMode)
        assertEquals(com.example.domain.AppThemeMode.LIGHT, com.example.domain.AppThemeMode.fromString("LIGHT"))
        assertEquals(com.example.domain.AppThemeMode.DARK, com.example.domain.AppThemeMode.fromString("DARK"))
        assertEquals(com.example.domain.AppThemeMode.SYSTEM, com.example.domain.AppThemeMode.fromString("SYSTEM"))
        assertEquals(com.example.domain.AppThemeMode.SYSTEM, com.example.domain.AppThemeMode.fromString(null))
        assertEquals(com.example.domain.AppThemeMode.SYSTEM, com.example.domain.AppThemeMode.fromString("UNKNOWN"))
    }

    @Test
    fun `exercise compact summary reflects uniform sets, varied sets, and dropsets`() {
        val uniform = sampleExercise(
            id = 1L,
            name = "Bench Press",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 60.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 60.0, plannedReps = 10),
                ProgramSetItem(setIndex = 2, plannedWeight = 60.0, plannedReps = 10)
            )
        )
        assertEquals("3 sets · 10 reps · 60 kg", uniform.compactSummary("kg"))

        val pyramid = sampleExercise(
            id = 2L,
            name = "Bench Press",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 40.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 45.0, plannedReps = 8)
            )
        )
        assertEquals("2 sets · 8–10 reps · 40–45 kg", pyramid.compactSummary("kg"))

        val dropset = sampleExercise(
            id = 3L,
            name = "Lateral Raise",
            isDropset = true,
            dropsetStages = listOf(
                DropsetStageItem(stageIndex = 0, plannedWeight = 12.5, plannedReps = 12),
                DropsetStageItem(stageIndex = 1, plannedWeight = 10.0, plannedReps = 12),
                DropsetStageItem(stageIndex = 2, plannedWeight = 7.5, plannedReps = 15)
            )
        )
        assertEquals("Dropset · 3 stages · 12.5 → 10 → 7.5 kg", dropset.compactSummary("kg"))
        assertEquals("Set 1", dropset.setOrStageLabel(0))
        assertEquals("Dropset stage 2", dropset.setOrStageLabel(1))
        assertEquals("Dropset stage 3", dropset.setOrStageLabel(2))
    }

    @Test
    fun `sequence builder emits no rest when none is scheduled`() {
        val ex = sampleExercise(
            id = 1L,
            name = "Squat",
            sortOrder = 0,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 100.0, plannedReps = 5),
                ProgramSetItem(setIndex = 1, plannedWeight = 100.0, plannedReps = 5),
                ProgramSetItem(setIndex = 2, plannedWeight = 100.0, plannedReps = 5)
            )
        )
        val cards = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(ProgramSequenceItem.ExerciseItem(ex))
        )
        assertEquals(3, cards.size)
        assertTrue(cards.all { it is PlannedCardBlueprint.ExerciseSetBlueprint })
    }

    @Test
    fun `sequence builder respects repeatBetweenSets and standalone rest placement`() {
        val ex = sampleExercise(
            id = 1L,
            name = "Overhead Press",
            sortOrder = 0,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 40.0, plannedReps = 8),
                ProgramSetItem(setIndex = 1, plannedWeight = 42.5, plannedReps = 8),
                ProgramSetItem(setIndex = 2, plannedWeight = 45.0, plannedReps = 6)
            )
        )
        val repeatRest = ProgramRestItem(
            id = 10L,
            programId = 1L,
            sortOrder = 1,
            durationSeconds = 90,
            repeatBetweenSets = true
        )
        val interleaved = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(ex),
                ProgramSequenceItem.RestItem(repeatRest)
            )
        )
        assertEquals(6, interleaved.size)
        assertTrue(interleaved[0] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(interleaved[1] is PlannedCardBlueprint.RestBlueprint)
        assertEquals("Overhead Press · Set 2", (interleaved[1] as PlannedCardBlueprint.RestBlueprint).nextLabel)
        assertTrue(interleaved[2] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(interleaved[3] is PlannedCardBlueprint.RestBlueprint)
        assertTrue(interleaved[4] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(interleaved[5] is PlannedCardBlueprint.RestBlueprint)

        val singleTrailingRest = repeatRest.copy(repeatBetweenSets = false)
        val nonRepeating = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(ex),
                ProgramSequenceItem.RestItem(singleTrailingRest)
            )
        )
        assertEquals(4, nonRepeating.size)
        assertTrue(nonRepeating[0] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(nonRepeating[1] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(nonRepeating[2] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(nonRepeating[3] is PlannedCardBlueprint.RestBlueprint)
    }

    @Test
    fun `sequence builder interleaves superset rounds with zero mid-superset rest`() {
        val exA = sampleExercise(
            id = 1L,
            name = "Barbell Curl",
            sortOrder = 0,
            supersetGroupId = "sup_1",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 30.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 30.0, plannedReps = 10),
                ProgramSetItem(setIndex = 2, plannedWeight = 30.0, plannedReps = 10)
            )
        )
        val exB = sampleExercise(
            id = 2L,
            name = "Tricep Pushdown",
            sortOrder = 1,
            supersetGroupId = "sup_1",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 25.0, plannedReps = 12),
                ProgramSetItem(setIndex = 1, plannedWeight = 25.0, plannedReps = 12),
                ProgramSetItem(setIndex = 2, plannedWeight = 25.0, plannedReps = 12)
            )
        )
        val afterSupersetRest = ProgramRestItem(
            id = 20L,
            programId = 1L,
            sortOrder = 2,
            durationSeconds = 60,
            repeatBetweenSets = false
        )
        val cards = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(exA),
                ProgramSequenceItem.ExerciseItem(exB),
                ProgramSequenceItem.RestItem(afterSupersetRest)
            )
        )
        assertEquals(7, cards.size)
        val exerciseIds = cards.take(6).map { (it as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId }
        assertEquals(listOf(1L, 2L, 1L, 2L, 1L, 2L), exerciseIds)
        assertTrue(cards[6] is PlannedCardBlueprint.RestBlueprint)
    }

    @Test
    fun `sequence builder emits consecutive dropset stages without rest between stages`() {
        val dropset = sampleExercise(
            id = 5L,
            name = "Cable Fly",
            sortOrder = 0,
            isDropset = true,
            dropsetStages = listOf(
                DropsetStageItem(stageIndex = 0, plannedWeight = 20.0, plannedReps = 10),
                DropsetStageItem(stageIndex = 1, plannedWeight = 15.0, plannedReps = 12),
                DropsetStageItem(stageIndex = 2, plannedWeight = 10.0, plannedReps = 15)
            )
        )
        val restEvenIfMarkedRepeat = ProgramRestItem(
            id = 30L,
            programId = 1L,
            sortOrder = 1,
            durationSeconds = 90,
            repeatBetweenSets = true
        )
        val cards = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(dropset),
                ProgramSequenceItem.RestItem(restEvenIfMarkedRepeat)
            )
        )
        assertEquals(4, cards.size)
        assertTrue(cards[0] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(cards[1] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(cards[2] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(cards[3] is PlannedCardBlueprint.RestBlueprint)
    }

    @Test
    fun `sequence builder inserts inline between-set rest only after targeted set index`() {
        val ex = sampleExercise(
            id = 7L,
            name = "Incline Press",
            sortOrder = 0,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 50.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 55.0, plannedReps = 8),
                ProgramSetItem(setIndex = 2, plannedWeight = 60.0, plannedReps = 6)
            )
        )
        val inlineAfterFirst = ProgramRestItem(
            id = 40L,
            programId = 1L,
            sortOrder = 0,
            durationSeconds = 75,
            repeatBetweenSets = false,
            targetExerciseId = 7L,
            afterSetIndex = 0
        )
        val cards = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(ex),
                ProgramSequenceItem.RestItem(inlineAfterFirst)
            )
        )
        assertEquals(4, cards.size)
        assertTrue(cards[0] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(cards[1] is PlannedCardBlueprint.RestBlueprint)
        assertEquals(75, (cards[1] as PlannedCardBlueprint.RestBlueprint).durationSeconds)
        assertEquals("Incline Press · Set 2", (cards[1] as PlannedCardBlueprint.RestBlueprint).nextLabel)
        assertTrue(cards[2] is PlannedCardBlueprint.ExerciseSetBlueprint)
        assertTrue(cards[3] is PlannedCardBlueprint.ExerciseSetBlueprint)
    }

    @Test
    fun `superset execution rounds alternate exercises in chronological execution order`() {
        val exA = sampleExercise(
            id = 1L,
            name = "Bench Press",
            sortOrder = 0,
            supersetGroupId = "ss_1",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 70.0, plannedReps = 8),
                ProgramSetItem(setIndex = 1, plannedWeight = 70.0, plannedReps = 8)
            )
        )
        val exB = sampleExercise(
            id = 2L,
            name = "Barbell Row",
            sortOrder = 1,
            supersetGroupId = "ss_1",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 60.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 60.0, plannedReps = 10),
                ProgramSetItem(setIndex = 2, plannedWeight = 60.0, plannedReps = 10)
            )
        )

        val rounds = WorkoutSequenceBuilder.buildSupersetExecutionRounds(listOf(exA, exB))
        assertEquals(3, rounds.size)
        assertEquals(listOf("Bench Press", "Barbell Row"), rounds[0].steps.map { it.exerciseName })
        assertEquals(listOf("Set 1", "Set 1"), rounds[0].steps.map { it.setLabel })
        assertEquals(listOf("Bench Press", "Barbell Row"), rounds[1].steps.map { it.exerciseName })
        assertEquals(listOf("Set 2", "Set 2"), rounds[1].steps.map { it.setLabel })
        assertEquals(listOf("Barbell Row"), rounds[2].steps.map { it.exerciseName })
        assertEquals(listOf("Set 3"), rounds[2].steps.map { it.setLabel })
    }

    private fun sampleExercise(
        id: Long,
        name: String,
        sortOrder: Int = 0,
        isDropset: Boolean = false,
        supersetGroupId: String? = null,
        sets: List<ProgramSetItem> = emptyList(),
        dropsetStages: List<DropsetStageItem> = emptyList(),
        autoRestBetweenSets: Boolean = false,
        autoRestDurationSeconds: Int = 90
    ) = ProgramExerciseItem(
        id = id,
        programId = 1L,
        exerciseName = name,
        muscleGroup = "Upper",
        sortOrder = sortOrder,
        isDropset = isDropset,
        supersetGroupId = supersetGroupId,
        plannedSets = sets.size.coerceAtLeast(1),
        plannedReps = sets.firstOrNull()?.plannedReps ?: 10,
        plannedWeight = sets.firstOrNull()?.plannedWeight ?: 20.0,
        restSeconds = 0,
        machineSettings = emptyList(),
        sets = sets,
        dropsetStages = dropsetStages,
        autoRestBetweenSets = autoRestBetweenSets,
        autoRestDurationSeconds = autoRestDurationSeconds
    )

    @Test
    fun `free direction throw commits along exact chosen left right up down and diagonal directions`() {
        val w = 1000f
        val h = 1400f

        val left = evaluateFreeDirectionThrow(
            offsetX = -380f, offsetY = 12f, velocityX = -1200f, velocityY = 0f,
            deckWidthPx = w, deckHeightPx = h, hasNext = true
        )
        assertTrue(left is DeckThrowDecision.CommitThrow)
        left as DeckThrowDecision.CommitThrow
        assertTrue(left.dirX < -0.9f && abs(left.dirY) < 0.25f)
        assertTrue(left.exitX < -w)

        val right = evaluateFreeDirectionThrow(
            offsetX = 390f, offsetY = -10f, velocityX = 1100f, velocityY = 0f,
            deckWidthPx = w, deckHeightPx = h, hasNext = true
        )
        assertTrue(right is DeckThrowDecision.CommitThrow)
        right as DeckThrowDecision.CommitThrow
        assertTrue(right.dirX > 0.9f && abs(right.dirY) < 0.25f)
        assertTrue(right.exitX > w)

        val up = evaluateFreeDirectionThrow(
            offsetX = 8f, offsetY = -410f, velocityX = 0f, velocityY = -1400f,
            deckWidthPx = w, deckHeightPx = h, hasNext = true
        )
        assertTrue(up is DeckThrowDecision.CommitThrow)
        up as DeckThrowDecision.CommitThrow
        assertTrue(up.dirY < -0.9f && abs(up.dirX) < 0.25f)
        assertTrue(up.exitY < -h)

        val down = evaluateFreeDirectionThrow(
            offsetX = -6f, offsetY = 420f, velocityX = 0f, velocityY = 1350f,
            deckWidthPx = w, deckHeightPx = h, hasNext = true
        )
        assertTrue(down is DeckThrowDecision.CommitThrow)
        down as DeckThrowDecision.CommitThrow
        assertTrue(down.dirY > 0.9f && abs(down.dirX) < 0.25f)
        assertTrue(down.exitY > h)

        val diagonalUpRight = evaluateFreeDirectionThrow(
            offsetX = 240f, offsetY = -260f, velocityX = 900f, velocityY = -950f,
            deckWidthPx = w, deckHeightPx = h, hasNext = true
        )
        assertTrue(diagonalUpRight is DeckThrowDecision.CommitThrow)
        diagonalUpRight as DeckThrowDecision.CommitThrow
        assertTrue(diagonalUpRight.dirX > 0.45f && diagonalUpRight.dirY < -0.45f)
        assertTrue(diagonalUpRight.exitX > 0f && diagonalUpRight.exitY < 0f)
    }

    @Test
    fun `weak drags snap back to center and final card never commits throw`() {
        val weakDrag = evaluateFreeDirectionThrow(
            offsetX = 48f, offsetY = -55f, velocityX = 90f, velocityY = -80f,
            deckWidthPx = 1000f, deckHeightPx = 1400f, hasNext = true
        )
        assertEquals(DeckThrowDecision.ReturnToCenter, weakDrag)

        val finalCardStrongThrow = evaluateFreeDirectionThrow(
            offsetX = -500f, offsetY = -500f, velocityX = -2400f, velocityY = -2200f,
            deckWidthPx = 1000f, deckHeightPx = 1400f, hasNext = false
        )
        assertEquals(DeckThrowDecision.ReturnToCenter, finalCardStrongThrow)

        val damped = appleRubberBand(overshoot = 600f, dimension = 1000f)
        assertTrue(damped > 0f && damped < 600f)

        val rotation = computeCardDragRotationDeg(
            offsetX = 2500f, offsetY = 2000f, deckWidthPx = 1000f, deckHeightPx = 1400f
        )
        assertTrue(rotation in -12.5f..12.5f)
    }

    @Test
    fun `organic deck poses are upright at slot zero and staggered deterministically underneath`() {
        val top = organicRestingPoseForSlot("card_alpha", 0)
        assertEquals(0f, top.offsetXDp, 0.0001f)
        assertEquals(0f, top.offsetYDp, 0.0001f)
        assertEquals(0f, top.rotationDeg, 0.0001f)
        assertEquals(1f, top.scale, 0.0001f)
        assertEquals(1f, top.alpha, 0.0001f)

        val layer1 = organicRestingPoseForSlot("card_beta", 1)
        val layer2 = organicRestingPoseForSlot("card_gamma", 2)
        val layer3 = organicRestingPoseForSlot("card_delta", 3)

        assertTrue(abs(layer1.offsetXDp) >= 3.9f)
        assertTrue(abs(layer1.rotationDeg) >= 1.0f)
        assertTrue(abs(layer2.rotationDeg) >= 1.5f)
        assertTrue(abs(layer3.rotationDeg) >= 1.3f)

        // Downward cascade and progressive scale down
        assertTrue(layer1.offsetYDp > top.offsetYDp)
        assertTrue(layer2.offsetYDp > layer1.offsetYDp)
        assertTrue(layer3.offsetYDp > layer2.offsetYDp)
        assertTrue(layer1.scale > layer2.scale && layer2.scale > layer3.scale)

        // Deterministic & non-identical across distinct cards
        assertEquals(layer1, organicRestingPoseForSlot("card_beta", 1))
        assertNotEquals(
            organicRestingPoseForSlot("card_beta", 1),
            organicRestingPoseForSlot("card_other_seed", 1)
        )

        // Smooth promotion from slot 1 -> 0 reaches exact upright pose at 0f
        val halfway = interpolateOrganicPose("card_beta", 0.5f)
        assertTrue(halfway.scale in layer1.scale..1f)
        assertEquals(top, interpolateOrganicPose("card_beta", 0f))
    }

    @Test
    fun `anchored menu respects safe area insets, flips above near bottom, and avoids horizontal clipping`() {
        val window = IntSize(width = 1080, height = 2400)
        val popup = IntSize(width = 620, height = 740)
        val safeInsets = MenuSafeInsetsPx(left = 36, top = 160, right = 36, bottom = 180)
        val gap = 18

        // Anchor near top-right: opens downward below trigger and stays inside safe top & right margins
        val topAnchor = IntRect(left = 940, top = 260, right = 1060, bottom = 380)
        val topPlacement = computeAnchoredMenuPlacement(
            anchorBounds = topAnchor,
            windowSize = window,
            popupSize = popup,
            safeInsets = safeInsets,
            anchorGapPx = gap,
            layoutDirection = LayoutDirection.Ltr
        )
        assertFalse(topPlacement.opensUpward)
        assertEquals(398, topPlacement.offset.y)
        assertTrue(topPlacement.offset.x >= safeInsets.left)
        assertTrue(topPlacement.offset.x + popup.width <= window.width - safeInsets.right)
        assertTrue(topPlacement.transformOriginX > 0.7f)

        // Anchor near bottom nav bar: flips cleanly above trigger and never enters bottom inset zone
        val bottomAnchor = IntRect(left = 920, top = 1980, right = 1040, bottom = 2100)
        val bottomPlacement = computeAnchoredMenuPlacement(
            anchorBounds = bottomAnchor,
            windowSize = window,
            popupSize = popup,
            safeInsets = safeInsets,
            anchorGapPx = gap,
            layoutDirection = LayoutDirection.Ltr
        )
        assertTrue(bottomPlacement.opensUpward)
        assertEquals(1980 - gap - popup.height, bottomPlacement.offset.y)
        assertTrue(bottomPlacement.offset.y >= safeInsets.top)
        assertTrue(bottomPlacement.offset.y + popup.height <= window.height - safeInsets.bottom)

        // Anchor near left edge in LTR: clamps left edge strictly inside left safe inset
        val leftAnchor = IntRect(left = 12, top = 500, right = 112, bottom = 600)
        val leftPlacement = computeAnchoredMenuPlacement(
            anchorBounds = leftAnchor,
            windowSize = window,
            popupSize = popup,
            safeInsets = safeInsets,
            anchorGapPx = gap,
            layoutDirection = LayoutDirection.Ltr
        )
        assertEquals(safeInsets.left, leftPlacement.offset.x)
        assertTrue(leftPlacement.transformOriginX in 0.12f..0.92f)
    }

    @Test
    fun `formatTitleCase formats every word separated by spaces or delimiters cleanly`() {
        assertEquals("Push Day", Formatters.formatTitleCase("push day"))
        assertEquals("Upper Body Workout", Formatters.formatTitleCase("upper body workout"))
        assertEquals("Chest And Triceps", Formatters.formatTitleCase("chest and triceps"))
        assertEquals("Upper Body", Formatters.formatTitleCase("UPPER BODY"))
        assertEquals("  Push   Day  ", Formatters.formatTitleCase("  push   day  "))
        assertEquals("T-Bar Row", Formatters.formatTitleCase("t-bar row"))
        assertEquals("Farmer's Walk", Formatters.formatTitleCase("farmer's walk"))
        assertEquals("1st Set Press", Formatters.formatTitleCase("1st set press"))
        assertEquals("Bench Press / Cable Fly", Formatters.formatTitleCase("bench press / cable fly"))
        assertEquals("", Formatters.formatTitleCase(""))

        assertTrue(Formatters.isTitleCaseFormatted("Push Day"))
        assertFalse(Formatters.isTitleCaseFormatted("push day"))
        assertFalse(Formatters.isTitleCaseFormatted("Push day"))
        assertFalse(Formatters.isTitleCaseFormatted("   "))
    }

    @Test
    fun `notification host uses 3-4s durations, replaces immediately, and ignores stale dismiss timers`() {
        assertTrue(CadenceNotificationConstants.ACTION_DURATION_MS in 3000L..4000L)
        assertTrue(CadenceNotificationConstants.DEFAULT_DURATION_MS in 3000L..4000L)

        val hostState = CadenceNotificationHostState()
        assertNull(hostState.currentNotice)

        // First undoable notification
        val firstId = hostState.show(
            text = "Moved Push Day",
            tone = NoticeTone.INFO,
            actionLabel = "Undo",
            onAction = {}
        )
        val firstNotice = hostState.currentNotice
        assertNotNull(firstNotice)
        assertEquals(firstId, firstNotice?.id)
        assertEquals(CadenceNotificationConstants.ACTION_DURATION_MS, firstNotice?.durationMillis)

        // Second consecutive undoable notification immediately replaces the first with zero queue
        val secondId = hostState.show(
            text = "Combined 2 exercises into superset",
            tone = NoticeTone.SUCCESS,
            actionLabel = "Undo",
            onAction = {}
        )
        assertTrue(secondId > firstId)
        val secondNotice = hostState.currentNotice
        assertNotNull(secondNotice)
        assertEquals(secondId, secondNotice?.id)
        assertEquals("Combined 2 exercises into superset", secondNotice?.text)

        // Stale timer firing for firstId must NOT dismiss secondId
        hostState.dismiss(firstId)
        assertEquals(secondId, hostState.currentNotice?.id)

        // Active timer firing for secondId DOES dismiss it
        hostState.dismiss(secondId)
        assertNull(hostState.currentNotice)

        // Plain info notice uses default duration and dismiss(null) clears any active notice
        hostState.show(text = "Saved program", tone = NoticeTone.SUCCESS)
        assertEquals(CadenceNotificationConstants.DEFAULT_DURATION_MS, hostState.currentNotice?.durationMillis)
        hostState.dismiss()
        assertNull(hostState.currentNotice)
    }

    @Test
    fun `sequence undo snapshot captures superset ids, sequence orders, and inline rest placements`() {
        val snapshot = SequenceUndoSnapshot(
            exercisePlacements = mapOf(
                10L to SequenceUndoSnapshot.ExercisePlacement(sortOrder = 0, supersetGroupId = null),
                11L to SequenceUndoSnapshot.ExercisePlacement(sortOrder = 2, supersetGroupId = null),
                12L to SequenceUndoSnapshot.ExercisePlacement(sortOrder = 3, supersetGroupId = "ss_existing")
            ),
            restPlacements = mapOf(
                50L to SequenceUndoSnapshot.RestPlacement(
                    sortOrder = 1,
                    targetExerciseId = 10L,
                    afterSetIndex = 1,
                    repeatBetweenSets = false
                )
            ),
            actionLabel = "Superset combination undone"
        )

        assertEquals(null, snapshot.exercisePlacements[10L]?.supersetGroupId)
        assertEquals(0, snapshot.exercisePlacements[10L]?.sortOrder)
        assertEquals(2, snapshot.exercisePlacements[11L]?.sortOrder)
        assertEquals("ss_existing", snapshot.exercisePlacements[12L]?.supersetGroupId)
        assertEquals(10L, snapshot.restPlacements[50L]?.targetExerciseId)
        assertEquals(1, snapshot.restPlacements[50L]?.afterSetIndex)
        assertEquals("Superset combination undone", snapshot.actionLabel)
    }

    @Test
    fun `computeAutoRestSlotSpecs generates N-1 rests for standard sets and zero for single set or dropset`() {
        val multiSet = sampleExercise(
            id = 100L,
            name = "Bench Press",
            sortOrder = 0,
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 80.0, plannedReps = 8),
                ProgramSetItem(setIndex = 1, plannedWeight = 80.0, plannedReps = 8),
                ProgramSetItem(setIndex = 2, plannedWeight = 80.0, plannedReps = 8)
            ),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 90
        )
        val singleSet = sampleExercise(
            id = 101L,
            name = "Deadlift",
            sortOrder = 1,
            sets = listOf(ProgramSetItem(setIndex = 0, plannedWeight = 140.0, plannedReps = 5)),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 120
        )
        val dropsetEvenIfFlagged = sampleExercise(
            id = 102L,
            name = "Lateral Raise",
            sortOrder = 2,
            isDropset = true,
            dropsetStages = listOf(
                DropsetStageItem(stageIndex = 0, plannedWeight = 12.5, plannedReps = 12),
                DropsetStageItem(stageIndex = 1, plannedWeight = 10.0, plannedReps = 12),
                DropsetStageItem(stageIndex = 2, plannedWeight = 7.5, plannedReps = 15)
            ),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 60
        )

        val specs = WorkoutSequenceBuilder.computeAutoRestSlotSpecs(
            listOf(multiSet, singleSet, dropsetEvenIfFlagged)
        )
        assertEquals(2, specs.size)
        assertEquals(100L, specs[0].targetExerciseId)
        assertNull(specs[0].targetSupersetGroupId)
        assertEquals(0, specs[0].afterSetIndex)
        assertEquals(90, specs[0].durationSeconds)

        assertEquals(100L, specs[1].targetExerciseId)
        assertNull(specs[1].targetSupersetGroupId)
        assertEquals(1, specs[1].afterSetIndex)
        assertEquals(90, specs[1].durationSeconds)
    }

    @Test
    fun `computeAutoRestSlotSpecs and sequence builder place superset auto-rest only between complete rounds`() {
        val exA = sampleExercise(
            id = 200L,
            name = "Incline DB Press",
            sortOrder = 0,
            supersetGroupId = "ss_upper",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 30.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 30.0, plannedReps = 10),
                ProgramSetItem(setIndex = 2, plannedWeight = 30.0, plannedReps = 10)
            ),
            autoRestBetweenSets = true,
            autoRestDurationSeconds = 120
        )
        val exB = sampleExercise(
            id = 201L,
            name = "Chest Supported Row",
            sortOrder = 1,
            supersetGroupId = "ss_upper",
            sets = listOf(
                ProgramSetItem(setIndex = 0, plannedWeight = 45.0, plannedReps = 10),
                ProgramSetItem(setIndex = 1, plannedWeight = 45.0, plannedReps = 10),
                ProgramSetItem(setIndex = 2, plannedWeight = 45.0, plannedReps = 10)
            ),
            autoRestBetweenSets = false
        )

        val specs = WorkoutSequenceBuilder.computeAutoRestSlotSpecs(listOf(exA, exB))
        assertEquals(2, specs.size)
        assertTrue(specs.all { it.targetExerciseId == null && it.targetSupersetGroupId == "ss_upper" && it.durationSeconds == 120 })
        assertEquals(listOf(0, 1), specs.map { it.afterSetIndex })

        val roundRests = specs.mapIndexed { idx, spec ->
            ProgramSequenceItem.RestItem(
                ProgramRestItem(
                    id = 900L + idx,
                    programId = 1L,
                    sortOrder = 0,
                    durationSeconds = spec.durationSeconds,
                    repeatBetweenSets = false,
                    targetExerciseId = null,
                    afterSetIndex = spec.afterSetIndex,
                    isAutoGenerated = true,
                    targetSupersetGroupId = spec.targetSupersetGroupId
                )
            )
        }
        val cards = WorkoutSequenceBuilder.buildSessionBlueprint(
            listOf(
                ProgramSequenceItem.ExerciseItem(exA),
                ProgramSequenceItem.ExerciseItem(exB)
            ) + roundRests
        )

        // Expected: A1, B1, Rest(120s), A2, B2, Rest(120s), A3, B3 (no mid-round rest, no trailing rest after R3)
        assertEquals(8, cards.size)
        assertEquals(200L, (cards[0] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
        assertEquals(201L, (cards[1] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
        assertTrue(cards[2] is PlannedCardBlueprint.RestBlueprint)
        assertEquals(120, (cards[2] as PlannedCardBlueprint.RestBlueprint).durationSeconds)
        assertEquals("Incline DB Press · Set 2", (cards[2] as PlannedCardBlueprint.RestBlueprint).nextLabel)
        assertEquals(200L, (cards[3] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
        assertEquals(201L, (cards[4] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
        assertTrue(cards[5] is PlannedCardBlueprint.RestBlueprint)
        assertEquals(120, (cards[5] as PlannedCardBlueprint.RestBlueprint).durationSeconds)
        assertEquals("Incline DB Press · Set 3", (cards[5] as PlannedCardBlueprint.RestBlueprint).nextLabel)
        assertEquals(200L, (cards[6] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
        assertEquals(201L, (cards[7] as PlannedCardBlueprint.ExerciseSetBlueprint).programExerciseId)
    }

    @Test
    fun `sequence undo snapshot preserves auto-generated rests and superset round targets`() {
        val snapshot = SequenceUndoSnapshot(
            exercisePlacements = mapOf(
                10L to SequenceUndoSnapshot.ExercisePlacement(sortOrder = 0, supersetGroupId = "ss_1")
            ),
            restPlacements = mapOf(
                70L to SequenceUndoSnapshot.RestPlacement(
                    sortOrder = 0,
                    targetExerciseId = null,
                    afterSetIndex = 0,
                    repeatBetweenSets = false,
                    targetSupersetGroupId = "ss_1",
                    isAutoGenerated = true
                )
            ),
            actionLabel = "Exercise deleted"
        )

        val placement = snapshot.restPlacements[70L]
        assertNotNull(placement)
        assertNull(placement?.targetExerciseId)
        assertEquals("ss_1", placement?.targetSupersetGroupId)
        assertEquals(true, placement?.isAutoGenerated)
        assertEquals("Exercise deleted", snapshot.actionLabel)
    }
}
