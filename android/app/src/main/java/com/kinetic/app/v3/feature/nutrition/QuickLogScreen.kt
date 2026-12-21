package com.kinetic.app.v3.feature.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kinetic.app.data.local.SeedCatalogLoader
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticSegmentedTabs
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.ParsedMealItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun QuickLogScreen(
    repository: KineticRepository,
    language: AppLanguage,
    initialMealSlot: String,
    onBack: () -> Unit,
    onLogged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var selectedSlot by remember { mutableStateOf(initialMealSlot.ifBlank { "LUNCH" }) }
    var tab by remember { mutableIntStateOf(0) } // 0=Catalog, 1=Quick Estimate, 2=Barcode/Manual
    var servingMult by remember { mutableDoubleStateOf(1.0) }

    // Tab 0: Catalog
    var searchQuery by remember { mutableStateOf("") }
    var bundledFoods by remember { mutableStateOf<List<SeedCatalogLoader.FoodEntry>>(emptyList()) }
    var remoteFoods by remember { mutableStateOf<List<SeedCatalogLoader.FoodEntry>>(emptyList()) }

    // Tab 1: Smart Estimate
    var estimateText by remember { mutableStateOf("") }
    var estimateBusy by remember { mutableStateOf(false) }
    var parsedItems by remember { mutableStateOf<List<ParsedMealItem>>(emptyList()) }

    // Tab 2: Barcode & Manual
    var barcode by remember { mutableStateOf("") }
    var barcodeBusy by remember { mutableStateOf(false) }
    var manualName by remember { mutableStateOf("") }
    var manualCalories by remember { mutableStateOf("") }
    var manualProtein by remember { mutableStateOf("") }
    var manualCarbs by remember { mutableStateOf("") }
    var manualFat by remember { mutableStateOf("") }

    var feedback by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        bundledFoods = repository.loadBundledFoods()
    }

    val filteredFoods = remember(searchQuery, bundledFoods, remoteFoods) {
        val q = searchQuery.trim().lowercase()
        val combined = (bundledFoods + remoteFoods).distinctBy { (it.nameEn ?: it.nameAr ?: "").lowercase() }
        if (q.isEmpty()) combined else combined.filter {
            (it.nameAr ?: "").lowercase().contains(q) || (it.nameEn ?: "").lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(title = strings.logMealTitle, onBack = onBack)

        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            // Meal Slot Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val slots = listOf(
                    "BREAKFAST" to strings.mealBreakfast,
                    "LUNCH" to strings.mealLunch,
                    "DINNER" to strings.mealDinner,
                    "SNACK" to strings.mealSnack,
                )
                items(slots) { (key, label) ->
                    KineticChip(
                        text = label,
                        selected = selectedSlot == key,
                        onClick = { selectedSlot = key },
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            KineticSegmentedTabs(
                options = listOf(strings.tabCatalog, strings.tabSmartEstimate, strings.tabBarcodeManual),
                selectedIndex = tab,
                onSelect = { tab = it; errorMsg = null; feedback = null },
            )

            Spacer(modifier = Modifier.height(10.dp))
            KineticErrorBanner(message = errorMsg)
            KineticErrorBanner(message = feedback, isSuccess = true)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (tab) {
                0 -> {
                    item {
                        KineticTextField(
                            value = searchQuery,
                            onValueChange = { q ->
                                searchQuery = q
                                if (q.trim().length >= 3) {
                                    scope.launch { remoteFoods = repository.searchRemoteFoods(q.trim()) }
                                }
                            },
                            label = strings.searchFoodHint,
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.inkMuted) },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(strings.servingsLabel, style = MaterialTheme.typography.labelMedium, color = colors.inkMuted)
                            listOf(0.5, 1.0, 1.5, 2.0).forEach { m ->
                                KineticChip(
                                    text = "${m}x",
                                    selected = servingMult == m,
                                    onClick = { servingMult = m },
                                )
                            }
                        }
                    }

                    items(filteredFoods) { food ->
                        val grams = (food.servingSizeG.takeIf { it > 0 } ?: 100.0) * servingMult
                        val factor = grams / 100.0
                        val cal = (food.caloriesPer100g * factor).roundToInt()
                        val prot = food.proteinPer100g * factor
                        val carb = food.carbsPer100g * factor
                        val fat = food.fatPer100g * factor
                        val title = if (language == AppLanguage.AR && !food.nameAr.isNullOrBlank()) food.nameAr else (food.nameEn ?: food.nameAr ?: "Food")

                        KineticCard(
                            onClick = {
                                scope.launch {
                                    repository.logFood(selectedSlot, title, grams, cal, prot, carb, fat, false)
                                    feedback = "${strings.loggedSuccess}: $title"
                                    onLogged()
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        "${grams.roundToInt()}g · ${prot.roundToInt()}g P · ${carb.roundToInt()}g C · ${fat.roundToInt()}g F",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.inkMuted,
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                KineticPillBadge(text = "$cal ${strings.unitKcal}", accent = true)
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        KineticCard {
                            KineticTextField(
                                value = estimateText,
                                onValueChange = { estimateText = it; errorMsg = null },
                                label = strings.tabSmartEstimate,
                                placeholder = strings.estimatePromptHint,
                                singleLine = false,
                                maxLines = 4,
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            KineticPrimaryButton(
                                text = strings.estimateAction,
                                loading = estimateBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (estimateText.trim().length < 2) return@KineticPrimaryButton
                                    scope.launch {
                                        estimateBusy = true
                                        errorMsg = null
                                        when (val r = repository.estimateMealText(estimateText, language.code)) {
                                            is ApiResult.Success -> parsedItems = r.data
                                            is ApiResult.Error -> errorMsg = r.message
                                        }
                                        estimateBusy = false
                                    }
                                },
                            )
                        }
                    }

                    if (parsedItems.isNotEmpty()) {
                        items(parsedItems) { item ->
                            KineticCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                        Text(
                                            "${item.grams.roundToInt()}g · ${item.proteinG.roundToInt()}g P · ${item.carbsG.roundToInt()}g C · ${item.fatG.roundToInt()}g F",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.inkMuted,
                                        )
                                    }
                                    KineticPillBadge(text = "${item.calories} ${strings.unitKcal}", accent = true)
                                }
                            }
                        }

                        item {
                            KineticPrimaryButton(
                                text = strings.addMealCta,
                                leadingIcon = Icons.Rounded.Add,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    scope.launch {
                                        parsedItems.forEach { it ->
                                            repository.logFood(
                                                selectedSlot, it.name, it.grams,
                                                it.calories, it.proteinG, it.carbsG, it.fatG, true,
                                            )
                                        }
                                        parsedItems = emptyList()
                                        estimateText = ""
                                        feedback = strings.loggedSuccess
                                        onLogged()
                                    }
                                },
                            )
                        }
                    }
                }

                else -> {
                    item {
                        KineticCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                KineticTextField(
                                    value = barcode,
                                    onValueChange = { barcode = it.filter(Char::isDigit) },
                                    label = strings.barcodeLabel,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    leadingIcon = { Icon(Icons.Rounded.QrCodeScanner, null, tint = colors.inkMuted) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            KineticPrimaryButton(
                                text = strings.barcodeLookup,
                                loading = barcodeBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (barcode.length < 6) return@KineticPrimaryButton
                                    scope.launch {
                                        barcodeBusy = true
                                        errorMsg = null
                                        when (val r = repository.lookupBarcode(barcode)) {
                                            is ApiResult.Success -> {
                                                val f = r.data
                                                manualName = f.nameEn ?: f.nameAr ?: "Product"
                                                manualCalories = f.caloriesPer100g.roundToInt().toString()
                                                manualProtein = f.proteinPer100g.roundToInt().toString()
                                                manualCarbs = f.carbsPer100g.roundToInt().toString()
                                                manualFat = f.fatPer100g.roundToInt().toString()
                                            }
                                            is ApiResult.Error -> errorMsg = r.message
                                        }
                                        barcodeBusy = false
                                    }
                                },
                            )
                        }
                    }

                    item {
                        KineticCard {
                            Text(strings.manualEntryTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(10.dp))
                            KineticTextField(
                                value = manualName,
                                onValueChange = { manualName = it },
                                label = strings.foodNameLabel,
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KineticTextField(
                                    value = manualCalories,
                                    onValueChange = { manualCalories = it.filter(Char::isDigit) },
                                    label = strings.caloriesLabel,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                KineticTextField(
                                    value = manualProtein,
                                    onValueChange = { manualProtein = it.filter(Char::isDigit) },
                                    label = "${strings.protein} (${strings.unitG})",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                KineticTextField(
                                    value = manualCarbs,
                                    onValueChange = { manualCarbs = it.filter(Char::isDigit) },
                                    label = "${strings.carbs} (${strings.unitG})",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                KineticTextField(
                                    value = manualFat,
                                    onValueChange = { manualFat = it.filter(Char::isDigit) },
                                    label = "${strings.fat} (${strings.unitG})",
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            KineticPrimaryButton(
                                text = strings.addMealCta,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val cal = manualCalories.toIntOrNull() ?: 0
                                    if (manualName.trim().isEmpty() || cal <= 0) return@KineticPrimaryButton
                                    scope.launch {
                                        repository.logFood(
                                            selectedSlot,
                                            manualName.trim(),
                                            100.0,
                                            cal,
                                            manualProtein.toDoubleOrNull() ?: 0.0,
                                            manualCarbs.toDoubleOrNull() ?: 0.0,
                                            manualFat.toDoubleOrNull() ?: 0.0,
                                            false,
                                        )
                                        manualName = ""
                                        manualCalories = ""
                                        manualProtein = ""
                                        manualCarbs = ""
                                        manualFat = ""
                                        feedback = strings.loggedSuccess
                                        onLogged()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
