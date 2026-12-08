package com.jellycine.ui.screens.dashboard.media

import com.jellycine.data.model.*
import com.jellycine.data.repository.*

private const val CATALOG_FIELDS =
    "ChildCount,RecursiveItemCount,EpisodeCount,SeriesName,SeriesId,Genres,CommunityRating,CriticRating,ProductionYear,Overview,RunTimeTicks,UserData"
private const val EPISODE_FIELDS = "SeriesName,SeriesId,SeasonName,SeasonId,Overview,RunTimeTicks,UserData"

fun ContentType.genreItemTypes(): String? = when (this) {
    ContentType.MOVIES, ContentType.MOVIES_GENRE -> "Movie"
    ContentType.SERIES, ContentType.TVSHOWS_GENRE -> "Series"
    ContentType.ALL -> "Movie,Series"
    ContentType.EPISODES,
    ContentType.SEERR_STUDIO,
    ContentType.SEERR_NETWORK,
    ContentType.AWARD,
    ContentType.SMART_ROW -> null
}

fun ContentType.includesSeriesItems(): Boolean {
    return this == ContentType.SERIES ||
        this == ContentType.TVSHOWS_GENRE ||
        this == ContentType.ALL
}

fun List<BaseItemDto>.matchingAllGenres(genres: Set<String>): List<BaseItemDto> {
    if (genres.size <= 1) return this
    return filter { item -> item.genres.orEmpty().toSet().containsAll(genres) }
}

suspend fun MediaRepository.getSeerrCatalogItems(
    contentType: ContentType,
    catalogId: String,
    scopeId: String,
    seerr: SeerrRepository?,
    sortBy: String,
    sortOrder: String,
    startIndex: Int,
    limit: Int
): Result<QueryResult<BaseItemDto>> {
    val isStudio = contentType == ContentType.SEERR_STUDIO
    if (seerr?.getSavedConnectionInfo(scopeId)?.isVerified == true) {
        return if (isStudio) {
            seerr.getStudios(scopeId, catalogId, limit, startIndex)
        } else {
            seerr.getNetworks(scopeId, catalogId, limit, startIndex)
        }
    }
    val catalogItem = if (isStudio) SeerrCatalog.studioById(catalogId) else SeerrCatalog.networkById(catalogId)
    val matchNames = catalogItem?.localMatchNames.orEmpty()
    val studioIds = if (matchNames.isEmpty()) emptyList() else resolveStudioIds(matchNames)
    if (studioIds.isEmpty()) {
        return Result.success(QueryResult(items = emptyList(), totalRecordCount = 0, startIndex = 0))
    }
    return getUserItems(
        includeItemTypes = if (isStudio) "Movie" else "Series",
        studioIds = studioIds.joinToString(","),
        recursive = true,
        sortBy = sortBy,
        sortOrder = sortOrder,
        limit = limit,
        startIndex = startIndex,
        fields = "ChildCount,RecursiveItemCount,EpisodeCount,Genres,CommunityRating,CriticRating,ProductionYear,Overview,UserData,ProviderIds"
    )
}

suspend fun MediaRepository.getViewAllItems(
    contentType: ContentType,
    parentId: String?,
    genreId: String?,
    genres: Set<String>,
    sortBy: String,
    sortOrder: String,
    startIndex: Int,
    limit: Int,
    filters: String? = null,
    nameLessThan: String? = null
): Result<QueryResult<BaseItemDto>> {
    val historyItemType = when (contentType) {
        ContentType.MOVIES -> "Movie"
        ContentType.SERIES -> "Series"
        ContentType.EPISODES -> "Episode"
        else -> null
    }
    if (historyItemType != null && parentId == WATCHED_VIEW_ALL_PARENT_ID) {
        val watched = if (contentType == ContentType.SERIES) {
            loadWatchedItems("Episode").mapCatching { loadSeriesForWatchedEpisodes(it).getOrThrow() }
        } else {
            loadWatchedItems(historyItemType)
        }
        return watched.map { QueryResult(items = it, totalRecordCount = it.size, startIndex = 0) }
    }
    if (historyItemType != null && parentId == FAVORITES_VIEW_ALL_PARENT_ID) {
        return getFavoriteItems(includeItemTypes = historyItemType)
    }

    val includeItemTypes = when (contentType) {
        ContentType.MOVIES -> "Movie,BoxSet"
        ContentType.EPISODES -> "Episode"
        else -> contentType.genreItemTypes()
    }
    return getUserItems(
        parentId = parentId,
        genres = genres.sorted().joinToString("|").ifBlank { null },
        genreIds = genreId?.takeIf { contentType.isGenreCatalog() && it.isNotBlank() },
        includeItemTypes = includeItemTypes,
        sortBy = sortBy,
        sortOrder = sortOrder,
        limit = limit,
        startIndex = startIndex,
        filters = filters,
        recursive = true,
        fields = if (contentType == ContentType.EPISODES) EPISODE_FIELDS else CATALOG_FIELDS,
        nameLessThan = nameLessThan
    )
}