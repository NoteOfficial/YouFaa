package com.tkofficial.youfaa.core.model

import androidx.annotation.StringRes
import com.example.R

enum class AppThemeId(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    OBSIDIAN_RED("obsidian_red", R.string.theme_obsidian_red),
    LAVENDER_DREAM("lavender_dream", R.string.theme_lavender_dream),
    MINT_AURA("mint_aura", R.string.theme_mint_aura),
    OCEAN_BREEZE("ocean_breeze", R.string.theme_ocean_breeze),
    SUNSET_CORAL("sunset_coral", R.string.theme_sunset_coral),
    CHAMPAGNE_GOLD("champagne_gold", R.string.theme_champagne_gold);

    companion object {
        fun fromStorageKey(key: String?): AppThemeId =
            entries.firstOrNull { it.storageKey == key } ?: OBSIDIAN_RED
    }
}

enum class ThemeMode(
    val storageKey: String,
    @StringRes val labelRes: Int,
) {
    SYSTEM("system", R.string.mode_system),
    LIGHT("light", R.string.mode_light),
    DARK("dark", R.string.mode_dark);

    companion object {
        fun fromStorageKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

enum class AppLanguage(
    val storageKey: String,
    val languageTag: String,
    @StringRes val labelRes: Int,
) {
    SYSTEM("system", "", R.string.language_system),
    ENGLISH("en", "en", R.string.language_english),
    BENGALI("bn", "bn", R.string.language_bengali);

    companion object {
        fun fromStorageKey(key: String?): AppLanguage =
            entries.firstOrNull { it.storageKey == key } ?: SYSTEM
    }
}

data class UserPreferences(
    val themeId: AppThemeId = AppThemeId.OBSIDIAN_RED,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val reduceMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val preferredProvider: ApiProviderType = ApiProviderType.PIPED,
    val manualInstanceUrl: String? = null,
    val autoFailover: Boolean = true,
    val regionCode: String = "US",
    val autoplayNext: Boolean = true,
    val dataSaver: Boolean = false,
    val backgroundAudioEnabled: Boolean = true,
    val audioOnlyMode: Boolean = false,
)
