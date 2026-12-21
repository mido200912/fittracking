package com.kinetic.app.v3.feature.calendar

import android.app.TimePickerDialog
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.kinetic.app.data.local.DateUtils
import com.kinetic.app.data.local.entity.ScheduleEventEntity
import com.kinetic.app.v3.core.components.KineticCard
import com.kinetic.app.v3.core.components.KineticChip
import com.kinetic.app.v3.core.components.KineticEmptyState
import com.kinetic.app.v3.core.components.KineticOutlinedButton
import com.kinetic.app.v3.core.components.KineticPillBadge
import com.kinetic.app.v3.core.components.KineticPrimaryButton
import com.kinetic.app.v3.core.components.KineticTextField
import com.kinetic.app.v3.core.components.KineticTopBar
import com.kinetic.app.v3.core.i18n.AppLanguage
import com.kinetic.app.v3.core.theme.KineticTokens
import com.kinetic.app.v3.data.KineticRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun CalendarScreen(
    repository: KineticRepository,
    language: AppLanguage,
    onBack: () -> Unit,
    onDataChanged: () -> Unit,
) {
    val colors = KineticTokens.colors
    val strings = KineticTokens.strings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val weekDays = remember(language) {
        val locale = if (language == AppLanguage.AR) Locale("ar") else Locale.US
        val dayFmt = SimpleDateFormat("EEE", locale)
        (-1..5).map { offset ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
            Triple(DateUtils.daysOffset(offset), dayFmt.format(cal.time), DateUtils.dayNumber(offset))
        }
    }

    var selectedDate by remember { mutableStateOf(DateUtils.today()) }
    var events by remember { mutableStateOf<List<ScheduleEventEntity>>(emptyList()) }
    var countsByDate by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var localTick by remember { mutableIntStateOf(0) }

    var newTitle by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("WORKOUT") }
    var newHour by remember { mutableIntStateOf(18) }
    var newMin by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedDate, localTick) {
        events = repository.loadScheduleForDate(selectedDate)
        countsByDate = repository.countEventsForDates(weekDays.map { it.first })
    }

    val formattedTime = String.format("%02d:%02d", newHour, newMin)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        KineticTopBar(title = strings.calendarTitle, onBack = onBack)

        // Interactive 7-day strip with live event indicator dots
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            weekDays.forEach { (iso, dayName, dayNum) ->
                val active = iso == selectedDate
                val hasEvents = (countsByDate[iso] ?: 0) > 0
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (active) colors.accent else colors.card,
                    border = BorderStroke(1.dp, if (active) colors.accent else colors.hairline),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedDate = iso },
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = dayName.take(3),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) colors.onAccent.copy(alpha = 0.85f) else colors.inkMuted,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = dayNum,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (active) colors.onAccent else colors.ink,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        hasEvents && active -> colors.onAccent
                                        hasEvents -> colors.accent
                                        else -> colors.card.copy(alpha = 0f)
                                    }
                                ),
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // New Reminder Composer
            item {
                KineticCard {
                    Text(strings.addEventTitle, style = MaterialTheme.typography.titleMedium, color = colors.ink, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val types = listOf(
                            "WORKOUT" to strings.eventTypeWorkout,
                            "MEAL" to strings.eventTypeMeal,
                            "WATER" to strings.eventTypeWater,
                            "SUPPLEMENT" to strings.eventTypeSupplement,
                        )
                        items(types) { (k, label) ->
                            KineticChip(text = label, selected = newType == k, onClick = { newType = k })
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    KineticTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = strings.eventTitleHint,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KineticOutlinedButton(
                            text = "${strings.eventTimeLabel}: $formattedTime",
                            leadingIcon = Icons.Rounded.AccessTime,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                TimePickerDialog(
                                    context,
                                    { _, h, m -> newHour = h; newMin = m },
                                    newHour,
                                    newMin,
                                    true,
                                ).show()
                            },
                        )
                        KineticPrimaryButton(
                            text = strings.addReminderCta,
                            leadingIcon = Icons.Rounded.Add,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val title = newTitle.trim().ifBlank { newType }
                                scope.launch {
                                    repository.addScheduleEvent(selectedDate, formattedTime, newType, title)
                                    newTitle = ""
                                    localTick++
                                    onDataChanged()
                                }
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    KineticOutlinedButton(
                        text = strings.quickPresetSchedule,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                repository.seedPresetDay(selectedDate, language.code)
                                localTick++
                                onDataChanged()
                            }
                        },
                    )
                }
            }

            if (events.isEmpty()) {
                item {
                    KineticEmptyState(icon = Icons.Rounded.CalendarMonth, message = strings.emptyScheduleToday)
                }
            } else {
                items(events, key = { it.id }) { ev ->
                    KineticCard(contentPadding = PaddingValues(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        repository.toggleScheduleComplete(ev.id, !ev.completed)
                                        localTick++
                                        onDataChanged()
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (ev.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (ev.completed) colors.success else colors.accent,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ev.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (ev.completed) colors.inkMuted else colors.ink,
                                    textDecoration = if (ev.completed) TextDecoration.LineThrough else TextDecoration.None,
                                )
                                Text(ev.eventType, style = MaterialTheme.typography.labelSmall, color = colors.inkMuted)
                            }
                            KineticPillBadge(text = ev.scheduledTime, accent = !ev.completed)
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        repository.deleteScheduleEvent(ev.id)
                                        localTick++
                                        onDataChanged()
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
