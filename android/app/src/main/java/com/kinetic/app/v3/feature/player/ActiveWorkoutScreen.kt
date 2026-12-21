package com.kinetic.app.v3.feature.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kinetic.app.data.local.entity.PlaylistItemEntity
import com.kinetic.app.data.local.entity.WorkoutSetLogEntity
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticErrorBanner
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.components.RestCountdownRing
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.ApiResult
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun ActiveWorkoutScreen(
    playlistId: String,
    repository: KineticRepository,
    language: AppLanguage,
    onBack: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val sessionId = remember { UUID.randomUUID().toString() }
    var playlistTitle by remember { mutableStateOf("") }
    var queue by remember { mutableStateOf<List<PlaylistItemEntity>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var frameIndex by remember { mutableIntStateOf(0) }

    var weightText by remember { mutableStateOf("20") }
    var repsText by remember { mutableStateOf("10") }
    var lastSetTip by remember { mutableStateOf<WorkoutSetLogEntity?>(null) }
    val sessionLoggedSets = remember { mutableStateListOf<WorkoutSetLogEntity>() }

    var restRemaining by remember { mutableIntStateOf(0) }
    var restTotal by remember { mutableIntStateOf(90) }
    var swapBusy by remember { mutableStateOf(false) }
    var bannerMsg by remember { mutableStateOf<String?>(null) }
    var showFinishSummary by remember { mutableStateOf(false) }

    LaunchedEffect(playlistId) {
        val (pl, list) = repository.getPlaylistDetail(playlistId)
        playlistTitle = pl?.title ?: strings.startWorkout
        queue = list
    }

    val currentItem = queue.getOrNull(currentIndex)
    val catalogEntry = remember(currentItem?.exerciseId) {
        currentItem?.exerciseId?.let { repository.findExerciseById(it) }
    }
    val frames = remember(catalogEntry, currentItem) {
        val urls = catalogEntry?.imageUrls?.filter { !it.isNullOrBlank() }.orEmpty()
        if (urls.isNotEmpty()) urls else listOfNotNull(currentItem?.imageUrl?.takeIf { it.isNotBlank() })
    }

    // Smooth 2-frame visual animation toggle
    LaunchedEffect(frames) {
        frameIndex = 0
        if (frames.size > 1) {
            while (true) {
                delay(1250L)
                frameIndex = (frameIndex + 1) % frames.size
            }
        }
    }

    // Load progressive overload previous best for current exercise
    LaunchedEffect(currentItem?.exerciseId) {
        val exId = currentItem?.exerciseId ?: ""
        lastSetTip = repository.getLatestSetForExercise(exId)
        lastSetTip?.let {
            weightText = if (it.weightKg > 0) it.weightKg.toString().removeSuffix(".0") else weightText
            repsText = it.reps.toString()
        }
    }

    // Rest timer ticker with haptic alert at zero
    LaunchedEffect(restRemaining > 0) {
        while (restRemaining > 0) {
            delay(1000L)
            restRemaining--
            if (restRemaining == 0) {
                runCatching {
                    val vib = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        vib?.vibrate(VibrationEffect.createOneShot(220, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        vib?.vibrate(220)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(
            title = playlistTitle,
            subtitle = if (queue.isNotEmpty()) "${currentIndex + 1} / ${queue.size}" else null,
            onBack = onBack,
            actions = {
                TextButton(onClick = { showFinishSummary = true }) {
                    Text(strings.finishWorkout, color = colors.accent, fontWeight = FontWeight.Bold)
                }
            },
        )

        if (currentItem != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                KineticErrorBanner(message = bannerMsg, isSuccess = true)

                // Exercise 2-frame Animated Stage
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.cardElevated,
                    border = BorderStroke(1.dp, colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val imgUrl = frames.getOrNull(frameIndex) ?: ""
                        if (imgUrl.isNotBlank()) {
                            AsyncImage(
                                model = imgUrl,
                                contentDescription = currentItem.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (frames.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    text = "${frameIndex + 1}/${frames.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                // Title + Action Controls (Video + Swap)
                Column {
                    Text(
                        text = currentItem.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.ink,
                    )
                    Text(
                        text = "${currentItem.sets} × ${currentItem.repsRange} · ${currentItem.restSeconds}s",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KineticOutlinedButton(
                            text = strings.watchVideo,
                            leadingIcon = Icons.Rounded.PlayCircle,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val ytId = catalogEntry?.youtubeVideoId
                                val url = if (!ytId.isNullOrBlank()) {
                                    "https://www.youtube.com/watch?v=$ytId"
                                } else {
                                    "https://www.youtube.com/results?search_query=${Uri.encode("${currentItem.title} exercise form")}"
                                }
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                            },
                        )
                        KineticOutlinedButton(
                            text = strings.swapExercise,
                            leadingIcon = Icons.Rounded.SwapHoriz,
                            enabled = !swapBusy,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    swapBusy = true
                                    when (val r = repository.swapExercise(currentItem, language.code)) {
                                        is ApiResult.Success -> {
                                            queue = queue.toMutableList().apply { set(currentIndex, r.data) }
                                            bannerMsg = strings.exerciseSwapped
                                        }
                                        is ApiResult.Error -> bannerMsg = r.message
                                    }
                                    swapBusy = false
                                }
                            },
                        )
                    }
                }

                // Progressive Overload Tip
                lastSetTip?.let { prev ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.accentSoft,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "${strings.overloadTipPrefix} ${prev.weightKg} ${strings.unitKg} × ${prev.reps}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                // Rest Countdown Card when active
                if (restRemaining > 0) {
                    KineticCard(accentBorder = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RestCountdownRing(remainingSeconds = restRemaining, totalSeconds = restTotal, size = 86.dp)
                            Column(
                                modifier = Modifier.weight(1f).padding(start = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(strings.restTimer, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.cardElevated,
                                        modifier = Modifier.clickable { restRemaining = (restRemaining - 15).coerceAtLeast(0) },
                                    ) { Text("-15s", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = colors.ink) }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.cardElevated,
                                        modifier = Modifier.clickable { restRemaining += 15; restTotal = maxOf(restTotal, restRemaining) },
                                    ) { Text("+15s", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = colors.ink) }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.accentSoft,
                                        modifier = Modifier.clickable { restRemaining = 0 },
                                    ) { Text(strings.skipRest, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = colors.accent) }
                                }
                            }
                        }
                    }
                }

                // Set Logger Card
                KineticCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KineticTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = strings.weightInputLabel,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        KineticTextField(
                            value = repsText,
                            onValueChange = { repsText = it.filter(Char::isDigit) },
                            label = strings.repsInputLabel,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    KineticPrimaryButton(
                        text = strings.logSetCta,
                        leadingIcon = Icons.Rounded.CheckCircle,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val w = weightText.toDoubleOrNull() ?: 0.0
                            val r = repsText.toIntOrNull() ?: 10
                            val exId = currentItem.exerciseId.ifBlank { currentItem.id }
                            val setNum = sessionLoggedSets.count { it.exerciseId == exId } + 1
                            scope.launch {
                                val logged = repository.logWorkoutSet(sessionId, exId, setNum, w, r)
                                sessionLoggedSets.add(logged)
                                restTotal = currentItem.restSeconds.coerceIn(30, 240)
                                restRemaining = restTotal
                            }
                        },
                    )

                    val setsForCurrent = sessionLoggedSets.filter {
                        it.exerciseId == currentItem.exerciseId.ifBlank { currentItem.id }
                    }
                    if (setsForCurrent.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(setsForCurrent) { i, s ->
                                KineticPillBadge(
                                    text = "#${i + 1}: ${s.weightKg}kg × ${s.reps}",
                                    color = colors.success,
                                )
                            }
                        }
                    }
                }

                // Prev / Next + Up Next Queue Strip
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KineticOutlinedButton(
                        text = strings.prevExercise,
                        leadingIcon = Icons.Rounded.SkipPrevious,
                        enabled = currentIndex > 0,
                        modifier = Modifier.weight(1f),
                        onClick = { if (currentIndex > 0) currentIndex-- },
                    )
                    KineticOutlinedButton(
                        text = strings.nextExercise,
                        leadingIcon = Icons.Rounded.SkipNext,
                        enabled = currentIndex < queue.lastIndex,
                        modifier = Modifier.weight(1f),
                        onClick = { if (currentIndex < queue.lastIndex) currentIndex++ },
                    )
                }

                Text(strings.upNext, style = MaterialTheme.typography.titleMedium, color = colors.ink)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(queue) { idx, item ->
                        val active = idx == currentIndex
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) colors.accentSoft else colors.card,
                            border = BorderStroke(1.dp, if (active) colors.accent else colors.hairline),
                            modifier = Modifier
                                .width(150.dp)
                                .clickable { currentIndex = idx },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "${idx + 1}. ${item.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) colors.accent else colors.ink,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${item.sets} × ${item.repsRange}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.inkMuted,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFinishSummary) {
        val totalVol = sessionLoggedSets.sumOf { it.weightKg * it.reps }.toInt()
        AlertDialog(
            onDismissRequest = { showFinishSummary = false },
            containerColor = colors.card,
            title = { Text(strings.workoutCompleteTitle, color = colors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.workoutCompleteSubtitle, color = colors.inkSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("${strings.setsLoggedLabel}: ${sessionLoggedSets.size}", color = colors.accent, fontWeight = FontWeight.Bold)
                    Text("${strings.totalVolumeLabel}: $totalVol ${strings.unitKg}", color = colors.ink)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFinishSummary = false
                        onBack()
                    },
                ) { Text(strings.finishWorkout, color = colors.accent, fontWeight = FontWeight.Bold) }
            },
        )
    }
}
