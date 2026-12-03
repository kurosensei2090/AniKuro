package com.anikuro.app.ui.modals

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.anikuro.app.data.model.*
import com.anikuro.app.ui.components.MediaPickerDialog
import com.anikuro.app.ui.components.MediaPosterCard
import com.anikuro.app.ui.components.RichTextWithMedia
import com.anikuro.app.ui.components.formatCountdown
import com.anikuro.app.ui.components.formatMediaFormat
import com.anikuro.app.ui.components.formatMediaStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MediaDetailSheet(
    media: MediaItem,
    detail: MediaDetail?,
    isLoading: Boolean,
    userEntry: UserListEntry?,
    isLoggedIn: Boolean,
    canGoBack: Boolean = false,
    onBack: () -> Unit = {},
    onDismiss: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onSaveEntry: (WatchStatus, Int, Double, String) -> Unit,
    onDeleteEntry: (UserListEntry) -> Unit,
    onToggleFavourite: () -> Unit = {},
    onFilterBy: (SearchFilters) -> Unit = {},
    onSubmitReview: (String, String, Int, Boolean, (String?) -> Unit) -> Unit = { _, _, _, _, cb -> cb(null) },
    onRequireLogin: () -> Unit
) {
    val mediaTarget = if (media.type == MediaType.MANGA) DiscoverSearchTarget.MANGA else DiscoverSearchTarget.ANIME
    var showTrackEditor by remember { mutableStateOf(false) }
    var expandSynopsis by remember { mutableStateOf(false) }
    var selectedReview by remember { mutableStateOf<ReviewItem?>(null) }
    var showReviewComposer by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Dialog(
        onDismissRequest = if (canGoBack) onBack else onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 32.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
            // Header Banner + Cover
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    ) {
                        AsyncImage(
                            model = media.bannerImage ?: media.coverImage.best,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.4f),
                                            MaterialTheme.colorScheme.background
                                        )
                                    )
                                )
                        )
                        if (canGoBack) {
                            FilledTonalIconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .padding(14.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                            }
                        }
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(14.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 135.dp)
                    ) {
                        AsyncImage(
                            model = media.coverImage.best,
                            contentDescription = media.title.preferred,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(106.dp)
                                .height(152.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = media.title.preferred,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (media.title.romaji.isNotBlank() && media.title.romaji != media.title.preferred) {
                                Text(
                                    text = media.title.romaji,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                media.averageScore?.let { score ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("${score}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                media.format?.let { fmt ->
                                    Surface(
                                        onClick = { onFilterBy(SearchFilters(target = mediaTarget, format = fmt)) },
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = formatMediaFormat(fmt),
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons (Track + Trailer)
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = {
                            if (isLoggedIn) showTrackEditor = true else onRequireLogin()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(
                            imageVector = if (userEntry != null) Icons.Rounded.Edit else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (userEntry != null) {
                                "${userEntry.status.labelFor(media.type)} (${userEntry.progress}/${media.totalUnits ?: "?"})"
                            } else {
                                "Add to List"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalIconButton(
                        onClick = {
                            if (isLoggedIn) onToggleFavourite() else onRequireLogin()
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (media.isFavourite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (media.isFavourite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val trailer = media.trailer
                    if (trailer != null && trailer.site.equals("youtube", ignoreCase = true)) {
                        FilledTonalButton(
                            onClick = {
                                val ytUri = Uri.parse("https://www.youtube.com/watch?v=${trailer.id}")
                                val ytIntent = Intent(Intent.ACTION_VIEW, ytUri).apply {
                                    setPackage("com.google.android.youtube")
                                }
                                try {
                                    context.startActivity(ytIntent)
                                } catch (_: ActivityNotFoundException) {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, ytUri))
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Trailer", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Next Airing Countdown
            media.nextAiringEpisode?.let { next ->
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Episode ${next.episode} airing in ${formatCountdown(next.timeUntilAiring)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Quick Metadata Row
            item {
                val metaChips: List<Triple<String, String, (() -> Unit)?>> = buildList {
                    media.status?.let { st ->
                        add(Triple("Status", formatMediaStatus(st)) {
                            onFilterBy(SearchFilters(target = mediaTarget, status = st))
                        })
                    }
                    media.totalUnits?.let {
                        add(Triple(if (media.type == MediaType.MANGA) "Chapters" else "Episodes", it.toString(), null))
                    }
                    media.duration?.let { add(Triple("Duration", "${it}m", null)) }
                    if (media.season != null && media.seasonYear != null) {
                        val seasonLabel = "${media.season.lowercase().replaceFirstChar { it.uppercase() }} ${media.seasonYear}"
                        add(Triple("Season", seasonLabel) {
                            onFilterBy(SearchFilters(target = DiscoverSearchTarget.ANIME, season = media.season, seasonYear = media.seasonYear))
                        })
                    }
                    media.studios.forEach { studioName ->
                        add(Triple("Studio", studioName) {
                            onFilterBy(SearchFilters(target = DiscoverSearchTarget.ANIME, studio = studioName))
                        })
                    }
                    media.popularity?.let { pop ->
                        add(Triple("Popularity", String.format(Locale.US, "%,d", pop), null))
                    }
                    media.favourites?.let { favs ->
                        add(Triple("Likes", String.format(Locale.US, "%,d", favs), null))
                    }
                }
                if (metaChips.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(metaChips) { (label, value, onClick) ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(12.dp),
                                modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Genres
            if (media.genres.isNotEmpty()) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        media.genres.forEach { genre ->
                            AssistChip(
                                onClick = { onFilterBy(SearchFilters(target = mediaTarget, genre = genre)) },
                                label = { Text(genre, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                }
            }

            // Tags
            if (detail != null && detail.tags.isNotEmpty()) {
                item {
                    var showSpoilerTags by remember { mutableStateOf(false) }
                    val visibleTags = detail.tags.filter { !it.isSpoiler || showSpoilerTags }
                    val hasSpoilers = detail.tags.any { it.isSpoiler }

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Tags", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (hasSpoilers) {
                                TextButton(onClick = { showSpoilerTags = !showSpoilerTags }) {
                                    Text(if (showSpoilerTags) "Hide spoilers" else "Show spoilers")
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            visibleTags.forEach { tag ->
                                Surface(
                                    onClick = { onFilterBy(SearchFilters(target = mediaTarget, tag = tag.name)) },
                                    color = if (tag.isSpoiler) {
                                        MaterialTheme.colorScheme.errorContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = tag.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (tag.isSpoiler) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (tag.rank > 0) {
                                            Text(
                                                text = "${tag.rank}%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (tag.isSpoiler) MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Synopsis
            if (!media.description.isNullOrBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .clickable { expandSynopsis = !expandSynopsis }
                    ) {
                        Text("Synopsis", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = media.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (expandSynopsis) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (expandSynopsis) "Show less" else "Read more",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            if (isLoading && detail == null) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            // Characters
            if (detail != null && detail.characters.isNotEmpty()) {
                item {
                    DetailSectionTitle("Characters")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(detail.characters, key = { it.id }) { char ->
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.width(110.dp)
                            ) {
                                Column {
                                    AsyncImage(
                                        model = char.imageUrl,
                                        contentDescription = char.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(130.dp)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    )
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(
                                            text = char.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        char.voiceActorName?.let { va ->
                                            Text(
                                                text = va,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }

            // Staff
            if (detail != null && detail.staff.isNotEmpty()) {
                item {
                    DetailSectionTitle("Staff")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(detail.staff, key = { "${it.id}_${it.role}" }) { s ->
                            ElevatedCard(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.width(105.dp)
                            ) {
                                Column {
                                    AsyncImage(
                                        model = s.imageUrl,
                                        contentDescription = s.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(115.dp)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    )
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text(s.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        s.role?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Relations
            if (detail != null && detail.relations.isNotEmpty()) {
                item {
                    DetailSectionTitle("Relations")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(detail.relations, key = { "${it.relationType}_${it.media.id}" }) { rel ->
                            Column(modifier = Modifier.width(120.dp)) {
                                Text(
                                    text = rel.relationType,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                                MediaPosterCard(media = rel.media, onClick = { onOpenMedia(rel.media) })
                            }
                        }
                    }
                }
            }

            // Recommendations
            if (detail != null && detail.recommendations.isNotEmpty()) {
                item {
                    DetailSectionTitle("Recommendations")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(detail.recommendations, key = { it.id }) { rec ->
                            Box(modifier = Modifier.width(120.dp)) {
                                MediaPosterCard(media = rec, onClick = { onOpenMedia(rec) })
                            }
                        }
                    }
                }
            }

            // Reviews
            if (detail != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Community Reviews",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        FilledTonalButton(
                            onClick = {
                                if (isLoggedIn) showReviewComposer = true else onRequireLogin()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Write Review", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (detail.reviews.isEmpty()) {
                    item {
                        Text(
                            text = "No community reviews yet. Be the first to write one!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    items(detail.reviews, key = { it.id }) { rev ->
                    ElevatedCard(
                        onClick = { selectedReview = rev },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = rev.userAvatar,
                                    contentDescription = rev.userName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(rev.userName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "${rev.score}/100",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (rev.summary.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(rev.summary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            if (rev.body.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                RichTextWithMedia(
                                    text = rev.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxTextLines = 4,
                                    maxMediaCount = 1,
                                    mediaMaxHeightDp = 160
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Read full review",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
    }

    val activeReview = selectedReview
    if (activeReview != null) {
        ReviewDetailSheet(
            review = activeReview,
            onDismiss = { selectedReview = null }
        )
    }

    if (showReviewComposer) {
        ReviewComposerSheet(
            mediaTitle = media.title.english ?: media.title.romaji ?: media.title.native ?: "Media",
            onDismiss = { showReviewComposer = false },
            onSubmit = { summary, body, score, isPrivate, onComplete ->
                onSubmitReview(summary, body, score, isPrivate) { error ->
                    if (error == null) {
                        showReviewComposer = false
                    }
                    onComplete(error)
                }
            }
        )
    }

    if (showTrackEditor) {
        TrackEditorSheet(
            media = media,
            existingEntry = userEntry,
            onDismiss = { showTrackEditor = false },
            onSave = { status, progress, score, notes ->
                onSaveEntry(status, progress, score, notes)
                showTrackEditor = false
            },
            onDelete = { entry ->
                onDeleteEntry(entry)
                showTrackEditor = false
            }
        )
    }
}

@Composable
private fun DetailSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrackEditorSheet(
    media: MediaItem,
    existingEntry: UserListEntry?,
    onDismiss: () -> Unit,
    onSave: (WatchStatus, Int, Double, String) -> Unit,
    onDelete: (UserListEntry) -> Unit
) {
    var status by remember { mutableStateOf(existingEntry?.status ?: WatchStatus.CURRENT) }
    var progress by remember { mutableIntStateOf(existingEntry?.progress ?: 0) }
    var score by remember { mutableFloatStateOf((existingEntry?.score ?: 0.0).toFloat()) }
    var notes by remember { mutableStateOf(existingEntry?.notes.orEmpty()) }
    val maxUnits = media.totalUnits

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp)
        ) {
            Text(
                text = "Track ${media.title.preferred}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Status Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(WatchStatus.entries) { s ->
                    FilterChip(
                        selected = status == s,
                        onClick = { status = s },
                        label = { Text(s.labelFor(media.type)) }
                    )
                }
            }

            // Progress Stepper
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (media.type == MediaType.MANGA) "Chapters" else "Episodes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalIconButton(
                        onClick = { if (progress > 0) progress-- }
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                    }
                    Text(
                        text = "$progress / ${maxUnits ?: "?"}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilledTonalIconButton(
                        onClick = {
                            if (maxUnits == null || progress < maxUnits) progress++
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase")
                    }
                }
            }

            // Score Slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Score", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (score <= 0f) "Not Scored" else String.format(Locale.US, "%.1f / 10", score),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = score,
                    onValueChange = { score = (Math.round(it * 2f) / 2f) },
                    valueRange = 0f..10f,
                    steps = 19
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                if (existingEntry != null) {
                    OutlinedButton(
                        onClick = { onDelete(existingEntry) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove")
                    }
                }
                Button(
                    onClick = { onSave(status, progress, score.toDouble(), notes) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewDetailSheet(
    review: ReviewItem,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = review.userAvatar,
                        contentDescription = review.userName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(review.userName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (review.ratingAmount > 0) {
                            Text(
                                text = "${review.rating} / ${review.ratingAmount} found helpful",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "${review.score}/100",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (review.summary.isNotBlank()) {
                item {
                    Text(
                        text = review.summary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                RichTextWithMedia(
                    text = review.body.ifBlank { review.summary },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewComposerSheet(
    mediaTitle: String,
    onDismiss: () -> Unit,
    onSubmit: (summary: String, body: String, score: Int, isPrivate: Boolean, onComplete: (String?) -> Unit) -> Unit
) {
    var summary by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var score by remember { mutableFloatStateOf(75f) }
    var isPrivate by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showGifPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Write Community Review",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = mediaTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = summary,
                    onValueChange = {
                        summary = it
                        errorMessage = null
                    },
                    label = { Text("Summary") },
                    placeholder = { Text("Short headline (at least 20 characters on AniList)") },
                    supportingText = { Text("${summary.trim().length} / 20+ min chars") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = body,
                        onValueChange = {
                            body = it
                            errorMessage = null
                        },
                        label = { Text("Review Body") },
                        placeholder = { Text("Share your detailed thoughts or add GIFs...") },
                        supportingText = { Text("${body.trim().length} / 2200+ AniList min chars") },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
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
            }

            item {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Score", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${score.toInt()} / 100",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = score,
                        onValueChange = { score = it },
                        valueRange = 0f..100f
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Private Review", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Only visible to you on AniList",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it }
                    )
                }
            }

            if (errorMessage != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSubmitting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            isSubmitting = true
                            errorMessage = null
                            onSubmit(summary.trim(), body.trim(), score.toInt(), isPrivate) { err ->
                                isSubmitting = false
                                if (err != null) {
                                    errorMessage = err
                                }
                            }
                        },
                        enabled = !isSubmitting && summary.isNotBlank() && body.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Post Review")
                    }
                }
            }
        }
    }

    if (showGifPicker) {
        MediaPickerDialog(
            onDismiss = { showGifPicker = false },
            onSelectMarkdown = { md ->
                body = if (body.isBlank()) md else "$body\n\n$md"
                errorMessage = null
                showGifPicker = false
            }
        )
    }
}
