package com.kinetic.app.v3.feature.playlists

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kinetic.app.data.local.DateUtils
import com.kinetic.app.data.local.SeedCatalogLoader
import com.kinetic.app.data.local.entity.PlaylistEntity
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
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.KineticRepository
import com.kinetic.app.v3.data.PlaylistCardData
import kotlinx.coroutines.launch

@Composable
fun PlaylistsScreen(
    repository: KineticRepository,
    refreshTick: Int,
    pendingShareCode: String?,
    onShareCodeConsumed: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val scope = rememberCoroutineScope()

    var filter by remember { mutableStateOf("ALL") }
    var cards by remember { mutableStateOf<List<PlaylistCardData>>(emptyList()) }
    var localTick by remember { mutableIntStateOf(0) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importInput by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pendingShareCode) {
        if (!pendingShareCode.isNullOrBlank()) {
            onShareCodeConsumed()
            when (val res = repository.importSharedPlaylist(pendingShareCode)) {
                is ApiResult.Success -> {
                    localTick++
                    onOpenPlaylist(res.data.id)
                }
                is ApiResult.Error -> errorMsg = res.message
            }
        }
    }

    LaunchedEffect(filter, refreshTick, localTick) {
        cards = repository.loadPlaylists(filter)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        KineticTopBar(
            title = strings.playlistsTitle,
            actions = {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.card,
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier.clickable { showImportDialog = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = colors.ink, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.importCode, style = MaterialTheme.typography.labelMedium, color = colors.ink)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.accent,
                    modifier = Modifier.clickable { showCreateDialog = true },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = colors.onAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.newPlaylist, style = MaterialTheme.typography.labelMedium, color = colors.onAccent)
                    }
                }
            },
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                "ALL" to strings.filterAll,
                "WORKOUT" to strings.filterWorkouts,
                "MEAL_PLAN" to strings.filterMeals,
                "RESTAURANT" to strings.filterDining,
            )
            items(filters) { (key, label) ->
                KineticChip(text = label, selected = filter == key, onClick = { filter = key })
            }
        }

        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
            KineticErrorBanner(message = errorMsg)
            KineticErrorBanner(message = feedback, isSuccess = true)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (cards.isEmpty()) {
                item {
                    KineticEmptyState(icon = Icons.Rounded.PlaylistPlay, message = strings.emptyPlaylists)
                }
            } else {
                items(cards, key = { it.playlist.id }) { card ->
                    YouTubeStylePlaylistCard(
                        card = card,
                        itemsSuffix = strings.itemsCountSuffix,
                        onClick = { onOpenPlaylist(card.playlist.id) },
                        onDelete = {
                            scope.launch {
                                repository.deletePlaylist(card.playlist.id)
                                localTick++
                            }
                        },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("WORKOUT") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.card,
            title = { Text(strings.createPlaylistTitle, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WORKOUT" to strings.filterWorkouts, "MEAL_PLAN" to strings.filterMeals, "RESTAURANT" to strings.filterDining)
                            .forEach { (k, l) ->
                                KineticChip(text = l, selected = type == k, onClick = { type = k })
                            }
                    }
                    KineticTextField(value = title, onValueChange = { title = it }, label = strings.playlistTitleHint)
                    KineticTextField(value = desc, onValueChange = { desc = it }, label = strings.playlistDescHint)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.trim().isNotEmpty()) {
                            scope.launch {
                                val created = repository.createPlaylist(title, desc, type)
                                showCreateDialog = false
                                localTick++
                                onOpenPlaylist(created.id)
                            }
                        }
                    },
                ) { Text(strings.createAction, color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = colors.card,
            title = { Text(strings.importAction, color = colors.ink) },
            text = {
                KineticTextField(
                    value = importInput,
                    onValueChange = { importInput = it },
                    label = strings.importCodeHint,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val code = importInput.trim()
                        if (code.isNotEmpty()) {
                            scope.launch {
                                showImportDialog = false
                                when (val r = repository.importSharedPlaylist(code)) {
                                    is ApiResult.Success -> {
                                        importInput = ""
                                        localTick++
                                        onOpenPlaylist(r.data.id)
                                    }
                                    is ApiResult.Error -> errorMsg = r.message
                                }
                            }
                        }
                    },
                ) { Text(strings.importAction, color = colors.accent, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }
}

@Composable
private fun YouTubeStylePlaylistCard(
    card: PlaylistCardData,
    itemsSuffix: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = KineticTokens.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.hairline),
        shadowElevation = if (!colors.isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column {
            // 16:9 YouTube-style thumbnail banner with item count overlay
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(colors.cardElevated),
            ) {
                if (card.coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = card.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(colors.accentSoft, colors.cardElevated),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.PlaylistPlay,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            ),
                        ),
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.PlaylistPlay, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${card.itemCount} $itemsSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.accent,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = card.playlist.type.replace("_", " "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (card.previewSubtitle.isNotBlank() || card.playlist.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = card.previewSubtitle.ifBlank { card.playlist.description },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.inkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.inkMuted)
                }
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    repository: KineticRepository,
    language: AppLanguage,
    onBack: () -> Unit,
    onStartWorkout: (String) -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var playlist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var items by remember { mutableStateOf<List<PlaylistItemEntity>>(emptyList()) }
    var localTick by remember { mutableIntStateOf(0) }
    var showAddExercisePicker by remember { mutableStateOf(false) }
    var allExercises by remember { mutableStateOf<List<SeedCatalogLoader.ExerciseEntry>>(emptyList()) }
    var pickerQuery by remember { mutableStateOf("") }
    var bannerMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(playlistId, localTick) {
        val (pl, list) = repository.getPlaylistDetail(playlistId)
        playlist = pl
        items = list
    }

    val pl = playlist

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(
            title = pl?.title ?: strings.playlistsTitle,
            subtitle = "${items.size} ${strings.itemsCountSuffix}",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        scope.launch {
                            when (val r = repository.sharePlaylist(playlistId)) {
                                is ApiResult.Success -> {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "${pl?.title ?: "KINETIC Playlist"}\n${r.data}")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, strings.shareAction))
                                }
                                is ApiResult.Error -> bannerMsg = r.message
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Share, null, tint = colors.ink)
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            repository.addScheduleEvent(
                                DateUtils.today(),
                                "18:00",
                                if (pl?.type == "MEAL_PLAN") "MEAL" else "WORKOUT",
                                pl?.title ?: "Session",
                                playlistId = playlistId,
                            )
                            bannerMsg = strings.addReminderCta
                        }
                    },
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = colors.ink)
                }
            },
        )

        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            KineticErrorBanner(message = bannerMsg, isSuccess = true)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (pl?.type == "WORKOUT" && items.isNotEmpty()) {
                    KineticPrimaryButton(
                        text = strings.startWorkout,
                        leadingIcon = Icons.Rounded.PlayArrow,
                        modifier = Modifier.weight(1.4f),
                        onClick = { onStartWorkout(playlistId) },
                    )
                }
                if (pl?.type == "WORKOUT") {
                    KineticOutlinedButton(
                        text = strings.addExercise,
                        leadingIcon = Icons.Rounded.Add,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                if (allExercises.isEmpty()) allExercises = repository.loadAllExercises()
                                showAddExercisePicker = true
                            }
                        },
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { it.id }) { item ->
                KineticCard(contentPadding = PaddingValues(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!item.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.imageUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardElevated),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.subtitle.ifBlank { "${item.sets} × ${item.repsRange} · ${item.restSeconds}s" },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.inkMuted,
                                maxLines = 2,
                            )
                            if (item.estimatedCalories > 0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                KineticPillBadge(
                                    text = "${item.estimatedCalories} ${strings.unitKcal} · ${item.estimatedProteinG.toInt()}${strings.unitG} P",
                                    accent = true,
                                )
                            }
                        }
                        if (!item.mapsUrl.isNullOrBlank()) {
                            IconButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.mapsUrl)))
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Map, null, tint = colors.accent)
                            }
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    repository.removePlaylistItem(item.id)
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

    if (showAddExercisePicker) {
        val filtered = remember(pickerQuery, allExercises) {
            val q = pickerQuery.trim().lowercase()
            val list = if (q.isEmpty()) allExercises else allExercises.filter {
                (it.nameEn ?: "").lowercase().contains(q) || (it.nameAr ?: "").lowercase().contains(q)
            }
            list.take(40)
        }
        AlertDialog(
            onDismissRequest = { showAddExercisePicker = false },
            containerColor = colors.card,
            title = { Text(strings.addExercise, color = colors.ink) },
            text = {
                Column(modifier = Modifier.height(380.dp)) {
                    KineticTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        label = strings.librarySearchHint,
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.inkMuted) },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it._id ?: it.nameEn ?: "" }) { ex ->
                            val label = if (language == AppLanguage.AR && !ex.nameAr.isNullOrBlank()) ex.nameAr else (ex.nameEn ?: "Exercise")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardElevated)
                                    .clickable {
                                        scope.launch {
                                            repository.addExerciseToPlaylist(playlistId, ex, language.code)
                                            localTick++
                                            showAddExercisePicker = false
                                        }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.Add, null, tint = colors.accent)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddExercisePicker = false }) { Text(strings.cancelAction, color = colors.inkMuted) }
            },
        )
    }
}
