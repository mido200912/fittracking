package com.kinetic.app.v3.feature.auth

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.AppSessionState

/**
 * Full-screen, lifecycle-safe, process-death persistent 6-digit OTP verification route.
 * NEVER uses AlertDialog so users can switch to Gmail to copy their code and return cleanly.
 */
@Composable
fun VerifyOtpScreen(
    email: String,
    state: AppSessionState,
    onVerify: (email: String, code: String) -> Unit,
    onResend: (email: String, successMsg: String) -> Unit,
    onChangeEmail: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val clipboard = LocalClipboardManager.current
    val focusRequester = remember { FocusRequester() }

    var code by rememberSaveable(email) { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    val displayedError = localError ?: state.otpError

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MarkEmailRead,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(34.dp),
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = strings.otpTitle,
            style = MaterialTheme.typography.headlineLarge,
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.otpSubtitlePrefix,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = email,
            style = MaterialTheme.typography.titleMedium,
            color = colors.accent,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("otp_email_label"),
        )

        Spacer(modifier = Modifier.height(20.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.accentSoft.copy(alpha = 0.6f),
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = strings.otpHelperKeepOpen,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
                modifier = Modifier.padding(14.dp),
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        KineticCard(modifier = Modifier.fillMaxWidth()) {
            KineticErrorBanner(message = displayedError)
            KineticErrorBanner(message = state.otpInfo, isSuccess = true)
            if (displayedError != null || state.otpInfo != null) {
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 6 visual digit cells rendered directly as BasicTextField decorationBox (zero focus loss)
            BasicTextField(
                value = code,
                onValueChange = { raw ->
                    val digits = raw.filter(Char::isDigit).take(6)
                    code = digits
                    localError = null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("otp_input"),
                decorationBox = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (idx in 0 until 6) {
                            val char = code.getOrNull(idx)?.toString() ?: ""
                            val isFocusedCell = idx == code.length.coerceAtMost(5)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.cardElevated)
                                    .border(
                                        width = if (isFocusedCell) 2.dp else 1.dp,
                                        color = if (isFocusedCell || char.isNotEmpty()) colors.accent else colors.hairline,
                                        shape = RoundedCornerShape(14.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = char,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = colors.ink,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                },
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Paste button for instant clipboard fill after switching back from Gmail
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.cardElevated,
                border = BorderStroke(1.dp, colors.hairline),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("otp_paste_btn")
                    .clickable {
                        val pasted = clipboard.getText()?.text.orEmpty().filter(Char::isDigit).take(6)
                        if (pasted.isNotEmpty()) {
                            code = pasted
                            localError = null
                        }
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentPaste,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.otpPasteBtn,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.ink,
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            KineticPrimaryButton(
                text = strings.otpVerifyCta,
                loading = state.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_verify_btn"),
                onClick = {
                    if (code.length != 6) {
                        localError = strings.otpIncompleteError
                    } else {
                        localError = null
                        onVerify(email, code)
                    }
                },
            )

            Spacer(modifier = Modifier.height(12.dp))

            KineticOutlinedButton(
                text = if (state.resendCooldownSec > 0) {
                    "${strings.otpResendIn} ${state.resendCooldownSec}s"
                } else {
                    strings.otpResendNow
                },
                enabled = state.resendCooldownSec == 0 && !state.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_resend_btn"),
                onClick = { onResend(email, strings.otpResentSuccess) },
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = strings.otpChangeEmail,
            style = MaterialTheme.typography.labelLarge,
            color = colors.inkMuted,
            modifier = Modifier
                .testTag("otp_change_email_btn")
                .clickable(onClick = onChangeEmail)
                .padding(10.dp),
        )
    }
}
