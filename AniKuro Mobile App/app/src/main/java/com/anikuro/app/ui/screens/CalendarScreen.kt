package com.anikuro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anikuro.app.data.model.AiringScheduleItem
import com.anikuro.app.data.model.MediaItem
import com.anikuro.app.ui.components.formatCountdown
import com.anikuro.app.ui.state.AniKuroUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    uiState: AniKuroUiState,
    onRefresh: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit
) {
    val grouped = remember(uiState.airingSchedule) {
        val dayFormatter = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        uiState.airingSchedule.groupBy { dayFormatter.format(Date(it.airingAt * 1000L)) }
    }
    val dayKeys = remember(grouped) { grouped.keys.toList() }
    var selectedDay by remember(dayKeys) { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text("Airing Schedule", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Upcoming episodes this week", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (dayKeys.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedDay == null,
                        onClick = { selectedDay = null },
                        label = { Text("All Days") }
                    )
                }
                items(dayKeys) { day ->
                    FilterChip(
                        selected = selectedDay == day,
                        onClick = { selectedDay = if (selectedDay == day) null else day },
                        label = { Text(day) }
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isCalendarLoading && uiState.airingSchedule.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            when {
                uiState.isCalendarLoading && uiState.airingSchedule.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.calendarError != null && uiState.airingSchedule.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(uiState.calendarError, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
                else -> {
                    val visibleGroups = if (selectedDay != null) {
                        grouped.filterKeys { it == selectedDay }
                    } else grouped

                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        visibleGroups.forEach { (dayLabel, itemsForDay) ->
                            item(key = "header_$dayLabel") {
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(itemsForDay, key = { it.id }) { item ->
                                AiringCard(item = item, onClick = { onOpenMedia(item.media) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiringCard(
    item: AiringScheduleItem,
    onClick: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val timeText = timeFormatter.format(Date(item.airingAt * 1000L))
    val nowSec = System.currentTimeMillis() / 1000L
    val secondsUntil = item.airingAt - nowSec

    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            AsyncImage(
                model = item.media.coverImage.best,
                contentDescription = item.media.title.preferred,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(56.dp)
                    .height(80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.media.title.preferred,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Episode ${item.episode} • $timeText",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = if (secondsUntil > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (secondsUntil > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = formatCountdown(secondsUntil),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (secondsUntil > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
