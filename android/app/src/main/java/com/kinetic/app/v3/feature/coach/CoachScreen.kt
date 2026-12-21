package com.kinetic.app.v3.feature.coach

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.CoachChatMessage
import com.kinetic.app.v3.data.CoachMealPlanAction
import com.kinetic.app.v3.data.CoachWorkoutAction
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.RestaurantSpot
import com.kinetic.app.v3.data.TodaySnapshot
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * ChatGPT-style Personal Coach with full live user data import (weight, goal, calories, protein,
 * today's meals, water, injuries, allergies, saved playlists) and one-tap real actions inside chat.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen(
    repository: KineticRepository?,
    language: AppLanguage,
    messages: List<CoachChatMessage>,
    busy: Boolean,
    errorMsg: String?,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onWorkoutSaved: (messageId: String, playlistId: String) -> Unit,
    onMealPlanSaved: (messageId: String, playlistId: String) -> Unit,
    onMealLogged: (messageId: String, mealTitle: String) -> Unit,
    onRestaurantSaved: (messageId: String, restaurantName: String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onStartWorkout: (String) -> Unit,
    onDataChanged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var todaySnapshot by remember { mutableStateOf<TodaySnapshot?>(null) }
    var showContextDrawer by remember { mutableStateOf(false) }

    LaunchedEffect(messages.size) {
        if (repository != null) {
            todaySnapshot = repository.loadTodaySnapshot()
        }
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size + if (busy) 1 else 0)
        }
    }

    val snap = todaySnapshot
    val remainingCal = snap?.let { (it.profile.dailyCalories - it.caloriesConsumed).coerceAtLeast(0) }
    val remainingProt = snap?.let { (it.profile.dailyProteinG - it.proteinConsumed).coerceAtLeast(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .imePadding(),
    ) {
        // Minimal ChatGPT-style Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SportsGymnastics,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = strings.coachTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                        fontWeight = FontWeight.Bold,
                    )
                    // Tappable Live Data Sync Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .testTag("coach_context_toggle")
                            .clickable { showContextDrawer = !showContextDrawer },
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.success),
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (snap != null) {
                                "${snap.profile.weightKg.roundToInt()} ${strings.unitKg} · $remainingCal ${strings.unitKcal} · ${remainingProt}${strings.unitG} P"
                            } else {
                                strings.coachContextSynced
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = if (showContextDrawer) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.card)
                    .border(1.dp, colors.hairline, CircleShape)
                    .testTag("coach_new_chat_btn"),
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = strings.coachNewChat, tint = colors.ink, modifier = Modifier.size(20.dp))
            }
        }

        // Expandable Live Imported Data Card (transparency into exact user data sent to Coach)
        AnimatedVisibility(visible = showContextDrawer && snap != null) {
            snap?.let { s ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.coachImportedDataTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            KineticPillBadge(text = "${s.profile.weightKg.roundToInt()} ${strings.unitKg} / ${s.profile.heightCm.roundToInt()} ${strings.unitCm}")
                            KineticPillBadge(text = s.profile.goal)
                            KineticPillBadge(text = "${s.caloriesConsumed}/${s.profile.dailyCalories} ${strings.unitKcal}", accent = true)
                            KineticPillBadge(text = "${s.proteinConsumed}/${s.profile.dailyProteinG}${strings.unitG} P", color = colors.protein)
                            KineticPillBadge(text = "${s.waterMl} ${strings.unitMl}", color = colors.water)
                            if (s.profile.injuriesCsv.isNotBlank()) {
                                KineticPillBadge(text = "Avoid: ${s.profile.injuriesCsv}", color = colors.warning)
                            }
                            if (s.profile.allergiesCsv.isNotBlank()) {
                                KineticPillBadge(text = "No: ${s.profile.allergiesCsv}", color = colors.danger)
                            }
                        }
                    }
                }
            }
        }

        // Main Chat Canvas
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("coach_chat_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (messages.isEmpty() && !busy) {
                item {
                    ChatWelcomeCanvas(
                        athleteName = snap?.profile?.name?.takeIf { it.isNotBlank() },
                        onPickStarter = { prompt -> onSendMessage(prompt) },
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    if (msg.isUser) {
                        UserChatBubble(text = msg.text)
                    } else {
                        AssistantChatBlock(
                            msg = msg,
                            onSaveAndOpenWorkout = { action ->
                                scope.launch {
                                    val pid = msg.savedWorkoutPlaylistId
                                        ?: repository?.saveCoachWorkoutPlaylist(action)?.id
                                    if (pid != null) {
                                        onWorkoutSaved(msg.id, pid)
                                        onDataChanged()
                                        onOpenPlaylist(pid)
                                    }
                                }
                            },
                            onStartWorkoutAction = { action ->
                                scope.launch {
                                    val pid = msg.savedWorkoutPlaylistId
                                        ?: repository?.saveCoachWorkoutPlaylist(action)?.id
                                    if (pid != null) {
                                        onWorkoutSaved(msg.id, pid)
                                        onDataChanged()
                                        onStartWorkout(pid)
                                    }
                                }
                            },
                            onLogMeal = { meal ->
                                scope.launch {
                                    repository?.logFood(
                                        meal.mealSlot, meal.title, 250.0,
                                        meal.calories, meal.proteinG.toDouble(),
                                        meal.carbsG.toDouble(), meal.fatG.toDouble(), false,
                                    )
                                    onMealLogged(msg.id, meal.title)
                                    onDataChanged()
                                }
                            },
                            onSaveMealPlan = { plan ->
                                scope.launch {
                                    val pid = msg.savedMealPlaylistId
                                        ?: repository?.saveCoachMealPlanPlaylist(plan)?.id
                                    if (pid != null) {
                                        onMealPlanSaved(msg.id, pid)
                                        onDataChanged()
                                        onOpenPlaylist(pid)
                                    }
                                }
                            },
                            onSaveRestaurant = { spot ->
                                scope.launch {
                                    repository?.saveRestaurantToPlaylist(spot, language.code)
                                    onRestaurantSaved(msg.id, spot.name)
                                    onDataChanged()
                                }
                            },
                            onLogRestaurant = { spot ->
                                scope.launch {
                                    repository?.logFood(
                                        "LUNCH",
                                        "${spot.name} — ${spot.recommendedOrder}",
                                        300.0,
                                        spot.estimatedCalories,
                                        spot.estimatedProteinG.toDouble(),
                                        40.0,
                                        14.0,
                                        true,
                                    )
                                    onMealLogged(msg.id, spot.name)
                                    onDataChanged()
                                }
                            },
                            onOpenMaps = { url ->
                                if (url.isNotBlank()) {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }
                            },
                            onTapFollowUp = { prompt -> onSendMessage(prompt) },
                        )
                    }
                }
            }

            if (busy) {
                item {
                    TypingIndicatorRow(label = strings.coachThinking)
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                item {
                    KineticErrorBanner(message = errorMsg)
                }
            }
        }

        // Sticky ChatGPT-style Bottom Composer
        Surface(
            color = colors.canvas,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.hairline),
                shadowElevation = if (!colors.isDark) 2.dp else 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp),
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = strings.coachInputHint,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.inkMuted,
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
                            cursorBrush = SolidColor(colors.accent),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("coach_chat_input"),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val canSend = inputText.trim().isNotEmpty() && !busy
                    IconButton(
                        onClick = {
                            if (canSend) {
                                val toSend = inputText.trim()
                                inputText = ""
                                onSendMessage(toSend)
                            }
                        },
                        enabled = canSend,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.accent else colors.cardElevated)
                            .testTag("coach_send_btn"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = strings.coachAskBtn,
                            tint = if (canSend) colors.onAccent else colors.inkMuted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatWelcomeCanvas(
    athleteName: String?,
    onPickStarter: (String) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsGymnastics,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (!athleteName.isNullOrBlank()) {
                "${if (strings.language == AppLanguage.AR) "أهلاً" else "Hi"} $athleteName"
            } else {
                strings.coachTitle
            },
            style = MaterialTheme.typography.headlineMedium,
            color = colors.ink,
            fontWeight = FontWeight.ExtraBold,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = strings.coachWelcomeQuestion,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkMuted,
        )

        Spacer(modifier = Modifier.height(22.dp))

        val starters = listOf(
            Icons.Rounded.FitnessCenter to strings.coachStarterWorkout,
            Icons.Rounded.Restaurant to strings.coachStarterMeals,
            Icons.Rounded.Storefront to strings.coachStarterDining,
            Icons.Rounded.TrendingUp to strings.coachStarterReview,
        )

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            starters.forEachIndexed { idx, (icon, prompt) ->
                StarterPromptTile(
                    icon = icon,
                    text = prompt,
                    onClick = { onPickStarter(prompt) },
                    modifier = Modifier.testTag("coach_starter_$idx"),
                )
            }
        }
    }
}

@Composable
private fun StarterPromptTile(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KineticTokens.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.hairline),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UserChatBubble(text: String) {
    val colors = KineticTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = colors.accent,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onAccent,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantChatBlock(
    msg: CoachChatMessage,
    onSaveAndOpenWorkout: (CoachWorkoutAction) -> Unit,
    onStartWorkoutAction: (CoachWorkoutAction) -> Unit,
    onLogMeal: (com.kinetic.app.v3.data.CoachMealSuggestion) -> Unit,
    onSaveMealPlan: (CoachMealPlanAction) -> Unit,
    onSaveRestaurant: (RestaurantSpot) -> Unit,
    onLogRestaurant: (RestaurantSpot) -> Unit,
    onOpenMaps: (String) -> Unit,
    onTapFollowUp: (String) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsGymnastics,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                FormattedCoachText(text = msg.text)
            }
        }

        // Embedded Interactive Workout Playlist Card
        msg.workoutPlaylist?.let { wp ->
            val saved = msg.savedWorkoutPlaylistId != null
            KineticCard(accentBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wp.title, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                        if (wp.description.isNotBlank()) {
                            Text(wp.description, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                        }
                    }
                    KineticPillBadge(text = "${wp.exercises.size} ${strings.itemsCountSuffix}", accent = true)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    wp.exercises.forEachIndexed { idx, ex ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (ex.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ex.imageUrl,
                                    contentDescription = ex.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.cardElevated),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${ex.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${ex.sets} × ${ex.repsRange} · ${ex.restSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KineticPrimaryButton(
                        text = if (saved) strings.coachOpenPlaylist else strings.coachSaveAndOpen,
                        leadingIcon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                        modifier = Modifier.weight(1.2f),
                        onClick = { onSaveAndOpenWorkout(wp) },
                    )
                    KineticOutlinedButton(
                        text = strings.startNow,
                        leadingIcon = Icons.Rounded.PlayArrow,
                        modifier = Modifier.weight(0.9f),
                        onClick = { onStartWorkoutAction(wp) },
                    )
                }
            }
        }

        // Embedded Interactive Meal Plan Card
        msg.mealPlan?.let { mp ->
            val savedPlan = msg.savedMealPlaylistId != null
            KineticCard(accentBorder = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mp.title, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val totalCal = mp.meals.sumOf { it.calories }
                    val totalP = mp.meals.sumOf { it.proteinG }
                    KineticPillBadge(text = "$totalCal ${strings.unitKcal} · ${totalP}${strings.unitG} P", accent = true)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mp.meals.forEach { meal ->
                        val isLogged = msg.loggedMealTitles.contains(meal.title)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.cardElevated,
                            border = BorderStroke(1.dp, colors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    KineticPillBadge(text = "${meal.mealSlot} · ${meal.scheduledTime}")
                                    Text(
                                        text = "${meal.calories} ${strings.unitKcal} · ${meal.proteinG}${strings.unitG} P",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accent,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(meal.title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                if (meal.ingredients.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = meal.ingredients.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkMuted,
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                KineticOutlinedButton(
                                    text = if (isLogged) strings.loggedSuccess else strings.coachLogThisMeal,
                                    leadingIcon = if (isLogged) Icons.Rounded.Check else Icons.Rounded.Add,
                                    enabled = !isLogged,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onLogMeal(meal) },
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                KineticPrimaryButton(
                    text = if (savedPlan) strings.coachOpenPlaylist else strings.coachSaveMealPlan,
                    leadingIcon = if (savedPlan) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onSaveMealPlan(mp) },
                )
            }
        }

        // Embedded Interactive Restaurant Recommendations
        if (msg.restaurants.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                msg.restaurants.forEach { spot ->
                    val isSaved = msg.savedRestaurantNames.contains(spot.name)
                    val isLogged = msg.loggedMealTitles.contains(spot.name)
                    KineticCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spot.name, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                                if (spot.area.isNotBlank()) {
                                    Text(spot.area, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                }
                            }
                            KineticPillBadge(
                                text = "${spot.estimatedCalories} ${strings.unitKcal} · ${spot.estimatedProteinG}${strings.unitG} P",
                                accent = true,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(spot.recommendedOrder, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KineticOutlinedButton(
                                text = if (isSaved) strings.coachSavedLabel else strings.diningSaveSpot,
                                leadingIcon = if (isSaved) Icons.Rounded.Check else Icons.Rounded.BookmarkAdd,
                                enabled = !isSaved,
                                modifier = Modifier.weight(1.1f),
                                onClick = { onSaveRestaurant(spot) },
                            )
                            KineticOutlinedButton(
                                text = if (isLogged) strings.loggedSuccess else strings.coachLogThisMeal,
                                leadingIcon = if (isLogged) Icons.Rounded.Check else Icons.Rounded.Add,
                                enabled = !isLogged,
                                modifier = Modifier.weight(0.9f),
                                onClick = { onLogRestaurant(spot) },
                            )
                            if (spot.mapsUrl.isNotBlank()) {
                                IconButton(
                                    onClick = { onOpenMaps(spot.mapsUrl) },
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(colors.cardElevated)
                                        .border(1.dp, colors.hairline, RoundedCornerShape(16.dp)),
                                ) {
                                    Icon(Icons.Rounded.Map, contentDescription = strings.diningOpenMaps, tint = colors.accent)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Suggested Next Follow-Up Chips (ChatGPT style)
        if (msg.followUps.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 38.dp),
            ) {
                msg.followUps.forEach { suggestion ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier.clickable { onTapFollowUp(suggestion) },
                    ) {
                        Text(
                            text = suggestion,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Renders bold **segments** and clean bullet points cleanly inside Coach replies. */
@Composable
private fun FormattedCoachText(text: String) {
    val colors = KineticTokens.colors
    val styled = remember(text, colors.ink) {
        buildAnnotatedString {
            val parts = text.split("**")
            parts.forEachIndexed { idx, chunk ->
                if (idx % 2 == 1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = colors.ink)) {
                        append(chunk)
                    }
                } else {
                    append(chunk)
                }
            }
        }
    }
    Text(
        text = styled,
        style = MaterialTheme.typography.bodyLarge,
        color = colors.ink,
    )
}

@Composable
private fun TypingIndicatorRow(label: String) {
    val colors = KineticTokens.colors
    val transition = rememberInfiniteTransition(label = "typing")
    val a1 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "d1",
    )
    val a2 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, delayMillis = 160), RepeatMode.Reverse),
        label = "d2",
    )
    val a3 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, delayMillis = 320), RepeatMode.Reverse),
        label = "d3",
    )

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.SportsGymnastics, null, tint = colors.accent, modifier = Modifier.size(16.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            listOf(a1, a2, a3).forEach { alpha ->
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(alpha)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
        }
    }
}
