package com.aniflow.data.repository

import com.aniflow.core.database.dao.ProviderCacheDao
import com.aniflow.core.database.dao.ReleaseDao
import com.aniflow.core.database.entity.ProviderCacheEntity
import com.aniflow.core.database.mapper.EntityMappers.toDomain
import com.aniflow.core.database.mapper.EntityMappers.toEntity
import com.aniflow.data.mapper.ProviderReleaseMapper
import com.aniflow.domain.model.SearchRequest
import com.aniflow.domain.model.SearchResult
import com.aniflow.domain.repository.SearchRepository
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.provider.core.coordinator.ProviderSearchCoordinator
import com.aniflow.provider.core.model.ProviderCategory
import com.aniflow.provider.core.model.ProviderSearchFilters
import com.aniflow.provider.core.model.ProviderSearchRequest
import com.aniflow.provider.core.model.ProviderSort
import com.aniflow.provider.core.model.ProviderSortField
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

/**
 * Implementation of SearchRepository (Sections 51, 52).
 * Orchestrates:
 * 1. Cache inspection in Room database
 * 2. Remote search via ProviderSearchCoordinator (Nyaa / multi-provider)
 * 3. Normalization into Domain Release models
 * 4. Room persistence for offline caching & fast local retrieval
 * 5. Returns clean SearchResult to UseCase
 */
class SearchRepositoryImpl(
    private val coordinator: ProviderSearchCoordinator,
    private val releaseDao: ReleaseDao,
    private val cacheDao: ProviderCacheDao
) : SearchRepository {

    private val cacheTtlMillis = 10 * 60 * 1000L // 10 minutes

    override suspend fun search(request: SearchRequest): SearchResult {
        val queryText = when (val root = request.query.root) {
            is com.aniflow.domain.controlplane.models.ComparisonExpression -> root.value
            is com.aniflow.domain.controlplane.models.AndExpression -> root.children.filterIsInstance<com.aniflow.domain.controlplane.models.ComparisonExpression>().joinToString(" ") { it.value }
            else -> request.query.toQueryString()
        }
        val cacheKey = buildCacheKey(queryText, request.page, request.filters.trustedOnly)

        try {
            // 1. Convert domain request to provider search request
            val filter = when {
                request.filters.trustedOnly -> ProviderSearchFilters.TrustedOnly
                request.filters.excludeRemakes -> ProviderSearchFilters.NoRemakes
                else -> ProviderSearchFilters.NoFilter
            }
            val sortField = when (request.sort.option) {
                SortOption.PublishedDate -> ProviderSortField.Date
                SortOption.Seeders -> ProviderSortField.Seeders
                SortOption.Leechers -> ProviderSortField.Leechers
                SortOption.Downloads -> ProviderSortField.Downloads
                SortOption.Size -> ProviderSortField.Size
                SortOption.Title -> ProviderSortField.Date
            }

            val providerRequest = ProviderSearchRequest(
                query = queryText,
                page = request.page,
                pageSize = 75,
                category = when (val c = request.filters.category?.trim()) {
                    null, "", "0_0", "all" -> ProviderCategory.All
                    "1_0", "anime_all" -> ProviderCategory.Anime.AllAnime
                    "1_1", "anime_amv" -> ProviderCategory.Anime.MusicVideo
                    "1_2", "anime_en" -> ProviderCategory.Anime.EnglishTranslated
                    "1_3", "anime_non_en" -> ProviderCategory.Anime.NonEnglishTranslated
                    "1_4", "anime_raw" -> ProviderCategory.Anime.Raw
                    "2_0", "audio" -> ProviderCategory.NonAnime.Audio
                    "3_0", "literature_manga" -> ProviderCategory.NonAnime.Manga
                    "4_0", "live_action" -> ProviderCategory.NonAnime.LiveAction
                    "5_0", "pictures" -> ProviderCategory.NonAnime.Pictures
                    "6_0", "software" -> ProviderCategory.NonAnime.Software
                    else -> ProviderCategory.Custom(c, c)
                },
                filters = filter,
                sort = ProviderSort(sortField, request.sort.direction)
            )

            // 2. Execute search through provider coordinator (Nyaa HTTP + Parser)
            val uploaderFilter = request.filters.uploader?.trim()?.takeIf { it.isNotBlank() }
            val providerPage = if (uploaderFilter != null) {
                coordinator.searchByUploader(uploaderFilter, providerRequest)
            } else {
                coordinator.search(providerRequest)
            }

            // 3. Map to domain releases
            val domainReleases = providerPage.items.mapNotNull {
                runCatching { ProviderReleaseMapper.toDomainRelease(it) }.getOrNull()
            }

            // 4. Persist to Room database (Section 59) — non-fatal on FK conflicts
            if (domainReleases.isNotEmpty()) {
                runCatching { releaseDao.insertAll(domainReleases.map { it.toEntity() }) }
            }

            // 5. Update cache metadata
            val now = System.currentTimeMillis()
            cacheDao.insert(
                ProviderCacheEntity(
                    cacheKey = cacheKey,
                    providerId = "nyaa",
                    requestHash = cacheKey,
                    responseType = "search",
                    payload = "count=${domainReleases.size}",
                    fetchedAt = now,
                    expiresAt = now + cacheTtlMillis
                )
            )

            return SearchResult(
                items = domainReleases,
                page = providerPage.page,
                hasNextPage = providerPage.hasNextPage,
                totalItems = null,
                isFromCache = false
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Fallback to Room local cache if remote fails (Sections 60, 61)
            val localOffset = (request.page - 1) * 50
            val safeFts = sanitizeFtsQuery(queryText)
            val cachedReleases = if (safeFts.isBlank()) {
                runCatching {
                    releaseDao.queryProjectionsPaged(limit = 50, offset = localOffset)
                        .mapNotNull { releaseDao.getById(it.id)?.toDomain() }
                }.getOrDefault(emptyList())
            } else {
                runCatching {
                    releaseDao.searchFts(safeFts, limit = 50, offset = localOffset)
                        .map { it.toDomain() }
                }.getOrDefault(emptyList())
            }

            if (cachedReleases.isNotEmpty()) {
                return SearchResult(
                    items = cachedReleases,
                    page = request.page,
                    hasNextPage = cachedReleases.size >= 50,
                    totalItems = null,
                    isFromCache = true,
                    error = "Displaying offline cached results (${e.message ?: "Network unavailable"})"
                )
            }

            return SearchResult(
                items = emptyList(),
                page = request.page,
                hasNextPage = false,
                isFromCache = false,
                error = e.message ?: "Failed to fetch releases"
            )
        }
    }

    private fun sanitizeFtsQuery(raw: String): String {
        val tokens = Regex("""[\p{L}\p{N}]+""")
            .findAll(raw)
            .map { it.value.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { "\"$it*\"" }
    }

    private fun buildCacheKey(query: String, page: Int, trustedOnly: Boolean): String {
        val raw = "q=${query.trim()}|p=$page|t=$trustedOnly"
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(raw.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
