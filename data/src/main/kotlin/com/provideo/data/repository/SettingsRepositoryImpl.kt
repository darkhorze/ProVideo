package com.provideo.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.provideo.core.common.SecureSecretStore
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.CinemaConfig
import com.provideo.domain.model.GestureSettings
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "provideo_settings"
)

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secretStore: SecureSecretStore,
    private val json: Json
) : SettingsRepository {

    override val settings: Flow<AppSettings> = context.settingsDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val raw = prefs[KEY_APP_SETTINGS]
            if (raw.isNullOrBlank()) {
                AppSettings()
            } else {
                runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
            }
        }

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_APP_SETTINGS]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            val updated = transform(current)
            prefs[KEY_APP_SETTINGS] = json.encodeToString(updated)
        }
    }

    override suspend fun updateCinema(transform: (CinemaConfig) -> CinemaConfig) {
        update { it.copy(cinemaConfig = transform(it.cinemaConfig)) }
    }

    override suspend fun updateGestures(transform: (GestureSettings) -> GestureSettings) {
        update { it.copy(gestureSettings = transform(it.gestureSettings)) }
    }

    override suspend fun updateSubtitles(transform: (SubtitleStyle) -> SubtitleStyle) {
        update { it.copy(subtitleStyle = transform(it.subtitleStyle)) }
    }

    override suspend fun updateAudio(transform: (AudioSettings) -> AudioSettings) {
        update { it.copy(audioSettings = transform(it.audioSettings)) }
    }

    override suspend fun saveOpenSubtitlesApiKey(apiKey: String) {
        secretStore.putSecret(SECRET_OPENSUBTITLES_KEY, apiKey.trim())
    }

    override suspend fun getOpenSubtitlesApiKey(): String? {
        return secretStore.getSecret(SECRET_OPENSUBTITLES_KEY)
    }

    override suspend fun clearOpenSubtitlesApiKey() {
        secretStore.removeSecret(SECRET_OPENSUBTITLES_KEY)
    }

    companion object {
        private val KEY_APP_SETTINGS = stringPreferencesKey("app_settings_json")
        private const val SECRET_OPENSUBTITLES_KEY = "opensubtitles_api_key"
    }
}
