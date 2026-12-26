package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.LocalCadenceSemanticColors
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay

/**
 * Architectural deep obsidian ground matching the AVENZO adaptive launcher icon.
 */
private val AvenzoObsidianMarkGround = Color(0xFF10141F)
private val AvenzoWhiteStroke = Color(0xFFF8FAFC)
private val AvenzoBlueAccent = Color(0xFF4B8DFF)

/**
 * Pure geometric AVENZO 'A' apex + slanted electric blue tempo crossbar.
 * Adapts to transparent surfaces or dark badge surfaces without bitmap scaling artifacts.
 */
@Composable
fun AvenzoLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    chevronColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(semanticsModifier)
    ) {
        val w = this.size.width
        val h = this.size.height

        // Electric blue slanted tempo bar emerging cleanly behind the right strut
        val accentBar = Path().apply {
            moveTo(w * 0.31f, h * 0.72f)
            lineTo(w * 0.355f, h * 0.60f)
            lineTo(w * 0.785f, h * 0.385f)
            lineTo(w * 0.785f, h * 0.50f)
            close()
        }
        drawPath(path = accentBar, color = accentColor)

        // Sharp geometric architectural A chevron
        val chevron = Path().apply {
            moveTo(w * 0.50f, h * 0.14f)
            lineTo(w * 0.82f, h * 0.86f)
            lineTo(w * 0.665f, h * 0.86f)
            lineTo(w * 0.50f, h * 0.46f)
            lineTo(w * 0.335f, h * 0.86f)
            lineTo(w * 0.18f, h * 0.86f)
            close()
        }
        drawPath(path = chevron, color = chevronColor)
    }
}

/**
 * Rounded-square obsidian brand emblem matching the Android home screen AVENZO icon 1:1.
 */
@Composable
fun AvenzoBrandBadge(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    cornerRadius: Dp = (size * 0.28f),
    contentDescription: String? = "AVENZO logo"
) {
    val semantic = LocalCadenceSemanticColors.current
    val borderColor = if (semantic.isDark) {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    } else {
        Color(0xFF1F273B)
    }

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = AvenzoObsidianMarkGround,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AvenzoLogoMark(
                size = size * 0.66f,
                chevronColor = AvenzoWhiteStroke,
                accentColor = AvenzoBlueAccent,
                contentDescription = contentDescription
            )
        }
    }
}

/**
 * Cohesive AVENZO emblem + tracked uppercase logotype for headers, NavigationRail, and About.
 */
@Composable
fun AvenzoBrandLockup(
    modifier: Modifier = Modifier,
    badgeSize: Dp = 28.dp,
    fontSize: TextUnit = 13.sp,
    letterSpacing: TextUnit = 2.0.sp,
    subtitle: String? = null,
    showBadge: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        if (showBadge) {
            AvenzoBrandBadge(
                size = badgeSize,
                contentDescription = null
            )
            Spacer(Modifier.width(9.dp))
        }
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "AVENZO",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = fontSize,
                lineHeight = fontSize * 1.15f,
                letterSpacing = letterSpacing,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Brief, non-blocking Quiet Precision cold-launch brand reveal overlay.
 * Dissolves cleanly into the main workspace and respects Reduced Motion settings.
 */
@Composable
fun AvenzoSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) return@LaunchedEffect
        entered = true
        delay(if (reducedMotion) 220L else 560L)
        onFinished()
    }

    val markScale by animateFloatAsState(
        targetValue = if (entered || reducedMotion) 1f else 0.92f,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 120)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        },
        label = "avenzo_splash_scale"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 120)),
        exit = fadeOut(tween(durationMillis = if (reducedMotion) 120 else 240))
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag("avenzo_splash_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        scaleX = markScale
                        scaleY = markScale
                    }
            ) {
                AvenzoBrandBadge(
                    size = 76.dp,
                    cornerRadius = 22.dp,
                    contentDescription = "AVENZO"
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "AVENZO",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    letterSpacing = 4.2.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "QUIET PRECISION TRAINING",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 1.8.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
