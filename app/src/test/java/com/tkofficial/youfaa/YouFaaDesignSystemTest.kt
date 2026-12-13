package com.tkofficial.youfaa

import com.tkofficial.youfaa.core.designsystem.YouFaaPalettes
import com.tkofficial.youfaa.core.model.AppFailure
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouFaaDesignSystemTest {

    @Test
    fun `all six themes provide distinct light and dark palettes`() {
        AppThemeId.entries.forEach { themeId ->
            val light = YouFaaPalettes.resolve(themeId, darkTheme = false)
            val dark = YouFaaPalettes.resolve(themeId, darkTheme = true)

            assertFalse(light.isDark)
            assertTrue(dark.isDark)
            assertNotEquals(light.background, dark.background)
            assertNotEquals(light.textPrimary, dark.textPrimary)
            assertNotEquals(light.primary, light.background)
            assertNotEquals(dark.primary, dark.background)
        }
    }

    @Test
    fun `preference enum storage keys round trip safely`() {
        AppThemeId.entries.forEach {
            assertEquals(it, AppThemeId.fromStorageKey(it.storageKey))
        }
        assertEquals(AppThemeId.OBSIDIAN_RED, AppThemeId.fromStorageKey("unknown_key"))

        ThemeMode.entries.forEach {
            assertEquals(it, ThemeMode.fromStorageKey(it.storageKey))
        }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromStorageKey(null))

        AppLanguage.entries.forEach {
            assertEquals(it, AppLanguage.fromStorageKey(it.storageKey))
        }
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromStorageKey("fr"))
    }

    @Test
    fun `app failure retryable flags match expected recovery semantics`() {
        assertTrue(AppFailure.NoNetwork.retryable)
        assertTrue(AppFailure.Timeout.retryable)
        assertTrue(AppFailure.ProviderUnavailable.retryable)
        assertTrue(AppFailure.RateLimited.retryable)
        assertTrue(AppFailure.InvalidResponse.retryable)
        assertTrue(AppFailure.OfflineLocalOnly.retryable)
        assertFalse(AppFailure.ContentUnavailable.retryable)
    }
}
