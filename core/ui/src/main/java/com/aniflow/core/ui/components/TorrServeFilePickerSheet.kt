package com.aniflow.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.torrent.TorrServeFileItem
import com.aniflow.core.common.torrent.TorrServeUrlBuilder
import com.aniflow.core.common.torrent.TorrentFileEpisodeMatcher
import com.aniflow.core.ui.R
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.RemoteServerRelay
import com.aniflow.core.ui.util.UiFormatters
import kotlinx.coroutines.launch

/**
 * Fetches torrent file entries from a user-configured TorrServe MatriX HTTP server and
 * hands back the exact HTTP stream URL to launch inside Media3VideoPlayerScreen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TorrServeFilePickerSheet(
    torrServeBaseUrl: String,
    magnetOrTorrentLink: String,
    releaseTitle: String,
    posterUrl: String? = null,
    onPlayStream: (streamUrl: String, title: String, episodeNumber: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = AniFlowTheme.colors
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var files by remember { mutableStateOf<List<TorrServeFileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val load: () -> Unit = {
        scope.launch {
            isLoading = true
            errorMsg = null
            val res = RemoteServerRelay.fetchTorrServeFiles(torrServeBaseUrl, magnetOrTorrentLink)
            if (res.isSuccess) {
                files = res.getOrDefault(emptyList()).filter { it.isVideo }.ifEmpty { res.getOrDefault(emptyList()) }
                if (files.isEmpty()) errorMsg = "No streamable files returned by TorrServe"
            } else {
                errorMsg = res.exceptionOrNull()?.message ?: "Could not reach TorrServe"
            }
            isLoading = false
        }
    }

    LaunchedEffect(torrServeBaseUrl, magnetOrTorrentLink) { load() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.torrserve_stream_btn),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = releaseTitle,
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = load) {
                    Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = colors.primary)
                }
            }

            when {
                isLoading -> {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth().height(120.dp)) {
                        CircularProgressIndicator(color = colors.primary)
                    }
                }
                errorMsg != null -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text(errorMsg.orEmpty(), color = colors.error, fontSize = 12.sp)
                        TextButton(
                            onClick = {
                                val fallbackStream = TorrServeUrlBuilder.buildStreamUrl(
                                    baseUrl = torrServeBaseUrl,
                                    link = magnetOrTorrentLink,
                                    fileIndex1Based = 1,
                                    fileName = "$releaseTitle.mkv",
                                    title = releaseTitle,
                                    posterUrl = posterUrl
                                )
                                val ep = TorrentFileEpisodeMatcher.parseFilename(releaseTitle).episodeNumber ?: 1
                                onPlayStream(fallbackStream, releaseTitle, ep)
                                onDismiss()
                            }
                        ) { Text("Try direct stream (file #1)", color = colors.primary, fontWeight = FontWeight.Bold) }
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    ) {
                        items(files, key = { it.id }) { file ->
                            val epNum = TorrentFileEpisodeMatcher.parseFilename(file.fileName).episodeNumber ?: file.id
                            Surface(
                                color = colors.surface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val streamUrl = TorrServeUrlBuilder.buildStreamUrl(
                                            baseUrl = torrServeBaseUrl,
                                            link = magnetOrTorrentLink,
                                            fileIndex1Based = file.id,
                                            fileName = file.fileName,
                                            title = releaseTitle,
                                            posterUrl = posterUrl
                                        )
                                        onPlayStream(streamUrl, file.fileName, epNum)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.fileName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "EP $epNum • ${UiFormatters.formatBytes(file.sizeBytes)}",
                                            fontSize = 10.sp,
                                            color = colors.textMuted
                                        )
                                    }
                                    Spacer(Modifier.width(4.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
