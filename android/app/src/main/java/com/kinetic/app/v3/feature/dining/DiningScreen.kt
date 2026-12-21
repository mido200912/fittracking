package com.kinetic.app.v3.feature.dining

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kinetic.app.data.local.entity.PlaylistItemEntity
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticEmptyState
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.components.SectionHeader
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.RestaurantSpot
import kotlinx.coroutines.launch

@Composable
fun DiningScreen(
    repository: KineticRepository,
    language: AppLanguage,
    onDataChanged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var area by remember { mutableStateOf("Maadi, Cairo") }
    var dietFilter by remember { mutableStateOf("HIGH_PROTEIN") }
    var busy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<RestaurantSpot>>(emptyList()) }
    var savedSpots by remember { mutableStateOf<List<PlaylistItemEntity>>(emptyList()) }
    var localTick by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(localTick) {
        savedSpots = repository.loadSavedRestaurants()
    }

    val quickCities = remember(language) {
        if (language == AppLanguage.AR) {
            listOf("المعادي، القاهرة", "التجمع الخامس", "الشيخ زايد", "الإسكندرية", "الرياض", "دبي")
        } else {
            listOf("Maadi, Cairo", "New Cairo", "Sheikh Zayed", "Alexandria", "Riyadh", "Dubai")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        KineticTopBar(title = strings.diningTitle, subtitle = strings.diningSubtitle)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                KineticCard {
                    KineticTextField(
                        value = area,
                        onValueChange = { area = it },
                        label = strings.diningCityHint,
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, null, tint = colors.accent) },
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickCities) { city ->
                            KineticChip(text = city, selected = area == city, onClick = { area = city })
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = listOf(
                            "HIGH_PROTEIN" to strings.coachDietHighProtein,
                            "LOW_CAL" to (if (language == AppLanguage.AR) "سعرات قليلة" else "Low Cal"),
                            "BALANCED" to strings.coachDietBalanced,
                            "BUDGET" to strings.coachDietBudget,
                        )
                        items(filters) { (key, label) ->
                            KineticChip(text = label, selected = dietFilter == key, onClick = { dietFilter = key })
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    KineticPrimaryButton(
                        text = strings.diningSearchBtn,
                        leadingIcon = Icons.Rounded.Restaurant,
                        loading = busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (area.trim().length < 2) return@KineticPrimaryButton
                            scope.launch {
                                busy = true
                                errorMsg = null
                                infoMsg = null
                                when (val r = repository.discoverRestaurants(area, dietFilter, language.code)) {
                                    is ApiResult.Success -> results = r.data
                                    is ApiResult.Error -> errorMsg = r.message
                                }
                                busy = false
                            }
                        },
                    )
                }
            }

            if (errorMsg != null || infoMsg != null) {
                item {
                    KineticErrorBanner(message = errorMsg)
                    KineticErrorBanner(message = infoMsg, isSuccess = true)
                }
            }

            if (results.isEmpty()) {
                item {
                    KineticEmptyState(icon = Icons.Rounded.Restaurant, message = strings.diningEmptyResults)
                }
            } else {
                items(results) { spot ->
                    KineticCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(spot.name, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                                Text(spot.area, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                            }
                            KineticPillBadge(
                                text = "${spot.estimatedCalories} ${strings.unitKcal} · ${spot.estimatedProteinG}${strings.unitG} P",
                                accent = true,
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(spot.recommendedOrder, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KineticOutlinedButton(
                                text = strings.diningSaveSpot,
                                leadingIcon = Icons.Rounded.BookmarkAdd,
                                modifier = Modifier.weight(1.2f),
                                onClick = {
                                    scope.launch {
                                        repository.saveRestaurantToPlaylist(spot, language.code)
                                        localTick++
                                        infoMsg = "${strings.addedToPlaylist}: ${spot.name}"
                                        onDataChanged()
                                    }
                                },
                            )
                            KineticOutlinedButton(
                                text = strings.coachLogThisMeal,
                                leadingIcon = Icons.Rounded.Add,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        repository.logFood(
                                            "LUNCH",
                                            "${spot.name} — ${spot.recommendedOrder}",
                                            300.0,
                                            spot.estimatedCalories,
                                            spot.estimatedProteinG.toDouble(),
                                            40.0,
                                            14.0,
                                            true,
                                        )
                                        infoMsg = "${strings.loggedSuccess}: ${spot.name}"
                                        onDataChanged()
                                    }
                                },
                            )
                        }
                        if (spot.mapsUrl.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            KineticOutlinedButton(
                                text = strings.diningOpenMaps,
                                leadingIcon = Icons.Rounded.Map,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(spot.mapsUrl))) }
                                },
                            )
                        }
                    }
                }
            }

            if (savedSpots.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    SectionHeader(title = strings.diningSavedSpots)
                }
                items(savedSpots, key = { it.id }) { saved ->
                    KineticCard(elevated = true, contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(saved.title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Text(saved.subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkMuted)
                            }
                            if (saved.estimatedCalories > 0) {
                                KineticPillBadge(
                                    text = "${saved.estimatedCalories} ${strings.unitKcal}",
                                    accent = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
