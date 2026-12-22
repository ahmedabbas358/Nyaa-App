package com.aniflow.core.common.platform

import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.MalAnimeDetail
import com.aniflow.core.common.anime.MalListEntry
import com.aniflow.core.common.anime.MalLocalEntrySnapshot
import com.aniflow.core.common.anime.MalSyncDirection
import com.aniflow.core.common.anime.MalSyncResult
import com.aniflow.core.common.anime.NyaaCategorySpec
import com.aniflow.core.common.anime.UnifiedAnimeIdentity
import com.aniflow.core.common.torrent.RemoteFilePriority
import com.aniflow.core.common.torrent.RemoteTorrentFile
import com.aniflow.core.common.torrent.RemoteTorrentItem

/**
 * Describes honest runtime capabilities and known upstream constraints of an indexer provider
 * (e.g., Nyaa RSS is capped to the first page and lacks full multi-page/sort parity with HTML).
 */
data class IndexerCapabilityReport(
    val providerId: String,
    val displayName: String,
    val supportsRss: Boolean,
    val supportsHtmlSearch: Boolean,
    val supportsPagination: Boolean,
    val supportsServerSideSort: Boolean,
    val supportsDetailsInspection: Boolean,
    val maxRssItemsPerQuery: Int? = 75,
    val limitationNotes: List<String> = emptyList()
)

data class IndexerReleaseSummary(
    val releaseId: String,
    val providerId: String,
    val title: String,
    val categoryCode: String,
    val infoHash: String? = null,
    val sizeBytes: Long? = null,
    val seeders: Int = 0,
    val leechers: Int = 0,
    val completedDownloads: Int = 0,
    val publishedAtEpochMs: Long? = null,
    val uploader: String? = null,
    val isTrusted: Boolean = false,
    val isRemake: Boolean = false,
    val detailsUrl: String? = null,
    val magnetUri: String? = null,
    val torrentUrl: String? = null,
    val legalStatusNote: String = "Indexed metadata only; verify authorization before downloading."
)

/**
 * Pluggable metadata catalog adapter (e.g., MyAnimeList API v2, AniList, Jikan).
 * Replacing or adding catalogs does not require rewriting matching, downloads, or UI layers.
 */
interface CatalogProvider {
    val providerId: String
    val displayName: String
    suspend fun searchAnime(query: String, limit: Int = 25, offset: Int = 0): Result<List<AnimeCatalogItem>>
    suspend fun getAnimeDetail(externalId: Int): Result<MalAnimeDetail>
    suspend fun toUnifiedIdentity(externalId: Int): Result<UnifiedAnimeIdentity>
}

/**
 * Pluggable release indexer adapter (e.g., Nyaa RSS/HTML, future authorized indexers).
 */
interface IndexerProvider {
    val providerId: String
    val capabilities: IndexerCapabilityReport
    fun getCategories(): List<NyaaCategorySpec>
    suspend fun searchReleases(
        query: String,
        categoryCode: String = "1_2",
        filterMode: String = "0",
        sortBy: String = "seeders",
        descending: Boolean = true,
        page: Int = 1,
        uploader: String? = null
    ): Result<List<IndexerReleaseSummary>>
}

/**
 * Pluggable remote/companion BitTorrent engine adapter (e.g., qBittorrent WebUI v2, Aria2 JSON-RPC).
 * Decouples UI, matching, and scheduling cleanly from concrete download engines.
 */
interface RemoteTorrentAdapter {
    val engineId: String
    val displayName: String
    suspend fun testConnection(): Result<String>
    suspend fun listTasks(): Result<List<RemoteTorrentItem>>
    suspend fun listFiles(taskId: String): Result<List<RemoteTorrentFile>>
    suspend fun addTorrent(
        title: String,
        uriOrMagnet: String,
        category: String? = null,
        savePath: String? = null,
        sequential: Boolean = false
    ): Result<Unit>
    suspend fun pause(taskId: String): Result<Unit>
    suspend fun resume(taskId: String): Result<Unit>
    suspend fun recheck(taskId: String): Result<Unit>
    suspend fun remove(taskId: String, deleteFiles: Boolean): Result<Unit>
    suspend fun setFilePriority(taskId: String, fileIndex: Int, priority: RemoteFilePriority): Result<Unit>
}

/**
 * Pluggable local media library provider abstraction.
 */
interface MediaLibraryProvider {
    suspend fun scanIncremental(forceFull: Boolean = false): Result<Int>
    suspend fun countIndexedVideos(): Int
    suspend fun getAvailableBytes(path: String): Long
}

/**
 * Pluggable user-list synchronization provider (e.g., MyAnimeList API v2).
 */
interface SyncProvider {
    val providerId: String
    fun isAuthenticated(): Boolean
    suspend fun pullList(): Result<List<MalListEntry>>
    suspend fun pushEntry(entry: MalLocalEntrySnapshot): Result<Unit>
    suspend fun deleteEntry(externalId: Int, userConfirmed: Boolean): Result<Unit>
    suspend fun sync(direction: MalSyncDirection): Result<MalSyncResult>
}
