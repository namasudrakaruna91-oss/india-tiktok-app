package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.indiaTikTokDataStore by preferencesDataStore(name = "india_tiktok_prefs")

class PreferencesManager(context: Context) {
    private val appContext = context.applicationContext

    private val soundEnabledKey = booleanPreferencesKey("sound_enabled")
    private val autoScrollEnabledKey = booleanPreferencesKey("auto_scroll_enabled")
    private val selectedLanguageKey = stringPreferencesKey("selected_language")
    private val devTasksJsonKey = stringPreferencesKey("dev_tasks_json")
    private val devDraftScriptKey = stringPreferencesKey("dev_draft_script")

    val soundEnabled: Flow<Boolean> = appContext.indiaTikTokDataStore.data.map { prefs ->
        prefs[soundEnabledKey] ?: false
    }

    val autoScrollEnabled: Flow<Boolean> = appContext.indiaTikTokDataStore.data.map { prefs ->
        prefs[autoScrollEnabledKey] ?: true
    }

    val selectedLanguage: Flow<String> = appContext.indiaTikTokDataStore.data.map { prefs ->
        prefs[selectedLanguageKey] ?: "en-IN"
    }

    val devTasksJson: Flow<String> = appContext.indiaTikTokDataStore.data.map { prefs ->
        prefs[devTasksJsonKey] ?: ""
    }

    val devDraftScript: Flow<String> = appContext.indiaTikTokDataStore.data.map { prefs ->
        prefs[devDraftScriptKey] ?: ""
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        appContext.indiaTikTokDataStore.edit { prefs ->
            prefs[soundEnabledKey] = enabled
        }
    }

    suspend fun setAutoScrollEnabled(enabled: Boolean) {
        appContext.indiaTikTokDataStore.edit { prefs ->
            prefs[autoScrollEnabledKey] = enabled
        }
    }

    suspend fun setSelectedLanguage(code: String) {
        appContext.indiaTikTokDataStore.edit { prefs ->
            prefs[selectedLanguageKey] = code
        }
    }

    suspend fun setDevTasksJson(json: String) {
        appContext.indiaTikTokDataStore.edit { prefs ->
            prefs[devTasksJsonKey] = json
        }
    }

    suspend fun setDevDraftScript(script: String) {
        appContext.indiaTikTokDataStore.edit { prefs ->
            prefs[devDraftScriptKey] = script
        }
    }
}
