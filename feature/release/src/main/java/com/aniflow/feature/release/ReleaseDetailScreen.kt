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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlaylistAdd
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
import com.aniflow.core.ui.components.AniErrorState
import com.aniflow.core.ui.components.NyaaTrustBadge
import com.aniflow.core.ui.components.QualityBadge
import com.aniflow.core.ui.components.TorrentClientDispatchModal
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
import com.aniflow.core.ui.settings.AppBrokerPreferences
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
                    ?.let { "https://nyaa.si/download/$it.torrent" }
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
    val activeBaseMirror = brokerSettings.nyaaMirrorUrl.trimEnd('/')
    val scope = rememberCoroutineScope()

    var showClientDispatchModal by remember { mutableStateOf(false) }
    var isInspectingTorrent by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }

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
    val torrentUrl = torrentSource?.torrentUrl?.rawValue
        ?: validNumericId?.let { "$activeBaseMirror/download/$it.torrent" }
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
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { onOpenPortal(detailsWebUrl) }) {
                        Icon(Icons.Default.Public, contentDescription = "Open in Live Portal", tint = SoftLavender)
                    }
                    IconButton(onClick = { viewModel.refreshDetails() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = colors.textPrimary)
                    }
                    IconButton(onClick = { viewModel.toggleFavorite() }) {
                        Icon(
                            imageVector = if (state.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (state.isFavorite) ErrorRose else colors.textPrimary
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
                        CircularProgressIndicator(color = AcidLime)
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

                        // 1. Trust / Category Badges + Release Title + Clickable Uploader
                        NyaaTrustBadge(
                            isTrusted = isTrusted,
                            isRemake = isRemake,
                            isBatch = release.isBatch
                        )

                        Text(
                            text = release.title,
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            release.categoryName?.let { cat ->
                                QualityBadge(text = cat, color = VibrantLavender)
                            }
                            release.technical.resolution?.let { QualityBadge(text = it.displayName, color = Badge1080p) }
                            release.technical.videoCodec?.let { QualityBadge(text = it.displayName, color = BadgeHevc) }
                            release.uploader?.let { uploader ->
                                Surface(
                                    color = SoftOrchid,
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable { onUploaderClick(uploader.name) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "${uploader.name} →",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = InkOnAccent
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Electric Acid-Lime Swarm Bento Card
                        Surface(
                            color = AcidLime,
                            shape = RoundedCornerShape(26.dp),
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
                                        color = InkOnAccent.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                TorrentClientBridge.copyToClipboard(context, infoHashHex, "InfoHash copied")
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "HASH: $infoHashHex",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.sp,
                                                color = InkOnAccent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy hash", tint = InkOnAccent, modifier = Modifier.size(13.dp))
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
                                colors = ButtonDefaults.buttonColors(containerColor = AcidLime, contentColor = InkOnAccent),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.Launch, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Send to App", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = InkOnAccent)
                            }

                            Button(
                                onClick = { viewModel.downloadRelease() },
                                colors = ButtonDefaults.buttonColors(containerColor = SoftLavender, contentColor = InkOnAccent),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = InkOnAccent, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stage Queue", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = InkOnAccent)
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
                                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                                border = BorderStroke(1.dp, DarkCardBorder),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Description, contentDescription = null, tint = SoftLavender, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Description & Links", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                                    }
                                    if (!infoUrl.isNullOrBlank()) {
                                        Surface(
                                            color = DarkSurfaceVariant,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                TorrentClientBridge.openWebPage(context, infoUrl)
                                            }
                                        ) {
                                            Text(
                                                text = "Information: $infoUrl",
                                                color = AcidLime,
                                                fontSize = 12.sp,
                                                modifier = Modifier.padding(10.dp),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (!description.isNullOrBlank()) {
                                        Text(
                                            text = description.take(2000),
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Torrent File List Card (+ on-demand .torrent bencode inspect)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = DarkSurface),
                            border = BorderStroke(1.dp, DarkCardBorder),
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
                                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = AcidLime, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Files (${fileItems.size})",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                    }
                                    if (!torrentUrl.isNullOrBlank() && fileItems.isEmpty()) {
                                        Surface(
                                            color = SoftLavender,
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
                                                color = InkOnAccent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                inspectError?.let { err ->
                                    Text(err, color = ErrorRose, fontSize = 11.sp)
                                }

                                if (fileItems.isEmpty() && !isInspectingTorrent) {
                                    Text(
                                        text = "Tap Refresh or Inspect .torrent to list payload files before relaying.",
                                        fontSize = 12.sp,
                                        color = TextMuted
                                    )
                                } else {
                                    fileItems.take(60).forEach { file ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(DarkSurfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = file.path,
                                                fontSize = 11.sp,
                                                color = TextPrimary,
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
                                                    color = AcidLime,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    if (fileItems.size > 60) {
                                        Text("+${fileItems.size - 60} more files", fontSize = 11.sp, color = TextMuted)
                                    }
                                }
                            }
                        }

                        // 6. Community Comments Card
                        if (comments.isNotEmpty() || release.commentsCount > 0) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                                border = BorderStroke(1.dp, DarkCardBorder),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Forum, contentDescription = null, tint = SoftOrchid, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Comments (${maxOf(comments.size, release.commentsCount)})",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                    }
                                    comments.take(25).forEach { c ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(DarkSurfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                                .padding(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(c.author, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SoftLavender)
                                                c.dateText?.let {
                                                    Text(it, fontSize = 10.sp, color = TextMuted)
                                                }
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(c.text, fontSize = 12.sp, color = TextPrimary)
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(color = PillActiveWhite, shape = RoundedCornerShape(50)) {
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = InkOnAccent,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            fontFamily = FontFamily.Monospace,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = InkOnAccent
        )
    }
}
