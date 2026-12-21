package com.kinetic.app.v3

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.kinetic.app.v3.core.theme.KineticTheme
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.AppSessionViewModel
import com.kinetic.app.v3.data.SessionRoute
import com.kinetic.app.v3.feature.auth.AuthScreen
import com.kinetic.app.v3.feature.auth.VerifyOtpScreen
import com.kinetic.app.v3.feature.calendar.CalendarScreen
import com.kinetic.app.v3.feature.coach.CoachScreen
import com.kinetic.app.v3.feature.dining.DiningScreen
import com.kinetic.app.v3.feature.library.ExerciseLibraryScreen
import com.kinetic.app.v3.feature.nutrition.QuickLogScreen
import com.kinetic.app.v3.feature.onboarding.OnboardingScreen
import com.kinetic.app.v3.feature.player.ActiveWorkoutScreen
import com.kinetic.app.v3.feature.playlists.PlaylistDetailScreen
import com.kinetic.app.v3.feature.playlists.PlaylistsScreen
import com.kinetic.app.v3.feature.progress.ProgressScreen
import com.kinetic.app.v3.feature.settings.SettingsScreen
import com.kinetic.app.v3.feature.today.TodayScreen

private sealed class MainOverlay {
    data object None : MainOverlay()
    data class QuickLog(val mealSlot: String) : MainOverlay()
    data class PlaylistDetail(val playlistId: String) : MainOverlay()
    data class ActiveWorkout(val playlistId: String) : MainOverlay()
    data object Calendar : MainOverlay()
    data object Progress : MainOverlay()
    data object Settings : MainOverlay()
}

@Composable
fun KineticAppRoot(sessionViewModel: AppSessionViewModel) {
    val state by sessionViewModel.state.collectAsState()

    KineticTheme(
        themeMode = state.themeMode,
        themePreset = state.themePreset,
        language = state.language,
    ) {
        Crossfade(targetState = state.route, label = "rootGate") { route ->
            when (route) {
                is SessionRoute.Auth -> AuthScreen(
                    state = state,
                    repository = sessionViewModel.repository,
                    onLogin = sessionViewModel::loginWithEmail,
                    onRegister = sessionViewModel::registerWithEmail,
                    onPrepareGoogleUrl = { sessionViewModel.prepareGoogleOAuthStartUrl() },
                    onToggleLanguage = sessionViewModel::setLanguage,
                    onToggleThemeMode = sessionViewModel::setThemeMode,
                    onClearError = sessionViewModel::clearMessages,
                )

                is SessionRoute.VerifyOtp -> VerifyOtpScreen(
                    email = route.email,
                    state = state,
                    onVerify = sessionViewModel::verifyOtpCode,
                    onResend = sessionViewModel::resendOtpCode,
                    onChangeEmail = sessionViewModel::cancelPendingOtp,
                )

                is SessionRoute.Onboarding -> OnboardingScreen(
                    repository = sessionViewModel.repository,
                    language = state.language,
                    editingFromSettings = route.editingFromSettings,
                    onCompleted = sessionViewModel::finishOnboarding,
                    onCancelEdit = if (route.editingFromSettings) {
                        { sessionViewModel.finishOnboarding() }
                    } else null,
                )

                is SessionRoute.Main -> MainShell(sessionViewModel = sessionViewModel)
            }
        }
    }
}

@Composable
private fun MainShell(sessionViewModel: AppSessionViewModel) {
    val state by sessionViewModel.state.collectAsState()
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings

    var currentTab by remember { mutableIntStateOf(0) } // 0=Today, 1=Plans, 2=Library, 3=Coach, 4=Dining
    var overlay by remember { mutableStateOf<MainOverlay>(MainOverlay.None) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Handle widget shortcut routes or incoming shared playlist deep links
    LaunchedEffect(state.pendingStartTab, state.pendingShareCode) {
        val pendingTab = sessionViewModel.consumePendingStartTab()
        when (pendingTab) {
            "calendar" -> overlay = MainOverlay.Calendar
            "quick_log" -> overlay = MainOverlay.QuickLog("LUNCH")
            "plans" -> currentTab = 1
        }
        if (!state.pendingShareCode.isNullOrBlank()) {
            currentTab = 1
            overlay = MainOverlay.None
        }
    }

    when (val ov = overlay) {
        is MainOverlay.QuickLog -> QuickLogScreen(
            repository = sessionViewModel.repository,
            language = state.language,
            initialMealSlot = ov.mealSlot,
            onBack = { overlay = MainOverlay.None },
            onLogged = { refreshTick++ },
        )

        is MainOverlay.PlaylistDetail -> PlaylistDetailScreen(
            playlistId = ov.playlistId,
            repository = sessionViewModel.repository,
            language = state.language,
            onBack = { overlay = MainOverlay.None },
            onStartWorkout = { pid -> overlay = MainOverlay.ActiveWorkout(pid) },
        )

        is MainOverlay.ActiveWorkout -> ActiveWorkoutScreen(
            playlistId = ov.playlistId,
            repository = sessionViewModel.repository,
            language = state.language,
            onBack = {
                refreshTick++
                overlay = MainOverlay.None
            },
        )

        is MainOverlay.Calendar -> CalendarScreen(
            repository = sessionViewModel.repository,
            language = state.language,
            onBack = { overlay = MainOverlay.None },
            onDataChanged = { refreshTick++ },
        )

        is MainOverlay.Progress -> ProgressScreen(
            repository = sessionViewModel.repository,
            onBack = { overlay = MainOverlay.None },
            onDataChanged = { refreshTick++ },
        )

        is MainOverlay.Settings -> SettingsScreen(
            userEmail = state.userEmail,
            themeMode = state.themeMode,
            themePreset = state.themePreset,
            language = state.language,
            repository = sessionViewModel.repository,
            onBack = { overlay = MainOverlay.None },
            onSetThemeMode = sessionViewModel::setThemeMode,
            onSetThemePreset = sessionViewModel::setThemePreset,
            onSetLanguage = sessionViewModel::setLanguage,
            onEditBodyGoals = {
                overlay = MainOverlay.None
                sessionViewModel.openOnboardingEditor()
            },
            onSignOut = sessionViewModel::signOut,
            onDeleteAccount = sessionViewModel::deleteAccount,
        )

        MainOverlay.None -> {
            val navItems = listOf(
                Triple(0, strings.navToday, Icons.Rounded.Home),
                Triple(1, strings.navPlans, Icons.Rounded.PlaylistPlay),
                Triple(2, strings.navLibrary, Icons.Rounded.FitnessCenter),
                Triple(3, strings.navCoach, Icons.Rounded.SportsGymnastics),
                Triple(4, strings.navDining, Icons.Rounded.Restaurant),
            )

            Scaffold(
                containerColor = colors.canvas,
                bottomBar = {
                    KineticBottomBar(
                        items = navItems,
                        selectedIndex = currentTab,
                        onSelect = { currentTab = it },
                    )
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                ) {
                    when (currentTab) {
                        0 -> TodayScreen(
                            repository = sessionViewModel.repository,
                            refreshTick = refreshTick,
                            onOpenQuickLog = { slot -> overlay = MainOverlay.QuickLog(slot) },
                            onOpenCalendar = { overlay = MainOverlay.Calendar },
                            onOpenProgress = { overlay = MainOverlay.Progress },
                            onOpenSettings = { overlay = MainOverlay.Settings },
                            onStartWorkout = { pid -> overlay = MainOverlay.ActiveWorkout(pid) },
                        )

                        1 -> PlaylistsScreen(
                            repository = sessionViewModel.repository,
                            refreshTick = refreshTick,
                            pendingShareCode = state.pendingShareCode,
                            onShareCodeConsumed = { sessionViewModel.consumePendingShareCode() },
                            onOpenPlaylist = { pid -> overlay = MainOverlay.PlaylistDetail(pid) },
                        )

                        2 -> ExerciseLibraryScreen(
                            repository = sessionViewModel.repository,
                            language = state.language,
                        )

                        3 -> CoachScreen(
                            repository = sessionViewModel.repository,
                            language = state.language,
                            messages = state.coachMessages,
                            busy = state.coachBusy,
                            errorMsg = state.coachError,
                            onSendMessage = { msg -> sessionViewModel.sendCoachMessage(msg, state.language.code) },
                            onNewChat = sessionViewModel::startNewCoachChat,
                            onWorkoutSaved = sessionViewModel::markCoachWorkoutSaved,
                            onMealPlanSaved = sessionViewModel::markCoachMealPlanSaved,
                            onMealLogged = sessionViewModel::markCoachMealLogged,
                            onRestaurantSaved = sessionViewModel::markCoachRestaurantSaved,
                            onOpenPlaylist = { pid -> overlay = MainOverlay.PlaylistDetail(pid) },
                            onStartWorkout = { pid -> overlay = MainOverlay.ActiveWorkout(pid) },
                            onDataChanged = { refreshTick++ },
                        )

                        else -> DiningScreen(
                            repository = sessionViewModel.repository,
                            language = state.language,
                            onDataChanged = { refreshTick++ },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KineticBottomBar(
    items: List<Triple<Int, String, ImageVector>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val colors = KineticTokens.colors
    Surface(
        color = colors.card,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = if (!colors.isDark) 6.dp else 0.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { (idx, label, icon) ->
                val active = idx == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(idx) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (active) colors.accentSoft else Color.Transparent)
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (active) colors.accent else colors.inkMuted,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) colors.accent else colors.inkMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
