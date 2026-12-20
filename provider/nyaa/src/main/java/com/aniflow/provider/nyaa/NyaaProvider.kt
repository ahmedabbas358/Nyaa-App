package com.aniflow.provider.nyaa

import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.common.result.ErrorType
import com.aniflow.domain.identity.ProviderId
import com.aniflow.provider.core.ReleaseProvider
import com.aniflow.provider.core.error.ProviderError
import com.aniflow.provider.core.health.ProviderHealth
import com.aniflow.provider.core.model.ProviderCapabilities
import com.aniflow.provider.core.model.ProviderDescriptor
import com.aniflow.provider.core.model.ProviderRelease
import com.aniflow.provider.core.model.ProviderSearchPage
import com.aniflow.provider.core.model.ProviderSearchRequest
import com.aniflow.provider.core.model.SearchTransport
import com.aniflow.provider.nyaa.client.NyaaHttpClient
import com.aniflow.provider.nyaa.client.NyaaUrlBuilder
import com.aniflow.provider.nyaa.config.NyaaProviderConfig
import com.aniflow.provider.nyaa.health.NyaaHealthChecker
import com.aniflow.provider.nyaa.mapper.NyaaMapper
import com.aniflow.provider.nyaa.parser.NyaaHtmlDetailsParser
import com.aniflow.provider.nyaa.parser.NyaaHtmlSearchParser
import com.aniflow.provider.nyaa.parser.NyaaRssParser
import com.aniflow.provider.nyaa.policy.CircuitBreaker
import com.aniflow.provider.nyaa.policy.NyaaRateLimiter
import com.aniflow.provider.nyaa.policy.NyaaRetryPolicy
import kotlinx.coroutines.CancellationException

/**
 * Concrete ReleaseProvider implementation for Nyaa.si (Sections 16, 17, 18).
 * Manages HTTP transport, rate limits, circuit breaker, HTML parsing, RSS fallback, mirror failover, and health.
 */
class NyaaProvider(
    private val config: NyaaProviderConfig = NyaaProviderConfig.DEFAULT,
    private val httpClient: NyaaHttpClient = NyaaHttpClient(config),
    private val urlBuilder: NyaaUrlBuilder = NyaaUrlBuilder(config),
    private val searchParser: NyaaHtmlSearchParser = NyaaHtmlSearchParser { config.baseUrl.rawValue },
    private val detailsParser: NyaaHtmlDetailsParser = NyaaHtmlDetailsParser { config.baseUrl.rawValue },
    private val rssParser: NyaaRssParser = NyaaRssParser { config.baseUrl.rawValue },
    private val mapper: NyaaMapper = NyaaMapper { config.baseUrl.rawValue },
    private val rateLimiter: NyaaRateLimiter = NyaaRateLimiter(config.requestIntervalMs, config.maxConcurrentRequests),
    private val retryPolicy: NyaaRetryPolicy = NyaaRetryPolicy(config.maxRetries),
    private val circuitBreaker: CircuitBreaker = CircuitBreaker(),
    private val healthChecker: NyaaHealthChecker = NyaaHealthChecker()
) : ReleaseProvider {

    override val descriptor: ProviderDescriptor
        get() = ProviderDescriptor(
            id = ProviderId("nyaa"),
            name = "Nyaa.si",
            baseUrl = config.baseUrl,
            capabilities = ProviderCapabilities.NYAA,
            version = "1.1.0",
            description = "Public anime & Asian media torrent tracker"
        )

    override suspend fun search(request: ProviderSearchRequest): AniFlowResult<ProviderSearchPage> {
        return executeSearchInternal(request, uploader = null)
    }

    override fun toString(): String = "NyaaProvider(baseUrl=${config.baseUrl.rawValue})"

    override suspend fun searchByUploader(
        uploader: String,
        request: ProviderSearchRequest
    ): AniFlowResult<ProviderSearchPage> {
        return executeSearchInternal(request, uploader = uploader)
    }

    override suspend fun getRelease(providerReleaseId: String): AniFlowResult<ProviderRelease> {
        if (!circuitBreaker.canExecute()) {
            return AniFlowResult.Error(
                error = ErrorType.ProviderUnavailable("nyaa", 503),
                message = "Nyaa provider is temporarily halted due to consecutive failures"
            )
        }

        val cleanId = providerReleaseId.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
        val url = urlBuilder.buildDetailsUrl(cleanId)
        val startTime = System.currentTimeMillis()

        return try {
            val response = rateLimiter.execute {
                retryPolicy.executeWithRetry {
                    fetchWithMirrorFailover(url)
                }
            }
            val latency = System.currentTimeMillis() - startTime
            circuitBreaker.recordSuccess()
            healthChecker.recordSuccess(latency, response.statusCode)

            val detailsDto = detailsParser.parse(response.body, cleanId)
            val release = mapper.toProviderRelease(detailsDto)
            AniFlowResult.Success(release)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderError) {
            handleError(e, startTime)
        } catch (e: Exception) {
            handleError(ProviderError.Unknown("Unexpected error fetching details: ${e.message}", e), startTime)
        }
    }

    suspend fun downloadTorrentBytes(torrentUrl: String): AniFlowResult<ByteArray> {
        return try {
            val bytes = rateLimiter.execute {
                retryPolicy.executeWithRetry {
                    fetchBytesWithMirrorFailover(torrentUrl)
                }
            }
            AniFlowResult.Success(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProviderError) {
            AniFlowResult.Error(ErrorType.NetworkError, e.message ?: "Failed to fetch .torrent", e)
        } catch (e: Exception) {
            AniFlowResult.Error(ErrorType.NetworkError, e.message ?: "Failed to fetch .torrent", e)
        }
    }

    override suspend fun healthCheck(): ProviderHealth {
        return healthChecker.getHealth()
    }

    private suspend fun executeSearchInternal(
        request: ProviderSearchRequest,
        uploader: String?
    ): AniFlowResult<ProviderSearchPage> {
        if (!circuitBreaker.canExecute()) {
            return AniFlowResult.Error(
                error = ErrorType.ProviderUnavailable("nyaa", 503),
                message = "Nyaa provider temporarily unavailable due to multiple network errors"
            )
        }

        val htmlUrl = if (!uploader.isNullOrBlank()) {
            urlBuilder.buildUserSearchUrl(uploader, request)
        } else {
            urlBuilder.buildSearchUrl(request, null)
        }
        val startTime = System.currentTimeMillis()

        return try {
            val response = rateLimiter.execute {
                retryPolicy.executeWithRetry {
                    fetchWithMirrorFailover(htmlUrl)
                }
            }
            val latency = System.currentTimeMillis() - startTime
            circuitBreaker.recordSuccess()
            healthChecker.recordSuccess(latency, response.statusCode)

            val pageDto = searchParser.parse(response.body, request.page)
            val domainReleases = pageDto.releases.mapNotNull { dto ->
                runCatching {
                    val enriched = if (!uploader.isNullOrBlank() && dto.uploaderName.isNullOrBlank()) {
                        dto.copy(uploaderName = uploader)
                    } else dto
                    mapper.toProviderRelease(enriched)
                }.getOrNull()
            }

            AniFlowResult.Success(
                ProviderSearchPage(
                    items = domainReleases,
                    page = pageDto.currentPage,
                    hasNextPage = pageDto.hasNextPage,
                    source = SearchTransport.Html,
                    totalItemsEstimate = pageDto.totalResultsEstimate
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            tryRssFallback(request, uploader, e)
        }
    }

    private suspend fun tryRssFallback(
        request: ProviderSearchRequest,
        uploader: String?,
        originalError: Throwable?
    ): AniFlowResult<ProviderSearchPage> {
        val rssUrl = urlBuilder.buildRssUrl(request, uploader)
        val startTime = System.currentTimeMillis()

        return try {
            val response = rateLimiter.execute {
                fetchWithMirrorFailover(rssUrl)
            }
            val pageDto = rssParser.parse(response.body)
            val releases = pageDto.releases.mapNotNull { dto ->
                runCatching {
                    val enriched = if (!uploader.isNullOrBlank() && dto.uploaderName.isNullOrBlank()) {
                        dto.copy(uploaderName = uploader)
                    } else dto
                    mapper.toProviderRelease(enriched)
                }.getOrNull()
            }
            circuitBreaker.recordSuccess()
            healthChecker.recordSuccess(System.currentTimeMillis() - startTime, response.statusCode)

            AniFlowResult.Success(
                ProviderSearchPage(
                    items = releases,
                    page = 1,
                    hasNextPage = false,
                    source = SearchTransport.Rss,
                    totalItemsEstimate = releases.size.toLong()
                )
            )
        } catch (fallbackError: CancellationException) {
            throw fallbackError
        } catch (fallbackError: Exception) {
            handleError(
                ProviderError.Unknown("Search failed: ${originalError?.message ?: fallbackError.message}", fallbackError),
                startTime
            )
        }
    }

    private suspend fun fetchWithMirrorFailover(targetUrl: String): NyaaHttpClient.HttpResponse {
        val configuredBase = config.baseUrl.rawValue.trimEnd('/')
        val isLocalTestUrl = configuredBase.contains("127.0.0.1") || configuredBase.contains("localhost")
        return try {
            httpClient.get(targetUrl)
        } catch (primaryErr: Exception) {
            if (primaryErr is CancellationException || primaryErr is ProviderError.NotFound || isLocalTestUrl) {
                throw primaryErr
            }
            val fallbackMirrors = NyaaProviderConfig.AVAILABLE_MIRRORS
                .map { it.first.trimEnd('/') }
                .filter { !it.equals(configuredBase, ignoreCase = true) }
            var lastError: Exception = primaryErr
            for (mirror in fallbackMirrors) {
                val mirrorUrl = if (targetUrl.startsWith(configuredBase, ignoreCase = true)) {
                    mirror + targetUrl.removePrefix(configuredBase)
                } else continue
                try {
                    return httpClient.get(mirrorUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError
        }
    }

    private suspend fun fetchBytesWithMirrorFailover(targetUrl: String): ByteArray {
        val configuredBase = config.baseUrl.rawValue.trimEnd('/')
        val isLocalTestUrl = configuredBase.contains("127.0.0.1") || configuredBase.contains("localhost")
        return try {
            httpClient.getBytes(targetUrl)
        } catch (primaryErr: Exception) {
            if (primaryErr is CancellationException || primaryErr is ProviderError.NotFound || isLocalTestUrl) {
                throw primaryErr
            }
            val pathSuffix = when {
                targetUrl.startsWith(configuredBase, ignoreCase = true) -> targetUrl.removePrefix(configuredBase)
                targetUrl.contains("/download/") -> "/download/" + targetUrl.substringAfter("/download/")
                else -> null
            } ?: throw primaryErr

            val fallbackMirrors = NyaaProviderConfig.AVAILABLE_MIRRORS
                .map { it.first.trimEnd('/') }
                .filter { !it.equals(configuredBase, ignoreCase = true) }
            var lastError: Exception = primaryErr
            for (mirror in fallbackMirrors) {
                try {
                    return httpClient.getBytes("$mirror$pathSuffix")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError
        }
    }

    private suspend fun <T> handleError(error: ProviderError, startTime: Long): AniFlowResult<T> {
        val statusCode = if (error is ProviderError.InvalidResponse) error.statusCode else null

        circuitBreaker.recordFailure()
        if (error is ProviderError.RateLimited) {
            healthChecker.recordRateLimit(error.retryAfterSeconds)
        } else {
            healthChecker.recordFailure(statusCode, error)
        }

        val domainErrorType = when (error) {
            is ProviderError.Timeout -> ErrorType.TimeoutError
            is ProviderError.NetworkFailure,
            is ProviderError.Blocked -> ErrorType.NetworkError
            is ProviderError.Unavailable -> ErrorType.ProviderUnavailable("nyaa", statusCode)
            is ProviderError.ParserFailure,
            is ProviderError.ParserStructureChanged -> ErrorType.ParserError("nyaa", error.message ?: "Parse error")
            else -> ErrorType.NetworkError
        }

        return AniFlowResult.Error(
            error = domainErrorType,
            message = error.message ?: "Provider operation failed",
            cause = error
        )
    }
}
