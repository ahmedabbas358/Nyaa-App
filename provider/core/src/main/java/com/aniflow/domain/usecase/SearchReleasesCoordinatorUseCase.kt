package com.aniflow.domain.usecase

import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.domain.event.AniFlowEventBus
import com.aniflow.domain.event.DomainEvent
import com.aniflow.domain.identity.AnimeIdentity
import com.aniflow.domain.identity.ProviderId
import com.aniflow.domain.identity.ReleaseGroupId
import com.aniflow.domain.identity.ReleaseId
import com.aniflow.domain.identity.ReleaseIdentity
import com.aniflow.domain.identity.UploaderId
import com.aniflow.domain.model.SearchRequest
import com.aniflow.domain.model.aggregate.release.ProviderRef
import com.aniflow.domain.model.aggregate.release.Release
import com.aniflow.domain.model.aggregate.release.ReleaseAvailability
import com.aniflow.domain.model.aggregate.release.ReleaseGroup
import com.aniflow.domain.model.aggregate.release.ReleaseSource
import com.aniflow.domain.model.aggregate.release.ReleaseType
import com.aniflow.domain.model.aggregate.release.Uploader
import com.aniflow.domain.repository.ReleaseRepository
import com.aniflow.domain.service.ReleaseGroupingService
import com.aniflow.domain.service.ReleaseNormalizationService
import com.aniflow.domain.service.ReleaseParser
import com.aniflow.domain.service.ReleaseParserImpl
import com.aniflow.domain.valueobject.ByteSize
import com.aniflow.domain.valueobject.InfoHash
import com.aniflow.domain.valueobject.PageResult
import com.aniflow.domain.valueobject.ReleaseTechnicalMetadata
import com.aniflow.domain.valueobject.SortOption
import com.aniflow.domain.valueobject.UrlValue
import com.aniflow.provider.core.coordinator.ProviderSearchCoordinator
import com.aniflow.provider.core.model.ProviderCategory
import com.aniflow.provider.core.model.ProviderRelease
import com.aniflow.provider.core.model.ProviderSearchFilters
import com.aniflow.provider.core.model.ProviderSearchRequest
import com.aniflow.provider.core.model.ProviderSort
import com.aniflow.provider.core.model.ProviderSortField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Instant
import java.util.UUID

/**
 * SearchReleasesCoordinatorUseCase (Sections 6, 7, 8, 10, 11, 12, 13, 14, 15).
 * Executes the complete End-to-End Search Pipeline:
 * UI SearchRequest -> ProviderSearchCoordinator -> Nyaa/Multi-provider ->
 * Parser & Normalization -> Domain Release -> Atomic Cache Persistence -> Grouping.
 */
class SearchReleasesCoordinatorUseCase(
    private val coordinator: ProviderSearchCoordinator,
    private val releaseRepository: ReleaseRepository,
    private val releaseParser: ReleaseParser = ReleaseParserImpl(),
    private val eventBus: AniFlowEventBus? = null
) {

    operator fun invoke(request: SearchRequest): Flow<AniFlowResult<PageResult<Release>>> = flow {
        emit(AniFlowResult.Loading(0.1f))

        try {
            // Compile AST / Query text
            val queryText = when (val root = request.query.root) {
                is com.aniflow.domain.controlplane.models.ComparisonExpression -> root.value
                is com.aniflow.domain.controlplane.models.AndExpression -> root.children.filterIsInstance<com.aniflow.domain.controlplane.models.ComparisonExpression>().joinToString(" ") { it.value }
                else -> request.query.toQueryString()
            }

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

            val category = mapCategory(request.filters.category)
            val providerRequest = ProviderSearchRequest(
                query = queryText,
                page = request.page,
                pageSize = 75,
                category = category,
                filters = filter,
                sort = ProviderSort(sortField, request.sort.direction)
            )

            val uploaderFilter = request.filters.uploader?.trim()?.takeIf { it.isNotBlank() }
            val mergedResult = if (uploaderFilter != null) {
                coordinator.searchByUploader(uploaderFilter, providerRequest)
            } else {
                coordinator.search(providerRequest)
            }

            if (mergedResult.items.isEmpty() && mergedResult.successfulProviders.isEmpty() && mergedResult.providerErrors.isNotEmpty()) {
                val firstErr = mergedResult.providerErrors.values.firstOrNull()?.message ?: "Provider request failed"
                emit(
                    AniFlowResult.Error(
                        error = com.aniflow.core.common.result.ErrorType.NetworkError,
                        message = firstErr
                    )
                )
                return@flow
            }

            // Normalize and parse remote releases into domain aggregates
            val domainReleases = mergedResult.items.mapNotNull { providerRelease ->
                runCatching { mapToDomainRelease(providerRelease) }.getOrNull()
            }

            // Section 13: Atomic Persistence into cache (non-fatal)
            if (domainReleases.isNotEmpty()) {
                runCatching { releaseRepository.saveAll(domainReleases) }
            }

            // Emit discovery events for automation / listener tracing (Section 43)
            domainReleases.forEach { release ->
                eventBus?.tryEmit(DomainEvent.ReleaseDiscovered(release))
            }

            emit(
                AniFlowResult.Success(
                    PageResult(
                        items = domainReleases,
                        page = mergedResult.page,
                        hasNextPage = mergedResult.hasNextPage
                    )
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(
                AniFlowResult.Error(
                    error = com.aniflow.core.common.result.ErrorType.NetworkError,
                    message = "Could not fetch search results: ${e.message ?: "Search failed"}",
                    cause = e
                )
            )
        }
    }

    private fun mapCategory(rawCategory: String?): ProviderCategory {
        return when (val code = rawCategory?.trim()) {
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
            else -> ProviderCategory.Custom(id = code, displayName = code)
        }
    }

    private fun mapToDomainRelease(pr: ProviderRelease): Release {
        val parsed = releaseParser.parse(pr.title)
        val cleanTitle = ReleaseNormalizationService.normalizeTitle(pr.title)
        val animeIdentity = ReleaseNormalizationService.createAnimeIdentity(parsed.animeTitle)

        val infoHash = pr.magnetUri?.let { uri ->
            val match = Regex("""xt=urn:btih:([a-fA-F0-9]{40}|[a-zA-Z2-7]{32})""", RegexOption.IGNORE_CASE).find(uri)
            match?.groupValues?.get(1)?.lowercase()?.let { InfoHash(it) }
        } ?: pr.rawMetadata["nyaa_info_hash"]
            ?.trim()
            ?.takeIf { it.length == 40 || it.length == 32 }
            ?.lowercase()
            ?.let { InfoHash(it) }
            ?: InfoHash("0000000000000000000000000000000000000000")

        val source = when {
            pr.magnetUri != null || pr.torrentUrl != null -> {
                ReleaseSource.Torrent(
                    infoHash = infoHash,
                    torrentUrl = pr.torrentUrl?.let { UrlValue.TorrentUrl(it.rawValue) },
                    magnetUri = pr.magnetUri?.let { UrlValue.MagnetUri(it) }
                )
            }
            else -> ReleaseSource.Unknown
        }

        val uploader = pr.uploader?.let {
            Uploader(
                id = UploaderId(it.displayName),
                provider = ProviderRef.NYAA,
                name = it.displayName,
                normalizedName = it.displayName.lowercase()
            )
        }

        val group = (parsed.releaseGroup ?: pr.releaseGroup)?.let {
            ReleaseGroup(
                id = ReleaseGroupId(it),
                provider = ProviderRef.NYAA,
                name = it,
                normalizedName = it.lowercase()
            )
        }

        val releaseId = ReleaseId("rel-${pr.providerReleaseId ?: UUID.randomUUID().toString().take(8)}")
        val isTrusted = pr.isTrusted || (pr.rawMetadata["nyaa_is_trusted"]?.toBooleanStrictOrNull() == true)
        val isRemake = pr.isRemake || (pr.rawMetadata["nyaa_is_remake"]?.toBooleanStrictOrNull() == true)
        val isBatchFlag = parsed.releaseType == ReleaseType.Batch ||
            (pr.rawMetadata["nyaa_is_batch"]?.toBooleanStrictOrNull() == true)

        return Release(
            id = releaseId,
            provider = ProviderRef.NYAA,
            providerReleaseId = pr.providerReleaseId,
            title = pr.title,
            normalizedTitle = if (cleanTitle.isNotBlank()) cleanTitle else pr.title,
            releaseType = if (isBatchFlag && parsed.releaseType == ReleaseType.SingleEpisode) ReleaseType.Batch else parsed.releaseType,
            animeIdentity = animeIdentity,
            seasonHint = parsed.seasonHint,
            episodeRange = parsed.episodeRange,
            uploader = uploader,
            releaseGroup = group,
            technical = parsed.technical,
            availability = ReleaseAvailability(
                size = pr.sizeBytes?.let { ByteSize.ofBytes(it) },
                seeders = pr.seeders,
                leechers = pr.leechers,
                completedDownloads = pr.downloads
            ),
            source = source,
            publishedAt = pr.publishedAt ?: Instant.now(),
            identity = ReleaseIdentity(
                providerId = ProviderId("nyaa"),
                providerReleaseId = pr.providerReleaseId,
                infoHash = infoHash,
                canonicalSourceUrl = pr.detailsUrl?.rawValue,
                normalizedTitle = if (cleanTitle.isNotBlank()) cleanTitle else pr.title,
                episodeRange = parsed.episodeRange,
                technicalSignature = parsed.technical.resolution?.displayName
            ),
            parseInfo = parsed.parseInfo,
            isTrusted = isTrusted,
            isRemake = isRemake,
            categoryName = pr.rawMetadata["nyaa_category_name"] ?: pr.category?.displayName,
            categoryCode = pr.rawMetadata["nyaa_category_code"],
            description = pr.description,
            informationUrl = pr.rawMetadata["nyaa_information_url"],
            commentsCount = pr.rawMetadata["nyaa_comments_count"]?.toIntOrNull() ?: 0
        )
    }
}
