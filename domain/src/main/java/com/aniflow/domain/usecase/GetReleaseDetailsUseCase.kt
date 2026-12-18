package com.aniflow.domain.usecase

import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.common.result.ErrorType
import com.aniflow.domain.identity.ProviderId
import com.aniflow.domain.identity.ReleaseId
import com.aniflow.domain.model.aggregate.release.Release
import com.aniflow.domain.repository.ReleaseRepository

/**
 * Single file entry inside a torrent fetched from the release view page.
 */
data class ReleaseDetailFile(
    val path: String,
    val sizeDisplay: String? = null,
    val sizeBytes: Long? = null
)

/**
 * Community comment extracted from the release page.
 */
data class ReleaseDetailComment(
    val author: String,
    val dateText: String? = null,
    val text: String
)

/**
 * Full enriched snapshot for Release Detail screen (cached + live remote view).
 */
data class ReleaseDetailSnapshot(
    val release: Release,
    val files: List<ReleaseDetailFile> = emptyList(),
    val description: String? = null,
    val informationUrl: String? = null,
    val comments: List<ReleaseDetailComment> = emptyList(),
    val infoHash: String? = null,
    val detailsUrl: String? = null,
    val isTrusted: Boolean = false,
    val isRemake: Boolean = false
)

/**
 * Clean abstraction injected from `:app` so `:domain` stays free of provider/network dependencies.
 */
fun interface RemoteReleaseDetailFetcher {
    suspend fun fetch(providerReleaseId: String): AniFlowResult<ReleaseDetailSnapshot>
}

/**
 * Live + cache-backed Release Details retrieval UseCase.
 */
class GetReleaseDetailsUseCase(
    private val releaseRepository: ReleaseRepository,
    private val remoteFetcher: RemoteReleaseDetailFetcher? = null
) {

    suspend operator fun invoke(
        releaseId: ReleaseId,
        forceRefresh: Boolean = false
    ): AniFlowResult<Release> {
        return when (val enriched = fetchEnriched(releaseId, forceRefresh)) {
            is AniFlowResult.Success -> AniFlowResult.Success(enriched.data.release)
            is AniFlowResult.Error -> enriched
            is AniFlowResult.Loading -> enriched
        }
    }

    suspend fun fetchEnriched(
        releaseId: ReleaseId,
        forceRefresh: Boolean = false
    ): AniFlowResult<ReleaseDetailSnapshot> {
        val localRelease = findLocalRelease(releaseId)
        val cleanProviderId = extractProviderReleaseId(releaseId, localRelease)

        val needsEnrichment = localRelease == null ||
            (localRelease.description.isNullOrBlank() && localRelease.files.isEmpty())
        if ((forceRefresh || needsEnrichment) && remoteFetcher != null && !cleanProviderId.isNullOrBlank()) {
            when (val remoteResult = remoteFetcher.fetch(cleanProviderId)) {
                is AniFlowResult.Success -> {
                    val fetchedRelease = remoteResult.data.release
                    val mergedRelease = if (localRelease != null) {
                        fetchedRelease.copy(id = localRelease.id)
                    } else {
                        fetchedRelease
                    }
                    runCatching { releaseRepository.save(mergedRelease) }
                    return AniFlowResult.Success(remoteResult.data.copy(release = mergedRelease))
                }
                is AniFlowResult.Error -> {
                    if (localRelease != null) {
                        return AniFlowResult.Success(ReleaseDetailSnapshot(release = localRelease))
                    }
                    return remoteResult
                }
                is AniFlowResult.Loading -> Unit
            }
        }

        return if (localRelease != null) {
            AniFlowResult.Success(ReleaseDetailSnapshot(release = localRelease))
        } else {
            AniFlowResult.Error(
                error = ErrorType.DatabaseError("Release not found with ID: ${releaseId.value}"),
                message = "Release not found with ID: ${releaseId.value}"
            )
        }
    }

    private suspend fun findLocalRelease(releaseId: ReleaseId): Release? {
        val raw = releaseId.value.trim()
        val stripped = raw.removePrefix("rel-").removePrefix("rel_nyaa_")
        if (stripped.isNotBlank()) {
            releaseRepository.getByProviderId(ProviderId("nyaa"), stripped)?.let { return it }
        }
        val candidates = linkedSetOf(
            raw,
            stripped,
            "rel-$stripped",
            "rel_nyaa_$stripped"
        )
        for (candidate in candidates) {
            if (candidate.isBlank()) continue
            val found = releaseRepository.getById(ReleaseId(candidate))
            if (found != null) return found
        }
        return null
    }

    private fun extractProviderReleaseId(releaseId: ReleaseId, local: Release?): String? {
        local?.providerReleaseId?.takeIf { it.isNotBlank() }?.let { return it }
        local?.identity?.providerReleaseId?.takeIf { it.isNotBlank() }?.let { return it }
        val raw = releaseId.value.trim()
        val stripped = raw.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
        return if (stripped.all { it.isDigit() } && stripped.isNotEmpty()) stripped else null
    }
}
