package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.llama.ModelCatalog
import com.example.llama.ThreadMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "mr_coder_settings")

data class AppSettings(
    val coderModelId: String = ModelCatalog.defaultCoder().id,
    val plannerModelId: String = ModelCatalog.defaultPlanner().id,
    val threadMode: ThreadMode = ThreadMode.BALANCED,
    val maxRepairRetries: Int = 3,
    val llamaBaseUrl: String = "http://127.0.0.1:8080/v1",
    val bridgeBaseUrl: String = "http://127.0.0.1:1234",
    val autoSaveEditor: Boolean = true,
    val editorFontSizeSp: Int = 13,
    val offlineEnginePreferred: Boolean = true,
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val CODER = stringPreferencesKey("coder_model")
        val PLANNER = stringPreferencesKey("planner_model")
        val THREAD = stringPreferencesKey("thread_mode")
        val RETRIES = intPreferencesKey("max_retries")
        val LLAMA_URL = stringPreferencesKey("llama_url")
        val BRIDGE_URL = stringPreferencesKey("bridge_url")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_editor")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
        val OFFLINE_PREFERRED = booleanPreferencesKey("offline_preferred")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            coderModelId = prefs[Keys.CODER] ?: ModelCatalog.defaultCoder().id,
            plannerModelId = prefs[Keys.PLANNER] ?: ModelCatalog.defaultPlanner().id,
            threadMode = runCatching { ThreadMode.valueOf(prefs[Keys.THREAD] ?: "BALANCED") }.getOrDefault(ThreadMode.BALANCED),
            maxRepairRetries = (prefs[Keys.RETRIES] ?: 3).coerceIn(3, 5),
            llamaBaseUrl = prefs[Keys.LLAMA_URL] ?: "http://127.0.0.1:8080/v1",
            bridgeBaseUrl = prefs[Keys.BRIDGE_URL] ?: "http://127.0.0.1:1234",
            autoSaveEditor = prefs[Keys.AUTO_SAVE] ?: true,
            editorFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 13).coerceIn(10, 22),
            offlineEnginePreferred = prefs[Keys.OFFLINE_PREFERRED] ?: true,
        )
    }

    suspend fun setCoderModel(id: String) = context.dataStore.edit { it[Keys.CODER] = id }
    suspend fun setPlannerModel(id: String) = context.dataStore.edit { it[Keys.PLANNER] = id }
    suspend fun setThreadMode(mode: ThreadMode) = context.dataStore.edit { it[Keys.THREAD] = mode.name }
    suspend fun setMaxRetries(n: Int) = context.dataStore.edit { it[Keys.RETRIES] = n.coerceIn(3, 5) }
    suspend fun setAutoSaveEditor(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    suspend fun setEditorFontSize(sp: Int) = context.dataStore.edit { it[Keys.FONT_SIZE] = sp.coerceIn(10, 22) }
    suspend fun setOfflineEnginePreferred(enabled: Boolean) = context.dataStore.edit { it[Keys.OFFLINE_PREFERRED] = enabled }
    suspend fun setEndpoints(llama: String, bridge: String) = context.dataStore.edit {
        it[Keys.LLAMA_URL] = llama.trim().trimEnd('/')
        it[Keys.BRIDGE_URL] = bridge.trim().trimEnd('/')
    }
}
