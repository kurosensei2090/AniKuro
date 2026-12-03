package com.anikuro.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PermMedia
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
import com.anikuro.app.data.model.ActivityItem
import com.anikuro.app.data.model.ActivityReply
import com.anikuro.app.data.model.MediaItem
import com.anikuro.app.ui.components.MediaPickerDialog
import com.anikuro.app.ui.components.RichTextWithMedia
import com.anikuro.app.ui.components.formatRelativeTime
import com.anikuro.app.ui.state.AniKuroUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    uiState: AniKuroUiState,
    onToggleFollowing: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onToggleLike: (ActivityItem) -> Unit,
    onOpenComments: (ActivityItem) -> Unit,
    onCloseComments: () -> Unit,
    onPostReply: (Int, String) -> Unit,
    onCreatePost: (String, () -> Unit) -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: (Int, String) -> Unit,
    onRequireLogin: () -> Unit
) {
    var showNewPostDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Community Feed",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            FilledTonalIconButton(
                onClick = {
                    if (uiState.token.isNullOrBlank()) onRequireLogin() else showNewPostDialog = true
                }
            ) {
                Icon(Icons.Rounded.EditNote, contentDescription = "Write Post")
            }
        }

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
                                onOpenComments = { onOpenComments(item) },
                                onOpenMedia = onOpenMedia,
                                onOpenUser = { onOpenUser(item.userId, item.userName) }
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.selectedActivity?.let { activeActivity ->
        ActivityCommentsSheet(
            activity = activeActivity,
            replies = uiState.activityReplies,
            isLoading = uiState.isRepliesLoading,
            isPosting = uiState.isPostingReply,
            isLoggedIn = !uiState.token.isNullOrBlank(),
            onPostReply = { text -> onPostReply(activeActivity.id, text) },
            onLike = { onToggleLike(activeActivity) },
            onOpenMedia = { media ->
                onCloseComments()
                onOpenMedia(media)
            },
            onOpenUser = { id, name ->
                onCloseComments()
                onOpenUser(id, name)
            },
            onRequireLogin = onRequireLogin,
            onDismiss = onCloseComments
        )
    }

    if (showNewPostDialog) {
        var postText by remember { mutableStateOf("") }
        var isSubmitting by remember { mutableStateOf(false) }
        var showGifPicker by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!isSubmitting) showNewPostDialog = false },
            title = { Text("New Community Post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = postText,
                        onValueChange = { postText = it },
                        placeholder = { Text("Share your thoughts, GIFs, images, or videos...") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FilledTonalButton(
                        onClick = { showGifPicker = true },
                        enabled = !isSubmitting
                    ) {
                        Icon(Icons.Rounded.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add GIF / Image / Video")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = postText.isNotBlank() && !isSubmitting,
                    onClick = {
                        isSubmitting = true
                        onCreatePost(postText) {
                            isSubmitting = false
                            showNewPostDialog = false
                        }
                    }
                ) {
                    Text(if (isSubmitting) "Posting..." else "Post")
                }
            },
            dismissButton = {
                if (!isSubmitting) {
                    TextButton(onClick = { showNewPostDialog = false }) { Text("Cancel") }
                }
            }
        )
        if (showGifPicker) {
            MediaPickerDialog(
                onDismiss = { showGifPicker = false },
                onSelectMarkdown = { md ->
                    postText = if (postText.isBlank()) md else "$postText\n$md"
                    showGifPicker = false
                }
            )
        }
    }
}

@Composable
private fun ActivityCard(
    item: ActivityItem,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: () -> Unit
) {
    ElevatedCard(
        onClick = onOpenComments,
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
                RichTextWithMedia(
                    text = item.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxTextLines = 6,
                    maxMediaCount = 1,
                    mediaMaxHeightDp = 190
                )
            }

            val media = item.media
            if (media != null) {
                Spacer(Modifier.height(10.dp))
                ActivityMediaPreview(media = media, status = item.status, progress = item.progress, onClick = { onOpenMedia(media) })
            }

            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onOpenComments) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Comments",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("${item.replyCount}")
                }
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

@Composable
private fun ActivityMediaPreview(
    media: MediaItem,
    status: String?,
    progress: String?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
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
                    status?.let { append(it.replaceFirstChar { c -> c.uppercase() }) }
                    if (!progress.isNullOrBlank()) {
                        append(" ")
                        append(progress)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityCommentsSheet(
    activity: ActivityItem,
    replies: List<ActivityReply>,
    isLoading: Boolean,
    isPosting: Boolean,
    isLoggedIn: Boolean,
    onPostReply: (String) -> Unit,
    onLike: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onOpenUser: (Int, String) -> Unit,
    onRequireLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var replyText by remember { mutableStateOf("") }
    var showGifPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .imePadding()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Full Original Post
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenUser(activity.userId, activity.userName) }
                        ) {
                            AsyncImage(
                                model = activity.userAvatar,
                                contentDescription = activity.userName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(activity.userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = formatRelativeTime(activity.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = onLike) {
                                Icon(
                                    imageVector = if (activity.isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = if (activity.isLiked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("${activity.likeCount}")
                            }
                        }

                        if (!activity.text.isNullOrBlank()) {
                            RichTextWithMedia(
                                text = activity.text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        activity.media?.let { media ->
                            ActivityMediaPreview(
                                media = media,
                                status = activity.status,
                                progress = activity.progress,
                                onClick = { onOpenMedia(media) }
                            )
                        }

                        HorizontalDivider()
                        Text(
                            text = "Comments (${replies.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isLoading) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (replies.isEmpty()) {
                    item {
                        Text(
                            text = "No comments yet. Be the first to reply!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(replies, key = { it.id }) { reply ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { onOpenUser(reply.userId, reply.userName) }
                                ) {
                                    AsyncImage(
                                        model = reply.userAvatar,
                                        contentDescription = reply.userName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = reply.userName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatRelativeTime(reply.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                RichTextWithMedia(
                                    text = reply.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    mediaMaxHeightDp = 200
                                )
                            }
                        }
                    }
                }
            }

            // Comment Composer Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 2.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    IconButton(
                        enabled = !isPosting,
                        onClick = {
                            if (!isLoggedIn) {
                                onRequireLogin()
                            } else {
                                showGifPicker = true
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PermMedia,
                            contentDescription = "Add Media",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = {
                            Text(if (isLoggedIn) "Write a comment or add media..." else "Sign in to comment")
                        },
                        enabled = isLoggedIn && !isPosting,
                        maxLines = 3,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        enabled = !isPosting && (!isLoggedIn || replyText.isNotBlank()),
                        onClick = {
                            if (!isLoggedIn) {
                                onRequireLogin()
                            } else {
                                val text = replyText
                                replyText = ""
                                onPostReply(text)
                            }
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        if (isPosting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send Comment")
                        }
                    }
                }
            }
        }
    }

    if (showGifPicker) {
        MediaPickerDialog(
            onDismiss = { showGifPicker = false },
            onSelectMarkdown = { md ->
                replyText = if (replyText.isBlank()) md else "$replyText\n$md"
                showGifPicker = false
            }
        )
    }
}
