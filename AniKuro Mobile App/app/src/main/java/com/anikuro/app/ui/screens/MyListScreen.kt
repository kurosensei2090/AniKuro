package com.anikuro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anikuro.app.data.model.MediaItem
import com.anikuro.app.data.model.MediaType
import com.anikuro.app.data.model.UserListEntry
import com.anikuro.app.data.model.WatchStatus
import com.anikuro.app.ui.components.AniKuroSearchBar
import com.anikuro.app.ui.state.AniKuroUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyListScreen(
    uiState: AniKuroUiState,
    onSelectType: (MediaType) -> Unit,
    onSelectStatus: (WatchStatus?) -> Unit,
    onQueryChange: (String) -> Unit,
    onSync: () -> Unit,
    onSignInClick: () -> Unit,
    onIncrementProgress: (UserListEntry) -> Unit,
    onOpenMedia: (MediaItem) -> Unit
) {
    if (uiState.token.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Text(
                        text = "Your AniList Library",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sign in with AniList to sync your anime & manga watchlist, update episodes with one tap, and track your scores.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onSignInClick,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign in with AniList", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    val baseEntries = if (uiState.myListType == MediaType.MANGA) uiState.mangaEntries else uiState.animeEntries
    val filteredEntries = remember(baseEntries, uiState.myListStatusFilter, uiState.myListQuery) {
        baseEntries.filter { entry ->
            val matchesStatus = uiState.myListStatusFilter == null || entry.status == uiState.myListStatusFilter
            val q = uiState.myListQuery.trim()
            val matchesQuery = q.isBlank() ||
                entry.media.title.preferred.contains(q, ignoreCase = true) ||
                entry.media.title.romaji.contains(q, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Bar
        AniKuroSearchBar(
            query = uiState.myListQuery,
            onQueryChange = onQueryChange,
            placeholder = "Filter your list...",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )

        // Anime / Manga Segmented Switch
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            MediaType.entries.forEachIndexed { idx, type ->
                SegmentedButton(
                    selected = uiState.myListType == type,
                    onClick = { onSelectType(type) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = MediaType.entries.size),
                    label = {
                        val count = if (type == MediaType.MANGA) uiState.mangaEntries.size else uiState.animeEntries.size
                        Text(
                            text = "${if (type == MediaType.MANGA) "Manga" else "Anime"} ($count)",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                )
            }
        }

        // Status Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = uiState.myListStatusFilter == null,
                    onClick = { onSelectStatus(null) },
                    label = { Text("All (${baseEntries.size})") }
                )
            }
            items(listOf(WatchStatus.CURRENT, WatchStatus.PLANNING, WatchStatus.COMPLETED, WatchStatus.PAUSED, WatchStatus.DROPPED)) { status ->
                val count = baseEntries.count { it.status == status }
                FilterChip(
                    selected = uiState.myListStatusFilter == status,
                    onClick = { onSelectStatus(if (uiState.myListStatusFilter == status) null else status) },
                    label = { Text("${status.labelFor(uiState.myListType)} ($count)") }
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isSyncing && baseEntries.isNotEmpty(),
            onRefresh = onSync,
            modifier = Modifier.weight(1f)
        ) {
            if (uiState.isMyListLoading && baseEntries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (filteredEntries.isEmpty()) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    item {
                        Text(
                            text = "No entries in this category",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredEntries, key = { it.entryId }) { entry ->
                        MyListEntryCard(
                            entry = entry,
                            onOpenMedia = { onOpenMedia(entry.media) },
                            onIncrement = { onIncrementProgress(entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyListEntryCard(
    entry: UserListEntry,
    onOpenMedia: () -> Unit,
    onIncrement: () -> Unit
) {
    val total = entry.media.totalUnits
    val progressFraction = if (total != null && total > 0) {
        (entry.progress.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ElevatedCard(
        onClick = onOpenMedia,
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
                model = entry.media.coverImage.best,
                contentDescription = entry.media.title.preferred,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(68.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.media.title.preferred,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = entry.status.labelFor(entry.media.type),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (entry.score > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = entry.score.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${entry.progress} / ${total ?: "?"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(10.dp))
                    if (total != null && total > 0) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            val canIncrement = total == null || entry.progress < total
            if (canIncrement) {
                FilledTonalButton(
                    onClick = onIncrement,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("+1", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
