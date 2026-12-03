package com.anikuro.app.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.anikuro.app.data.local.AiringNotificationScheduler
import com.anikuro.app.data.local.PreferencesManager
import com.anikuro.app.data.model.*
import com.anikuro.app.data.remote.AniListApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLDecoder

data class AniKuroUiState(
    val settings: AppSettings = AppSettings(),
    val token: String? = null,
    val currentUser: UserProfile? = null,
    val isSyncing: Boolean = false,

    // Discover
    val filters: SearchFilters = SearchFilters(),
    val discoverMedia: List<MediaItem> = emptyList(),
    val discoverUsers: List<UserProfile> = emptyList(),
    val isDiscoverLoading: Boolean = false,
    val isDiscoverRefreshing: Boolean = false,
    val discoverHasNextPage: Boolean = false,
    val discoverPage: Int = 1,
    val discoverError: String? = null,

    // My List
    val myListType: MediaType = MediaType.ANIME,
    val myListStatusFilter: WatchStatus? = null,
    val myListQuery: String = "",
    val animeEntries: List<UserListEntry> = emptyList(),
    val mangaEntries: List<UserListEntry> = emptyList(),
    val isMyListLoading: Boolean = false,

    // Airing Calendar
    val airingSchedule: List<AiringScheduleItem> = emptyList(),
    val isCalendarLoading: Boolean = false,
    val calendarError: String? = null,

    // Activity Feed
    val feedFollowingOnly: Boolean = false,
    val activities: List<ActivityItem> = emptyList(),
    val isFeedLoading: Boolean = false,
    val feedError: String? = null,
    val selectedActivity: ActivityItem? = null,
    val activityReplies: List<ActivityReply> = emptyList(),
    val isRepliesLoading: Boolean = false,
    val isPostingReply: Boolean = false,

    // Media Detail Modal
    val selectedMedia: MediaItem? = null,
    val mediaDetail: MediaDetail? = null,
    val mediaHistory: List<MediaItem> = emptyList(),
    val isDetailLoading: Boolean = false,

    // Viewed Other User Profile
    val viewedUser: UserProfile? = null,
    val isViewedUserLoading: Boolean = false,

    // AI Suggestions (Kuro-Sensei)
    val aiMood: String = "taste",
    val aiRecommendations: List<MediaItem> = emptyList(),
    val aiSummary: String = "",
    val isAiLoading: Boolean = false,

    // Precomputed lookup map for fast card rendering
    val allEntriesMap: Map<Int, UserListEntry> = emptyMap()
)

class AniKuroViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = PreferencesManager(application)

    private val _uiState = MutableStateFlow(
        AniKuroUiState(
            settings = prefs.getSettings(),
            token = prefs.getToken(),
            currentUser = prefs.getCachedUser()
        )
    )
    val uiState: StateFlow<AniKuroUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var discoverSearchJob: Job? = null
    private var detailJob: Job? = null
    private var syncJob: Job? = null
    private var lastSyncTimeMs: Long = 0L

    init {
        loadDiscover(reset = true)
        loadCalendar()
        loadFeed()
        val token = _uiState.value.token
        if (!token.isNullOrBlank()) {
            refreshViewerAndLists(token)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_uiState.value.settings)
        prefs.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    // ---------------- Discover ----------------

    fun updateFilters(transform: (SearchFilters) -> SearchFilters, debounce: Boolean = false) {
        _uiState.update { it.copy(filters = transform(it.filters)) }
        discoverSearchJob?.cancel()
        discoverSearchJob = viewModelScope.launch {
            if (debounce) delay(350)
            loadDiscover(reset = true)
        }
    }

    fun resetFilters() {
        updateFilters({ SearchFilters() }, debounce = false)
    }

    fun refreshDiscover() {
        loadDiscover(reset = true, isPullRefresh = true)
    }

    fun loadDiscover(reset: Boolean = true, isPullRefresh: Boolean = false) {
        viewModelScope.launch {
            val state = _uiState.value
            val targetPage = if (reset) 1 else state.discoverPage + 1
            _uiState.update {
                it.copy(
                    isDiscoverLoading = !isPullRefresh,
                    isDiscoverRefreshing = isPullRefresh,
                    discoverError = null,
                    discoverMedia = if (reset && !isPullRefresh && it.filters.target != DiscoverSearchTarget.USER) emptyList() else it.discoverMedia
                )
            }
            try {
                val f = _uiState.value.filters
                if (f.target == DiscoverSearchTarget.USER || f.query.trim().startsWith("@")) {
                    val q = f.query.trim().removePrefix("@").trim()
                    if (q.isBlank()) {
                        _uiState.update {
                            it.copy(
                                discoverUsers = emptyList(),
                                isDiscoverLoading = false,
                                isDiscoverRefreshing = false,
                                discoverHasNextPage = false,
                                discoverPage = 1
                            )
                        }
                        return@launch
                    }
                    val (users, hasNext) = AniListApi.searchUsers(q, page = targetPage)
                    _uiState.update { cur ->
                        val merged = if (reset) users else (cur.discoverUsers + users).distinctBy { it.id }
                        cur.copy(
                            discoverUsers = merged,
                            isDiscoverLoading = false,
                            isDiscoverRefreshing = false,
                            discoverHasNextPage = hasNext,
                            discoverPage = targetPage
                        )
                    }
                } else {
                    val (media, hasNext) = AniListApi.searchMedia(f, page = targetPage)
                    _uiState.update { cur ->
                        val merged = if (reset) media else (cur.discoverMedia + media).distinctBy { it.id }
                        cur.copy(
                            discoverMedia = merged,
                            isDiscoverLoading = false,
                            isDiscoverRefreshing = false,
                            discoverHasNextPage = hasNext,
                            discoverPage = targetPage
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDiscoverLoading = false,
                        isDiscoverRefreshing = false,
                        discoverError = e.message ?: "Failed to load catalog"
                    )
                }
            }
        }
    }

    // ---------------- Detail ----------------

    fun openMediaDetail(media: MediaItem) {
        _uiState.update { cur ->
            val current = cur.selectedMedia
            val nextHistory = if (current != null && current.id != media.id) {
                cur.mediaHistory + current
            } else {
                cur.mediaHistory
            }
            cur.copy(
                selectedMedia = media,
                mediaDetail = null,
                mediaHistory = nextHistory,
                isDetailLoading = true
            )
        }
        fetchDetailFor(media.id)
    }

    fun navigateBackMediaDetail() {
        val history = _uiState.value.mediaHistory
        if (history.isEmpty()) {
            closeMediaDetail()
            return
        }
        val previous = history.last()
        _uiState.update {
            it.copy(
                selectedMedia = previous,
                mediaDetail = null,
                mediaHistory = history.dropLast(1),
                isDetailLoading = true
            )
        }
        fetchDetailFor(previous.id)
    }

    private fun fetchDetailFor(mediaId: Int) {
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            try {
                val detail = AniListApi.fetchMediaDetail(mediaId, _uiState.value.token)
                _uiState.update {
                    if (it.selectedMedia?.id == mediaId) {
                        it.copy(
                            selectedMedia = detail.media,
                            mediaDetail = detail,
                            isDetailLoading = false
                        )
                    } else it
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isDetailLoading = false) }
            }
        }
    }

    fun toggleMediaFavourite(media: MediaItem) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Please sign in with AniList to like titles")
            return
        }
        val nextLiked = !media.isFavourite
        val nextFavCount = ((media.favourites ?: 0) + if (nextLiked) 1 else -1).coerceAtLeast(0)
        val updatedMedia = media.copy(isFavourite = nextLiked, favourites = nextFavCount)
        _uiState.update { cur ->
            cur.copy(
                selectedMedia = if (cur.selectedMedia?.id == media.id) updatedMedia else cur.selectedMedia,
                mediaDetail = cur.mediaDetail?.let { d ->
                    if (d.media.id == media.id) d.copy(media = updatedMedia) else d
                }
            )
        }
        viewModelScope.launch {
            try {
                AniListApi.toggleMediaFavourite(media.id, media.type, token)
                _messages.tryEmit(if (nextLiked) "Liked ${media.title.preferred}" else "Removed like")
            } catch (e: Exception) {
                _uiState.update { cur ->
                    cur.copy(
                        selectedMedia = if (cur.selectedMedia?.id == media.id) media else cur.selectedMedia,
                        mediaDetail = cur.mediaDetail?.let { d ->
                            if (d.media.id == media.id) d.copy(media = media) else d
                        }
                    )
                }
                _messages.tryEmit(e.message ?: "Failed to update like")
            }
        }
    }

    fun closeMediaDetail() {
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                selectedMedia = null,
                mediaDetail = null,
                mediaHistory = emptyList(),
                isDetailLoading = false
            )
        }
    }

    // ---------------- My List ----------------

    fun setMyListType(type: MediaType) {
        _uiState.update { it.copy(myListType = type) }
    }

    fun setMyListStatusFilter(status: WatchStatus?) {
        _uiState.update { it.copy(myListStatusFilter = status) }
    }

    fun setMyListQuery(query: String) {
        _uiState.update { it.copy(myListQuery = query) }
    }

    fun syncWithAniList() {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Sign in with AniList to sync your library")
            return
        }
        refreshViewerAndLists(token, showToast = true)
    }

    fun autoSyncIfNeeded() {
        val token = _uiState.value.token ?: return
        val now = System.currentTimeMillis()
        if (now - lastSyncTimeMs < 30_000L) return
        refreshViewerAndLists(token, showToast = false)
    }

    private fun refreshViewerAndLists(token: String, showToast: Boolean = false) {
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            lastSyncTimeMs = System.currentTimeMillis()
            _uiState.update { it.copy(isSyncing = true, isMyListLoading = true) }
            try {
                val prevAllowAdult = _uiState.value.currentUser?.displayAdultContent == true
                val viewer = AniListApi.fetchViewer(token)
                prefs.saveCachedUser(viewer)
                val anime = AniListApi.fetchUserMediaList(viewer.id, MediaType.ANIME, token)
                val manga = AniListApi.fetchUserMediaList(viewer.id, MediaType.MANGA, token)
                AiringNotificationScheduler.scheduleUpcoming(getApplication(), anime)
                AiringNotificationScheduler.processAiringSchedule(
                    getApplication(),
                    _uiState.value.airingSchedule,
                    anime
                )
                val entriesMap = (anime + manga).associateBy { it.media.id }
                _uiState.update {
                    it.copy(
                        currentUser = viewer,
                        animeEntries = anime,
                        mangaEntries = manga,
                        allEntriesMap = entriesMap,
                        isSyncing = false,
                        isMyListLoading = false
                    )
                }
                if (viewer.displayAdultContent != prevAllowAdult) {
                    loadCalendar()
                }
                if (showToast) {
                    _messages.tryEmit("Synced ${anime.size} anime & ${manga.size} manga")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSyncing = false, isMyListLoading = false) }
                if (showToast) {
                    _messages.tryEmit(e.message ?: "Sync failed")
                }
            }
        }
    }

    fun incrementProgress(entry: UserListEntry) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Sign in with AniList to update progress")
            return
        }
        val maxUnits = entry.media.totalUnits
        val nextProgress = if (maxUnits != null) (entry.progress + 1).coerceAtMost(maxUnits) else entry.progress + 1
        val nextStatus = if (maxUnits != null && nextProgress >= maxUnits) WatchStatus.COMPLETED else entry.status
        saveMediaEntry(entry.media, nextStatus, nextProgress, entry.score, entry.notes)
    }

    fun saveMediaEntry(
        media: MediaItem,
        status: WatchStatus,
        progress: Int,
        score: Double,
        notes: String
    ) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Please sign in with AniList first")
            return
        }
        viewModelScope.launch {
            try {
                val saved = AniListApi.saveMediaListEntry(
                    mediaId = media.id,
                    status = status,
                    progress = progress,
                    score = score,
                    notes = notes,
                    token = token
                )
                _uiState.update { cur ->
                    if (media.type == MediaType.MANGA) {
                        val updated = (listOf(saved) + cur.mangaEntries.filter { it.media.id != media.id })
                        cur.copy(
                            mangaEntries = updated,
                            allEntriesMap = (cur.animeEntries + updated).associateBy { it.media.id }
                        )
                    } else {
                        val updated = (listOf(saved) + cur.animeEntries.filter { it.media.id != media.id })
                        cur.copy(
                            animeEntries = updated,
                            allEntriesMap = (updated + cur.mangaEntries).associateBy { it.media.id }
                        )
                    }
                }
                _messages.tryEmit("Saved ${media.title.preferred}")
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Failed to save entry")
            }
        }
    }

    fun deleteMediaEntry(entry: UserListEntry) {
        val token = _uiState.value.token ?: return
        viewModelScope.launch {
            try {
                val deleted = AniListApi.deleteMediaListEntry(entry.entryId, token)
                if (deleted) {
                    _uiState.update { cur ->
                        val nextAnime = cur.animeEntries.filter { it.entryId != entry.entryId }
                        val nextManga = cur.mangaEntries.filter { it.entryId != entry.entryId }
                        cur.copy(
                            animeEntries = nextAnime,
                            mangaEntries = nextManga,
                            allEntriesMap = (nextAnime + nextManga).associateBy { it.media.id }
                        )
                    }
                    _messages.tryEmit("Removed ${entry.media.title.preferred}")
                }
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Failed to delete entry")
            }
        }
    }

    // ---------------- Calendar ----------------

    fun loadCalendar() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCalendarLoading = true, calendarError = null) }
            try {
                val nowSec = System.currentTimeMillis() / 1000L
                val startSec = nowSec - (12 * 3600L)
                val endSec = nowSec + (7 * 24 * 3600L)
                val allowAdult = _uiState.value.currentUser?.displayAdultContent == true
                val items = AniListApi.fetchAiringSchedule(startSec, endSec, allowAdult = allowAdult)
                AiringNotificationScheduler.processAiringSchedule(
                    getApplication(),
                    items,
                    _uiState.value.animeEntries
                )
                _uiState.update { it.copy(airingSchedule = items, isCalendarLoading = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isCalendarLoading = false, calendarError = e.message ?: "Failed to load schedule")
                }
            }
        }
    }

    // ---------------- Feed ----------------

    fun setFeedFollowingOnly(followingOnly: Boolean) {
        if (followingOnly && _uiState.value.token.isNullOrBlank()) {
            _messages.tryEmit("Sign in to view Following feed")
            return
        }
        _uiState.update { it.copy(feedFollowingOnly = followingOnly) }
        loadFeed()
    }

    fun loadFeed() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFeedLoading = true, feedError = null) }
            try {
                val items = AniListApi.fetchActivityFeed(
                    followingOnly = _uiState.value.feedFollowingOnly,
                    token = _uiState.value.token
                )
                _uiState.update { it.copy(activities = items, isFeedLoading = false) }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isFeedLoading = false, feedError = e.message ?: "Failed to load feed")
                }
            }
        }
    }

    fun toggleLikeActivity(activity: ActivityItem) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Sign in with AniList to like posts")
            return
        }
        viewModelScope.launch {
            try {
                val (newCount, newLiked) = AniListApi.toggleActivityLike(activity.id, token)
                _uiState.update { cur ->
                    val updatedList = cur.activities.map {
                        if (it.id == activity.id) it.copy(likeCount = newCount, isLiked = newLiked) else it
                    }
                    cur.copy(
                        activities = updatedList,
                        selectedActivity = if (cur.selectedActivity?.id == activity.id) {
                            cur.selectedActivity.copy(likeCount = newCount, isLiked = newLiked)
                        } else cur.selectedActivity
                    )
                }
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Failed to like activity")
            }
        }
    }

    fun openActivityComments(activity: ActivityItem) {
        _uiState.update {
            it.copy(
                selectedActivity = activity,
                activityReplies = emptyList(),
                isRepliesLoading = true
            )
        }
        viewModelScope.launch {
            try {
                val replies = AniListApi.fetchActivityReplies(activity.id, _uiState.value.token)
                _uiState.update {
                    if (it.selectedActivity?.id == activity.id) {
                        it.copy(activityReplies = replies, isRepliesLoading = false)
                    } else it
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isRepliesLoading = false) }
                _messages.tryEmit(e.message ?: "Failed to load comments")
            }
        }
    }

    fun closeActivityComments() {
        _uiState.update {
            it.copy(
                selectedActivity = null,
                activityReplies = emptyList(),
                isRepliesLoading = false,
                isPostingReply = false
            )
        }
    }

    fun postActivityReply(activityId: Int, text: String) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Sign in with AniList to comment")
            return
        }
        if (text.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPostingReply = true) }
            try {
                val reply = AniListApi.saveActivityReply(activityId, text, token)
                _uiState.update { cur ->
                    val updatedReplies = cur.activityReplies + reply
                    val updatedActivities = cur.activities.map {
                        if (it.id == activityId) it.copy(replyCount = it.replyCount + 1) else it
                    }
                    cur.copy(
                        activityReplies = updatedReplies,
                        activities = updatedActivities,
                        selectedActivity = cur.selectedActivity?.let {
                            if (it.id == activityId) it.copy(replyCount = it.replyCount + 1) else it
                        },
                        isPostingReply = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isPostingReply = false) }
                _messages.tryEmit(e.message ?: "Failed to post comment")
            }
        }
    }

    fun createFeedPost(text: String, onSuccess: () -> Unit = {}) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _messages.tryEmit("Sign in with AniList to create a post")
            return
        }
        if (text.isBlank()) return
        viewModelScope.launch {
            try {
                val post = AniListApi.saveTextActivity(text, token)
                _uiState.update { cur ->
                    cur.copy(activities = listOf(post) + cur.activities)
                }
                _messages.tryEmit("Post published")
                onSuccess()
            } catch (e: Exception) {
                _messages.tryEmit(e.message ?: "Failed to publish post")
            }
        }
    }

    fun submitReview(
        mediaId: Int,
        summary: String,
        body: String,
        score: Int,
        isPrivate: Boolean,
        onComplete: (String?) -> Unit
    ) {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            onComplete("Please sign in with AniList to write a review")
            return
        }
        viewModelScope.launch {
            try {
                val saved = AniListApi.saveReview(mediaId, summary, body, score, isPrivate, token)
                _uiState.update { cur ->
                    val detail = cur.mediaDetail
                    if (detail != null && detail.media.id == mediaId) {
                        val updatedReviews = listOf(saved) + detail.reviews.filter { it.id != saved.id }
                        cur.copy(mediaDetail = detail.copy(reviews = updatedReviews))
                    } else cur
                }
                _messages.tryEmit("Review published!")
                onComplete(null)
            } catch (e: Exception) {
                onComplete(e.message ?: "Failed to publish review")
            }
        }
    }

    // ---------------- AI Suggestions ----------------

    fun loadAiSuggestions(mood: String = _uiState.value.aiMood, customPrompt: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(aiMood = mood, isAiLoading = true) }
            try {
                val state = _uiState.value
                val trackedIds = state.allEntriesMap.keys

                // Compute user's top genres from their library if available
                val genreCounts = mutableMapOf<String, Int>()
                state.animeEntries.forEach { entry ->
                    val weight = if (entry.score >= 8.0) 3 else 1
                    entry.media.genres.forEach { g -> genreCounts[g] = (genreCounts[g] ?: 0) + weight }
                }
                val topUserGenre = genreCounts.maxByOrNull { it.value }?.key

                val q = customPrompt.trim().lowercase()
                val (genre, sort, summary) = when {
                    q.isNotBlank() -> {
                        val inferredGenre = when {
                            q.contains("action") || q.contains("fight") || q.contains("shonen") -> "Action"
                            q.contains("romance") || q.contains("love") -> "Romance"
                            q.contains("cozy") || q.contains("chill") || q.contains("slice") -> "Slice of Life"
                            q.contains("mystery") || q.contains("mind") || q.contains("detective") || q.contains("thriller") -> "Mystery"
                            q.contains("dark") || q.contains("horror") || q.contains("gritty") -> "Psychological"
                            q.contains("fantasy") || q.contains("isekai") || q.contains("magic") -> "Fantasy"
                            q.contains("comedy") || q.contains("funny") -> "Comedy"
                            q.contains("sad") || q.contains("cry") || q.contains("drama") -> "Drama"
                            else -> null
                        }
                        val searchQuery = if (inferredGenre == null) customPrompt.trim() else ""
                        if (searchQuery.isNotBlank()) {
                            val (items, _) = AniListApi.searchMedia(
                                SearchFilters(query = searchQuery, sort = "SCORE_DESC"),
                                page = 1,
                                perPage = 24
                            )
                            val filtered = items.filter { it.id !in trackedIds }.take(15)
                            _uiState.update {
                                it.copy(
                                    aiRecommendations = filtered,
                                    aiSummary = "Curated matches for \"$customPrompt\"",
                                    isAiLoading = false
                                )
                            }
                            return@launch
                        }
                        Triple(inferredGenre, "SCORE_DESC", "Picked for \"$customPrompt\"")
                    }
                    mood == "taste" -> Triple(
                        topUserGenre,
                        "SCORE_DESC",
                        if (topUserGenre != null) {
                            "Based on your love for $topUserGenre (${state.animeEntries.size} tracked)"
                        } else {
                            "Top-rated picks tailored to get you started"
                        }
                    )
                    mood == "hidden_gems" -> Triple(topUserGenre, "SCORE_DESC", "Critically acclaimed hidden gems")
                    mood == "hype" -> Triple("Action", "POPULARITY_DESC", "High-octane action & hype battles")
                    mood == "mystery" -> Triple("Mystery", "SCORE_DESC", "Mind games, twists & suspense")
                    mood == "cozy" -> Triple("Slice of Life", "SCORE_DESC", "Warm, cozy & relaxing comfort watches")
                    mood == "romance" -> Triple("Romance", "SCORE_DESC", "Heartfelt romance & chemistry")
                    mood == "dark" -> Triple("Psychological", "SCORE_DESC", "Dark, intense & thought-provoking")
                    mood == "emotional" -> Triple("Drama", "SCORE_DESC", "Emotional storytelling & drama")
                    else -> Triple(null, "TRENDING_DESC", "Trending picks right now")
                }

                val pageNum = if (mood == "hidden_gems") 3 else 1
                val (items, _) = AniListApi.searchMedia(
                    SearchFilters(genre = genre, sort = sort),
                    page = pageNum,
                    perPage = 24
                )
                val filtered = items.filter { it.id !in trackedIds }.take(15)
                _uiState.update {
                    it.copy(
                        aiRecommendations = filtered.ifEmpty { items.take(12) },
                        aiSummary = summary,
                        isAiLoading = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAiLoading = false,
                        aiSummary = e.message ?: "Could not load suggestions"
                    )
                }
            }
        }
    }

    // ---------------- Profiles & OAuth ----------------

    fun openUserProfile(userId: Int? = null, userName: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isViewedUserLoading = true, viewedUser = null) }
            try {
                val profile = AniListApi.fetchUserProfile(userId = userId, userName = userName)
                _uiState.update { it.copy(viewedUser = profile, isViewedUserLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isViewedUserLoading = false) }
                _messages.tryEmit(e.message ?: "Failed to load user profile")
            }
        }
    }

    fun closeUserProfile() {
        _uiState.update { it.copy(viewedUser = null, isViewedUserLoading = false) }
    }

    fun handleOAuthRedirect(rawUrl: String) {
        if (!rawUrl.contains("access_token=")) return
        val match = Regex("access_token=([^&#\\s]+)").find(rawUrl) ?: return
        val rawToken = try {
            URLDecoder.decode(match.groupValues[1], "UTF-8")
        } catch (_: Exception) {
            match.groupValues[1]
        }.trim()

        if (rawToken.isBlank()) return
        prefs.saveToken(rawToken)
        _uiState.update { it.copy(token = rawToken) }
        _messages.tryEmit("Signed in! Syncing AniList library...")
        refreshViewerAndLists(rawToken, showToast = true)
    }

    fun logout() {
        prefs.saveToken(null)
        prefs.saveCachedUser(null)
        _uiState.update {
            it.copy(
                token = null,
                currentUser = null,
                animeEntries = emptyList(),
                mangaEntries = emptyList(),
                allEntriesMap = emptyMap(),
                feedFollowingOnly = false
            )
        }
        _messages.tryEmit("Signed out of AniList")
        loadCalendar()
    }

    companion object {
        const val ANILIST_OAUTH_URL =
            "https://anilist.co/api/v2/oauth/authorize?client_id=50236&response_type=token"
    }
}
