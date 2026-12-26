package com.example.domain

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class VenFormat(
    val label: String,
    val aspectLabel: String,
    val widthPx: Int,
    val heightPx: Int,
    val recapFormat: RecapFormat
) {
    STORY_9_16("Story", "9:16", 1080, 1920, RecapFormat.STORY_9_16),
    PORTRAIT_4_5("Portrait", "4:5", 1080, 1350, RecapFormat.PORTRAIT_4_5),
    SQUARE_1_1("Square", "1:1", 1080, 1080, RecapFormat.SQUARE_1_1);

    val aspectRatio: Float get() = widthPx.toFloat() / heightPx.toFloat()
}

enum class VenPhotoFitMode(val label: String) {
    COVER("Fill"),
    CONTAIN("Fit")
}

enum class VenTypographyStyle(val label: String) {
    EDITORIAL("Editorial"),
    MONOLITH("Monolith"),
    MINIMAL("Minimal")
}

enum class VenElementAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class VenElementTone(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    ACCENT("Accent")
}

enum class VenEditMode(val label: String) {
    ELEMENT("Element"),
    PHOTO("Photo")
}

enum class VenTemplateId(
    val label: String,
    val description: String
) {
    MINIMAL("Minimal", "Clean typography, essential stats"),
    EDITORIAL("Editorial", "Bold serif title, magazine rhythm"),
    ATHLETIC("Athletic", "High-impact asymmetric hierarchy"),
    STATS_FOCUS("Stats Focus", "Duration, volume & sets forward"),
    PHOTO_FIRST("Photo First", "Unobstructed photo, discreet corner stats"),
    BALANCED("Balanced", "Equal weight for photo & data")
}

enum class VenElementKind(
    val label: String,
    val caption: String
) {
    DURATION("Duration", "WORKOUT DURATION"),
    TOTAL_VOLUME("Total Volume", "TOTAL VOLUME"),
    TITLE("Program Name", "SESSION"),
    COMPLETED_SETS("Completed Sets", "SETS COMPLETED"),
    EXERCISES("Exercises", "EXERCISES"),
    DATE("Date", "DATE"),
    PR("Personal Record", "PERSONAL RECORD")
}

enum class VenBrandStyle(val label: String) {
    INLINE_RULE("Minimal Rule"),
    EDITORIAL_SEAL("Editorial Seal"),
    BADGE_PILL("Athletic Pill"),
    TELEMETRY_BAR("Telemetry Bar"),
    GLASS_TAG("Photo Tag"),
    LOCKUP_CENTER("Balanced Lockup")
}

@Immutable
data class VenBrandSignature(
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.915f,
    val scale: Float = 1.0f,
    val align: VenElementAlign = VenElementAlign.CENTER,
    val tone: VenElementTone = VenElementTone.LIGHT,
    val autoContrast: Boolean = true,
    val style: VenBrandStyle? = null
) {
    fun normalized(): VenBrandSignature = copy(
        xFraction = xFraction.coerceIn(0.10f, 0.90f),
        yFraction = yFraction.coerceIn(0.055f, 0.945f),
        scale = scale.coerceIn(0.75f, 1.45f)
    )

    fun resolvedStyle(templateId: VenTemplateId?): VenBrandStyle = style ?: when (templateId) {
        VenTemplateId.MINIMAL -> VenBrandStyle.INLINE_RULE
        VenTemplateId.EDITORIAL -> VenBrandStyle.EDITORIAL_SEAL
        VenTemplateId.ATHLETIC -> VenBrandStyle.BADGE_PILL
        VenTemplateId.STATS_FOCUS -> VenBrandStyle.TELEMETRY_BAR
        VenTemplateId.PHOTO_FIRST -> VenBrandStyle.GLASS_TAG
        VenTemplateId.BALANCED, null -> VenBrandStyle.LOCKUP_CENTER
    }
}

@Immutable
data class VenElement(
    val id: String = UUID.randomUUID().toString(),
    val kind: VenElementKind,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val scale: Float = 1f,
    val align: VenElementAlign = VenElementAlign.CENTER,
    val style: VenTypographyStyle = VenTypographyStyle.MONOLITH,
    val tone: VenElementTone = VenElementTone.LIGHT
) {
    fun normalized(): VenElement = copy(
        xFraction = xFraction.coerceIn(0.08f, 0.92f),
        yFraction = yFraction.coerceIn(0.06f, 0.94f),
        scale = scale.coerceIn(0.6f, 2.2f)
    )
}

@Immutable
data class VenProject(
    val sessionId: Long,
    val projectId: String = "default",
    val designName: String = "Design 1",
    val photoUriString: String? = null,
    val format: VenFormat = VenFormat.STORY_9_16,
    val fitMode: VenPhotoFitMode = VenPhotoFitMode.COVER,
    val photoScale: Float = 1f,
    val photoOffsetX: Float = 0f,
    val photoOffsetY: Float = 0f,
    val templateId: VenTemplateId? = VenTemplateId.BALANCED,
    val brandSignature: VenBrandSignature = VenBrandSignature(),
    val elements: List<VenElement> = emptyList(),
    val updatedAtMillis: Long = 0L
) {
    fun withNormalizedPhoto(): VenProject = copy(
        photoScale = photoScale.coerceIn(VenPhotoConstraints.MIN_SCALE, VenPhotoConstraints.MAX_SCALE),
        photoOffsetX = photoOffsetX.coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET),
        photoOffsetY = photoOffsetY.coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET)
    )
}

object VenPhotoConstraints {
    const val MIN_SCALE = 0.35f
    const val MAX_SCALE = 5.0f
    const val MAX_OFFSET = 1.5f
}

@Immutable
data class VenProjectSummary(
    val sessionId: Long,
    val projectId: String,
    val designName: String,
    val templateId: VenTemplateId?,
    val format: VenFormat,
    val hasPhoto: Boolean,
    val updatedAtMillis: Long
)

@Immutable
data class VenResolvedMetric(
    val caption: String,
    val primaryValue: String,
    val secondaryText: String? = null,
    val isUnavailable: Boolean = false
)

object VenMetricResolver {

    /**
     * Resolves verified display text strictly from [WorkoutRecapData].
     * Total Volume is presented as a SINGLE metric (never duplicated as "Weight Lifted")
     * and shows a clear unavailable state when no completed weighted sets exist.
     */
    fun resolve(
        kind: VenElementKind,
        recap: WorkoutRecapData,
        weightUnit: String
    ): VenResolvedMetric = when (kind) {
        VenElementKind.DURATION -> VenResolvedMetric(
            caption = "WORKOUT DURATION",
            primaryValue = Formatters.formatDurationVerbose(recap.durationSeconds.coerceAtLeast(0))
        )

        VenElementKind.TOTAL_VOLUME -> {
            val volume = recap.totalVolume
            if (volume != null && volume > 0.0) {
                VenResolvedMetric(
                    caption = "TOTAL VOLUME",
                    primaryValue = Formatters.formatWeight(volume, weightUnit)
                )
            } else {
                VenResolvedMetric(
                    caption = "TOTAL VOLUME",
                    primaryValue = "Unavailable",
                    secondaryText = "No weighted sets logged",
                    isUnavailable = true
                )
            }
        }

        VenElementKind.TITLE -> VenResolvedMetric(
            caption = "PROGRAM",
            primaryValue = recap.programName.ifBlank { "Workout" }
        )

        VenElementKind.COMPLETED_SETS -> VenResolvedMetric(
            caption = "SETS COMPLETED",
            primaryValue = if (recap.totalSets > 0) {
                "${recap.completedSets}/${recap.totalSets}"
            } else {
                "${recap.completedSets}"
            }
        )

        VenElementKind.EXERCISES -> VenResolvedMetric(
            caption = "EXERCISES",
            primaryValue = "${recap.completedExercises}",
            secondaryText = recap.exerciseHighlights
                .take(3)
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" · ") { it.exerciseName }
        )

        VenElementKind.DATE -> VenResolvedMetric(
            caption = "DATE",
            primaryValue = recap.completedDate.formatShortDate()
        )

        VenElementKind.PR -> {
            val firstPr = recap.personalRecords.firstOrNull()
            if (firstPr != null) {
                VenResolvedMetric(
                    caption = if (recap.personalRecords.size > 1) {
                        "${recap.personalRecords.size} PERSONAL RECORDS"
                    } else {
                        "PERSONAL RECORD"
                    },
                    primaryValue = firstPr.exerciseName,
                    secondaryText = firstPr.formatHighlight(weightUnit)
                )
            } else {
                VenResolvedMetric(
                    caption = "PERSONAL RECORD",
                    primaryValue = "None this session",
                    isUnavailable = true
                )
            }
        }
    }

    /**
     * Returns only element kinds that are genuinely addable for this session
     * (PR only when real PRs exist).
     */
    fun availableKinds(recap: WorkoutRecapData): List<VenElementKind> = buildList {
        add(VenElementKind.DURATION)
        add(VenElementKind.TOTAL_VOLUME)
        add(VenElementKind.TITLE)
        add(VenElementKind.COMPLETED_SETS)
        add(VenElementKind.EXERCISES)
        add(VenElementKind.DATE)
        if (recap.personalRecords.isNotEmpty()) {
            add(VenElementKind.PR)
        }
    }
}

object VenLayoutFactory {

    /**
     * Creates a refined default Ven layout using the Balanced template.
     */
    fun createInitialLayout(
        sessionId: Long,
        projectId: String = "default",
        designName: String = "Design 1",
        photoUriString: String? = null,
        format: VenFormat = VenFormat.STORY_9_16,
        nowMillis: Long = System.currentTimeMillis()
    ): VenProject {
        val base = VenProject(
            sessionId = sessionId,
            projectId = projectId,
            designName = designName,
            photoUriString = photoUriString,
            format = format,
            fitMode = VenPhotoFitMode.COVER,
            photoScale = 1f,
            photoOffsetX = 0f,
            photoOffsetY = 0f,
            templateId = VenTemplateId.BALANCED,
            elements = listOf(
                VenElement(
                    id = "ven_title_${sessionId}_init",
                    kind = VenElementKind.TITLE,
                    xFraction = 0.5f,
                    yFraction = 0.14f,
                    scale = 0.96f,
                    align = VenElementAlign.CENTER,
                    style = VenTypographyStyle.EDITORIAL,
                    tone = VenElementTone.LIGHT
                ),
                VenElement(
                    id = "ven_duration_${sessionId}_init",
                    kind = VenElementKind.DURATION,
                    xFraction = 0.24f,
                    yFraction = 0.80f,
                    scale = 0.96f,
                    align = VenElementAlign.LEFT,
                    style = VenTypographyStyle.MONOLITH,
                    tone = VenElementTone.LIGHT
                ),
                VenElement(
                    id = "ven_volume_${sessionId}_init",
                    kind = VenElementKind.TOTAL_VOLUME,
                    xFraction = 0.76f,
                    yFraction = 0.80f,
                    scale = 0.96f,
                    align = VenElementAlign.RIGHT,
                    style = VenTypographyStyle.MONOLITH,
                    tone = VenElementTone.LIGHT
                )
            ),
            brandSignature = VenBrandSignature(
                xFraction = 0.5f,
                yFraction = 0.915f,
                scale = 1.0f,
                align = VenElementAlign.CENTER,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.LOCKUP_CENTER
            ),
            updatedAtMillis = nowMillis
        )
        return base
    }

    /**
     * Returns the exact curated, deduplicated element set defined by [templateId],
     * filtered strictly to stats genuinely available in [availableKinds].
     */
    fun definedKindsForTemplate(
        templateId: VenTemplateId,
        availableKinds: Collection<VenElementKind>
    ): List<VenElementKind> {
        val availableSet = availableKinds.toSet()
        val raw = when (templateId) {
            VenTemplateId.MINIMAL -> listOf(
                VenElementKind.DURATION,
                VenElementKind.TOTAL_VOLUME
            )
            VenTemplateId.EDITORIAL -> listOf(
                VenElementKind.TITLE,
                VenElementKind.DATE,
                VenElementKind.DURATION,
                VenElementKind.TOTAL_VOLUME
            )
            VenTemplateId.ATHLETIC -> listOf(
                VenElementKind.TITLE,
                VenElementKind.TOTAL_VOLUME,
                VenElementKind.DURATION,
                VenElementKind.COMPLETED_SETS
            )
            VenTemplateId.STATS_FOCUS -> listOf(
                VenElementKind.TITLE,
                VenElementKind.DURATION,
                VenElementKind.TOTAL_VOLUME,
                VenElementKind.COMPLETED_SETS,
                VenElementKind.EXERCISES
            )
            VenTemplateId.PHOTO_FIRST -> listOf(
                VenElementKind.DATE,
                VenElementKind.DURATION,
                VenElementKind.TOTAL_VOLUME
            )
            VenTemplateId.BALANCED -> listOf(
                VenElementKind.TITLE,
                VenElementKind.DURATION,
                VenElementKind.TOTAL_VOLUME
            )
        }
        return raw.filter { it in availableSet }.distinct()
    }

    /**
     * Applies one of the 6 distinct Ven templates to an existing project:
     * - ALWAYS preserves the photograph, crop/zoom/pan transform, fitMode, format, and project identity.
     * - Strictly applies the template's EXACT curated element set: adds all defined elements,
     *   removes any extra elements not defined by the template, omits unavailable stats gracefully,
     *   and never duplicates elements.
     * - Reapplies exact positions, scales, typography, alignment, tone, and AVENZO brand placement.
     * - Adapts vertical spacing automatically for 9:16, 4:5, and 1:1 aspect ratios.
     * - Users remain free to customize manually after applying a template.
     */
    fun applyTemplate(
        current: VenProject,
        templateId: VenTemplateId,
        recap: WorkoutRecapData,
        nowMillis: Long = System.currentTimeMillis()
    ): VenProject {
        val available = VenMetricResolver.availableKinds(recap)
        val exactKinds = definedKindsForTemplate(templateId, available)
        val isSquare = current.format == VenFormat.SQUARE_1_1
        val isPortrait = current.format == VenFormat.PORTRAIT_4_5
        val compactY = if (isSquare) 0.85f else if (isPortrait) 0.86f else 0.87f
        val topY = if (isSquare) 0.13f else if (isPortrait) 0.12f else 0.11f
        val scaleAdj = if (isSquare) 0.88f else if (isPortrait) 0.94f else 1.0f

        // Assign distinct curated positions for each template
        val slotSpecs: Map<VenElementKind, ElementSlot> = when (templateId) {
            VenTemplateId.MINIMAL -> mapOf(
                VenElementKind.DATE to ElementSlot(0.08f, topY, 0.72f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.TITLE to ElementSlot(0.08f, topY + 0.08f, 0.86f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.DURATION to ElementSlot(0.08f, compactY - 0.06f, 0.88f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.92f, compactY - 0.06f, 0.88f, VenElementAlign.RIGHT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.08f, compactY - 0.19f, 0.76f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.92f, compactY - 0.19f, 0.76f, VenElementAlign.RIGHT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.50f, 0.28f, 0.78f, VenElementAlign.CENTER, VenTypographyStyle.MINIMAL, VenElementTone.ACCENT)
            )

            VenTemplateId.EDITORIAL -> mapOf(
                VenElementKind.DATE to ElementSlot(0.08f, topY, 0.78f, VenElementAlign.LEFT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.TITLE to ElementSlot(0.08f, topY + (if (isSquare) 0.13f else 0.10f), 1.38f, VenElementAlign.LEFT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.92f, if (isSquare) 0.56f else 0.54f, 0.82f, VenElementAlign.RIGHT, VenTypographyStyle.EDITORIAL, VenElementTone.ACCENT),
                VenElementKind.DURATION to ElementSlot(0.08f, compactY - 0.07f, 0.94f, VenElementAlign.LEFT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.92f, compactY - 0.07f, 0.94f, VenElementAlign.RIGHT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.08f, compactY - 0.21f, 0.80f, VenElementAlign.LEFT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.92f, compactY - 0.21f, 0.80f, VenElementAlign.RIGHT, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT)
            )

            VenTemplateId.ATHLETIC -> mapOf(
                VenElementKind.TITLE to ElementSlot(0.08f, topY + 0.03f, 1.18f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.DATE to ElementSlot(0.08f, topY + (if (isSquare) 0.13f else 0.10f), 0.72f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.ACCENT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.08f, if (isSquare) 0.58f else 0.62f, 1.24f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.ACCENT),
                VenElementKind.DURATION to ElementSlot(0.08f, compactY - 0.09f, 0.98f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.92f, compactY - 0.09f, 0.96f, VenElementAlign.RIGHT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.92f, if (isSquare) 0.58f else 0.62f, 0.86f, VenElementAlign.RIGHT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.08f, if (isSquare) 0.42f else 0.46f, 0.90f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT)
            )

            VenTemplateId.STATS_FOCUS -> mapOf(
                VenElementKind.TITLE to ElementSlot(0.50f, topY + 0.02f, 1.04f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.DATE to ElementSlot(0.50f, topY + (if (isSquare) 0.11f else 0.09f), 0.72f, VenElementAlign.CENTER, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.DURATION to ElementSlot(0.24f, if (isSquare) 0.55f else 0.58f, 1.08f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.76f, if (isSquare) 0.55f else 0.58f, 1.08f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.ACCENT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.24f, if (isSquare) 0.74f else 0.74f, 1.02f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.76f, if (isSquare) 0.74f else 0.74f, 1.02f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.50f, if (isSquare) 0.37f else 0.42f, 0.88f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.ACCENT)
            )

            VenTemplateId.PHOTO_FIRST -> mapOf(
                VenElementKind.DATE to ElementSlot(0.08f, topY - 0.01f, 0.68f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.TITLE to ElementSlot(0.92f, topY - 0.01f, 0.68f, VenElementAlign.RIGHT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.DURATION to ElementSlot(0.08f, compactY - 0.03f, 0.74f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.92f, compactY - 0.03f, 0.74f, VenElementAlign.RIGHT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.08f, compactY - 0.14f, 0.66f, VenElementAlign.LEFT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.92f, compactY - 0.14f, 0.66f, VenElementAlign.RIGHT, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.50f, compactY - 0.14f, 0.68f, VenElementAlign.CENTER, VenTypographyStyle.MINIMAL, VenElementTone.ACCENT)
            )

            VenTemplateId.BALANCED -> mapOf(
                VenElementKind.TITLE to ElementSlot(0.50f, topY + 0.03f, 0.98f, VenElementAlign.CENTER, VenTypographyStyle.EDITORIAL, VenElementTone.LIGHT),
                VenElementKind.DATE to ElementSlot(0.50f, topY + (if (isSquare) 0.12f else 0.10f), 0.72f, VenElementAlign.CENTER, VenTypographyStyle.MINIMAL, VenElementTone.LIGHT),
                VenElementKind.DURATION to ElementSlot(0.10f, compactY - 0.07f, 0.98f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.TOTAL_VOLUME to ElementSlot(0.90f, compactY - 0.07f, 0.98f, VenElementAlign.RIGHT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.COMPLETED_SETS to ElementSlot(0.10f, compactY - 0.21f, 0.84f, VenElementAlign.LEFT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.EXERCISES to ElementSlot(0.90f, compactY - 0.21f, 0.84f, VenElementAlign.RIGHT, VenTypographyStyle.MONOLITH, VenElementTone.LIGHT),
                VenElementKind.PR to ElementSlot(0.50f, if (isSquare) 0.48f else 0.56f, 0.84f, VenElementAlign.CENTER, VenTypographyStyle.MONOLITH, VenElementTone.ACCENT)
            )
        }

        val brandPlacement = when (templateId) {
            VenTemplateId.MINIMAL -> VenBrandSignature(
                xFraction = 0.90f,
                yFraction = topY + 0.005f,
                scale = if (isSquare) 0.90f else 0.96f,
                align = VenElementAlign.RIGHT,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.INLINE_RULE
            )
            VenTemplateId.EDITORIAL -> VenBrandSignature(
                xFraction = 0.90f,
                yFraction = topY + 0.005f,
                scale = if (isSquare) 0.92f else 0.98f,
                align = VenElementAlign.RIGHT,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.EDITORIAL_SEAL
            )
            VenTemplateId.ATHLETIC -> VenBrandSignature(
                xFraction = 0.90f,
                yFraction = topY + 0.015f,
                scale = if (isSquare) 0.96f else 1.04f,
                align = VenElementAlign.RIGHT,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.BADGE_PILL
            )
            VenTemplateId.STATS_FOCUS -> VenBrandSignature(
                xFraction = 0.50f,
                yFraction = if (isSquare) 0.915f else 0.91f,
                scale = if (isSquare) 0.96f else 1.02f,
                align = VenElementAlign.CENTER,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.TELEMETRY_BAR
            )
            VenTemplateId.PHOTO_FIRST -> VenBrandSignature(
                xFraction = 0.50f,
                yFraction = if (isSquare) 0.925f else 0.925f,
                scale = if (isSquare) 0.88f else 0.92f,
                align = VenElementAlign.CENTER,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.GLASS_TAG
            )
            VenTemplateId.BALANCED -> VenBrandSignature(
                xFraction = 0.50f,
                yFraction = if (isSquare) 0.915f else 0.915f,
                scale = if (isSquare) 0.94f else 1.0f,
                align = VenElementAlign.CENTER,
                tone = VenElementTone.LIGHT,
                autoContrast = true,
                style = VenBrandStyle.LOCKUP_CENTER
            )
        }.normalized()

        val rearranged = exactKinds.mapNotNull { kind ->
            val slot = slotSpecs[kind] ?: return@mapNotNull null
            VenElement(
                id = "ven_${kind.name.lowercase()}_${current.sessionId}_${templateId.name.lowercase()}",
                kind = kind,
                xFraction = slot.x,
                yFraction = slot.y.coerceIn(0.08f, 0.90f),
                scale = (slot.scale * scaleAdj).coerceIn(0.6f, 2.2f),
                align = slot.align,
                style = slot.style,
                tone = slot.tone
            ).normalized()
        }

        return current.copy(
            templateId = templateId,
            elements = rearranged,
            brandSignature = brandPlacement,
            updatedAtMillis = nowMillis
        )
    }

    private data class ElementSlot(
        val x: Float,
        val y: Float,
        val scale: Float,
        val align: VenElementAlign,
        val style: VenTypographyStyle,
        val tone: VenElementTone
    )
}

object VenProjectJson {

    fun encode(project: VenProject): String {
        val root = JSONObject()
        root.put("sessionId", project.sessionId)
        root.put("projectId", project.projectId)
        root.put("designName", project.designName)
        if (project.photoUriString != null) {
            root.put("photoUriString", project.photoUriString)
        } else {
            root.put("photoUriString", JSONObject.NULL)
        }
        root.put("format", project.format.name)
        root.put("fitMode", project.fitMode.name)
        root.put("photoScale", project.photoScale.toDouble())
        root.put("photoOffsetX", project.photoOffsetX.toDouble())
        root.put("photoOffsetY", project.photoOffsetY.toDouble())
        if (project.templateId != null) {
            root.put("templateId", project.templateId.name)
        } else {
            root.put("templateId", JSONObject.NULL)
        }
        root.put("updatedAtMillis", project.updatedAtMillis)

        val brandObj = JSONObject().apply {
            put("xFraction", project.brandSignature.xFraction.toDouble())
            put("yFraction", project.brandSignature.yFraction.toDouble())
            put("scale", project.brandSignature.scale.toDouble())
            put("align", project.brandSignature.align.name)
            put("tone", project.brandSignature.tone.name)
            put("autoContrast", project.brandSignature.autoContrast)
            if (project.brandSignature.style != null) {
                put("style", project.brandSignature.style.name)
            } else {
                put("style", JSONObject.NULL)
            }
        }
        root.put("brandSignature", brandObj)

        val elementsArray = JSONArray()
        for (el in project.elements) {
            val obj = JSONObject()
            obj.put("id", el.id)
            obj.put("kind", el.kind.name)
            obj.put("xFraction", el.xFraction.toDouble())
            obj.put("yFraction", el.yFraction.toDouble())
            obj.put("scale", el.scale.toDouble())
            obj.put("align", el.align.name)
            obj.put("style", el.style.name)
            obj.put("tone", el.tone.name)
            elementsArray.put(obj)
        }
        root.put("elements", elementsArray)
        return root.toString()
    }

    fun decode(rawJson: String): VenProject? {
        return try {
            val root = JSONObject(rawJson)
            val sessionId = root.getLong("sessionId")
            val projectId = root.optString("projectId").ifBlank { "default" }
            val designName = root.optString("designName").ifBlank { "Design 1" }
            val photoUri = if (root.isNull("photoUriString")) null else root.optString("photoUriString").takeIf { it.isNotBlank() }
            val format = VenFormat.entries.firstOrNull { it.name == root.optString("format") } ?: VenFormat.STORY_9_16
            val fitMode = VenPhotoFitMode.entries.firstOrNull { it.name == root.optString("fitMode") } ?: VenPhotoFitMode.COVER
            val photoScale = root.optDouble("photoScale", 1.0).toFloat()
                .coerceIn(VenPhotoConstraints.MIN_SCALE, VenPhotoConstraints.MAX_SCALE)
            val photoOffsetX = root.optDouble("photoOffsetX", 0.0).toFloat()
                .coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET)
            val photoOffsetY = root.optDouble("photoOffsetY", 0.0).toFloat()
                .coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET)
            val templateId = if (root.isNull("templateId")) null else {
                VenTemplateId.entries.firstOrNull { it.name == root.optString("templateId") }
            }
            val updatedAtMillis = root.optLong("updatedAtMillis", 0L)

            val brandObj = root.optJSONObject("brandSignature")
            val brand = if (brandObj != null) {
                VenBrandSignature(
                    xFraction = brandObj.optDouble("xFraction", 0.5).toFloat(),
                    yFraction = brandObj.optDouble("yFraction", 0.915).toFloat(),
                    scale = brandObj.optDouble("scale", 1.0).toFloat(),
                    align = VenElementAlign.entries.firstOrNull { it.name == brandObj.optString("align") } ?: VenElementAlign.CENTER,
                    tone = VenElementTone.entries.firstOrNull { it.name == brandObj.optString("tone") } ?: VenElementTone.LIGHT,
                    autoContrast = brandObj.optBoolean("autoContrast", true),
                    style = if (brandObj.isNull("style")) null else {
                        VenBrandStyle.entries.firstOrNull { it.name == brandObj.optString("style") }
                    }
                ).normalized()
            } else {
                VenBrandSignature()
            }

            val elementsArray = root.optJSONArray("elements") ?: JSONArray()
            val elements = buildList {
                for (i in 0 until elementsArray.length()) {
                    val obj = elementsArray.optJSONObject(i) ?: continue
                    val kind = VenElementKind.entries.firstOrNull { it.name == obj.optString("kind") } ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val x = obj.optDouble("xFraction", 0.5).toFloat()
                    val y = obj.optDouble("yFraction", 0.5).toFloat()
                    val scale = obj.optDouble("scale", 1.0).toFloat()
                    val align = VenElementAlign.entries.firstOrNull { it.name == obj.optString("align") } ?: VenElementAlign.CENTER
                    val style = VenTypographyStyle.entries.firstOrNull { it.name == obj.optString("style") } ?: VenTypographyStyle.MONOLITH
                    val tone = VenElementTone.entries.firstOrNull { it.name == obj.optString("tone") } ?: VenElementTone.LIGHT
                    add(
                        VenElement(
                            id = id,
                            kind = kind,
                            xFraction = x,
                            yFraction = y,
                            scale = scale,
                            align = align,
                            style = style,
                            tone = tone
                        ).normalized()
                    )
                }
            }

            VenProject(
                sessionId = sessionId,
                projectId = projectId,
                designName = designName,
                photoUriString = photoUri,
                format = format,
                fitMode = fitMode,
                photoScale = photoScale,
                photoOffsetX = photoOffsetX,
                photoOffsetY = photoOffsetY,
                templateId = templateId,
                brandSignature = brand,
                elements = elements,
                updatedAtMillis = updatedAtMillis
            )
        } catch (_: Throwable) {
            null
        }
    }
}
