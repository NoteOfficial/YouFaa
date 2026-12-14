package com.tkofficial.youfaa

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.PreferredVideoQuality
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.preferences.DataStoreUserPreferencesRepository
import com.tkofficial.youfaa.feature.main.MainViewModel
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YouFaaViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `datastore repository and main viewmodel persist all preferences including Part 2 API settings`() = runTest(testDispatcher) {
        val tempDir = Files.createTempDirectory("youfaa_prefs_test").toFile()
        val prefsFile = File(tempDir, "prefs.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) { prefsFile }
        val repo = DataStoreUserPreferencesRepository(dataStore)
        val viewModel = MainViewModel(repo)

        viewModel.setThemeId(AppThemeId.MINT_AURA)
        viewModel.setThemeMode(ThemeMode.LIGHT)
        viewModel.setLanguage(AppLanguage.BENGALI)
        viewModel.setReduceMotion(true)
        viewModel.setHapticsEnabled(false)
        viewModel.setPreferredProvider(ApiProviderType.INVIDIOUS)
        viewModel.setManualInstanceUrl("https://invidious.f5.si/")
        viewModel.setAutoFailover(false)
        viewModel.setRegionCode("BD")
        viewModel.setAutoplayNext(false)
        viewModel.setDataSaver(true)
        viewModel.setPreferredQuality(PreferredVideoQuality.P1080)
        viewModel.setBackgroundAudioEnabled(false)
        viewModel.setAudioOnlyMode(true)
        advanceUntilIdle()

        val saved = kotlinx.coroutines.withContext(Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(3_000L) {
                repo.preferences.first {
                    it.themeId == AppThemeId.MINT_AURA &&
                        it.themeMode == ThemeMode.LIGHT &&
                        it.language == AppLanguage.BENGALI &&
                        it.audioOnlyMode
                }
            }
        }
        assertEquals(AppThemeId.MINT_AURA, saved.themeId)
        assertEquals(ThemeMode.LIGHT, saved.themeMode)
        assertEquals(AppLanguage.BENGALI, saved.language)
        assertTrue(saved.reduceMotion)
        assertFalse(saved.hapticsEnabled)
        assertEquals(ApiProviderType.INVIDIOUS, saved.preferredProvider)
        assertEquals("https://invidious.f5.si", saved.manualInstanceUrl)
        assertFalse(saved.autoFailover)
        assertEquals("BD", saved.regionCode)
        assertFalse(saved.autoplayNext)
        assertTrue(saved.dataSaver)
        assertEquals(PreferredVideoQuality.P1080, saved.preferredQuality)
        assertFalse(saved.backgroundAudioEnabled)
        assertTrue(saved.audioOnlyMode)

        assertNull(viewModel.applyCustomInstanceUrl("http://insecure.example.com"))
        assertEquals(
            "https://custom.piped.example",
            viewModel.applyCustomInstanceUrl("https://custom.piped.example///"),
        )
        advanceUntilIdle()
        val updated = kotlinx.coroutines.withContext(Dispatchers.Default) {
            kotlinx.coroutines.withTimeout(3_000L) {
                repo.preferences.first { it.manualInstanceUrl == "https://custom.piped.example" }
            }
        }
        assertEquals("https://custom.piped.example", updated.manualInstanceUrl)

        viewModel.showToast("Saved")
        assertEquals("Saved", viewModel.toastMessage.value?.text)
        viewModel.dismissToast()
        assertNull(viewModel.toastMessage.value)

        tempDir.deleteRecursively()
    }
}
