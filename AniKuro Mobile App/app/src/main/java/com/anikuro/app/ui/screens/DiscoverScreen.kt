package com.anikuro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anikuro.app.data.model.*
import com.anikuro.app.ui.components.AniKuroSearchBar
import com.anikuro.app.ui.components.MediaPosterCard
import com.anikuro.app.ui.components.formatMediaFormat
import com.anikuro.app.ui.state.AniKuroUiState

private val GENRES = listOf(
    "Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror",
    "Mecha", "Mystery", "Psychological", "Romance", "Sci-Fi",
    "Slice of Life", "Sports", "Supernatural", "Thriller"
)

private val ANIME_FORMATS = listOf("TV", "MOVIE", "OVA", "ONA", "SPECIAL", "TV_SHORT")
private val MANGA_FORMATS = listOf("MANGA", "NOVEL", "ONE_SHOT")
private val STATUSES = listOf("RELEASING" to "Airing / Publishing", "FINISHED" to "Finished", "NOT_YET_RELEASED" to "Upcoming")
private val SORTS = listOf(
    "TRENDING_DESC" to "Trending",
    "POPULARITY_DESC" to "Most Popular",
    "SCORE_DESC" to "Top Rated",
    "FAVOURITES_DESC" to "Most Favourited",
    "START_DATE_DESC" to "Newest"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    uiState: AniKuroUiState,
    onUpdateFilters: ((SearchFilters) -> SearchFilters, Boolean) -> Unit,
    onResetFilters: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: (UserProfile) -> Unit,
    onOpenAi: () -> Unit
) {
    var showFilterSheet by remember { mutableStateOf(false) }
    val filters = uiState.filters

    Column(modifier = Modifier.fillMaxSize()) {
        // Search Bar + Filter Button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AniKuroSearchBar(
                query = filters.query,
                onQueryChange = { q -> onUpdateFilters({ it.copy(query = q) }, true) },
                placeholder = when (filters.target) {
                    DiscoverSearchTarget.ANIME -> "Search anime..."
                    DiscoverSearchTarget.MANGA -> "Search manga..."
                    DiscoverSearchTarget.USER -> "Search AniList users..."
                },
                modifier = Modifier.weight(1f)
            )

            FilledTonalIconButton(
                onClick = { showFilterSheet = true },
                modifier = Modifier.size(48.dp)
            ) {
                BadgedBox(
                    badge = {
                        if (filters.hasActiveFilters) {
                            Badge()
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "Filters")
                }
            }
        }

        // Content Area with Pull-to-Refresh
        val isRefreshing = uiState.isDiscoverLoading &&
            (uiState.discoverMedia.isNotEmpty() || uiState.discoverUsers.isNotEmpty())
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { onUpdateFilters({ it }, false) },
            modifier = Modifier.weight(1f)
        ) {
            if (filters.target == DiscoverSearchTarget.USER || filters.query.trim().startsWith("@")) {
                UserSearchContent(
                    uiState = uiState,
                    onOpenUser = onOpenUser
                )
            } else {
                MediaCatalogContent(
                    uiState = uiState,
                    onOpenMedia = onOpenMedia,
                    onLoadMore = onLoadMore,
                    onRetry = { onUpdateFilters({ it }, false) }
                )
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            FilterSheetContent(
                filters = filters,
                onApply = { updated ->
                    onUpdateFilters({ updated }, false)
                    showFilterSheet = false
                },
                onReset = {
                    onResetFilters()
                    showFilterSheet = false
                },
                onOpenAi = {
                    showFilterSheet = false
                    onOpenAi()
                }
            )
        }
    }
}

@Composable
private fun MediaCatalogContent(
    uiState: AniKuroUiState,
    onOpenMedia: (MediaItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit
) {
    when {
        uiState.isDiscoverLoading && uiState.discoverMedia.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        uiState.discoverError != null && uiState.discoverMedia.isEmpty() -> {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.CloudOff, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
                    Text(uiState.discoverError, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onRetry) { Text("Retry") }
                }
            }
        }
        uiState.discoverMedia.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No results found", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        else -> {
            val showSpotlight = !uiState.filters.hasActiveFilters && uiState.discoverMedia.size >= 5
            val spotlightItems = remember(uiState.discoverMedia) { uiState.discoverMedia.take(5) }
            val userMap = uiState.allEntriesMap

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (showSpotlight) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SpotlightPager(items = spotlightItems, onOpenMedia = onOpenMedia)
                    }
                }

                items(uiState.discoverMedia, key = { it.id }) { media ->
                    MediaPosterCard(
                        media = media,
                        userEntry = userMap[media.id],
                        onClick = { onOpenMedia(media) }
                    )
                }

                if (uiState.discoverHasNextPage) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isDiscoverLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            } else {
                                FilledTonalButton(onClick = onLoadMore) {
                                    Text("Load More")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightPager(
    items: List<MediaItem>,
    onOpenMedia: (MediaItem) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })

    Column(modifier = Modifier.padding(bottom = 6.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(end = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) { page ->
            val media = items[page]
            Card(
                onClick = { onOpenMedia(media) },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = media.bannerImage ?: media.coverImage.best,
                        contentDescription = media.title.preferred,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                                )
                            )
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "#${page + 1} Trending",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = media.title.preferred,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = media.genres.take(3).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserSearchContent(
    uiState: AniKuroUiState,
    onOpenUser: (UserProfile) -> Unit
) {
    when {
        uiState.filters.query.trim().removePrefix("@").isBlank() -> {
            Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.PersonSearch, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Find AniList Profiles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Type a username above to view their stats, bio, and favorites.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        uiState.isDiscoverLoading && uiState.discoverUsers.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        uiState.discoverUsers.isEmpty() -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No users matched \"${uiState.filters.query}\"", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        else -> {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.discoverUsers, key = { it.id }) { user ->
                    ElevatedCard(
                        onClick = { onOpenUser(user) },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = user.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${user.stats.animeCount} anime • ${user.stats.mangaCount} manga",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterSheetContent(
    filters: SearchFilters,
    onApply: (SearchFilters) -> Unit,
    onReset: () -> Unit,
    onOpenAi: () -> Unit
) {
    var draft by remember(filters) { mutableStateOf(filters) }
    val formatOptions = if (draft.target == DiscoverSearchTarget.MANGA) MANGA_FORMATS else ANIME_FORMATS

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Filters & Sort", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = onReset) { Text("Reset") }
            }
        }

        item {
            Surface(
                onClick = onOpenAi,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kuro-Sensei AI",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Get personalized anime suggestions",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        item {
            Text("Search Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                DiscoverSearchTarget.entries.forEachIndexed { index, target ->
                    SegmentedButton(
                        selected = draft.target == target,
                        onClick = {
                            draft = draft.copy(
                                target = target,
                                format = null,
                                season = null,
                                seasonYear = null
                            )
                        },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = DiscoverSearchTarget.entries.size
                        ),
                        label = {
                            Text(
                                text = when (target) {
                                    DiscoverSearchTarget.ANIME -> "Anime"
                                    DiscoverSearchTarget.MANGA -> "Manga"
                                    DiscoverSearchTarget.USER -> "Profile"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    )
                }
            }
        }

        if (draft.tag != null || draft.studio != null || draft.season != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    draft.tag?.let { t ->
                        InputChip(
                            selected = true,
                            onClick = { draft = draft.copy(tag = null) },
                            label = { Text("Tag: $t") },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp)) }
                        )
                    }
                    draft.studio?.let { s ->
                        InputChip(
                            selected = true,
                            onClick = { draft = draft.copy(studio = null) },
                            label = { Text("Studio: $s") },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (draft.season != null && draft.seasonYear != null) {
                        InputChip(
                            selected = true,
                            onClick = { draft = draft.copy(season = null, seasonYear = null) },
                            label = { Text("${draft.season} ${draft.seasonYear}") },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }

        if (draft.target != DiscoverSearchTarget.USER) {
            item {
                Text("Sort By", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SORTS) { (value, label) ->
                        FilterChip(
                            selected = draft.sort == value,
                            onClick = { draft = draft.copy(sort = value) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                Text("Format", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(formatOptions) { fmt ->
                        FilterChip(
                            selected = draft.format == fmt,
                            onClick = { draft = draft.copy(format = if (draft.format == fmt) null else fmt) },
                            label = { Text(formatMediaFormat(fmt)) }
                        )
                    }
                }
            }

            item {
                Text("Status", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(STATUSES) { (value, label) ->
                        FilterChip(
                            selected = draft.status == value,
                            onClick = { draft = draft.copy(status = if (draft.status == value) null else value) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                Text("Genre", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(GENRES) { g ->
                        FilterChip(
                            selected = draft.genre == g,
                            onClick = { draft = draft.copy(genre = if (draft.genre == g) null else g) },
                            label = { Text(g) }
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = { onApply(draft) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Apply Filters", fontWeight = FontWeight.Bold)
            }
        }
    }
}
