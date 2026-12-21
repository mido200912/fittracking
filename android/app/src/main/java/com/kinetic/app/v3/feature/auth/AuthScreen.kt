package com.kinetic.app.v3.feature.auth

import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.kinetic.app.R
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticSegmentedTabs
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.core.theme.ThemeMode
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.AppSessionState
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    state: AppSessionState,
    repository: KineticRepository,
    onLogin: (email: String, password: String) -> Unit,
    onRegister: (name: String, email: String, password: String) -> Unit,
    onPrepareGoogleUrl: () -> String,
    onToggleLanguage: (AppLanguage) -> Unit,
    onToggleThemeMode: (ThemeMode) -> Unit,
    onClearError: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Sign In, 1 = Create Account
    var inResetFlow by remember { mutableStateOf(false) }
    var resetCodeSent by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var resetCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    var localError by remember { mutableStateOf<String?>(null) }
    var localInfo by remember { mutableStateOf<String?>(null) }
    var resetBusy by remember { mutableStateOf(false) }

    val displayedError = localError ?: state.authError
    val displayedInfo = localInfo ?: state.authInfo

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(colors.accentSoft.copy(alpha = 0.45f), colors.canvas, colors.canvas),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Top utility controls: quick Language & Light/Dark toggle right on Auth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FitnessCenter,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = strings.brandName,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier
                            .testTag("auth_lang_toggle")
                            .clickable {
                                val next = if (state.language == AppLanguage.EN) AppLanguage.AR else AppLanguage.EN
                                onToggleLanguage(next)
                            },
                    ) {
                        Text(
                            text = if (state.language == AppLanguage.EN) "العربية" else "EN",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.ink,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            val nextMode = if (colors.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                            onToggleThemeMode(nextMode)
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.card)
                            .border(1.dp, colors.hairline, CircleShape)
                            .testTag("auth_theme_toggle"),
                    ) {
                        Icon(
                            imageVector = if (colors.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = null,
                            tint = colors.ink,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = if (inResetFlow) strings.authResetTitle else strings.brandName,
                style = MaterialTheme.typography.displayLarge,
                color = colors.ink,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (inResetFlow) strings.authResetSubtitle else strings.brandTagline,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.inkMuted,
            )

            Spacer(modifier = Modifier.height(22.dp))

            AnimatedContent(targetState = inResetFlow, label = "authResetSwitch") { resetMode ->
                if (resetMode) {
                    KineticCard {
                        KineticErrorBanner(message = displayedError)
                        KineticErrorBanner(message = displayedInfo, isSuccess = true)
                        if (displayedError != null || displayedInfo != null) Spacer(modifier = Modifier.height(12.dp))

                        KineticTextField(
                            value = email,
                            onValueChange = { email = it; localError = null },
                            label = strings.authEmailLabel,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            leadingIcon = { Icon(Icons.Rounded.Email, null, tint = colors.inkMuted) },
                        )

                        if (resetCodeSent) {
                            Spacer(modifier = Modifier.height(12.dp))
                            KineticTextField(
                                value = resetCode,
                                onValueChange = { resetCode = it.filter(Char::isDigit).take(6); localError = null },
                                label = strings.authResetCodeLabel,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            KineticTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it; localError = null },
                                label = strings.authNewPasswordLabel,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = colors.inkMuted) },
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))
                        KineticPrimaryButton(
                            text = if (resetCodeSent) strings.authConfirmReset else strings.authSendResetCode,
                            loading = resetBusy,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                localError = null
                                localInfo = null
                                val trimmedEmail = email.trim()
                                if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
                                    localError = strings.authInvalidEmail
                                    return@KineticPrimaryButton
                                }
                                if (!resetCodeSent) {
                                    scope.launch {
                                        resetBusy = true
                                        when (val r = repository.forgotPassword(trimmedEmail)) {
                                            is ApiResult.Success -> {
                                                resetCodeSent = true
                                                localInfo = strings.otpResentSuccess
                                            }
                                            is ApiResult.Error -> localError = r.message
                                        }
                                        resetBusy = false
                                    }
                                } else {
                                    if (resetCode.length != 6) {
                                        localError = strings.otpIncompleteError
                                        return@KineticPrimaryButton
                                    }
                                    if (newPassword.length < 8) {
                                        localError = strings.authPasswordMin
                                        return@KineticPrimaryButton
                                    }
                                    scope.launch {
                                        resetBusy = true
                                        when (val r = repository.resetPassword(trimmedEmail, resetCode, newPassword)) {
                                            is ApiResult.Success -> {
                                                inResetFlow = false
                                                resetCodeSent = false
                                                modeTab = 0
                                                password = ""
                                                localInfo = strings.authConfirmReset
                                            }
                                            is ApiResult.Error -> localError = r.message
                                        }
                                        resetBusy = false
                                    }
                                }
                            },
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.authBackToSignIn,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .clickable {
                                    inResetFlow = false
                                    resetCodeSent = false
                                    localError = null
                                    localInfo = null
                                }
                                .padding(8.dp),
                        )
                    }
                } else {
                    KineticCard {
                        // Google Web OAuth via Chrome Custom Tabs
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.cardElevated,
                            border = BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("google_oauth_btn")
                                .clickable(enabled = !state.isLoading) {
                                    localError = null
                                    onClearError()
                                    val url = onPrepareGoogleUrl()
                                    runCatching {
                                        val customTabs = CustomTabsIntent.Builder()
                                            .setShowTitle(true)
                                            .build()
                                        customTabs.launchUrl(context, Uri.parse(url))
                                    }.onFailure {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }.onFailure {
                                            localError = strings.authGoogleUnavailable
                                        }
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_google),
                                    contentDescription = null,
                                    tint = androidx.compose.ui.graphics.Color.Unspecified,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = strings.authContinueGoogle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.ink,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                            Text(
                                text = strings.authOrEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.inkMuted,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        KineticSegmentedTabs(
                            options = listOf(strings.authSignIn, strings.authCreateAccount),
                            selectedIndex = modeTab,
                            onSelect = {
                                modeTab = it
                                localError = null
                                localInfo = null
                                onClearError()
                            },
                            modifier = Modifier.testTag("auth_mode_tabs"),
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        KineticErrorBanner(message = displayedError)
                        KineticErrorBanner(message = displayedInfo, isSuccess = true)
                        if (displayedError != null || displayedInfo != null) Spacer(modifier = Modifier.height(12.dp))

                        if (modeTab == 1) {
                            KineticTextField(
                                value = name,
                                onValueChange = { name = it; localError = null },
                                label = strings.authNameLabel,
                                leadingIcon = { Icon(Icons.Rounded.Person, null, tint = colors.inkMuted) },
                                modifier = Modifier.testTag("auth_name_input"),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        KineticTextField(
                            value = email,
                            onValueChange = { email = it; localError = null },
                            label = strings.authEmailLabel,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            leadingIcon = { Icon(Icons.Rounded.Email, null, tint = colors.inkMuted) },
                            modifier = Modifier.testTag("auth_email_input"),
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        KineticTextField(
                            value = password,
                            onValueChange = { password = it; localError = null },
                            label = strings.authPasswordLabel,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = colors.inkMuted) },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = colors.inkMuted,
                                    )
                                }
                            },
                            modifier = Modifier.testTag("auth_password_input"),
                        )

                        if (modeTab == 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.authForgotPassword,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .clickable {
                                        inResetFlow = true
                                        localError = null
                                        localInfo = null
                                        onClearError()
                                    }
                                    .padding(vertical = 4.dp),
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        KineticPrimaryButton(
                            text = if (modeTab == 0) strings.authSignInCta else strings.authCreateCta,
                            loading = state.isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_submit_btn"),
                            onClick = {
                                localError = null
                                localInfo = null
                                onClearError()
                                val e = email.trim()
                                if (modeTab == 1 && name.trim().length < 2) {
                                    localError = strings.authNameRequired
                                    return@KineticPrimaryButton
                                }
                                if (!e.contains("@") || !e.contains(".")) {
                                    localError = strings.authInvalidEmail
                                    return@KineticPrimaryButton
                                }
                                if (password.length < 8) {
                                    localError = strings.authPasswordMin
                                    return@KineticPrimaryButton
                                }
                                if (modeTab == 0) {
                                    onLogin(e, password)
                                } else {
                                    onRegister(name.trim(), e, password)
                                }
                            },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
