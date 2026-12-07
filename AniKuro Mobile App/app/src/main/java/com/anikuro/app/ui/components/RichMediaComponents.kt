package com.anikuro.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private val MEDIA_TOKEN_REGEX = Regex(
    """img(\d*%?)?\(\s*([^)\s]+)\s*\)|!\[[^\]]*]\(\s*([^)\s]+)\s*\)|webm\(\s*([^)\s]+)\s*\)|youtube\(\s*([^)\s]+)\s*\)|(https?://(?:www\.)?(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/)([a-zA-Z0-9_-]{6,})[^\s]*)|(https?://\S+\.(?:gif|webp|png|jpe?g|avif)(?:\?\S*)?)|(https?://\S+\.(?:mp4|webm|mov|m3u8)(?:\?\S*)?)""",
    RegexOption.IGNORE_CASE
)

private sealed interface RichSegment {
    data class Text(val value: String) : RichSegment
    data class Image(val url: String, val stickerMaxDp: Int? = null) : RichSegment
    data class Video(val url: String) : RichSegment
    data class YouTube(val videoId: String) : RichSegment
}

private fun parseRichSegments(raw: String): List<RichSegment> {
    if (raw.isBlank()) return emptyList()
    val segments = mutableListOf<RichSegment>()
    var cursor = 0
    for (match in MEDIA_TOKEN_REGEX.findAll(raw)) {
        if (match.range.first > cursor) {
            val textPart = raw.substring(cursor, match.range.first).trim()
            if (textPart.isNotEmpty()) {
                segments.add(RichSegment.Text(textPart))
            }
        }
        val imgSize = match.groupValues[1]
        val imgAniListUrl = match.groupValues[2]
        val imgMdUrl = match.groupValues[3]
        val webmUrl = match.groupValues[4]
        val ytTagId = match.groupValues[5]
        val ytUrlId = match.groupValues[7]
        val directImgUrl = match.groupValues[8]
        val directVidUrl = match.groupValues[9]

        when {
            imgAniListUrl.isNotBlank() -> {
                val px = imgSize.takeIf { it.isNotBlank() && !it.endsWith("%") }?.toIntOrNull()
                val stickerDp = if (px != null && px in 32..180) px else null
                segments.add(RichSegment.Image(imgAniListUrl.trim(), stickerDp))
            }
            imgMdUrl.isNotBlank() -> segments.add(RichSegment.Image(imgMdUrl.trim()))
            directImgUrl.isNotBlank() -> segments.add(RichSegment.Image(directImgUrl.trim()))
            webmUrl.isNotBlank() -> segments.add(RichSegment.Video(webmUrl.trim()))
            directVidUrl.isNotBlank() -> segments.add(RichSegment.Video(directVidUrl.trim()))
            ytTagId.isNotBlank() -> {
                val extracted = extractYouTubeId(ytTagId) ?: ytTagId.trim()
                segments.add(RichSegment.YouTube(extracted))
            }
            ytUrlId.isNotBlank() -> segments.add(RichSegment.YouTube(ytUrlId.trim()))
        }
        cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
        val tail = raw.substring(cursor).trim()
        if (tail.isNotEmpty()) {
            segments.add(RichSegment.Text(tail))
        }
    }
    return segments
}

fun extractYouTubeId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.matches(Regex("^[a-zA-Z0-9_-]{11}$"))) return trimmed
    val match = Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/)([a-zA-Z0-9_-]{6,})""")
        .find(trimmed)
    return match?.groupValues?.getOrNull(1)
}

fun formatAniListGifMarkdown(url: String): String = "img(${url.trim()})"

private val INLINE_MD_REGEX = Regex(
    """\*\*\*(.+?)\*\*\*|\*\*(.+?)\*\*|__(.+?)__|~~(.+?)~~|`([^`\n]+)`|\[([^\]]+)]\(([^)\s]+)\)|(?<!\w)\*([^*\n]+)\*(?!\w)|(?<!\w)_([^_\n]+)_(?!\w)"""
)

private fun parseAniListMarkdown(raw: String, linkColor: Color): AnnotatedString {
    val normalized = raw
        .replace("~~~", "")
        .replace(Regex("(?m)^\\s{0,3}#{1,6}\\s+"), "")
        .replace(Regex("(?m)^\\s*>\\s?"), "│ ")
        .replace(Regex("(?m)^\\s*[-*_]{3,}\\s*$"), "")
        .trim()

    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_MD_REGEX.findAll(normalized)) {
            if (match.range.first > cursor) {
                append(normalized.substring(cursor, match.range.first))
            }
            val boldItalic = match.groupValues[1]
            val boldStar = match.groupValues[2]
            val boldUnder = match.groupValues[3]
            val strike = match.groupValues[4]
            val code = match.groupValues[5]
            val linkText = match.groupValues[6]
            val italicStar = match.groupValues[8]
            val italicUnder = match.groupValues[9]

            when {
                boldItalic.isNotEmpty() -> withStyle(
                    SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                ) { append(boldItalic) }
                boldStar.isNotEmpty() -> withStyle(
                    SpanStyle(fontWeight = FontWeight.Bold)
                ) { append(boldStar) }
                boldUnder.isNotEmpty() -> withStyle(
                    SpanStyle(fontWeight = FontWeight.Bold)
                ) { append(boldUnder) }
                strike.isNotEmpty() -> withStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough)
                ) { append(strike) }
                code.isNotEmpty() -> withStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace)
                ) { append(code) }
                linkText.isNotEmpty() -> withStyle(
                    SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                ) { append(linkText) }
                italicStar.isNotEmpty() -> withStyle(
                    SpanStyle(fontStyle = FontStyle.Italic)
                ) { append(italicStar) }
                italicUnder.isNotEmpty() -> withStyle(
                    SpanStyle(fontStyle = FontStyle.Italic)
                ) { append(italicUnder) }
            }
            cursor = match.range.last + 1
        }
        if (cursor < normalized.length) {
            append(normalized.substring(cursor))
        }
    }
}

/**
 * Renders AniList rich text containing embedded images, stickers (`img150(url)`),
 * animated GIFs, direct videos (`webm(url)` / `.mp4`), and YouTube embeds (`youtube(id)`).
 */
@Composable
fun RichTextWithMedia(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxTextLines: Int = Int.MAX_VALUE,
    maxMediaCount: Int = Int.MAX_VALUE,
    mediaMaxHeightDp: Int = 240
) {
    val segments = remember(text) { parseRichSegments(text) }
    if (segments.isEmpty()) return

    val linkColor = MaterialTheme.colorScheme.primary
    var mediaShown = 0
    var textShown = false

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is RichSegment.Text -> {
                    if (maxTextLines == Int.MAX_VALUE || !textShown) {
                        textShown = true
                        val formatted = remember(segment.value, linkColor) {
                            parseAniListMarkdown(segment.value, linkColor)
                        }
                        if (formatted.isNotEmpty()) {
                            Text(
                                text = formatted,
                                style = style,
                                color = color,
                                maxLines = maxTextLines,
                                overflow = if (maxTextLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                is RichSegment.Image -> {
                    if (mediaShown < maxMediaCount) {
                        mediaShown++
                        RichImageOrStickerCard(
                            url = segment.url,
                            stickerMaxDp = segment.stickerMaxDp,
                            maxHeightDp = mediaMaxHeightDp
                        )
                    }
                }
                is RichSegment.Video -> {
                    if (mediaShown < maxMediaCount) {
                        mediaShown++
                        RichVideoCard(url = segment.url, maxHeightDp = mediaMaxHeightDp)
                    }
                }
                is RichSegment.YouTube -> {
                    if (mediaShown < maxMediaCount) {
                        mediaShown++
                        RichYouTubeCard(videoId = segment.videoId)
                    }
                }
            }
        }
    }
}

@Composable
private fun RichImageOrStickerCard(
    url: String,
    stickerMaxDp: Int? = null,
    maxHeightDp: Int
) {
    val isGif = remember(url) {
        url.contains(".gif", ignoreCase = true) ||
            url.contains("giphy", ignoreCase = true) ||
            url.contains("tenor", ignoreCase = true)
    }

    val boxModifier = if (stickerMaxDp != null) {
        Modifier
            .widthIn(max = stickerMaxDp.dp)
            .heightIn(max = stickerMaxDp.dp)
            .clip(RoundedCornerShape(12.dp))
    } else {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    }

    Box(modifier = boxModifier) {
        AsyncImage(
            model = url,
            contentDescription = if (isGif) "GIF" else if (stickerMaxDp != null) "Sticker" else "Image",
            contentScale = ContentScale.Fit,
            modifier = if (stickerMaxDp != null) {
                Modifier.sizeIn(minWidth = 64.dp, minHeight = 64.dp, maxWidth = stickerMaxDp.dp, maxHeight = stickerMaxDp.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp, max = maxHeightDp.dp)
            }
        )
        if (isGif && stickerMaxDp == null) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = "GIF",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun RichVideoCard(
    url: String,
    maxHeightDp: Int
) {
    val context = LocalContext.current
    var isPlayingInline by remember(url) { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(maxHeightDp.coerceAtMost(220).dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
    ) {
        if (isPlayingInline) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.parse(url))
                        setOnPreparedListener { mp ->
                            mp.isLooping = true
                            start()
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { isPlayingInline = true }
                    .padding(16.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    shape = CircleShape,
                    modifier = Modifier.size(54.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play Video",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Tap to play video",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = "VIDEO",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        IconButton(
            onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (_: ActivityNotFoundException) {
                }
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open video externally",
                tint = Color.White
            )
        }
    }
}

@Composable
private fun RichYouTubeCard(videoId: String) {
    val context = LocalContext.current
    val thumbUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
    val watchUrl = "https://www.youtube.com/watch?v=$videoId"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black)
            .clickable {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(watchUrl)))
                } catch (_: ActivityNotFoundException) {
                }
            }
    ) {
        AsyncImage(
            model = thumbUrl,
            contentDescription = "YouTube Video",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
        )
        Surface(
            color = Color(0xFFFF0000),
            shape = CircleShape,
            modifier = Modifier
                .size(54.dp)
                .align(Alignment.Center)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Watch on YouTube",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Surface(
            color = Color.Black.copy(alpha = 0.7f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = "YOUTUBE",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private val REACTION_CATEGORIES = listOf(
    "happy", "laugh", "clap", "thumbsup", "hug", "wave",
    "cry", "angry", "blush", "pat", "wink", "dance",
    "smug", "facepalm", "nod", "shocked"
)

private val gifHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
}

private data class ReactionGifItem(
    val url: String,
    val animeName: String
)

private suspend fun fetchReactionGifs(category: String): List<ReactionGifItem> = withContext(Dispatchers.IO) {
    val request = Request.Builder()
        .url("https://nekos.best/api/v2/$category?amount=10")
        .header("User-Agent", "AniKuro/1.0")
        .build()
    gifHttpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw IllegalStateException("GIF fetch failed (${response.code})")
        }
        val json = JSONObject(response.body?.string().orEmpty())
        val arr = json.optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url")
                if (url.startsWith("http")) {
                    add(
                        ReactionGifItem(
                            url = url,
                            animeName = obj.optString("anime_name", category)
                        )
                    )
                }
            }
        }
    }
}

/**
 * Multi-tab media picker allowing users to insert GIFs, Images, Stickers, or Videos/YouTube links
 * into Community Feed posts/comments and Community Reviews.
 */
@Composable
fun MediaPickerDialog(
    onDismiss: () -> Unit,
    onSelectMarkdown: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("GIFs", "Image / Sticker", "Video")

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.84f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.PermMedia,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Add Media",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> GifPickerTabContent(
                        onInsertUrl = { url -> onSelectMarkdown("img(${url.trim()})") }
                    )
                    1 -> ImageStickerTabContent(
                        onInsertImage = { url -> onSelectMarkdown("img(${url.trim()})") },
                        onInsertSticker = { url -> onSelectMarkdown("img140(${url.trim()})") }
                    )
                    2 -> VideoTabContent(
                        onInsertVideo = { url -> onSelectMarkdown("webm(${url.trim()})") },
                        onInsertYouTube = { id -> onSelectMarkdown("youtube(${id.trim()})") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.GifPickerTabContent(
    onInsertUrl: (String) -> Unit
) {
    var customUrl by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("happy") }
    var gifs by remember { mutableStateOf<List<ReactionGifItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedCategory) {
        isLoading = true
        loadError = null
        try {
            gifs = fetchReactionGifs(selectedCategory)
        } catch (e: Exception) {
            loadError = e.message ?: "Could not load reaction GIFs"
            gifs = emptyList()
        } finally {
            isLoading = false
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = customUrl,
            onValueChange = { customUrl = it },
            placeholder = { Text("Paste any GIF URL (https://...)") },
            singleLine = true,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp)
        )
        Button(
            onClick = { onInsertUrl(customUrl) },
            enabled = customUrl.trim().startsWith("http")
        ) {
            Text("Insert")
        }
    }

    if (customUrl.trim().startsWith("http")) {
        RichImageOrStickerCard(url = customUrl.trim(), maxHeightDp = 120)
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(REACTION_CATEGORIES) { category ->
            FilterChip(
                selected = selectedCategory == category,
                onClick = { selectedCategory = category },
                label = {
                    Text(
                        text = category.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            )
        }
    }

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
    ) {
        when {
            isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            loadError != null -> Text(
                text = "$loadError\nYou can still paste any GIF URL above.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center)
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(gifs, key = { it.url }) { gif ->
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInsertUrl(gif.url) }
                    ) {
                        Column {
                            AsyncImage(
                                model = gif.url,
                                contentDescription = gif.animeName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(115.dp)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            )
                            Text(
                                text = gif.animeName,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageStickerTabContent(
    onInsertImage: (String) -> Unit,
    onInsertSticker: (String) -> Unit
) {
    var imageUrl by remember { mutableStateOf("") }
    val valid = imageUrl.trim().startsWith("http")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Paste any direct Image or Sticker URL (PNG, JPG, WebP, GIF).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = imageUrl,
            onValueChange = { imageUrl = it },
            label = { Text("Image / Sticker URL") },
            placeholder = { Text("https://...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        if (valid) {
            RichImageOrStickerCard(url = imageUrl.trim(), maxHeightDp = 200)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { onInsertSticker(imageUrl) },
                enabled = valid,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.EmojiEmotions, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Insert Sticker")
            }
            Button(
                onClick = { onInsertImage(imageUrl) },
                enabled = valid,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Insert Image")
            }
        }
    }
}

@Composable
private fun VideoTabContent(
    onInsertVideo: (String) -> Unit,
    onInsertYouTube: (String) -> Unit
) {
    var videoInput by remember { mutableStateOf("") }
    val trimmed = videoInput.trim()
    val ytId = remember(trimmed) { extractYouTubeId(trimmed) }
    val isDirectVideo = trimmed.startsWith("http") && ytId == null

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Paste a direct video URL (.mp4, .webm) or a YouTube link / video ID.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = videoInput,
            onValueChange = { videoInput = it },
            label = { Text("Video URL or YouTube Link") },
            placeholder = { Text("https://...mp4 or https://youtu.be/...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        if (ytId != null) {
            RichYouTubeCard(videoId = ytId)
        } else if (isDirectVideo) {
            RichVideoCard(url = trimmed, maxHeightDp = 180)
        }
        Button(
            onClick = {
                if (ytId != null) onInsertYouTube(ytId)
                else if (isDirectVideo) onInsertVideo(trimmed)
            },
            enabled = ytId != null || isDirectVideo,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (ytId != null) "Insert YouTube Video" else "Insert Video")
        }
    }
}
