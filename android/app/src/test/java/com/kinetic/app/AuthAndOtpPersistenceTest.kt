package com.kinetic.app

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.kinetic.app.data.prefs.TokenStore
import com.kinetic.app.data.remote.ApiClient
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.data.AppSessionViewModel
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.SessionRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AuthAndOtpPersistenceTest {

    private lateinit var server: MockWebServer
    private lateinit var context: Context
    private lateinit var tokenStore: TokenStore
    private lateinit var repository: KineticRepository

    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.start()
        context = ApplicationProvider.getApplicationContext()
        tokenStore = TokenStore(context)
        tokenStore.clearSession()
        val service = ApiClient.buildService(context, server.url("/").toString())
        repository = KineticRepository(context = context, tokenStore = tokenStore, api = service)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(25)
        }
        assertTrue("Condition did not become true within ${timeoutMs}ms", predicate())
    }

    @Test
    fun freshInstallRequiresMandatoryAuthAndDefaultsToEnglish() {
        val vm = AppSessionViewModel(repository)
        assertTrue("Fresh install must gate on Auth", vm.state.value.route is SessionRoute.Auth)
        assertEquals("Primary default language must be English", AppLanguage.EN, vm.state.value.language)
    }

    @Test
    fun unverifiedRegistrationPersistsOtpAcrossProcessRecreation() {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody(
                    """
                    {
                      "accessToken": "acc-1",
                      "refreshToken": "ref-1",
                      "user": { "id": "u1", "email": "athlete@example.com", "isVerified": false, "onboardingDone": false },
                      "verificationRequired": true,
                      "emailDelivered": true
                    }
                    """.trimIndent(),
                ),
        )

        val vm1 = AppSessionViewModel(repository)
        vm1.registerWithEmail("Athlete", "athlete@example.com", "StrongPass123!")
        awaitCondition { vm1.state.value.route == SessionRoute.VerifyOtp("athlete@example.com") }

        assertEquals("athlete@example.com", tokenStore.pendingOtpEmail)

        // Simulate switching to Gmail and OS killing & recreating the app
        val vmRecreated = AppSessionViewModel(repository)
        assertEquals(
            "Recreated ViewModel must restore directly into full-screen VerifyOtp",
            SessionRoute.VerifyOtp("athlete@example.com"),
            vmRecreated.state.value.route,
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "accessToken": "acc-2",
                      "refreshToken": "ref-2",
                      "user": { "id": "u1", "email": "athlete@example.com", "isVerified": true, "onboardingDone": false },
                      "verificationRequired": false
                    }
                    """.trimIndent(),
                ),
        )
        vmRecreated.verifyOtpCode("athlete@example.com", "654321")
        awaitCondition { vmRecreated.state.value.route == SessionRoute.Onboarding(false) }

        assertNull("Pending OTP email must be cleared after verification", tokenStore.pendingOtpEmail)
    }

    @Test
    fun googleWebOAuthRejectsCsrfMismatchAndExchangesValidOpaqueCode() {
        val vm = AppSessionViewModel(repository)
        val startUrl = vm.prepareGoogleOAuthStartUrl(server.url("/").toString())
        val state = Uri.parse(startUrl).getQueryParameter("state")
        assertNotNull("OAuth state must be generated", state)

        // 1. Tampered state must be rejected without calling server
        vm.handleDeepLink(
            Uri.parse("kinetic://auth/callback?code=fake&state=wrong_state"),
            "State mismatch",
        )
        assertEquals("State mismatch", vm.state.value.authError)

        // 2. Valid matching state exchanges single-use opaque code and logs in
        val startUrl2 = vm.prepareGoogleOAuthStartUrl(server.url("/").toString())
        val validState = Uri.parse(startUrl2).getQueryParameter("state")!!

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "accessToken": "google-acc",
                      "refreshToken": "google-ref",
                      "user": { "id": "g1", "email": "google.user@gmail.com", "isVerified": true, "onboardingDone": true },
                      "verificationRequired": false
                    }
                    """.trimIndent(),
                ),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "name": "Google Athlete",
                      "gender": "MALE",
                      "birthYear": 1997,
                      "heightCm": 180,
                      "weightKg": 80,
                      "activityLevel": "MODERATE",
                      "goal": "CUT",
                      "dailyCalories": 2250,
                      "dailyProteinG": 160,
                      "onboardingDone": true
                    }
                    """.trimIndent(),
                ),
        )

        vm.handleDeepLink(
            Uri.parse("kinetic://auth/callback?code=opaque-one-time-code&state=$validState"),
            "State mismatch",
        )
        awaitCondition { vm.state.value.route == SessionRoute.Main }

        assertEquals("google.user@gmail.com", vm.state.value.userEmail)
    }
}
