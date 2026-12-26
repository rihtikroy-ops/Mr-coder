package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import com.example.model.AppThemeId
import com.example.ui.theme.LocalPrismTheme
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draw-phase-only holder so touch coordinates update liquid ripples inside Canvas
 * WITHOUT ever triggering Compose tree recompositions (butter-smooth 60/120fps!).
 */
@Immutable
class LiquidTouchHolder(
    val position: MutableState<Offset> = mutableStateOf(Offset.Unspecified),
    val isPressed: MutableState<Boolean> = mutableStateOf(false)
)

val LocalLiquidTouch = staticCompositionLocalOf { LiquidTouchHolder() }

/**
 * Zero-blur, hardware-friendly 60/120fps optical backdrop for all 10 PrismX themes.
 * Uses pure multi-stop radial gradients & pre-allocated Paths (no full-screen Gaussian blur)
 * so taps, scrolls, and page transitions feel instant while glass refraction stays lush & vivid.
 */
@Composable
fun PrismBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPrismTheme.current
    val touchHolder = remember { LiquidTouchHolder() }
    val reusableWavePath = remember { Path() }

    val needsBackdropAnim = theme.liquidEnabled ||
        theme.id == AppThemeId.ANIMATED_UI ||
        theme.lavaEnabled ||
        theme.id == AppThemeId.FROSTY_GLASS

    val animPhase: Float = if (needsBackdropAnim) {
        val infinite = rememberInfiniteTransition(label = "bg_fx")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
            label = "phase"
        )
        p
    } else 0f

    val trackerModifier = if (theme.liquidEnabled) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull()
                    if (change != null) {
                        touchHolder.position.value = change.position
                        touchHolder.isPressed.value = change.pressed
                    }
                }
            }
        }
    } else Modifier

    CompositionLocalProvider(LocalLiquidTouch provides touchHolder) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(theme.backgroundBrush())
                .then(trackerModifier)
        ) {
            val previewPainter = if (LocalInspectionMode.current && theme.backgroundDrawableRes != null) {
                painterResource(theme.backgroundDrawableRes)
            } else null

            if (theme.id == AppThemeId.CUSTOM_STUDIO && !theme.customBgImagePath.isNullOrBlank()) {
                AsyncImage(
                    model = File(theme.customBgImagePath),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(Modifier.fillMaxSize().background(theme.background.copy(alpha = 0.42f)))
            } else if (theme.backgroundDrawableRes != null) {
                AsyncImage(
                    model = theme.backgroundDrawableRes,
                    contentDescription = null,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                val veilColor = when (theme.id) {
                    AppThemeId.FROSTY_GLASS -> Color(0x52061E36)
                    AppThemeId.LAVA_HOT -> Color(0x581A0402)
                    AppThemeId.SUNSET_TROPICAL -> Color(0x4E1F0B22)
                    else -> Color(0x66000000)
                }
                Box(Modifier.fillMaxSize().background(veilColor))
            }

            // Single fast GPU Canvas — ZERO Modifier.blur() offscreen pass, ZERO heap churn!
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                when {
                    theme.liquidEnabled -> {
                        val orb1 = Offset(w * (0.18f + 0.14f * cos(animPhase)), h * (0.18f + 0.10f * sin(animPhase)))
                        val orb2 = Offset(w * (0.84f + 0.12f * sin(animPhase)), h * (0.44f + 0.14f * cos(animPhase)))
                        val orb3 = Offset(w * (0.34f + 0.20f * sin(animPhase)), h * (0.78f + 0.10f * cos(animPhase)))
                        val orb4 = Offset(w * (0.74f + 0.14f * cos(animPhase)), h * (0.88f + 0.06f * sin(animPhase)))

                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xD800F0FF), Color(0x550077FF), Color.Transparent),
                                center = orb1,
                                radius = w * 0.64f
                            ),
                            radius = w * 0.64f,
                            center = orb1
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xCC9E5CFF), Color(0x4A4169FF), Color.Transparent),
                                center = orb2,
                                radius = w * 0.60f
                            ),
                            radius = w * 0.60f,
                            center = orb2
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xCC00FFD5), Color(0x440088AA), Color.Transparent),
                                center = orb3,
                                radius = w * 0.56f
                            ),
                            radius = w * 0.56f,
                            center = orb3
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xAAFF5EC4), Color(0x385E60CE), Color.Transparent),
                                center = orb4,
                                radius = w * 0.48f
                            ),
                            radius = w * 0.48f,
                            center = orb4
                        )

                        // Undulating liquid wave ribbons (reusing single Path object!)
                        for (band in 0..1) {
                            val baseY = h * (0.34f + band * 0.30f)
                            val amp = 38f + band * 16f
                            reusableWavePath.reset()
                            reusableWavePath.moveTo(-30f, baseY)
                            val steps = 8
                            for (i in 1..steps) {
                                val px = (w + 60f) * (i.toFloat() / steps) - 30f
                                val py = baseY + sin(animPhase + i * 0.9f + band * 1.4f) * amp
                                reusableWavePath.lineTo(px, py)
                            }
                            drawPath(
                                path = reusableWavePath,
                                brush = Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0x556CF7FF),
                                        Color(0x66FFFFFF),
                                        Color(0x559E7BFF),
                                        Color.Transparent
                                    )
                                ),
                                style = Stroke(width = 22f - band * 5f, cap = StrokeCap.Round)
                            )
                        }

                        // Floating crystal glass micro-bubbles
                        val drift = animPhase / (2f * PI).toFloat()
                        for (i in 0 until 8) {
                            val seed = (i + 1) * 0.731f
                            val bx = ((seed * 2.13f + sin(animPhase + i) * 0.04f) % 1f) * w
                            val by = h * (1f - ((drift + seed) % 1f))
                            val r = 7f + (i % 4) * 4f
                            val center = Offset(bx, by)
                            drawCircle(
                                color = Color(0x36B8F8FF),
                                radius = r,
                                center = center
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.55f),
                                radius = r,
                                center = center,
                                style = Stroke(width = 1.2f)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = r * 0.25f,
                                center = Offset(bx - r * 0.30f, by - r * 0.30f)
                            )
                        }

                        // Live draw-phase-only touch ripple lens
                        val p = touchHolder.position.value
                        if (p != Offset.Unspecified) {
                            val pressed = touchHolder.isPressed.value
                            val lensR = if (pressed) 165f else 110f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color.White.copy(alpha = if (pressed) 0.30f else 0.14f),
                                        Color(0x386CF7FF),
                                        Color.Transparent
                                    ),
                                    center = p,
                                    radius = lensR
                                ),
                                radius = lensR,
                                center = p
                            )
                            if (pressed) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.55f),
                                    radius = lensR * 0.6f,
                                    center = p,
                                    style = Stroke(width = 2.2f)
                                )
                            }
                        }
                    }

                    theme.id == AppThemeId.NEON_GLOW -> {
                        val step = 76f
                        val gridColor = theme.primary.copy(alpha = 0.13f)
                        var x = 0f
                        while (x < w) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            x += step
                        }
                        var y = 0f
                        while (y < h) {
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            y += step
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x7000FFF0), Color.Transparent),
                                center = Offset(w * 0.1f, h * 0.14f),
                                radius = w * 0.72f
                            ),
                            radius = w * 0.72f,
                            center = Offset(w * 0.1f, h * 0.14f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x68FF00E6), Color.Transparent),
                                center = Offset(w * 0.9f, h * 0.80f),
                                radius = w * 0.72f
                            ),
                            radius = w * 0.72f,
                            center = Offset(w * 0.9f, h * 0.80f)
                        )
                    }

                    theme.id == AppThemeId.FROSTY_GLASS -> {
                        val sweepX = w * (0.20f + 0.60f * ((sin(animPhase) + 1f) * 0.5f))
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(Color.Transparent, Color(0x36E6FAFF), Color.Transparent),
                                start = Offset(sweepX - 220f, 0f),
                                end = Offset(sweepX + 200f, h)
                            )
                        )
                        for (i in 0 until 12) {
                            val seed = i * 0.618f
                            val x = ((seed * 2.7f) % 1f) * w
                            val y = (((animPhase / (2f * PI).toFloat()) + seed) % 1f) * h
                            drawCircle(Color.White.copy(alpha = 0.55f), radius = 2.2f + (i % 3), center = Offset(x, y))
                        }
                    }

                    theme.id == AppThemeId.ANIMATED_UI -> {
                        val ox1 = w * (0.28f + 0.24f * cos(animPhase))
                        val oy1 = h * (0.22f + 0.16f * sin(animPhase))
                        val ox2 = w * (0.76f + 0.20f * sin(animPhase))
                        val oy2 = h * (0.68f + 0.18f * cos(animPhase))
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x999B5CFF), Color.Transparent), center = Offset(ox1, oy1), radius = w * 0.62f),
                            radius = w * 0.62f,
                            center = Offset(ox1, oy1)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x88FF3D9A), Color.Transparent), center = Offset(ox2, oy2), radius = w * 0.58f),
                            radius = w * 0.58f,
                            center = Offset(ox2, oy2)
                        )
                    }

                    theme.lavaEnabled -> {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0x45FF4500), Color(0x78FF1A00)),
                                startY = h * 0.42f,
                                endY = h
                            )
                        )
                        val drift = animPhase / (2f * PI).toFloat()
                        for (i in 0 until 14) {
                            val seed = i * 0.618f
                            val x = ((seed * 3.1f + sin(animPhase + i) * 0.04f) % 1f) * w
                            val yProg = (drift * 2f + seed) % 1f
                            val y = h * (1f - yProg)
                            val alpha = (1f - yProg).coerceIn(0f, 1f) * 0.85f
                            drawCircle(
                                color = if (i % 2 == 0) Color(0xFFFFEA66).copy(alpha = alpha) else Color(0xFFFF5E1A).copy(alpha = alpha),
                                radius = 2.6f + (i % 3) * 1.4f,
                                center = Offset(x, y)
                            )
                        }
                    }

                    theme.ambientReactive -> {
                        val pulse = theme.ambientPulse
                        val r1 = w * (0.48f + pulse * 0.32f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(theme.primary.copy(alpha = 0.36f + pulse * 0.30f), Color.Transparent),
                                center = Offset(w * 0.5f, h * 0.30f),
                                radius = r1
                            ),
                            radius = r1,
                            center = Offset(w * 0.5f, h * 0.30f)
                        )
                        val r2 = w * (0.36f + pulse * 0.28f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(theme.secondary.copy(alpha = 0.28f + pulse * 0.26f), Color.Transparent),
                                center = Offset(w * 0.5f, h * 0.78f),
                                radius = r2
                            ),
                            radius = r2,
                            center = Offset(w * 0.5f, h * 0.78f)
                        )
                    }
                }
            }

            content()
        }
    }
}
