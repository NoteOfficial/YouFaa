package com.tkofficial.youfaa.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.UrlValidator
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private const val PREFERENCES_NAME = "youfaa_user_preferences"

val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = PREFERENCES_NAME,
)

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setThemeId(themeId: AppThemeId)
    suspend fun setThemeMode(themeMode: ThemeMode)
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setReduceMotion(reduceMotion: Boolean)
    suspend fun setHapticsEnabled(enabled: Boolean)
    suspend fun setPreferredProvider(provider: ApiProviderType)
    suspend fun setManualInstanceUrl(url: String?)
    suspend fun setAutoFailover(enabled: Boolean)
    suspend fun setRegionCode(region: String)
    suspend fun setAutoplayNext(enabled: Boolean)
    suspend fun setDataSaver(enabled: Boolean)
    suspend fun setBackgroundAudioEnabled(enabled: Boolean)
    suspend fun setAudioOnlyMode(enabled: Boolean)
}

class DataStoreUserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val PREFERRED_PROVIDER = stringPreferencesKey("preferred_provider")
        val MANUAL_INSTANCE_URL = stringPreferencesKey("manual_instance_url")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
        val REGION_CODE = stringPreferencesKey("region_code")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
        val AUDIO_ONLY_MODE = booleanPreferencesKey("audio_only_mode")
    }

    override val preferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                themeId = AppThemeId.fromStorageKey(prefs[Keys.THEME_ID]),
                themeMode = ThemeMode.fromStorageKey(prefs[Keys.THEME_MODE]),
                language = AppLanguage.fromStorageKey(prefs[Keys.LANGUAGE]),
                reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
                hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
                preferredProvider = ApiProviderType.entries.firstOrNull {
                    it.name == prefs[Keys.PREFERRED_PROVIDER]
                } ?: ApiProviderType.PIPED,
                manualInstanceUrl = prefs[Keys.MANUAL_INSTANCE_URL]?.takeIf { it.isNotBlank() },
                autoFailover = prefs[Keys.AUTO_FAILOVER] ?: true,
                regionCode = prefs[Keys.REGION_CODE]?.takeIf { it.length == 2 } ?: "US",
                autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: true,
                dataSaver = prefs[Keys.DATA_SAVER] ?: false,
                backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO_ENABLED] ?: true,
                audioOnlyMode = prefs[Keys.AUDIO_ONLY_MODE] ?: false,
            )
        }

    override suspend fun setThemeId(themeId: AppThemeId) {
        dataStore.edit { it[Keys.THEME_ID] = themeId.storageKey }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.storageKey }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.LANGUAGE] = language.storageKey }
    }

    override suspend fun setReduceMotion(reduceMotion: Boolean) {
        dataStore.edit { it[Keys.REDUCE_MOTION] = reduceMotion }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setPreferredProvider(provider: ApiProviderType) {
        dataStore.edit { it[Keys.PREFERRED_PROVIDER] = provider.name }
    }

    override suspend fun setManualInstanceUrl(url: String?) {
        val normalized = UrlValidator.normalizeHttpsBaseUrl(url)
        dataStore.edit {
            if (normalized == null) {
                it.remove(Keys.MANUAL_INSTANCE_URL)
            } else {
                it[Keys.MANUAL_INSTANCE_URL] = normalized
            }
        }
    }

    override suspend fun setAutoFailover(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    override suspend fun setRegionCode(region: String) {
        val clean = region.trim().uppercase().take(2).ifBlank { "US" }
        dataStore.edit { it[Keys.REGION_CODE] = clean }
    }

    override suspend fun setAutoplayNext(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    override suspend fun setDataSaver(enabled: Boolean) {
        dataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    override suspend fun setBackgroundAudioEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.BACKGROUND_AUDIO_ENABLED] = enabled }
    }

    override suspend fun setAudioOnlyMode(enabled: Boolean) {
        dataStore.edit { it[Keys.AUDIO_ONLY_MODE] = enabled }
    }
}
