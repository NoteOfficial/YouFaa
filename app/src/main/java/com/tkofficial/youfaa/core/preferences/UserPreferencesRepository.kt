package com.tkofficial.youfaa.core.preferences

import android.content.Context
import android.content.SharedPreferences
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
import com.tkofficial.youfaa.core.model.PreferredVideoQuality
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
    fun currentSnapshot(): UserPreferences = UserPreferences()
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
    suspend fun setPreferredQuality(quality: PreferredVideoQuality)
    suspend fun setBackgroundAudioEnabled(enabled: Boolean)
    suspend fun setAudioOnlyMode(enabled: Boolean)
}

class DataStoreUserPreferencesRepository(
    private val dataStore: DataStore<Preferences>,
    private val syncPrefs: SharedPreferences? = null,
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
        val PREFERRED_QUALITY = stringPreferencesKey("preferred_quality")
        val BACKGROUND_AUDIO_ENABLED = booleanPreferencesKey("background_audio_enabled")
        val AUDIO_ONLY_MODE = booleanPreferencesKey("audio_only_mode")
    }

    override fun currentSnapshot(): UserPreferences {
        val sp = syncPrefs ?: return UserPreferences()
        return UserPreferences(
            themeId = AppThemeId.fromStorageKey(sp.getString("theme_id", null)),
            themeMode = ThemeMode.fromStorageKey(sp.getString("theme_mode", null)),
            language = AppLanguage.fromStorageKey(sp.getString("language", null)),
            reduceMotion = sp.getBoolean("reduce_motion", false),
            hapticsEnabled = sp.getBoolean("haptics_enabled", true),
            preferredProvider = ApiProviderType.entries.firstOrNull {
                it.name == sp.getString("preferred_provider", null)
            } ?: ApiProviderType.PIPED,
            manualInstanceUrl = sp.getString("manual_instance_url", null)?.takeIf { it.isNotBlank() },
            autoFailover = sp.getBoolean("auto_failover", true),
            regionCode = sp.getString("region_code", null)?.takeIf { it.length == 2 } ?: "US",
            autoplayNext = sp.getBoolean("autoplay_next", true),
            dataSaver = sp.getBoolean("data_saver", false),
            preferredQuality = PreferredVideoQuality.fromStorageKey(sp.getString("preferred_quality", null)),
            backgroundAudioEnabled = sp.getBoolean("background_audio_enabled", true),
            audioOnlyMode = sp.getBoolean("audio_only_mode", false),
        )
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
            val resolved = UserPreferences(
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
                preferredQuality = PreferredVideoQuality.fromStorageKey(prefs[Keys.PREFERRED_QUALITY]),
                backgroundAudioEnabled = prefs[Keys.BACKGROUND_AUDIO_ENABLED] ?: true,
                audioOnlyMode = prefs[Keys.AUDIO_ONLY_MODE] ?: false,
            )
            mirrorSnapshot(resolved)
            resolved
        }

    private fun mirrorSnapshot(prefs: UserPreferences) {
        syncPrefs?.edit()?.apply {
            putString("theme_id", prefs.themeId.storageKey)
            putString("theme_mode", prefs.themeMode.storageKey)
            putString("language", prefs.language.storageKey)
            putBoolean("reduce_motion", prefs.reduceMotion)
            putBoolean("haptics_enabled", prefs.hapticsEnabled)
            putString("preferred_provider", prefs.preferredProvider.name)
            if (prefs.manualInstanceUrl.isNullOrBlank()) remove("manual_instance_url")
            else putString("manual_instance_url", prefs.manualInstanceUrl)
            putBoolean("auto_failover", prefs.autoFailover)
            putString("region_code", prefs.regionCode)
            putBoolean("autoplay_next", prefs.autoplayNext)
            putBoolean("data_saver", prefs.dataSaver)
            putString("preferred_quality", prefs.preferredQuality.storageKey)
            putBoolean("background_audio_enabled", prefs.backgroundAudioEnabled)
            putBoolean("audio_only_mode", prefs.audioOnlyMode)
            apply()
        }
    }

    override suspend fun setThemeId(themeId: AppThemeId) {
        syncPrefs?.edit()?.putString("theme_id", themeId.storageKey)?.apply()
        dataStore.edit { it[Keys.THEME_ID] = themeId.storageKey }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        syncPrefs?.edit()?.putString("theme_mode", themeMode.storageKey)?.apply()
        dataStore.edit { it[Keys.THEME_MODE] = themeMode.storageKey }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        syncPrefs?.edit()?.putString("language", language.storageKey)?.apply()
        dataStore.edit { it[Keys.LANGUAGE] = language.storageKey }
    }

    override suspend fun setReduceMotion(reduceMotion: Boolean) {
        syncPrefs?.edit()?.putBoolean("reduce_motion", reduceMotion)?.apply()
        dataStore.edit { it[Keys.REDUCE_MOTION] = reduceMotion }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("haptics_enabled", enabled)?.apply()
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun setPreferredProvider(provider: ApiProviderType) {
        syncPrefs?.edit()?.putString("preferred_provider", provider.name)?.apply()
        dataStore.edit { it[Keys.PREFERRED_PROVIDER] = provider.name }
    }

    override suspend fun setManualInstanceUrl(url: String?) {
        val normalized = UrlValidator.normalizeHttpsBaseUrl(url)
        syncPrefs?.edit()?.apply {
            if (normalized == null) remove("manual_instance_url") else putString("manual_instance_url", normalized)
            apply()
        }
        dataStore.edit {
            if (normalized == null) {
                it.remove(Keys.MANUAL_INSTANCE_URL)
            } else {
                it[Keys.MANUAL_INSTANCE_URL] = normalized
            }
        }
    }

    override suspend fun setAutoFailover(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("auto_failover", enabled)?.apply()
        dataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    override suspend fun setRegionCode(region: String) {
        val clean = region.trim().uppercase().take(2).ifBlank { "US" }
        syncPrefs?.edit()?.putString("region_code", clean)?.apply()
        dataStore.edit { it[Keys.REGION_CODE] = clean }
    }

    override suspend fun setAutoplayNext(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("autoplay_next", enabled)?.apply()
        dataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    override suspend fun setDataSaver(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("data_saver", enabled)?.apply()
        dataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    override suspend fun setPreferredQuality(quality: PreferredVideoQuality) {
        syncPrefs?.edit()?.putString("preferred_quality", quality.storageKey)?.apply()
        dataStore.edit { it[Keys.PREFERRED_QUALITY] = quality.storageKey }
    }

    override suspend fun setBackgroundAudioEnabled(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("background_audio_enabled", enabled)?.apply()
        dataStore.edit { it[Keys.BACKGROUND_AUDIO_ENABLED] = enabled }
    }

    override suspend fun setAudioOnlyMode(enabled: Boolean) {
        syncPrefs?.edit()?.putBoolean("audio_only_mode", enabled)?.apply()
        dataStore.edit { it[Keys.AUDIO_ONLY_MODE] = enabled }
    }
}
