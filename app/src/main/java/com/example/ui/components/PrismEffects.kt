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
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
 * Single shared animation phase (0..2*PI) read strictly inside draw blocks
 * so ALL buttons, tabs, nav panels, folders, and file cards animate at 60/120fps
 * with ZERO per-card infinite transitions!
 */
val LocalPrismAnimPhase = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/**
 * Zero-blur, hardware-friendly 60/120fps optical backdrop for all 10 Mr Player 2.0 themes.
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

    val touchRippleAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (touchHolder.isPressed.value) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (touchHolder.isPressed.value) 90 else 360
        ),
        label = "liquid_ripple_alpha"
    )
    val touchRippleExpand by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (touchHolder.isPressed.value) 1f else 1.85f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (touchHolder.isPressed.value) 140 else 420
        ),
        label = "liquid_ripple_expand"
    )
    val lastTouchPos = remember { mutableStateOf(Offset.Unspecified) }

    val needsBackdropAnim =
        theme.liquidEnabled ||
        theme.id == AppThemeId.ANIMATED_UI ||
        theme.lavaEnabled ||
        theme.id == AppThemeId.FROSTY_GLASS ||
        theme.id == AppThemeId.NEON_GLOW ||
        theme.id == AppThemeId.AMBIENT_SYNC

    val animPhaseState: State<Float> = if (needsBackdropAnim) {
        val infinite = rememberInfiniteTransition(label = "bg_fx")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                tween(
                    durationMillis = when (theme.id) {
                        AppThemeId.ANIMATED_UI -> 3400
                        AppThemeId.NEON_GLOW -> 4800
                        else -> 7200
                    },
                    easing = LinearEasing
                ),
                RepeatMode.Restart
            ),
            label = "phase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val trackerModifier = if (
        theme.liquidEnabled ||
        theme.lavaEnabled ||
        theme.id == AppThemeId.ANIMATED_UI ||
        theme.id == AppThemeId.NEON_GLOW ||
        theme.id == AppThemeId.FROSTY_GLASS
    ) {
        Modifier.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull()
                    if (change != null) {
                        if (change.pressed) {
                            touchHolder.position.value = change.position
                            lastTouchPos.value = change.position
                            touchHolder.isPressed.value = true
                        } else {
                            touchHolder.isPressed.value = false
                            touchHolder.position.value = Offset.Unspecified
                        }
                    }
                }
            }
        }
    } else Modifier

    CompositionLocalProvider(
        LocalLiquidTouch provides touchHolder,
        LocalPrismAnimPhase provides animPhaseState
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(theme.backgroundBrush())
                .then(trackerModifier)
        ) {
            val previewPainter = if (LocalInspectionMode.current && theme.backgroundDrawableRes != null) {
                painterResource(theme.backgroundDrawableRes)
            } else null

            val effectiveCustomBg = theme.customBgOverridePath
                ?: if (theme.id == AppThemeId.CUSTOM_STUDIO) theme.customBgImagePath else null

            if (!effectiveCustomBg.isNullOrBlank()) {
                AsyncImage(
                    model = File(effectiveCustomBg),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                val customVeil = when (theme.id) {
                    AppThemeId.LIQUID_GLASS -> Color(0x0AFFFFFF)
                    AppThemeId.NEON_GLOW -> Color(0xAE010207)
                    AppThemeId.LAVA_HOT -> Color(0x5E140301)
                    AppThemeId.FROSTY_GLASS -> Color(0x36041628)
                    else -> Color(0x46000000)
                }
                Box(Modifier.fillMaxSize().background(customVeil))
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
                    AppThemeId.LIQUID_GLASS -> Color.Transparent
                    AppThemeId.FLAT_COLOR -> Color(0x4A060B16)
                    AppThemeId.NEON_GLOW -> Color(0xAD010207)
                    AppThemeId.ANIMATED_UI -> Color(0x3807031A)
                    AppThemeId.AMBIENT_SYNC -> Color(0x5405050D)
                    AppThemeId.FROSTY_GLASS -> Color(0x38041628)
                    AppThemeId.LAVA_HOT -> Color(0x62130301)
                    AppThemeId.SUNSET_TROPICAL -> Color(0x4E1A081E)
                    else -> Color(0x58000000)
                }
                Box(Modifier.fillMaxSize().background(veilColor))
            }

            // Single fast GPU Canvas — ZERO Modifier.blur() offscreen pass, ZERO heap churn!
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val animPhase = animPhaseState.value

                when {
                    theme.liquidEnabled -> {
                        // Living liquid specular light drift kissing outer crystal bezel (zero matte fog!)
                        val sway = (sin(animPhase) * 0.5f + 0.5f)
                        val inset = 7f
                        val cornerR = androidx.compose.ui.geometry.CornerRadius(54f, 54f)
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.85f),
                                    Color.White.copy(alpha = 0.14f + sway * 0.16f),
                                    Color(0x669B78FF),
                                    Color(0x803BF2E8)
                                ),
                                start = Offset(w * (0.05f + sway * 0.15f), 0f),
                                end = Offset(w * (0.95f - sway * 0.10f), h)
                            ),
                            topLeft = Offset(inset, inset),
                            size = androidx.compose.ui.geometry.Size(w - inset * 2f, h - inset * 2f),
                            cornerRadius = cornerR,
                            style = Stroke(width = 2.4f)
                        )

                        // Delicate flowing water-glint arc drifting subtly across top glass edge
                        val glintX = w * (0.18f + sway * 0.64f)
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.90f), Color.Transparent),
                                startX = glintX - 180f,
                                endX = glintX + 180f
                            ),
                            start = Offset((glintX - 180f).coerceAtLeast(36f), inset + 1f),
                            end = Offset((glintX + 180f).coerceAtMost(w - 36f), inset + 1f),
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round
                        )

                        // Living concentric liquid droplet lens + fading water ripple on touch/drag!
                        val p = lastTouchPos.value
                        if (touchRippleAlpha > 0.01f && p != Offset.Unspecified) {
                            val rCore = 76f * touchRippleExpand
                            val rOuter = 132f * touchRippleExpand
                            // Outer expanding refractive water wave
                            drawCircle(
                                color = Color(0xFF42F4EC).copy(alpha = 0.42f * touchRippleAlpha),
                                radius = rOuter,
                                center = p,
                                style = Stroke(width = 2.4f)
                            )
                            drawCircle(
                                color = Color(0xFF9F7EFF).copy(alpha = 0.34f * touchRippleAlpha),
                                radius = rOuter * 0.78f,
                                center = p,
                                style = Stroke(width = 2.0f)
                            )
                            // Clear magnifying liquid droplet body
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.30f * touchRippleAlpha),
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.22f * touchRippleAlpha),
                                        Color.Transparent
                                    ),
                                    center = p,
                                    radius = rCore
                                ),
                                radius = rCore,
                                center = p
                            )
                            // Bright crisp white wet highlight dot on upper-left of droplet
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f * touchRippleAlpha),
                                radius = rCore * 0.16f,
                                center = Offset(p.x - rCore * 0.32f, p.y - rCore * 0.32f)
                            )
                            // Razor-sharp Fresnel edge of the water drop
                            drawCircle(
                                color = Color.White.copy(alpha = 0.78f * touchRippleAlpha),
                                radius = rCore,
                                center = p,
                                style = Stroke(width = 1.8f)
                            )
                        }
                    }

                    theme.id == AppThemeId.NEON_GLOW -> {
                        val pulse = (sin(animPhase * 2f) * 0.5f + 0.5f)
                        val step = 72f
                        val gridCyan = Color(0xFF00FFF5).copy(alpha = 0.08f + pulse * 0.05f)
                        var x = 0f
                        while (x < w) {
                            drawLine(gridCyan, Offset(x, 0f), Offset(x, h), strokeWidth = 1.1f)
                            x += step
                        }
                        var y = 0f
                        while (y < h) {
                            drawLine(gridCyan, Offset(0f, y), Offset(w, y), strokeWidth = 1.1f)
                            y += step
                        }
                        // High-intensity HDR neon ambient light pools over pitch-dark obsidian
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x9900FFF5), Color(0x2800A8FF), Color.Transparent),
                                center = Offset(w * 0.08f, h * 0.12f),
                                radius = w * 0.80f
                            ),
                            radius = w * 0.80f,
                            center = Offset(w * 0.08f, h * 0.12f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x92FF00EE), Color(0x229900FF), Color.Transparent),
                                center = Offset(w * 0.92f, h * 0.82f),
                                radius = w * 0.82f
                            ),
                            radius = w * 0.82f,
                            center = Offset(w * 0.92f, h * 0.82f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0x4540FF1A), Color.Transparent),
                                center = Offset(w * 0.85f, h * 0.22f),
                                radius = w * 0.45f
                            ),
                            radius = w * 0.45f,
                            center = Offset(w * 0.85f, h * 0.22f)
                        )
                        // Electric neon spark burst on touch
                        val p = lastTouchPos.value
                        if (touchRippleAlpha > 0.01f && p != Offset.Unspecified) {
                            val rSpark = 92f * touchRippleExpand
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Color(0x8800FFF5).copy(alpha = 0.55f * touchRippleAlpha), Color(0x55FF00EE).copy(alpha = 0.3f * touchRippleAlpha), Color.Transparent),
                                    center = p,
                                    radius = rSpark
                                ),
                                radius = rSpark,
                                center = p
                            )
                            drawCircle(
                                color = Color(0xFF00FFF5).copy(alpha = 0.85f * touchRippleAlpha),
                                radius = rSpark * 0.82f,
                                center = p,
                                style = Stroke(width = 2.8f)
                            )
                            drawCircle(
                                color = Color(0xFFFF00EE).copy(alpha = 0.72f * touchRippleAlpha),
                                radius = rSpark * 0.52f,
                                center = p,
                                style = Stroke(width = 2.2f)
                            )
                        }
                    }

                    theme.id == AppThemeId.FROSTY_GLASS -> {
                        val sweepX = w * (0.14f + 0.72f * ((sin(animPhase) + 1f) * 0.5f))
                        drawRect(
                            brush = Brush.linearGradient(
                                listOf(Color.Transparent, Color(0x28BDF4FF), Color.Transparent),
                                start = Offset(sweepX - 180f, 0f),
                                end = Offset(sweepX + 140f, h)
                            )
                        )
                        // Crisp drifting glacial ice crystal diamonds (no hazy white fog)
                        for (i in 0 until 18) {
                            val seed = i * 0.618f
                            val x = ((seed * 2.7f + sin(animPhase + i) * 0.02f) % 1f) * w
                            val y = (((animPhase / (2f * PI).toFloat()) + seed) % 1f) * h
                            val r = 1.6f + (i % 3) * 1.1f
                            val a = 0.38f + (sin(animPhase * 2f + i) * 0.5f + 0.5f) * 0.48f
                            drawCircle(Color(0xFFDFF9FF).copy(alpha = a), radius = r, center = Offset(x, y))
                        }
                        val p = lastTouchPos.value
                        if (touchRippleAlpha > 0.01f && p != Offset.Unspecified) {
                            val rIce = 74f * touchRippleExpand
                            for (i in 0 until 6) {
                                val a = (i * (2f * PI / 6f)).toFloat()
                                drawLine(
                                    color = Color(0xFFD9F7FF).copy(alpha = 0.78f * touchRippleAlpha),
                                    start = p,
                                    end = Offset(p.x + cos(a) * rIce, p.y + sin(a) * rIce),
                                    strokeWidth = 2.0f,
                                    cap = StrokeCap.Round
                                )
                            }
                            drawCircle(
                                color = Color(0xFF96F2FF).copy(alpha = 0.62f * touchRippleAlpha),
                                radius = rIce * 0.66f,
                                center = p,
                                style = Stroke(width = 1.8f)
                            )
                        }
                    }

                    theme.id == AppThemeId.ANIMATED_UI -> {
                        val ox1 = w * (0.24f + 0.28f * cos(animPhase))
                        val oy1 = h * (0.20f + 0.18f * sin(animPhase))
                        val ox2 = w * (0.76f + 0.22f * sin(animPhase))
                        val oy2 = h * (0.68f + 0.20f * cos(animPhase))
                        val ox3 = w * (0.50f + 0.30f * sin(animPhase * 1.5f))
                        val oy3 = h * (0.45f + 0.24f * cos(animPhase * 1.2f))
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0xB39B5CFF), Color.Transparent), center = Offset(ox1, oy1), radius = w * 0.66f),
                            radius = w * 0.66f,
                            center = Offset(ox1, oy1)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0xA6FF389C), Color.Transparent), center = Offset(ox2, oy2), radius = w * 0.62f),
                            radius = w * 0.62f,
                            center = Offset(ox2, oy2)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(listOf(Color(0x8800F6FF), Color.Transparent), center = Offset(ox3, oy3), radius = w * 0.54f),
                            radius = w * 0.54f,
                            center = Offset(ox3, oy3)
                        )
                        // Floating glowing aurora bokeh orbs drifting continuously
                        for (i in 0 until 16) {
                            val seed = i * 0.618f
                            val bx = ((seed * 3.17f + cos(animPhase + i * 0.7f) * 0.06f) % 1f) * w
                            val by = ((1f - ((animPhase / (2f * PI).toFloat()) + seed) % 1f)) * h
                            val col = when (i % 3) {
                                0 -> Color(0xFF00F6FF)
                                1 -> Color(0xFFFF389C)
                                else -> Color(0xFFC266FF)
                            }
                            drawCircle(
                                color = col.copy(alpha = 0.55f),
                                radius = 3.0f + (i % 4) * 1.8f,
                                center = Offset(bx, by)
                            )
                        }
                        val p = lastTouchPos.value
                        if (touchRippleAlpha > 0.01f && p != Offset.Unspecified) {
                            val rr = 82f * touchRippleExpand
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    listOf(Color(0xFFC266FF), Color(0xFF00F6FF), Color(0xFFFF389C), Color(0xFFC266FF)),
                                    center = p
                                ),
                                radius = rr,
                                center = p,
                                alpha = 0.88f * touchRippleAlpha,
                                style = Stroke(width = 5.0f)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.55f * touchRippleAlpha),
                                radius = rr * 0.58f,
                                center = p,
                                style = Stroke(width = 2.0f)
                            )
                        }
                    }

                    theme.lavaEnabled -> {
                        val pulse = (sin(animPhase * 2.2f) * 0.5f + 0.5f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xFFFF4500).copy(alpha = 0.24f + pulse * 0.14f),
                                    Color(0xFFFF1A00).copy(alpha = 0.48f + pulse * 0.16f)
                                ),
                                startY = h * 0.36f,
                                endY = h
                            )
                        )
                        val drift = animPhase / (2f * PI).toFloat()
                        for (i in 0 until 22) {
                            val seed = i * 0.618f
                            val x = ((seed * 3.1f + sin(animPhase * 1.3f + i) * 0.045f) % 1f) * w
                            val yProg = (drift * (1.8f + (i % 3) * 0.4f) + seed) % 1f
                            val y = h * (1f - yProg)
                            val alpha = (1f - yProg).coerceIn(0f, 1f) * 0.92f
                            drawCircle(
                                color = when (i % 3) {
                                    0 -> Color(0xFFFFF499).copy(alpha = alpha)
                                    1 -> Color(0xFFFF9800).copy(alpha = alpha)
                                    else -> Color(0xFFFF3D00).copy(alpha = alpha)
                                },
                                radius = 2.4f + (i % 4) * 1.35f,
                                center = Offset(x, y)
                            )
                        }
                        // Touch-responsive molten magma fracture burst under finger
                        val p = lastTouchPos.value
                        if (touchRippleAlpha > 0.01f && p != Offset.Unspecified) {
                            val rBurst = 98f * touchRippleExpand
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(
                                        Color(0xFFFFEE58).copy(alpha = 0.48f * touchRippleAlpha),
                                        Color(0xFFFF3D00).copy(alpha = 0.32f * touchRippleAlpha),
                                        Color.Transparent
                                    ),
                                    center = p,
                                    radius = rBurst
                                ),
                                radius = rBurst,
                                center = p
                            )
                            for (i in 0 until 7) {
                                val a = (i * (2f * PI / 7f) + 0.25f).toFloat()
                                val len = rBurst * (0.72f + (i % 2) * 0.32f)
                                val end = Offset(p.x + cos(a) * len, p.y + sin(a) * len)
                                drawLine(
                                    color = Color(0xFFFF3D00).copy(alpha = 0.65f * touchRippleAlpha),
                                    start = p,
                                    end = end,
                                    strokeWidth = 6.0f,
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = Color(0xFFFFF07A).copy(alpha = 0.95f * touchRippleAlpha),
                                    start = p,
                                    end = end,
                                    strokeWidth = 2.0f,
                                    cap = StrokeCap.Round
                                )
                            }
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
