package com.anikuro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anikuro.app.data.model.ActivityItem
import com.anikuro.app.data.model.MediaItem
import com.anikuro.app.ui.components.formatRelativeTime
import com.anikuro.app.ui.state.AniKuroUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: AniKuroUiState,
    onToggleFollowing: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onToggleLike: (ActivityItem) -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: (Int, String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Community Feed",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            SegmentedButton(
                selected = !uiState.feedFollowingOnly,
                onClick = { onToggleFollowing(false) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("Global", fontWeight = FontWeight.SemiBold) }
            )
            SegmentedButton(
                selected = uiState.feedFollowingOnly,
                onClick = { onToggleFollowing(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text("Following", fontWeight = FontWeight.SemiBold) }
            )
        }

        PullToRefreshBox(
            isRefreshing = uiState.isFeedLoading && uiState.activities.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f)
        ) {
            when {
                uiState.isFeedLoading && uiState.activities.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.feedError != null && uiState.activities.isEmpty() -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(uiState.feedError, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = onRefresh) { Text("Retry") }
                        }
                    }
                }
                uiState.activities.isEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item {
                            Text("No recent activity", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(uiState.activities, key = { it.id }) { item ->
                            ActivityCard(
                                item = item,
                                onLike = { onToggleLike(item) },
                                onOpenMedia = onOpenMedia,
                                onOpenUser = { onOpenUser(item.userId, item.userName) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityCard(
    item: ActivityItem,
    onLike: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUser)
            ) {
                AsyncImage(
                    model = item.userAvatar,
                    contentDescription = item.userName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = formatRelativeTime(item.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!item.text.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val media = item.media
            if (media != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    onClick = { onOpenMedia(media) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        AsyncImage(
                            model = media.coverImage.best,
                            contentDescription = media.title.preferred,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(46.dp)
                                .height(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val statusText = buildString {
                                item.status?.let { append(it.replaceFirstChar { c -> c.uppercase() }) }
                                if (!item.progress.isNullOrBlank()) {
                                    append(" ")
                                    append(item.progress)
                                }
                            }
                            if (statusText.isNotBlank()) {
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = media.title.preferred,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onLike) {
                    Icon(
                        imageVector = if (item.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (item.isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("${item.likeCount}")
                }
            }
        }
    }
}
