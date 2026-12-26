package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeId
import com.example.model.CustomSlot
import com.example.model.CustomThemeConfig
import com.example.model.EqPreset
import com.example.model.FlatColorConfig
import com.example.model.PlayerSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val Context.prismDataStore by preferencesDataStore(name = "prismx_preferences")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_THEME = stringPreferencesKey("active_theme")

        // Player settings (Hidden folders ON by default per user spec!)
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden_folders")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play_enabled")
        val AUTO_PIP = booleanPreferencesKey("auto_pip_enabled")
        val AMBIENT_VIS = booleanPreferencesKey("ambient_visualizer_enabled")
        val SEEK_WATERMARK = booleanPreferencesKey("seek_watermark_enabled")
        val SWIPE_GESTURES = booleanPreferencesKey("swipe_gestures_enabled")
        val DOUBLE_TAP_SEC = intPreferencesKey("double_tap_seek_sec")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val RESUME_PLAY = booleanPreferencesKey("resume_playback")
        val HDR_BOOST = booleanPreferencesKey("hdr_boost_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val LOUDNESS_BOOST = intPreferencesKey("loudness_boost_mb")

        // Flat color studio
        val FLAT_PRIMARY = longPreferencesKey("flat_primary")
        val FLAT_SECONDARY = longPreferencesKey("flat_secondary")
        val FLAT_BG = longPreferencesKey("flat_bg")
        val FLAT_SURFACE = longPreferencesKey("flat_surface")
        val FLAT_CARD = longPreferencesKey("flat_card")
        val FLAT_TEXT = longPreferencesKey("flat_text")
        val FLAT_SUBTEXT = longPreferencesKey("flat_subtext")
        val FLAT_FOLDER = longPreferencesKey("flat_folder")
        val FLAT_SLIDER_ACTIVE = longPreferencesKey("flat_slider_active")
        val FLAT_SLIDER_TRACK = longPreferencesKey("flat_slider_track")
        val FLAT_GRAD_START = longPreferencesKey("flat_grad_start")
        val FLAT_GRAD_END = longPreferencesKey("flat_grad_end")
        val FLAT_USE_GRAD = booleanPreferencesKey("flat_use_grad")
        val FLAT_GRAD_ANGLE = floatPreferencesKey("flat_grad_angle")
        val FLAT_DEPTH = floatPreferencesKey("flat_depth")
        val FLAT_RADIUS = floatPreferencesKey("flat_radius")

        // Custom studio
        val CUST_BG_IMG = stringPreferencesKey("cust_bg_img")
        val CUST_BG_TINT = longPreferencesKey("cust_bg_tint")
        val CUST_HEADER_IMG = stringPreferencesKey("cust_header_img")
        val CUST_HEADER_COLOR = longPreferencesKey("cust_header_color")
        val CUST_FOOTER_IMG = stringPreferencesKey("cust_footer_img")
        val CUST_FOOTER_COLOR = longPreferencesKey("cust_footer_color")
        val CUST_BTN_IMG = stringPreferencesKey("cust_btn_img")
        val CUST_BTN_COLOR = longPreferencesKey("cust_btn_color")
        val CUST_FOLDER_IMG = stringPreferencesKey("cust_folder_img")
        val CUST_FOLDER_TINT = longPreferencesKey("cust_folder_tint")
        val CUST_MENU_IMG = stringPreferencesKey("cust_menu_img")
        val CUST_MENU_COLOR = longPreferencesKey("cust_menu_color")
        val CUST_SLIDER_ACTIVE = longPreferencesKey("cust_slider_active")
        val CUST_SLIDER_THUMB = longPreferencesKey("cust_slider_thumb")
        val CUST_SLIDER_TRACK = longPreferencesKey("cust_slider_track")
        val CUST_TEXT = longPreferencesKey("cust_text")

        // Saved folder trees & stream bookmarks
        val SAVED_FOLDERS = stringSetPreferencesKey("saved_folder_uris")
        val SAVED_STREAMS = stringSetPreferencesKey("saved_stream_entries")
        val RESUME_PREFIX = "resume_"
    }

    val activeThemeFlow: Flow<AppThemeId> = context.prismDataStore.data.map { prefs ->
        val raw = prefs[Keys.ACTIVE_THEME]
        AppThemeId.entries.firstOrNull { it.name == raw && !it.isComingSoon } ?: AppThemeId.FROSTY_GLASS
    }

    val settingsFlow: Flow<PlayerSettings> = context.prismDataStore.data.map { prefs ->
        PlayerSettings(
            showHiddenFolders = prefs[Keys.SHOW_HIDDEN] ?: true,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY] ?: true,
            autoPipEnabled = prefs[Keys.AUTO_PIP] ?: true,
            ambientVisualizerEnabled = prefs[Keys.AMBIENT_VIS] ?: true,
            seekWatermarkEnabled = prefs[Keys.SEEK_WATERMARK] ?: true,
            swipeGesturesEnabled = prefs[Keys.SWIPE_GESTURES] ?: true,
            doubleTapSeekSeconds = prefs[Keys.DOUBLE_TAP_SEC] ?: 10,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            resumePlayback = prefs[Keys.RESUME_PLAY] ?: true,
            hdrBoostEnabled = prefs[Keys.HDR_BOOST] ?: true,
            eqPreset = EqPreset.entries.firstOrNull { it.name == prefs[Keys.EQ_PRESET] } ?: EqPreset.HDR_CINEMA,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 350,
            loudnessBoostMb = prefs[Keys.LOUDNESS_BOOST] ?: 0
        )
    }

    val flatColorFlow: Flow<FlatColorConfig> = context.prismDataStore.data.map { p ->
        val d = FlatColorConfig()
        FlatColorConfig(
            primaryHex = p[Keys.FLAT_PRIMARY] ?: d.primaryHex,
            secondaryHex = p[Keys.FLAT_SECONDARY] ?: d.secondaryHex,
            backgroundHex = p[Keys.FLAT_BG] ?: d.backgroundHex,
            surfaceHex = p[Keys.FLAT_SURFACE] ?: d.surfaceHex,
            cardHex = p[Keys.FLAT_CARD] ?: d.cardHex,
            textHex = p[Keys.FLAT_TEXT] ?: d.textHex,
            subTextHex = p[Keys.FLAT_SUBTEXT] ?: d.subTextHex,
            folderHex = p[Keys.FLAT_FOLDER] ?: d.folderHex,
            sliderActiveHex = p[Keys.FLAT_SLIDER_ACTIVE] ?: d.sliderActiveHex,
            sliderTrackHex = p[Keys.FLAT_SLIDER_TRACK] ?: d.sliderTrackHex,
            gradientStartHex = p[Keys.FLAT_GRAD_START] ?: d.gradientStartHex,
            gradientEndHex = p[Keys.FLAT_GRAD_END] ?: d.gradientEndHex,
            useGradient = p[Keys.FLAT_USE_GRAD] ?: d.useGradient,
            gradientAngleDeg = p[Keys.FLAT_GRAD_ANGLE] ?: d.gradientAngleDeg,
            shadeDepthDp = p[Keys.FLAT_DEPTH] ?: d.shadeDepthDp,
            cornerRadiusDp = p[Keys.FLAT_RADIUS] ?: d.cornerRadiusDp
        )
    }

    val customThemeFlow: Flow<CustomThemeConfig> = context.prismDataStore.data.map { p ->
        val d = CustomThemeConfig()
        CustomThemeConfig(
            backgroundImagePath = p[Keys.CUST_BG_IMG],
            backgroundTintHex = p[Keys.CUST_BG_TINT] ?: d.backgroundTintHex,
            headerImagePath = p[Keys.CUST_HEADER_IMG],
            headerColorHex = p[Keys.CUST_HEADER_COLOR] ?: d.headerColorHex,
            footerImagePath = p[Keys.CUST_FOOTER_IMG],
            footerColorHex = p[Keys.CUST_FOOTER_COLOR] ?: d.footerColorHex,
            buttonImagePath = p[Keys.CUST_BTN_IMG],
            buttonColorHex = p[Keys.CUST_BTN_COLOR] ?: d.buttonColorHex,
            folderImagePath = p[Keys.CUST_FOLDER_IMG],
            folderTintHex = p[Keys.CUST_FOLDER_TINT] ?: d.folderTintHex,
            menuImagePath = p[Keys.CUST_MENU_IMG],
            menuColorHex = p[Keys.CUST_MENU_COLOR] ?: d.menuColorHex,
            sliderActiveHex = p[Keys.CUST_SLIDER_ACTIVE] ?: d.sliderActiveHex,
            sliderThumbHex = p[Keys.CUST_SLIDER_THUMB] ?: d.sliderThumbHex,
            sliderTrackHex = p[Keys.CUST_SLIDER_TRACK] ?: d.sliderTrackHex,
            textHex = p[Keys.CUST_TEXT] ?: d.textHex
        )
    }

    val savedFoldersFlow: Flow<Set<String>> = context.prismDataStore.data.map {
        it[Keys.SAVED_FOLDERS] ?: emptySet()
    }

    val savedStreamsFlow: Flow<Set<String>> = context.prismDataStore.data.map {
        it[Keys.SAVED_STREAMS] ?: emptySet()
    }

    suspend fun setActiveTheme(themeId: AppThemeId) {
        if (themeId.isComingSoon) return
        context.prismDataStore.edit { it[Keys.ACTIVE_THEME] = themeId.name }
    }

    suspend fun updateSettings(transform: (PlayerSettings) -> PlayerSettings) {
        context.prismDataStore.edit { p ->
            val current = PlayerSettings(
                showHiddenFolders = p[Keys.SHOW_HIDDEN] ?: true,
                backgroundPlayEnabled = p[Keys.BACKGROUND_PLAY] ?: true,
                autoPipEnabled = p[Keys.AUTO_PIP] ?: true,
                ambientVisualizerEnabled = p[Keys.AMBIENT_VIS] ?: true,
                seekWatermarkEnabled = p[Keys.SEEK_WATERMARK] ?: true,
                swipeGesturesEnabled = p[Keys.SWIPE_GESTURES] ?: true,
                doubleTapSeekSeconds = p[Keys.DOUBLE_TAP_SEC] ?: 10,
                defaultSpeed = p[Keys.DEFAULT_SPEED] ?: 1.0f,
                resumePlayback = p[Keys.RESUME_PLAY] ?: true,
                hdrBoostEnabled = p[Keys.HDR_BOOST] ?: true,
                eqPreset = EqPreset.entries.firstOrNull { it.name == p[Keys.EQ_PRESET] } ?: EqPreset.HDR_CINEMA,
                bassBoostStrength = p[Keys.BASS_BOOST] ?: 350,
                loudnessBoostMb = p[Keys.LOUDNESS_BOOST] ?: 0
            )
            val next = transform(current)
            p[Keys.SHOW_HIDDEN] = next.showHiddenFolders
            p[Keys.BACKGROUND_PLAY] = next.backgroundPlayEnabled
            p[Keys.AUTO_PIP] = next.autoPipEnabled
            p[Keys.AMBIENT_VIS] = next.ambientVisualizerEnabled
            p[Keys.SEEK_WATERMARK] = next.seekWatermarkEnabled
            p[Keys.SWIPE_GESTURES] = next.swipeGesturesEnabled
            p[Keys.DOUBLE_TAP_SEC] = next.doubleTapSeekSeconds
            p[Keys.DEFAULT_SPEED] = next.defaultSpeed
            p[Keys.RESUME_PLAY] = next.resumePlayback
            p[Keys.HDR_BOOST] = next.hdrBoostEnabled
            p[Keys.EQ_PRESET] = next.eqPreset.name
            p[Keys.BASS_BOOST] = next.bassBoostStrength
            p[Keys.LOUDNESS_BOOST] = next.loudnessBoostMb
        }
    }

    suspend fun saveFlatColor(config: FlatColorConfig) {
        context.prismDataStore.edit { p ->
            p[Keys.FLAT_PRIMARY] = config.primaryHex
            p[Keys.FLAT_SECONDARY] = config.secondaryHex
            p[Keys.FLAT_BG] = config.backgroundHex
            p[Keys.FLAT_SURFACE] = config.surfaceHex
            p[Keys.FLAT_CARD] = config.cardHex
            p[Keys.FLAT_TEXT] = config.textHex
            p[Keys.FLAT_SUBTEXT] = config.subTextHex
            p[Keys.FLAT_FOLDER] = config.folderHex
            p[Keys.FLAT_SLIDER_ACTIVE] = config.sliderActiveHex
            p[Keys.FLAT_SLIDER_TRACK] = config.sliderTrackHex
            p[Keys.FLAT_GRAD_START] = config.gradientStartHex
            p[Keys.FLAT_GRAD_END] = config.gradientEndHex
            p[Keys.FLAT_USE_GRAD] = config.useGradient
            p[Keys.FLAT_GRAD_ANGLE] = config.gradientAngleDeg
            p[Keys.FLAT_DEPTH] = config.shadeDepthDp
            p[Keys.FLAT_RADIUS] = config.cornerRadiusDp
        }
    }

    suspend fun saveCustomTheme(config: CustomThemeConfig) {
        context.prismDataStore.edit { p ->
            setOrRemove(p, Keys.CUST_BG_IMG, config.backgroundImagePath)
            p[Keys.CUST_BG_TINT] = config.backgroundTintHex
            setOrRemove(p, Keys.CUST_HEADER_IMG, config.headerImagePath)
            p[Keys.CUST_HEADER_COLOR] = config.headerColorHex
            setOrRemove(p, Keys.CUST_FOOTER_IMG, config.footerImagePath)
            p[Keys.CUST_FOOTER_COLOR] = config.footerColorHex
            setOrRemove(p, Keys.CUST_BTN_IMG, config.buttonImagePath)
            p[Keys.CUST_BTN_COLOR] = config.buttonColorHex
            setOrRemove(p, Keys.CUST_FOLDER_IMG, config.folderImagePath)
            p[Keys.CUST_FOLDER_TINT] = config.folderTintHex
            setOrRemove(p, Keys.CUST_MENU_IMG, config.menuImagePath)
            p[Keys.CUST_MENU_COLOR] = config.menuColorHex
            p[Keys.CUST_SLIDER_ACTIVE] = config.sliderActiveHex
            p[Keys.CUST_SLIDER_THUMB] = config.sliderThumbHex
            p[Keys.CUST_SLIDER_TRACK] = config.sliderTrackHex
            p[Keys.CUST_TEXT] = config.textHex
        }
    }

    private fun setOrRemove(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        key: androidx.datastore.preferences.core.Preferences.Key<String>,
        value: String?
    ) {
        if (value.isNullOrBlank()) prefs.remove(key) else prefs[key] = value
    }

    suspend fun copyCustomImageToInternal(slot: CustomSlot, uri: Uri): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "custom_themes").apply { mkdirs() }
                val dest = File(dir, "slot_${slot.name.lowercase()}_${System.currentTimeMillis()}.jpg")
                // Remove old files for this slot to keep storage clean
                dir.listFiles()?.filter { it.name.startsWith("slot_${slot.name.lowercase()}_") }
                    ?.forEach { it.delete() }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output ->
                        input.copyTo(output)
                    }
                } ?: return@withContext null
                dest.absolutePath
            }.getOrNull()
        }

    suspend fun addSavedFolder(uriString: String) {
        context.prismDataStore.edit { p ->
            p[Keys.SAVED_FOLDERS] = (p[Keys.SAVED_FOLDERS] ?: emptySet()) + uriString
        }
    }

    suspend fun removeSavedFolder(uriString: String) {
        context.prismDataStore.edit { p ->
            p[Keys.SAVED_FOLDERS] = (p[Keys.SAVED_FOLDERS] ?: emptySet()) - uriString
        }
    }

    suspend fun addSavedStream(title: String, url: String) {
        val entry = "${title.trim().replace("|", " ")}|${url.trim()}"
        context.prismDataStore.edit { p ->
            p[Keys.SAVED_STREAMS] = (p[Keys.SAVED_STREAMS] ?: emptySet()) + entry
        }
    }

    suspend fun saveResumePosition(mediaId: String, positionMs: Long) {
        val key = longPreferencesKey("${Keys.RESUME_PREFIX}${mediaId.hashCode()}")
        context.prismDataStore.edit { it[key] = positionMs }
    }

    suspend fun getResumePosition(mediaId: String): Long {
        val key = longPreferencesKey("${Keys.RESUME_PREFIX}${mediaId.hashCode()}")
        var result = 0L
        context.prismDataStore.data.collect { prefs ->
            result = prefs[key] ?: 0L
            return@collect
        }
        return result
    }

    suspend fun resetAllCustomizations() {
        saveFlatColor(FlatColorConfig())
        saveCustomTheme(CustomThemeConfig())
        File(context.filesDir, "custom_themes").deleteRecursively()
    }
}
