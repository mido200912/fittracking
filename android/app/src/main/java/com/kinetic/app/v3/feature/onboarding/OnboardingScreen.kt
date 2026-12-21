package com.kinetic.app.v3.feature.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetic.app.domain.MacroCalculator
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * 3-Step Guided Onboarding & Body Goals Wizard with LIVE instant macro recalculation.
 * Every adjustment to Weight, Height, Age, Gender, Activity, or Goal immediately recomputes
 * BMR, TDEE, Calories, Protein, Carbs, Fat, and Water on the pinned live telemetry card.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    repository: KineticRepository?,
    language: AppLanguage,
    editingFromSettings: Boolean,
    onCompleted: () -> Unit,
    onCancelEdit: (() -> Unit)? = null,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(1) } // 1..3
    var name by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(MacroCalculator.Gender.MALE) }
    var age by remember { mutableIntStateOf(26) }
    var weightKg by remember { mutableDoubleStateOf(78.0) }
    var heightCm by remember { mutableDoubleStateOf(176.0) }
    var activity by remember { mutableStateOf(MacroCalculator.ActivityLevel.MODERATE) }
    var goal by remember { mutableStateOf(MacroCalculator.Goal.CUT) }
    var selectedInjuries by remember { mutableStateOf(setOf<String>()) }
    var selectedAllergies by remember { mutableStateOf(setOf<String>()) }
    var saving by remember { mutableStateOf(false) }

    // Pre-populate if editing from Settings
    LaunchedEffect(editingFromSettings) {
        if (repository != null) {
            val existing = repository.getOrDefaultProfile()
            if (existing.name.isNotBlank()) name = existing.name
            if (existing.weightKg >= 35.0) weightKg = existing.weightKg
            if (existing.heightCm >= 120.0) heightCm = existing.heightCm
            val yr = Calendar.getInstance().get(Calendar.YEAR)
            val parsedAge = (yr - existing.birthYear).coerceIn(14, 80)
            if (existing.birthYear > 1935) age = parsedAge
            runCatching { gender = MacroCalculator.Gender.valueOf(existing.gender) }
            runCatching { activity = MacroCalculator.ActivityLevel.valueOf(existing.activityLevel) }
            runCatching { goal = MacroCalculator.Goal.valueOf(existing.goal) }
            if (existing.injuriesCsv.isNotBlank()) {
                selectedInjuries = existing.injuriesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
            }
            if (existing.allergiesCsv.isNotBlank()) {
                selectedAllergies = existing.allergiesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
            }
        }
    }

    // Reactive live targets recomputed synchronously on EVERY input change!
    val targets = remember(gender, age, weightKg, heightCm, activity, goal) {
        MacroCalculator.calculate(gender, age, weightKg, heightCm, activity, goal)
    }
    val bmi = remember(weightKg, heightCm) {
        val hM = (heightCm / 100.0).coerceAtLeast(1.0)
        weightKg / (hM * hM)
    }

    val injuryCatalog = remember(language) {
        if (language == AppLanguage.AR) {
            listOf("KNEE" to "الركبة", "LOWER_BACK" to "أسفل الظهر", "SHOULDER" to "الكتف", "WRIST" to "الرسغ", "NECK" to "الرقبة", "ANKLE" to "الكاحل")
        } else {
            listOf("KNEE" to "Knee", "LOWER_BACK" to "Lower Back", "SHOULDER" to "Shoulder", "WRIST" to "Wrist", "NECK" to "Neck", "ANKLE" to "Ankle")
        }
    }
    val allergyCatalog = remember(language) {
        if (language == AppLanguage.AR) {
            listOf("DAIRY" to "ألبان", "GLUTEN" to "جلوتين", "NUTS" to "مكسرات", "EGGS" to "بيض", "SHELLFISH" to "محار", "SOY" to "صويا", "FISH" to "أسماك")
        } else {
            listOf("DAIRY" to "Dairy", "GLUTEN" to "Gluten", "NUTS" to "Nuts", "EGGS" to "Eggs", "SHELLFISH" to "Shellfish", "SOY" to "Soy", "FISH" to "Fish")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Step header & progress bar
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${strings.onboardStepOf} $step / 3",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accent,
                )
                if (editingFromSettings && onCancelEdit != null) {
                    Text(
                        text = strings.cancelAction,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted,
                        modifier = Modifier
                            .clickable(onClick = onCancelEdit)
                            .padding(6.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { step / 3f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = colors.accent,
                trackColor = colors.dialTrack,
                strokeCap = StrokeCap.Round,
            )
        }

        // Pinned LIVE Macro Telemetry Card (updates instantaneously across ALL steps!)
        KineticCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            accentBorder = true,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = strings.onboardLiveTargets,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                )
                KineticPillBadge(
                    text = "${strings.onboardBmi} ${String.format("%.1f", bmi)}",
                    accent = true,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text(
                        text = "${targets.calories}",
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.ink,
                        modifier = Modifier.testTag("live_calories_value"),
                    )
                    Text(
                        text = "${strings.unitKcal} / day · TDEE ${targets.tdee}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.inkMuted,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiveMacroStat(
                        label = strings.protein,
                        value = "${targets.proteinG}${strings.unitG}",
                        tone = colors.protein,
                        tag = "live_protein_value",
                    )
                    LiveMacroStat(
                        label = strings.carbs,
                        value = "${targets.carbsG}${strings.unitG}",
                        tone = colors.carbs,
                        tag = "live_carbs_value",
                    )
                    LiveMacroStat(
                        label = strings.fat,
                        value = "${targets.fatG}${strings.unitG}",
                        tone = colors.fat,
                        tag = "live_fat_value",
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Scrollable step body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            AnimatedContent(targetState = step, label = "onboardStep") { activeStep ->
                when (activeStep) {
                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(strings.onboardBodyTitle, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                            Text(strings.onboardBodySubtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)

                            KineticTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = strings.authNameLabel,
                            )

                            // Gender selector
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GenderCard(
                                    label = strings.onboardGenderMale,
                                    selected = gender == MacroCalculator.Gender.MALE,
                                    isMale = true,
                                    onClick = { gender = MacroCalculator.Gender.MALE },
                                    modifier = Modifier.weight(1f).testTag("gender_male_card"),
                                )
                                GenderCard(
                                    label = strings.onboardGenderFemale,
                                    selected = gender == MacroCalculator.Gender.FEMALE,
                                    isMale = false,
                                    onClick = { gender = MacroCalculator.Gender.FEMALE },
                                    modifier = Modifier.weight(1f).testTag("gender_female_card"),
                                )
                            }

                            // Weight Slider + Precision +/- steppers
                            MetricSliderCard(
                                label = strings.onboardWeight,
                                valueDisplay = "${weightKg.roundToInt()} ${strings.unitKg}",
                                value = weightKg.toFloat(),
                                range = 40f..160f,
                                onValueChange = { weightKg = it.roundToInt().toDouble() },
                                onDecrement = { weightKg = (weightKg - 1.0).coerceAtLeast(40.0) },
                                onIncrement = { weightKg = (weightKg + 1.0).coerceAtMost(160.0) },
                                minusTag = "weight_minus_btn",
                                plusTag = "weight_plus_btn",
                            )

                            // Height Slider + Precision +/- steppers
                            MetricSliderCard(
                                label = strings.onboardHeight,
                                valueDisplay = "${heightCm.roundToInt()} ${strings.unitCm}",
                                value = heightCm.toFloat(),
                                range = 140f..215f,
                                onValueChange = { heightCm = it.roundToInt().toDouble() },
                                onDecrement = { heightCm = (heightCm - 1.0).coerceAtLeast(140.0) },
                                onIncrement = { heightCm = (heightCm + 1.0).coerceAtMost(215.0) },
                                minusTag = "height_minus_btn",
                                plusTag = "height_plus_btn",
                            )

                            // Age Slider + Precision +/- steppers
                            MetricSliderCard(
                                label = strings.onboardAge,
                                valueDisplay = "$age ${strings.unitYr}",
                                value = age.toFloat(),
                                range = 15f..75f,
                                onValueChange = { age = it.roundToInt() },
                                onDecrement = { age = (age - 1).coerceAtLeast(15) },
                                onIncrement = { age = (age + 1).coerceAtMost(75) },
                                minusTag = "age_minus_btn",
                                plusTag = "age_plus_btn",
                            )
                        }
                    }

                    2 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(strings.onboardGoalTitle, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                            Text(strings.onboardGoalSubtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)

                            GoalChoiceCard(
                                title = strings.onboardGoalCut,
                                subtitle = strings.onboardGoalCutDesc,
                                selected = goal == MacroCalculator.Goal.CUT,
                                onClick = { goal = MacroCalculator.Goal.CUT },
                                modifier = Modifier.testTag("goal_cut_card"),
                            )
                            GoalChoiceCard(
                                title = strings.onboardGoalMaintain,
                                subtitle = strings.onboardGoalMaintainDesc,
                                selected = goal == MacroCalculator.Goal.MAINTAIN,
                                onClick = { goal = MacroCalculator.Goal.MAINTAIN },
                                modifier = Modifier.testTag("goal_maintain_card"),
                            )
                            GoalChoiceCard(
                                title = strings.onboardGoalBulk,
                                subtitle = strings.onboardGoalBulkDesc,
                                selected = goal == MacroCalculator.Goal.BULK,
                                onClick = { goal = MacroCalculator.Goal.BULK },
                                modifier = Modifier.testTag("goal_bulk_card"),
                            )

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(strings.onboardActivityTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(
                                    MacroCalculator.ActivityLevel.SEDENTARY to strings.onboardActSedentary,
                                    MacroCalculator.ActivityLevel.LIGHT to strings.onboardActLight,
                                    MacroCalculator.ActivityLevel.MODERATE to strings.onboardActModerate,
                                    MacroCalculator.ActivityLevel.ACTIVE to strings.onboardActActive,
                                    MacroCalculator.ActivityLevel.ATHLETE to strings.onboardActAthlete,
                                ).forEach { (lvl, label) ->
                                    KineticChip(
                                        text = label,
                                        selected = activity == lvl,
                                        onClick = { activity = lvl },
                                        modifier = Modifier.testTag("activity_${lvl.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(strings.onboardSafetyTitle, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                            Text(strings.onboardSafetySubtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkMuted)

                            KineticCard {
                                Text(strings.onboardInjuries, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    injuryCatalog.forEach { (key, label) ->
                                        val isOn = selectedInjuries.contains(key)
                                        KineticChip(
                                            text = label,
                                            selected = isOn,
                                            onClick = {
                                                selectedInjuries = if (isOn) selectedInjuries - key else selectedInjuries + key
                                            },
                                        )
                                    }
                                }
                            }

                            KineticCard {
                                Text(strings.onboardAllergies, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Spacer(modifier = Modifier.height(10.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    allergyCatalog.forEach { (key, label) ->
                                        val isOn = selectedAllergies.contains(key)
                                        KineticChip(
                                            text = label,
                                            selected = isOn,
                                            onClick = {
                                                selectedAllergies = if (isOn) selectedAllergies - key else selectedAllergies + key
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // Bottom wizard controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.canvas)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (step > 1) {
                KineticOutlinedButton(
                    text = strings.onboardBack,
                    onClick = { step-- },
                    modifier = Modifier.weight(1f),
                )
            }
            KineticPrimaryButton(
                text = if (step < 3) strings.onboardNext else strings.onboardFinish,
                loading = saving,
                modifier = Modifier
                    .weight(if (step > 1) 1.6f else 1f)
                    .testTag("onboard_next_btn"),
                onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        scope.launch {
                            saving = true
                            repository?.saveOnboardingProfile(
                                name = name,
                                gender = gender,
                                age = age,
                                weightKg = weightKg,
                                heightCm = heightCm,
                                activity = activity,
                                goal = goal,
                                injuries = selectedInjuries,
                                allergies = selectedAllergies,
                                languageCode = language.code,
                            )
                            saving = false
                            onCompleted()
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun LiveMacroStat(
    label: String,
    value: String,
    tone: androidx.compose.ui.graphics.Color,
    tag: String,
) {
    val colors = KineticTokens.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = tone,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun GenderCard(
    label: String,
    selected: Boolean,
    isMale: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KineticTokens.colors
    Surface(
        modifier = modifier
            .height(60.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.accentSoft else colors.card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.hairline),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isMale) Icons.Rounded.Male else Icons.Rounded.Female,
                contentDescription = null,
                tint = if (selected) colors.accent else colors.inkMuted,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) colors.accent else colors.ink,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun MetricSliderCard(
    label: String,
    valueDisplay: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    minusTag: String,
    plusTag: String,
) {
    val colors = KineticTokens.colors
    KineticCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onDecrement,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                        .border(1.dp, colors.hairline, CircleShape)
                        .testTag(minusTag),
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                }
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.accent,
                    fontWeight = FontWeight.ExtraBold,
                )
                IconButton(
                    onClick = onIncrement,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.cardElevated)
                        .border(1.dp, colors.hairline, CircleShape)
                        .testTag(plusTag),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.ink, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.dialTrack,
            ),
        )
    }
}

@Composable
private fun GoalChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KineticTokens.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) colors.accentSoft else colors.card,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.accent else colors.hairline),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) colors.accent else colors.ink,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.inkSecondary,
            )
        }
    }
}
