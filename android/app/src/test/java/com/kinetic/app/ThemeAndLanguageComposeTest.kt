package com.kinetic.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.LayoutDirection
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTheme
import com.kinetic.app.v3.core.theme.ThemeMode
import com.kinetic.app.v3.core.theme.ThemePreset
import com.kinetic.app.v3.feature.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class ThemeAndLanguageComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsSwitchesThemeModeColorPresetsAndEnglishToArabicRtlLive() {
        var mode by mutableStateOf(ThemeMode.LIGHT)
        var preset by mutableStateOf(ThemePreset.EMBER)
        var lang by mutableStateOf(AppLanguage.EN)
        var observedDir = LayoutDirection.Ltr

        composeRule.setContent {
            KineticTheme(themeMode = mode, themePreset = preset, language = lang) {
                observedDir = LocalLayoutDirection.current
                SettingsScreen(
                    userEmail = "athlete@kinetic.fit",
                    themeMode = mode,
                    themePreset = preset,
                    language = lang,
                    repository = null,
                    onBack = {},
                    onSetThemeMode = { mode = it },
                    onSetThemePreset = { preset = it },
                    onSetLanguage = { lang = it },
                    onEditBodyGoals = {},
                    onSignOut = {},
                    onDeleteAccount = {},
                )
            }
        }

        // Default is English LTR
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        assertEquals(LayoutDirection.Ltr, observedDir)

        // Switch theme mode to Dark
        composeRule.onNodeWithText("Dark").performClick()
        assertEquals(ThemeMode.DARK, mode)

        // Switch across multiple color themes
        composeRule.onNodeWithTag("theme_preset_cobalt").performClick()
        assertEquals(ThemePreset.COBALT, preset)
        composeRule.onNodeWithTag("theme_preset_emerald").performClick()
        assertEquals(ThemePreset.EMERALD, preset)

        // Scroll to language switcher & switch live to Arabic -> title & RTL layout direction update
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText("العربية"))
        composeRule.onNodeWithText("العربية").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("الإعدادات").assertIsDisplayed()
        assertEquals(AppLanguage.AR, lang)
        assertEquals(LayoutDirection.Rtl, observedDir)
    }
}
