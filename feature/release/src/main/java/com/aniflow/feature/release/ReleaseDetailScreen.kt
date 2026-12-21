package com.aniflow.feature.release

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniflow.core.common.result.AniFlowResult
import com.aniflow.core.common.util.AnimeTitleCleaner
import com.aniflow.core.ui.components.AniErrorState
import com.aniflow.core.ui.components.AnimePosterImage
import com.aniflow.core.ui.components.NyaaTrustBadge
import com.aniflow.core.ui.components.QualityBadge
import com.aniflow.core.ui.components.ScreenshotGalleryRow
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.util.AnimeArtworkMetadata
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.Badge1080p
import com.aniflow.core.ui.theme.BadgeHevc
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.DarkSurfaceVariant
import com.aniflow.core.ui.theme.ErrorRose
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.PillActiveWhite
import com.aniflow.core.ui.theme.PrimaryIndigo
import com.aniflow.core.ui.theme.SoftLavender
import com.aniflow.core.ui.theme.SoftOrchid
import com.aniflow.core.ui.theme.SuccessGreen
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary
import com.aniflow.core.ui.theme.TextSecondary
import com.aniflow.core.ui.theme.VibrantLavender
import android.widget.Toast
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.settings.SavedFavoriteRelease
import com.aniflow.core.ui.settings.UserCollectionsStore
import com.aniflow.core.ui.util.TorrentClientBridge
import com.aniflow.core.ui.util.UiFormatters
import com.aniflow.domain.identity.ReleaseId
import com.aniflow.domain.model.aggregate.release.Release
import com.aniflow.domain.model.aggregate.release.ReleaseSource
import com.aniflow.domain.repository.ReleaseRepository
import com.aniflow.domain.usecase.GetReleaseDetailsUseCase
import com.aniflow.domain.usecase.QueueDownloadUseCase
import com.aniflow.domain.usecase.ReleaseDetailComment
import com.aniflow.domain.usecase.ReleaseDetailFile
import com.aniflow.domain.usecase.ReleaseDetailSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Release Detail UI State (Multi-Download Broker + Enriched Nyaa View Snapshot).
 */
data class ReleaseDetailUiState(
    val release: Release? = null,
    val snapshot: ReleaseDetailSnapshot? = null,
    val inspectedFiles: List<ReleaseDetailFile> = emptyList(),
    val isLoading: Boolean = false,
    val isFavorite: Boolean = false,
    val error: String? = null,
    val toastMessage: String? = null
)

/**
 * ViewModel managing enriched Nyaa release details retrieval & Relay staging.
 */
class ReleaseDetailViewModel(
    private val releaseRepository: ReleaseRepository,
    private val queueDownloadUseCase: QueueDownloadUseCase,
    private val releaseId: String,
    private val getReleaseDetailsUseCase: GetReleaseDetailsUseCase? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReleaseDetailUiState(isLoading = true))
    val uiState: StateFlow<ReleaseDetailUiState> = _uiState.asStateFlow()

    init {
        loadRelease(forceRefresh = false)
    }

    fun loadRelease(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)

            if (getReleaseDetailsUseCase != null) {
                when (val result = getReleaseDetailsUseCase.fetchEnriched(ReleaseId(releaseId), forceRefresh)) {
                    is AniFlowResult.Success -> {
                        _uiState.value = _uiState.value.copy(
                            release = result.data.release,
                            snapshot = result.data,
                            isLoading = false,
                            error = null
                        )
                    }
                    is AniFlowResult.Error -> {
                        val fallback = releaseRepository.getById(ReleaseId(releaseId))
                        _uiState.value = _uiState.value.copy(
                            release = fallback,
                            isLoading = false,
                            error = if (fallback == null) result.message else null
                        )
                    }
                    is AniFlowResult.Loading -> {
                        _uiState.value = _uiState.value.copy(isLoading = true)
                    }
                }
            } else {
                val r = releaseRepository.getById(ReleaseId(releaseId))
                _uiState.value = _uiState.value.copy(
                    release = r,
                    snapshot = r?.let { ReleaseDetailSnapshot(release = it) },
                    isLoading = false,
                    error = if (r == null) "Release not found" else null
                )
            }
        }
    }

    fun refreshDetails() {
        loadRelease(forceRefresh = true)
    }

    fun toggleFavorite() {
        _uiState.value = _uiState.value.copy(isFavorite = !_uiState.value.isFavorite)
    }

    fun setInspectedFiles(files: List<ReleaseDetailFile>) {
        _uiState.value = _uiState.value.copy(inspectedFiles = files)
    }

    fun downloadRelease() {
        val rel = _uiState.value.release ?: return
        viewModelScope.launch {
            val t = rel.source as? ReleaseSource.Torrent
            val cleanNumericId = (rel.providerReleaseId ?: rel.identity.providerReleaseId ?: rel.id.value)
                .removePrefix("rel-").removePrefix("rel_nyaa_").trim()
            val safeTorrentUrl = t?.torrentUrl?.rawValue
                ?: cleanNumericId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                    ?.let { "/download/$it.torrent" }
            val link = t?.magnetUri?.rawValue ?: safeTorrentUrl
            if (!link.isNullOrBlank()) {
                queueDownloadUseCase.queueFromLink(
                    link = link,
                    customTitle = rel.title,
                    releaseId = rel.id.value,
                    destinationFolder = "Relay/${rel.uploader?.name ?: "Nyaa"}"
                )
                _uiState.value = _uiState.value.copy(toastMessage = "Added to Relay Queue")
            } else {
                queueDownloadUseCase(rel, "Relay/${rel.animeIdentity?.rawTitle ?: rel.title}")
                _uiState.value = _uiState.value.copy(toastMessage = "Added to Relay Queue")
            }
        }
    }

    fun clearToast() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }
}

/**
 * ReleaseDetailScreen — NyaaFlow Multi-Download Broker Inspector.
 * Shows Trust/Remake status, clickable Uploader, Swarm Bento metrics,
 * InfoHash, Description, Torrent File Tree (+ on-demand bencode inspect), Comments,
 * and instant Relay / Queue / .torrent / Live Nyaa Portal actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseDetailScreen(
    viewModel: ReleaseDetailViewModel,
    onBack: () -> Unit,
    onUploaderClick: (String) -> Unit = {},
    onOpenPortal: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val release = state.release
    val snapshot = state.snapshot
    val colors = AniFlowTheme.colors
    val context = LocalContext.current
    val brokerSettings by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val collectionsStore = remember { UserCollectionsStore.getInstance(context) }
    val collectionsState by collectionsStore.state.collectAsState()
    val activeBaseMirror = brokerSettings.nyaaMirrorUrl.trimEnd('/')
    val scope = rememberCoroutineScope()
    val isPersistedFavorite = release != null && collectionsState.favoriteReleases.any { it.releaseId == release.id.value }

    var showClientDispatchModal by remember { mutableStateOf(false) }
    var isInspectingTorrent by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var malMetadata by remember(release?.id?.value) { mutableStateOf<AnimeArtworkMetadata?>(null) }

    val cleanNumericId = remember(release, snapshot) {
        val raw = release?.providerReleaseId
            ?: release?.identity?.providerReleaseId
            ?: release?.id?.value
            ?: ""
        raw.removePrefix("rel-").removePrefix("rel_nyaa_").trim()
    }
    val validNumericId = cleanNumericId.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
    val torrentSource = release?.source as? ReleaseSource.Torrent
    val magnetUri = torrentSource?.magnetUri?.rawValue
    val torrentUrl = remember(torrentSource, validNumericId, activeBaseMirror, context) {
        TorrentClientBridge.resolveTorrentUrlOrNull(context, torrentSource?.torrentUrl?.rawValue)
            ?: validNumericId?.let { "$activeBaseMirror/download/$it.torrent" }
    }
    val detailsWebUrl = snapshot?.detailsUrl
        ?: release?.identity?.canonicalSourceUrl
        ?: validNumericId?.let { "$activeBaseMirror/view/$it" }
        ?: brokerSettings.nyaaMirrorUrl

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = validNumericId?.let { "Release #$it" } ?: "Release Inspector",
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenPortal(detailsWebUrl) }) {
                        Icon(Icons.Default.Public, contentDescription = "Open in Live Portal", tint = colors.primary)
                    }
                    IconButton(onClick = { viewModel.refreshDetails() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.textPrimary)
                    }
                    IconButton(
                        onClick = {
                            if (release != null) {
                                val added = collectionsStore.toggleFavoriteRelease(
                                    SavedFavoriteRelease(
                                        releaseId = release.id.value,
                                        title = release.title,
                                        animeTitle = release.animeIdentity?.rawTitle ?: release.title,
                                        uploader = release.uploader?.name ?: "Nyaa",
                                        resolution = release.technical.resolution?.displayName ?: "Unknown",
                                        sizeFormatted = release.availability.size?.bytes?.let { UiFormatters.formatBytes(it) } ?: "Unknown",
                                        magnetUrl = magnetUri,
                                        torrentUrl = torrentUrl
                                    )
                                )
                                Toast.makeText(
                                    context,
                                    if (added) "Added to Favorites" else "Removed from Favorites",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                viewModel.toggleFavorite()
                            }
                        }
                    ) {
                        Icon(
                            imageVector = if (isPersistedFavorite || state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isPersistedFavorite || state.isFavorite) ErrorRose else colors.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                state.isLoading && release == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                }
                state.error != null && release == null -> {
                    AniErrorState(
                        title = "Could not load release",
                        reason = state.error.orEmpty(),
                        onRetry = { viewModel.refreshDetails() },
                        secondaryActionText = "Open Live Portal",
                        onSecondaryAction = { onOpenPortal(detailsWebUrl) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                release != null -> {
                    val isTrusted = snapshot?.isTrusted == true || release.isTrusted
                    val isRemake = snapshot?.isRemake == true || release.isRemake
                    val description = snapshot?.description?.takeIf { it.isNotBlank() } ?: release.description
                    val infoUrl = snapshot?.informationUrl?.takeIf { it.isNotBlank() } ?: release.informationUrl
                    val fileItems = when {
                        state.inspectedFiles.isNotEmpty() -> state.inspectedFiles
                        snapshot?.files?.isNotEmpty() == true -> snapshot.files
                        release.files.isNotEmpty() -> release.files.map {
                            ReleaseDetailFile(it.path, it.sizeDisplay, it.sizeBytes)
                        }
                        else -> emptyList()
                    }
                    val comments: List<ReleaseDetailComment> = when {
                        snapshot?.comments?.isNotEmpty() == true -> snapshot.comments
                        release.comments.isNotEmpty() -> release.comments.map {
                            ReleaseDetailComment(it.author, it.timestampDisplay, it.text)
                        }
                        else -> emptyList()
                    }
                    val infoHashHex = snapshot?.infoHash
                        ?: torrentSource?.infoHash?.hexString
                            ?.takeIf { it != "0000000000000000000000000000000000000000" }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Spacer(Modifier.height(2.dp))

                        // 1. Anime Poster + Title + Badges + Clickable Uploader
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AnimePosterImage(
                                rawTitle = release.title,
                                descriptionHint = description ?: infoUrl,
                                cornerRadius = 18.dp,
                                allowTapToZoom = true,
                                highRes = true,
                                onMetadataLoaded = { malMetadata = it },
                                modifier = Modifier
                                    .width(104.dp)
                                    .aspectRatio(2f / 3f)
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                NyaaTrustBadge(
                                    isTrusted = isTrusted,
                                    isRemake = isRemake,
                                    isBatch = release.isBatch
                                )

                                Text(
                                    text = release.title,
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.textPrimary,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    release.categoryName?.let { cat ->
                                        QualityBadge(text = cat, color = colors.primary)
                                    }
                                    release.technical.resolution?.let { QualityBadge(text = it.displayName, color = colors.success) }
                                }

                                release.uploader?.let { uploader ->
                                    val isPinned = collectionsState.pinnedUploaders.any {
                                        it.equals(uploader.name, ignoreCase = true)
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = colors.primarySubtle,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.clickable { onUploaderClick(uploader.name) }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.Person, contentDescription = null, tint = colors.primary, modifier = Modifier.size(13.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "${uploader.name} →",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = colors.primary
                                                )
                                            }
                                        }
                                        Surface(
                                            color = if (isPinned) colors.primary else colors.surfaceVariant,
                                            shape = RoundedCornerShape(50),
                                            border = if (isPinned) null else BorderStroke(1.dp, colors.border),
                                            modifier = Modifier.clickable {
                                                val pinned = collectionsStore.togglePinnedUploader(uploader.name)
                                                Toast.makeText(
                                                    context,
                                                    if (pinned) "Pinned ${uploader.name}" else "Unpinned ${uploader.name}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        ) {
                                            Text(
                                                text = if (isPinned) "✓ Pinned" else "+ Pin",
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isPinned) colors.onPrimary else colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Optional MAL Metadata Strip when resolved
                        malMetadata?.let { mal ->
                            if (!mal.synopsis.isNullOrBlank() || mal.score != null || mal.genres.isNotEmpty()) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                                    border = BorderStroke(1.dp, colors.border),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = mal.title.ifBlank { "MyAnimeList Match" },
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            val malUrl = mal.malUrl
                                            if (!malUrl.isNullOrBlank()) {
                                                Text(
                                                    text = "MAL ↗",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.primary,
                                                    modifier = Modifier.clickable {
                                                        GitHubUpdateChecker.openExternalUrl(context, malUrl)
                                                    }
                                                )
                                            }
                                        }
                                        val facts = listOfNotNull(
                                            mal.score?.let { "★ %.1f".format(it) },
                                            mal.episodes?.let { "$it eps" },
                                            mal.year?.toString(),
                                            mal.status
                                        ).joinToString(" • ")
                                        if (facts.isNotBlank()) {
                                            Text(text = facts, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                                        }
                                        val synopsis = mal.synopsis
                                        if (!synopsis.isNullOrBlank()) {
                                            Text(
                                                text = synopsis,
                                                fontSize = 11.5.sp,
                                                lineHeight = 16.sp,
                                                color = colors.textSecondary,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 2. Theme-Adaptive Swarm Bento Card
                        Surface(
                            color = colors.heroSurface,
                            shape = RoundedCornerShape(26.dp),
                            border = if (colors.isDark) null else BorderStroke(1.dp, colors.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    SwarmStatCell(
                                        label = "SIZE",
                                        value = release.availability.size?.bytes?.let { UiFormatters.formatBytes(it) } ?: "Unknown"
                                    )
                                    SwarmStatCell(
                                        label = "SEEDERS",
                                        value = "${release.availability.seeders ?: 0}"
                                    )
                                    SwarmStatCell(
                                        label = "LEECHERS",
                                        value = "${release.availability.leechers ?: 0}"
                                    )
                                    SwarmStatCell(
                                        label = "COMPLETED",
                                        value = "${release.availability.completedDownloads ?: 0}"
                                    )
                                }

                                if (!infoHashHex.isNullOrBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        color = colors.heroOnSurface.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                TorrentClientBridge.copyToClipboard(context, infoHashHex, label = "InfoHash", toastMessage = "InfoHash copied")
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "HASH: ${com.aniflow.core.ui.util.BidiFormatter.formatHash(infoHashHex)}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = colors.heroOnSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy hash", tint = colors.heroOnSurface, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Broker Dispatch CTAs (Primary: Send to External App + Add to Relay Queue)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showClientDispatchModal = true },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send to App", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                            }

                            Button(
                                onClick = { viewModel.downloadRelease() },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primarySubtle, contentColor = colors.primary),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = colors.primary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stage Queue", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val copyTarget = magnetUri ?: infoHashHex?.let { "magnet:?xt=urn:btih:$it" } ?: detailsWebUrl
                                    TorrentClientBridge.copyToClipboard(context, copyTarget)
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (!magnetUri.isNullOrBlank()) "Copy Magnet" else "Copy Link", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    if (!torrentUrl.isNullOrBlank()) {
                                        TorrentClientBridge.downloadTorrentFileDirectly(context, torrentUrl, release.title)
                                    }
                                },
                                enabled = !torrentUrl.isNullOrBlank(),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Save .torrent", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = { onOpenPortal(detailsWebUrl) },
                                modifier = Modifier.weight(0.95f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Portal", fontSize = 12.sp)
                            }
                        }

                        state.toastMessage?.let { toast ->
                            Surface(
                                color = SuccessGreen.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth().clickable { viewModel.clearToast() }
                            ) {
                                Text(
                                    text = "$toast (tap to dismiss)",
                                    color = SuccessGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }

                        // 4. Information Link & Description Card
                        if (!description.isNullOrBlank() || !infoUrl.isNullOrBlank()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = colors.surface),
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Description, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Description & Links", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                    }
                                    if (!infoUrl.isNullOrBlank()) {
                                        Surface(
                                            color = colors.surfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                TorrentClientBridge.openWebPage(context, infoUrl)
                                            }
                                        ) {
                                            Text(
                                                text = "Information: $infoUrl",
                                                color = colors.primary,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(10.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (!description.isNullOrBlank()) {
                                        val previewImages = remember(description) {
                                            AnimeTitleCleaner.extractAllImageUrls(description)
                                        }
                                        if (previewImages.isNotEmpty()) {
                                            ScreenshotGalleryRow(
                                                imageUrls = previewImages,
                                                title = release.title
                                            )
                                        }
                                        Text(
                                            text = description.take(2000),
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Torrent File List Card (+ on-demand .torrent bencode inspect)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = colors.surface),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Files (${fileItems.size})",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                    if (!torrentUrl.isNullOrBlank() && fileItems.isEmpty()) {
                                        Surface(
                                            color = colors.primarySubtle,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier.clickable(enabled = !isInspectingTorrent) {
                                                isInspectingTorrent = true
                                                inspectError = null
                                                scope.launch {
                                                    val parsed = withContext(Dispatchers.IO) {
                                                        TorrentClientBridge.fetchTorrentBytesVerified(context, torrentUrl)
                                                    }
                                                    isInspectingTorrent = false
                                                    if (parsed != null) {
                                                        viewModel.setInspectedFiles(
                                                            parsed.second.files.map { f ->
                                                                ReleaseDetailFile(
                                                                    path = f.path,
                                                                    sizeDisplay = UiFormatters.formatBytes(f.lengthBytes),
                                                                    sizeBytes = f.lengthBytes
                                                                )
                                                            }
                                                        )
                                                    } else {
                                                        inspectError = "Could not inspect .torrent (try Live Portal if challenged)"
                                                    }
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = if (isInspectingTorrent) "Inspecting…" else "Inspect .torrent",
                                                color = colors.primary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                inspectError?.let { err ->
                                    Text(err, color = colors.error, fontSize = 11.sp)
                                }

                                if (fileItems.isEmpty() && !isInspectingTorrent) {
                                    Text(
                                        text = "Tap Refresh or Inspect .torrent to list payload files before relaying.",
                                        fontSize = 12.sp,
                                        color = colors.textMuted
                                    )
                                } else {
                                    fileItems.take(60).forEach { file ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(colors.surfaceVariant.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = file.path,
                                                fontSize = 11.sp,
                                                color = colors.textPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            val sizeLabel = file.sizeDisplay
                                                ?: file.sizeBytes?.takeIf { it > 0 }?.let { UiFormatters.formatBytes(it) }
                                            if (!sizeLabel.isNullOrBlank()) {
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = sizeLabel,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.sp,
                                                    color = colors.primary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    if (fileItems.size > 60) {
                                        Text("+${fileItems.size - 60} more files", fontSize = 11.sp, color = colors.textMuted)
                                    }
                                }
                            }
                        }

                        // 6. Community Comments Card
                        if (comments.isNotEmpty() || release.commentsCount > 0) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = colors.surface),
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Forum, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Comments (${maxOf(comments.size, release.commentsCount)})",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                    comments.take(25).forEach { c ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(colors.surfaceVariant.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                                .padding(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(c.author, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                                c.dateText?.let {
                                                    Text(it, fontSize = 10.sp, color = colors.textMuted)
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(c.text, fontSize = 12.sp, color = colors.textPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    if (showClientDispatchModal && release != null) {
        val uri = magnetUri ?: torrentUrl
        if (!uri.isNullOrBlank()) {
            TorrentClientDispatchModal(
                batchTitle = release.title,
                items = listOf(release.title to uri),
                torrentFallbackItems = torrentUrl?.let { listOf(release.title to it) } ?: emptyList(),
                onDismiss = { showClientDispatchModal = false }
            )
        }
    }
}

@Composable
private fun SwarmStatCell(label: String, value: String) {
    val colors = AniFlowTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(color = colors.heroPillSurface, shape = RoundedCornerShape(50)) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (colors.isDark) androidx.compose.ui.graphics.Color.White else colors.heroOnSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.heroOnSurface
        )
    }
}
