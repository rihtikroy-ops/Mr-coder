package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.PrismXApp
import com.example.model.AppThemeId
import com.example.model.CustomSlot
import com.example.model.CustomThemeConfig
import com.example.model.FlatColorConfig
import com.example.model.MediaFolder
import com.example.model.MediaItemModel
import com.example.model.PlaybackUiState
import com.example.model.PlayerSettings
import com.example.player.SharedPlayerBridge
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.sin

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PrismXApp
    private val prefs = app.preferencesRepository
    private val scanner = app.mediaScannerRepository

    val activeTheme: StateFlow<AppThemeId> = prefs.activeThemeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppThemeId.FROSTY_GLASS)

    val settings: StateFlow<PlayerSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlayerSettings())

    val flatColorConfig: StateFlow<FlatColorConfig> = prefs.flatColorFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, FlatColorConfig())

    val customThemeConfig: StateFlow<CustomThemeConfig> = prefs.customThemeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, CustomThemeConfig())

    val savedFolders: StateFlow<Set<String>> = prefs.savedFoldersFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val savedStreams: StateFlow<Set<String>> = prefs.savedStreamsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val playbackState: StateFlow<PlaybackUiState> = SharedPlayerBridge.state

    private val _folders = MutableStateFlow<List<MediaFolder>>(emptyList())
    val folders: StateFlow<List<MediaFolder>> = _folders.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _ambientHue = MutableStateFlow(195f)
    val ambientHue: StateFlow<Float> = _ambientHue.asStateFlow()

    private val _ambientPulse = MutableStateFlow(0f)
    val ambientPulse: StateFlow<Float> = _ambientPulse.asStateFlow()

    private val _isPlayerScreenOpen = MutableStateFlow(false)
    val isPlayerScreenOpen: StateFlow<Boolean> = _isPlayerScreenOpen.asStateFlow()

    init {
        // Re-scan library whenever saved folders, streams, or hidden folder toggle changes
        viewModelScope.launch {
            combine(savedFolders, savedStreams, settings) { f, s, cfg ->
                Triple(f, s, cfg.showHiddenFolders)
            }.collect { (treeUris, streams, showHidden) ->
                SharedPlayerBridge.applySettings(settings.value)
                refreshLibrary(treeUris, streams, showHidden)
            }
        }

        // Lightweight playback progress poll (SharedPlayerBridge only emits when values change!)
        viewModelScope.launch {
            var tick = 0
            while (true) {
                SharedPlayerBridge.syncProgress()
                tick++
                if (tick % 4 == 0) {
                    SharedPlayerBridge.tickSleepTimer()
                }
                delay(250L)
            }
        }

        // Ambient Theme beat/color engine — ONLY updates while AMBIENT_SYNC is active & playing!
        viewModelScope.launch {
            var phase = 0f
            while (true) {
                val pState = playbackState.value
                val theme = activeTheme.value
                if (theme == AppThemeId.AMBIENT_SYNC && pState.isPlaying) {
                    val realEnergy = SharedPlayerBridge.audioFx.energyLevel.value
                    phase += 0.35f
                    val synthetic = (sin(phase * 2.1f) * 0.35f + sin(phase * 4.3f) * 0.25f + 0.55f).coerceIn(0f, 1f)
                    val energy = if (realEnergy > 0.04f) (realEnergy * 0.8f + synthetic * 0.2f) else synthetic
                    _ambientPulse.value = energy
                    _ambientHue.value = (_ambientHue.value + 3.0f + energy * 4.5f) % 360f
                    delay(120L)
                } else {
                    if (_ambientPulse.value != 0f) _ambientPulse.value = 0f
                    delay(400L)
                }
            }
        }
    }

    fun refreshLibrary(
        treeUris: Set<String> = savedFolders.value,
        streams: Set<String> = savedStreams.value,
        showHidden: Boolean = settings.value.showHiddenFolders
    ) {
        viewModelScope.launch {
            _isScanning.value = true
            _folders.value = scanner.scanAllFolders(treeUris, streams, showHidden)
            _isScanning.value = false
        }
    }

    fun onFolderPicked(uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            app.contentResolver.takePersistableUriPermission(uri, flags)
        }
        viewModelScope.launch {
            prefs.addSavedFolder(uri.toString())
            postMessage("Folder added and scanned (hidden dot-folders respected)")
        }
    }

    fun removeFolder(uriString: String) {
        viewModelScope.launch {
            prefs.removeSavedFolder(uriString)
            postMessage("Folder removed from library")
        }
    }

    fun onSingleFilePicked(uri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val item = scanner.resolveSingleDocument(uri) ?: return
        playMedia(listOf(item), 0)
    }

    fun addAndPlayStream(title: String, url: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://"))) {
            postMessage("Please enter a valid http(s) stream URL")
            return
        }
        val finalTitle = title.trim().ifBlank { cleanUrl.substringAfterLast('/').ifBlank { "Live Stream" } }
        viewModelScope.launch {
            prefs.addSavedStream(finalTitle, cleanUrl)
        }
        val item = MediaItemModel(
            id = "stream_${cleanUrl.hashCode()}",
            title = finalTitle,
            uriString = cleanUrl,
            folderName = "My Streams",
            folderPath = "streams://saved",
            isHidden = false,
            kind = if (cleanUrl.lowercase().endsWith(".mp3") || cleanUrl.lowercase().endsWith(".m4a") || cleanUrl.lowercase().endsWith(".flac")) {
                com.example.model.MediaKind.AUDIO
            } else {
                com.example.model.MediaKind.VIDEO
            },
            resolutionLabel = "Stream",
            isStream = true
        )
        playMedia(listOf(item), 0)
    }

    fun playMedia(items: List<MediaItemModel>, startIndex: Int) {
        if (items.isEmpty()) return
        SharedPlayerBridge.playList(
            context = app,
            items = items,
            startIndex = startIndex,
            startPosMs = 0L,
            settings = settings.value
        )
        _isPlayerScreenOpen.value = true
    }

    fun setPlayerScreenOpen(open: Boolean) {
        _isPlayerScreenOpen.value = open
    }

    fun selectTheme(themeId: AppThemeId) {
        if (themeId.isComingSoon) {
            postMessage("Theme 10 is Coming Soon!")
            return
        }
        viewModelScope.launch {
            prefs.setActiveTheme(themeId)
            postMessage("${themeId.title} applied across the entire app")
        }
    }

    fun updateFlatColor(config: FlatColorConfig) {
        viewModelScope.launch { prefs.saveFlatColor(config) }
    }

    fun updateCustomTheme(config: CustomThemeConfig) {
        viewModelScope.launch { prefs.saveCustomTheme(config) }
    }

    fun setCustomSlotImage(slot: CustomSlot, uri: Uri) {
        viewModelScope.launch {
            val savedPath = prefs.copyCustomImageToInternal(slot, uri)
            if (savedPath != null) {
                val cur = customThemeConfig.value
                val next = when (slot) {
                    CustomSlot.BACKGROUND -> cur.copy(backgroundImagePath = savedPath)
                    CustomSlot.HEADER -> cur.copy(headerImagePath = savedPath)
                    CustomSlot.FOOTER -> cur.copy(footerImagePath = savedPath)
                    CustomSlot.BUTTON -> cur.copy(buttonImagePath = savedPath)
                    CustomSlot.FOLDER -> cur.copy(folderImagePath = savedPath)
                    CustomSlot.MENU -> cur.copy(menuImagePath = savedPath)
                }
                prefs.saveCustomTheme(next)
                postMessage("${slot.label} image updated")
            } else {
                postMessage("Could not load selected image")
            }
        }
    }

    fun clearCustomSlotImage(slot: CustomSlot) {
        viewModelScope.launch {
            val cur = customThemeConfig.value
            val next = when (slot) {
                CustomSlot.BACKGROUND -> cur.copy(backgroundImagePath = null)
                CustomSlot.HEADER -> cur.copy(headerImagePath = null)
                CustomSlot.FOOTER -> cur.copy(footerImagePath = null)
                CustomSlot.BUTTON -> cur.copy(buttonImagePath = null)
                CustomSlot.FOLDER -> cur.copy(folderImagePath = null)
                CustomSlot.MENU -> cur.copy(menuImagePath = null)
            }
            prefs.saveCustomTheme(next)
        }
    }

    fun updateSettings(transform: (PlayerSettings) -> PlayerSettings) {
        viewModelScope.launch {
            prefs.updateSettings(transform)
            SharedPlayerBridge.applySettings(settings.value)
        }
    }

    fun resetCustomThemes() {
        viewModelScope.launch {
            prefs.resetAllCustomizations()
            postMessage("Theme customizations reset to default")
        }
    }

    fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun clearMessage() {
        _statusMessage.value = null
    }
}
