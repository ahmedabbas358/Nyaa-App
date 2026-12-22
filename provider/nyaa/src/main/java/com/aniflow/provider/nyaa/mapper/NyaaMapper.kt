package com.aniflow.provider.nyaa.mapper

import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.domain.valueobject.UrlValue
import com.aniflow.provider.core.model.ProviderCategory
import com.aniflow.provider.core.model.ProviderIdentity
import com.aniflow.provider.core.model.ProviderRelease
import com.aniflow.provider.nyaa.model.NyaaCategory
import com.aniflow.provider.nyaa.model.NyaaDetailsDto
import com.aniflow.provider.nyaa.model.NyaaReleaseDto
import com.aniflow.provider.nyaa.parser.NyaaParserSupport
import java.time.Instant

/**
 * Maps Nyaa DTOs to normalized ProviderRelease models (Sections 48, 49, 93).
 */
class NyaaMapper(
    private val baseUrlProvider: () -> String = { "https://nyaa.si" }
) {
    private val baseUrl: String
        get() = baseUrlProvider().trimEnd('/')

    private fun extractGroup(title: String): String? = NyaaParserSupport.extractReleaseGroup(title)

    fun toProviderRelease(dto: NyaaReleaseDto): ProviderRelease {
        val category = mapCategory(dto.categoryCode, dto.categoryName)
        val extractedGroup = extractGroup(dto.title)
        val uploader = dto.uploaderName?.trim()?.takeIf { it.isNotBlank() }?.let {
            ProviderIdentity(providerId = it, displayName = it)
        } ?: extractedGroup?.let {
            ProviderIdentity(providerId = null, displayName = it)
        }

        val publishedAt = dto.timestampSeconds?.let { Instant.ofEpochSecond(it) }
        val normalizedMagnet = when {
            !dto.magnetUri.isNullOrBlank() -> MagnetBuilder.enrichMagnet(dto.magnetUri, dto.title)
            !dto.infoHash.isNullOrBlank() -> MagnetBuilder.buildEnrichedMagnet(dto.infoHash, dto.title)
            else -> null
        }

        val rawMeta = mutableMapOf<String, String>()
        dto.categoryCode?.let { rawMeta["nyaa_category_code"] = it }
        dto.categoryName?.let { rawMeta["nyaa_category_name"] = it }
        dto.sizeDisplay?.let { rawMeta["nyaa_size_display"] = it }
        dto.infoHash?.let { rawMeta["nyaa_info_hash"] = it }
        dto.completedDownloads?.let { rawMeta["nyaa_completed_downloads"] = it.toString() }
        rawMeta["nyaa_is_trusted"] = dto.isTrusted.toString()
        rawMeta["nyaa_is_remake"] = dto.isRemake.toString()
        rawMeta["nyaa_is_batch"] = dto.isBatch.toString()
        rawMeta["nyaa_is_hidden"] = dto.isHidden.toString()
        dto.commentsCount?.let { rawMeta["nyaa_comments_count"] = it.toString() }
        if (extractedGroup != null) {
            rawMeta["nyaa_extracted_group"] = extractedGroup
        }

        return ProviderRelease(
            providerReleaseId = dto.id,
            title = dto.title,
            detailsUrl = dto.viewUrl?.let { UrlValue.parse(it) }
                ?: UrlValue.parse("$baseUrl/view/${dto.id}"),
            torrentUrl = dto.torrentUrl?.let { UrlValue.parse(it) },
            magnetUri = normalizedMagnet,
            sizeBytes = dto.sizeBytes,
            seeders = dto.seeders,
            leechers = dto.leechers,
            downloads = dto.completedDownloads,
            publishedAt = publishedAt,
            category = category,
            uploader = uploader,
            releaseGroup = extractedGroup,
            isTrusted = dto.isTrusted,
            isRemake = dto.isRemake,
            description = null,
            rawMetadata = rawMeta
        )
    }

    fun toProviderRelease(dto: NyaaDetailsDto): ProviderRelease {
        val category = mapCategory(dto.categoryCode, dto.categoryName)
        val extractedGroup = extractGroup(dto.title)
        val uploader = dto.uploaderName?.trim()?.takeIf { it.isNotBlank() }?.let { name ->
            ProviderIdentity(
                providerId = dto.uploaderUrl?.substringAfterLast("/user/")?.substringBefore('?')?.takeIf { it.isNotBlank() } ?: name,
                displayName = name
            )
        } ?: extractedGroup?.let {
            ProviderIdentity(providerId = null, displayName = it)
        }

        val publishedAt = dto.timestampSeconds?.let { Instant.ofEpochSecond(it) }
        val normalizedMagnet = when {
            !dto.magnetUri.isNullOrBlank() -> MagnetBuilder.enrichMagnet(dto.magnetUri, dto.title)
            !dto.infoHash.isNullOrBlank() -> MagnetBuilder.buildEnrichedMagnet(dto.infoHash, dto.title)
            else -> null
        }

        val rawMeta = mutableMapOf<String, String>()
        dto.categoryCode?.let { rawMeta["nyaa_category_code"] = it }
        dto.categoryName?.let { rawMeta["nyaa_category_name"] = it }
        dto.sizeDisplay?.let { rawMeta["nyaa_size_display"] = it }
        dto.infoHash?.let { rawMeta["nyaa_info_hash"] = it }
        dto.informationUrl?.let { rawMeta["nyaa_information_url"] = it }
        dto.completedDownloads?.let { rawMeta["nyaa_completed_downloads"] = it.toString() }
        rawMeta["nyaa_is_trusted"] = dto.isTrusted.toString()
        rawMeta["nyaa_is_remake"] = dto.isRemake.toString()
        rawMeta["nyaa_comments_count"] = dto.commentsCount.toString()
        if (extractedGroup != null) {
            rawMeta["nyaa_extracted_group"] = extractedGroup
        }
        if (dto.files.isNotEmpty()) {
            rawMeta["nyaa_files"] = dto.files.joinToString("\n") { file ->
                listOf(
                    file.path.replace("\t", " ").replace("\n", " "),
                    file.sizeDisplay.orEmpty(),
                    (file.sizeBytes ?: 0L).toString()
                ).joinToString("\t")
            }
        }
        if (dto.comments.isNotEmpty()) {
            rawMeta["nyaa_comments"] = dto.comments.joinToString("\n") { comment ->
                listOf(
                    comment.author.replace("\t", " ").replace("\n", " "),
                    comment.dateText.orEmpty().replace("\t", " "),
                    comment.text.replace("\t", " ").replace("\n", " ")
                ).joinToString("\t")
            }
        }

        return ProviderRelease(
            providerReleaseId = dto.id,
            title = dto.title,
            detailsUrl = UrlValue.parse("$baseUrl/view/${dto.id}"),
            torrentUrl = dto.torrentUrl?.let { UrlValue.parse(it) },
            magnetUri = normalizedMagnet,
            sizeBytes = dto.sizeBytes,
            seeders = dto.seeders,
            leechers = dto.leechers,
            downloads = dto.completedDownloads,
            publishedAt = publishedAt,
            category = category,
            uploader = uploader,
            releaseGroup = extractedGroup,
            isTrusted = dto.isTrusted,
            isRemake = dto.isRemake,
            description = dto.descriptionMarkdown ?: dto.descriptionHtml,
            rawMetadata = rawMeta
        )
    }

    private fun mapCategory(code: String?, name: String?): ProviderCategory {
        if (code != null) {
            return when (NyaaCategory.fromCode(code)) {
                NyaaCategory.All -> ProviderCategory.All
                NyaaCategory.AnimeAll -> ProviderCategory.Anime.AllAnime
                NyaaCategory.AnimeMusicVideo -> ProviderCategory.Anime.MusicVideo
                NyaaCategory.AnimeEnglish -> ProviderCategory.Anime.EnglishTranslated
                NyaaCategory.AnimeNonEnglish -> ProviderCategory.Anime.NonEnglishTranslated
                NyaaCategory.AnimeRaw -> ProviderCategory.Anime.Raw
                NyaaCategory.AudioAll -> ProviderCategory.NonAnime.Audio
                NyaaCategory.AudioLossless -> ProviderCategory.NonAnime.AudioLossless
                NyaaCategory.AudioLossy -> ProviderCategory.NonAnime.AudioLossy
                NyaaCategory.LiteratureAll -> ProviderCategory.NonAnime.Manga
                NyaaCategory.LiteratureEnglish -> ProviderCategory.NonAnime.LiteratureEnglish
                NyaaCategory.LiteratureNonEnglish -> ProviderCategory.NonAnime.LiteratureNonEnglish
                NyaaCategory.LiteratureRaw -> ProviderCategory.NonAnime.LiteratureRaw
                NyaaCategory.LiveActionAll -> ProviderCategory.NonAnime.LiveAction
                NyaaCategory.LiveActionEnglish -> ProviderCategory.NonAnime.LiveActionEnglish
                NyaaCategory.LiveActionIdolPromo -> ProviderCategory.NonAnime.LiveActionIdolPromo
                NyaaCategory.LiveActionNonEnglish -> ProviderCategory.NonAnime.LiveActionNonEnglish
                NyaaCategory.LiveActionRaw -> ProviderCategory.NonAnime.LiveActionRaw
                NyaaCategory.PicturesAll -> ProviderCategory.NonAnime.Pictures
                NyaaCategory.PicturesGraphics -> ProviderCategory.NonAnime.PicturesGraphics
                NyaaCategory.PicturesPhotos -> ProviderCategory.NonAnime.PicturesPhotos
                NyaaCategory.SoftwareAll -> ProviderCategory.NonAnime.Software
                NyaaCategory.SoftwareApplications -> ProviderCategory.NonAnime.SoftwareApplications
                NyaaCategory.SoftwareGames -> ProviderCategory.NonAnime.SoftwareGames
            }
        }
        if (name != null) {
            val lower = name.lowercase()
            return when {
                lower.contains("english") && lower.contains("anime") -> ProviderCategory.Anime.EnglishTranslated
                lower.contains("raw") && lower.contains("anime") -> ProviderCategory.Anime.Raw
                lower.contains("music video") -> ProviderCategory.Anime.MusicVideo
                lower.contains("anime") -> ProviderCategory.Anime.AllAnime
                lower.contains("audio") -> ProviderCategory.NonAnime.Audio
                lower.contains("literature") || lower.contains("manga") -> ProviderCategory.NonAnime.Manga
                lower.contains("live action") -> ProviderCategory.NonAnime.LiveAction
                lower.contains("pictures") -> ProviderCategory.NonAnime.Pictures
                lower.contains("software") -> ProviderCategory.NonAnime.Software
                else -> ProviderCategory.All
            }
        }
        return ProviderCategory.All
    }
}
