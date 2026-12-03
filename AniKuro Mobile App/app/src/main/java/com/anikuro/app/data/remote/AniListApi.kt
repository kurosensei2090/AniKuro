package com.anikuro.app.data.remote

import com.anikuro.app.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AniListApi {
    private const val ENDPOINT = "https://graphql.anilist.co"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private const val MEDIA_FRAGMENT = """
        id
        type
        title { romaji english native }
        coverImage { extraLarge large medium color }
        bannerImage
        description(asHtml: false)
        format
        status
        episodes
        chapters
        volumes
        duration
        season
        seasonYear
        averageScore
        meanScore
        popularity
        favourites
        genres
        studios(isMain: true) { nodes { name } }
        nextAiringEpisode { episode airingAt timeUntilAiring }
        trailer { id site thumbnail }
    """

    private const val LIST_MEDIA_FRAGMENT = """
        id
        type
        title { romaji english native }
        coverImage { extraLarge large medium color }
        format
        status
        episodes
        chapters
        averageScore
        seasonYear
        nextAiringEpisode { episode airingAt timeUntilAiring }
    """

    private suspend fun executeGraphQL(
        query: String,
        variables: JSONObject = JSONObject(),
        token: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("query", query)
            put("variables", variables)
        }
        val requestBuilder = Request.Builder()
            .url(ENDPOINT)
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("Origin", "https://anilist.co")
            .header("Referer", "https://anilist.co/")

        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        client.newCall(requestBuilder.build()).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) {
                throw IllegalStateException("Empty response from AniList (HTTP ${response.code})")
            }
            val parsed = JSONObject(raw)
            if (parsed.has("errors")) {
                val errors = parsed.optJSONArray("errors")
                val msg = errors?.optJSONObject(0)?.optString("message") ?: "AniList API error"
                if (!parsed.has("data") || parsed.isNull("data")) {
                    throw IllegalStateException(msg)
                }
            }
            parsed.optJSONObject("data")
                ?: throw IllegalStateException("AniList returned no data")
        }
    }

    suspend fun searchMedia(
        filters: SearchFilters,
        page: Int = 1,
        perPage: Int = 24
    ): Pair<List<MediaItem>, Boolean> {
        if (!filters.studio.isNullOrBlank()) {
            val studioQuery = """
                query (${'$'}studio: String, ${'$'}page: Int, ${'$'}perPage: Int) {
                  Studio(search: ${'$'}studio) {
                    media(page: ${'$'}page, perPage: ${'$'}perPage, sort: POPULARITY_DESC) {
                      pageInfo { hasNextPage }
                      nodes {
                        $MEDIA_FRAGMENT
                        isAdult
                      }
                    }
                  }
                }
            """.trimIndent()
            val studioVars = JSONObject().apply {
                put("studio", filters.studio.trim())
                put("page", page)
                put("perPage", perPage)
            }
            val data = executeGraphQL(studioQuery, studioVars)
            val mediaObj = data.optJSONObject("Studio")?.optJSONObject("media")
                ?: return emptyList<MediaItem>() to false
            val hasNext = mediaObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
            val nodes = mediaObj.optJSONArray("nodes") ?: JSONArray()
            val items = buildList {
                for (i in 0 until nodes.length()) {
                    val obj = nodes.optJSONObject(i) ?: continue
                    if (obj.optBoolean("isAdult", false)) continue
                    add(parseMedia(obj))
                }
            }.distinctBy { it.id }
            return items to hasNext
        }

        val mediaType = if (filters.target == DiscoverSearchTarget.MANGA) "MANGA" else "ANIME"
        val query = """
            query (
              ${'$'}page: Int,
              ${'$'}perPage: Int,
              ${'$'}type: MediaType,
              ${'$'}search: String,
              ${'$'}genre: String,
              ${'$'}tag: String,
              ${'$'}format: MediaFormat,
              ${'$'}status: MediaStatus,
              ${'$'}season: MediaSeason,
              ${'$'}seasonYear: Int,
              ${'$'}sort: [MediaSort]
            ) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                media(
                  type: ${'$'}type,
                  search: ${'$'}search,
                  genre: ${'$'}genre,
                  tag: ${'$'}tag,
                  format: ${'$'}format,
                  status: ${'$'}status,
                  season: ${'$'}season,
                  seasonYear: ${'$'}seasonYear,
                  sort: ${'$'}sort,
                  isAdult: false
                ) {
                  $MEDIA_FRAGMENT
                }
              }
            }
        """.trimIndent()

        val effectiveSort = if (filters.query.isNotBlank() && filters.sort == "TRENDING_DESC") {
            "SEARCH_MATCH"
        } else {
            filters.sort
        }

        val vars = JSONObject().apply {
            put("page", page)
            put("perPage", perPage)
            put("type", mediaType)
            put("sort", JSONArray().put(effectiveSort))
            if (filters.query.isNotBlank()) put("search", filters.query.trim())
            if (!filters.genre.isNullOrBlank()) put("genre", filters.genre)
            if (!filters.tag.isNullOrBlank()) put("tag", filters.tag)
            if (!filters.format.isNullOrBlank()) put("format", filters.format)
            if (!filters.status.isNullOrBlank()) put("status", filters.status)
            if (mediaType == "ANIME") {
                if (!filters.season.isNullOrBlank()) put("season", filters.season)
                if (filters.seasonYear != null) put("seasonYear", filters.seasonYear)
            }
        }

        val data = executeGraphQL(query, vars)
        val pageObj = data.optJSONObject("Page") ?: return emptyList<MediaItem>() to false
        val hasNext = pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
        val arr = pageObj.optJSONArray("media") ?: JSONArray()
        return parseMediaArray(arr) to hasNext
    }

    suspend fun searchUsers(
        queryText: String,
        page: Int = 1,
        perPage: Int = 20
    ): Pair<List<UserProfile>, Boolean> {
        val query = """
            query (${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                pageInfo { hasNextPage }
                users(search: ${'$'}search, sort: SEARCH_MATCH) {
                  id
                  name
                  avatar { large medium }
                  bannerImage
                  statistics {
                    anime { count episodesWatched minutesWatched meanScore }
                    manga { count chaptersRead meanScore }
                  }
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("search", queryText.trim())
            put("page", page)
            put("perPage", perPage)
        }

        val data = executeGraphQL(query, vars)
        val pageObj = data.optJSONObject("Page") ?: return emptyList<UserProfile>() to false
        val hasNext = pageObj.optJSONObject("pageInfo")?.optBoolean("hasNextPage", false) ?: false
        val arr = pageObj.optJSONArray("users") ?: JSONArray()
        val list = buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(parseUserProfile(it)) }
            }
        }
        return list to hasNext
    }

    suspend fun fetchMediaDetail(mediaId: Int, token: String? = null): MediaDetail {
        val query = """
            query (${'$'}id: Int) {
              Media(id: ${'$'}id) {
                $MEDIA_FRAGMENT
                isFavourite
                allStudios: studios { nodes { name } }
                tags {
                  name
                  rank
                  isMediaSpoiler
                  isGeneralSpoiler
                }
                characters(sort: [ROLE, RELEVANCE], perPage: 16) {
                  edges {
                    role
                    node {
                      id
                      name { full }
                      image { large medium }
                    }
                    voiceActors(language: JAPANESE, sort: RELEVANCE) {
                      id
                      name { full }
                      image { large medium }
                    }
                  }
                }
                staff(sort: [RELEVANCE], perPage: 12) {
                  edges {
                    role
                    node {
                      id
                      name { full }
                      image { large medium }
                    }
                  }
                }
                relations {
                  edges {
                    relationType
                    node {
                      $MEDIA_FRAGMENT
                    }
                  }
                }
                recommendations(sort: [RATING_DESC], perPage: 12) {
                  nodes {
                    mediaRecommendation {
                      $MEDIA_FRAGMENT
                    }
                  }
                }
                reviews(sort: [RATING_DESC], perPage: 8) {
                  nodes {
                    id
                    summary
                    body
                    score
                    rating
                    ratingAmount
                    user {
                      name
                      avatar { medium large }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val data = executeGraphQL(query, JSONObject().put("id", mediaId), token)
        val m = data.optJSONObject("Media") ?: throw IllegalStateException("Media not found")
        val media = parseMedia(m)

        val characters = buildList {
            val edges = m.optJSONObject("characters")?.optJSONArray("edges") ?: JSONArray()
            for (i in 0 until edges.length()) {
                val e = edges.optJSONObject(i) ?: continue
                val node = e.optJSONObject("node") ?: continue
                val vas = e.optJSONArray("voiceActors")
                val va = vas?.optJSONObject(0)
                add(
                    CharacterEdge(
                        id = node.optInt("id"),
                        name = node.optJSONObject("name")?.optString("full").orEmpty(),
                        imageUrl = node.optJSONObject("image")?.optString("large")
                            ?: node.optJSONObject("image")?.optString("medium"),
                        role = e.optString("role").takeIf { it.isNotBlank() },
                        voiceActorName = va?.optJSONObject("name")?.optString("full"),
                        voiceActorImage = va?.optJSONObject("image")?.optString("medium")
                    )
                )
            }
        }

        val staff = buildList {
            val edges = m.optJSONObject("staff")?.optJSONArray("edges") ?: JSONArray()
            for (i in 0 until edges.length()) {
                val e = edges.optJSONObject(i) ?: continue
                val node = e.optJSONObject("node") ?: continue
                add(
                    StaffEdge(
                        id = node.optInt("id"),
                        name = node.optJSONObject("name")?.optString("full").orEmpty(),
                        imageUrl = node.optJSONObject("image")?.optString("large")
                            ?: node.optJSONObject("image")?.optString("medium"),
                        role = e.optString("role").takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        val relations = buildList {
            val edges = m.optJSONObject("relations")?.optJSONArray("edges") ?: JSONArray()
            for (i in 0 until edges.length()) {
                val e = edges.optJSONObject(i) ?: continue
                val node = e.optJSONObject("node") ?: continue
                add(
                    RelationEdge(
                        relationType = e.optString("relationType").replace('_', ' '),
                        media = parseMedia(node)
                    )
                )
            }
        }

        val recommendations = buildList {
            val nodes = m.optJSONObject("recommendations")?.optJSONArray("nodes") ?: JSONArray()
            for (i in 0 until nodes.length()) {
                val rec = nodes.optJSONObject(i)?.optJSONObject("mediaRecommendation") ?: continue
                add(parseMedia(rec))
            }
        }

        val reviews = buildList {
            val nodes = m.optJSONObject("reviews")?.optJSONArray("nodes") ?: JSONArray()
            for (i in 0 until nodes.length()) {
                val r = nodes.optJSONObject(i) ?: continue
                val u = r.optJSONObject("user")
                add(
                    ReviewItem(
                        id = r.optInt("id"),
                        summary = r.optString("summary"),
                        body = cleanRichText(r.optString("body")),
                        score = r.optInt("score"),
                        rating = r.optInt("rating"),
                        ratingAmount = r.optInt("ratingAmount"),
                        userName = u?.optString("name") ?: "AniList User",
                        userAvatar = u?.optJSONObject("avatar")?.optString("medium")
                    )
                )
            }
        }

        val tags = buildList {
            val arr = m.optJSONArray("tags") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val t = arr.optJSONObject(i) ?: continue
                val name = t.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: continue
                val spoiler = t.optBoolean("isMediaSpoiler", false) || t.optBoolean("isGeneralSpoiler", false)
                add(MediaTag(name = name, rank = t.optInt("rank", 0), isSpoiler = spoiler))
            }
        }.sortedByDescending { it.rank }

        return MediaDetail(
            media = media,
            tags = tags,
            characters = characters,
            staff = staff,
            relations = relations,
            recommendations = recommendations,
            reviews = reviews
        )
    }

    suspend fun fetchAiringSchedule(
        startSeconds: Long,
        endSeconds: Long
    ): List<AiringScheduleItem> {
        val query = """
            query (${'$'}start: Int, ${'$'}end: Int, ${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                airingSchedules(airingAt_greater: ${'$'}start, airingAt_lesser: ${'$'}end, sort: TIME) {
                  id
                  airingAt
                  episode
                  media {
                    $MEDIA_FRAGMENT
                  }
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("start", startSeconds)
            put("end", endSeconds)
            put("page", 1)
        }
        val data = executeGraphQL(query, vars)
        val arr = data.optJSONObject("Page")?.optJSONArray("airingSchedules") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val mediaObj = item.optJSONObject("media") ?: continue
                if (mediaObj.optBoolean("isAdult", false)) continue
                add(
                    AiringScheduleItem(
                        id = item.optInt("id"),
                        airingAt = item.optLong("airingAt"),
                        episode = item.optInt("episode"),
                        media = parseMedia(mediaObj)
                    )
                )
            }
        }
    }

    suspend fun fetchActivityFeed(
        followingOnly: Boolean,
        token: String?,
        page: Int = 1
    ): List<ActivityItem> {
        val query = """
            query (${'$'}page: Int, ${'$'}isFollowing: Boolean) {
              Page(page: ${'$'}page, perPage: 25) {
                activities(isFollowing: ${'$'}isFollowing, sort: ID_DESC, type_in: [TEXT, ANIME_LIST, MANGA_LIST]) {
                  ... on TextActivity {
                    id
                    type
                    createdAt
                    text(asHtml: false)
                    likeCount
                    replyCount
                    isLiked
                    user { id name avatar { medium large } }
                  }
                  ... on ListActivity {
                    id
                    type
                    createdAt
                    status
                    progress
                    likeCount
                    replyCount
                    isLiked
                    user { id name avatar { medium large } }
                    media { $MEDIA_FRAGMENT }
                  }
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("page", page)
            if (followingOnly && !token.isNullOrBlank()) {
                put("isFollowing", true)
            }
        }
        val data = executeGraphQL(query, vars, token)
        val arr = data.optJSONObject("Page")?.optJSONArray("activities") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val userObj = obj.optJSONObject("user") ?: continue
                val mediaObj = obj.optJSONObject("media")
                add(
                    ActivityItem(
                        id = obj.optInt("id"),
                        type = obj.optString("type"),
                        createdAt = obj.optLong("createdAt"),
                        userId = userObj.optInt("id"),
                        userName = userObj.optString("name"),
                        userAvatar = userObj.optJSONObject("avatar")?.optString("large")
                            ?: userObj.optJSONObject("avatar")?.optString("medium"),
                        text = obj.optString("text").takeIf { it.isNotBlank() && it != "null" }?.let(::cleanRichText),
                        status = obj.optString("status").takeIf { it.isNotBlank() && it != "null" },
                        progress = obj.optString("progress").takeIf { it.isNotBlank() && it != "null" },
                        media = mediaObj?.let(::parseMedia),
                        likeCount = obj.optInt("likeCount"),
                        replyCount = obj.optInt("replyCount"),
                        isLiked = obj.optBoolean("isLiked", false)
                    )
                )
            }
        }
    }

    suspend fun toggleActivityLike(activityId: Int, token: String): Pair<Int, Boolean> {
        val mutation = """
            mutation (${'$'}id: Int) {
              ToggleLikeV2(id: ${'$'}id, type: ACTIVITY) {
                ... on TextActivity { id likeCount isLiked }
                ... on ListActivity { id likeCount isLiked }
              }
            }
        """.trimIndent()
        val data = executeGraphQL(mutation, JSONObject().put("id", activityId), token)
        val res = data.optJSONObject("ToggleLikeV2") ?: return 0 to false
        return res.optInt("likeCount") to res.optBoolean("isLiked", false)
    }

    suspend fun fetchViewer(token: String): UserProfile {
        val query = """
            query {
              Viewer {
                id
                name
                about(asHtml: false)
                avatar { large medium }
                bannerImage
                statistics {
                  anime { count episodesWatched minutesWatched meanScore }
                  manga { count chaptersRead meanScore }
                }
                favourites {
                  anime(perPage: 12) { nodes { $MEDIA_FRAGMENT } }
                  manga(perPage: 12) { nodes { $MEDIA_FRAGMENT } }
                }
              }
            }
        """.trimIndent()
        val data = executeGraphQL(query, JSONObject(), token)
        val viewer = data.optJSONObject("Viewer") ?: throw IllegalStateException("Invalid AniList token")
        return parseUserProfile(viewer)
    }

    suspend fun fetchUserProfile(userId: Int? = null, userName: String? = null): UserProfile {
        val query = """
            query (${'$'}id: Int, ${'$'}name: String) {
              User(id: ${'$'}id, name: ${'$'}name) {
                id
                name
                about(asHtml: false)
                avatar { large medium }
                bannerImage
                statistics {
                  anime { count episodesWatched minutesWatched meanScore }
                  manga { count chaptersRead meanScore }
                }
                favourites {
                  anime(perPage: 12) { nodes { $MEDIA_FRAGMENT } }
                  manga(perPage: 12) { nodes { $MEDIA_FRAGMENT } }
                }
              }
            }
        """.trimIndent()
        val vars = JSONObject().apply {
            if (userId != null) put("id", userId)
            if (!userName.isNullOrBlank()) put("name", userName)
        }
        val data = executeGraphQL(query, vars)
        val user = data.optJSONObject("User") ?: throw IllegalStateException("User not found")
        return parseUserProfile(user)
    }

    suspend fun fetchUserMediaList(
        userId: Int,
        type: MediaType,
        token: String? = null
    ): List<UserListEntry> {
        val query = """
            query (${'$'}userId: Int, ${'$'}type: MediaType) {
              MediaListCollection(userId: ${'$'}userId, type: ${'$'}type) {
                lists {
                  entries {
                    id
                    status
                    progress
                    score(format: POINT_10_DECIMAL)
                    notes
                    updatedAt
                    media {
                      $LIST_MEDIA_FRAGMENT
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("userId", userId)
            put("type", type.name)
        }
        val data = executeGraphQL(query, vars, token)
        val lists = data.optJSONObject("MediaListCollection")?.optJSONArray("lists") ?: JSONArray()
        val dedup = LinkedHashMap<Int, UserListEntry>()
        for (i in 0 until lists.length()) {
            val entries = lists.optJSONObject(i)?.optJSONArray("entries") ?: continue
            for (j in 0 until entries.length()) {
                val e = entries.optJSONObject(j) ?: continue
                val mediaObj = e.optJSONObject("media") ?: continue
                val media = parseMedia(mediaObj)
                dedup[media.id] = UserListEntry(
                    entryId = e.optInt("id"),
                    media = media,
                    status = WatchStatus.fromApi(e.optString("status")),
                    progress = e.optInt("progress", 0),
                    score = e.optDouble("score", 0.0),
                    notes = e.optString("notes").takeIf { it != "null" }.orEmpty(),
                    updatedAt = e.optLong("updatedAt", 0L)
                )
            }
        }
        return dedup.values.sortedByDescending { it.updatedAt }
    }

    suspend fun saveMediaListEntry(
        mediaId: Int,
        status: WatchStatus,
        progress: Int,
        score: Double,
        notes: String,
        token: String
    ): UserListEntry {
        val mutation = """
            mutation (${'$'}mediaId: Int, ${'$'}status: MediaListStatus, ${'$'}progress: Int, ${'$'}score: Float, ${'$'}notes: String) {
              SaveMediaListEntry(mediaId: ${'$'}mediaId, status: ${'$'}status, progress: ${'$'}progress, score: ${'$'}score, notes: ${'$'}notes) {
                id
                status
                progress
                score(format: POINT_10_DECIMAL)
                notes
                updatedAt
                media { $MEDIA_FRAGMENT }
              }
            }
        """.trimIndent()

        val vars = JSONObject().apply {
            put("mediaId", mediaId)
            put("status", status.apiValue)
            put("progress", progress.coerceAtLeast(0))
            put("score", score.coerceIn(0.0, 10.0))
            put("notes", notes)
        }

        val data = executeGraphQL(mutation, vars, token)
        val e = data.optJSONObject("SaveMediaListEntry")
            ?: throw IllegalStateException("Failed to save list entry")
        return UserListEntry(
            entryId = e.optInt("id"),
            media = parseMedia(e.getJSONObject("media")),
            status = WatchStatus.fromApi(e.optString("status")),
            progress = e.optInt("progress", progress),
            score = e.optDouble("score", score),
            notes = e.optString("notes").takeIf { it != "null" }.orEmpty(),
            updatedAt = e.optLong("updatedAt", System.currentTimeMillis() / 1000)
        )
    }

    suspend fun deleteMediaListEntry(entryId: Int, token: String): Boolean {
        val mutation = """
            mutation (${'$'}id: Int) {
              DeleteMediaListEntry(id: ${'$'}id) { deleted }
            }
        """.trimIndent()
        val data = executeGraphQL(mutation, JSONObject().put("id", entryId), token)
        return data.optJSONObject("DeleteMediaListEntry")?.optBoolean("deleted", false) ?: false
    }

    suspend fun toggleMediaFavourite(mediaId: Int, type: MediaType, token: String): Boolean {
        val varName = if (type == MediaType.MANGA) "mangaId" else "animeId"
        val mutation = """
            mutation (${'$'}$varName: Int) {
              ToggleFavourite($varName: ${'$'}$varName) {
                anime { nodes { id } }
                manga { nodes { id } }
              }
            }
        """.trimIndent()
        executeGraphQL(mutation, JSONObject().put(varName, mediaId), token)
        return true
    }

    private fun parseMediaArray(arr: JSONArray): List<MediaItem> = buildList {
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { add(parseMedia(it)) }
        }
    }

    private fun parseMedia(obj: JSONObject): MediaItem {
        val titleObj = obj.optJSONObject("title")
        val coverObj = obj.optJSONObject("coverImage")
        val genresArr = obj.optJSONArray("genres")
        val genres = buildList {
            if (genresArr != null) {
                for (i in 0 until genresArr.length()) {
                    genresArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val studioNodes = obj.optJSONObject("studios")?.optJSONArray("nodes")
            ?: obj.optJSONObject("allStudios")?.optJSONArray("nodes")
        val allStudioNodes = obj.optJSONObject("allStudios")?.optJSONArray("nodes")
        val studios = buildList {
            if (studioNodes != null) {
                for (i in 0 until studioNodes.length()) {
                    studioNodes.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            if (isEmpty() && allStudioNodes != null) {
                for (i in 0 until allStudioNodes.length()) {
                    allStudioNodes.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val nextAiring = obj.optJSONObject("nextAiringEpisode")?.let {
            NextAiringEpisode(
                episode = it.optInt("episode"),
                airingAt = it.optLong("airingAt"),
                timeUntilAiring = it.optLong("timeUntilAiring")
            )
        }
        val trailer = obj.optJSONObject("trailer")?.let {
            val id = it.optString("id")
            val site = it.optString("site")
            if (id.isNotBlank() && site.isNotBlank()) {
                TrailerInfo(id = id, site = site, thumbnail = it.optString("thumbnail").takeIf { t -> t != "null" })
            } else null
        }

        val typeStr = obj.optString("type", "ANIME")
        return MediaItem(
            id = obj.optInt("id"),
            type = if (typeStr.equals("MANGA", ignoreCase = true)) MediaType.MANGA else MediaType.ANIME,
            title = MediaTitle(
                romaji = titleObj?.optString("romaji").orEmpty(),
                english = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" },
                native = titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }
            ),
            coverImage = CoverImage(
                extraLarge = coverObj?.optString("extraLarge")?.takeIf { it.isNotBlank() && it != "null" },
                large = coverObj?.optString("large")?.takeIf { it.isNotBlank() && it != "null" },
                medium = coverObj?.optString("medium")?.takeIf { it.isNotBlank() && it != "null" },
                color = coverObj?.optString("color")?.takeIf { it.isNotBlank() && it != "null" }
            ),
            bannerImage = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
            description = obj.optString("description").takeIf { it.isNotBlank() && it != "null" }?.let(::cleanRichText),
            format = obj.optString("format").takeIf { it.isNotBlank() && it != "null" },
            status = obj.optString("status").takeIf { it.isNotBlank() && it != "null" },
            episodes = obj.optInt("episodes", -1).takeIf { it > 0 },
            chapters = obj.optInt("chapters", -1).takeIf { it > 0 },
            volumes = obj.optInt("volumes", -1).takeIf { it > 0 },
            duration = obj.optInt("duration", -1).takeIf { it > 0 },
            season = obj.optString("season").takeIf { it.isNotBlank() && it != "null" },
            seasonYear = obj.optInt("seasonYear", -1).takeIf { it > 0 },
            averageScore = obj.optInt("averageScore", -1).takeIf { it > 0 },
            meanScore = obj.optInt("meanScore", -1).takeIf { it > 0 },
            popularity = obj.optInt("popularity", -1).takeIf { it > 0 },
            favourites = obj.optInt("favourites", -1).takeIf { it > 0 },
            genres = genres,
            studios = studios,
            nextAiringEpisode = nextAiring,
            trailer = trailer,
            isFavourite = obj.optBoolean("isFavourite", false)
        )
    }

    private fun parseUserProfile(obj: JSONObject): UserProfile {
        val statsObj = obj.optJSONObject("statistics")
        val animeStats = statsObj?.optJSONObject("anime")
        val mangaStats = statsObj?.optJSONObject("manga")
        val favs = obj.optJSONObject("favourites")
        val favAnime = favs?.optJSONObject("anime")?.optJSONArray("nodes")?.let(::parseMediaArray).orEmpty()
        val favManga = favs?.optJSONObject("manga")?.optJSONArray("nodes")?.let(::parseMediaArray).orEmpty()

        return UserProfile(
            id = obj.optInt("id"),
            name = obj.optString("name"),
            avatarUrl = obj.optJSONObject("avatar")?.optString("large")
                ?: obj.optJSONObject("avatar")?.optString("medium"),
            bannerUrl = obj.optString("bannerImage").takeIf { it.isNotBlank() && it != "null" },
            about = obj.optString("about").takeIf { it.isNotBlank() && it != "null" }?.let(::cleanRichText),
            stats = UserStats(
                animeCount = animeStats?.optInt("count", 0) ?: 0,
                episodesWatched = animeStats?.optInt("episodesWatched", 0) ?: 0,
                minutesWatched = animeStats?.optInt("minutesWatched", 0) ?: 0,
                animeMeanScore = animeStats?.optDouble("meanScore", 0.0) ?: 0.0,
                mangaCount = mangaStats?.optInt("count", 0) ?: 0,
                chaptersRead = mangaStats?.optInt("chaptersRead", 0) ?: 0,
                mangaMeanScore = mangaStats?.optDouble("meanScore", 0.0) ?: 0.0
            ),
            favouriteAnime = favAnime,
            favouriteManga = favManga
        )
    }

    fun cleanRichText(raw: String): String {
        return raw
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("~! ", "")
            .replace(" !~", "")
            .replace("~!", "")
            .replace("!~", "")
            .replace(Regex("img\\d*%?\\([^)]+\\)"), "")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }
}
