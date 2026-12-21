package com.kinetic.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTheme
import com.kinetic.app.v3.feature.onboarding.OnboardingScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingLiveCalcComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun readTagText(tag: String): String {
        val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        return node.config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun editingWeightHeightAndGoalLiveRecalculatesCutCaloriesAndProtein() {
        composeRule.setContent {
            KineticTheme(language = AppLanguage.EN) {
                OnboardingScreen(
                    repository = null,
                    language = AppLanguage.EN,
                    editingFromSettings = false,
                    onCompleted = {},
                )
            }
        }

        val initialCal = readTagText("live_calories_value").toInt()
        val initialProt = readTagText("live_protein_value").filter(Char::isDigit).toInt()

        // Scroll to weight stepper and increase weight by +5 kg
        composeRule.onNodeWithTag("weight_plus_btn").performScrollTo()
        repeat(5) {
            composeRule.onNodeWithTag("weight_plus_btn").performClick()
        }
        composeRule.waitForIdle()

        val afterWeightCal = readTagText("live_calories_value").toInt()
        val afterWeightProt = readTagText("live_protein_value").filter(Char::isDigit).toInt()

        assertTrue("Cut calories must immediately increase when weight rises ($initialCal -> $afterWeightCal)", afterWeightCal > initialCal)
        assertTrue("Cut protein must immediately increase when weight rises ($initialProt -> $afterWeightProt)", afterWeightProt > initialProt)

        // Scroll to height stepper and increase height by +5 cm
        composeRule.onNodeWithTag("height_plus_btn").performScrollTo()
        repeat(5) {
            composeRule.onNodeWithTag("height_plus_btn").performClick()
        }
        composeRule.waitForIdle()

        val afterHeightCal = readTagText("live_calories_value").toInt()
        assertTrue("Cut calories must immediately increase when height rises ($afterWeightCal -> $afterHeightCal)", afterHeightCal > afterWeightCal)

        // Advance to Step 2 and switch goal from CUT to BULK
        composeRule.onNodeWithTag("onboard_next_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goal_bulk_card").performScrollTo().performClick()
        composeRule.waitForIdle()

        val bulkCal = readTagText("live_calories_value").toInt()
        assertTrue("Switching Cut -> Bulk must immediately raise calories by ~800 kcal ($afterHeightCal -> $bulkCal)", bulkCal >= afterHeightCal + 700)
    }
}
