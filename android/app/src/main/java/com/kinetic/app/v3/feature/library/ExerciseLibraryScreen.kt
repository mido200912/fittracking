package com.kinetic.app.v3.feature.library

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kinetic.app.data.local.SeedCatalogLoader
import com.kinetic.app.data.local.entity.PlaylistEntity
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(
    repository: KineticRepository,
    language: AppLanguage,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var allExercises by remember { mutableStateOf<List<SeedCatalogLoader.ExerciseEntry>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selectedMuscle by remember { mutableStateOf("ALL") }
    var selectedExercise by remember { mutableStateOf<SeedCatalogLoader.ExerciseEntry?>(null) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var workoutPlaylists by remember { mutableStateOf<List<PlaylistEntity>>(emptyList()) }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        allExercises = repository.loadAllExercises()
    }

    val muscles = remember(language) {
        listOf(
            "ALL" to strings.muscleAll,
            "chest" to (if (language == AppLanguage.AR) "صدر" else "Chest"),
            "lats" to (if (language == AppLanguage.AR) "ظهر" else "Back"),
            "shoulders" to (if (language == AppLanguage.AR) "أكتاف" else "Shoulders"),
            "quadriceps" to (if (language == AppLanguage.AR) "أرجل" else "Legs"),
            "biceps" to (if (language == AppLanguage.AR) "بايسبس" else "Biceps"),
            "triceps" to (if (language == AppLanguage.AR) "ترايسبس" else "Triceps"),
            "abdominals" to (if (language == AppLanguage.AR) "بطن" else "Core"),
            "glutes" to (if (language == AppLanguage.AR) "أرداف" else "Glutes"),
        )
    }

    val filtered = remember(allExercises, search, selectedMuscle) {
        val q = search.trim().lowercase()
        allExercises.filter { ex ->
            val muscleMatch = selectedMuscle == "ALL" ||
                ex.primaryMuscles?.any { m ->
                    m.equals(selectedMuscle, ignoreCase = true) ||
                        (selectedMuscle == "lats" && (m.contains("back", true) || m.contains("lat", true)))
                } == true
            val queryMatch = q.isEmpty() ||
                (ex.nameEn ?: "").lowercase().contains(q) ||
                (ex.nameAr ?: "").lowercase().contains(q) ||
                (ex.equipment ?: "").lowercase().contains(q)
            muscleMatch && queryMatch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        KineticTopBar(
            title = strings.libraryTitle,
            subtitle = "${filtered.size} ${strings.libraryCountSuffix}",
        )

        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            KineticTextField(
                value = search,
                onValueChange = { search = it },
                label = strings.librarySearchHint,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.inkMuted) },
            )
            Spacer(modifier = Modifier.height(10.dp))
            KineticErrorBanner(message = feedback, isSuccess = true)
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(muscles) { (key, label) ->
                KineticChip(text = label, selected = selectedMuscle == key, onClick = { selectedMuscle = key })
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(filtered.take(150), key = { it._id ?: it.nameEn ?: "" }) { ex ->
                val title = if (language == AppLanguage.AR && !ex.nameAr.isNullOrBlank()) ex.nameAr else (ex.nameEn ?: "Exercise")
                val muscleLabel = ex.primaryMuscles?.firstOrNull()?.let {
                    if (language == AppLanguage.AR) SeedCatalogLoader.muscleLabelAr(it) else it.replaceFirstChar(Char::uppercase)
                } ?: ""
                val equipLabel = if (language == AppLanguage.AR) {
                    SeedCatalogLoader.equipmentLabelAr(ex.equipment)
                } else {
                    (ex.equipment ?: "body only").replaceFirstChar(Char::uppercase)
                }

                KineticCard(
                    onClick = { selectedExercise = ex },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val thumb = ex.imageUrls?.firstOrNull() ?: ""
                        AsyncImage(
                            model = thumb,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.cardElevated),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (muscleLabel.isNotBlank()) KineticPillBadge(text = muscleLabel, accent = true)
                                KineticPillBadge(text = equipLabel)
                            }
                        }
                    }
                }
            }
        }
    }

    // Exercise Detail Bottom Sheet with 2-frame animation, instructions, YouTube link & Add to Playlist
    val detail = selectedExercise
    if (detail != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var frameIdx by remember(detail._id) { mutableIntStateOf(0) }
        val imgs = detail.imageUrls?.filter { !it.isNullOrBlank() }.orEmpty()

        LaunchedEffect(detail._id) {
            if (imgs.size > 1) {
                while (true) {
                    delay(1200L)
                    frameIdx = (frameIdx + 1) % imgs.size
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { selectedExercise = null },
            sheetState = sheetState,
            containerColor = colors.card,
        ) {
            val title = if (language == AppLanguage.AR && !detail.nameAr.isNullOrBlank()) detail.nameAr else (detail.nameEn ?: "Exercise")
            val instructions = if (language == AppLanguage.AR && !detail.instructionsAr.isNullOrEmpty()) {
                detail.instructionsAr
            } else {
                detail.instructionsEn.orEmpty()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (imgs.isNotEmpty()) {
                    AsyncImage(
                        model = imgs[frameIdx % imgs.size],
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.cardElevated),
                    )
                }

                Text(text = title, style = MaterialTheme.typography.headlineMedium, color = colors.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    detail.primaryMuscles?.firstOrNull()?.let { m ->
                        KineticPillBadge(
                            text = if (language == AppLanguage.AR) SeedCatalogLoader.muscleLabelAr(m) else m.replaceFirstChar(Char::uppercase),
                            accent = true,
                        )
                    }
                    KineticPillBadge(
                        text = if (language == AppLanguage.AR) SeedCatalogLoader.equipmentLabelAr(detail.equipment) else (detail.equipment ?: "body only"),
                    )
                    detail.level?.takeIf { it.isNotBlank() }?.let { KineticPillBadge(text = it) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KineticPrimaryButton(
                        text = strings.addToPlaylist,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier.weight(1.3f),
                        onClick = {
                            scope.launch {
                                workoutPlaylists = repository.loadPlaylists("WORKOUT").map { it.playlist }
                                showPlaylistPicker = true
                            }
                        },
                    )
                    KineticOutlinedButton(
                        text = strings.watchVideo,
                        leadingIcon = Icons.Rounded.PlayCircle,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val ytId = detail.youtubeVideoId
                            val url = if (!ytId.isNullOrBlank()) {
                                "https://www.youtube.com/watch?v=$ytId"
                            } else {
                                "https://www.youtube.com/results?search_query=${Uri.encode("${detail.nameEn ?: title} exercise form")}"
                            }
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        },
                    )
                }

                if (instructions.isNotEmpty()) {
                    Text(strings.instructionsTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    instructions.forEachIndexed { idx, step ->
                        Text(
                            text = "${idx + 1}. $step",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showPlaylistPicker && detail != null) {
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = colors.card,
            title = { Text(strings.choosePlaylist, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (workoutPlaylists.isEmpty()) {
                        Text(strings.emptyPlaylists, color = colors.inkMuted)
                    } else {
                        workoutPlaylists.forEach { pl ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.cardElevated,
                                border = BorderStroke(1.dp, colors.hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch {
                                            repository.addExerciseToPlaylist(pl.id, detail, language.code)
                                            feedback = "${strings.addedToPlaylist}: ${pl.title}"
                                            showPlaylistPicker = false
                                            selectedExercise = null
                                        }
                                    },
                            ) {
                                Text(
                                    text = pl.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.ink,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }
}
