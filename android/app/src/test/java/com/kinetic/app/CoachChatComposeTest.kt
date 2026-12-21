package com.kinetic.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTheme
import com.kinetic.app.v3.data.CoachChatMessage
import com.kinetic.app.v3.data.CoachMealPlanAction
import com.kinetic.app.v3.data.CoachMealSuggestion
import com.kinetic.app.v3.data.CoachWorkoutAction
import com.kinetic.app.v3.data.CoachWorkoutExercise
import com.kinetic.app.v3.feature.coach.CoachScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class CoachChatComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun chatGptStyleCoachSendsPromptAndRendersEmbeddedWorkoutAndMealActions() {
        var sentPrompt = ""
        val sampleMessages = listOf(
            CoachChatMessage(isUser = true, text = "Build me a chest workout and high-protein lunch"),
            CoachChatMessage(
                isUser = false,
                text = "Based on your **82 kg** cut goal and **1,400 kcal** left today, here is your tailored plan:",
                workoutPlaylist = CoachWorkoutAction(
                    title = "Upper Push Cut Session",
                    description = "Knee-friendly hypertrophy split",
                    exercises = listOf(
                        CoachWorkoutExercise("ex1", "Incline Dumbbell Press", 4, "8-12", 90),
                        CoachWorkoutExercise("ex2", "Cable Fly", 3, "12-15", 60),
                    ),
                ),
                mealPlan = CoachMealPlanAction(
                    title = "Remaining Macros Plan",
                    meals = listOf(
                        CoachMealSuggestion("LUNCH", "Grilled Chicken Bowl", "14:00", 540, 52, 48, 12, listOf("200g chicken", "150g rice"), emptyList()),
                    ),
                ),
                followUps = listOf("Make it shorter (30 min)", "Add healthy dinner"),
            ),
        )

        composeRule.setContent {
            KineticTheme(language = AppLanguage.EN) {
                CoachScreen(
                    repository = null,
                    language = AppLanguage.EN,
                    messages = sampleMessages,
                    busy = false,
                    errorMsg = null,
                    onSendMessage = { sentPrompt = it },
                    onNewChat = {},
                    onWorkoutSaved = { _, _ -> },
                    onMealPlanSaved = { _, _ -> },
                    onMealLogged = { _, _ -> },
                    onRestaurantSaved = { _, _ -> },
                    onOpenPlaylist = {},
                    onStartWorkout = {},
                    onDataChanged = {},
                )
            }
        }

        // Verify ChatGPT-style thread + embedded interactive workout & meal cards render cleanly
        composeRule.onNodeWithText("Upper Push Cut Session").assertIsDisplayed()
        composeRule.onNodeWithText("1. Incline Dumbbell Press").assertIsDisplayed()
        composeRule.onNodeWithText("Save & Open Playlist").assertIsDisplayed()
        composeRule.onNodeWithText("Grilled Chicken Bowl").assertIsDisplayed()

        // Verify bottom composer sends user messages cleanly
        composeRule.onNodeWithTag("coach_chat_input").performTextInput("Swap Cable Fly")
        composeRule.onNodeWithTag("coach_send_btn").performClick()
        composeRule.waitForIdle()
        assertEquals("Swap Cable Fly", sentPrompt)
    }
}
