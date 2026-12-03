package com.anikuro.app.data.model

enum class MediaType { ANIME, MANGA }

enum class DiscoverSearchTarget { ANIME, MANGA, USER }

enum class WatchStatus(val apiValue: String, val animeLabel: String, val mangaLabel: String) {
    CURRENT("CURRENT", "Watching", "Reading"),
    PLANNING("PLANNING", "Plan to Watch", "Plan to Read"),
    COMPLETED("COMPLETED", "Completed", "Completed"),
    PAUSED("PAUSED", "On Hold", "On Hold"),
    DROPPED("DROPPED", "Dropped", "Dropped"),
    REPEATING("REPEATING", "Rewatching", "Rereading");

    fun labelFor(type: MediaType): String = if (type == MediaType.MANGA) mangaLabel else animeLabel

    companion object {
        fun fromApi(value: String?): WatchStatus =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: PLANNING
    }
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppThemeStyle(val label: String) {
    DEFAULT("Default"),
    DYNAMIC("Dynamic"),
    CLOUDFLARE("Cloudflare"),
    COTTON_CANDY("Cotton Candy"),
    DOOM("Doom"),
    GREEN_APPLE("Green Apple"),
    LAVENDER("Lavender"),
    MATRIX("Matrix"),
    MIDNIGHT_DUSK("Midnight Dusk"),
    MOCHA("Mocha"),
    SAPPHIRE("Sapphire"),
    NORD("Nord"),
    STRAWBERRY_DAIQUIRI("Strawberry\nDaiquiri"),
    TAKO("Tako"),
    TEAL_TURQUOISE("Teal & Turquoise"),
    TIDAL_WAVE("Tidal Wave"),
    YIN_YANG("Yin & Yang"),
    YOTSUBA("Yotsuba"),
    MONOCHROME("Monochrome")
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val themeStyle: AppThemeStyle = AppThemeStyle.DYNAMIC,
    val pureBlackDarkMode: Boolean = false,
    val appLockEnabled: Boolean = false
)

data class MediaTitle(
    val romaji: String = "",
    val english: String? = null,
    val native: String? = null
) {
    val preferred: String
        get() = english?.takeIf { it.isNotBlank() }
            ?: romaji.takeIf { it.isNotBlank() }
            ?: native.orEmpty()
}

data class CoverImage(
    val extraLarge: String? = null,
    val large: String? = null,
    val medium: String? = null,
    val color: String? = null
) {
    val best: String? get() = extraLarge ?: large ?: medium
}

data class NextAiringEpisode(
    val episode: Int,
    val airingAt: Long,
    val timeUntilAiring: Long
)

data class TrailerInfo(
    val id: String,
    val site: String,
    val thumbnail: String? = null
)

data class MediaItem(
    val id: Int,
    val type: MediaType = MediaType.ANIME,
    val title: MediaTitle,
    val coverImage: CoverImage,
    val bannerImage: String? = null,
    val description: String? = null,
    val format: String? = null,
    val status: String? = null,
    val episodes: Int? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val duration: Int? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val averageScore: Int? = null,
    val meanScore: Int? = null,
    val popularity: Int? = null,
    val favourites: Int? = null,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val nextAiringEpisode: NextAiringEpisode? = null,
    val trailer: TrailerInfo? = null,
    val isFavourite: Boolean = false
) {
    val totalUnits: Int?
        get() = if (type == MediaType.MANGA) chapters else episodes
}

data class CharacterEdge(
    val id: Int,
    val name: String,
    val imageUrl: String?,
    val role: String?,
    val voiceActorName: String? = null,
    val voiceActorImage: String? = null
)

data class StaffEdge(
    val id: Int,
    val name: String,
    val imageUrl: String?,
    val role: String?
)

data class RelationEdge(
    val relationType: String,
    val media: MediaItem
)

data class ReviewItem(
    val id: Int,
    val summary: String,
    val body: String,
    val score: Int,
    val rating: Int,
    val ratingAmount: Int,
    val userName: String,
    val userAvatar: String?
)

data class MediaTag(
    val name: String,
    val rank: Int = 0,
    val isSpoiler: Boolean = false
)

data class MediaDetail(
    val media: MediaItem,
    val tags: List<MediaTag> = emptyList(),
    val characters: List<CharacterEdge> = emptyList(),
    val staff: List<StaffEdge> = emptyList(),
    val relations: List<RelationEdge> = emptyList(),
    val recommendations: List<MediaItem> = emptyList(),
    val reviews: List<ReviewItem> = emptyList()
)

data class UserListEntry(
    val entryId: Int,
    val media: MediaItem,
    val status: WatchStatus,
    val progress: Int,
    val score: Double = 0.0,
    val notes: String = "",
    val updatedAt: Long = 0L
)

data class AiringScheduleItem(
    val id: Int,
    val airingAt: Long,
    val episode: Int,
    val media: MediaItem
)

data class UserStats(
    val animeCount: Int = 0,
    val episodesWatched: Int = 0,
    val minutesWatched: Int = 0,
    val animeMeanScore: Double = 0.0,
    val mangaCount: Int = 0,
    val chaptersRead: Int = 0,
    val mangaMeanScore: Double = 0.0
)

data class UserProfile(
    val id: Int,
    val name: String,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val about: String? = null,
    val displayAdultContent: Boolean = false,
    val stats: UserStats = UserStats(),
    val favouriteAnime: List<MediaItem> = emptyList(),
    val favouriteManga: List<MediaItem> = emptyList()
)

data class ActivityReply(
    val id: Int,
    val userId: Int,
    val userName: String,
    val userAvatar: String?,
    val text: String,
    val createdAt: Long
)

data class ActivityItem(
    val id: Int,
    val type: String,
    val createdAt: Long,
    val userId: Int,
    val userName: String,
    val userAvatar: String?,
    val text: String? = null,
    val status: String? = null,
    val progress: String? = null,
    val media: MediaItem? = null,
    val likeCount: Int = 0,
    val replyCount: Int = 0,
    val isLiked: Boolean = false
)

data class SearchFilters(
    val target: DiscoverSearchTarget = DiscoverSearchTarget.ANIME,
    val query: String = "",
    val genre: String? = null,
    val tag: String? = null,
    val studio: String? = null,
    val format: String? = null,
    val status: String? = null,
    val season: String? = null,
    val seasonYear: Int? = null,
    val sort: String = "TRENDING_DESC"
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            genre != null ||
            tag != null ||
            studio != null ||
            format != null ||
            status != null ||
            season != null ||
            seasonYear != null ||
            sort != "TRENDING_DESC" ||
            target != DiscoverSearchTarget.ANIME
}
