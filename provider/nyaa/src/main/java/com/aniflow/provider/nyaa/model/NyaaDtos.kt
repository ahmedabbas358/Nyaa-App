package com.aniflow.provider.nyaa.model

/**
 * Individual file item displayed inside a Nyaa torrent file tree.
 */
data class NyaaTorrentFileDto(
    val path: String,
    val sizeDisplay: String? = null,
    val sizeBytes: Long? = null
)

/**
 * Individual user comment parsed from a Nyaa view page.
 */
data class NyaaCommentDto(
    val author: String,
    val text: String,
    val dateText: String? = null
)

/**
 * Raw item parsed from Nyaa HTML search table or RSS 2.0 feed.
 */
data class NyaaReleaseDto(
    val id: String,
    val title: String,
    val categoryCode: String?,
    val categoryName: String?,
    val viewUrl: String?,
    val torrentUrl: String?,
    val magnetUri: String?,
    val sizeBytes: Long?,
    val sizeDisplay: String?,
    val timestampSeconds: Long?,
    val seeders: Int?,
    val leechers: Int?,
    val completedDownloads: Long?,
    val isTrusted: Boolean = false,
    val isRemake: Boolean = false,
    val isBatch: Boolean = false,
    val isHidden: Boolean = false,
    val commentsCount: Int? = null,
    val uploaderName: String? = null,
    val infoHash: String? = null
)

/**
 * Enriched details DTO parsed from `/view/{id}`.
 */
data class NyaaDetailsDto(
    val id: String,
    val title: String,
    val categoryCode: String?,
    val categoryName: String?,
    val uploaderName: String?,
    val uploaderUrl: String?,
    val timestampSeconds: Long?,
    val sizeBytes: Long?,
    val sizeDisplay: String?,
    val seeders: Int?,
    val leechers: Int?,
    val completedDownloads: Long?,
    val infoHash: String?,
    val magnetUri: String?,
    val torrentUrl: String?,
    val descriptionHtml: String?,
    val descriptionMarkdown: String?,
    val commentsCount: Int = 0,
    val isTrusted: Boolean = false,
    val isRemake: Boolean = false,
    val informationUrl: String? = null,
    val files: List<NyaaTorrentFileDto> = emptyList(),
    val comments: List<NyaaCommentDto> = emptyList()
)

/**
 * Search page wrapper with pagination details.
 */
data class NyaaSearchPageDto(
    val releases: List<NyaaReleaseDto>,
    val currentPage: Int,
    val hasNextPage: Boolean,
    val totalResultsEstimate: Long? = null
)
