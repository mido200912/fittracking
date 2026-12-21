package com.kinetic.app.v3.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticSegmentedTabs
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.i18n.label
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.core.theme.ThemeMode
import com.kinetic.app.v3.core.theme.ThemePreset
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    userEmail: String,
    themeMode: ThemeMode,
    themePreset: ThemePreset,
    language: AppLanguage,
    repository: KineticRepository?,
    onBack: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetThemePreset: (ThemePreset) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onEditBodyGoals: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (onError: (String) -> Unit) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var syncBusy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(title = strings.settingsTitle, onBack = onBack)

        LazyColumn(
            modifier = Modifier.weight(1f).testTag("settings_list"),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (feedback != null || errorMsg != null) {
                item {
                    KineticErrorBanner(message = errorMsg)
                    KineticErrorBanner(message = feedback, isSuccess = true)
                }
            }

            // Account card
            item {
                KineticCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Person, null, tint = colors.accent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(strings.settingsAccount, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            Text(
                                text = userEmail.ifBlank { "KINETIC Account" },
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Appearance (System / Light / Dark)
            item {
                KineticCard {
                    Text(strings.settingsAppearance, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    val modes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                    KineticSegmentedTabs(
                        options = modes.map { it.label(strings) },
                        selectedIndex = modes.indexOf(themeMode).coerceAtLeast(0),
                        onSelect = { onSetThemeMode(modes[it]) },
                        modifier = Modifier.testTag("settings_theme_mode_tabs"),
                    )
                }
            }

            // 6 Curated Color Themes
            item {
                KineticCard {
                    Text(strings.settingsThemeColor, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(12.dp))
                    val presets = ThemePreset.entries
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        presets.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                rowItems.forEach { preset ->
                                    val selected = preset == themePreset
                                    val swatchColor = if (colors.isDark) preset.accentDark else preset.accentLight
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) swatchColor.copy(alpha = 0.14f) else colors.cardElevated,
                                        border = BorderStroke(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) swatchColor else colors.hairline,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("theme_preset_${preset.key.lowercase()}")
                                            .clickable { onSetThemePreset(preset) },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(swatchColor)
                                                    .border(2.dp, Color.White.copy(alpha = 0.4f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (selected) {
                                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = preset.label(language),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) swatchColor else colors.ink,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Language Switcher (English default <-> Arabic RTL)
            item {
                KineticCard {
                    Text(strings.settingsLanguage, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    val langs = listOf(AppLanguage.EN, AppLanguage.AR)
                    KineticSegmentedTabs(
                        options = listOf(strings.langEnglish, strings.langArabic),
                        selectedIndex = langs.indexOf(language).coerceAtLeast(0),
                        onSelect = { onSetLanguage(langs[it]) },
                        modifier = Modifier.testTag("settings_language_tabs"),
                    )
                }
            }

            // Body Goals & Cloud Sync
            item {
                KineticCard {
                    Text(strings.settingsBodyGoals, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    KineticOutlinedButton(
                        text = strings.settingsEditGoals,
                        leadingIcon = Icons.Rounded.Tune,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onEditBodyGoals,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    KineticOutlinedButton(
                        text = strings.settingsSyncNow,
                        leadingIcon = Icons.Rounded.CloudSync,
                        enabled = !syncBusy && repository != null,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                syncBusy = true
                                errorMsg = null
                                feedback = null
                                when (val r = repository?.syncNow(language.code)) {
                                    is ApiResult.Success -> feedback = strings.settingsSynced
                                    is ApiResult.Error -> errorMsg = r.message
                                    null -> {}
                                }
                                syncBusy = false
                            }
                        },
                    )
                }
            }

            // Sign Out & Delete Account
            item {
                KineticCard {
                    KineticOutlinedButton(
                        text = strings.settingsSignOut,
                        leadingIcon = Icons.Rounded.Logout,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onSignOut,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.danger.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, colors.danger.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDeleteConfirm = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.DeleteForever, null, tint = colors.danger, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.settingsDeleteAccount, style = MaterialTheme.typography.labelLarge, color = colors.danger)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.card,
            title = { Text(strings.settingsDeleteConfirmTitle, color = colors.ink) },
            text = { Text(strings.settingsDeleteConfirmBody, color = colors.inkSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount { err -> errorMsg = err }
                    },
                ) { Text(strings.settingsDeleteAccount, color = colors.danger, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }
}
