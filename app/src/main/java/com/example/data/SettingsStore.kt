package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "aura_ev_private_settings"
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val HA_BASE_URL = stringPreferencesKey("ha_base_url")
        val HA_REMOTE_URL = stringPreferencesKey("ha_remote_url")
        val HA_ACCESS_TOKEN = stringPreferencesKey("ha_access_token")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val FOLLOW_UP_SECONDS = intPreferencesKey("follow_up_seconds")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val ASSISTANT_PERSONA = stringPreferencesKey("assistant_persona")
        val AI_MODEL_ID = stringPreferencesKey("ai_model_id")
        val ORB_COLOR_THEME = stringPreferencesKey("orb_color_theme")
    }

    val configFlow: Flow<HaConnectionConfig> = context.auraSettingsDataStore.data.map { prefs ->
        HaConnectionConfig(
            localUrl = prefs[Keys.HA_BASE_URL].orEmpty(),
            remoteUrl = prefs[Keys.HA_REMOTE_URL].orEmpty(),
            accessToken = prefs[Keys.HA_ACCESS_TOKEN].orEmpty(),
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 1.10f).coerceIn(0.75f, 1.6f),
            followUpSeconds = (prefs[Keys.FOLLOW_UP_SECONDS] ?: 4).coerceIn(0, 10),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            assistantPersona = prefs[Keys.ASSISTANT_PERSONA] ?: "Tony Stark JARVIS (Efendim)",
            selectedModelId = YamanAiModel.fromId(prefs[Keys.AI_MODEL_ID]).modelId,
            orbColorTheme = prefs[Keys.ORB_COLOR_THEME] ?: "jarvis_classic"
        )
    }

    suspend fun saveHomeAssistantCredentials(
        localUrl: String,
        remoteUrl: String,
        accessToken: String
    ) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.HA_BASE_URL] = localUrl.trim().trimEnd('/')
            prefs[Keys.HA_REMOTE_URL] = remoteUrl.trim().trimEnd('/')
            prefs[Keys.HA_ACCESS_TOKEN] = accessToken.trim()
        }
    }

    suspend fun clearHomeAssistantCredentials() {
        context.auraSettingsDataStore.edit { prefs ->
            prefs.remove(Keys.HA_BASE_URL)
            prefs.remove(Keys.HA_REMOTE_URL)
            prefs.remove(Keys.HA_ACCESS_TOKEN)
        }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.TTS_ENABLED] = enabled
        }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.TTS_SPEECH_RATE] = rate.coerceIn(0.75f, 1.6f)
        }
    }

    suspend fun setFollowUpSeconds(seconds: Int) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.FOLLOW_UP_SECONDS] = seconds.coerceIn(0, 10)
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.WAKE_WORD_ENABLED] = enabled
        }
    }

    suspend fun setAssistantPersona(persona: String) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.ASSISTANT_PERSONA] = persona
        }
    }

    suspend fun setSelectedModelId(modelId: String) {
        val valid = YamanAiModel.fromId(modelId).modelId
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.AI_MODEL_ID] = valid
        }
    }

    suspend fun setOrbColorTheme(themeKey: String) {
        context.auraSettingsDataStore.edit { prefs ->
            prefs[Keys.ORB_COLOR_THEME] = themeKey
        }
    }
}
