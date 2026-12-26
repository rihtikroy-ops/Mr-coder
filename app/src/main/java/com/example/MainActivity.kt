package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.model.AppThemeId
import com.example.model.MediaKind
import com.example.player.SharedPlayerBridge
import com.example.ui.MainViewModel
import com.example.ui.components.PrismBackdrop
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThemesScreen
import com.example.ui.theme.LocalPrismTheme
import com.example.ui.theme.PrismXTheme
import java.io.File

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    LIBRARY("Library", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    THEMES("Themes", Icons.Rounded.Palette, Icons.Outlined.Palette),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val isInPipState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingMediaIntent(intent)

        setContent {
            val activeTheme by viewModel.activeTheme.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val flatConfig by viewModel.flatColorConfig.collectAsStateWithLifecycle()
            val customConfig by viewModel.customThemeConfig.collectAsStateWithLifecycle()
            val ambientHue by viewModel.ambientHue.collectAsStateWithLifecycle()
            val ambientPulse by viewModel.ambientPulse.collectAsStateWithLifecycle()
            val folders by viewModel.folders.collectAsStateWithLifecycle()
            val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
            val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
            val isPlayerOpen by viewModel.isPlayerScreenOpen.collectAsStateWithLifecycle()
            val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
            val isInPip by isInPipState

            val mediaPermGranted = remember {
                mutableStateOf(hasMediaPermission(this@MainActivity))
            }

            val permissionsLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                val granted = hasMediaPermission(this@MainActivity) || result.values.any { it }
                mediaPermGranted.value = hasMediaPermission(this@MainActivity)
                if (granted) {
                    viewModel.refreshLibrary()
                }
            }

            val micLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    val sid = playbackState.audioSessionId
                    if (sid > 0) SharedPlayerBridge.audioFx.tryEnableVisualizer(this@MainActivity.applicationContext, sid)
                }
            }

            val requestMediaPermissions: () -> Unit = {
                val perms = buildList {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.READ_MEDIA_VIDEO)
                        add(Manifest.permission.READ_MEDIA_AUDIO)
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }.toTypedArray()
                permissionsLauncher.launch(perms)
            }

            LaunchedEffect(Unit) {
                if (!hasMediaPermission(this@MainActivity)) {
                    requestMediaPermissions()
                } else {
                    viewModel.refreshLibrary()
                }
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(statusMessage) {
                statusMessage?.let {
                    snackbarHostState.showSnackbar(it)
                    viewModel.clearMessage()
                }
            }

            PrismXTheme(
                themeId = activeTheme,
                flatConfig = flatConfig,
                customConfig = customConfig,
                ambientHue = ambientHue,
                ambientPulse = ambientPulse
            ) {
                var currentTab by remember { mutableStateOf(AppTab.LIBRARY) }

                if (isPlayerOpen && playbackState.currentItem != null) {
                    PlayerScreen(
                        playbackState = playbackState,
                        settings = settings,
                        isInPipMode = isInPip,
                        ambientPulse = ambientPulse,
                        onBack = { viewModel.setPlayerScreenOpen(false) },
                        onEnterPip = { enterFloatingPip() },
                        onUpdateSettings = viewModel::updateSettings
                    )
                } else {
                    PrismBackdrop {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val isWide = maxWidth >= 600.dp

                            Scaffold(
                                containerColor = Color.Transparent,
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (!isWide) {
                                        ThemedBottomNavBar(
                                            currentTab = currentTab,
                                            onSelect = { currentTab = it }
                                        )
                                    }
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (isWide) {
                                        ThemedNavRail(
                                            currentTab = currentTab,
                                            onSelect = { currentTab = it }
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        AnimatedContent(
                                            targetState = currentTab,
                                            transitionSpec = {
                                                fadeIn(androidx.compose.animation.core.tween(110)) togetherWith
                                                    fadeOut(androidx.compose.animation.core.tween(90))
                                            },
                                            label = "tab_content"
                                        ) { tab ->
                                            when (tab) {
                                                AppTab.LIBRARY -> LibraryScreen(
                                                    folders = folders,
                                                    isScanning = isScanning,
                                                    settings = settings,
                                                    playbackState = playbackState,
                                                    hasMediaPermission = mediaPermGranted.value,
                                                    onRequestMediaPermission = requestMediaPermissions,
                                                    onFolderPicked = viewModel::onFolderPicked,
                                                    onSingleFilePicked = viewModel::onSingleFilePicked,
                                                    onRemoveFolder = viewModel::removeFolder,
                                                    onPlayMedia = viewModel::playMedia,
                                                    onAddAndPlayStream = viewModel::addAndPlayStream,
                                                    onOpenFullPlayer = { viewModel.setPlayerScreenOpen(true) },
                                                    onToggleHiddenFolders = {
                                                        viewModel.updateSettings {
                                                            it.copy(showHiddenFolders = !it.showHiddenFolders)
                                                        }
                                                    },
                                                    onNavigateThemes = { currentTab = AppTab.THEMES },
                                                    onTogglePlayPause = { SharedPlayerBridge.togglePlayPause() },
                                                    onSeek = { SharedPlayerBridge.seekTo(it) }
                                                )

                                                AppTab.THEMES -> ThemesScreen(
                                                    activeTheme = activeTheme,
                                                    flatConfig = flatConfig,
                                                    customConfig = customConfig,
                                                    onSelectTheme = viewModel::selectTheme,
                                                    onUpdateFlat = viewModel::updateFlatColor,
                                                    onUpdateCustom = viewModel::updateCustomTheme,
                                                    onPickSlotImage = viewModel::setCustomSlotImage,
                                                    onClearSlotImage = viewModel::clearCustomSlotImage,
                                                    onResetThemes = viewModel::resetCustomThemes
                                                )

                                                AppTab.SETTINGS -> SettingsScreen(
                                                    settings = settings,
                                                    onUpdateSettings = viewModel::updateSettings,
                                                    onOpenThemes = { currentTab = AppTab.THEMES },
                                                    onResetThemes = viewModel::resetCustomThemes,
                                                    onRequestVisualizerPermission = {
                                                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingMediaIntent(intent)
    }

    private fun handleIncomingMediaIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> viewModel.onSingleFilePicked(uri) }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val settings = viewModel.settings.value
        val state = viewModel.playbackState.value
        val isVideoPlaying = viewModel.isPlayerScreenOpen.value &&
            state.currentItem?.kind == MediaKind.VIDEO &&
            state.isPlaying
        if (settings.autoPipEnabled && isVideoPlaying) {
            enterFloatingPip()
        }
    }

    override fun onStop() {
        super.onStop()
        val bgEnabled = viewModel.settings.value.backgroundPlayEnabled
        if (!bgEnabled && !isInPictureInPictureMode && !isChangingConfigurations) {
            SharedPlayerBridge.pause()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState.value = isInPictureInPictureMode
    }

    private fun hasMediaPermission(context: android.content.Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_MEDIA_VIDEO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                androidx.core.content.ContextCompat.checkSelfPermission(
                    context, Manifest.permission.READ_MEDIA_AUDIO
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }

    private fun enterFloatingPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }
}

@Composable
private fun ThemedBottomNavBar(
    currentTab: AppTab,
    onSelect: (AppTab) -> Unit
) {
    val theme = LocalPrismTheme.current
    val isFloating = theme.liquidEnabled || theme.glassEnabled

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = if (isFloating) 16.dp else 0.dp,
                vertical = if (isFloating) 10.dp else 0.dp
            )
    ) {
        com.example.ui.components.PrismSurfaceCard(
            isFooter = true,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = tab == currentTab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { onSelect(tab) }
                            .testTag("nav_${tab.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(
                                                theme.primary.copy(alpha = if (theme.liquidEnabled) 0.42f else 0.28f),
                                                theme.secondary.copy(alpha = 0.26f)
                                            )
                                        )
                                    } else {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(Color.Transparent, Color.Transparent)
                                        )
                                    }
                                )
                                .then(
                                    if (selected && (theme.glassEnabled || theme.glowEnabled)) {
                                        Modifier.border(
                                            1.dp,
                                            Color.White.copy(alpha = if (theme.liquidEnabled) 0.72f else 0.45f),
                                            RoundedCornerShape(16.dp)
                                        )
                                    } else Modifier
                                )
                                .padding(horizontal = 18.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = if (selected) (if (theme.liquidEnabled) Color.White else theme.primary) else theme.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) (if (theme.liquidEnabled) Color.White else theme.primary) else theme.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemedNavRail(
    currentTab: AppTab,
    onSelect: (AppTab) -> Unit
) {
    val theme = LocalPrismTheme.current
    NavigationRail(
        containerColor = theme.footerBg,
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        AppTab.entries.forEach { tab ->
            val selected = tab == currentTab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(tab) },
                icon = {
                    Icon(
                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = theme.primary,
                    selectedTextColor = theme.primary,
                    unselectedIconColor = theme.textSecondary,
                    unselectedTextColor = theme.textSecondary,
                    indicatorColor = theme.primary.copy(alpha = 0.22f)
                )
            )
        }
    }
}
