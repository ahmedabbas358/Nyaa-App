package com.aniflow.provider.nyaa.parser

import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.provider.core.error.ProviderError
import com.aniflow.provider.nyaa.model.NyaaReleaseDto
import com.aniflow.provider.nyaa.model.NyaaSearchPageDto
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Fallback & lightweight RSS 2.0 XML Feed Parser for Nyaa (Sections 26, 27).
 */
class NyaaRssParser(
    private val baseUrlProvider: () -> String = { "https://nyaa.si" }
) {
    constructor(baseUrl: String) : this({ baseUrl })

    private val baseUrl: String
        get() = baseUrlProvider().trimEnd('/')

    companion object {
        private val RSS_DATE_FORMAT = DateTimeFormatter.RFC_1123_DATE_TIME
    }

    fun parse(xml: String): NyaaSearchPageDto {
        if (xml.isBlank()) {
            throw ProviderError.InvalidResponse(0, "Received empty RSS feed XML")
        }

        val document = try {
            Jsoup.parse(xml, baseUrl, Parser.xmlParser())
        } catch (e: Exception) {
            throw ProviderError.ParserFailure("XML parsing failed: ${e.message}", e)
        }

        val items = document.select("item")
        val releases = mutableListOf<NyaaReleaseDto>()

        for (item in items) {
            val title = item.selectFirst("title")?.text()?.trim() ?: continue
            val link = item.selectFirst("link")?.text()?.trim()
            val guid = item.selectFirst("guid")?.text()?.trim() ?: link ?: title.hashCode().toString()
            val id = guid.substringAfterLast("/view/").substringBefore('?').substringBefore('#').trim()

            val pubDateStr = item.selectFirst("pubDate")?.text()?.trim()
            val timestamp = pubDateStr?.let {
                try {
                    ZonedDateTime.parse(it, RSS_DATE_FORMAT).toEpochSecond()
                } catch (_: Exception) {
                    null
                }
            }

            val seeders = item.selectFirst("nyaa|seeders, seeders")?.text()?.toIntOrNull() ?: 0
            val leechers = item.selectFirst("nyaa|leechers, leechers")?.text()?.toIntOrNull() ?: 0
            val downloads = item.selectFirst("nyaa|downloads, downloads")?.text()?.toLongOrNull() ?: 0L
            val infoHash = item.selectFirst("nyaa|infoHash, infoHash")?.text()?.trim()?.ifBlank { null }
            val categoryId = item.selectFirst("nyaa|categoryId, categoryId")?.text()?.trim()
            val categoryName = item.selectFirst("nyaa|category, category")?.text()?.trim()
            val sizeStr = item.selectFirst("nyaa|size, size")?.text()?.trim()
            val sizeBytes = NyaaParserSupport.parseSizeBytes(sizeStr)
            val commentsCount = item.selectFirst("nyaa|comments, comments")?.text()?.toIntOrNull() ?: 0
            val isTrusted = item.selectFirst("nyaa|trusted, trusted")?.text()?.trim()
                ?.equals("Yes", ignoreCase = true) == true
            val isRemake = item.selectFirst("nyaa|remake, remake")?.text()?.trim()
                ?.equals("Yes", ignoreCase = true) == true
            val extractedGroup = NyaaParserSupport.extractReleaseGroup(title)

            val magnetUri = if (infoHash != null) {
                MagnetBuilder.buildEnrichedMagnet(infoHash = infoHash, title = title)
            } else null

            val torrentUrl = when {
                !link.isNullOrBlank() && link.contains(".torrent", ignoreCase = true) -> {
                    if (link.startsWith("http")) link else "$baseUrl$link"
                }
                id.isNotBlank() -> "$baseUrl/download/$id.torrent"
                else -> null
            }

            val viewUrl = when {
                guid.startsWith("http", ignoreCase = true) -> guid
                id.isNotBlank() -> "$baseUrl/view/$id"
                else -> link
            }

            releases.add(
                NyaaReleaseDto(
                    id = id,
                    title = title,
                    categoryCode = categoryId,
                    categoryName = categoryName,
                    viewUrl = viewUrl,
                    torrentUrl = torrentUrl,
                    magnetUri = magnetUri,
                    sizeBytes = sizeBytes,
                    sizeDisplay = sizeStr,
                    timestampSeconds = timestamp,
                    seeders = seeders,
                    leechers = leechers,
                    completedDownloads = downloads,
                    isTrusted = isTrusted,
                    isRemake = isRemake,
                    isBatch = NyaaParserSupport.isBatchTitle(title),
                    commentsCount = commentsCount,
                    uploaderName = extractedGroup,
                    infoHash = infoHash
                )
            )
        }

        return NyaaSearchPageDto(
            releases = releases,
            currentPage = 1,
            hasNextPage = false,
            totalResultsEstimate = releases.size.toLong()
        )
    }
}
