package com.example.recap

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.domain.VenBrandSignature
import com.example.domain.VenBrandStyle
import com.example.domain.VenElement
import com.example.domain.VenElementAlign
import com.example.domain.VenElementKind
import com.example.domain.VenElementTone
import com.example.domain.VenMetricResolver
import com.example.domain.VenPhotoConstraints
import com.example.domain.VenPhotoFitMode
import com.example.domain.VenProject
import com.example.domain.VenProjectJson
import com.example.domain.VenProjectSummary
import com.example.domain.VenTemplateId
import com.example.domain.VenTypographyStyle
import com.example.domain.WorkoutRecapData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure local WYSIWYG renderer and multi-design project store for Ven story recaps.
 * Produces exact 1080×1920, 1080×1350, or 1080×1080 PNG-ready bitmaps matching
 * the live editor composition pixel-for-pixel, complete with the official subtle
 * AVENZO brand signature (chevron 'A' mark + electric-blue tempo bar + wordmark).
 */
object VenRenderer {

    private val BACKING_CHARCOAL = Color.rgb(13, 15, 19)
    private val TONE_LIGHT = Color.rgb(248, 249, 251)
    private val TONE_DARK = Color.rgb(14, 17, 22)
    // Official Avenzo electric blue accents (matches AvenzoBrand.kt / Color.kt)
    private val TONE_ACCENT = Color.rgb(91, 150, 255)
    private val BRAND_BLUE_DARK = Color.rgb(75, 141, 255)
    private val BRAND_BLUE_LIGHT = Color.rgb(37, 99, 235)
    private const val LIGHT_BACKDROP_THRESHOLD = 0.56f

    /**
     * Resolved contrast palette for the official AVENZO signature, shared conceptually
     * between exported bitmaps and the live Compose preview for WYSIWYG parity.
     */
    data class BrandContrastPalette(
        val isDarkBackdrop: Boolean,
        val inkColor: Int,
        val accentColor: Int,
        val secondaryInkColor: Int,
        val pillBackgroundColor: Int,
        val pillBorderColor: Int,
        val shadowColor: Int,
        val emblemBoxColor: Int,
        val emblemChevronColor: Int
    )

    /**
     * Samples the average perceived luminance behind [brand] on the rendered canvas,
     * mapping accurately through the photo transform matrix for zoomed/panned/contained photos.
     */
    fun estimateBrandBackdropLuminance(
        photoBitmap: Bitmap?,
        project: VenProject,
        brand: VenBrandSignature
    ): Float {
        if (photoBitmap == null || photoBitmap.isRecycled) return 0.08f
        val targetW = project.format.widthPx.toFloat()
        val targetH = project.format.heightPx.toFloat()
        val matrix = computePhotoDrawMatrix(
            photoWidth = photoBitmap.width.toFloat().coerceAtLeast(1f),
            photoHeight = photoBitmap.height.toFloat().coerceAtLeast(1f),
            targetWidth = targetW,
            targetHeight = targetH,
            fitMode = project.fitMode,
            photoScale = project.photoScale,
            photoOffsetX = project.photoOffsetX,
            photoOffsetY = project.photoOffsetY
        )
        val inverse = Matrix()
        if (!matrix.invert(inverse)) {
            return LocalPhotoDecoder.sampleRegionLuminance(photoBitmap, brand.xFraction, brand.yFraction)
        }

        val halfW = 0.17f * targetW
        val halfH = 0.045f * targetH
        val cx = brand.xFraction.coerceIn(0.10f, 0.90f) * targetW
        val cy = brand.yFraction.coerceIn(0.055f, 0.945f) * targetH
        val left = when (brand.align) {
            VenElementAlign.LEFT -> cx
            VenElementAlign.CENTER -> cx - halfW
            VenElementAlign.RIGHT -> cx - halfW * 2f
        }.coerceIn(0f, targetW)
        val right = (left + halfW * 2f).coerceIn(left, targetW)
        val top = (cy - halfH).coerceIn(0f, targetH)
        val bottom = (cy + halfH).coerceIn(top, targetH)

        val pt = FloatArray(2)
        var sum = 0f
        var count = 0
        val xSteps = 7
        val ySteps = 5
        for (ry in 0 until ySteps) {
            val canvasY = top + ((ry + 0.5f) / ySteps) * (bottom - top)
            for (rx in 0 until xSteps) {
                val canvasX = left + ((rx + 0.5f) / xSteps) * (right - left)
                pt[0] = canvasX
                pt[1] = canvasY
                inverse.mapPoints(pt)
                val px = pt[0].roundToInt()
                val py = pt[1].roundToInt()
                val lum = if (px in 0 until photoBitmap.width && py in 0 until photoBitmap.height) {
                    LocalPhotoDecoder.pixelLuminance(photoBitmap.getPixel(px, py))
                } else {
                    // Exposed backing charcoal outside photo frame in CONTAIN / zoomed-out mode
                    0.06f
                }
                sum += lum
                count++
            }
        }
        return if (count > 0) sum / count else 0.08f
    }

    fun resolveBrandPalette(
        brand: VenBrandSignature,
        backdropLuminance: Float
    ): BrandContrastPalette {
        val useLightInk = if (brand.autoContrast) {
            backdropLuminance < LIGHT_BACKDROP_THRESHOLD
        } else {
            brand.tone != VenElementTone.DARK
        }

        return if (useLightInk) {
            BrandContrastPalette(
                isDarkBackdrop = true,
                inkColor = Color.rgb(248, 250, 252),
                accentColor = if (brand.tone == VenElementTone.ACCENT && !brand.autoContrast) {
                    Color.rgb(122, 174, 255)
                } else {
                    BRAND_BLUE_DARK
                },
                secondaryInkColor = Color.argb(205, 226, 232, 240),
                pillBackgroundColor = Color.argb(176, 12, 16, 24),
                pillBorderColor = Color.argb(72, 248, 250, 252),
                shadowColor = Color.argb(165, 0, 0, 0),
                emblemBoxColor = Color.rgb(16, 20, 31),
                emblemChevronColor = Color.rgb(248, 250, 252)
            )
        } else {
            BrandContrastPalette(
                isDarkBackdrop = false,
                inkColor = Color.rgb(16, 19, 26),
                accentColor = BRAND_BLUE_LIGHT,
                secondaryInkColor = Color.argb(205, 51, 65, 85),
                pillBackgroundColor = Color.argb(214, 248, 250, 252),
                pillBorderColor = Color.argb(48, 16, 19, 26),
                shadowColor = Color.argb(85, 255, 255, 255),
                emblemBoxColor = Color.rgb(16, 20, 31),
                emblemChevronColor = Color.rgb(248, 250, 252)
            )
        }
    }

    /**
     * Unified photo transformation matrix used by BOTH the live Compose editor Canvas
     * and the high-resolution bitmap exporter.
     * Supports zooming OUT (down to 0.35x) as well as zooming IN (up to 5.0x) and free
     * repositioning in both COVER and CONTAIN modes without distorting aspect ratio.
     */
    fun computePhotoDrawMatrix(
        photoWidth: Float,
        photoHeight: Float,
        targetWidth: Float,
        targetHeight: Float,
        fitMode: VenPhotoFitMode,
        photoScale: Float,
        photoOffsetX: Float,
        photoOffsetY: Float
    ): Matrix {
        val safeW = photoWidth.coerceAtLeast(1f)
        val safeH = photoHeight.coerceAtLeast(1f)
        val baseScale = if (fitMode == VenPhotoFitMode.COVER) {
            max(targetWidth / safeW, targetHeight / safeH)
        } else {
            min(targetWidth / safeW, targetHeight / safeH)
        }
        val clampedScale = photoScale.coerceIn(
            VenPhotoConstraints.MIN_SCALE,
            VenPhotoConstraints.MAX_SCALE
        )
        val totalScale = baseScale * clampedScale
        val scaledW = safeW * totalScale
        val scaledH = safeH * totalScale

        // Offset fractions are expressed relative to the target canvas dimensions so
        // drag distance in the live editor matches the exported bitmap 1:1.
        val clampedX = photoOffsetX.coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET)
        val clampedY = photoOffsetY.coerceIn(-VenPhotoConstraints.MAX_OFFSET, VenPhotoConstraints.MAX_OFFSET)
        val dx = (targetWidth - scaledW) / 2f + clampedX * targetWidth
        val dy = (targetHeight - scaledH) / 2f + clampedY * targetHeight

        return Matrix().apply {
            postScale(totalScale, totalScale)
            postTranslate(dx, dy)
        }
    }

    fun renderToBitmap(
        project: VenProject,
        recap: WorkoutRecapData,
        weightUnit: String,
        photoBitmap: Bitmap?
    ): Bitmap {
        val w = project.format.widthPx
        val h = project.format.heightPx
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // Clean deep obsidian backing
        canvas.drawColor(BACKING_CHARCOAL)

        if (photoBitmap != null && !photoBitmap.isRecycled) {
            val matrix = computePhotoDrawMatrix(
                photoWidth = photoBitmap.width.toFloat().coerceAtLeast(1f),
                photoHeight = photoBitmap.height.toFloat().coerceAtLeast(1f),
                targetWidth = w.toFloat(),
                targetHeight = h.toFloat(),
                fitMode = project.fitMode,
                photoScale = project.photoScale,
                photoOffsetX = project.photoOffsetX,
                photoOffsetY = project.photoOffsetY
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(photoBitmap, matrix, paint)

            // Restrained luminance-adaptive edge scrim only for legibility
            val (topLum, bottomLum) = LocalPhotoDecoder.estimateTopBottomLuminance(photoBitmap)
            val topAlpha = ((topLum - 0.18f).coerceAtLeast(0f) * 145f).roundToInt().coerceIn(0, 115)
            val bottomAlpha = ((bottomLum - 0.16f).coerceAtLeast(0f) * 175f).roundToInt().coerceIn(0, 145)
            if (topAlpha > 6) {
                val topScrim = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, h * 0.28f,
                        Color.argb(topAlpha, 10, 12, 16),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, w.toFloat(), h * 0.28f, topScrim)
            }
            if (bottomAlpha > 6) {
                val bottomScrim = Paint().apply {
                    shader = LinearGradient(
                        0f, h * 0.62f, 0f, h.toFloat(),
                        Color.TRANSPARENT,
                        Color.argb(bottomAlpha, 10, 12, 16),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, h * 0.62f, w.toFloat(), h.toFloat(), bottomScrim)
            }
        } else {
            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    Color.rgb(22, 26, 33),
                    Color.rgb(11, 13, 17),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
        }

        // Draw every independent Ven overlay element using normalized coordinates
        for (element in project.elements) {
            drawElement(canvas, w, h, element, recap, weightUnit)
        }

        // Mandatory high-presence Avenzo brand signature with exact region-sampled auto contrast
        val normalizedBrand = project.brandSignature.normalized()
        val brandBackdropLum = if (normalizedBrand.autoContrast) {
            // Sample the actual rendered canvas (photo + adaptive scrims) behind the signature
            LocalPhotoDecoder.sampleRegionLuminance(
                bitmap = out,
                centerXFrac = when (normalizedBrand.align) {
                    VenElementAlign.LEFT -> (normalizedBrand.xFraction + 0.12f).coerceIn(0f, 1f)
                    VenElementAlign.RIGHT -> (normalizedBrand.xFraction - 0.12f).coerceIn(0f, 1f)
                    VenElementAlign.CENTER -> normalizedBrand.xFraction
                },
                centerYFrac = normalizedBrand.yFraction,
                halfWidthFrac = 0.16f,
                halfHeightFrac = 0.042f
            )
        } else {
            estimateBrandBackdropLuminance(photoBitmap, project, normalizedBrand)
        }
        val brandPalette = resolveBrandPalette(normalizedBrand, brandBackdropLum)
        val brandStyle = normalizedBrand.resolvedStyle(project.templateId)

        drawBrandSignature(
            canvas = canvas,
            canvasW = w,
            canvasH = h,
            brand = normalizedBrand,
            style = brandStyle,
            palette = brandPalette
        )

        return out
    }

    /**
     * Draws the official geometric AVENZO 'A' chevron mark (matching AvenzoLogoMark in AvenzoBrand.kt)
     * plus the tracked uppercase AVENZO wordmark with distinct per-template art direction and
     * automatic light/dark backdrop contrast adaptation.
     */
    private fun drawBrandSignature(
        canvas: Canvas,
        canvasW: Int,
        canvasH: Int,
        brand: VenBrandSignature,
        style: VenBrandStyle,
        palette: BrandContrastPalette
    ) {
        val unit = canvasW / 1080f
        val s = brand.scale.coerceIn(0.75f, 1.45f) * unit
        val anchorX = brand.xFraction.coerceIn(0.10f, 0.90f) * canvasW
        val anchorY = brand.yFraction.coerceIn(0.055f, 0.945f) * canvasH
        val marginX = 48f * unit

        val wordText = "AVENZO"
        val wordSize = when (style) {
            VenBrandStyle.BADGE_PILL -> 36f * s
            VenBrandStyle.TELEMETRY_BAR -> 34f * s
            VenBrandStyle.EDITORIAL_SEAL -> 34f * s
            VenBrandStyle.LOCKUP_CENTER -> 36f * s
            VenBrandStyle.INLINE_RULE -> 32f * s
            VenBrandStyle.GLASS_TAG -> 30f * s
        }.coerceAtLeast(16f)

        val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.inkColor
            textSize = wordSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.24f
        }
        val kickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondaryInkColor
            textSize = (15f * s).coerceAtLeast(9f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.22f
        }

        val wordWidth = wordPaint.measureText(wordText)
        val markSize = when (style) {
            VenBrandStyle.BADGE_PILL -> 44f * s
            VenBrandStyle.TELEMETRY_BAR -> 40f * s
            VenBrandStyle.EDITORIAL_SEAL -> 42f * s
            VenBrandStyle.LOCKUP_CENTER -> 42f * s
            VenBrandStyle.INLINE_RULE -> 38f * s
            VenBrandStyle.GLASS_TAG -> 36f * s
        }
        val gap = 14f * s

        val usePillFrame = style == VenBrandStyle.BADGE_PILL ||
            style == VenBrandStyle.GLASS_TAG ||
            style == VenBrandStyle.TELEMETRY_BAR

        if (!usePillFrame) {
            wordPaint.setShadowLayer(10f * unit, 0f, 2f * unit, palette.shadowColor)
            kickerPaint.setShadowLayer(8f * unit, 0f, 2f * unit, palette.shadowColor)
        }

        val padH = when (style) {
            VenBrandStyle.BADGE_PILL -> 24f * s
            VenBrandStyle.TELEMETRY_BAR -> 28f * s
            VenBrandStyle.GLASS_TAG -> 22f * s
            else -> 18f * s
        }
        val padV = when (style) {
            VenBrandStyle.BADGE_PILL -> 14f * s
            VenBrandStyle.TELEMETRY_BAR -> 15f * s
            VenBrandStyle.GLASS_TAG -> 12f * s
            else -> 10f * s
        }

        val extraTickWidth = if (style == VenBrandStyle.LOCKUP_CENTER) 58f * s else 0f
        val kickerText = "TRACKED WITH"
        val kickerH = if (style == VenBrandStyle.EDITORIAL_SEAL) kickerPaint.textSize * 1.4f else 0f
        val ruleExtraH = if (style == VenBrandStyle.INLINE_RULE) 10f * s else 0f

        val contentCoreW = markSize + gap + wordWidth
        val totalBoxW = when (style) {
            VenBrandStyle.LOCKUP_CENTER -> contentCoreW + extraTickWidth * 2f + padH * 2f
            VenBrandStyle.EDITORIAL_SEAL -> max(contentCoreW, kickerPaint.measureText(kickerText)) + padH * 1.2f
            VenBrandStyle.TELEMETRY_BAR -> max(contentCoreW + padH * 2.4f, 340f * s)
            else -> contentCoreW + padH * 2f
        }.coerceAtMost(canvasW - marginX * 1.6f)

        val contentH = max(markSize, wordSize * 1.1f)
        val totalBoxH = contentH + kickerH + ruleExtraH + padV * 2f

        val boxLeft = when (brand.align) {
            VenElementAlign.LEFT -> anchorX.coerceIn(marginX, canvasW - totalBoxW - marginX)
            VenElementAlign.CENTER -> (anchorX - totalBoxW / 2f).coerceIn(marginX, canvasW - totalBoxW - marginX)
            VenElementAlign.RIGHT -> (anchorX - totalBoxW).coerceIn(marginX, canvasW - totalBoxW - marginX)
        }
        val boxTop = (anchorY - totalBoxH / 2f).coerceIn(28f * unit, canvasH - totalBoxH - 28f * unit)
        val boxRect = RectF(boxLeft, boxTop, boxLeft + totalBoxW, boxTop + totalBoxH)

        // Subtle adaptive framing backdrop per style
        if (usePillFrame) {
            val radius = when (style) {
                VenBrandStyle.TELEMETRY_BAR -> 18f * s
                else -> totalBoxH / 2f
            }
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.pillBackgroundColor
                this.style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.pillBorderColor
                this.style = Paint.Style.STROKE
                strokeWidth = 2f * unit
            }
            canvas.drawRoundRect(boxRect, radius, radius, bgPaint)
            canvas.drawRoundRect(boxRect, radius, radius, borderPaint)

            if (style == VenBrandStyle.BADGE_PILL) {
                // Signature electric-blue left accent bar inside Athletic pill
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.accentColor
                    this.style = Paint.Style.FILL
                }
                val barW = 5f * s
                val barH = totalBoxH * 0.46f
                val barLeft = boxLeft + 10f * s
                val barTop = boxRect.centerY() - barH / 2f
                canvas.drawRoundRect(
                    RectF(barLeft, barTop, barLeft + barW, barTop + barH),
                    barW / 2f,
                    barW / 2f,
                    barPaint
                )
            } else if (style == VenBrandStyle.TELEMETRY_BAR) {
                // Architectural top electric-blue hairline bar on Stats Focus telemetry strip
                val topLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.accentColor
                    this.style = Paint.Style.FILL
                }
                val lineW = totalBoxW * 0.34f
                val lineL = boxRect.centerX() - lineW / 2f
                canvas.drawRoundRect(
                    RectF(lineL, boxTop + 2f * unit, lineL + lineW, boxTop + 5.5f * unit),
                    2f * unit,
                    2f * unit,
                    topLinePaint
                )
            }
        } else {
            // Subtle soft readability halo for open-air typographic signatures on bright/busy areas
            val haloAlpha = if (palette.isDarkBackdrop) 92 else 118
            val haloColor = if (palette.isDarkBackdrop) Color.argb(haloAlpha, 10, 14, 22) else Color.argb(haloAlpha, 248, 250, 252)
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = haloColor
                this.style = Paint.Style.FILL
            }
            val haloRect = RectF(
                boxRect.left - 8f * unit,
                boxRect.top - 4f * unit,
                boxRect.right + 8f * unit,
                boxRect.bottom + 4f * unit
            )
            canvas.drawRoundRect(haloRect, 16f * s, 16f * s, haloPaint)
        }

        // Compute inner row position
        val innerRowCenterY = boxTop + padV + kickerH + contentH / 2f
        val rowStartX = when (style) {
            VenBrandStyle.BADGE_PILL -> boxRect.centerX() - contentCoreW / 2f + 4f * s
            VenBrandStyle.LOCKUP_CENTER, VenBrandStyle.TELEMETRY_BAR, VenBrandStyle.GLASS_TAG ->
                boxRect.centerX() - contentCoreW / 2f
            VenBrandStyle.INLINE_RULE, VenBrandStyle.EDITORIAL_SEAL -> when (brand.align) {
                VenElementAlign.LEFT -> boxLeft + padH * 0.6f
                VenElementAlign.RIGHT -> boxRect.right - padH * 0.6f - contentCoreW
                VenElementAlign.CENTER -> boxRect.centerX() - contentCoreW / 2f
            }
        }

        // Editorial micro-kicker above wordmark
        if (style == VenBrandStyle.EDITORIAL_SEAL) {
            val kickerW = kickerPaint.measureText(kickerText)
            val kickerX = when (brand.align) {
                VenElementAlign.LEFT -> rowStartX
                VenElementAlign.RIGHT -> rowStartX + contentCoreW - kickerW
                VenElementAlign.CENTER -> boxRect.centerX() - kickerW / 2f
            }
            canvas.drawText(kickerText, kickerX, boxTop + padV + kickerPaint.textSize * 0.9f, kickerPaint)
        }

        // Draw official emblem mark (framed dark badge in Athletic/Editorial for instant recognition)
        val markTop = innerRowCenterY - markSize / 2f
        val useBoxedEmblem = style == VenBrandStyle.BADGE_PILL || style == VenBrandStyle.EDITORIAL_SEAL
        val glyphInset = if (useBoxedEmblem) markSize * 0.12f else 0f
        if (useBoxedEmblem) {
            val emblemRect = RectF(rowStartX, markTop, rowStartX + markSize, markTop + markSize)
            val emblemBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.emblemBoxColor
                this.style = Paint.Style.FILL
            }
            val emblemBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, 255, 255, 255)
                this.style = Paint.Style.STROKE
                strokeWidth = 1.6f * unit
            }
            val cr = markSize * 0.26f
            canvas.drawRoundRect(emblemRect, cr, cr, emblemBg)
            canvas.drawRoundRect(emblemRect, cr, cr, emblemBorder)
        }

        val gLeft = rowStartX + glyphInset
        val gTop = markTop + glyphInset
        val gSize = markSize - glyphInset * 2f
        val chevronCol = if (useBoxedEmblem) palette.emblemChevronColor else palette.inkColor
        val accentCol = if (useBoxedEmblem) BRAND_BLUE_DARK else palette.accentColor
        val glyphShadow = if (usePillFrame || useBoxedEmblem) Color.TRANSPARENT else palette.shadowColor

        // Official AVENZO slanted electric-blue tempo bar
        val accentPath = Path().apply {
            moveTo(gLeft + gSize * 0.31f, gTop + gSize * 0.72f)
            lineTo(gLeft + gSize * 0.355f, gTop + gSize * 0.60f)
            lineTo(gLeft + gSize * 0.785f, gTop + gSize * 0.385f)
            lineTo(gLeft + gSize * 0.785f, gTop + gSize * 0.50f)
            close()
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCol
            this.style = Paint.Style.FILL
            if (glyphShadow != Color.TRANSPARENT) setShadowLayer(6f * unit, 0f, 2f * unit, glyphShadow)
        }
        canvas.drawPath(accentPath, accentPaint)

        // Official AVENZO geometric 'A' chevron
        val chevronPath = Path().apply {
            moveTo(gLeft + gSize * 0.50f, gTop + gSize * 0.14f)
            lineTo(gLeft + gSize * 0.82f, gTop + gSize * 0.86f)
            lineTo(gLeft + gSize * 0.665f, gTop + gSize * 0.86f)
            lineTo(gLeft + gSize * 0.50f, gTop + gSize * 0.46f)
            lineTo(gLeft + gSize * 0.335f, gTop + gSize * 0.86f)
            lineTo(gLeft + gSize * 0.18f, gTop + gSize * 0.86f)
            close()
        }
        val chevronPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = chevronCol
            this.style = Paint.Style.FILL
            if (glyphShadow != Color.TRANSPARENT) setShadowLayer(6f * unit, 0f, 2f * unit, glyphShadow)
        }
        canvas.drawPath(chevronPath, chevronPaint)

        // Tracked bold uppercase AVENZO wordmark
        val fm = wordPaint.fontMetrics
        val baseline = innerRowCenterY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(wordText, rowStartX + markSize + gap, baseline, wordPaint)

        // Style-specific precision accent details
        when (style) {
            VenBrandStyle.INLINE_RULE -> {
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.accentColor
                    this.style = Paint.Style.FILL
                }
                val ruleY = boxRect.bottom - padV * 0.7f
                val ruleW = contentCoreW * 0.48f
                val ruleL = when (brand.align) {
                    VenElementAlign.LEFT -> rowStartX
                    VenElementAlign.RIGHT -> rowStartX + contentCoreW - ruleW
                    VenElementAlign.CENTER -> boxRect.centerX() - ruleW / 2f
                }
                canvas.drawRoundRect(
                    RectF(ruleL, ruleY, ruleL + ruleW, ruleY + 3.5f * unit),
                    2f * unit,
                    2f * unit,
                    rulePaint
                )
            }
            VenBrandStyle.LOCKUP_CENTER -> {
                val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = palette.accentColor
                    alpha = 215
                    strokeWidth = 2.6f * unit
                    strokeCap = Paint.Cap.ROUND
                }
                val tickLen = 36f * s
                val tickGap = 18f * s
                canvas.drawLine(rowStartX - tickGap - tickLen, innerRowCenterY, rowStartX - tickGap, innerRowCenterY, tickPaint)
                val rightEnd = rowStartX + contentCoreW
                canvas.drawLine(rightEnd + tickGap, innerRowCenterY, rightEnd + tickGap + tickLen, innerRowCenterY, tickPaint)
            }
            else -> Unit
        }
    }

    private fun drawElement(
        canvas: Canvas,
        canvasW: Int,
        canvasH: Int,
        element: VenElement,
        recap: WorkoutRecapData,
        weightUnit: String
    ) {
        val metric = VenMetricResolver.resolve(element.kind, recap, weightUnit)
        val unit = canvasW / 1080f
        val s = element.scale.coerceIn(0.6f, 2.2f) * unit
        val anchorX = element.xFraction.coerceIn(0.08f, 0.92f) * canvasW
        val anchorY = element.yFraction.coerceIn(0.06f, 0.94f) * canvasH

        val baseColor = when (element.tone) {
            VenElementTone.LIGHT -> TONE_LIGHT
            VenElementTone.DARK -> TONE_DARK
            VenElementTone.ACCENT -> TONE_ACCENT
        }
        val captionColor = if (element.tone == VenElementTone.DARK) {
            Color.argb(185, 14, 17, 22)
        } else {
            Color.argb(200, Color.red(TONE_LIGHT), Color.green(TONE_LIGHT), Color.blue(TONE_LIGHT))
        }
        val shadowColor = if (element.tone == VenElementTone.DARK) {
            Color.argb(95, 255, 255, 255)
        } else {
            Color.argb(130, 0, 0, 0)
        }

        val paintAlign = when (element.align) {
            VenElementAlign.LEFT -> Paint.Align.LEFT
            VenElementAlign.CENTER -> Paint.Align.CENTER
            VenElementAlign.RIGHT -> Paint.Align.RIGHT
        }
        val layoutAlign = when (element.align) {
            VenElementAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            VenElementAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            VenElementAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = captionColor
            textSize = (22f * s).coerceAtLeast(14f)
            textAlign = paintAlign
            letterSpacing = when (element.style) {
                VenTypographyStyle.EDITORIAL -> 0.16f
                VenTypographyStyle.MONOLITH -> 0.14f
                VenTypographyStyle.MINIMAL -> 0.10f
            }
            typeface = when (element.style) {
                VenTypographyStyle.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
                VenTypographyStyle.MONOLITH -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                VenTypographyStyle.MINIMAL -> Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            setShadowLayer(8f * unit, 0f, 2f * unit, shadowColor)
        }

        val primarySize = when (element.kind) {
            VenElementKind.TITLE -> 44f * s
            VenElementKind.PR -> 42f * s
            else -> 64f * s
        }
        val primaryTypeface = when (element.style) {
            VenTypographyStyle.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
            VenTypographyStyle.MONOLITH -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            VenTypographyStyle.MINIMAL -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        }
        val primaryText = if (element.style == VenTypographyStyle.MONOLITH && element.kind == VenElementKind.TITLE) {
            metric.primaryValue.uppercase()
        } else {
            metric.primaryValue
        }

        val primaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (metric.isUnavailable) {
                Color.argb(170, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            } else {
                baseColor
            }
            textSize = primarySize.coerceAtLeast(20f)
            typeface = primaryTypeface
            letterSpacing = when (element.style) {
                VenTypographyStyle.MONOLITH -> -0.02f
                VenTypographyStyle.EDITORIAL -> 0.01f
                VenTypographyStyle.MINIMAL -> 0.0f
            }
            setShadowLayer(12f * unit, 0f, 3f * unit, shadowColor)
        }

        val secondaryPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = captionColor
            textSize = (24f * s).coerceAtLeast(14f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            setShadowLayer(8f * unit, 0f, 2f * unit, shadowColor)
        }

        val maxTextWidth = (canvasW * 0.78f).roundToInt().coerceAtLeast(180)
        val primaryLayout = StaticLayout.Builder
            .obtain(primaryText, 0, primaryText.length, primaryPaint, maxTextWidth)
            .setAlignment(layoutAlign)
            .setIncludePad(false)
            .setLineSpacing(4f * s, 1.04f)
            .setMaxLines(2)
            .build()

        val secondaryLayout = metric.secondaryText?.takeIf { it.isNotBlank() }?.let { sec ->
            StaticLayout.Builder
                .obtain(sec, 0, sec.length, secondaryPaint, maxTextWidth)
                .setAlignment(layoutAlign)
                .setIncludePad(false)
                .setMaxLines(2)
                .build()
        }

        val captionHeight = captionPaint.textSize * 1.15f
        val gap = 10f * s
        val totalHeight = captionHeight + gap + primaryLayout.height +
            (secondaryLayout?.let { gap * 0.8f + it.height } ?: 0f)

        var yCursor = anchorY - totalHeight / 2f

        val captionX = when (element.align) {
            VenElementAlign.LEFT -> anchorX.coerceIn(48f * unit, canvasW - 48f * unit)
            VenElementAlign.CENTER -> anchorX
            VenElementAlign.RIGHT -> anchorX
        }
        val blockStartX = when (element.align) {
            VenElementAlign.LEFT -> captionX.coerceIn(48f * unit, canvasW - maxTextWidth * 0.25f)
            VenElementAlign.CENTER -> (anchorX - maxTextWidth / 2f).coerceIn(40f * unit, canvasW - maxTextWidth - 40f * unit)
            VenElementAlign.RIGHT -> (anchorX - maxTextWidth).coerceIn(40f * unit, canvasW - maxTextWidth - 40f * unit)
        }

        canvas.drawText(
            metric.caption.uppercase(),
            captionX,
            yCursor + captionPaint.textSize,
            captionPaint
        )
        yCursor += captionHeight + gap

        canvas.save()
        canvas.translate(blockStartX, yCursor)
        primaryLayout.draw(canvas)
        canvas.restore()
        yCursor += primaryLayout.height

        if (secondaryLayout != null) {
            yCursor += gap * 0.8f
            canvas.save()
            canvas.translate(blockStartX, yCursor)
            secondaryLayout.draw(canvas)
            canvas.restore()
        }
    }
}

/**
 * 100% local, offline persistence for multiple editable Ven designs per workout session.
 * Backwards-compatible with legacy `ven_<sessionId>.json` files.
 */
object VenProjectStore {

    private const val DIR_NAME = "ven_projects"

    private fun projectDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "default" }

    private fun projectJsonFile(context: Context, sessionId: Long, projectId: String): File {
        val clean = sanitizeId(projectId)
        return if (clean == "default") {
            File(projectDir(context), "ven_$sessionId.json")
        } else {
            File(projectDir(context), "ven_${sessionId}_$clean.json")
        }
    }

    private fun localPhotoPrefix(sessionId: Long, projectId: String): String {
        val clean = sanitizeId(projectId)
        return if (clean == "default") "photo_${sessionId}_" else "photo_${sessionId}_${clean}_"
    }

    private fun newVersionedPhotoFile(context: Context, sessionId: Long, projectId: String): File {
        val token = UUID.randomUUID().toString().take(8)
        return File(projectDir(context), "${localPhotoPrefix(sessionId, projectId)}${token}.jpg")
    }

    fun hasProject(context: Context, sessionId: Long): Boolean {
        val dir = projectDir(context)
        return projectJsonFile(context, sessionId, "default").exists() ||
            (dir.listFiles()?.any { it.name.startsWith("ven_${sessionId}_") && it.name.endsWith(".json") } == true)
    }

    suspend fun listProjectsForSession(context: Context, sessionId: Long): List<VenProjectSummary> =
        withContext(Dispatchers.IO) {
            val dir = projectDir(context)
            val prefix = "ven_${sessionId}_"
            val files = dir.listFiles().orEmpty().filter {
                it.isFile && (it.name == "ven_$sessionId.json" || (it.name.startsWith(prefix) && it.name.endsWith(".json")))
            }
            files.mapNotNull { file ->
                val raw = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
                val decoded = VenProjectJson.decode(raw) ?: return@mapNotNull null
                VenProjectSummary(
                    sessionId = decoded.sessionId,
                    projectId = decoded.projectId,
                    designName = decoded.designName,
                    templateId = decoded.templateId,
                    format = decoded.format,
                    hasPhoto = !decoded.photoUriString.isNullOrBlank(),
                    updatedAtMillis = decoded.updatedAtMillis
                )
            }.sortedByDescending { it.updatedAtMillis }
        }

    suspend fun loadProject(
        context: Context,
        sessionId: Long,
        projectId: String? = null
    ): VenProject? = withContext(Dispatchers.IO) {
        if (projectId != null) {
            val file = projectJsonFile(context, sessionId, projectId)
            if (!file.exists()) return@withContext null
            val raw = runCatching { file.readText() }.getOrNull() ?: return@withContext null
            return@withContext VenProjectJson.decode(raw)
        }
        // Load most recently updated design for this session (supports legacy ven_<sessionId>.json)
        val summaries = listProjectsForSession(context, sessionId)
        val targetId = summaries.firstOrNull()?.projectId ?: "default"
        val file = projectJsonFile(context, sessionId, targetId)
        if (!file.exists()) return@withContext null
        val raw = runCatching { file.readText() }.getOrNull() ?: return@withContext null
        VenProjectJson.decode(raw)
    }

    suspend fun saveProject(context: Context, project: VenProject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = projectJsonFile(context, project.sessionId, project.projectId)
            val updated = project.copy(updatedAtMillis = System.currentTimeMillis())
            file.writeText(VenProjectJson.encode(updated))
        }
    }

    /**
     * Copies a chosen gallery or camera photo into app-private storage under a unique
     * versioned filename so the URI always changes on replacement and Compose/renderers
     * immediately reload the new image. Keeps the previous photo intact if copy fails
     * and retains up to 4 recent versions so Undo after photo replacement works offline.
     */
    suspend fun persistLocalPhoto(
        context: Context,
        sessionId: Long,
        sourceUri: Uri,
        projectId: String = "default",
        previousPhotoUriString: String? = null
    ): Uri? = withContext(Dispatchers.IO) {
        val dest = newVersionedPhotoFile(context, sessionId, projectId)
        val result = runCatching {
            val copiedBytes = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    val bytes = input.copyTo(output)
                    output.flush()
                    bytes
                }
            } ?: return@runCatching null

            if (copiedBytes <= 0L || !dest.exists()) {
                dest.delete()
                return@runCatching null
            }

            // Prune very old versioned photos for this design beyond the 4 most recent (preserves Undo)
            val prefix = localPhotoPrefix(sessionId, projectId)
            val versions = projectDir(context).listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".jpg") && it.absolutePath != dest.absolutePath }
                .sortedByDescending { it.lastModified() }
            versions.drop(3).forEach { old ->
                if (previousPhotoUriString != Uri.fromFile(old).toString()) {
                    runCatching { old.delete() }
                }
            }

            Uri.fromFile(dest)
        }.getOrNull()

        if (result == null && dest.exists()) {
            runCatching { dest.delete() }
        }
        result
    }
}
