package com.kinetic.app.v3.feature.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetic.app.data.local.entity.PlaylistEntity
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticSegmentedTabs
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.CoachAskResult
import com.kinetic.app.v3.data.CoachMealSuggestion
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.WeeklyCheckinResult
import kotlinx.coroutines.launch

@Composable
fun CoachScreen(
    repository: KineticRepository,
    language: AppLanguage,
    onOpenPlaylist: (String) -> Unit,
    onDataChanged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0=Workouts, 1=Meal Plan, 2=Meal Ideas, 3=Ask
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var successMsg by remember { mutableStateOf<String?>(null) }

    // Tab 0: Workout Builder
    var daysPerWeek by remember { mutableIntStateOf(4) }
    var equipChoice by remember { mutableStateOf("GYM") }
    var generatedWorkouts by remember { mutableStateOf<List<PlaylistEntity>>(emptyList()) }

    // Tab 1: Meal Plan Builder
    var dietChoice by remember { mutableStateOf("HIGH_PROTEIN") }
    var generatedMealPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var generatedMeals by remember { mutableStateOf<List<CoachMealSuggestion>>(emptyList()) }

    // Tab 2: Meal Search
    var mealQuery by remember { mutableStateOf("") }
    var searchedMeals by remember { mutableStateOf<List<CoachMealSuggestion>>(emptyList()) }

    // Tab 3: Ask Coach & Weekly Check-in
    var question by remember { mutableStateOf("") }
    var askResult by remember { mutableStateOf<CoachAskResult?>(null) }
    var checkinResult by remember { mutableStateOf<WeeklyCheckinResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        KineticTopBar(title = strings.coachTitle, subtitle = strings.coachSubtitle)

        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            KineticSegmentedTabs(
                options = listOf(
                    strings.coachTabWorkouts,
                    strings.coachTabMeals,
                    strings.coachTabSearch,
                    strings.coachTabAsk,
                ),
                selectedIndex = activeTab,
                onSelect = { activeTab = it; errorMsg = null; successMsg = null },
            )
            Spacer(modifier = Modifier.height(8.dp))
            KineticErrorBanner(message = errorMsg)
            KineticErrorBanner(message = successMsg, isSuccess = true)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (activeTab) {
                0 -> {
                    item {
                        KineticCard {
                            Text(strings.coachDaysLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(3, 4, 5, 6).forEach { d ->
                                    KineticChip(
                                        text = "${d}d",
                                        selected = daysPerWeek == d,
                                        onClick = { daysPerWeek = d },
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(strings.coachEquipmentLabel, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val opts = listOf(
                                    "GYM" to strings.coachGym,
                                    "DUMBBELL" to strings.coachHomeDumbbells,
                                    "BODY" to strings.coachBodyweight,
                                )
                                items(opts) { (k, label) ->
                                    KineticChip(text = label, selected = equipChoice == k, onClick = { equipChoice = k })
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            KineticPrimaryButton(
                                text = strings.coachBuildWorkout,
                                leadingIcon = Icons.Rounded.FitnessCenter,
                                loading = busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorMsg = null
                                        successMsg = null
                                        val eqList = when (equipChoice) {
                                            "DUMBBELL" -> listOf("dumbbell", "body only")
                                            "BODY" -> listOf("body only")
                                            else -> listOf("barbell", "dumbbell", "cable", "machine", "body only")
                                        }
                                        when (val r = repository.buildWorkoutProgram(daysPerWeek, eqList, language.code)) {
                                            is ApiResult.Success -> {
                                                generatedWorkouts = r.data
                                                onDataChanged()
                                            }
                                            is ApiResult.Error -> errorMsg = r.message
                                        }
                                        busy = false
                                    }
                                },
                            )
                        }
                    }

                    items(generatedWorkouts, key = { it.id }) { pl ->
                        KineticCard(onClick = { onOpenPlaylist(pl.id) }, accentBorder = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.title, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                                    if (pl.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(pl.description, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted, maxLines = 2)
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                KineticPillBadge(text = strings.coachOpenPlaylist, accent = true)
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        KineticCard {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val diets = listOf(
                                    "HIGH_PROTEIN" to strings.coachDietHighProtein,
                                    "BALANCED" to strings.coachDietBalanced,
                                    "LOW_CARB" to strings.coachDietLowCarb,
                                    "BUDGET_EGYPT" to strings.coachDietBudget,
                                )
                                items(diets) { (k, label) ->
                                    KineticChip(text = label, selected = dietChoice == k, onClick = { dietChoice = k })
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            KineticPrimaryButton(
                                text = strings.coachBuildMeals,
                                leadingIcon = Icons.Rounded.Restaurant,
                                loading = busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorMsg = null
                                        successMsg = null
                                        when (val r = repository.buildMealPlan(dietChoice, language.code)) {
                                            is ApiResult.Success -> {
                                                generatedMealPlaylist = r.data.first
                                                generatedMeals = r.data.second
                                                onDataChanged()
                                            }
                                            is ApiResult.Error -> errorMsg = r.message
                                        }
                                        busy = false
                                    }
                                },
                            )
                            generatedMealPlaylist?.let { pl ->
                                Spacer(modifier = Modifier.height(10.dp))
                                KineticOutlinedButton(
                                    text = "${strings.coachOpenPlaylist}: ${pl.title}",
                                    leadingIcon = Icons.Rounded.PlayArrow,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { onOpenPlaylist(pl.id) },
                                )
                            }
                        }
                    }

                    items(generatedMeals) { meal ->
                        CoachMealCard(
                            meal = meal,
                            unitKcal = strings.unitKcal,
                            unitG = strings.unitG,
                            logLabel = strings.coachLogThisMeal,
                            onLog = {
                                scope.launch {
                                    repository.logFood(
                                        meal.mealSlot, meal.title, 250.0,
                                        meal.calories, meal.proteinG.toDouble(),
                                        meal.carbsG.toDouble(), meal.fatG.toDouble(), false,
                                    )
                                    successMsg = "${strings.loggedSuccess}: ${meal.title}"
                                    onDataChanged()
                                }
                            },
                        )
                    }
                }

                2 -> {
                    item {
                        KineticCard {
                            KineticTextField(
                                value = mealQuery,
                                onValueChange = { mealQuery = it },
                                label = strings.coachTabSearch,
                                placeholder = strings.coachMealSearchHint,
                                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.inkMuted) },
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            KineticPrimaryButton(
                                text = strings.coachMealSearchBtn,
                                loading = busy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        errorMsg = null
                                        when (val r = repository.suggestMeals(mealQuery, dietChoice, language.code)) {
                                            is ApiResult.Success -> searchedMeals = r.data
                                            is ApiResult.Error -> errorMsg = r.message
                                        }
                                        busy = false
                                    }
                                },
                            )
                        }
                    }

                    items(searchedMeals) { meal ->
                        CoachMealCard(
                            meal = meal,
                            unitKcal = strings.unitKcal,
                            unitG = strings.unitG,
                            logLabel = strings.coachLogThisMeal,
                            onLog = {
                                scope.launch {
                                    repository.logFood(
                                        meal.mealSlot, meal.title, 250.0,
                                        meal.calories, meal.proteinG.toDouble(),
                                        meal.carbsG.toDouble(), meal.fatG.toDouble(), false,
                                    )
                                    successMsg = "${strings.loggedSuccess}: ${meal.title}"
                                    onDataChanged()
                                }
                            },
                        )
                    }
                }

                else -> {
                    item {
                        KineticCard {
                            KineticTextField(
                                value = question,
                                onValueChange = { question = it },
                                label = strings.coachTabAsk,
                                placeholder = strings.coachAskHint,
                                singleLine = false,
                                maxLines = 3,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KineticPrimaryButton(
                                    text = strings.coachAskBtn,
                                    leadingIcon = Icons.Rounded.Send,
                                    loading = busy,
                                    modifier = Modifier.weight(1.2f),
                                    onClick = {
                                        if (question.trim().length < 2) return@KineticPrimaryButton
                                        scope.launch {
                                            busy = true
                                            errorMsg = null
                                            when (val r = repository.askCoach(question, language.code)) {
                                                is ApiResult.Success -> askResult = r.data
                                                is ApiResult.Error -> errorMsg = r.message
                                            }
                                            busy = false
                                        }
                                    },
                                )
                                KineticOutlinedButton(
                                    text = strings.coachWeeklyReview,
                                    leadingIcon = Icons.Rounded.TrendingUp,
                                    enabled = !busy,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            errorMsg = null
                                            when (val r = repository.runWeeklyCheckin(language.code)) {
                                                is ApiResult.Success -> checkinResult = r.data
                                                is ApiResult.Error -> errorMsg = r.message
                                            }
                                            busy = false
                                        }
                                    },
                                )
                            }
                        }
                    }

                    askResult?.let { res ->
                        item {
                            KineticCard(accentBorder = true) {
                                Text(res.summary, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
                                if (res.cards.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        res.cards.forEach { c ->
                                            KineticCard(elevated = true, contentPadding = PaddingValues(12.dp)) {
                                                KineticPillBadge(text = c.type, accent = true)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(c.title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                                if (c.subtitle.isNotBlank()) {
                                                    Text(c.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    checkinResult?.let { chk ->
                        item {
                            KineticCard(accentBorder = true) {
                                Text(strings.coachWeeklyReview, style = MaterialTheme.typography.titleMedium, color = colors.accent, fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(chk.summary, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
                                Spacer(modifier = Modifier.height(8.dp))
                                KineticPillBadge(
                                    text = "${chk.suggestedCalories} ${strings.unitKcal} (${if (chk.calorieDelta >= 0) "+" else ""}${chk.calorieDelta})",
                                    accent = true,
                                )
                                chk.actionItems.forEach { act ->
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("• $act", style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachMealCard(
    meal: CoachMealSuggestion,
    unitKcal: String,
    unitG: String,
    logLabel: String,
    onLog: () -> Unit,
) {
    val colors = KineticTokens.colors
    KineticCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KineticPillBadge(text = "${meal.mealSlot} · ${meal.scheduledTime}", accent = true)
            KineticPillBadge(text = "${meal.calories} $unitKcal · ${meal.proteinG}$unitG P")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(meal.title, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
        if (meal.ingredients.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = meal.ingredients.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkMuted,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        KineticOutlinedButton(
            text = logLabel,
            leadingIcon = Icons.Rounded.Add,
            modifier = Modifier.fillMaxWidth(),
            onClick = onLog,
        )
    }
}
