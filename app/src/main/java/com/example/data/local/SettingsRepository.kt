package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserSettings
import com.example.data.model.VoiceGender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "translator_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val VOICE_GENDER = stringPreferencesKey("voice_gender")
        val BURN_SUBTITLES = booleanPreferencesKey("burn_subtitles")
        val PRESERVE_BGM = booleanPreferencesKey("preserve_bgm")
        val BGM_VOLUME = floatPreferencesKey("bgm_volume")
        val KHMER_VOICE_VOLUME = floatPreferencesKey("khmer_voice_volume")
        val SUBTITLE_FONT_SIZE = floatPreferencesKey("subtitle_font_size")
        val USE_CUSTOM_BACKEND = booleanPreferencesKey("use_custom_backend")
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val BACKEND_AUTH_TOKEN = stringPreferencesKey("backend_auth_token")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        UserSettings(
            defaultVoiceGender = VoiceGender.fromId(prefs[Keys.VOICE_GENDER] ?: VoiceGender.FEMALE.id),
            burnSubtitles = prefs[Keys.BURN_SUBTITLES] ?: true,
            preserveBgm = prefs[Keys.PRESERVE_BGM] ?: true,
            bgmVolume = prefs[Keys.BGM_VOLUME] ?: 0.25f,
            khmerVoiceVolume = prefs[Keys.KHMER_VOICE_VOLUME] ?: 1.0f,
            subtitleFontSizeSp = prefs[Keys.SUBTITLE_FONT_SIZE] ?: 20f,
            useCustomServerBackend = prefs[Keys.USE_CUSTOM_BACKEND] ?: false,
            backendBaseUrl = prefs[Keys.BACKEND_BASE_URL] ?: "",
            backendAuthToken = prefs[Keys.BACKEND_AUTH_TOKEN] ?: ""
        )
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = UserSettings(
                defaultVoiceGender = VoiceGender.fromId(prefs[Keys.VOICE_GENDER] ?: VoiceGender.FEMALE.id),
                burnSubtitles = prefs[Keys.BURN_SUBTITLES] ?: true,
                preserveBgm = prefs[Keys.PRESERVE_BGM] ?: true,
                bgmVolume = prefs[Keys.BGM_VOLUME] ?: 0.25f,
                khmerVoiceVolume = prefs[Keys.KHMER_VOICE_VOLUME] ?: 1.0f,
                subtitleFontSizeSp = prefs[Keys.SUBTITLE_FONT_SIZE] ?: 20f,
                useCustomServerBackend = prefs[Keys.USE_CUSTOM_BACKEND] ?: false,
                backendBaseUrl = prefs[Keys.BACKEND_BASE_URL] ?: "",
                backendAuthToken = prefs[Keys.BACKEND_AUTH_TOKEN] ?: ""
            )
            val updated = transform(current)
            prefs[Keys.VOICE_GENDER] = updated.defaultVoiceGender.id
            prefs[Keys.BURN_SUBTITLES] = updated.burnSubtitles
            prefs[Keys.PRESERVE_BGM] = updated.preserveBgm
            prefs[Keys.BGM_VOLUME] = updated.bgmVolume
            prefs[Keys.KHMER_VOICE_VOLUME] = updated.khmerVoiceVolume
            prefs[Keys.SUBTITLE_FONT_SIZE] = updated.subtitleFontSizeSp
            prefs[Keys.USE_CUSTOM_BACKEND] = updated.useCustomServerBackend
            prefs[Keys.BACKEND_BASE_URL] = updated.backendBaseUrl
            prefs[Keys.BACKEND_AUTH_TOKEN] = updated.backendAuthToken
        }
    }
}
