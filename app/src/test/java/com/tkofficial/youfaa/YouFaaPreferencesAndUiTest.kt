package com.tkofficial.youfaa

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.preferences.DataStoreUserPreferencesRepository
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouFaaPreferencesAndUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `datastore repository persists theme mode language and motion settings`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempFile = File(context.cacheDir, "test_prefs_${System.nanoTime()}.preferences_pb")
        val syncPrefs = context.getSharedPreferences("test_sync_${System.nanoTime()}", Context.MODE_PRIVATE)
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { tempFile }
        val repo = DataStoreUserPreferencesRepository(dataStore, syncPrefs)

        repo.setThemeId(AppThemeId.MINT_AURA)
        repo.setThemeMode(ThemeMode.LIGHT)
        repo.setLanguage(AppLanguage.BENGALI)
        repo.setReduceMotion(true)
        repo.setHapticsEnabled(false)

        val saved = repo.preferences.first()
        assertEquals(AppThemeId.MINT_AURA, saved.themeId)
        assertEquals(ThemeMode.LIGHT, saved.themeMode)
        assertEquals(AppLanguage.BENGALI, saved.language)
        assertTrue(saved.reduceMotion)
        assertEquals(false, saved.hapticsEnabled)

        val immediateSnapshot = repo.currentSnapshot()
        assertEquals(AppThemeId.MINT_AURA, immediateSnapshot.themeId)
        assertEquals(ThemeMode.LIGHT, immediateSnapshot.themeMode)
        assertEquals(AppLanguage.BENGALI, immediateSnapshot.language)
        assertTrue(immediateSnapshot.reduceMotion)

        tempFile.delete()
    }

    @Test
    fun `five tab navigation, redesigned profile, and settings controls work end to end`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_item_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_item_shorts").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shorts_refresh_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_item_explore").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("explore_category_trending").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_item_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_history").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_item_you").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("you_profile_stylized_name").assertIsDisplayed()
        composeRule.onNodeWithTag("you_telegram_support_button").assertIsDisplayed()
        composeRule.onNodeWithTag("you_email_support_button").assertIsDisplayed()
        composeRule.onNodeWithTag("you_settings_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_card_lavender_dream").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("settings_list").performScrollToKey("settings_mode")
        composeRule.onNodeWithTag("mode_chip_light").performClick()
        composeRule.onNodeWithTag("settings_list").performScrollToKey("settings_language")
        composeRule.onNodeWithTag("language_chip_bn").performClick()
        composeRule.onNodeWithTag("settings_list").performScrollToKey("settings_motion")
        composeRule.onNodeWithTag("settings_reduce_motion_switch").performClick()
        composeRule.onNodeWithTag("settings_list").performScrollToKey("settings_header")
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_item_home").assertIsDisplayed()
    }
}
