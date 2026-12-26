package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.AppThemeId
import com.example.ui.theme.LocalPrismTheme
import java.io.File
import kotlin.math.roundToInt

/**
 * Ultra-fast, zero-lag optical glass surface card!
 * Zero per-card infinite animations, zero onGloballyPositioned observers, zero heavy shadows
 * inside scrolling lists — pure hardware-composited gradient sheen, crisp specular top rim,
 * caustic lower bounce, and theme-native luminous borders running at locked 60/120fps.
 */
@Composable
fun PrismSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    isHeaderOrFooter: Boolean = false,
    isFooter: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalPrismTheme.current
    val shape = RoundedCornerShape(theme.cornerRadius)
    val isGlassLike = theme.glassEnabled || theme.liquidEnabled
    val bgBase = when {
        isFooter -> theme.footerBg
        isHeaderOrFooter -> theme.headerBg
        else -> theme.card
    }

    val surfaceFillBrush = remember(theme.id, theme.card, theme.primary, theme.secondary, isFooter, isHeaderOrFooter) {
        when {
            theme.liquidEnabled -> Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.24f),
                    theme.primary.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0.05f),
                    theme.secondary.copy(alpha = 0.16f)
                )
            )
            theme.id == AppThemeId.FROSTY_GLASS -> Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.28f),
                    Color(0x3DA8EBFF),
                    Color(0x1AE8FAFF),
                    Color(0x3064C8FF)
                )
            )
            theme.id == AppThemeId.SUNSET_TROPICAL -> Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.20f),
                    Color(0x38FF6B9D),
                    Color(0x28FFB347),
                    Color(0x2A2CE3D6)
                )
            )
            theme.lavaEnabled -> Brush.verticalGradient(
                listOf(Color(0x80260703), Color(0x903A0C04), Color(0x66FF3D00))
            )
            theme.id == AppThemeId.NEON_GLOW -> Brush.linearGradient(
                listOf(Color(0xBA080D1F), Color(0x9E0A1026), Color(0xB8150624))
            )
            else -> Brush.verticalGradient(listOf(bgBase, bgBase.copy(alpha = 0.88f)))
        }
    }

    val borderBrush = remember(theme.id, theme.primary, theme.secondary, theme.accent, theme.borderColor) {
        when {
            theme.liquidEnabled -> Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    theme.primary.copy(alpha = 0.55f),
                    Color.White.copy(alpha = 0.18f),
                    theme.accent.copy(alpha = 0.70f)
                )
            )
            theme.id == AppThemeId.FROSTY_GLASS -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.88f), Color(0x99A6EDFF), Color(0x3DFFFFFF))
            )
            theme.id == AppThemeId.NEON_GLOW -> Brush.linearGradient(
                listOf(Color(0xFFE0FFFF), theme.primary, theme.secondary, theme.accent)
            )
            theme.lavaEnabled -> Brush.verticalGradient(
                listOf(Color(0xCCFFD54F), Color(0xF0FF5E1A), Color(0xFFFF1A00))
            )
            theme.animatedEnabled -> Brush.linearGradient(
                listOf(theme.primary, theme.secondary, theme.accent)
            )
            else -> Brush.linearGradient(listOf(theme.borderColor, theme.borderColor.copy(alpha = 0.35f)))
        }
    }

    val customImgPath = when {
        theme.id != AppThemeId.CUSTOM_STUDIO -> null
        isFooter -> theme.customFooterImagePath
        isHeaderOrFooter -> theme.customHeaderImagePath
        else -> theme.customButtonImagePath
    }

    val baseClick = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .background(surfaceFillBrush)
            .drawWithContent {
                drawContent()
                if (isGlassLike) {
                    val w = size.width
                    val h = size.height
                    val r = theme.cornerRadius.toPx()
                    // Curved upper optical glass meniscus highlight
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = if (theme.liquidEnabled) 0.24f else 0.20f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = h * 0.40f
                        )
                    )
                    // Razor-sharp bright glass top rim bevel
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.82f),
                                Color.White.copy(alpha = 0.90f),
                                Color.White.copy(alpha = 0.38f),
                                Color.Transparent
                            )
                        ),
                        start = Offset(r * 0.65f, 1.5f),
                        end = Offset(w - r * 0.65f, 1.5f),
                        strokeWidth = 2f
                    )
                    // Subtle lower caustic bounce
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, theme.primary.copy(alpha = 0.12f)),
                            startY = h * 0.78f,
                            endY = h
                        )
                    )
                }
            }
            .border(
                border = BorderStroke(
                    width = when {
                        theme.liquidEnabled -> 1.25.dp
                        theme.glowEnabled -> 1.5.dp
                        else -> 1.dp
                    },
                    brush = borderBrush
                ),
                shape = shape
            )
            .then(baseClick)
    ) {
        if (!customImgPath.isNullOrBlank()) {
            AsyncImage(
                model = File(customImgPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(Modifier.matchParentSize().background(Color(0x55000000)))
        }
        content()
    }
}

/**
 * Optical elevated text with crisp shadow depth above glass surfaces.
 */
@Composable
fun PrismText(
    text: String,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color? = null,
    maxLines: Int = 1,
    isHeroTitle: Boolean = false,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    val resolvedColor = color ?: theme.textPrimary

    val textShadow = when {
        theme.id == AppThemeId.NEON_GLOW -> Shadow(
            color = theme.glowColor.copy(alpha = 0.92f),
            offset = Offset.Zero,
            blurRadius = if (isHeroTitle) 22f else 12f
        )
        theme.lavaEnabled -> Shadow(
            color = Color(0xDDFF4500),
            offset = Offset(0f, 2f),
            blurRadius = 14f
        )
        theme.liquidEnabled || theme.id == AppThemeId.FROSTY_GLASS -> Shadow(
            color = Color(0xAA00162B),
            offset = Offset(0f, 2.5f),
            blurRadius = 8f
        )
        theme.ambientReactive -> Shadow(
            color = theme.primary.copy(alpha = 0.6f),
            offset = Offset.Zero,
            blurRadius = 14f
        )
        else -> null
    }

    val jumpOffsetMod = if (theme.ambientReactive) {
        val jumpOffsetY by animateFloatAsState(
            targetValue = -theme.ambientPulse * (if (isHeroTitle) 10f else 4f),
            animationSpec = spring(dampingRatio = 0.5f, stiffness = 400f),
            label = "jump"
        )
        Modifier.offset { IntOffset(0, jumpOffsetY.roundToInt()) }
    } else Modifier

    Text(
        text = text,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        style = style.copy(color = resolvedColor, shadow = textShadow),
        modifier = modifier.then(jumpOffsetMod)
    )
}

/**
 * 3D Optical Glass Droplet Folder Icon — zero heavy shadow lag!
 */
@Composable
fun PrismFolderIcon(
    isHidden: Boolean,
    size: Dp = 50.dp,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (theme.glassEnabled) 0.34f else 0.14f),
                        theme.folderColor.copy(alpha = if (theme.glowEnabled) 0.38f else 0.28f),
                        theme.primary.copy(alpha = 0.20f)
                    )
                )
            )
            .border(
                width = if (theme.glowEnabled || theme.liquidEnabled) 1.4.dp else 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = if (theme.glassEnabled) 0.90f else 0.52f),
                        (if (isHidden) theme.accent else theme.folderColor).copy(alpha = 0.85f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (theme.id == AppThemeId.CUSTOM_STUDIO && !theme.customFolderImagePath.isNullOrBlank()) {
            AsyncImage(
                model = File(theme.customFolderImagePath),
                contentDescription = "Folder icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawOval(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.48f), Color.Transparent)
                    ),
                    topLeft = Offset(this.size.width * 0.12f, this.size.height * 0.05f),
                    size = Size(this.size.width * 0.76f, this.size.height * 0.42f)
                )
            }
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = null,
                tint = Color.Black.copy(alpha = 0.34f),
                modifier = Modifier
                    .size(size * 0.56f)
                    .offset(x = 0.dp, y = 2.dp)
            )
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = if (isHidden) "Hidden folder" else "Folder",
                tint = if (isHidden) theme.accent else theme.folderColor,
                modifier = Modifier.size(size * 0.56f)
            )
        }
        if (isHidden) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(theme.background)
                    .border(1.dp, theme.accent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Dot hidden",
                    tint = theme.accent,
                    modifier = Modifier.size(10.dp)
                )
            }
        }
    }
}

/**
 * MX-inspired custom HDR progress bar:
 * - Crisp glowing small DOT thumb showing current position
 * - REMAINING video time on the LEFT (-04:12)
 * - ACTUAL total video length on the RIGHT (12:45)
 */
@Composable
fun PrismMediaProgressBar(
    positionMs: Long,
    durationMs: Long,
    bufferedMs: Long = 0L,
    onSeek: (Long) -> Unit,
    onSeekPreview: ((Long) -> Unit)? = null,
    onSeekEnd: (() -> Unit)? = null,
    showTimes: Boolean = true,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val liveFraction = (positionMs.toFloat() / safeDuration).coerceIn(0f, 1f)
    val activeFraction = if (isDragging) dragFraction else liveFraction
    val bufferedFraction = (bufferedMs.toFloat() / safeDuration).coerceIn(0f, 1f)

    val displayedPosMs = (activeFraction * safeDuration).toLong()
    val remainingMs = (durationMs - displayedPosMs).coerceAtLeast(0L)

    val dotScale by animateFloatAsState(
        targetValue = if (isDragging) 1.55f else 1.0f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f),
        label = "dot_scale"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showTimes) {
                Text(
                    text = "-${formatDuration(remainingMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.primary,
                    modifier = Modifier.width(62.dp)
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs > 0L) {
                                val f = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                onSeek((f * durationMs).toLong())
                            }
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs > 0L) {
                                    isDragging = true
                                    dragFraction = (offset.x / trackWidthPx).coerceIn(0f, 1f)
                                    onSeekPreview?.invoke((dragFraction * durationMs).toLong())
                                }
                            },
                            onHorizontalDrag = { change, _ ->
                                if (durationMs > 0L) {
                                    change.consume()
                                    dragFraction = (change.position.x / trackWidthPx).coerceIn(0f, 1f)
                                    onSeekPreview?.invoke((dragFraction * durationMs).toLong())
                                }
                            },
                            onDragEnd = {
                                if (isDragging) {
                                    onSeek((dragFraction * durationMs).toLong())
                                    isDragging = false
                                    onSeekEnd?.invoke()
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                onSeekEnd?.invoke()
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(theme.sliderTrack)
                )
                if (bufferedFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(bufferedFraction)
                            .height(4.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.34f))
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(activeFraction)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(theme.sliderActive, theme.secondary, theme.accent)))
                )
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = ((activeFraction * trackWidthPx) - 7.dp.toPx()).roundToInt(),
                                y = 0
                            )
                        }
                        .scale(dotScale)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(theme.sliderThumb)
                        .border(2.dp, theme.sliderActive, CircleShape)
                )
            }

            if (showTimes) {
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.textSecondary,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

/**
 * Snappy, zero-lag glossy pill button.
 */
@Composable
fun PrismActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    filled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    val shape = RoundedCornerShape(theme.cornerRadius)

    val bgBrush = when {
        filled && theme.liquidEnabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.90f), theme.primary.copy(alpha = 0.92f))
        )
        filled -> Brush.linearGradient(listOf(theme.primary, theme.secondary.copy(alpha = 0.88f)))
        theme.glassEnabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.28f), theme.card, Color.White.copy(alpha = 0.10f))
        )
        else -> Brush.linearGradient(listOf(theme.surface.copy(alpha = 0.72f), theme.surface.copy(alpha = 0.55f)))
    }

    val borderBrush = if (theme.glassEnabled) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.90f), theme.borderColor.copy(alpha = 0.55f)))
    } else {
        Brush.linearGradient(listOf(theme.borderColor, theme.borderColor.copy(alpha = 0.4f)))
    }

    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(if (theme.glowEnabled || theme.liquidEnabled) 1.25.dp else 1.dp, borderBrush),
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(bgBrush)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (filled) Color(0xFF040914) else theme.textPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (filled) Color(0xFF040914) else theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
