package com.kinetic.app.v3.data

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinetic.app.data.remote.ApiClient
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.ThemeMode
import com.kinetic.app.v3.core.theme.ThemePreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom

sealed class SessionRoute {
    data object Auth : SessionRoute()
    data class VerifyOtp(val email: String) : SessionRoute()
    data class Onboarding(val editingFromSettings: Boolean = false) : SessionRoute()
    data object Main : SessionRoute()
}

data class AppSessionState(
    val route: SessionRoute = SessionRoute.Auth,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePreset: ThemePreset = ThemePreset.EMBER,
    val language: AppLanguage = AppLanguage.EN,
    val userEmail: String = "",
    val isLoading: Boolean = false,
    val authError: String? = null,
    val authInfo: String? = null,
    val otpError: String? = null,
    val otpInfo: String? = null,
    val resendCooldownSec: Int = 0,
    val pendingShareCode: String? = null,
    val pendingStartTab: String? = null,
    val coachMessages: List<CoachChatMessage> = emptyList(),
    val coachBusy: Boolean = false,
    val coachError: String? = null,
)

class AppSessionViewModel(
    val repository: KineticRepository,
) : ViewModel() {

    private val tokenStore = repository.tokenStore
    private val _state = MutableStateFlow(resolveInitialState())
    val state: StateFlow<AppSessionState> = _state.asStateFlow()

    private var cooldownJob: Job? = null

    private fun resolveInitialState(): AppSessionState {
        val themeMode = ThemeMode.fromKey(tokenStore.themeMode)
        val themePreset = ThemePreset.fromKey(tokenStore.themePreset)
        val language = AppLanguage.fromCode(tokenStore.language)
        val pendingOtp = tokenStore.pendingOtpEmail?.takeIf { it.isNotBlank() }

        // Mandatory authentication gate with full-screen persistent OTP restoration across process death
        val route = when {
            pendingOtp != null && (!tokenStore.hasSession() || !tokenStore.isVerified) ->
                SessionRoute.VerifyOtp(pendingOtp)
            !tokenStore.hasSession() ->
                SessionRoute.Auth
            !tokenStore.isVerified ->
                SessionRoute.VerifyOtp(tokenStore.email.ifBlank { pendingOtp ?: "" })
            !tokenStore.isOnboardingDone ->
                SessionRoute.Onboarding(editingFromSettings = false)
            else ->
                SessionRoute.Main
        }

        return AppSessionState(
            route = route,
            themeMode = themeMode,
            themePreset = themePreset,
            language = language,
            userEmail = tokenStore.email ?: "",
        )
    }

    fun clearMessages() {
        _state.update { it.copy(authError = null, authInfo = null, otpError = null, otpInfo = null) }
    }

    fun setThemeMode(mode: ThemeMode) {
        tokenStore.setThemeMode(mode.key)
        _state.update { it.copy(themeMode = mode) }
    }

    fun setThemePreset(preset: ThemePreset) {
        tokenStore.setThemePreset(preset.key)
        _state.update { it.copy(themePreset = preset) }
    }

    fun setLanguage(lang: AppLanguage) {
        tokenStore.setLanguage(lang.code)
        _state.update { it.copy(language = lang) }
    }

    fun registerWithEmail(name: String, email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null, authInfo = null) }
            when (val res = repository.register(name, email, password)) {
                is ApiResult.Success -> applyAuthResult(res.data)
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, authError = res.message) }
            }
        }
    }

    fun loginWithEmail(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null, authInfo = null) }
            when (val res = repository.login(email, password)) {
                is ApiResult.Success -> applyAuthResult(res.data)
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, authError = res.message) }
            }
        }
    }

    private suspend fun applyAuthResult(auth: AuthPayload) {
        val verified = auth.isVerified && !auth.verificationRequired
        tokenStore.saveAuthSession(
            auth.accessToken,
            auth.refreshToken,
            auth.userId,
            auth.email,
            verified,
            auth.onboardingDone,
        )

        if (!verified) {
            // Persist pending OTP email so switching to Gmail or OS process kill returns directly here
            tokenStore.setPendingOtpEmail(auth.email)
            startResendCooldown(60)
            _state.update {
                it.copy(
                    isLoading = false,
                    userEmail = auth.email,
                    route = SessionRoute.VerifyOtp(auth.email),
                    otpError = null,
                    otpInfo = null,
                )
            }
            return
        }

        // Verified user — sync profile from cloud if onboarding was already completed on another device
        var done = auth.onboardingDone
        if (done) {
            val remote = repository.pullProfileFromCloudIfExists()
            if (remote != null) done = remote.onboardingDone
        }
        tokenStore.setOnboardingDone(done)
        _state.update {
            it.copy(
                isLoading = false,
                userEmail = auth.email,
                route = if (done) SessionRoute.Main else SessionRoute.Onboarding(false),
                authError = null,
                otpError = null,
            )
        }
    }

    fun verifyOtpCode(email: String, code: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, otpError = null, otpInfo = null) }
            when (val res = repository.verifyOtp(email, code)) {
                is ApiResult.Success -> {
                    tokenStore.clearPendingOtpEmail()
                    applyAuthResult(res.data.copy(isVerified = true, verificationRequired = false))
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, otpError = res.message) }
            }
        }
    }

    fun resendOtpCode(email: String, successMsg: String) {
        if (_state.value.resendCooldownSec > 0) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, otpError = null, otpInfo = null) }
            when (val res = repository.resendOtp(email)) {
                is ApiResult.Success -> {
                    startResendCooldown(60)
                    _state.update { it.copy(isLoading = false, otpInfo = successMsg) }
                }
                is ApiResult.Error -> _state.update { it.copy(isLoading = false, otpError = res.message) }
            }
        }
    }

    fun cancelPendingOtp() {
        cooldownJob?.cancel()
        tokenStore.clearSession()
        _state.update {
            it.copy(
                route = SessionRoute.Auth,
                userEmail = "",
                otpError = null,
                otpInfo = null,
                resendCooldownSec = 0,
            )
        }
    }

    /** Generates a cryptographically strong CSRF state token & returns the Google Web OAuth start URL. */
    fun prepareGoogleOAuthStartUrl(baseUrl: String = ApiClient.baseUrl()): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val stateToken = bytes.joinToString("") { "%02x".format(it) }
        tokenStore.savePendingOAuthState(stateToken)
        val cleanBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return "${cleanBase}api/v1/auth/google/start?state=$stateToken"
    }

    /** Handles incoming deep links (`kinetic://auth/callback` and `kinetic://playlist/{code}`). */
    fun handleDeepLink(uri: Uri?, stateMismatchMessage: String) {
        if (uri == null || uri.scheme != "kinetic") return
        when (uri.host) {
            "auth" -> {
                val code = uri.getQueryParameter("code") ?: ""
                val returnedState = uri.getQueryParameter("state") ?: ""
                val expectedState = tokenStore.pendingOAuthState
                tokenStore.clearPendingOAuthState()

                if (code.isBlank() || expectedState.isNullOrBlank() || returnedState != expectedState) {
                    _state.update { it.copy(authError = stateMismatchMessage, isLoading = false) }
                    return
                }
                viewModelScope.launch {
                    _state.update { it.copy(isLoading = true, authError = null) }
                    when (val res = repository.exchangeGoogleCode(code)) {
                        is ApiResult.Success -> applyAuthResult(res.data)
                        is ApiResult.Error -> _state.update { it.copy(isLoading = false, authError = res.message) }
                    }
                }
            }
            "playlist" -> {
                val shareCode = uri.lastPathSegment?.takeIf { it.isNotBlank() }
                if (shareCode != null) {
                    _state.update { it.copy(pendingShareCode = shareCode) }
                }
            }
        }
    }

    fun consumePendingShareCode(): String? {
        val code = _state.value.pendingShareCode
        if (code != null) _state.update { it.copy(pendingShareCode = null) }
        return code
    }

    fun setPendingStartTab(route: String?) {
        if (!route.isNullOrBlank()) {
            _state.update { it.copy(pendingStartTab = route) }
        }
    }

    fun consumePendingStartTab(): String? {
        val tab = _state.value.pendingStartTab
        if (tab != null) _state.update { it.copy(pendingStartTab = null) }
        return tab
    }

    fun openOnboardingEditor() {
        _state.update { it.copy(route = SessionRoute.Onboarding(editingFromSettings = true)) }
    }

    fun finishOnboarding() {
        tokenStore.setOnboardingDone(true)
        _state.update { it.copy(route = SessionRoute.Main) }
    }

    fun sendCoachMessage(rawText: String, lang: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _state.value.coachBusy) return

        val history = _state.value.coachMessages.map { m ->
            (if (m.isUser) "user" else "assistant") to m.text
        }
        val userMsg = CoachChatMessage(isUser = true, text = text)
        _state.update {
            it.copy(
                coachMessages = it.coachMessages + userMsg,
                coachBusy = true,
                coachError = null,
            )
        }

        viewModelScope.launch {
            when (val res = repository.askCoach(question = text, lang = lang, recentTurns = history)) {
                is ApiResult.Success -> {
                    val reply = res.data
                    val botMsg = CoachChatMessage(
                        isUser = false,
                        text = reply.summary,
                        workoutPlaylist = reply.workoutPlaylist,
                        mealPlan = reply.mealPlan,
                        restaurants = reply.restaurants,
                        followUps = reply.suggestedFollowUps,
                        cards = reply.cards,
                    )
                    _state.update {
                        it.copy(
                            coachMessages = it.coachMessages + botMsg,
                            coachBusy = false,
                            coachError = null,
                        )
                    }
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(coachBusy = false, coachError = res.message) }
                }
            }
        }
    }

    fun startNewCoachChat() {
        _state.update { it.copy(coachMessages = emptyList(), coachBusy = false, coachError = null) }
    }

    fun markCoachWorkoutSaved(messageId: String, playlistId: String) {
        _state.update { s ->
            s.copy(
                coachMessages = s.coachMessages.map { m ->
                    if (m.id == messageId) m.copy(savedWorkoutPlaylistId = playlistId) else m
                },
            )
        }
    }

    fun markCoachMealPlanSaved(messageId: String, playlistId: String) {
        _state.update { s ->
            s.copy(
                coachMessages = s.coachMessages.map { m ->
                    if (m.id == messageId) m.copy(savedMealPlaylistId = playlistId) else m
                },
            )
        }
    }

    fun markCoachMealLogged(messageId: String, mealTitle: String) {
        _state.update { s ->
            s.copy(
                coachMessages = s.coachMessages.map { m ->
                    if (m.id == messageId) m.copy(loggedMealTitles = m.loggedMealTitles + mealTitle) else m
                },
            )
        }
    }

    fun markCoachRestaurantSaved(messageId: String, restaurantName: String) {
        _state.update { s ->
            s.copy(
                coachMessages = s.coachMessages.map { m ->
                    if (m.id == messageId) m.copy(savedRestaurantNames = m.savedRestaurantNames + restaurantName) else m
                },
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.logoutRemote()
            cooldownJob?.cancel()
            _state.update {
                it.copy(
                    route = SessionRoute.Auth,
                    userEmail = "",
                    authError = null,
                    authInfo = null,
                    otpError = null,
                    otpInfo = null,
                    resendCooldownSec = 0,
                )
            }
        }
    }

    fun deleteAccount(onError: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            when (val res = repository.deleteAccountRemote()) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            route = SessionRoute.Auth,
                            userEmail = "",
                        )
                    }
                }
                is ApiResult.Error -> {
                    _state.update { it.copy(isLoading = false) }
                    onError(res.message)
                }
            }
        }
    }

    private fun startResendCooldown(seconds: Int) {
        cooldownJob?.cancel()
        _state.update { it.copy(resendCooldownSec = seconds) }
        cooldownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _state.update { it.copy(resendCooldownSec = remaining) }
            }
        }
    }
}
