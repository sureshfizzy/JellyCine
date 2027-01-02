package com.jellycine.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.jellycine.data.DataModuleConfig
import com.jellycine.data.api.*
import com.jellycine.data.datastore.HomeSnapshotStore
import com.jellycine.data.model.*
import com.jellycine.data.network.*
import com.jellycine.data.preferences.NetworkTimeoutConfig
import com.jellycine.data.security.*
import com.jellycine.data.util.*
import io.ktor.client.HttpClient
import kotlin.concurrent.Volatile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.*

data class EpisodeNavigationIds(
    val previousEpisodeId: String? = null,
    val nextEpisodeId: String? = null
)

class MediaRepository(
    private val dataStore: DataStore<Preferences>,
    private val secureSessionStore: TokenStore,
    private val platform: MediaPlatform
) {
    companion object {
        private val SERVER_URL_KEY = stringPreferencesKey("server_url")
        private val SERVER_TYPE_KEY = stringPreferencesKey("server_type")
        private val USER_ID_KEY = stringPreferencesKey("user_id")
        private val PROVIDER_KEYS = listOf("Imdb", "Tmdb", "Tvdb")
        private const val FEATURED_ITEM_LIMIT = 10
        private const val SMART_ROW_FIRST_PAGE_SIZE = 500
        private const val SMART_ROW_PAGE_SIZE = 1000
        private const val SMART_ROW_HISTORY_LIMIT = 150
        private const val SMART_ROW_CACHE_MILLIS = 6 * 60 * 60 * 1000L
        private const val SMART_ROW_FIELDS = "Genres,CommunityRating,ProductionYear,RunTimeTicks,OfficialRating,ChildCount,RecursiveItemCount,UserData"
    }

    private val smartRowCache = mutableMapOf<String, Pair<Long, List<BaseItemDto>>>()

    private val tmdbApi by lazy { TmdbApi(platform.createExternalHttpClient()) }

    fun createExternalHttpClient(): HttpClient = platform.createExternalHttpClient()
    private val themerrDbApi by lazy { ThemerrDbApi(platform.createExternalHttpClient()) }
    private val youtubeApi by lazy { YoutubeApi(platform.createExternalHttpClient()) }
    private val themerrUrlCache = mutableMapOf<String, ThemerrCacheEntry>()
    private val themerrCacheMutex = Mutex()
    private val sessionMutex = Mutex()

    private data class ThemerrCacheEntry(val youtubeUrl: String?)

    private data class ImageAuthState(
        val serverUrl: String?,
        val serverType: String?
    )

    private data class ApiSession(
        val api: MediaServerApi,
        val userId: String,
        val serverType: ServerType?,
        val baseUrl: String,
        val accessToken: String?
    )

    private data class SuggestionsRoute(
        val endpoint: String,
        val userIdQuery: String?
    )

    private data class SessionConfig(
        val serverUrl: String,
        val serverTypeRaw: String?,
        val serverType: ServerType?,
        val accessToken: String?,
        val userId: String,
        val timeoutConfig: NetworkTimeoutConfig
    )

    data class ItemDownloadRequest(
        val itemId: String,
        val displayName: String,
        val downloadUrl: String,
        val authToken: String?,
        val fileExtension: String?,
        val estimatedBytes: Long = 0L,
        val supportsByteRangeResume: Boolean = true
    )

    data class SubtitleDownloadRequest(
        val streamIndex: Int,
        val codec: String,
        val language: String?,
        val displayTitle: String?,
        val isDefault: Boolean,
        val isForced: Boolean,
        val downloadUrl: String,
        val authToken: String?,
        val requestHeaders: Map<String, String> = emptyMap()
    )

    @Volatile
    private var cachedSession: ApiSession? = null

    @Volatile
    private var cachedSessionKey: String? = null

    @Volatile
    private var cachedSessionConfig: SessionConfig? = null

    private val imageAuthCacheTtlMs = 1500L

    @Volatile
    private var cachedImageAuthState: ImageAuthState? = null

    @Volatile
    private var cachedImageAuthAt: Long = 0L

    private val homeSnapshotStore = HomeSnapshotStore(platform.snapshotDirectory)
    private val theIntroDbClient = TheIntroDbClient(
        httpClient = platform.createFastHttpClient(),
        getSeriesItem = { seriesId -> getItemById(seriesId).getOrNull() }
    )
    private val introDbClient = IntroDbClient(
        httpClient = platform.createFastHttpClient(),
        getSeriesItem = { seriesId -> getItemById(seriesId).getOrNull() }
    )

    private val imageAuthStateFlow: Flow<ImageAuthState> = dataStore.data
        .map { preferences ->
            ImageAuthState(
                serverUrl = preferences[SERVER_URL_KEY],
                serverType = preferences[SERVER_TYPE_KEY]
            )
        }
        .distinctUntilChanged()

    private suspend fun getApi(): MediaServerApi? = getApiSession()?.api

    private suspend fun getUserId(): String? = getApiSession()?.userId

    private fun normalizeSubtitleStreamIndex(subtitleStreamIndex: Int?): Int? {
        return subtitleStreamIndex?.takeIf { it >= 0 }
    }

    private fun createPlaybackAuthContext(config: SessionConfig): PlaybackAuthContext {
        return PlaybackAuthContext(
            serverUrl = config.serverUrl,
            serverType = config.serverType,
            accessToken = config.accessToken,
            deviceId = platform.clientDeviceId,
            clientVersion = DataModuleConfig.CLIENT_VERSION
        )
    }

    private suspend fun getSessionConfig(): SessionConfig? {
        val preferences = dataStore.data.first()
        val serverUrl = preferences[SERVER_URL_KEY] ?: return null
        val userId = preferences[USER_ID_KEY] ?: return null
        val serverTypeRaw = preferences[SERVER_TYPE_KEY]
        val serverType = serverTypeRaw?.let {
            runCatching { ServerType.valueOf(it) }.getOrNull()
        }
        val accessToken = secureSessionStore.getToken(AuthSessionIds.buildServerId(serverUrl, userId))
            ?: preferences[LEGACY_ACCESS_TOKEN_KEY]

        return SessionConfig(
            serverUrl = serverUrl,
            serverTypeRaw = serverTypeRaw,
            serverType = serverType,
            accessToken = accessToken,
            userId = userId,
            timeoutConfig = platform.timeoutConfig()
        ).also {
            cachedSessionConfig = it
        }
    }

    private suspend fun getApiSession(): ApiSession? {
        val config = getSessionConfig() ?: return null
        val newSessionKey = buildString {
            append(config.serverUrl)
            append("|")
            append(config.serverTypeRaw ?: "")
            append("|")
            append(config.accessToken ?: "")
            append("|")
            append(config.userId)
            append("|")
            append(config.timeoutConfig.requestTimeoutMs)
            append("|")
            append(config.timeoutConfig.connectionTimeoutMs)
            append("|")
            append(config.timeoutConfig.socketTimeoutMs)
        }

        cachedSession?.let { session ->
            if (cachedSessionKey == newSessionKey) {
                return session
            }
        }

        return sessionMutex.withLock {
            cachedSession?.let { session ->
                if (cachedSessionKey == newSessionKey) {
                    return@withLock session
                }
            }

            val api = platform.createApi(
                baseUrl = config.serverUrl,
                accessToken = config.accessToken,
                serverType = config.serverType,
                timeoutConfig = config.timeoutConfig
            )

            val session = ApiSession(
                api = api,
                userId = config.userId,
                serverType = config.serverType,
                baseUrl = config.serverUrl,
                accessToken = config.accessToken
            )
            cachedSession = session
            cachedSessionKey = newSessionKey
            session
        }
    }

    private fun buildSnapshotKey(config: SessionConfig): String {
        return "${trimTrailingSlash(config.serverUrl)}|${config.userId}"
    }

    fun getPersistedHomeSnapshot(): PersistedHomeSnapshot? {
        return homeSnapshotStore.getPersistedHomeSnapshot()
    }

    suspend fun loadPersistedHomeSnapshot(
        maxAgeMs: Long? = null
    ): PersistedHomeSnapshot? {
        val config = getSessionConfig() ?: return null
        return homeSnapshotStore.loadPersistedHomeSnapshot(
            expectedSnapshotKey = buildSnapshotKey(config),
            maxAgeMs = maxAgeMs
        )
    }

    suspend fun persistHomeSnapshot(
        featuredHomeItems: List<BaseItemDto>? = null,
        continueWatchingItems: List<BaseItemDto>? = null,
        nextUpItems: List<BaseItemDto>? = null,
        homeLibrarySections: List<HomeLibrarySectionData>? = null,
        myMediaLibraries: List<BaseItemDto>? = null,
        username: String? = null,
        serverName: String? = null,
        serverUrl: String? = null,
        profileImageUrl: String? = null,
        isAdministrator: Boolean? = null,
        isVideoTranscodingAllowed: Boolean? = null,
        isAudioTranscodingAllowed: Boolean? = null,
        isSyncTranscodingAllowed: Boolean? = null,
        canManageSubtitles: Boolean? = null,
        subtitleLanguagePreference: String? = null,
        smartRows: Map<String, List<SmartRowData>>? = null,
        studioNames: Set<String>? = null
    ) {
        val config = getSessionConfig() ?: return
        homeSnapshotStore.persistHomeSnapshot(
            snapshotKey = buildSnapshotKey(config),
            featuredHomeItems = featuredHomeItems,
            continueWatchingItems = continueWatchingItems,
            nextUpItems = nextUpItems,
            homeLibrarySections = homeLibrarySections,
            myMediaLibraries = myMediaLibraries,
            username = username,
            serverName = serverName,
            serverUrl = serverUrl,
            profileImageUrl = profileImageUrl,
            isAdministrator = isAdministrator,
            isVideoTranscodingAllowed = isVideoTranscodingAllowed,
            isAudioTranscodingAllowed = isAudioTranscodingAllowed,
            isSyncTranscodingAllowed = isSyncTranscodingAllowed,
            canManageSubtitles = canManageSubtitles,
            subtitleLanguagePreference = subtitleLanguagePreference,
            smartRows = smartRows,
            studioNames = studioNames
        )
    }

    suspend fun clearPersistedHomeSnapshot() {
        homeSnapshotStore.clearPersistedHomeSnapshot()
    }

    suspend fun getLatestItems(
        parentId: String? = null,
        includeItemTypes: String? = "Movie,Series",
        limit: Int? = 20,
        fields: String? = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,ProductionYear,OfficialRating,Overview"
    ): Result<List<BaseItemDto>> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))

            val response = session.api.getLatestItems(
                userId = session.userId,
                parentId = parentId,
                includeItemTypes = includeItemTypes,
                limit = limit,
                fields = fields
            )

            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_LATEST_ITEMS_FAILED, response.code())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSuggestions(
        mediaType: String = "Movie,Series",
        limit: Int = 15,
        fields: String? = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,ProductionYear,Overview"
    ): Result<List<BaseItemDto>> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val route = SuggestionsEndpoint(
                serverType = session.serverType,
                userId = session.userId
            )
            val isEmby = route.userIdQuery == null
            val response = session.api.getSuggestions(
                endpoint = route.endpoint,
                userId = route.userIdQuery,
                mediaType = null,
                type = if (isEmby) null else mediaType,
                includeItemTypes = if (isEmby) mediaType else null,
                limit = limit,
                fields = fields
            )

            if (response.isSuccessful && response.body() != null) {
                val items = response.body()!!.items
                    .orEmpty()
                    .asSequence()
                    .filter { it.id != null && !it.name.isNullOrBlank() }
                    .distinctBy { it.id }
                    .take(limit)
                    .toList()
                Result.success(items)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_SUGGESTIONS_FAILED, response.code())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getMovieRecommendations(
        parentId: String? = null,
        categoryLimit: Int = 8,
        itemLimit: Int = 16,
        fields: String? = "Genres,CommunityRating,ProductionYear,Overview,SeriesName,SeriesId,ParentIndexNumber,IndexNumber,EpisodeCount,RecursiveItemCount,ChildCount,UserData,People"
    ): Result<List<RecommendationDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getMovieRecommendations(
                userId = userId,
                parentId = parentId,
                categoryLimit = categoryLimit,
                itemLimit = itemLimit,
                fields = fields
            )

            if (response.isSuccessful && response.body() != null) {
                val recommendations = response.body().orEmpty()
                    .map { row ->
                        row.copy(
                            items = row.items
                                .orEmpty()
                                .filter { item -> item.id != null && !item.name.isNullOrBlank() }
                                .distinctBy { item -> item.id }
                        )
                    }
                    .filter { it.items.orEmpty().isNotEmpty() }
                Result.success(recommendations)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_MOVIE_RECOMMENDATIONS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun SuggestionsEndpoint(
        serverType: ServerType?,
        userId: String
    ): SuggestionsRoute {
        val isEmby = serverType == ServerType.EMBY
        return if (isEmby) {
            SuggestionsRoute(endpoint = "Users/$userId/Suggestions", userIdQuery = null)
        } else {
            SuggestionsRoute(endpoint = "Items/Suggestions", userIdQuery = userId)
        }
    }

    suspend fun getItemById(itemId: String): Result<BaseItemDto> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))
            val detailFields = "People,Studios,Genres,Overview,ChildCount,RecursiveItemCount,EpisodeCount,SeriesName,SeriesId,OfficialRating,UserData,Chapters,ProviderIds,IndexNumber,ParentIndexNumber,RemoteTrailers,MediaStreams,MediaSources"
            val response = api.getItemById(
                userId = userId,
                itemId = itemId,
                fields = detailFields
            )

            if (response.isSuccessful && response.body() != null) {
                val item = response.body()!!
                val mappedItem = if (
                    item.type == "Episode" &&
                    item.officialRating.isNullOrBlank() &&
                    !item.seriesId.isNullOrBlank()
                ) {
                    val seriesResponse = api.getItemById(
                        userId = userId,
                        itemId = item.seriesId!!,
                        fields = "OfficialRating"
                    )

                    val seriesRating = seriesResponse.body()
                        ?.officialRating
                        ?.takeIf { it.isNotBlank() }

                    if (seriesResponse.isSuccessful && seriesRating != null) {
                        item.copy(officialRating = seriesRating)
                    } else {
                        item
                    }
                } else {
                    item
                }

                Result.success(mappedItem)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_ITEM_FAILED, response.code())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getThemeSongUrls(itemId: String): Result<List<String>> {
        return try {
            val session = getApiSession()
                ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val response = session.api.getThemeMedia(
                itemId = itemId,
                userId = session.userId,
                inheritFromParent = true
            )
            if (!response.isSuccessful) {
                return Result.success(emptyList())
            }

            val urls = response.body()
                ?.themeSongsResult
                ?.items
                .orEmpty()
                .mapNotNull { it.id?.takeIf(String::isNotBlank) }
                .distinct()
                .map { themeSongId ->
                    buildServerUrl(
                        baseUrl = session.baseUrl,
                        encodedPath = "Audio/$themeSongId/stream",
                        queryParams = listOf(
                            "static" to "true",
                            "api_key" to session.accessToken
                        )
                    )
                }
            Result.success(urls)
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            Result.success(emptyList())
        }
    }

    private suspend fun getThemeOwner(
        itemId: String,
        preloadedItem: BaseItemDto?
    ): BaseItemDto? {
        val item = preloadedItem?.takeIf { it.id == itemId }
            ?: getItemById(itemId).getOrNull()
            ?: return null
        val isChildOfSeries = (item.type.equals("Episode", ignoreCase = true) ||
            item.type.equals("Season", ignoreCase = true)) && !item.seriesId.isNullOrBlank()
        return if (isChildOfSeries) {
            getItemById(item.seriesId!!).getOrNull() ?: item
        } else {
            item
        }
    }

    data class ThemeYoutubeSearch(val query: String, val title: String)

    suspend fun getThemeYoutubeSearchQuery(
        itemId: String,
        preloadedItem: BaseItemDto? = null
    ): ThemeYoutubeSearch? = withContext(ioDispatcher) {
        val owner = getThemeOwner(itemId, preloadedItem) ?: return@withContext null
        val isSupported = owner.type.equals("Series", ignoreCase = true) ||
            owner.type.equals("Movie", ignoreCase = true)
        if (!isSupported) return@withContext null
        val title = owner.name?.takeIf(String::isNotBlank)
            ?: owner.originalTitle?.takeIf(String::isNotBlank)
            ?: return@withContext null
        val query = buildString {
            append(title)
            owner.productionYear?.let { append(' ').append(it) }
            append(" theme")
        }
        ThemeYoutubeSearch(query, title)
    }

    suspend fun getThemerrThemeYoutubeUrl(
        itemId: String,
        preloadedItem: BaseItemDto? = null
    ): String? = withContext(ioDispatcher) {
        themerrCacheMutex.withLock { themerrUrlCache[itemId] }?.let { cached ->
            return@withContext cached.youtubeUrl
        }
        val lookupItem = getThemeOwner(itemId, preloadedItem) ?: return@withContext null
        val providerIds = lookupItem.providerIds ?: return@withContext null
        val tmdbId = providerIds.entries
            .firstOrNull { (key, value) -> key.equals("tmdb", ignoreCase = true) && value.isNotBlank() }
            ?.value
        val imdbId = providerIds.entries
            .firstOrNull { (key, value) -> key.equals("imdb", ignoreCase = true) && value.isNotBlank() }
            ?.value
        val youtubeUrl = when {
            lookupItem.type.equals("Series", ignoreCase = true) ->
                tmdbId?.let { themerrDbApi.youtubeThemeUrl("tv_shows", "themoviedb", it) }
            lookupItem.type.equals("Movie", ignoreCase = true) ->
                tmdbId?.let { themerrDbApi.youtubeThemeUrl("movies", "themoviedb", it) }
                    ?: imdbId?.let { themerrDbApi.youtubeThemeUrl("movies", "imdb", it) }
            else -> null
        }
        themerrCacheMutex.withLock { themerrUrlCache[itemId] = ThemerrCacheEntry(youtubeUrl) }
        youtubeUrl
    }

    /**
     * Theme audio from YouTube for items whose server has no theme song: the Themerr link when one
     * exists, otherwise a title search.
     */
    suspend fun getYoutubeThemeAudioUrl(
        itemId: String,
        preloadedItem: BaseItemDto? = null
    ): String? = coroutineScope {
        val search = async {
            getThemeYoutubeSearchQuery(itemId, preloadedItem)
                ?.let { runCatching { youtubeApi.searchAudioUrl(it.query, it.title) }.getOrNull() }
        }
        val themerrUrl = getThemerrThemeYoutubeUrl(itemId, preloadedItem)
        if (!themerrUrl.isNullOrBlank()) {
            search.cancel()
            runCatching { youtubeApi.audioUrl(themerrUrl) }.getOrNull()
        } else {
            search.await()
        }
    }

    suspend fun getCommunityPlaybackSegments(item: BaseItemDto): Result<PlaybackSegments?> {
        val theIntroDbSegments = try {
            theIntroDbClient.getPlaybackSegments(item)
        } catch (e: Exception) {
            null
        }
        if (theIntroDbSegments?.intro != null) {
            return Result.success(theIntroDbSegments)
        }

        val introDbSegments = try {
            introDbClient.getPlaybackSegments(item)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val mergedSegments = when {
            theIntroDbSegments == null && introDbSegments == null -> null
            theIntroDbSegments == null -> introDbSegments
            introDbSegments?.intro == null -> theIntroDbSegments.takeIf { it.hasAnySegments() }
            else -> theIntroDbSegments.copy(intro = theIntroDbSegments.intro ?: introDbSegments.intro)
        }

        return Result.success(mergedSegments)
    }

    suspend fun getLocalVersions(item: BaseItemDto): Result<List<BaseItemDto>> {
        return try {
            val itemType = item.type?.takeIf { type ->
                type.equals("Movie", ignoreCase = true) ||
                    type.equals("Episode", ignoreCase = true)
            } ?: return Result.success(emptyList())

            if (item.id.isNullOrBlank()) {
                return Result.success(emptyList())
            }

            val providerLookup = item.localVersionLookup()
                ?: return Result.success(listOf(item))

            val result = getUserItems(
                includeItemTypes = itemType,
                recursive = true,
                anyProviderIdEquals = providerLookup,
                limit = 100,
                fields = "MediaStreams,MediaSources,UserData"
            )

            if (result.isFailure) {
                return Result.failure(result.exceptionOrNull() ?: Exception("Failed to fetch local versions"))
            }

            val versions = (item.localMediaVersions() + listOf(item) + result.getOrThrow().items.orEmpty())
                .filter { candidate ->
                    candidate.id != null &&
                        candidate.type.equals(itemType, ignoreCase = true)
                }
                .distinctBy { version ->
                    version.mediaSources.orEmpty().firstOrNull()?.path?.lowercase()
                        ?: version.id.orEmpty()
                }

            Result.success(versions)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun BaseItemDto.mergeVersionKey(): String {
        val tmdb = providerIds?.entries
            ?.firstOrNull { it.key.equals("Tmdb", ignoreCase = true) }?.value
        val imdb = providerIds?.entries
            ?.firstOrNull { it.key.equals("Imdb", ignoreCase = true) }?.value
        return when {
            !tmdb.isNullOrBlank() -> "tmdb:${type.orEmpty()}:$tmdb"
            !imdb.isNullOrBlank() -> "imdb:${type.orEmpty()}:$imdb"
            else -> id ?: name?.lowercase()?.trim() ?: hashCode().toString()
        }
    }

    fun versionMergeKey(item: BaseItemDto): String = item.mergeVersionKey()

    /**
     * Merges multiple versions of the same movie (TMDB/IMDB/name+year) or the same episode
     * (TVDB or series+season+episode) into one entry, keeping the first (most recently played).
     */
    fun dedupeContinueItems(items: List<BaseItemDto>): List<BaseItemDto> {
        val seenKeys = mutableSetOf<String>()
        return items
            .filter { item ->
                item.id != null &&
                    (
                        !item.name.isNullOrBlank() ||
                            !item.episodeTitle.isNullOrBlank() ||
                            !item.seriesName.isNullOrBlank()
                        )
            }
            .filter { item ->
                val keys = if (item.type.equals("Episode", ignoreCase = true)) {
                    buildSet {
                        item.providerIds?.get("Tvdb")?.let { add("tvdb:$it") }
                        add("${item.seriesName ?: item.name}:S${item.parentIndexNumber}E${item.indexNumber}")
                    }
                } else {
                    buildSet {
                        item.providerIds?.get("Tmdb")?.let { add("tmdb:$it") }
                        item.providerIds?.get("Imdb")?.let { add("imdb:$it") }
                        add("${item.name}:${item.productionYear}")
                    }
                }
                if (keys.any { it in seenKeys }) {
                    false
                } else {
                    seenKeys.addAll(keys)
                    true
                }
            }
    }

    suspend fun getSimilarItems(
        itemId: String,
        limit: Int = 12,
        fields: String? = "Overview,Genres,CommunityRating,ProductionYear,OfficialRating,SeriesName,SeriesId,UserData,ProviderIds"
    ): Result<List<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getSimilarItems(
                itemId = itemId,
                userId = userId,
                limit = limit,
                fields = fields
            )

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                Result.success(
                    queryResult.items.orEmpty()
                        .filter { it.id != itemId }
                        .distinctBy { it.mergeVersionKey() }
                )
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_SIMILAR_ITEMS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserItems(
        parentId: String? = null,
        personIds: String? = null,
        genres: String? = null,
        genreIds: String? = null,
        includeItemTypes: String? = null,
        recursive: Boolean? = null,
        sortBy: String? = null,
        sortOrder: String? = null,
        limit: Int? = null,
        startIndex: Int? = null,
        filters: String? = null,
        anyProviderIdEquals: String? = null,
        studioIds: String? = null,
        fields: String? = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,ProductionYear,OfficialRating,Overview",
        enableUserData: Boolean? = null,
        nameLessThan: String? = null
    ): Result<QueryResult<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getUserItems(
                userId = userId,
                parentId = parentId,
                personIds = personIds,
                genres = genres,
                genreIds = genreIds,
                includeItemTypes = includeItemTypes,
                recursive = recursive,
                sortBy = sortBy,
                sortOrder = sortOrder,
                limit = limit,
                startIndex = startIndex,
                filters = filters,
                anyProviderIdEquals = anyProviderIdEquals,
                studioIds = studioIds,
                fields = fields,
                enableUserData = enableUserData,
                nameLessThan = nameLessThan
            )

            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_USER_ITEMS_FAILED, response.code())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Hide empty Studios/Networks tiles.
    suspend fun getAvailableStudioNames(): Set<String> {
        val api = getApi() ?: return emptySet()
        val userId = getUserId()
        return try {
            val response = api.getStudios(userId = userId, searchTerm = null, limit = 2000)
            response.body()?.items.orEmpty()
                .mapNotNull { it.name?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
                .toSet()
                .also { names -> if (names.isNotEmpty()) persistHomeSnapshot(studioNames = names) }
        } catch (_: Exception) {
            emptySet()
        }
    }

    // Resolves studio/network names to the server's studio ids.
    suspend fun resolveStudioIds(names: List<String>): List<String> {
        if (names.isEmpty()) return emptyList()
        val api = getApi() ?: return emptyList()
        val userId = getUserId()
        val resolved = LinkedHashSet<String>()
        for (name in names) {
            val query = name.trim()
            if (query.isEmpty()) continue
            try {
                val response = api.getStudios(userId = userId, searchTerm = query, limit = 20)
                val studios = response.body()?.items.orEmpty()
                studios.firstOrNull { it.name?.equals(query, ignoreCase = true) == true }
                    ?.id
                    ?.takeIf { it.isNotBlank() }
                    ?.let { resolved.add(it) }
            } catch (_: Exception) {
            }
        }
        return resolved.toList()
    }

    suspend fun loadWatchedItems(includeItemTypes: String): Result<List<BaseItemDto>> {
        val expectedTypes = includeItemTypes.split(',').map { it.trim() }.toSet()
        val result = getUserItems(
            includeItemTypes = includeItemTypes,
            recursive = true,
            sortBy = "DatePlayed",
            sortOrder = "Descending",
            filters = "IsPlayed",
            fields = "SeriesName,SeriesId,EpisodeCount,RecursiveItemCount,ChildCount,IndexNumber,ParentIndexNumber,ProductionYear,RunTimeTicks,Overview,ProviderIds,UserData"
        ).getOrElse { return Result.failure(it) }

        return runCatching {
            val items = result.items.orEmpty()
                .filter { item ->
                    item.id != null &&
                        !item.name.isNullOrBlank() &&
                        item.type in expectedTypes &&
                        item.userData?.played == true
                }

            if (expectedTypes == setOf("Episode")) {
                val seriesById = getWatchedSeriesById(items.mapNotNull { it.seriesId })
                items
                    .filter { item -> item.watchedEpisodeTmdbKey(seriesById) != null }
                    .distinctBy { item -> item.watchedEpisodeTmdbKey(seriesById) }
            } else {
                items
                    .filter { item -> item.watchedTmdbKey() != null }
                    .distinctBy { item -> item.watchedTmdbKey() }
            }
        }
    }

    suspend fun loadSeriesForWatchedEpisodes(watchedEpisodes: List<BaseItemDto>): Result<List<BaseItemDto>> {
        val orderedSeriesIds = watchedEpisodes.mapNotNull { it.seriesId }.distinct()
        if (orderedSeriesIds.isEmpty()) return Result.success(emptyList())

        return runCatching {
            val seriesById = getWatchedSeriesById(orderedSeriesIds)
            orderedSeriesIds.mapNotNull(seriesById::get)
                .filter { item -> item.watchedTmdbKey() != null }
                .distinctBy { item -> item.watchedTmdbKey() }
        }
    }

    private suspend fun getWatchedSeriesById(seriesIds: List<String>): Map<String, BaseItemDto> {
        return seriesIds.distinct()
            .mapNotNull { seriesId -> getItemById(seriesId).getOrNull() }
            .filter { item -> item.id != null && !item.name.isNullOrBlank() && item.type == "Series" }
            .associateBy { item -> item.id.orEmpty() }
    }

    private fun BaseItemDto.watchedEpisodeTmdbKey(seriesById: Map<String, BaseItemDto>): String? {
        val seriesTmdb = seriesId?.let(seriesById::get)?.tmdbProviderId() ?: return null
        val season = parentIndexNumber ?: return null
        val episode = indexNumber ?: return null
        return "Episode:tmdb:$seriesTmdb:s$season:e$episode"
    }

    private fun BaseItemDto.watchedTmdbKey(): String? {
        return tmdbProviderId()?.let { "${type.orEmpty()}:tmdb:$it" }
    }

    private fun BaseItemDto.tmdbProviderId(): String? {
        return providerIds.orEmpty()
            .entries
            .firstOrNull { (key, value) -> key.equals("Tmdb", ignoreCase = true) && value.isNotBlank() }
            ?.value
    }

    suspend fun getItemsForPerson(
        personId: String,
        limit: Int = 120
    ): Result<List<BaseItemDto>> {
        return getUserItems(
            personIds = personId,
            includeItemTypes = "Movie,Series,Episode",
            recursive = true,
            sortBy = "SortName",
            sortOrder = "Ascending",
            limit = limit,
            fields = "Genres,CommunityRating,ProductionYear,Overview,SeriesName,SeriesId,ParentIndexNumber,IndexNumber,EpisodeCount,RecursiveItemCount,ChildCount,UserData,ProviderIds"
        ).map { result ->
            result.items
                .orEmpty()
                .filter { it.id != null && !it.name.isNullOrBlank() }
                .distinctBy { it.mergeVersionKey() }
        }
    }

    suspend fun getFavoriteItems(
        includeItemTypes: String? = "Movie,Series,Episode",
        limit: Int? = null,
        startIndex: Int? = null
    ): Result<QueryResult<BaseItemDto>> {
        return getUserItems(
            includeItemTypes = includeItemTypes,
            recursive = true,
            sortBy = "DateCreated",
            sortOrder = "Descending",
            limit = limit,
            startIndex = startIndex,
            filters = "IsFavorite",
            fields = "SeriesName,SeriesId,EpisodeCount,RecursiveItemCount,ChildCount,IndexNumber,ParentIndexNumber,ProductionYear,RunTimeTicks,Overview,DateCreated,ProviderIds"
        ).map { result ->
            result.copy(items = result.items?.distinctBy { it.mergeVersionKey() })
        }
    }

    suspend fun getFeaturedItems(includeItemTypes: String, parentId: String? = null): Result<QueryResult<BaseItemDto>> {
        return getUserItems(
            parentId = parentId,
            includeItemTypes = includeItemTypes,
            sortBy = "Random",
            limit = FEATURED_ITEM_LIMIT,
            startIndex = 0,
            recursive = true,
            fields = "BasicSyncInfo,Genres,CommunityRating,CriticRating,ProductionYear,PremiereDate,OfficialRating,Overview,RemoteTrailers"
        )
    }

    suspend fun getSmartRowCandidates(
        includeItemType: String,
        parentId: String? = null,
        themeGenre: String? = null,
        onFirstPage: (suspend (List<BaseItemDto>) -> Unit)? = null
    ): Result<List<BaseItemDto>> {
        val cacheKey = "${getUserId()}:$includeItemType:$parentId:$themeGenre"
        smartRowCache[cacheKey]
            ?.takeIf { currentTimeMillis() - it.first < SMART_ROW_CACHE_MILLIS }
            ?.let { return Result.success(it.second) }
        val first = getSmartRowPage(includeItemType, parentId, themeGenre, 0, SMART_ROW_FIRST_PAGE_SIZE)
        val firstPage = first.getOrNull()
            ?: return Result.failure(first.exceptionOrNull() ?: Exception())
        val total = firstPage.totalRecordCount ?: 0
        val items = coroutineScope {
            val rest = (SMART_ROW_FIRST_PAGE_SIZE until total step SMART_ROW_PAGE_SIZE)
                .map { startIndex -> async { getSmartRowPage(includeItemType, parentId, themeGenre, startIndex, SMART_ROW_PAGE_SIZE).getOrNull()?.items.orEmpty() } }
            if (rest.isNotEmpty()) onFirstPage?.invoke(firstPage.items.orEmpty())
            firstPage.items.orEmpty() + rest.awaitAll().flatten()
        }
        smartRowCache[cacheKey] = currentTimeMillis() to items
        return Result.success(items)
    }

    private suspend fun getSmartRowPage(includeItemType: String, parentId: String?, themeGenre: String?, startIndex: Int, limit: Int): Result<QueryResult<BaseItemDto>> {
        return getUserItems(
            parentId = parentId,
            includeItemTypes = includeItemType,
            recursive = true,
            sortBy = "CommunityRating",
            sortOrder = "Descending",
            limit = limit,
            startIndex = startIndex,
            genres = themeGenre,
            fields = if (themeGenre == null) SMART_ROW_FIELDS else "Overview,Tags"
        )
    }

    suspend fun getSmartRowHistory(): Result<List<BaseItemDto>> {
        return getUserItems(
            includeItemTypes = "Movie,Series",
            recursive = true,
            sortBy = "DatePlayed",
            sortOrder = "Descending",
            limit = SMART_ROW_HISTORY_LIMIT,
            fields = "Genres,ProductionYear,UserData"
        ).map { result ->
            result.items.orEmpty().filter { it.userData?.lastPlayedDate != null || it.userData?.played == true }
        }
    }

    suspend fun getSmartRowEpisodeHistory(): Result<List<BaseItemDto>> {
        return getUserItems(
            includeItemTypes = "Episode",
            recursive = true,
            filters = "IsPlayed",
            sortBy = "DatePlayed",
            sortOrder = "Descending",
            limit = SMART_ROW_HISTORY_LIMIT,
            fields = "UserData"
        ).map { result ->
            result.items.orEmpty().filter { it.seriesId != null }
        }
    }

    suspend fun getSmartRowFavorites(): Result<List<BaseItemDto>> {
        return getUserItems(
            includeItemTypes = "Movie,Series",
            recursive = true,
            filters = "IsFavorite",
            fields = "Genres,ProductionYear"
        ).map { it.items.orEmpty() }
    }

    suspend fun setFavoriteStatus(itemId: String, isFavorite: Boolean): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = if (isFavorite) {
                api.markAsFavorite(userId = userId, itemId = itemId)
            } else {
                api.unmarkAsFavorite(userId = userId, itemId = itemId)
            }

            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(
                    Exception(
                        "Failed to ${if (isFavorite) "favorite" else "unfavorite"} item: ${response.code()} - ${response.message()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setPlayedStatus(itemId: String, isPlayed: Boolean): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = if (isPlayed) {
                api.markAsPlayed(userId = userId, itemId = itemId)
            } else {
                api.unmarkAsPlayed(userId = userId, itemId = itemId)
            }

            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(
                    Exception(
                        "Failed to ${if (isPlayed) "mark item watched" else "mark item unwatched"}: ${response.code()} - ${response.message()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setSeriesPlayedStatus(seriesId: String, isPlayed: Boolean): Result<Unit> {
        return setPlayedStatus(itemId = seriesId, isPlayed = isPlayed)
    }

    suspend fun getUserViews(): Result<QueryResult<BaseItemDto>> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val response = session.api.getUserViews(session.userId)

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                val orderedViewIds = getCurrentUser()
                    .getOrNull()
                    ?.configuration
                    ?.orderedViews

                Result.success(
                    queryResult.copy(
                        items = queryResult.items?.orderedViews(orderedViewIds)
                    )
                )
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_USER_VIEWS_FAILED, response.code())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getHomeLibraries(): Result<List<BaseItemDto>> =
        getUserViews().map { result ->
            result.items.orEmpty()
                .filter { library ->
                    library.id != null &&
                        !library.name.isNullOrBlank() &&
                        library.collectionType != "playlists" &&
                        library.collectionType != "folders" &&
                        (library.type == "CollectionFolder" || library.type == "Folder")
                }
                .distinctBy { it.id }
        }

    private fun List<BaseItemDto>.orderedViews(orderedViewIds: List<String>?): List<BaseItemDto> {
        val orderedLookup = orderedViewIds
            .orEmpty()
            .mapIndexedNotNull { index, viewId ->
                viewId.takeIf { it.isNotBlank() }?.let { it to index }
            }
            .toMap()

        if (orderedLookup.isEmpty()) return this

        return mapIndexed { originalIndex, item -> originalIndex to item }
            .sortedWith(
                compareBy<Pair<Int, BaseItemDto>> { (_, item) ->
                    orderedLookup[item.id] ?: Int.MAX_VALUE
                }.thenBy { (originalIndex, _) ->
                    originalIndex
                }
            )
            .map { (_, item) -> item }
    }

    suspend fun getHomeLibrarySections(
        maxLibraries: Int? = null,
        itemsPerLibrary: Int = 20,
        hideWatched: Boolean = false
    ): Result<List<HomeLibrarySectionData>> = coroutineScope {
        val viewsResult = getUserViews()
        viewsResult.fold(
            onSuccess = { queryResult ->
                val libraries = queryResult.items
                    .orEmpty()
                    .asSequence()
                    .filter { library ->
                        val libraryId = library.id
                        val libraryName = library.name
                        val type = library.type
                        val collectionType = library.collectionType
                        libraryId != null &&
                            !libraryName.isNullOrBlank() &&
                            collectionType != "playlists" &&
                            collectionType != "folders" &&
                            (type == "CollectionFolder" || type == "Folder") &&
                            (collectionType == "movies" || collectionType == "tvshows" || collectionType == "boxsets" || collectionType == null)
                    }
                    .distinctBy { it.id }
                    .let { sequence ->
                        if (maxLibraries != null) sequence.take(maxLibraries) else sequence
                    }
                    .toList()

                if (libraries.isEmpty()) {
                    return@fold Result.success(emptyList<HomeLibrarySectionData>())
                }

                val session = getApiSession() ?: return@fold Result.failure(
                    Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE))
                )
                val fields = "SeriesName,SeriesId,EpisodeCount,RecursiveItemCount,ChildCount,ProductionYear,EndDate,IndexNumber,ParentIndexNumber,UserData,DateCreated"
                val sectionFetchSemaphore = Semaphore(4)

                val sections = libraries.map { library ->
                    async(ioDispatcher) {
                        sectionFetchSemaphore.withPermit {
                            val libraryId = library.id ?: return@withPermit null
                            val includeItemTypes = when (library.collectionType) {
                                "movies" -> "Movie"
                                "tvshows" -> "Episode,Series"
                                "boxsets" -> "BoxSet"
                                else -> "Movie,Series,Episode"
                            }

                            val latestItemsResponse = runCatching {
                                session.api.getLatestItems(
                                    userId = session.userId,
                                    parentId = libraryId,
                                    includeItemTypes = includeItemTypes,
                                    limit = itemsPerLibrary,
                                    fields = fields,
                                    isPlayed = if (hideWatched) false else null
                                )
                            }.getOrNull()

                            val latestItems: List<BaseItemDto> =
                                if (latestItemsResponse?.isSuccessful == true) {
                                    latestItemsResponse.body().orEmpty()
                                } else {
                                    emptyList()
                                }

                            val episodeAddedDates = if (library.collectionType == "tvshows") {
                                runCatching {
                                    session.api.getUserItems(
                                        userId = session.userId,
                                        parentId = libraryId,
                                        includeItemTypes = "Episode",
                                        recursive = true,
                                        sortBy = "DateCreated",
                                        sortOrder = "Descending",
                                        limit = itemsPerLibrary * 5,
                                        fields = "SeriesId,DateCreated"
                                    ).body()?.items.orEmpty()
                                }.getOrDefault(emptyList()).reversed().associate { it.seriesId to it.dateCreated }
                            } else {
                                emptyMap()
                            }

                            val items = latestItems
                                .asSequence()
                                .filter { it.id != null && !it.name.isNullOrBlank() }
                                .distinctBy { it.id }
                                .map { item ->
                                    episodeAddedDates[item.id]?.let { item.copy(dateLastMediaAdded = it) } ?: item
                                }
                                .toList()

                            HomeLibrarySectionData(
                                library = library,
                                items = items
                            )
                        }
                    }
                }.awaitAll()
                    .filterNotNull()
                    .filter { it.items.isNotEmpty() }

                Result.success(sections)
            },
            onFailure = { error ->
                Result.failure(error)
            }
        )
    }

    private suspend fun getImageAuthState(): ImageAuthState {
        val now = currentTimeMillis()
        cachedImageAuthState?.let { cached ->
            if (now - cachedImageAuthAt < imageAuthCacheTtlMs) {
                return cached
            }
        }

        val config = getSessionConfig()
        val state = ImageAuthState(
            serverUrl = config?.serverUrl,
            serverType = config?.serverTypeRaw
        )
        cachedImageAuthState = state
        cachedImageAuthAt = now
        return state
    }

    private fun MutableList<Pair<String, String?>>.addImageSize(serverType: String?, width: Int?, height: Int?) {
        val isEmby = serverType == ServerType.EMBY.name
        width?.let { add((if (isEmby || height == null) "maxWidth" else "fillWidth") to it.toString()) }
        height?.let { add((if (isEmby || width == null) "maxHeight" else "fillHeight") to it.toString()) }
    }

    suspend fun getImageUrlString(
        itemId: String,
        imageType: String = "Primary",
        width: Int? = null,
        height: Int? = null,
        quality: Int? = 90,
        enableImageEnhancers: Boolean = true,
        imageTag: String? = null
    ): String? {
        val authState = getImageAuthState()
        val serverUrl = authState.serverUrl
        if (serverUrl.isNullOrEmpty() || itemId.isBlank()) {
            return null
        }

        val queryParams = mutableListOf<Pair<String, String?>>()
        queryParams.addImageSize(authState.serverType, width, height)
        quality?.let { queryParams.add("quality" to it.toString()) }
        imageTag?.takeIf { it.isNotBlank() }?.let { queryParams.add("tag" to it) }
        if (!enableImageEnhancers) {
            queryParams.add("HasImageEnhancers" to "false")
            queryParams.add("EnableImageEnhancers" to "false")
        }
        return buildServerUrl(baseUrl = serverUrl, encodedPath = "Items/$itemId/Images/$imageType", queryParams = queryParams)
    }

    suspend fun getImageAuthHeaders(): Map<String, String> {
        val config = getSessionConfig() ?: return emptyMap()
        val authHeader = AuthHeaderDto.fromServerType(
            serverType = config.serverType,
            deviceId = platform.clientDeviceId,
            version = DataModuleConfig.CLIENT_VERSION,
            accessToken = config.accessToken
        ).asHeaderValue()
        return mapOf(
            "Authorization" to authHeader,
            "X-Emby-Authorization" to authHeader
        )
    }

    suspend fun getTmdbLogoUrl(item: BaseItemDto): String? = withContext(ioDispatcher) {
        if (!platform.isInternetAvailable()) return@withContext null
        val lookupItem = if (item.type.equals("Episode", ignoreCase = true) && !item.seriesId.isNullOrBlank()) {
            getItemById(item.seriesId!!).getOrNull() ?: item
        } else {
            item
        }
        val tmdbId = lookupItem.providerIds
            ?.entries
            ?.firstOrNull { (key, value) ->
                key.equals("tmdb", ignoreCase = true) && value.isNotBlank()
            }
            ?.value
            ?: return@withContext null
        val tmdbType = when {
            lookupItem.type.equals("Series", ignoreCase = true) -> "tv"
            lookupItem.type.equals("Movie", ignoreCase = true) -> "movie"
            else -> return@withContext null
        }
        tmdbApi.titleLogoUrl(tmdbType, tmdbId)
    }

    suspend fun getTmdbExtras(item: BaseItemDto, language: String? = null): List<MediaExtra> = withContext(ioDispatcher) {
        if (!platform.isInternetAvailable()) return@withContext emptyList()
        val lookupItem = if (item.type.equals("Episode", ignoreCase = true) && !item.seriesId.isNullOrBlank()) {
            getItemById(item.seriesId!!).getOrNull() ?: item
        } else {
            item
        }
        val tmdbId = lookupItem.providerIds
            ?.entries
            ?.firstOrNull { (key, value) ->
                key.equals("tmdb", ignoreCase = true) && value.isNotBlank()
            }
            ?.value
            ?: return@withContext emptyList()
        val tmdbType = when {
            lookupItem.type.equals("Series", ignoreCase = true) -> "tv"
            lookupItem.type.equals("Movie", ignoreCase = true) -> "movie"
            else -> return@withContext emptyList()
        }
        tmdbApi.fetchExtras(tmdbType, tmdbId, language)
    }

    suspend fun getLocalizedTrailerUrl(item: BaseItemDto, language: String): String? =
        if (language.isBlank()) null
        else getTmdbExtras(item, language).firstOrNull { it.type.equals("Trailer", ignoreCase = true) }?.url

    suspend fun getTrendingClips(
        filters: com.jellycine.data.model.ClipFeedFilters = com.jellycine.data.model.ClipFeedFilters()
    ): List<com.jellycine.data.model.ClipFeedItem> =
        withContext(ioDispatcher) {
            runCatching { tmdbApi.fetchTrendingClips(filters) }.getOrDefault(emptyList())
        }

    suspend fun searchShortClipKeys(title: String, maxVideoHeight: Int, maxResults: Int = 2): List<String> =
        runCatching { youtubeApi.searchShortClipKeys(title, maxVideoHeight, maxResults) }.getOrDefault(emptyList())

    suspend fun getClipStreamUrl(watchUrl: String, maxVideoHeight: Int = Int.MAX_VALUE): String? =
        runCatching { youtubeApi.clipStreamUrl(watchUrl, maxVideoHeight) }.getOrNull()

    suspend fun getTmdbReviews(item: BaseItemDto): List<TmdbReview> = withContext(ioDispatcher) {
        if (!platform.isInternetAvailable()) return@withContext emptyList()
        val lookupItem = if (item.type.equals("Episode", ignoreCase = true) && !item.seriesId.isNullOrBlank()) {
            getItemById(item.seriesId!!).getOrNull() ?: item
        } else {
            item
        }
        val tmdbType = when {
            lookupItem.type.equals("Series", ignoreCase = true) -> "tv"
            lookupItem.type.equals("Movie", ignoreCase = true) -> "movie"
            else -> return@withContext emptyList()
        }
        val tmdbId = resolveTmdbId(lookupItem, tmdbType) ?: return@withContext emptyList()
        tmdbApi.fetchReviews(tmdbType, tmdbId)
    }

    // Prefers the Tmdb provider id, falling back to /find via the Tvdb (TV) or Imdb id.
    private suspend fun resolveTmdbId(item: BaseItemDto, tmdbType: String): String? {
        fun providerId(key: String): String? = item.providerIds
            ?.entries
            ?.firstOrNull { (k, v) -> k.equals(key, ignoreCase = true) && v.isNotBlank() }
            ?.value

        providerId("Tmdb")?.let { return it }
        if (tmdbType == "tv") {
            providerId("Tvdb")?.let { tvdb ->
                tmdbApi.findTmdbId(tvdb, "tvdb_id", tmdbType)?.let { return it }
            }
        }
        providerId("Imdb")?.let { imdb ->
            tmdbApi.findTmdbId(imdb, "imdb_id", tmdbType)?.let { return it }
        }
        return null
    }

    fun getImageUrl(
        itemId: String,
        imageType: String = "Primary",
        width: Int? = null,
        height: Int? = null,
        quality: Int? = 90,
        enableImageEnhancers: Boolean = true,
        imageTag: String? = null
    ): Flow<String?> {
        return imageAuthStateFlow.map { authState ->
            val serverUrl = authState.serverUrl
            if (serverUrl != null && itemId.isNotEmpty()) {
                val queryParams = mutableListOf<Pair<String, String?>>()
                queryParams.addImageSize(authState.serverType, width, height)
                quality?.let { queryParams.add("quality" to it.toString()) }
                imageTag?.takeIf { it.isNotBlank() }?.let { queryParams.add("tag" to it) }
                if (!enableImageEnhancers) {
                    queryParams.add("HasImageEnhancers" to "false")
                    queryParams.add("EnableImageEnhancers" to "false")
                }
                buildServerUrl(baseUrl = serverUrl, encodedPath = "Items/$itemId/Images/$imageType", queryParams = queryParams)
            } else {
                null
            }
        }
    }

    fun getBackdropImageUrl(
        itemId: String,
        imageIndex: Int = 0,
        width: Int? = null,
        height: Int? = null,
        quality: Int? = 90,
        enableImageEnhancers: Boolean = true,
        imageTag: String? = null
    ): Flow<String?> {
        return imageAuthStateFlow.map { authState ->
            val serverUrl = authState.serverUrl
            if (serverUrl != null && itemId.isNotEmpty()) {
                val queryParams = mutableListOf<Pair<String, String?>>()
                queryParams.addImageSize(authState.serverType, width, height)
                quality?.let { queryParams.add("quality" to it.toString()) }
                imageTag?.takeIf { it.isNotBlank() }?.let { queryParams.add("tag" to it) }
                if (!enableImageEnhancers) {
                    queryParams.add("HasImageEnhancers" to "false")
                    queryParams.add("EnableImageEnhancers" to "false")
                }
                buildServerUrl(baseUrl = serverUrl, encodedPath = "Items/$itemId/Images/Backdrop/$imageIndex", queryParams = queryParams)
            } else {
                null
            }
        }
    }

    suspend fun getRecentlyAddedMovies(limit: Int = 10): Result<List<BaseItemDto>> {
        return getLatestItems(
            includeItemTypes = "Movie",
            limit = limit,
            fields = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,ProductionYear,Overview"
        )
    }

    suspend fun getRecentlyAddedSeries(limit: Int = 10): Result<List<BaseItemDto>> {
        return getLatestItems(
            includeItemTypes = "Series",
            limit = limit,
            fields = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,ProductionYear,Overview"
        )
    }

    suspend fun getRecentlyAddedEpisodes(limit: Int = 10): Result<List<BaseItemDto>> {
        return getLatestItems(
            includeItemTypes = "Episode",
            limit = limit
        )
    }

    suspend fun getGenres(
        parentId: String? = null,
        includeItemTypes: String? = null,
        recursive: Boolean? = true,
        sortBy: String? = "SortName",
        sortOrder: String? = "Ascending"
    ): Result<List<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getGenres(
                userId = userId,
                parentId = parentId,
                includeItemTypes = includeItemTypes,
                recursive = recursive,
                sortBy = sortBy,
                sortOrder = sortOrder,
                enableTotalRecordCount = true,
                enableImages = false
            )

            if (response.isSuccessful && response.body() != null) {
                val body = response.body()!!
                val items = body.items ?: emptyList()

                Result.success(items)
            } else {
                val errorMsg = "Failed to fetch genres: ${response.code()} - ${response.message()}"

                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {

            Result.failure(e)
        }
    }

    /**
     * Get filtered genres like the official Jellyfin web client
     * This filters out redundant individual genres when compound genres exist
     */
    suspend fun getFilteredGenres(
        parentId: String? = null,
        includeItemTypes: String? = null,
        recursive: Boolean? = true,
        sortBy: String? = "SortName",
        sortOrder: String? = "Ascending"
    ): Result<List<BaseItemDto>> {
        return try {
            val genresResult = getGenres(parentId, includeItemTypes, recursive, sortBy, sortOrder)

            genresResult.fold(
                onSuccess = { genres ->
                    val filteredGenres = filterRedundantGenres(genres, includeItemTypes)
                    Result.success(filteredGenres)
                },
                onFailure = { exception ->
                    Result.failure(exception)
                }
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Filter out redundant individual genres when compound genres exist
     * Based on how the official Jellyfin web client handles genre display
     */
    private fun filterRedundantGenres(genres: List<BaseItemDto>, includeItemTypes: String? = null): List<BaseItemDto> {
        val genreNames = genres.mapNotNull { it.name }.toSet()

        // Define compound genre patterns and their individual components
        // Based on common TMDB/TVDB genre patterns
        val compoundGenreMap = mapOf(
            "Action & Adventure" to setOf("Action", "Adventure"),
            "Sci-Fi & Fantasy" to setOf("Sci-Fi", "Science Fiction", "Fantasy", "Sci Fi", "SciFi"),
            "Crime & Mystery" to setOf("Crime", "Mystery"),
            "Comedy & Drama" to setOf("Comedy", "Drama"),
            "Horror & Thriller" to setOf("Horror", "Thriller"),
            "Romance & Drama" to setOf("Romance", "Drama"),
            "War & Politics" to setOf("War", "Politics"),
            "Kids & Family" to setOf("Kids", "Family", "Children"),
            "News & Documentary" to setOf("News", "Documentary"),
            "Reality & Talk Show" to setOf("Reality", "Talk Show", "Talk"),
            "Soap & Drama" to setOf("Soap", "Drama")
        )

        // Additional genre consolidation rules (prefer one over the other)
        val genreConsolidationMap = mapOf(
            "Talk" to setOf("Talk-Show", "Talk Show"),
            "Reality" to setOf("Reality TV", "Reality-TV"),
            "Mystery" to setOf("Thriller"),
            "Animation" to setOf("Anime")
        )

        // Find which compound genres actually exist in the data
        val existingCompoundGenres = genreNames.filter { genreName ->
            compoundGenreMap.keys.any { compound ->
                genreName.equals(compound, ignoreCase = true)
            }
        }

        // Collect all individual genres that should be filtered out
        val genresToFilter = mutableSetOf<String>()
        existingCompoundGenres.forEach { compoundGenre ->
            compoundGenreMap.entries.find {
                it.key.equals(compoundGenre, ignoreCase = true)
            }?.value?.let { individuals ->
                genresToFilter.addAll(individuals)
            }
        }

        // Also handle any other " & " patterns dynamically
        val dynamicCompoundGenres = genreNames.filter {
            it.contains(" & ") && !compoundGenreMap.keys.any { compound ->
                it.equals(compound, ignoreCase = true)
            }
        }

        dynamicCompoundGenres.forEach { compound ->
            val parts = compound.split(" & ").map { it.trim() }
            genresToFilter.addAll(parts)
        }

        // Apply genre consolidation rules
        genreConsolidationMap.forEach { (preferredGenre, genresToMerge) ->
            // If the preferred genre exists, filter out the genres to merge
            if (genreNames.any { it.equals(preferredGenre, ignoreCase = true) }) {
                genresToFilter.addAll(genresToMerge)
            }
        }

        // Additional filtering for TV Shows - exclude Romance and Game Show
        val tvShowExcludedGenres = setOf("Romance", "Game Show", "Game-Show")
        val isTVShows = includeItemTypes?.contains("Series", ignoreCase = true) == true

        // Filter the genres
        return genres.filter { genre ->
            val genreName = genre.name ?: return@filter false

            // Exclude specific genres for TV Shows
            if (isTVShows && tvShowExcludedGenres.any { it.equals(genreName, ignoreCase = true) }) {
                return@filter false
            }

            // Always keep compound genres
            if (genreName.contains(" & ")) {
                true
            } else {
                // Keep individual genres only if they're not part of any compound genre
                !genresToFilter.any { filterGenre ->
                    genreName.equals(filterGenre, ignoreCase = true)
                }
            }
        }.sortedBy { it.name } // Sort alphabetically for consistent display
    }

    suspend fun getResumeItems(
        parentId: String? = null,
        includeItemTypes: String? = "Movie,Series,Episode",
        limit: Int? = null,
        startIndex: Int? = null,
        fields: String? = "ChildCount,RecursiveItemCount,EpisodeCount,SeriesName,SeriesId,ProductionYear,ProviderIds"
    ): Result<List<BaseItemDto>> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))

            val response = session.api.getResumeItems(
                userId = session.userId,
                parentId = parentId,
                includeItemTypes = includeItemTypes,
                limit = limit,
                startIndex = startIndex,
                recursive = true,
                sortBy = "DatePlayed",
                sortOrder = "Descending",
                fields = fields
            )

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                Result.success(queryResult.items ?: emptyList())
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_RESUME_ITEMS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getNextUpItems(
        seriesId: String? = null,
        parentId: String? = null,
        limit: Int? = null,
        startIndex: Int? = null,
        fields: String? = "Overview,SeriesName,SeriesId,SeasonName,SeasonId,ProviderIds,ProductionYear"
    ): Result<List<BaseItemDto>> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val legacyNextUp = if (session.serverType == ServerType.EMBY) true else null

            val response = session.api.getNextUp(
                userId = session.userId,
                seriesId = seriesId,
                parentId = parentId,
                limit = limit,
                startIndex = startIndex,
                legacyNextUp = legacyNextUp,
                fields = fields,
                enableUserData = true,
                enableImages = true
            )

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                Result.success(queryResult.items ?: emptyList())
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_NEXT_UP_ITEMS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSeasons(seriesId: String): Result<List<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getSeasons(
                seriesId = seriesId,
                userId = userId,
                fields = "ChildCount,RecursiveItemCount,EpisodeCount"
            )

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                Result.success(queryResult.items ?: emptyList())
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_SEASONS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getEpisodes(
        seriesId: String,
        seasonId: String? = null,
        limit: Int? = null,
        startIndex: Int? = null,
        fields: String = "Overview,MediaStreams,SeriesName,SeriesId,SeasonName,SeasonId,UserData"
    ): Result<List<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getEpisodes(
                seriesId = seriesId,
                userId = userId,
                seasonId = seasonId,
                fields = fields,
                limit = limit,
                startIndex = startIndex
            )

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                Result.success(queryResult.items ?: emptyList())
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_FETCH_EPISODES_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getEpisodeNavigationIds(currentItemId: String): EpisodeNavigationIds {
        val currentItem = getItemById(currentItemId).getOrNull()
            ?: return EpisodeNavigationIds()
        if (!currentItem.type.equals("Episode", ignoreCase = true)) return EpisodeNavigationIds()

        val seriesId = currentItem.seriesId ?: return EpisodeNavigationIds()
        val orderedEpisodes = getEpisodes(seriesId = seriesId)
            .getOrNull()
            ?.sortedWith(EpisodeOrder)
            .orEmpty()

        if (orderedEpisodes.isEmpty()) return EpisodeNavigationIds()
        val currentIndex = orderedEpisodes.indexOfFirst { it.id == currentItemId }
        if (currentIndex < 0) return EpisodeNavigationIds()

        val previousEpisodeId = orderedEpisodes
            .getOrNull(currentIndex - 1)
            ?.id
            ?.takeIf { it.isNotBlank() && it != currentItemId }
        val nextEpisodeId = orderedEpisodes
            .getOrNull(currentIndex + 1)
            ?.id
            ?.takeIf { it.isNotBlank() && it != currentItemId }

        return EpisodeNavigationIds(
            previousEpisodeId = previousEpisodeId,
            nextEpisodeId = nextEpisodeId
        )
    }

    suspend fun getNextEpisodeId(currentItemId: String): String? {
        return getEpisodeNavigationIds(currentItemId).nextEpisodeId
    }

    suspend fun getCurrentUser(): Result<UserDto> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            val response = api.getUserById(userId)

            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                val statusCode = response.code()
                Result.failure(
                    HttpStatusException(
                        statusCode = statusCode,
                        statusMessage = response.message(),
                        message = platform.text(MediaMessage.MEDIA_ERROR_FETCH_USER_INFO_FAILED, statusCode)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchRemoteSubtitles(
        itemId: String,
        language: String
    ): Result<List<RemoteSubtitleInfo>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val response = api.searchRemoteSubtitles(itemId = itemId, language = language)
            if (response.isSuccessful) {
                Result.success(response.body().orEmpty())
            } else {
                Result.failure(
                    HttpStatusException(
                        statusCode = response.code(),
                        statusMessage = response.message(),
                        message = "Subtitle search failed: ${response.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Ask the server to download the chosen remote subtitle alongside the media.
     * Note: the server always responds 204 even on provider failure, so callers that
     * need certainty should re-fetch the item's subtitle streams afterwards.
     */
    suspend fun downloadRemoteSubtitle(
        itemId: String,
        subtitleId: String
    ): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val response = api.downloadRemoteSubtitle(itemId = itemId, subtitleId = subtitleId)
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(
                    HttpStatusException(
                        statusCode = response.code(),
                        statusMessage = response.message(),
                        message = "Subtitle download failed: ${response.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserProfileImageUrl(primaryImageTag: String? = null): String? {
        val config = getSessionConfig()
        val serverUrl = config?.serverUrl
        val userId = config?.userId

        return if (serverUrl != null && userId != null) {
            buildServerUrl(
                baseUrl = serverUrl,
                encodedPath = "Users/$userId/Images/Primary",
                queryParams = listOf("tag" to primaryImageTag)
            )
        } else {
            null
        }
    }

    // Player-related methods

    /**
     * Get playback information for a media item
     */
    suspend fun getPlaybackInfo(
        itemId: String,
        maxStreamingBitrate: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        audioTranscodeMode: AudioTranscodeMode = AudioTranscodeMode.AUTO
    ): Result<com.jellycine.data.model.PlaybackInfoResponse> {
        return try {
            val session = getApiSession() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val api = session.api
            val userId = session.userId
            val serverUrl = session.baseUrl
            val serverType = session.serverType
            val forceTranscode = (maxStreamingBitrate ?: 0) > 0
            val normalizedSubtitleStreamIndex = normalizeSubtitleStreamIndex(subtitleStreamIndex)
            val preferGetPlaybackInfo = (
                serverType == ServerType.EMBY || serverType == ServerType.JELLYFIN
            ) &&
                !forceTranscode && audioTranscodeMode == AudioTranscodeMode.AUTO
            val enableDirectPlay = if (forceTranscode) false else true
            val enableDirectStream = if (forceTranscode) false else true
            val enableTranscoding = true
            val deviceProfile = PlaybackDeviceProfileFactory.create(
                maxStreamingBitrate = maxStreamingBitrate?.toLong(),
                audioTranscodeMode = audioTranscodeMode
            )
            if (preferGetPlaybackInfo) {
                val getResponse = api.getPlaybackInfoGet(
                    itemId = itemId,
                    userId = userId,
                    maxStreamingBitrate = maxStreamingBitrate,
                    audioStreamIndex = audioStreamIndex,
                    subtitleStreamIndex = normalizedSubtitleStreamIndex,
                    enableDirectPlay = enableDirectPlay,
                    enableDirectStream = enableDirectStream,
                    enableTranscoding = enableTranscoding
                )

                if (getResponse.isSuccessful && getResponse.body() != null) {
                    val responseBody = PlaybackUrlBuilder.playbackInfoUrls(
                        serverUrl = serverUrl,
                        playbackInfo = getResponse.body()!!
                    )
                    return Result.success(responseBody)
                }
            }

            val playbackInfoRequest = PlaybackInfoRequest(
                userId = userId,
                mediaSourceId = null,
                maxStreamingBitrate = maxStreamingBitrate?.toLong(),
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = normalizedSubtitleStreamIndex,
                enableDirectPlay = enableDirectPlay,
                enableDirectStream = enableDirectStream,
                enableTranscoding = enableTranscoding,
                deviceProfile = deviceProfile
            )

            val postResponse = api.getPlaybackInfoPost(
                itemId = itemId,
                request = playbackInfoRequest
            )

            if (postResponse.isSuccessful && postResponse.body() != null) {
                val responseBody = PlaybackUrlBuilder.playbackInfoUrls(
                    serverUrl = serverUrl,
                    playbackInfo = postResponse.body()!!
                )
                return Result.success(responseBody)
            }

            val getResponse = api.getPlaybackInfoGet(
                itemId = itemId,
                userId = userId,
                maxStreamingBitrate = maxStreamingBitrate,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = normalizedSubtitleStreamIndex,
                enableDirectPlay = enableDirectPlay,
                enableDirectStream = enableDirectStream,
                enableTranscoding = enableTranscoding
            )

            if (getResponse.isSuccessful && getResponse.body() != null) {
                val responseBody = PlaybackUrlBuilder.playbackInfoUrls(
                    serverUrl = serverUrl,
                    playbackInfo = getResponse.body()!!
                )
                Result.success(responseBody)
            } else {
                Result.failure(
                    Exception(
                        "Failed to fetch playback info: POST ${postResponse.code()} / GET ${getResponse.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Build authenticated direct-download request data for DownloadManager.
     */
    suspend fun getItemDownloadRequest(itemId: String): Result<ItemDownloadRequest> {
        return try {
            val config = getSessionConfig() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val serverUrl = config.serverUrl
            val accessToken = config.accessToken
            if (accessToken.isNullOrBlank()) {
                return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_ACCESS_TOKEN_NOT_AVAILABLE)))
            }

            val item = getItemById(itemId).getOrNull()
            val itemDisplayName = item?.name?.takeIf { it.isNotBlank() }
            val itemSource = item?.mediaSources?.firstOrNull { it.id?.removePrefix("mediasource_") == itemId }
                ?: item?.mediaSources?.firstOrNull()
            val itemExtension = downloadExtension(
                path = itemSource?.path ?: item?.path,
                container = itemSource?.container ?: item?.container
            )

            val needsPlaybackInfo = itemDisplayName.isNullOrBlank() || itemExtension.isNullOrBlank()
            val mediaSource = if (needsPlaybackInfo) {
                getPlaybackInfo(itemId).getOrNull()?.mediaSources?.firstOrNull()
            } else {
                null
            }

            val displayName = itemDisplayName
                ?: mediaSource?.name?.takeIf { it.isNotBlank() }
                ?: "jellycine_$itemId"

            val extension = itemExtension
                ?: downloadExtension(path = mediaSource?.path, container = mediaSource?.container)

            val downloadUrl = buildServerUrl(
                baseUrl = serverUrl,
                encodedPath = "Items/$itemId/Download",
                queryParams = listOf("name" to displayName)
            )

            Result.success(
                ItemDownloadRequest(
                    itemId = itemId,
                    displayName = displayName,
                    downloadUrl = downloadUrl,
                    authToken = accessToken,
                    fileExtension = extension
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTranscodedDownloadRequest(
        itemId: String,
        maxBitrate: Int,
        maxHeight: Int,
        audioStreamIndex: Int? = null,
        startTimeTicks: Long? = null
    ): Result<ItemDownloadRequest> {
        return try {
            val config = getSessionConfig()
                ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val serverUrl = config.serverUrl
            val accessToken = config.accessToken
            if (accessToken.isNullOrBlank()) {
                return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_ACCESS_TOKEN_NOT_AVAILABLE)))
            }

            val item = getItemById(itemId).getOrNull()
            val displayName = item?.name?.takeIf { it.isNotBlank() } ?: "jellycine_$itemId"

            val playbackInfo = getPlaybackInfo(
                itemId = itemId,
                maxStreamingBitrate = maxBitrate
            ).getOrElse {
                return Result.failure(it)
            }

            val mediaSource = playbackInfo.mediaSources?.let { sources ->
                sources.firstOrNull { it.id?.removePrefix("mediasource_") == itemId } ?: sources.firstOrNull()
            } ?: return Result.failure(Exception("No media source available"))

            val mediaSourceId = mediaSource.id ?: itemId
            val container = "mp4"
            val audioBitrate = 192_000

            val queryParams = mutableListOf<Pair<String, String?>>(
                "mediaSourceId" to mediaSourceId,
                "VideoCodec" to "h264",
                "AudioCodec" to "aac",
                "VideoBitRate" to maxBitrate.toString(),
                "AudioBitRate" to audioBitrate.toString(),
                "MaxHeight" to maxHeight.toString(),
                "TranscodingMaxAudioChannels" to "2",
                "EnableAutoStreamCopy" to "true",
                "AllowVideoStreamCopy" to "true",
                "AllowAudioStreamCopy" to "true",
                "BreakOnNonKeyFrames" to "true",
                "PlaySessionId" to playbackInfo.playSessionId
            )
            if (audioStreamIndex != null) {
                queryParams.add("AudioStreamIndex" to audioStreamIndex.toString())
            }
            if (startTimeTicks != null && startTimeTicks > 0L) {
                queryParams.add("StartTimeTicks" to startTimeTicks.toString())
            }

            val downloadUrl = buildServerUrl(
                baseUrl = serverUrl,
                encodedPath = "Videos/$itemId/stream.$container",
                queryParams = queryParams
            )

            val runtimeTicks = item?.runTimeTicks ?: mediaSource.runTimeTicks ?: 0L
            val runtimeSeconds = runtimeTicks / 10_000_000.0
            val sourceBitrate = mediaSource.bitrate ?: 0
            val effectiveVideoBitrate = if (sourceBitrate > 0) {
                minOf(maxBitrate, sourceBitrate)
            } else {
                maxBitrate
            }
            val estimatedBytes = ((effectiveVideoBitrate.toLong() + audioBitrate) * runtimeSeconds / 8.0).toLong()
                .coerceAtLeast(0L)

            Result.success(
                ItemDownloadRequest(
                    itemId = itemId,
                    displayName = displayName,
                    downloadUrl = downloadUrl,
                    authToken = accessToken,
                    fileExtension = container,
                    estimatedBytes = estimatedBytes,
                    supportsByteRangeResume = false
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getSubtitleDownloadRequests(
        itemId: String,
        item: BaseItemDto? = null
    ): Result<List<SubtitleDownloadRequest>> {
        return try {
            val config = getSessionConfig() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
            val serverUrl = config.serverUrl
            val accessToken = config.accessToken
            val isEmby = config.serverType == ServerType.EMBY

            val resolvedItem = item ?: getItemById(itemId).getOrNull()
            var streams = resolvedItem?.mediaStreams.orEmpty()
            if (streams.none { it.type.equals("Subtitle", ignoreCase = true) }) {
                val playbackInfo = getPlaybackInfo(itemId).getOrNull()
                val playbackStreams = playbackInfo?.mediaSources?.firstOrNull()?.mediaStreams
                if (!playbackStreams.isNullOrEmpty()) {
                    streams = playbackStreams
                }
            }

            val externalStreams = streams.filter { stream ->
                stream.type.equals("Subtitle", ignoreCase = true) &&
                    stream.index != null &&
                    (stream.isExternal == true || stream.deliveryMethod.equals("External", ignoreCase = true) || !stream.deliveryUrl.isNullOrBlank())
            }

            if (externalStreams.isEmpty()) {
                return Result.success(emptyList())
            }

            val mediaSourceId = resolvedItem?.mediaSources?.firstOrNull()?.id ?: itemId
            val authContext = createPlaybackAuthContext(config)
            val requests = externalStreams.mapNotNull { stream ->
                val streamIndex = stream.index ?: return@mapNotNull null
                val rawCodec = stream.codec?.lowercase() ?: "srt"
                val codec = when (rawCodec) {
                    "subrip", "srt" -> if (isEmby) "vtt" else "subrip"
                    "webvtt", "vtt" -> "vtt"
                    "pgs", "pgssub", "sup", "hdmv_pgs_subtitle" -> "sup"
                    "ass", "ssa" -> "ass"
                    "vobsub", "dvdsub", "dvd_subtitle" -> "vobsub"
                    else -> rawCodec
                }

                var deliveryUrl = stream.deliveryUrl?.takeIf { it.isNotBlank() }
                if (deliveryUrl == null) {
                    deliveryUrl = if (isEmby) {
                        val sourceId = if (mediaSourceId.startsWith("mediasource")) mediaSourceId else "mediasource_$mediaSourceId"
                        "emby/Videos/$itemId/$sourceId/Subtitles/$streamIndex/0/Stream.$codec"
                    } else {
                        val guidItemId = itemId.toGuid()
                        val sourceId = mediaSourceId.replace("-", "")
                        "Videos/$guidItemId/$sourceId/Subtitles/$streamIndex/0/Stream.$codec"
                    }
                }

                val fullUrl = if (deliveryUrl.startsWith("http", ignoreCase = true)) {
                    deliveryUrl
                } else {
                    buildServerUrl(
                        baseUrl = serverUrl,
                        encodedPath = deliveryUrl
                    )
                }

                val authorizedUrl = if (!accessToken.isNullOrBlank() && !fullUrl.contains("api_key=", ignoreCase = true)) {
                    fullUrl.withQueryParameter("api_key", accessToken)
                } else {
                    fullUrl
                }

                val headers = mutableMapOf<String, String>()
                if (!accessToken.isNullOrBlank()) {
                    headers["X-Emby-Token"] = accessToken
                    val authHeader = AuthHeaderDto.fromServerType(
                        serverType = authContext.serverType,
                        deviceId = authContext.deviceId,
                        version = authContext.clientVersion,
                        accessToken = accessToken
                    ).asHeaderValue()
                    headers["Authorization"] = authHeader
                    headers["X-Emby-Authorization"] = authHeader
                }

                SubtitleDownloadRequest(
                    streamIndex = streamIndex,
                    codec = rawCodec,
                    language = stream.language,
                    displayTitle = stream.displayTitle ?: stream.title,
                    isDefault = stream.isDefault == true,
                    isForced = stream.isForced == true,
                    downloadUrl = authorizedUrl,
                    authToken = accessToken,
                    requestHeaders = headers
                )
            }

            Result.success(requests)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getPlaybackRequest(
        itemId: String,
        maxStreamingBitrate: Int? = null,
        maxStreamingHeight: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        audioTranscodeMode: AudioTranscodeMode = AudioTranscodeMode.AUTO,
        playbackInfo: com.jellycine.data.model.PlaybackInfoResponse? = null,
        includeAccessToken: Boolean = false
    ): Result<PlaybackRequest> {
        val config = getSessionConfig() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
        val authContext = createPlaybackAuthContext(config)
        val activePlaybackInfo = playbackInfo ?: run {
            val playbackInfoResult = getPlaybackInfo(
                itemId = itemId,
                maxStreamingBitrate = maxStreamingBitrate,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                audioTranscodeMode = audioTranscodeMode
            )
            if (playbackInfoResult.isFailure) {
                return Result.failure(
                    playbackInfoResult.exceptionOrNull() ?: Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_FAILED))
                )
            }
            playbackInfoResult.getOrNull()
        } ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_NOT_AVAILABLE)))

        return PlaybackUrlBuilder.createLocalPlaybackRequest(
            platform = platform,
            authContext = authContext,
            itemId = itemId,
            playbackInfo = activePlaybackInfo,
            options = PlaybackStreamOptions(
                maxStreamingBitrate = maxStreamingBitrate,
                maxStreamingHeight = maxStreamingHeight,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                audioTranscodeMode = audioTranscodeMode,
                includeAccessToken = includeAccessToken
            )
        )
    }

    suspend fun getCastStreamingUrl(
        itemId: String,
        maxStreamingBitrate: Int? = null,
        maxStreamingHeight: Int? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        audioTranscodeMode: AudioTranscodeMode = AudioTranscodeMode.AUTO,
        playbackInfo: com.jellycine.data.model.PlaybackInfoResponse? = null
    ): Result<String> {
        val config = getSessionConfig() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_SESSION_NOT_AVAILABLE)))
        val authContext = createPlaybackAuthContext(config)
        val activePlaybackInfo = playbackInfo ?: run {
            val playbackInfoResult = getPlaybackInfo(
                itemId = itemId,
                maxStreamingBitrate = maxStreamingBitrate,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                audioTranscodeMode = audioTranscodeMode
            )
            if (playbackInfoResult.isFailure) {
                return Result.failure(
                    playbackInfoResult.exceptionOrNull() ?: Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_FAILED))
                )
            }
            playbackInfoResult.getOrNull()
        } ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_NOT_AVAILABLE)))

        return PlaybackUrlBuilder.createCastStreamingUrl(
            platform = platform,
            authContext = authContext,
            itemId = itemId,
            playbackInfo = activePlaybackInfo,
            options = PlaybackStreamOptions(
                maxStreamingBitrate = maxStreamingBitrate,
                maxStreamingHeight = maxStreamingHeight,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                audioTranscodeMode = audioTranscodeMode
            )
        )
    }

    /**
     * Get available audio tracks for a media item
     */
    suspend fun getAudioTracks(itemId: String): Result<List<com.jellycine.data.model.MediaStream>> {
        return try {
            val playbackInfoResult = getPlaybackInfo(itemId)
            if (playbackInfoResult.isFailure) {
                return Result.failure(playbackInfoResult.exceptionOrNull() ?: Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_FAILED)))
            }

            val playbackInfo = playbackInfoResult.getOrNull()
            val mediaSource = playbackInfo?.mediaSources?.firstOrNull()
            val audioStreams = mediaSource?.mediaStreams?.filter { it.type == "Audio" } ?: emptyList()

            Result.success(audioStreams)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Get available video tracks for a media item
     */
    suspend fun getVideoTracks(itemId: String): Result<List<com.jellycine.data.model.MediaStream>> {
        return try {
            val playbackInfoResult = getPlaybackInfo(itemId)
            if (playbackInfoResult.isFailure) {
                return Result.failure(playbackInfoResult.exceptionOrNull() ?: Exception(platform.text(MediaMessage.DATA_ERROR_PLAYBACK_INFO_FAILED)))
            }

            val playbackInfo = playbackInfoResult.getOrNull()
            val mediaSource = playbackInfo?.mediaSources?.firstOrNull()
            val videoStreams = mediaSource?.mediaStreams?.filter { it.type == "Video" } ?: emptyList()

            Result.success(videoStreams)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Get available subtitle tracks for a media item.
     *
     * Reads from the user-scoped item endpoint (Users/{userId}/Items/{itemId}) rather than
     * PlaybackInfo: the OkHttp cache interceptor stamps non-user-scoped GETs (including
     * PlaybackInfo) with max-age=60, which would serve stale streams right after a subtitle
     * is added or deleted. The item endpoint is exempt from that cache, so changes show at once.
     */
    suspend fun getSubtitleTracks(itemId: String): Result<List<com.jellycine.data.model.MediaStream>> {
        return try {
            val item = getItemById(itemId).getOrNull()
            if (item != null) {
                val streams = item.mediaStreams?.takeIf { it.isNotEmpty() }
                    ?: item.mediaSources?.firstOrNull()?.mediaStreams.orEmpty()
                return Result.success(streams.filter { it.type == "Subtitle" })
            }

            // Fallback for items whose detail endpoint omits media streams.
            val playbackInfo = getPlaybackInfo(itemId).getOrNull()
            val subtitleStreams = playbackInfo?.mediaSources?.firstOrNull()
                ?.mediaStreams?.filter { it.type == "Subtitle" }.orEmpty()
            Result.success(subtitleStreams)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTmdbTitleDetail(tmdbId: String, mediaType: String): Result<BaseItemDto> {
        if (!platform.isInternetAvailable()) return Result.failure(Exception("No internet"))
        val normalizedType = if (mediaType.equals("tv", ignoreCase = true)) "tv" else "movie"
        val detail = tmdbApi.titleDetail(normalizedType, tmdbId)
            ?: return Result.failure(Exception("Title details unavailable"))
        val title = detail.title?.takeIf { it.isNotBlank() }
            ?: detail.name?.takeIf { it.isNotBlank() }
            ?: return Result.failure(Exception("Title details unavailable"))
        val releaseDate = detail.releaseDate?.takeIf { it.isNotBlank() }
            ?: detail.firstAirDate?.takeIf { it.isNotBlank() }
        val runtimeMinutes = (detail.runtime ?: detail.episodeRunTime.firstOrNull())?.takeIf { it > 0 }

        return Result.success(
            BaseItemDto(
                id = SeerrItemIds.detailId(tmdbId, normalizedType),
                name = title,
                overview = detail.overview?.takeIf { it.isNotBlank() },
                type = if (normalizedType == "tv") "Series" else "Movie",
                productionYear = releaseDate?.take(4)?.toIntOrNull(),
                premiereDate = releaseDate,
                communityRating = detail.voteAverage?.toFloat(),
                runTimeTicks = runtimeMinutes?.toLong()?.times(600_000_000L),
                genres = detail.genres.mapNotNull { genre -> genre.name?.takeIf { it.isNotBlank() } },
                taglines = listOfNotNull(detail.tagline?.takeIf { it.isNotBlank() }),
                providerIds = mapOf("tmdb" to tmdbId),
                imageUrl = tmdbImageUrl(detail.posterPath, "w780"),
                backdropImageUrl = tmdbImageUrl(detail.backdropPath, "w1280")
            )
        )
    }

    private fun tmdbImageUrl(path: String?, size: String): String? {
        val cleaned = path?.takeIf { it.isNotBlank() } ?: return null
        return "https://image.tmdb.org/t/p/$size/${cleaned.removePrefix("/")}"
    }

    suspend fun findLocalItemIdsByTmdb(tmdbIds: List<String>): Map<String, String> {
        val ids = tmdbIds.filter { it.isNotBlank() }.distinct()
        if (ids.isEmpty()) return emptyMap()
        return try {
            val api = getApi() ?: return emptyMap()
            val userId = getUserId() ?: return emptyMap()
            val result = mutableMapOf<String, String>()
            ids.chunked(20).forEach { batch ->
                val response = api.getUserItems(
                    userId = userId,
                    includeItemTypes = "Movie,Series",
                    recursive = true,
                    limit = batch.size * 2,
                    anyProviderIdEquals = batch.joinToString(",") { "Tmdb.$it" },
                    fields = "ProviderIds"
                )
                response.body()?.items.orEmpty().forEach { item ->
                    val tmdb = item.providerIds?.entries
                        ?.firstOrNull { (key, value) -> key.equals("tmdb", ignoreCase = true) && value.isNotBlank() }
                        ?.value
                    val localId = item.id?.takeIf { it.isNotBlank() }
                    if (tmdb != null && localId != null && !result.containsKey(tmdb)) {
                        result[tmdb] = localId
                    }
                }
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * Search for items using Jellyfin's search API
     */
    suspend fun searchItems(
        searchTerm: String,
        includeItemTypes: String? = "Movie,Series",
        limit: Int? = 50
    ): Result<List<BaseItemDto>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val userId = getUserId() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_USER_ID_NOT_AVAILABLE)))

            // Try searchTerm parameter first
            var response = api.searchItems(
                userId = userId,
                searchTerm = searchTerm,
                includeItemTypes = includeItemTypes,
                recursive = true,
                limit = limit,
                fields = "ChildCount,RecursiveItemCount,EpisodeCount,SeriesName,SeriesId,Genres,CommunityRating,ProductionYear,Overview,ProviderIds"
            )

            // If searchTerm doesn't work, try nameStartsWith
            if (!response.isSuccessful || response.body()?.items?.isEmpty() == true) {
                response = api.searchItemsByName(
                    userId = userId,
                    nameStartsWith = searchTerm,
                    includeItemTypes = includeItemTypes,
                    recursive = true,
                    limit = limit,
                    fields = "ChildCount,RecursiveItemCount,EpisodeCount,SeriesName,SeriesId,Genres,CommunityRating,ProductionYear,Overview,ProviderIds"
                )
            }

            if (response.isSuccessful && response.body() != null) {
                val queryResult = response.body()!!
                val items = (queryResult.items ?: emptyList()).distinctBy { it.mergeVersionKey() }
                Result.success(items)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_SEARCH_ITEMS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun searchItems(
        searchTerm: String,
        selectedTypes: Set<SearchMediaType>,
        limit: Int? = 60
    ): Result<List<BaseItemDto>> = coroutineScope {
        val searchQueries = selectedTypes.toSearchQueries()
        if (searchQueries.isEmpty()) {
            return@coroutineScope Result.success(emptyList())
        }

        val results = searchQueries.map { (includeItemTypes, timeoutMs) ->
            async {
                runCatching {
                    withTimeoutOrNull(timeoutMs) {
                        searchItems(
                            searchTerm = searchTerm,
                            includeItemTypes = includeItemTypes,
                            limit = limit
                        ).getOrNull()
                    }
                }.getOrNull()
            }
        }.awaitAll()

        val items = results
            .filterNotNull()
            .flatten()
            .distinctBy { item -> item.mergeVersionKey() }

        if (items.isEmpty() && results.all { it == null }) {
            Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_SEARCH_ITEMS_FAILED, 0, "Search timed out")))
        } else {
            Result.success(items)
        }
    }

    // Session reporting methods for playback progress tracking

    /**
     * Report playback start to Jellyfin server
     */
    suspend fun reportPlaybackStart(
        itemId: String,
        playSessionId: String? = null,
        mediaSourceId: String? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        positionTicks: Long? = null,
        playMethod: String? = null
    ): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))

            val request = com.jellycine.data.model.PlaybackStartRequest(
                itemId = itemId,
                playSessionId = playSessionId,
                mediaSourceId = mediaSourceId,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                positionTicks = positionTicks,
                playMethod = playMethod
            )

            val response = api.reportPlaybackStart(request)

            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_REPORT_PLAYBACK_START_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Report playback progress to Jellyfin server
     */
    suspend fun reportPlaybackProgress(
        itemId: String,
        positionTicks: Long,
        playSessionId: String? = null,
        mediaSourceId: String? = null,
        audioStreamIndex: Int? = null,
        subtitleStreamIndex: Int? = null,
        isPaused: Boolean = false,
        isMuted: Boolean = false,
        volumeLevel: Int? = null,
        playMethod: String? = null
    ): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))

            val request = com.jellycine.data.model.PlaybackProgressRequest(
                itemId = itemId,
                positionTicks = positionTicks,
                playSessionId = playSessionId,
                mediaSourceId = mediaSourceId,
                audioStreamIndex = audioStreamIndex,
                subtitleStreamIndex = subtitleStreamIndex,
                isPaused = isPaused,
                isMuted = isMuted,
                volumeLevel = volumeLevel,
                playMethod = playMethod
            )

            val response = api.reportPlaybackProgress(request)

            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_REPORT_PLAYBACK_PROGRESS_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Report playback stopped to Jellyfin server
     */
    suspend fun reportPlaybackStopped(
        itemId: String,
        positionTicks: Long? = null,
        playSessionId: String? = null,
        mediaSourceId: String? = null,
        failed: Boolean = false
    ): Result<Unit> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))

            val request = com.jellycine.data.model.PlaybackStoppedRequest(
                itemId = itemId,
                positionTicks = positionTicks,
                playSessionId = playSessionId,
                mediaSourceId = mediaSourceId,
                failed = failed
            )

            val response = api.reportPlaybackStopped(request)

            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception(platform.text(MediaMessage.MEDIA_ERROR_REPORT_PLAYBACK_STOPPED_FAILED, response.code(), response.message())))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun BaseItemDto.localVersionLookup(): String? {
        val ids = providerIds.orEmpty()
        return PROVIDER_KEYS.firstNotNullOfOrNull { key ->
            ids.entries
                .firstOrNull { (providerKey, value) ->
                    providerKey.equals(key, ignoreCase = true) && value.isNotBlank()
                }
                ?.value
                ?.let { value -> "$key.$value" }
        }
    }

    suspend fun getSystemInfo(): Result<SystemInfoFull> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val response = api.getSystemInfo()
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(
                    HttpStatusException(
                        statusCode = response.code(),
                        statusMessage = response.message(),
                        message = "Failed to fetch system info: ${response.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getActiveSessions(): Result<List<AdminSessionInfo>> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val response = api.getActiveSessions()
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(
                    HttpStatusException(
                        statusCode = response.code(),
                        statusMessage = response.message(),
                        message = "Failed to fetch sessions: ${response.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getActivityLog(startIndex: Int? = null, limit: Int? = null): Result<ActivityLogResult> {
        return try {
            val api = getApi() ?: return Result.failure(Exception(platform.text(MediaMessage.DATA_ERROR_API_NOT_AVAILABLE)))
            val response = api.getActivityLog(startIndex = startIndex, limit = limit)
            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                Result.failure(
                    HttpStatusException(
                        statusCode = response.code(),
                        statusMessage = response.message(),
                        message = "Failed to fetch activity log: ${response.code()}"
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

private fun downloadExtension(path: String?, container: String?): String? {
    val pathExtension = path
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?.takeIf { it != "strm" && it.matches(Regex("[a-z0-9]{1,8}")) }
    if (pathExtension != null) return pathExtension

    val containers = container.orEmpty()
        .lowercase()
        .split(',')
        .map { it.trim().trimStart('.') }
        .filter { it.isNotEmpty() }
    return listOf("mkv", "mp4").firstOrNull { it in containers } ?: containers.firstOrNull()
}

private fun BaseItemDto.localMediaVersions(): List<BaseItemDto> =
    mediaSources
        .orEmpty()
        .mapNotNull { source ->
            val sourceItemId = source.id
                ?.removePrefix("mediasource_")
                ?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (source.mediaStreams.orEmpty().none { it.type.equals("Video", ignoreCase = true) }) {
                return@mapNotNull null
            }

            copy(
                id = sourceItemId,
                mediaSources = listOf(source),
                mediaStreams = source.mediaStreams
            )
        }
        .sortedByDescending { it.id == id }

// Extension functions for BaseItemDto
/**
 * Extension function to get image URL for BaseItemDto
 * Returns the item ID which will be used by the image loader to construct the full URL
 */
fun BaseItemDto.getImageUrl(imageType: String = "Primary"): String {
    // Return the item ID - the LazyImageLoader will handle constructing the full URL
    return this.id ?: ""
}

/**
 * Get formatted runtime string from ticks
 */
fun BaseItemDto.getFormattedRuntime(): String {
    return runTimeTicks?.let { ticks ->
        val minutes = (ticks / 600000000).toInt()
        val hours = minutes / 60
        val remainingMinutes = minutes % 60
        if (hours > 0) "${hours}h ${remainingMinutes}m" else "${minutes}m"
    } ?: ""
}

/**
 * Get formatted year and genre string
 */
fun BaseItemDto.getYearAndGenre(): String {
    val year = productionYear?.toString() ?: "Unknown"
    val genre = genres?.firstOrNull() ?: "Unknown"
    return "$year | $genre"
}

/**
 * Get formatted rating string
 */
fun BaseItemDto.getFormattedRating(): String? {
    return communityRating?.let { rating ->
        formatOneDecimal(rating.toDouble())
    }
}

/**
 * Get resume position in ticks from user data
 */
fun BaseItemDto.getResumePositionTicks(): Long? {
    return userData?.playbackPositionTicks
}

/**
 * Check if item is resumable (has a saved position and is not finished)
 */
fun BaseItemDto.isResumable(): Boolean {
    val positionTicks = userData?.playbackPositionTicks ?: return false
    val totalTicks = runTimeTicks ?: return false

    // Consider item resumable if position is > 0 and < 95% of total runtime
    return positionTicks > 0 && positionTicks < (totalTicks * 0.95)
}

/**
 * Get resume position as percentage (0.0 to 1.0)
 */
fun BaseItemDto.getResumePercentage(): Double {
    val positionTicks = userData?.playbackPositionTicks ?: return 0.0
    val totalTicks = runTimeTicks ?: return 0.0

    return if (totalTicks > 0) {
        (positionTicks.toDouble() / totalTicks.toDouble()).coerceIn(0.0, 1.0)
    } else {
        0.0
    }
}

/**
 * Get formatted resume position as time string (e.g., "15:30")
 */
fun BaseItemDto.getFormattedResumePosition(): String? {
    val positionTicks = userData?.playbackPositionTicks ?: return null
    val seconds = (positionTicks / 10_000_000).toInt()
    val minutes = seconds / 60
    val hours = minutes / 60

    return if (hours > 0) {
        "$hours:${(minutes % 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"
    } else {
        "$minutes:${(seconds % 60).toString().padStart(2, '0')}"
    }
}

private fun formatOneDecimal(value: Double): String {
    val tenths = kotlin.math.round(value * 10).toLong()
    return "${tenths / 10}.${kotlin.math.abs(tenths % 10)}"
}
