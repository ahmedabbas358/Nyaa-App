package com.aniflow.provider.nyaa.parser

import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.provider.core.error.ProviderError
import com.aniflow.provider.nyaa.model.NyaaCommentDto
import com.aniflow.provider.nyaa.model.NyaaDetailsDto
import com.aniflow.provider.nyaa.model.NyaaTorrentFileDto
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses enriched details from Nyaa's release page `/view/{id}` (Sections 38, 39, 91).
 */
class NyaaHtmlDetailsParser(
    private val baseUrlProvider: () -> String = { "https://nyaa.si" }
) {
    constructor(baseUrl: String) : this({ baseUrl })

    private val baseUrl: String
        get() = baseUrlProvider().trimEnd('/')

    companion object {
        const val VERSION = "1.1.0"
        private val FILE_SIZE_SUFFIX_REGEX = Regex("""\(([^()]+)\)\s*$""")
    }

    fun parse(html: String, releaseId: String): NyaaDetailsDto {
        if (html.isBlank()) {
            throw ProviderError.InvalidResponse(0, "Received empty HTML for release $releaseId")
        }

        val document = try {
            Jsoup.parse(html, baseUrl)
        } catch (e: Exception) {
            throw ProviderError.ParserFailure("Failed to parse details HTML: ${e.message}", e)
        }

        val mainPanel = document.select(".panel").firstOrNull {
            it.selectFirst(".panel-heading h3.panel-title") != null
        } ?: document.selectFirst(".panel")

        val isTrusted = mainPanel?.hasClass("panel-success") == true
        val isRemake = mainPanel?.hasClass("panel-danger") == true

        val titleEl = mainPanel?.selectFirst(".panel-heading h3.panel-title")
            ?: document.selectFirst(".panel-heading h3.panel-title")
            ?: document.selectFirst("h3.panel-title")
        val title = titleEl?.text()?.trim()
            ?: throw ProviderError.ParserStructureChanged("Release title element not found on view page")

        // Category
        val categoryLink = document.selectFirst(".panel-body a[href*=\"c=\"]")
        val categoryCode = categoryLink?.attr("href")?.substringAfter("c=")?.substringBefore('&')
        val categoryName = categoryLink?.text()?.trim()

        // Submitter / Uploader (handles both linked `/user/{name}` and plain `"Anonymous"`)
        val uploaderLink = document.selectFirst(".panel-body a[href*=\"/user/\"]")
        var uploaderName = uploaderLink?.text()?.trim()
        val uploaderUrl = uploaderLink?.attr("href")?.let {
            if (it.startsWith("http")) it else "$baseUrl$it"
        }

        // Timestamp
        val dateEl = document.selectFirst(".panel-body [data-timestamp]")
        val timestampSeconds = dateEl?.attr("data-timestamp")?.toLongOrNull()

        var seeders: Int? = null
        var leechers: Int? = null
        var completed: Long? = null
        var sizeBytes: Long? = null
        var sizeDisplay: String? = null
        var infoHash: String? = null
        var informationUrl: String? = null

        // Pairwise column parsing prevents columns in the same `.row` (e.g. File size + Completed) from colliding
        val rows = document.select(".panel-body .row")
        for (row in rows) {
            val cols = row.children().filter { it.tagName().equals("div", ignoreCase = true) }
            var idx = 0
            while (idx + 1 < cols.size) {
                val label = cols[idx].text().trim().lowercase()
                val valueEl = cols[idx + 1]
                val valueText = valueEl.text().trim()
                when {
                    label.startsWith("submitter") -> {
                        if (uploaderName.isNullOrBlank()) {
                            uploaderName = valueText.ifBlank { null }
                        }
                    }
                    label.startsWith("information") -> {
                        informationUrl = valueEl.selectFirst("a")?.attr("href")?.takeIf { it.isNotBlank() }
                            ?: valueText.takeIf { it.isNotBlank() && !it.equals("No information.", ignoreCase = true) }
                    }
                    label.startsWith("seeders") -> {
                        seeders = NyaaParserSupport.safeToInt(valueText)
                    }
                    label.startsWith("leechers") -> {
                        leechers = NyaaParserSupport.safeToInt(valueText)
                    }
                    label.startsWith("completed") -> {
                        completed = NyaaParserSupport.safeToLong(valueText)
                    }
                    label.startsWith("file size") -> {
                        sizeDisplay = valueText.ifBlank { null }
                        sizeBytes = NyaaParserSupport.parseSizeBytes(sizeDisplay)
                    }
                    label.startsWith("info hash") -> {
                        infoHash = valueEl.selectFirst("kbd")?.text()?.trim()?.ifBlank { null }
                            ?: valueText.ifBlank { null }
                    }
                }
                idx += 2
            }
        }

        // Torrent & Magnet Links
        var torrentUrl: String? = null
        var magnetUri: String? = null
        val downloadLinks = document.select(".panel-footer a, a.card-footer-item")
        for (a in downloadLinks) {
            val href = a.attr("href")
            when {
                href.startsWith("magnet:?", ignoreCase = true) -> magnetUri = href
                href.contains(".torrent", ignoreCase = true) -> {
                    torrentUrl = if (href.startsWith("http")) href else "$baseUrl$href"
                }
            }
        }
        if (torrentUrl == null && releaseId.all { it.isDigit() } && releaseId.isNotBlank()) {
            torrentUrl = "$baseUrl/download/$releaseId.torrent"
        }

        if (infoHash == null && magnetUri != null) {
            infoHash = NyaaParserSupport.parseMagnet(magnetUri)?.infoHash?.hexString
        }
        val normalizedMagnet = when {
            magnetUri != null -> MagnetBuilder.enrichMagnet(magnetUri, title)
            infoHash != null -> MagnetBuilder.buildEnrichedMagnet(infoHash, title)
            else -> null
        }

        // Description
        val descEl = document.selectFirst("#torrent-description")
        val descriptionHtml = descEl?.html()
        val descriptionMarkdown = descEl?.text()?.trim()?.ifBlank { null }

        // Torrent File Tree
        val files = mutableListOf<NyaaTorrentFileDto>()
        val fileRootList = document.selectFirst(".torrent-file-list ul")
        if (fileRootList != null) {
            collectFilesFromUl(fileRootList, prefix = "", out = files)
        } else {
            // Flat list fallback
            for (li in document.select(".torrent-file-list li")) {
                if (li.selectFirst("a.folder") != null) continue
                parseFileLeaf(li, prefix = "")?.let { files.add(it) }
            }
        }

        // Comments
        val commentPanels = document.select("#comments .comment-panel, .comment-panel")
        val comments = commentPanels.mapNotNull { panel ->
            val author = panel.selectFirst("a[href*=\"/user/\"], .comment-author, p a")
                ?.text()?.trim()?.ifBlank { null }
                ?: "User"
            val dateText = panel.selectFirst("[data-timestamp], small, .text-muted")
                ?.text()?.trim()?.ifBlank { null }
            val contentText = panel.selectFirst(".comment-content, .comment-body")
                ?.text()?.trim()?.ifBlank { null }
                ?: panel.ownText().trim().ifBlank { null }
                ?: panel.text().trim()
            if (contentText.isBlank()) null
            else NyaaCommentDto(author = author, text = contentText, dateText = dateText)
        }
        val headerCommentsCount = document.selectFirst("#comments h3.panel-title")
            ?.text()
            ?.let { Regex("""\d+""").find(it)?.value?.toIntOrNull() }
            ?: 0
        val commentsCount = maxOf(commentPanels.size, headerCommentsCount)

        return NyaaDetailsDto(
            id = releaseId,
            title = title,
            categoryCode = categoryCode,
            categoryName = categoryName,
            uploaderName = uploaderName,
            uploaderUrl = uploaderUrl,
            timestampSeconds = timestampSeconds,
            sizeBytes = sizeBytes,
            sizeDisplay = sizeDisplay,
            seeders = seeders,
            leechers = leechers,
            completedDownloads = completed,
            infoHash = infoHash,
            magnetUri = normalizedMagnet,
            torrentUrl = torrentUrl,
            descriptionHtml = descriptionHtml,
            descriptionMarkdown = descriptionMarkdown,
            commentsCount = commentsCount,
            isTrusted = isTrusted,
            isRemake = isRemake,
            informationUrl = informationUrl,
            files = files,
            comments = comments
        )
    }

    private fun collectFilesFromUl(
        ul: Element,
        prefix: String,
        out: MutableList<NyaaTorrentFileDto>
    ) {
        for (li in ul.children().filter { it.tagName().equals("li", ignoreCase = true) }) {
            val folderLink = li.children().firstOrNull {
                it.tagName().equals("a", ignoreCase = true) && it.hasClass("folder")
            }
            val subUl = li.children().firstOrNull { it.tagName().equals("ul", ignoreCase = true) }
            if (folderLink != null && subUl != null) {
                val folderName = folderLink.text().trim()
                val nextPrefix = if (prefix.isBlank()) folderName else "$prefix/$folderName"
                collectFilesFromUl(subUl, nextPrefix, out)
            } else {
                parseFileLeaf(li, prefix)?.let { out.add(it) }
            }
        }
    }

    private fun parseFileLeaf(li: Element, prefix: String): NyaaTorrentFileDto? {
        val sizeSpanText = li.selectFirst("span.file-size")?.text()?.trim()
        val rawSizeText = sizeSpanText?.removeSurrounding("(", ")")?.trim()
        val fullText = li.text().trim()
        val cleanName = if (!sizeSpanText.isNullOrBlank() && fullText.endsWith(sizeSpanText)) {
            fullText.removeSuffix(sizeSpanText).trim()
        } else {
            FILE_SIZE_SUFFIX_REGEX.replace(fullText, "").trim()
        }
        if (cleanName.isBlank()) return null
        val path = if (prefix.isBlank()) cleanName else "$prefix/$cleanName"
        return NyaaTorrentFileDto(
            path = path,
            sizeDisplay = rawSizeText?.ifBlank { null },
            sizeBytes = NyaaParserSupport.parseSizeBytes(rawSizeText)
        )
    }
}
