package com.example.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.Formatters
import com.example.domain.RecapCustomization
import com.example.domain.RecapExerciseHighlight
import com.example.domain.RecapFormat
import com.example.domain.RecapPhotoLayout
import com.example.domain.RecapPhotoTransform
import com.example.domain.RecapThemeFinish
import com.example.domain.WorkoutRecapData
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure local high-resolution editorial poster renderer for workout recaps.
 * Uses Android Canvas + bundled Inter & JetBrains Mono fonts so live preview
 * and exported PNGs (1080x1920, 1080x1350, 1080x1080) are 100% offline and pixel-accurate.
 */
object AvenzoRecapRenderer {

    private data class RecapPalette(
        val background: Int,
        val panelTint: Int,
        val hairline: Int,
        val inkPrimary: Int,
        val inkSecondary: Int,
        val inkMuted: Int,
        val accent: Int,
        val prAccent: Int
    )

    private val ObsidianPalette = RecapPalette(
        background = Color.parseColor("#090C12"),
        panelTint = Color.parseColor("#111724"),
        hairline = Color.parseColor("#242D3E"),
        inkPrimary = Color.parseColor("#F5F7FB"),
        inkSecondary = Color.parseColor("#B0BACD"),
        inkMuted = Color.parseColor("#738099"),
        accent = Color.parseColor("#5B96FF"),
        prAccent = Color.parseColor("#4CC496")
    )

    private val AlabasterPalette = RecapPalette(
        background = Color.parseColor("#F6F7FA"),
        panelTint = Color.parseColor("#ECEFF5"),
        hairline = Color.parseColor("#D3DBE8"),
        inkPrimary = Color.parseColor("#0D121C"),
        inkSecondary = Color.parseColor("#434D62"),
        inkMuted = Color.parseColor("#6D778D"),
        accent = Color.parseColor("#2563EB"),
        prAccent = Color.parseColor("#1A7A56")
    )

    private data class Typefaces(
        val sansRegular: Typeface,
        val sansMedium: Typeface,
        val sansSemiBold: Typeface,
        val monoMedium: Typeface,
        val monoSemiBold: Typeface
    )

    private data class MetricSlot(
        val label: String,
        val value: String,
        val detail: String? = null
    )

    /**
     * Renders a complete high-res PNG bitmap (editorial ground OR full photo-backed composition).
     */
    fun renderBitmap(
        context: Context,
        recap: WorkoutRecapData,
        format: RecapFormat,
        customization: RecapCustomization,
        weightUnit: String,
        photoBitmap: Bitmap? = null,
        photoTransform: RecapPhotoTransform = RecapPhotoTransform()
    ): Bitmap {
        val w = format.widthPx
        val h = format.heightPx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fonts = loadTypefaces(context)

        if (photoBitmap != null && !photoBitmap.isRecycled) {
            val cropMatrix = LocalPhotoDecoder.computePhotoCropDrawMatrix(
                photoWidth = photoBitmap.width.toFloat(),
                photoHeight = photoBitmap.height.toFloat(),
                targetWidth = w.toFloat(),
                targetHeight = h.toFloat(),
                transform = photoTransform
            )
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photoBitmap, cropMatrix, photoPaint)

            val (topLum, bottomLum) = LocalPhotoDecoder.estimateTopBottomLuminance(photoBitmap)
            drawPhotoOverlay(
                canvas = canvas,
                width = w,
                height = h,
                recap = recap,
                format = format,
                customization = customization,
                weightUnit = weightUnit,
                fonts = fonts,
                topLuminance = topLum,
                bottomLuminance = bottomLum
            )
        } else {
            val palette = when (customization.finish) {
                RecapThemeFinish.OBSIDIAN -> ObsidianPalette
                RecapThemeFinish.ALABASTER -> AlabasterPalette
            }
            drawEditorialPoster(
                canvas = canvas,
                width = w,
                height = h,
                recap = recap,
                format = format,
                customization = customization,
                weightUnit = weightUnit,
                palette = palette,
                fonts = fonts
            )
        }
        return bitmap
    }

    /**
     * Renders ONLY the transparent scrims + typographic overlay for photo mode so the Compose preview
     * can transform the underlying photo at 60fps during pan/pinch framing without re-rendering text.
     */
    fun renderPhotoOverlayBitmap(
        context: Context,
        recap: WorkoutRecapData,
        format: RecapFormat,
        customization: RecapCustomization,
        weightUnit: String,
        topLuminance: Float = 0.5f,
        bottomLuminance: Float = 0.5f
    ): Bitmap {
        val w = format.widthPx
        val h = format.heightPx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val fonts = loadTypefaces(context)

        drawPhotoOverlay(
            canvas = canvas,
            width = w,
            height = h,
            recap = recap,
            format = format,
            customization = customization,
            weightUnit = weightUnit,
            fonts = fonts,
            topLuminance = topLuminance,
            bottomLuminance = bottomLuminance
        )
        return bitmap
    }

    private fun loadTypefaces(context: Context): Typefaces {
        val interBase = try {
            ResourcesCompat.getFont(context, R.font.inter)
        } catch (_: Exception) {
            null
        } ?: Typeface.SANS_SERIF

        val monoBase = try {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        } catch (_: Exception) {
            null
        } ?: Typeface.MONOSPACE

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typefaces(
                sansRegular = Typeface.create(interBase, 400, false),
                sansMedium = Typeface.create(interBase, 500, false),
                sansSemiBold = Typeface.create(interBase, 650, false),
                monoMedium = Typeface.create(monoBase, 500, false),
                monoSemiBold = Typeface.create(monoBase, 650, false)
            )
        } else {
            Typefaces(
                sansRegular = interBase,
                sansMedium = interBase,
                sansSemiBold = Typeface.create(interBase, Typeface.BOLD),
                monoMedium = monoBase,
                monoSemiBold = Typeface.create(monoBase, Typeface.BOLD)
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 1. EDITORIAL MONOGRAPH POSTER (OBSIDIAN / ALABASTER)
    // ---------------------------------------------------------------------------------------------

    private fun drawEditorialPoster(
        canvas: Canvas,
        width: Int,
        height: Int,
        recap: WorkoutRecapData,
        format: RecapFormat,
        customization: RecapCustomization,
        weightUnit: String,
        palette: RecapPalette,
        fonts: Typefaces
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        canvas.drawColor(palette.background)

        val frameInset = 32f
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = palette.hairline
        }
        canvas.drawRect(frameInset, frameInset, w - frameInset, h - frameInset, framePaint)

        val padX = when (format) {
            RecapFormat.STORY_9_16 -> 84f
            RecapFormat.PORTRAIT_4_5 -> 82f
            RecapFormat.SQUARE_1_1 -> 78f
        }
        val topPad = when (format) {
            RecapFormat.STORY_9_16 -> 196f
            RecapFormat.PORTRAIT_4_5 -> 86f
            RecapFormat.SQUARE_1_1 -> 76f
        }
        val bottomPad = when (format) {
            RecapFormat.STORY_9_16 -> 178f
            RecapFormat.PORTRAIT_4_5 -> 78f
            RecapFormat.SQUARE_1_1 -> 70f
        }

        val contentWidth = w - (padX * 2f)
        val footerHeight = 62f
        val footerTopY = h - bottomPad - footerHeight

        val contentCeilingY = footerTopY - 20f

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            style = Paint.Style.FILL
        }
        canvas.drawRect(padX, topPad - 28f, padX + 56f, topPad - 22f, accentPaint)

        var y = topPad

        // Eyebrow
        val eyebrowPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansMedium
            textSize = 22f
            color = palette.inkMuted
            letterSpacing = 0.16f
        }
        canvas.drawText("TRAINING RECORD", padX, y + 22f, eyebrowPaint)

        if (customization.includeDate) {
            val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.monoMedium
                textSize = 20f
                color = palette.inkSecondary
                letterSpacing = 0.08f
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(
                recap.completedDate.formatDayHeader().uppercase(Locale.US),
                padX + contentWidth,
                y + 22f,
                datePaint
            )
        }

        y += when (format) {
            RecapFormat.STORY_9_16 -> 56f
            RecapFormat.PORTRAIT_4_5 -> 46f
            RecapFormat.SQUARE_1_1 -> 40f
        }

        // Hero Workout Title
        val safeName = recap.programName.ifBlank { "Workout Session" }
        val titleFontSize = when {
            safeName.length > 26 -> when (format) {
                RecapFormat.STORY_9_16 -> 72f
                RecapFormat.PORTRAIT_4_5 -> 66f
                RecapFormat.SQUARE_1_1 -> 58f
            }
            safeName.length > 16 -> when (format) {
                RecapFormat.STORY_9_16 -> 86f
                RecapFormat.PORTRAIT_4_5 -> 78f
                RecapFormat.SQUARE_1_1 -> 68f
            }
            else -> when (format) {
                RecapFormat.STORY_9_16 -> 100f
                RecapFormat.PORTRAIT_4_5 -> 88f
                RecapFormat.SQUARE_1_1 -> 80f
            }
        }
        val titleTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansSemiBold
            textSize = titleFontSize
            color = palette.inkPrimary
            letterSpacing = -0.03f
        }
        val titleLayout = StaticLayout.Builder.obtain(
            safeName,
            0,
            safeName.length,
            titleTextPaint,
            (contentWidth - 26f).roundToInt().coerceAtLeast(100)
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 0.96f)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        canvas.drawRect(
            padX,
            y + 8f,
            padX + 6f,
            y + titleLayout.height.toFloat() - 6f,
            accentPaint
        )
        canvas.save()
        canvas.translate(padX + 26f, y)
        titleLayout.draw(canvas)
        canvas.restore()

        y += titleLayout.height.toFloat() + 16f

        val achievement = if (customization.includePersonalRecords) {
            recap.achievementHeadline
        } else {
            when {
                recap.totalSets > 0 && recap.completedSets == recap.totalSets ->
                    "All ${recap.totalSets} Sets Completed"
                recap.completedSets > 0 -> "${recap.completedSets} Sets Completed"
                else -> "Workout Completed"
            }
        }
        if (achievement != null) {
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansMedium
                textSize = 26f
                color = if (customization.includePersonalRecords && recap.personalRecords.isNotEmpty()) {
                    palette.accent
                } else {
                    palette.inkSecondary
                }
                letterSpacing = 0.02f
            }
            canvas.drawText(achievement, padX + 26f, y + 24f, subPaint)
            y += 42f
        }

        y += when (format) {
            RecapFormat.STORY_9_16 -> 32f
            RecapFormat.PORTRAIT_4_5 -> 24f
            RecapFormat.SQUARE_1_1 -> 18f
        }

        // Effort Rhythm Signature
        val rhythmLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansMedium
            textSize = 18f
            color = palette.inkMuted
            letterSpacing = 0.16f
        }
        canvas.drawText("SESSION RHYTHM", padX, y + 16f, rhythmLabelPaint)
        y += 26f

        val signatureHeight = when (format) {
            RecapFormat.STORY_9_16 -> 68f
            RecapFormat.PORTRAIT_4_5 -> 52f
            RecapFormat.SQUARE_1_1 -> 42f
        }
        drawEffortCadenceSignature(
            canvas = canvas,
            left = padX,
            top = y,
            width = contentWidth,
            height = signatureHeight,
            highlights = recap.exerciseHighlights,
            includePrAccent = customization.includePersonalRecords,
            completedSets = recap.completedSets,
            totalSets = recap.totalSets,
            palette = palette
        )
        y += signatureHeight + when (format) {
            RecapFormat.STORY_9_16 -> 36f
            RecapFormat.PORTRAIT_4_5 -> 26f
            RecapFormat.SQUARE_1_1 -> 20f
        }

        // Architectural Metrics Grid
        val metrics = buildMetricsList(recap, customization, weightUnit)
        val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.hairline
            strokeWidth = 1.8f
        }

        if (metrics.isNotEmpty()) {
            canvas.drawLine(padX, y, padX + contentWidth, y, hairlinePaint)

            val useTwoByTwo = (format == RecapFormat.STORY_9_16 && metrics.size == 4)
            if (useTwoByTwo) {
                val rowHeight = 140f
                drawMetricRow(canvas, padX, y, contentWidth, rowHeight, metrics.subList(0, 2), palette, fonts, valueSize = 52f)
                y += rowHeight
                canvas.drawLine(padX, y, padX + contentWidth, y, hairlinePaint)
                drawMetricRow(canvas, padX, y, contentWidth, rowHeight, metrics.subList(2, 4), palette, fonts, valueSize = 52f)
                y += rowHeight
            } else {
                val displayed = if (format == RecapFormat.SQUARE_1_1 && metrics.size > 3) {
                    metrics.take(3)
                } else {
                    metrics
                }
                val rowHeight = when (format) {
                    RecapFormat.STORY_9_16 -> 152f
                    RecapFormat.PORTRAIT_4_5 -> 126f
                    RecapFormat.SQUARE_1_1 -> 112f
                }
                val valueSize = when {
                    displayed.size >= 4 -> 40f
                    format == RecapFormat.SQUARE_1_1 -> 42f
                    format == RecapFormat.STORY_9_16 -> 52f
                    else -> 48f
                }
                drawMetricRow(canvas, padX, y, contentWidth, rowHeight, displayed, palette, fonts, valueSize = valueSize)
                y += rowHeight
            }

            canvas.drawLine(padX, y, padX + contentWidth, y, hairlinePaint)
        }

        y += when (format) {
            RecapFormat.STORY_9_16 -> 32f
            RecapFormat.PORTRAIT_4_5 -> 22f
            RecapFormat.SQUARE_1_1 -> 16f
        }

        // Personal Record Spotlight
        val availableBeforeCeiling = contentCeilingY - y
        val prList = if (customization.includePersonalRecords) recap.personalRecords else emptyList()
        if (prList.isNotEmpty() && availableBeforeCeiling >= 115f) {
            val maxPrRows = when (format) {
                RecapFormat.STORY_9_16 -> 3
                RecapFormat.PORTRAIT_4_5 -> 2
                RecapFormat.SQUARE_1_1 -> 1
            }
            val shownPrs = prList.take(maxPrRows)
            val rowH = 40f
            val blockH = 52f + (shownPrs.size * rowH) + 14f

            val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.panelTint
                style = Paint.Style.FILL
            }
            canvas.drawRect(padX, y, padX + contentWidth, y + blockH, panelPaint)
            canvas.drawRect(padX, y, padX + 5f, y + blockH, accentPaint)

            val prHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansSemiBold
                textSize = 19f
                color = palette.accent
                letterSpacing = 0.16f
            }
            canvas.drawText(
                if (prList.size == 1) "PERSONAL RECORD" else "PERSONAL RECORDS (${prList.size})",
                padX + 24f,
                y + 35f,
                prHeaderPaint
            )

            var prY = y + 72f
            val prNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansMedium
                textSize = 26f
                color = palette.inkPrimary
            }
            val prValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.monoSemiBold
                textSize = 24f
                color = palette.prAccent
                textAlign = Paint.Align.RIGHT
            }
            shownPrs.forEach { pr ->
                val valueStr = pr.formatHighlight(weightUnit)
                val valueWidth = prValuePaint.measureText(valueStr)
                val maxNameWidth = (contentWidth - 52f - valueWidth - 20f).coerceAtLeast(120f)
                val ellipsizedName = TextUtils.ellipsize(
                    pr.exerciseName,
                    prNamePaint,
                    maxNameWidth,
                    TextUtils.TruncateAt.END
                ).toString()

                canvas.drawText(ellipsizedName, padX + 24f, prY, prNamePaint)
                canvas.drawText(valueStr, padX + contentWidth - 20f, prY, prValuePaint)
                prY += rowH
            }

            y += blockH + when (format) {
                RecapFormat.STORY_9_16 -> 28f
                RecapFormat.PORTRAIT_4_5 -> 20f
                RecapFormat.SQUARE_1_1 -> 14f
            }
        }

        // Exercise Highlights Ledger (private machine settings/notes strictly excluded)
        val remainingForLedger = contentCeilingY - y
        if (customization.includeExercises && recap.exerciseHighlights.isNotEmpty() && remainingForLedger >= 90f) {
            val ledgerHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansMedium
                textSize = 19f
                color = palette.inkMuted
                letterSpacing = 0.16f
            }
            canvas.drawText("EXERCISE LEDGER", padX, y + 18f, ledgerHeaderPaint)
            y += 34f

            val rowStep = when (format) {
                RecapFormat.STORY_9_16 -> if (prList.isEmpty() && recap.exerciseHighlights.size <= 4) 56f else 48f
                RecapFormat.PORTRAIT_4_5 -> 44f
                RecapFormat.SQUARE_1_1 -> 38f
            }
            val formatCap = when (format) {
                RecapFormat.STORY_9_16 -> 5
                RecapFormat.PORTRAIT_4_5 -> 4
                RecapFormat.SQUARE_1_1 -> 2
            }
            val hasOverflowPotential = recap.exerciseHighlights.size > formatCap
            val bottomReservation = if (hasOverflowPotential) 46f else 18f
            val fittingRows = ((contentCeilingY - bottomReservation - y) / rowStep).toInt().coerceAtLeast(1)
            val maxRows = minOf(formatCap, fittingRows, recap.exerciseHighlights.size)
            val displayedHighlights = recap.exerciseHighlights.take(maxRows)
            val overflowCount = recap.exerciseHighlights.size - displayedHighlights.size

            val exNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansMedium
                textSize = if (format == RecapFormat.SQUARE_1_1) 24f else 26f
                color = palette.inkPrimary
            }
            val exSummaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.monoMedium
                textSize = if (format == RecapFormat.SQUARE_1_1) 22f else 24f
                color = palette.inkSecondary
                textAlign = Paint.Align.RIGHT
            }
            val prDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.accent
                style = Paint.Style.FILL
            }

            displayedHighlights.forEachIndexed { idx, ex ->
                val rowY = y + (idx * rowStep) + 25f
                val summaryStr = ex.formatCompactLedger(weightUnit)
                val summaryWidth = exSummaryPaint.measureText(summaryStr)

                val prLeadSpace = if (ex.isPr && customization.includePersonalRecords) 18f else 0f
                if (prLeadSpace > 0f) {
                    canvas.drawCircle(padX + 5f, rowY - 8f, 4.5f, prDotPaint)
                }

                val maxNameW = (contentWidth - summaryWidth - prLeadSpace - 24f).coerceAtLeast(120f)
                val ellipsized = TextUtils.ellipsize(
                    ex.exerciseName,
                    exNamePaint,
                    maxNameW,
                    TextUtils.TruncateAt.END
                ).toString()

                canvas.drawText(ellipsized, padX + prLeadSpace, rowY, exNamePaint)
                canvas.drawText(summaryStr, padX + contentWidth, rowY, exSummaryPaint)

                if (idx < displayedHighlights.lastIndex) {
                    val divY = rowY + (rowStep - 25f) * 0.72f
                    val subtleRule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = palette.hairline
                        strokeWidth = 1f
                    }
                    canvas.drawLine(padX, divY, padX + contentWidth, divY, subtleRule)
                }
            }

            if (overflowCount > 0) {
                val moreY = y + (displayedHighlights.size * rowStep) + 20f
                if (moreY < contentCeilingY - 4f) {
                    val morePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = fonts.sansMedium
                        textSize = 20f
                        color = palette.inkMuted
                        letterSpacing = 0.04f
                    }
                    canvas.drawText(
                        "+$overflowCount more ${if (overflowCount == 1) "exercise" else "exercises"}",
                        padX,
                        moreY,
                        morePaint
                    )
                }
            }
        }

        // Pure Workout Colophon Footer (zero app branding, slogans, or weekly counts)
        drawWorkoutColophonFooter(
            canvas = canvas,
            left = padX,
            top = footerTopY,
            width = contentWidth,
            recap = recap,
            includePrAccent = customization.includePersonalRecords,
            palette = palette,
            fonts = fonts
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 2. PHOTO-BACKED ART-DIRECTED COMPOSITIONS (OBSTRUCT-FREE SUBJECT + ADAPTIVE SCRIMS)
    // ---------------------------------------------------------------------------------------------

    private fun drawPhotoOverlay(
        canvas: Canvas,
        width: Int,
        height: Int,
        recap: WorkoutRecapData,
        format: RecapFormat,
        customization: RecapCustomization,
        weightUnit: String,
        fonts: Typefaces,
        topLuminance: Float,
        bottomLuminance: Float
    ) {
        val w = width.toFloat()
        val h = height.toFloat()

        val padX = when (format) {
            RecapFormat.STORY_9_16 -> 74f
            RecapFormat.PORTRAIT_4_5 -> 72f
            RecapFormat.SQUARE_1_1 -> 68f
        }
        val topPad = when (format) {
            RecapFormat.STORY_9_16 -> 176f
            RecapFormat.PORTRAIT_4_5 -> 74f
            RecapFormat.SQUARE_1_1 -> 66f
        }
        val bottomPad = when (format) {
            RecapFormat.STORY_9_16 -> 162f
            RecapFormat.PORTRAIT_4_5 -> 72f
            RecapFormat.SQUARE_1_1 -> 64f
        }
        val contentWidth = w - padX * 2f

        val topScrimPeak = ((0.38f + topLuminance * 0.40f).coerceIn(0.40f, 0.78f) * 255f).roundToInt()
        val bottomScrimPeak = ((0.44f + bottomLuminance * 0.36f).coerceIn(0.46f, 0.80f) * 255f).roundToInt()

        val inkWhite = Color.parseColor("#F8FAFC")
        val inkSoft = Color.parseColor("#DCE3EF")
        val electricBlue = Color.parseColor("#6EA2FF")
        val shadowColor = Color.argb(150, 0, 0, 0)

        when (customization.photoLayout) {
            RecapPhotoLayout.LOWER_EDITORIAL -> {
                // Keep upper & center ~60% photo open; light top whisper scrim + lower band gradient
                drawVerticalLinearScrim(
                    canvas = canvas,
                    width = w,
                    startY = 0f,
                    endY = topPad + 110f,
                    topAlpha = (topScrimPeak * 0.65f).roundToInt(),
                    bottomAlpha = 0
                )
                drawVerticalLinearScrim(
                    canvas = canvas,
                    width = w,
                    startY = h * 0.50f,
                    endY = h,
                    topAlpha = 0,
                    bottomAlpha = bottomScrimPeak,
                    midStopFraction = 0.42f,
                    midAlpha = (bottomScrimPeak * 0.58f).roundToInt()
                )

                drawPhotoEyebrow(
                    canvas = canvas,
                    padX = padX,
                    topY = topPad,
                    contentWidth = contentWidth,
                    recap = recap,
                    includeDate = customization.includeDate,
                    inkWhite = inkWhite,
                    inkSoft = inkSoft,
                    shadowColor = shadowColor,
                    fonts = fonts
                )

                // Stack bottom-up from (h - bottomPad) so text never crowds faces in the upper photo
                drawPhotoBottomAnchorCluster(
                    canvas = canvas,
                    padX = padX,
                    bottomLimitY = h - bottomPad,
                    contentWidth = contentWidth,
                    recap = recap,
                    format = format,
                    customization = customization,
                    weightUnit = weightUnit,
                    includeTitle = true,
                    includeMetrics = true,
                    inkWhite = inkWhite,
                    inkSoft = inkSoft,
                    accentColor = electricBlue,
                    shadowColor = shadowColor,
                    fonts = fonts
                )
            }

            RecapPhotoLayout.SPLIT_FRAME -> {
                // Keep center ~50% unobstructed: title + metrics at top, PR at bottom
                val topScrimEnd = when (format) {
                    RecapFormat.STORY_9_16 -> h * 0.34f
                    RecapFormat.PORTRAIT_4_5 -> h * 0.35f
                    RecapFormat.SQUARE_1_1 -> h * 0.38f
                }
                drawVerticalLinearScrim(
                    canvas = canvas,
                    width = w,
                    startY = 0f,
                    endY = topScrimEnd,
                    topAlpha = topScrimPeak,
                    bottomAlpha = 0,
                    midStopFraction = 0.58f,
                    midAlpha = (topScrimPeak * 0.55f).roundToInt()
                )
                drawVerticalLinearScrim(
                    canvas = canvas,
                    width = w,
                    startY = h * 0.68f,
                    endY = h,
                    topAlpha = 0,
                    bottomAlpha = bottomScrimPeak,
                    midStopFraction = 0.45f,
                    midAlpha = (bottomScrimPeak * 0.52f).roundToInt()
                )

                var topY = topPad
                drawPhotoEyebrow(
                    canvas = canvas,
                    padX = padX,
                    topY = topY,
                    contentWidth = contentWidth,
                    recap = recap,
                    includeDate = customization.includeDate,
                    inkWhite = inkWhite,
                    inkSoft = inkSoft,
                    shadowColor = shadowColor,
                    fonts = fonts
                )
                topY += 42f

                val titleH = drawPhotoHeroTitle(
                    canvas = canvas,
                    left = padX,
                    top = topY,
                    contentWidth = contentWidth,
                    programName = recap.programName,
                    format = format,
                    inkWhite = inkWhite,
                    accentColor = electricBlue,
                    shadowColor = shadowColor,
                    fonts = fonts
                )
                topY += titleH + 18f

                val metricsText = buildInlineMetricsLine(recap, customization, weightUnit)
                if (metricsText != null) {
                    val metricsPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = fonts.monoMedium
                        textSize = if (format == RecapFormat.SQUARE_1_1) 23f else 25f
                        color = inkSoft
                        letterSpacing = 0.04f
                        setShadowLayer(8f, 0f, 2f, shadowColor)
                    }
                    val safeMetrics = TextUtils.ellipsize(
                        metricsText,
                        metricsPaint,
                        contentWidth,
                        TextUtils.TruncateAt.END
                    ).toString()
                    canvas.drawText(safeMetrics, padX, topY + 22f, metricsPaint)
                }

                // Bottom anchors PR badge (if any)
                drawPhotoBottomAnchorCluster(
                    canvas = canvas,
                    padX = padX,
                    bottomLimitY = h - bottomPad,
                    contentWidth = contentWidth,
                    recap = recap,
                    format = format,
                    customization = customization,
                    weightUnit = weightUnit,
                    includeTitle = false,
                    includeMetrics = false,
                    inkWhite = inkWhite,
                    inkSoft = inkSoft,
                    accentColor = electricBlue,
                    shadowColor = shadowColor,
                    fonts = fonts
                )
            }

            RecapPhotoLayout.MINIMAL_ANCHOR -> {
                // Ultra-clean magazine look: almost entire top 70% clear; compact lower anchor
                if (customization.includeDate) {
                    drawVerticalLinearScrim(
                        canvas = canvas,
                        width = w,
                        startY = 0f,
                        endY = topPad + 90f,
                        topAlpha = (topScrimPeak * 0.45f).roundToInt(),
                        bottomAlpha = 0
                    )
                    val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = fonts.monoMedium
                        textSize = 20f
                        color = inkSoft
                        letterSpacing = 0.12f
                        setShadowLayer(8f, 0f, 2f, shadowColor)
                    }
                    canvas.drawText(
                        recap.completedDate.formatDayHeader().uppercase(Locale.US),
                        padX,
                        topPad + 22f,
                        datePaint
                    )
                }

                drawVerticalLinearScrim(
                    canvas = canvas,
                    width = w,
                    startY = h * 0.56f,
                    endY = h,
                    topAlpha = 0,
                    bottomAlpha = bottomScrimPeak,
                    midStopFraction = 0.48f,
                    midAlpha = (bottomScrimPeak * 0.55f).roundToInt()
                )

                drawPhotoBottomAnchorCluster(
                    canvas = canvas,
                    padX = padX,
                    bottomLimitY = h - bottomPad,
                    contentWidth = contentWidth,
                    recap = recap,
                    format = format,
                    customization = customization,
                    weightUnit = weightUnit,
                    includeTitle = true,
                    includeMetrics = true,
                    inkWhite = inkWhite,
                    inkSoft = inkSoft,
                    accentColor = electricBlue,
                    shadowColor = shadowColor,
                    fonts = fonts
                )
            }
        }
    }

    private fun drawVerticalLinearScrim(
        canvas: Canvas,
        width: Float,
        startY: Float,
        endY: Float,
        topAlpha: Int,
        bottomAlpha: Int,
        midStopFraction: Float? = null,
        midAlpha: Int? = null
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val shader = if (midStopFraction != null && midAlpha != null) {
            LinearGradient(
                0f, startY, 0f, endY,
                intArrayOf(
                    Color.argb(topAlpha, 8, 11, 17),
                    Color.argb(midAlpha, 8, 11, 17),
                    Color.argb(bottomAlpha, 8, 11, 17)
                ),
                floatArrayOf(0f, midStopFraction.coerceIn(0.05f, 0.95f), 1f),
                Shader.TileMode.CLAMP
            )
        } else {
            LinearGradient(
                0f, startY, 0f, endY,
                Color.argb(topAlpha, 8, 11, 17),
                Color.argb(bottomAlpha, 8, 11, 17),
                Shader.TileMode.CLAMP
            )
        }
        paint.shader = shader
        canvas.drawRect(0f, startY, width, endY, paint)
    }

    private fun drawPhotoEyebrow(
        canvas: Canvas,
        padX: Float,
        topY: Float,
        contentWidth: Float,
        recap: WorkoutRecapData,
        includeDate: Boolean,
        inkWhite: Int,
        inkSoft: Int,
        shadowColor: Int,
        fonts: Typefaces
    ) {
        val leftPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansMedium
            textSize = 20f
            color = inkWhite
            letterSpacing = 0.18f
            setShadowLayer(8f, 0f, 2f, shadowColor)
        }
        canvas.drawText("TRAINING RECORD", padX, topY + 20f, leftPaint)

        if (includeDate) {
            val rightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.monoMedium
                textSize = 19f
                color = inkSoft
                letterSpacing = 0.10f
                textAlign = Paint.Align.RIGHT
                setShadowLayer(8f, 0f, 2f, shadowColor)
            }
            canvas.drawText(
                recap.completedDate.formatDayHeader().uppercase(Locale.US),
                padX + contentWidth,
                topY + 20f,
                rightPaint
            )
        }
    }

    private fun drawPhotoHeroTitle(
        canvas: Canvas,
        left: Float,
        top: Float,
        contentWidth: Float,
        programName: String,
        format: RecapFormat,
        inkWhite: Int,
        accentColor: Int,
        shadowColor: Int,
        fonts: Typefaces
    ): Float {
        val safeName = programName.ifBlank { "Workout Session" }
        val titleSize = when {
            safeName.length > 24 -> if (format == RecapFormat.SQUARE_1_1) 52f else 60f
            safeName.length > 15 -> if (format == RecapFormat.SQUARE_1_1) 60f else 70f
            else -> if (format == RecapFormat.SQUARE_1_1) 68f else 78f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansSemiBold
            textSize = titleSize
            color = inkWhite
            letterSpacing = -0.028f
            setShadowLayer(12f, 0f, 3f, shadowColor)
        }
        val layout = StaticLayout.Builder.obtain(
            safeName,
            0,
            safeName.length,
            titlePaint,
            (contentWidth - 24f).roundToInt().coerceAtLeast(100)
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 0.96f)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(left, top + 8f, left + 5f, top + layout.height.toFloat() - 6f, spinePaint)

        canvas.save()
        canvas.translate(left + 22f, top)
        layout.draw(canvas)
        canvas.restore()

        return layout.height.toFloat()
    }

    private fun drawPhotoBottomAnchorCluster(
        canvas: Canvas,
        padX: Float,
        bottomLimitY: Float,
        contentWidth: Float,
        recap: WorkoutRecapData,
        format: RecapFormat,
        customization: RecapCustomization,
        weightUnit: String,
        includeTitle: Boolean,
        includeMetrics: Boolean,
        inkWhite: Int,
        inkSoft: Int,
        accentColor: Int,
        shadowColor: Int,
        fonts: Typefaces
    ) {
        var cursorBottomY = bottomLimitY

        // 2. Concise Exercise Highlight (up to 1-2 lines only when bottom space allows and toggle is on)
        if (includeMetrics && customization.includeExercises && recap.exerciseHighlights.isNotEmpty()) {
            val topHighlights = recap.exerciseHighlights.take(if (format == RecapFormat.STORY_9_16) 3 else 2)
            val summaryLine = topHighlights.joinToString("   ·   ") {
                "${it.exerciseName} (${it.formatCompactLedger(weightUnit)})"
            }
            val exPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansRegular
                textSize = 21f
                color = inkSoft
                setShadowLayer(8f, 0f, 2f, shadowColor)
            }
            val clippedEx = TextUtils.ellipsize(
                summaryLine,
                exPaint,
                contentWidth,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(clippedEx, padX, cursorBottomY - 4f, exPaint)
            cursorBottomY -= 36f
        }

        // 3. Personal Record highlight line (if applicable & enabled)
        if (customization.includePersonalRecords && recap.personalRecords.isNotEmpty()) {
            val pr = recap.personalRecords.first()
            val prLine = if (recap.personalRecords.size == 1) {
                "PR · ${pr.exerciseName} ${pr.formatHighlight(weightUnit)}"
            } else {
                "${recap.personalRecords.size} PERSONAL RECORDS · ${pr.exerciseName} ${pr.formatHighlight(weightUnit)}"
            }
            val prPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.monoSemiBold
                textSize = 21f
                color = accentColor
                letterSpacing = 0.04f
                setShadowLayer(8f, 0f, 2f, shadowColor)
            }
            val safePr = TextUtils.ellipsize(
                prLine,
                prPaint,
                contentWidth,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(safePr, padX, cursorBottomY - 4f, prPaint)
            cursorBottomY -= 36f
        }

        // 4. Inline Key Metrics Strip (unboxed, clean editorial numbers)
        if (includeMetrics) {
            val metricsLine = buildInlineMetricsLine(recap, customization, weightUnit)
            if (metricsLine != null) {
                val metricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = fonts.monoSemiBold
                    textSize = if (format == RecapFormat.SQUARE_1_1) 24f else 27f
                    color = inkWhite
                    letterSpacing = 0.03f
                    setShadowLayer(8f, 0f, 2f, shadowColor)
                }
                val clippedMetrics = TextUtils.ellipsize(
                    metricsLine,
                    metricPaint,
                    contentWidth,
                    TextUtils.TruncateAt.END
                ).toString()
                canvas.drawText(clippedMetrics, padX, cursorBottomY - 4f, metricPaint)
                cursorBottomY -= 44f
            }
        }

        // 5. Monumental Workout Title anchored cleanly above metrics
        if (includeTitle) {
            val safeName = recap.programName.ifBlank { "Workout Session" }
            val titleSize = when {
                safeName.length > 24 -> if (format == RecapFormat.SQUARE_1_1) 50f else 58f
                safeName.length > 15 -> if (format == RecapFormat.SQUARE_1_1) 58f else 68f
                else -> if (format == RecapFormat.SQUARE_1_1) 66f else 76f
            }
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = fonts.sansSemiBold
                textSize = titleSize
                color = inkWhite
                letterSpacing = -0.028f
                setShadowLayer(12f, 0f, 3f, shadowColor)
            }
            val tLayout = StaticLayout.Builder.obtain(
                safeName,
                0,
                safeName.length,
                titlePaint,
                (contentWidth - 24f).roundToInt().coerceAtLeast(100)
            )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0f, 0.96f)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

            val titleTopY = cursorBottomY - tLayout.height.toFloat() - 10f
            val spinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentColor
                style = Paint.Style.FILL
            }
            canvas.drawRect(
                padX,
                titleTopY + 8f,
                padX + 5f,
                titleTopY + tLayout.height.toFloat() - 6f,
                spinePaint
            )
            canvas.save()
            canvas.translate(padX + 22f, titleTopY)
            tLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun buildMetricsList(
        recap: WorkoutRecapData,
        customization: RecapCustomization,
        weightUnit: String
    ): List<MetricSlot> = buildList {
        if (customization.includeDuration && recap.durationSeconds > 0) {
            add(
                MetricSlot(
                    label = "DURATION",
                    value = Formatters.formatDurationVerbose(recap.durationSeconds)
                )
            )
        }
        if (customization.includeVolume && recap.totalVolume != null && recap.totalVolume > 0.0) {
            add(
                MetricSlot(
                    label = "VOLUME",
                    value = formatVolumeCompact(recap.totalVolume, weightUnit)
                )
            )
        }
        add(
            MetricSlot(
                label = "COMPLETED SETS",
                value = if (recap.totalSets > 0 && recap.completedSets < recap.totalSets) {
                    "${recap.completedSets}/${recap.totalSets}"
                } else {
                    recap.completedSets.toString()
                },
                detail = if (recap.totalSets > 0 && recap.completedSets == recap.totalSets) {
                    "100% LOGGED"
                } else null
            )
        )
        if (recap.completedExercises > 0) {
            add(
                MetricSlot(
                    label = "EXERCISES",
                    value = recap.completedExercises.toString(),
                    detail = if (recap.totalExercises > recap.completedExercises) {
                        "OF ${recap.totalExercises}"
                    } else null
                )
            )
        }
    }

    private fun buildInlineMetricsLine(
        recap: WorkoutRecapData,
        customization: RecapCustomization,
        weightUnit: String
    ): String? {
        val parts = buildList {
            if (customization.includeDuration && recap.durationSeconds > 0) {
                add(Formatters.formatDurationVerbose(recap.durationSeconds))
            }
            if (recap.completedSets > 0) {
                val setStr = if (recap.totalSets > 0 && recap.completedSets < recap.totalSets) {
                    "${recap.completedSets}/${recap.totalSets} sets"
                } else {
                    "${recap.completedSets} ${if (recap.completedSets == 1) "set" else "sets"}"
                }
                add(setStr)
            }
            if (customization.includeVolume && recap.totalVolume != null && recap.totalVolume > 0.0) {
                add(formatVolumeCompact(recap.totalVolume, weightUnit))
            } else if (recap.completedExercises > 0) {
                add("${recap.completedExercises} ${if (recap.completedExercises == 1) "exercise" else "exercises"}")
            }
        }
        return if (parts.isEmpty()) null else parts.joinToString("  ·  ")
    }

    // ---------------------------------------------------------------------------------------------
    // 3. SHARED ARCHITECTURAL DRAWING HELPERS
    // ---------------------------------------------------------------------------------------------

    private fun drawEffortCadenceSignature(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        highlights: List<RecapExerciseHighlight>,
        includePrAccent: Boolean,
        completedSets: Int,
        totalSets: Int,
        palette: RecapPalette
    ) {
        val baseLineY = top + height - 2f
        val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.hairline
            strokeWidth = 2f
        }
        canvas.drawLine(left, baseLineY, left + width, baseLineY, baselinePaint)

        val bars = when {
            highlights.size == 1 -> {
                val ex = highlights.first()
                val setCount = ex.completedSetsCount.coerceIn(1, 12)
                val isPr = ex.isPr && includePrAccent
                List(setCount) { idx ->
                    val subtleStep = 0.62f + (0.38f * (idx + 1).toFloat() / setCount.toFloat())
                    Triple(subtleStep.coerceIn(0.45f, 1f), isPr && idx == setCount - 1, 1)
                }
            }
            highlights.isNotEmpty() -> {
                val maxScore = highlights.maxOf { max(it.volumeContribution, it.completedSetsCount.toDouble()) }
                    .coerceAtLeast(1.0)
                highlights.map { ex ->
                    val raw = max(ex.volumeContribution, ex.completedSetsCount.toDouble())
                    val norm = (0.30f + 0.70f * (raw / maxScore).toFloat()).coerceIn(0.30f, 1f)
                    Triple(norm, ex.isPr && includePrAccent, ex.completedSetsCount.coerceAtLeast(1))
                }
            }
            else -> {
                val barCount = completedSets.coerceIn(1, 8)
                val fraction = if (totalSets > 0) {
                    (completedSets.toFloat() / totalSets.toFloat()).coerceIn(0.35f, 1f)
                } else 0.55f
                List(barCount) { Triple(fraction, false, 1) }
            }
        }

        val totalSlots = bars.sumOf { it.third }.coerceAtLeast(1)
        val gap = if (bars.size > 10) 6f else 10f
        val barAreaWidth = (width - gap * (bars.size - 1)).coerceAtLeast(bars.size * 6f)
        val minBarWidth = (barAreaWidth / (bars.size * 2.5f)).coerceIn(6f, 14f)
        val rawWidths = bars.map { (_, _, weightUnits) ->
            val proportion = weightUnits.toFloat() / totalSlots.toFloat()
            (barAreaWidth * proportion).coerceAtLeast(minBarWidth)
        }
        val rawSum = rawWidths.sum().coerceAtLeast(1f)
        val scale = if (rawSum > barAreaWidth) barAreaWidth / rawSum else 1f

        var x = left
        bars.forEachIndexed { idx, (normHeight, isPr, _) ->
            val slotW = rawWidths[idx] * scale
            val clampedRight = (x + slotW).coerceAtMost(left + width)
            if (clampedRight <= x + 1f) return@forEachIndexed
            val barH = (height - 10f) * normHeight
            val barTop = baseLineY - barH

            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = when {
                    isPr -> palette.accent
                    else -> {
                        val alpha = (210 - (idx * 14)).coerceIn(95, 225)
                        Color.argb(
                            alpha,
                            Color.red(palette.inkPrimary),
                            Color.green(palette.inkPrimary),
                            Color.blue(palette.inkPrimary)
                        )
                    }
                }
            }
            val rect = RectF(x, barTop, clampedRight, baseLineY - 2f)
            canvas.drawRoundRect(rect, 3f, 3f, barPaint)
            x = clampedRight + gap
        }
    }

    private fun drawMetricRow(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        rowHeight: Float,
        slots: List<MetricSlot>,
        palette: RecapPalette,
        fonts: Typefaces,
        valueSize: Float
    ) {
        if (slots.isEmpty()) return
        val colW = width / slots.size.toFloat()

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansMedium
            textSize = 18f
            color = palette.inkMuted
            letterSpacing = 0.14f
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.monoSemiBold
            textSize = valueSize
            color = palette.inkPrimary
            letterSpacing = -0.02f
        }
        val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.monoMedium
            textSize = 17f
            color = palette.accent
            letterSpacing = 0.08f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.hairline
            strokeWidth = 1.6f
        }

        slots.forEachIndexed { idx, slot ->
            val colLeft = left + (idx * colW)
            val textX = if (idx == 0) colLeft else colLeft + 24f
            if (idx > 0) {
                canvas.drawLine(colLeft, top + 16f, colLeft, top + rowHeight - 16f, dividerPaint)
            }

            canvas.drawText(slot.label, textX, top + 36f, labelPaint)

            val maxTextW = (colW - (if (idx == 0) 16f else 34f)).coerceAtLeast(80f)
            var currentSize = valueSize
            valuePaint.textSize = currentSize
            while (valuePaint.measureText(slot.value) > maxTextW && currentSize > 26f) {
                currentSize -= 2f
                valuePaint.textSize = currentSize
            }
            canvas.drawText(slot.value, textX, top + 92f, valuePaint)

            if (slot.detail != null) {
                canvas.drawText(slot.detail, textX, top + 120f, detailPaint)
            }
        }
    }

    private fun drawWorkoutColophonFooter(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        recap: WorkoutRecapData,
        includePrAccent: Boolean,
        palette: RecapPalette,
        fonts: Typefaces
    ) {
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.hairline
            strokeWidth = 1.6f
        }
        canvas.drawLine(left, top, left + width, top, rulePaint)

        val hasPr = includePrAccent && recap.personalRecords.isNotEmpty()
        val leftLabel = when {
            hasPr -> "PERSONAL RECORD"
            recap.totalSets > 0 && recap.completedSets >= recap.totalSets -> "COMPLETE EFFORT"
            else -> "WORKOUT COMPLETE"
        }

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (hasPr) palette.accent else palette.inkPrimary
            style = Paint.Style.FILL
        }
        canvas.drawRect(left, top + 24f, left + 10f, top + 34f, dotPaint)

        val statusPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.sansSemiBold
            textSize = 19f
            color = if (hasPr) palette.accent else palette.inkPrimary
            letterSpacing = 0.16f
        }
        canvas.drawText(leftLabel, left + 22f, top + 36f, statusPaint)

        val rightSummary = if (recap.completedExercises > 0) {
            val exWord = if (recap.completedExercises == 1) "EXERCISE" else "EXERCISES"
            val setWord = if (recap.completedSets == 1) "SET" else "SETS"
            "${recap.completedExercises} $exWord  ·  ${recap.completedSets} $setWord"
        } else {
            val setWord = if (recap.completedSets == 1) "SET" else "SETS"
            "${recap.completedSets} $setWord"
        }

        val summaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = fonts.monoMedium
            textSize = 18f
            color = palette.inkMuted
            letterSpacing = 0.10f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(rightSummary, left + width, top + 36f, summaryPaint)
    }

    private fun formatVolumeCompact(volume: Double, unit: String): String {
        val rounded = volume.roundToInt()
        val formatted = NumberFormat.getIntegerInstance(Locale.US).format(rounded)
        return "$formatted $unit"
    }
}
