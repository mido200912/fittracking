package com.kinetic.app.v3.feature.today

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kinetic.app.data.local.entity.FoodLogEntity
import com.kinetic.app.v3.core.components.ChronographFuelDial
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticEmptyState
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.MacroProgressCapsule
import com.kinetic.app.v3.core.components.SectionHeader
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.TodaySnapshot
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
    repository: KineticRepository,
    refreshTick: Int,
    onOpenQuickLog: (mealSlot: String) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartWorkout: (playlistId: String) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<TodaySnapshot?>(null) }
    var localTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshTick, localTick) {
        snapshot = repository.loadTodaySnapshot()
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 12 -> strings.greetingMorning
        hour < 18 -> strings.greetingAfternoon
        else -> strings.greetingEvening
    }

    val snap = snapshot

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Executive Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = greeting,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted,
                    )
                    val athleteName = snap?.profile?.name?.takeIf { it.isNotBlank() } ?: strings.brandName
                    Text(
                        text = athleteName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderCircleAction(Icons.Rounded.CalendarMonth, onOpenCalendar)
                    HeaderCircleAction(Icons.Rounded.ShowChart, onOpenProgress)
                    HeaderCircleAction(Icons.Rounded.Settings, onOpenSettings)
                }
            }
        }

        // Streak + Goal Pill Strip
        if (snap != null) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${snap.streakDays} ${strings.streakSuffix}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                        }
                    }

                    val goalText = when (snap.profile.goal) {
                        "CUT" -> strings.onboardGoalCut
                        "BULK" -> strings.onboardGoalBulk
                        else -> strings.onboardGoalMaintain
                    }
                    KineticPillBadge(text = "$goalText · ${snap.profile.dailyCalories} ${strings.unitKcal}")
                }
            }

            // Hero Fuel Dial + Macro Capsules
            item {
                KineticCard {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ChronographFuelDial(
                            consumedKcal = snap.caloriesConsumed,
                            targetKcal = snap.profile.dailyCalories,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MacroProgressCapsule(
                            label = strings.protein,
                            currentG = snap.proteinConsumed,
                            targetG = snap.profile.dailyProteinG,
                            color = colors.protein,
                            unit = strings.unitG,
                            modifier = Modifier.weight(1f),
                        )
                        MacroProgressCapsule(
                            label = strings.carbs,
                            currentG = snap.carbsConsumed,
                            targetG = snap.profile.dailyCarbsG,
                            color = colors.carbs,
                            unit = strings.unitG,
                            modifier = Modifier.weight(1f),
                        )
                        MacroProgressCapsule(
                            label = strings.fat,
                            currentG = snap.fatConsumed,
                            targetG = snap.profile.dailyFatG,
                            color = colors.fat,
                            unit = strings.unitG,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    KineticPrimaryButton(
                        text = strings.quickMeal,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onOpenQuickLog("LUNCH") },
                    )
                }
            }

            // Hydration Strip
            item {
                val targetWater = snap.profile.dailyWaterMl.coerceAtLeast(1500)
                val waterProgress = (snap.waterMl.toFloat() / targetWater.toFloat()).coerceIn(0f, 1f)
                KineticCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.water.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.WaterDrop, null, tint = colors.water, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(strings.hydrationTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Text(
                                    "${snap.waterMl} / $targetWater ${strings.unitMl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.inkMuted,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WaterQuickButton("+250") {
                                scope.launch {
                                    repository.addWater(250)
                                    localTick++
                                }
                            }
                            WaterQuickButton("+500") {
                                scope.launch {
                                    repository.addWater(500)
                                    localTick++
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { waterProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = colors.water,
                        trackColor = colors.dialTrack,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }

            // Featured Next Workout Card
            if (snap.featuredPlaylist != null) {
                val featured = snap.featuredPlaylist
                item {
                    SectionHeader(title = strings.nextWorkout)
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.card,
                        border = BorderStroke(1.dp, colors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onStartWorkout(featured.id) },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp),
                        ) {
                            if (snap.featuredCoverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = snap.featuredCoverUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(colors.cardElevated),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Black.copy(alpha = 0.15f),
                                                Color.Black.copy(alpha = 0.78f),
                                            ),
                                        ),
                                    ),
                            )

                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${snap.featuredItemCount} ${strings.itemsCountSuffix}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = featured.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.accent,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = strings.startNow,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.onAccent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4 Meal Slot Bento Cards
            item {
                SectionHeader(title = strings.mealsToday)
                Spacer(modifier = Modifier.height(8.dp))
                val slots = listOf(
                    "BREAKFAST" to strings.mealBreakfast,
                    "LUNCH" to strings.mealLunch,
                    "DINNER" to strings.mealDinner,
                    "SNACK" to strings.mealSnack,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    slots.forEach { (slotKey, slotLabel) ->
                        val items = snap.foodLogs.filter { it.mealSlot.equals(slotKey, ignoreCase = true) }
                        MealSlotCard(
                            title = slotLabel,
                            items = items,
                            unitKcal = strings.unitKcal,
                            unitG = strings.unitG,
                            emptyHint = strings.noItemsLogged,
                            onAdd = { onOpenQuickLog(slotKey) },
                            onDelete = { id ->
                                scope.launch {
                                    repository.deleteFoodLog(id)
                                    localTick++
                                }
                            },
                        )
                    }
                }
            }

            // Today's Schedule Timeline
            item {
                SectionHeader(
                    title = strings.todaySchedule,
                    actionLabel = strings.openCalendar,
                    onAction = onOpenCalendar,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (snap.scheduleEvents.isEmpty()) {
                    KineticEmptyState(
                        icon = Icons.Rounded.CalendarMonth,
                        message = strings.emptyScheduleToday,
                    )
                } else {
                    KineticCard {
                        snap.scheduleEvents.forEachIndexed { idx, ev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            repository.toggleScheduleComplete(ev.id, !ev.completed)
                                            localTick++
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (ev.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (ev.completed) colors.success else colors.accent,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ev.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (ev.completed) colors.inkMuted else colors.ink,
                                        textDecoration = if (ev.completed) TextDecoration.LineThrough else TextDecoration.None,
                                    )
                                    Text(
                                        text = ev.eventType,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.inkMuted,
                                    )
                                }
                                KineticPillBadge(text = ev.scheduledTime, accent = !ev.completed)
                            }
                            if (idx < snap.scheduleEvents.lastIndex) {
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderCircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val colors = KineticTokens.colors
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.card)
            .border(1.dp, colors.hairline, CircleShape),
    ) {
        Icon(icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun WaterQuickButton(text: String, onClick: () -> Unit) {
    val colors = KineticTokens.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.water.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, colors.water.copy(alpha = 0.35f)),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = colors.water,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun MealSlotCard(
    title: String,
    items: List<FoodLogEntity>,
    unitKcal: String,
    unitG: String,
    emptyHint: String,
    onAdd: () -> Unit,
    onDelete: (String) -> Unit,
) {
    val colors = KineticTokens.colors
    val subtotalCal = items.sumOf { it.calories }
    val subtotalProt = items.sumOf { it.proteinG }.roundToInt()

    KineticCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                Text(
                    text = if (items.isEmpty()) emptyHint else "$subtotalCal $unitKcal · ${subtotalProt}$unitG P",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (items.isEmpty()) colors.inkMuted else colors.accent,
                )
            }
            IconButton(
                onClick = onAdd,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(18.dp))
            }
        }

        if (items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            items.forEach { log ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = log.foodName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${log.calories} $unitKcal · ${log.proteinG.roundToInt()}$unitG P · ${log.carbsG.roundToInt()}$unitG C · ${log.fatG.roundToInt()}$unitG F",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.inkMuted,
                        )
                    }
                    IconButton(onClick = { onDelete(log.id) }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}
