package com.kinetic.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTheme
import com.kinetic.app.v3.data.AppSessionState
import com.kinetic.app.v3.feature.auth.VerifyOtpScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
class VerifyOtpPersistenceComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun fullScreenOtpAccepts6DigitsAndInvokesVerification() {
        var submittedEmail = ""
        var submittedCode = ""

        composeRule.setContent {
            KineticTheme(language = AppLanguage.EN) {
                VerifyOtpScreen(
                    email = "user@kinetic.fit",
                    state = AppSessionState(resendCooldownSec = 0),
                    onVerify = { email, code ->
                        submittedEmail = email
                        submittedCode = code
                    },
                    onResend = { _, _ -> },
                    onChangeEmail = {},
                )
            }
        }

        composeRule.onNodeWithTag("otp_email_label").assertIsDisplayed().assertTextEquals("user@kinetic.fit")

        // Entering fewer than 6 digits must not submit
        composeRule.onNodeWithTag("otp_input").performScrollTo().performTextInput("123")
        composeRule.onNodeWithTag("otp_verify_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("", submittedCode)

        // Entering full 6 digits submits cleanly
        composeRule.onNodeWithTag("otp_input").performScrollTo().performTextReplacement("123456")
        composeRule.onNodeWithTag("otp_verify_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("user@kinetic.fit", submittedEmail)
        assertEquals("123456", submittedCode)
    }
}
