package com.kinetic.app.v3.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kinetic.app.data.local.DateUtils
import com.kinetic.app.v3.core.components.DailyCaloriesBar
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticEmptyState
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.components.SectionHeader
import com.kinetic.app.v3.core.components.WeeklyCaloriesBarChart
import com.kinetic.app.v3.core.components.WeightChartPoint
import com.kinetic.app.v3.core.components.WeightTrendChart
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.ProgressSnapshot
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(
    repository: KineticRepository,
    onBack: () -> Unit,
    onDataChanged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var snapshot by remember { mutableStateOf<ProgressSnapshot?>(null) }
    var localTick by remember { mutableIntStateOf(0) }
    var showLogWeight by remember { mutableStateOf(false) }
    var weightInput by remember { mutableStateOf("") }

    LaunchedEffect(localTick) {
        snapshot = repository.loadProgressSnapshot()
        if (weightInput.isEmpty()) {
            snapshot?.profile?.weightKg?.takeIf { it > 0 }?.let {
                weightInput = String.format("%.1f", it)
            }
        }
    }

    val snap = snapshot

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(title = strings.progressTitle, onBack = onBack)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (snap != null) {
                val orderedAsc = snap.metrics.reversed()
                val deltaKg = if (orderedAsc.size >= 2) {
                    orderedAsc.last().weightKg - orderedAsc.first().weightKg
                } else 0.0

                // KPI Strip
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KpiMiniCard(
                            label = strings.weightChangeLabel,
                            value = "${if (deltaKg >= 0) "+" else ""}${String.format("%.1f", deltaKg)} ${strings.unitKg}",
                            modifier = Modifier.weight(1f),
                        )
                        KpiMiniCard(
                            label = strings.workoutsDoneLabel,
                            value = snap.workoutsCount.toString(),
                            modifier = Modifier.weight(1f),
                        )
                        KpiMiniCard(
                            label = strings.totalVolumeLabel,
                            value = "${snap.totalVolumeKg.roundToInt()} ${strings.unitKg}",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Weight Trend Chart
                item {
                    KineticCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.weightTrendTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                            TextButton(onClick = { showLogWeight = true }) {
                                Text("+ ${strings.logWeightCta}", color = colors.accent, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (orderedAsc.isEmpty()) {
                            KineticEmptyState(icon = Icons.Rounded.ShowChart, message = strings.noWeightLogs)
                        } else {
                            WeightTrendChart(
                                points = orderedAsc.takeLast(14).map {
                                    WeightChartPoint(DateUtils.shortDateLabel(it.logDate), it.weightKg.toFloat())
                                },
                            )
                        }
                    }
                }

                // 7-Day Calories Bar Chart
                item {
                    KineticCard {
                        Text(strings.weeklyCaloriesTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        WeeklyCaloriesBarChart(
                            bars = snap.last7DaysCalories.map { (lbl, cal) -> DailyCaloriesBar(lbl, cal) },
                            targetKcal = snap.profile.dailyCalories,
                        )
                    }
                }

                // Log button
                item {
                    KineticPrimaryButton(
                        text = strings.logWeightCta,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { showLogWeight = true },
                    )
                }

                if (snap.metrics.isNotEmpty()) {
                    item { SectionHeader(title = strings.recentWeightsTitle) }
                    items(snap.metrics, key = { it.id }) { m ->
                        KineticCard(contentPadding = PaddingValues(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        "${String.format("%.1f", m.weightKg)} ${strings.unitKg}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.ink,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(m.logDate, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            repository.deleteBodyMetric(m.id)
                                            localTick++
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = colors.inkMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogWeight) {
        AlertDialog(
            onDismissRequest = { showLogWeight = false },
            containerColor = colors.card,
            title = { Text(strings.logWeightCta, color = colors.ink) },
            text = {
                KineticTextField(
                    value = weightInput,
                    onValueChange = { weightInput = it },
                    label = "${strings.onboardWeight} (${strings.unitKg})",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val w = weightInput.toDoubleOrNull()
                        if (w != null && w in 30.0..250.0) {
                            scope.launch {
                                repository.logWeight(w)
                                showLogWeight = false
                                localTick++
                                onDataChanged()
                            }
                        }
                    },
                ) { Text(strings.saveAction, color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showLogWeight = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }
}

@Composable
private fun KpiMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = KineticTokens.colors
    KineticCard(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted, maxLines = 1)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = colors.accent, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
