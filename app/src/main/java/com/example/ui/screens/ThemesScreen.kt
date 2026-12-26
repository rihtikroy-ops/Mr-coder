package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LockClock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.AppThemeId
import com.example.model.CustomSlot
import com.example.model.CustomThemeConfig
import com.example.model.FlatColorConfig
import com.example.ui.components.PrismActionButton
import com.example.ui.components.PrismSurfaceCard
import com.example.ui.components.PrismText
import com.example.ui.theme.LocalPrismTheme

@Composable
fun ThemesScreen(
    activeTheme: AppThemeId,
    flatConfig: FlatColorConfig,
    customConfig: CustomThemeConfig,
    onSelectTheme: (AppThemeId) -> Unit,
    onUpdateFlat: (FlatColorConfig) -> Unit,
    onUpdateCustom: (CustomThemeConfig) -> Unit,
    onPickSlotImage: (CustomSlot, android.net.Uri) -> Unit,
    onClearSlotImage: (CustomSlot) -> Unit,
    onResetThemes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalPrismTheme.current
    var showFlatEditor by remember { mutableStateOf(false) }
    var showCustomEditor by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                PrismText(
                    text = "10 Live Themes Studio",
                    style = MaterialTheme.typography.headlineMedium,
                    isHeroTitle = true
                )
                Text(
                    text = "Instant full-app restyling — every button, folder, menu, slider & text",
                    style = MaterialTheme.typography.bodyMedium,
                    color = theme.textSecondary
                )
            }
        }

        // Quick launch studio buttons for Theme 1 and Theme 7
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PrismActionButton(
                    label = "Flat Editor",
                    icon = Icons.Rounded.Palette,
                    onClick = {
                        onSelectTheme(AppThemeId.FLAT_COLOR)
                        showFlatEditor = !showFlatEditor
                        showCustomEditor = false
                    },
                    filled = activeTheme == AppThemeId.FLAT_COLOR,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_flat_editor_btn")
                )
                PrismActionButton(
                    label = "Custom Studio",
                    icon = Icons.Rounded.Brush,
                    onClick = {
                        onSelectTheme(AppThemeId.CUSTOM_STUDIO)
                        showCustomEditor = !showCustomEditor
                        showFlatEditor = false
                    },
                    filled = activeTheme == AppThemeId.CUSTOM_STUDIO,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("open_custom_editor_btn")
                )
            }
        }

        // Inline Deep Editors
        item {
            AnimatedVisibility(visible = showFlatEditor) {
                FlatColorEditorCard(
                    config = flatConfig,
                    onChange = onUpdateFlat,
                    onClose = { showFlatEditor = false }
                )
            }
        }

        item {
            AnimatedVisibility(visible = showCustomEditor) {
                CustomStudioEditorCard(
                    config = customConfig,
                    onChange = onUpdateCustom,
                    onPickSlotImage = onPickSlotImage,
                    onClearSlotImage = onClearSlotImage,
                    onResetAll = onResetThemes,
                    onClose = { showCustomEditor = false }
                )
            }
        }

        // Theme cards 1–10
        items(AppThemeId.entries, key = { it.name }) { item ->
            ThemeShowcaseCard(
                themeId = item,
                isActive = activeTheme == item,
                onClick = {
                    if (item.isComingSoon) {
                        onSelectTheme(item)
                    } else {
                        onSelectTheme(item)
                        if (item == AppThemeId.FLAT_COLOR) {
                            showFlatEditor = true
                            showCustomEditor = false
                        } else if (item == AppThemeId.CUSTOM_STUDIO) {
                            showCustomEditor = true
                            showFlatEditor = false
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun ThemeShowcaseCard(
    themeId: AppThemeId,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val activeSpec = LocalPrismTheme.current

    val previewBrush = remember(themeId) {
        when (themeId) {
            AppThemeId.FLAT_COLOR -> Brush.linearGradient(listOf(Color(0xFF00D4FF), Color(0xFF7B61FF)))
            AppThemeId.NEON_GLOW -> Brush.linearGradient(listOf(Color(0xFF00FFF0), Color(0xFFFF00E6), Color(0xFF39FF14)))
            AppThemeId.FROSTY_GLASS -> Brush.linearGradient(listOf(Color(0xFF7BE8FF), Color(0xFFE6FAFF), Color(0xFF184E77)))
            AppThemeId.ANIMATED_UI -> Brush.linearGradient(listOf(Color(0xFFB366FF), Color(0xFFFF3D9A), Color(0xFF00F0FF)))
            AppThemeId.LIQUID_GLASS -> Brush.linearGradient(listOf(Color(0xFF09395C), Color(0xFF6CF7FF), Color(0xFF8FB0FF)))
            AppThemeId.LAVA_HOT -> Brush.linearGradient(listOf(Color(0xFF2B0802), Color(0xFFFF5E1A), Color(0xFFFFD54F)))
            AppThemeId.CUSTOM_STUDIO -> Brush.linearGradient(listOf(Color(0xFFFF6EC4), Color(0xFF7873F5), Color(0xFF42E695)))
            AppThemeId.AMBIENT_SYNC -> Brush.linearGradient(listOf(Color(0xFF00F5D4), Color(0xFF9B5DE5), Color(0xFFF15BB5)))
            AppThemeId.SUNSET_TROPICAL -> Brush.linearGradient(listOf(Color(0xFFFF6B9D), Color(0xFFFFB347), Color(0xFF2CE3D6)))
            AppThemeId.COMING_SOON -> Brush.linearGradient(listOf(Color(0xFF242B3D), Color(0xFF3E4A68), Color(0xFF191F2E)))
        }
    }

    val previewImageRes = when (themeId) {
        AppThemeId.FROSTY_GLASS -> R.drawable.img_theme_frost
        AppThemeId.LAVA_HOT -> R.drawable.img_theme_lava
        AppThemeId.SUNSET_TROPICAL -> R.drawable.img_theme_sunset_tropical
        else -> null
    }

    PrismSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theme_card_${themeId.number}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Theme live preview swatch
            Box(
                modifier = Modifier
                    .size(width = 78.dp, height = 60.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(previewBrush)
                    .border(
                        width = if (isActive) 2.dp else 1.dp,
                        color = if (isActive) activeSpec.accent else Color.White.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (previewImageRes != null) {
                    AsyncImage(
                        model = previewImageRes,
                        contentDescription = themeId.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.fillMaxSize().background(Color(0x44000000)))
                }
                if (themeId.isComingSoon) {
                    Icon(Icons.Rounded.LockClock, contentDescription = "Coming soon", tint = Color.White)
                } else {
                    Text(
                        text = "#${themeId.number}",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrismText(text = themeId.title, style = MaterialTheme.typography.titleMedium)
                    if (themeId.isComingSoon) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = CircleShape,
                            color = activeSpec.secondary.copy(alpha = 0.22f)
                        ) {
                            Text(
                                "SOON",
                                style = MaterialTheme.typography.labelSmall,
                                color = activeSpec.secondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (themeId == AppThemeId.FLAT_COLOR || themeId == AppThemeId.CUSTOM_STUDIO) {
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Editable",
                            tint = activeSpec.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = themeId.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = activeSpec.textSecondary,
                    maxLines = 2
                )
            }

            if (isActive) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "Active theme",
                    tint = activeSpec.primary,
                    modifier = Modifier.size(26.dp)
                )
            } else if (!themeId.isComingSoon) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = "Apply theme",
                    tint = activeSpec.textSecondary.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
