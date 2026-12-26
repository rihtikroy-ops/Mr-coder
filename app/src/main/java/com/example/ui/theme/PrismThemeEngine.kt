package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.R
import com.example.model.AppThemeId
import com.example.model.CustomThemeConfig
import com.example.model.FlatColorConfig
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class PrismThemeSpec(
    val id: AppThemeId,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val background: Color,
    val bgGradientStart: Color,
    val bgGradientEnd: Color,
    val surface: Color,
    val card: Color,
    val headerBg: Color,
    val footerBg: Color,
    val menuBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val folderColor: Color,
    val sliderActive: Color,
    val sliderThumb: Color,
    val sliderTrack: Color,
    val borderColor: Color,
    val glowColor: Color,
    val glowEnabled: Boolean = false,
    val glassEnabled: Boolean = false,
    val animatedEnabled: Boolean = false,
    val liquidEnabled: Boolean = false,
    val lavaEnabled: Boolean = false,
    val ambientReactive: Boolean = false,
    val cornerRadius: Dp = 18.dp,
    val depthElevation: Dp = 6.dp,
    val gradientAngleDeg: Float = 135f,
    val backgroundDrawableRes: Int? = null,
    val customBgImagePath: String? = null,
    val customHeaderImagePath: String? = null,
    val customFooterImagePath: String? = null,
    val customButtonImagePath: String? = null,
    val customFolderImagePath: String? = null,
    val customMenuImagePath: String? = null,
    val ambientPulse: Float = 0f,
    val useFlatGradient: Boolean = true
) {
    fun backgroundBrush(): Brush {
        return if (!useFlatGradient && id == AppThemeId.FLAT_COLOR) {
            Brush.linearGradient(listOf(background, background))
        } else {
            val rad = gradientAngleDeg * (PI / 180.0)
            val dx = cos(rad).toFloat()
            val dy = sin(rad).toFloat()
            Brush.linearGradient(
                colors = listOf(bgGradientStart, background, bgGradientEnd),
                start = androidx.compose.ui.geometry.Offset(
                    if (dx >= 0) 0f else 1000f,
                    if (dy >= 0) 0f else 1600f
                ),
                end = androidx.compose.ui.geometry.Offset(
                    if (dx >= 0) 1000f else 0f,
                    if (dy >= 0) 1600f else 0f
                )
            )
        }
    }
}

val LocalPrismTheme = staticCompositionLocalOf {
    buildPrismThemeSpec(
        themeId = AppThemeId.FROSTY_GLASS,
        flat = FlatColorConfig(),
        custom = CustomThemeConfig(),
        ambientHue = 195f,
        ambientPulse = 0f
    )
}

fun buildPrismThemeSpec(
    themeId: AppThemeId,
    flat: FlatColorConfig,
    custom: CustomThemeConfig,
    ambientHue: Float,
    ambientPulse: Float
): PrismThemeSpec {
    return when (themeId) {
        AppThemeId.FLAT_COLOR -> PrismThemeSpec(
            id = themeId,
            primary = Color(flat.primaryHex),
            secondary = Color(flat.secondaryHex),
            accent = Color(flat.primaryHex),
            background = Color(flat.backgroundHex),
            bgGradientStart = Color(flat.gradientStartHex),
            bgGradientEnd = Color(flat.gradientEndHex),
            surface = Color(flat.surfaceHex),
            card = Color(flat.cardHex),
            headerBg = Color(flat.surfaceHex).copy(alpha = 0.94f),
            footerBg = Color(flat.surfaceHex).copy(alpha = 0.96f),
            menuBg = Color(flat.cardHex).copy(alpha = 0.98f),
            textPrimary = Color(flat.textHex),
            textSecondary = Color(flat.subTextHex),
            folderColor = Color(flat.folderHex),
            sliderActive = Color(flat.sliderActiveHex),
            sliderThumb = Color(flat.primaryHex),
            sliderTrack = Color(flat.sliderTrackHex),
            borderColor = Color(flat.primaryHex).copy(alpha = 0.35f),
            glowColor = Color(flat.primaryHex),
            cornerRadius = flat.cornerRadiusDp.dp,
            depthElevation = flat.shadeDepthDp.dp,
            gradientAngleDeg = flat.gradientAngleDeg,
            useFlatGradient = flat.useGradient
        )

        AppThemeId.NEON_GLOW -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFF00FFF0),
            secondary = Color(0xFFFF00E6),
            accent = Color(0xFF39FF14),
            background = Color(0xFF02030A),
            bgGradientStart = Color(0xFF04091A),
            bgGradientEnd = Color(0xFF190324),
            surface = Color(0xCC060B18),
            card = Color(0xA6080D1E),
            headerBg = Color(0xBD040814),
            footerBg = Color(0xCC040814),
            menuBg = Color(0xF5090E22),
            textPrimary = Color(0xFFE8FFFE),
            textSecondary = Color(0xFF7CFBF2),
            folderColor = Color(0xFFFF00E6),
            sliderActive = Color(0xFF00FFF0),
            sliderThumb = Color(0xFF39FF14),
            sliderTrack = Color(0xFF1C2942),
            borderColor = Color(0xFF00FFF0),
            glowColor = Color(0xFF00FFF0),
            glowEnabled = true,
            cornerRadius = 18.dp,
            depthElevation = 14.dp
        )

        AppThemeId.FROSTY_GLASS -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFF8BEFFF),
            secondary = Color(0xFFD6F4FF),
            accent = Color(0xFFFFFFFF),
            background = Color(0xFF09223B),
            bgGradientStart = Color(0xFF0C345E),
            bgGradientEnd = Color(0xFF16608F),
            surface = Color(0x36DFF6FF),
            card = Color(0x28CBEFFF),
            headerBg = Color(0x2ED9F3FF),
            footerBg = Color(0x33D9F3FF),
            menuBg = Color(0xD90E3354),
            textPrimary = Color(0xFFF6FDFF),
            textSecondary = Color(0xFFCDEEFF),
            folderColor = Color(0xFFA6EDFF),
            sliderActive = Color(0xFF8BEFFF),
            sliderThumb = Color(0xFFFFFFFF),
            sliderTrack = Color(0x4DFFFFFF),
            borderColor = Color(0xB8F0FCFF),
            glowColor = Color(0xFFA8F2FF),
            glassEnabled = true,
            cornerRadius = 24.dp,
            depthElevation = 12.dp,
            backgroundDrawableRes = R.drawable.img_theme_frost
        )

        AppThemeId.ANIMATED_UI -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFFB366FF),
            secondary = Color(0xFF00F0FF),
            accent = Color(0xFFFF3D9A),
            background = Color(0xFF08051A),
            bgGradientStart = Color(0xFF220A4B),
            bgGradientEnd = Color(0xFF062E4E),
            surface = Color(0x661C1248),
            card = Color(0x521E154A),
            headerBg = Color(0x59120B32),
            footerBg = Color(0x66120B32),
            menuBg = Color(0xEE18103D),
            textPrimary = Color(0xFFFAF5FF),
            textSecondary = Color(0xFFD2C4FF),
            folderColor = Color(0xFF00F0FF),
            sliderActive = Color(0xFFFF3D9A),
            sliderThumb = Color(0xFF00F0FF),
            sliderTrack = Color(0x4DFFFFFF),
            borderColor = Color(0xFFB366FF),
            glowColor = Color(0xFFB366FF),
            animatedEnabled = true,
            glowEnabled = true,
            glassEnabled = true,
            cornerRadius = 22.dp,
            depthElevation = 12.dp
        )

        AppThemeId.LIQUID_GLASS -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFF6CF7FF),
            secondary = Color(0xFF8FB0FF),
            accent = Color(0xFFE0FFFF),
            background = Color(0xFF061B2E),
            bgGradientStart = Color(0xFF09395C),
            bgGradientEnd = Color(0xFF10285C),
            surface = Color(0x22FFFFFF),
            card = Color(0x1CFFFFFF),
            headerBg = Color(0x1CFFFFFF),
            footerBg = Color(0x24FFFFFF),
            menuBg = Color(0xCC0A2842),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFCDEEFB),
            folderColor = Color(0xFF7BF6FF),
            sliderActive = Color(0xFF6CF7FF),
            sliderThumb = Color(0xFFFFFFFF),
            sliderTrack = Color(0x3DFFFFFF),
            borderColor = Color(0xB8E6FCFF),
            glowColor = Color(0xFF6CF7FF),
            glassEnabled = true,
            liquidEnabled = true,
            cornerRadius = 28.dp,
            depthElevation = 16.dp
        )

        AppThemeId.LAVA_HOT -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFFFF6D1A),
            secondary = Color(0xFFFFC800),
            accent = Color(0xFFFF2400),
            background = Color(0xFF140301),
            bgGradientStart = Color(0xFF3A0902),
            bgGradientEnd = Color(0xFF140201),
            surface = Color(0x782B0903),
            card = Color(0x66360C04),
            headerBg = Color(0x75210602),
            footerBg = Color(0x881C0402),
            menuBg = Color(0xF02E0904),
            textPrimary = Color(0xFFFFF5EC),
            textSecondary = Color(0xFFFFC29E),
            folderColor = Color(0xFFFFAA00),
            sliderActive = Color(0xFFFF6D1A),
            sliderThumb = Color(0xFFFFF04D),
            sliderTrack = Color(0xFF5A1D10),
            borderColor = Color(0xFFFF8800),
            glowColor = Color(0xFFFF4500),
            glowEnabled = true,
            lavaEnabled = true,
            cornerRadius = 20.dp,
            depthElevation = 14.dp,
            backgroundDrawableRes = R.drawable.img_theme_lava
        )

        AppThemeId.CUSTOM_STUDIO -> PrismThemeSpec(
            id = themeId,
            primary = Color(custom.buttonColorHex),
            secondary = Color(custom.sliderActiveHex),
            accent = Color(custom.folderTintHex),
            background = Color(custom.backgroundTintHex).copy(alpha = 1f),
            bgGradientStart = Color(custom.headerColorHex).copy(alpha = 1f),
            bgGradientEnd = Color(custom.footerColorHex).copy(alpha = 1f),
            surface = Color(custom.menuColorHex),
            card = Color(custom.buttonColorHex).copy(alpha = 0.24f),
            headerBg = Color(custom.headerColorHex),
            footerBg = Color(custom.footerColorHex),
            menuBg = Color(custom.menuColorHex),
            textPrimary = Color(custom.textHex),
            textSecondary = Color(custom.textHex).copy(alpha = 0.72f),
            folderColor = Color(custom.folderTintHex),
            sliderActive = Color(custom.sliderActiveHex),
            sliderThumb = Color(custom.sliderThumbHex),
            sliderTrack = Color(custom.sliderTrackHex),
            borderColor = Color(custom.buttonColorHex).copy(alpha = 0.55f),
            glowColor = Color(custom.sliderActiveHex),
            glassEnabled = true,
            cornerRadius = 20.dp,
            depthElevation = 8.dp,
            customBgImagePath = custom.backgroundImagePath,
            customHeaderImagePath = custom.headerImagePath,
            customFooterImagePath = custom.footerImagePath,
            customButtonImagePath = custom.buttonImagePath,
            customFolderImagePath = custom.folderImagePath,
            customMenuImagePath = custom.menuImagePath
        )

        AppThemeId.AMBIENT_SYNC -> {
            val h1 = (ambientHue % 360f + 360f) % 360f
            val h2 = (h1 + 58f) % 360f
            val h3 = (h1 + 140f) % 360f
            val primary = Color.hsv(h1, 0.85f, 1.0f)
            val secondary = Color.hsv(h2, 0.82f, 1.0f)
            val accent = Color.hsv(h3, 0.80f, 1.0f)
            val bgStart = Color.hsv(h1, 0.78f, 0.14f + ambientPulse * 0.08f)
            val bgEnd = Color.hsv(h2, 0.82f, 0.11f + ambientPulse * 0.07f)
            PrismThemeSpec(
                id = themeId,
                primary = primary,
                secondary = secondary,
                accent = accent,
                background = Color(0xFF06060C),
                bgGradientStart = bgStart,
                bgGradientEnd = bgEnd,
                surface = Color.hsv(h1, 0.45f, 0.16f).copy(alpha = 0.88f),
                card = Color.hsv(h1, 0.40f, 0.20f).copy(alpha = 0.82f),
                headerBg = bgStart.copy(alpha = 0.86f),
                footerBg = bgEnd.copy(alpha = 0.90f),
                menuBg = Color.hsv(h2, 0.50f, 0.16f).copy(alpha = 0.95f),
                textPrimary = Color(0xFFFDFDFF),
                textSecondary = primary.copy(alpha = 0.88f),
                folderColor = secondary,
                sliderActive = primary,
                sliderThumb = accent,
                sliderTrack = primary.copy(alpha = 0.24f),
                borderColor = primary.copy(alpha = 0.45f + ambientPulse * 0.45f),
                glowColor = primary,
                glowEnabled = true,
                animatedEnabled = true,
                ambientReactive = true,
                cornerRadius = 22.dp,
                depthElevation = (6f + ambientPulse * 8f).dp,
                ambientPulse = ambientPulse
            )
        }

        AppThemeId.SUNSET_TROPICAL -> PrismThemeSpec(
            id = themeId,
            primary = Color(0xFFFF6B9D),
            secondary = Color(0xFFFFB347),
            accent = Color(0xFF2CE3D6),
            background = Color(0xFF1A0C1E),
            bgGradientStart = Color(0xFF33142C),
            bgGradientEnd = Color(0xFF0E2938),
            surface = Color(0x45FF86B4),
            card = Color(0x33FFA875),
            headerBg = Color(0x52261028),
            footerBg = Color(0x6619102A),
            menuBg = Color(0xEB28142C),
            textPrimary = Color(0xFFFFF7FB),
            textSecondary = Color(0xFFFFD1E1),
            folderColor = Color(0xFFFFB347),
            sliderActive = Color(0xFFFF6B9D),
            sliderThumb = Color(0xFF2CE3D6),
            sliderTrack = Color(0x55FFFFFF),
            borderColor = Color(0x99FF94BD),
            glowColor = Color(0xFFFF6B9D),
            glassEnabled = true,
            glowEnabled = true,
            cornerRadius = 24.dp,
            depthElevation = 9.dp,
            backgroundDrawableRes = R.drawable.img_theme_sunset_tropical
        )

        AppThemeId.COMING_SOON -> buildPrismThemeSpec(
            themeId = AppThemeId.FROSTY_GLASS,
            flat = flat,
            custom = custom,
            ambientHue = ambientHue,
            ambientPulse = ambientPulse
        )
    }
}

@Composable
fun PrismXTheme(
    themeId: AppThemeId,
    flatConfig: FlatColorConfig,
    customConfig: CustomThemeConfig,
    ambientHue: Float,
    ambientPulse: Float,
    content: @Composable () -> Unit
) {
    val raw = buildPrismThemeSpec(themeId, flatConfig, customConfig, ambientHue, ambientPulse)
    val animDuration = if (raw.ambientReactive) 140 else 280

    val primary by animateColorAsState(raw.primary, tween(animDuration), label = "p")
    val secondary by animateColorAsState(raw.secondary, tween(animDuration), label = "s")
    val bg by animateColorAsState(raw.background, tween(animDuration), label = "bg")
    val surface by animateColorAsState(raw.surface, tween(animDuration), label = "sf")
    val textPrimary by animateColorAsState(raw.textPrimary, tween(animDuration), label = "tp")
    val textSecondary by animateColorAsState(raw.textSecondary, tween(animDuration), label = "ts")

    val animatedSpec = raw.copy(
        primary = primary,
        secondary = secondary,
        background = bg,
        surface = surface,
        textPrimary = textPrimary,
        textSecondary = textSecondary
    )

    val colorScheme: ColorScheme = darkColorScheme(
        primary = animatedSpec.primary,
        secondary = animatedSpec.secondary,
        tertiary = animatedSpec.accent,
        background = animatedSpec.background,
        surface = animatedSpec.surface,
        surfaceVariant = animatedSpec.card,
        onPrimary = Color(0xFF060A12),
        onSecondary = Color(0xFF060A12),
        onBackground = animatedSpec.textPrimary,
        onSurface = animatedSpec.textPrimary,
        onSurfaceVariant = animatedSpec.textSecondary,
        outline = animatedSpec.borderColor
    )

    val shapes = Shapes(
        small = RoundedCornerShape((raw.cornerRadius * 0.6f).coerceAtLeast(6.dp)),
        medium = RoundedCornerShape(raw.cornerRadius),
        large = RoundedCornerShape((raw.cornerRadius * 1.25f).coerceAtMost(32.dp))
    )

    CompositionLocalProvider(LocalPrismTheme provides animatedSpec) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PrismTypography,
            shapes = shapes,
            content = content
        )
    }
}
