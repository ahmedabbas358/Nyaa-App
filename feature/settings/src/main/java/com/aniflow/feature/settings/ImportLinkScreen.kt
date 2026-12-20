package com.aniflow.feature.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.torrent.MagnetBuilder
import com.aniflow.core.ui.components.BentoHeroCard
import com.aniflow.core.ui.components.TorrentClientDispatchModal
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.SuccessGreen
import com.aniflow.core.ui.util.TorrentClientBridge

private data class ParsedImportEntry(
    val title: String,
    val relayLink: String,
    val torrentUrl: String?,
    val nyaaViewUrl: String?,
    val kindLabel: String
)

private fun parseBatchImportLines(raw: String, activeBaseMirror: String): List<ParsedImportEntry> {
    val cleanMirror = activeBaseMirror.trimEnd('/')
    val lines = raw.lineSequence()
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

    return lines.mapIndexedNotNull { idx, line ->
        when {
            line.startsWith("magnet:?", ignoreCase = true) -> {
                val dn = runCatching {
                    val enc = Regex("""[?&]dn=([^&]+)""").find(line)?.groupValues?.getOrNull(1)
                    enc?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                }.getOrNull() ?: "Magnet #${idx + 1}"
                ParsedImportEntry(dn, line, null, null, "Magnet URI")
            }
            line.matches(Regex("""^[a-fA-F0-9]{40}$""")) -> {
                val magnet = MagnetBuilder.buildEnrichedMagnet(line.lowercase(), "Hash_${line.take(8)}")
                ParsedImportEntry("Hash ${line.take(8)}", magnet, null, null, "InfoHash -> Magnet")
            }
            line.contains("nyaa.", ignoreCase = true) && line.contains("/view/", ignoreCase = true) -> {
                val id = line.substringAfter("/view/").substringBefore("?").substringBefore("/").trim()
                val baseOrigin = runCatching {
                    val u = java.net.URI(line)
                    "${u.scheme ?: "https"}://${u.host}"
                }.getOrNull() ?: cleanMirror
                val torrent = id.takeIf { it.isNotBlank() }?.let { "$baseOrigin/download/$it.torrent" }
                if (torrent != null) {
                    ParsedImportEntry("Nyaa #$id", torrent, torrent, line, "Nyaa Page -> .torrent")
                } else null
            }
            line.endsWith(".torrent", ignoreCase = true) || line.contains("/download/", ignoreCase = true) -> {
                val name = line.substringAfterLast("/").substringBefore(".torrent").ifBlank { "Torrent #${idx + 1}" }
                ParsedImportEntry(name, line, line, null, "Torrent URL")
            }
            line.startsWith("http://", ignoreCase = true) || line.startsWith("https://", ignoreCase = true) -> {
                ParsedImportEntry("URL #${idx + 1}", line, null, line, "Web / Direct URL")
            }
            else -> null
        }
    }
}

/**
 * ImportLinkScreen — Multi-Link Batch Import & Relay Broker.
 * Supports multi-line paste of magnets, `.torrent` URLs, `nyaa.si/view/<id>`, and 40-char hex InfoHashes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportLinkScreen(
    initialLink: String = "",
    onBack: () -> Unit = {},
    onAddToQueue: (link: String) -> Unit = {},
    onAddBatchToQueue: ((links: List<String>) -> Unit)? = null,
    onOpenPortal: ((url: String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val brokerSettings by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val colors = AniFlowTheme.colors
    var linkInput by remember(initialLink) { mutableStateOf(initialLink) }
    var showDispatchModal by remember { mutableStateOf(false) }

    val parsedEntries = remember(linkInput, brokerSettings.nyaaMirrorUrl) {
        parseBatchImportLines(linkInput, brokerSettings.nyaaMirrorUrl)
    }
    val firstNyaaViewUrl = parsedEntries.firstNotNullOfOrNull { it.nyaaViewUrl }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("Multi-Link Batch Import", style = AppTypography.Title, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        containerColor = colors.background,
        modifier = modifier
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .padding(AppSpacing.md)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md)
        ) {
            BentoHeroCard(
                eyebrow = "BATCH PASTE RELAY",
                title = if (parsedEntries.isEmpty()) "Paste 1 or 100 links at once" else "${parsedEntries.size} link${if (parsedEntries.size == 1) "" else "s"} ready",
                subtitle = "Supports magnet:? URIs, .torrent URLs, nyaa.si/view/... links, and 40-char hex hashes.",
                badgeText = "${parsedEntries.size} PARSED"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Links & InfoHashes",
                    style = AppTypography.Caption,
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = colors.primary,
                    shape = AppShapes.pill,
                    modifier = Modifier.clickable {
                        val clipText = clipboardManager.getText()?.text
                        if (!clipText.isNullOrBlank()) {
                            linkInput = clipText.trim()
                            Toast.makeText(context, "Pasted from clipboard", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Paste Clipboard", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = colors.onPrimary)
                    }
                }
            }

            OutlinedTextField(
                value = linkInput,
                onValueChange = { linkInput = it },
                label = { Text("Paste one or multiple lines below") },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, tint = colors.primary) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (linkInput.isNotBlank()) {
                            IconButton(onClick = { linkInput = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textMuted)
                            }
                        }
                        IconButton(onClick = {
                            val clipText = clipboardManager.getText()?.text
                            if (!clipText.isNullOrBlank()) {
                                linkInput = clipText.trim()
                                Toast.makeText(context, "Pasted from clipboard", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = colors.primary)
                        }
                    }
                },
                placeholder = { Text("magnet:?xt=urn:btih:...\nhttps://nyaa.si/view/...\n40-char-infohash", color = colors.textMuted) },
                minLines = 4,
                maxLines = 8,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (parsedEntries.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = colors.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Parsed Batch Preview (${parsedEntries.size})", style = AppTypography.Caption, color = SuccessGreen, fontWeight = FontWeight.Bold)
                        }
                        parsedEntries.take(8).forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(entry.title, fontSize = 12.sp, color = colors.textPrimary, maxLines = 1, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(8.dp))
                                Text(entry.kindLabel, fontSize = 10.sp, color = colors.primary)
                            }
                        }
                        if (parsedEntries.size > 8) {
                            Text("+${parsedEntries.size - 8} more items", fontSize = 11.sp, color = colors.textMuted)
                        }
                    }
                }

                // Utility row: Save .torrents / Portal / Copy
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val torrentItems = parsedEntries.mapNotNull { e -> e.torrentUrl?.let { e.title to it } }
                    if (torrentItems.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                TorrentClientBridge.batchDownloadTorrentFiles(context, torrentItems, "NyaaFlow_Import")
                            },
                            shape = AppShapes.pill,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save (${torrentItems.size})", fontSize = 11.sp)
                        }
                    }

                    if (firstNyaaViewUrl != null) {
                        OutlinedButton(
                            onClick = {
                                if (onOpenPortal != null) {
                                    onOpenPortal(firstNyaaViewUrl)
                                } else {
                                    TorrentClientBridge.openWebPage(context, firstNyaaViewUrl)
                                }
                            },
                            shape = AppShapes.pill,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Portal", fontSize = 11.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val allLinks = parsedEntries.joinToString("\n") { it.relayLink }
                            TorrentClientBridge.copyToClipboard(context, allLinks, "Copied ${parsedEntries.size} links")
                        },
                        shape = AppShapes.pill,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", fontSize = 11.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = false))

            // Primary Dual CTAs: Relay All + Stage All
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showDispatchModal = true },
                    enabled = parsedEntries.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                        disabledContainerColor = colors.surfaceVariant,
                        disabledContentColor = colors.textSecondary
                    ),
                    shape = AppShapes.pill,
                    modifier = Modifier.weight(1.25f).height(52.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Relay All (${parsedEntries.size})", fontWeight = FontWeight.ExtraBold)
                }

                Button(
                    onClick = {
                        val links = parsedEntries.map { it.relayLink }
                        if (links.isNotEmpty()) {
                            if (onAddBatchToQueue != null) {
                                onAddBatchToQueue(links)
                            } else {
                                links.forEach(onAddToQueue)
                            }
                        }
                    },
                    enabled = parsedEntries.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primarySubtle,
                        contentColor = colors.primary,
                        disabledContainerColor = colors.surfaceVariant,
                        disabledContentColor = colors.textSecondary
                    ),
                    shape = AppShapes.pill,
                    modifier = Modifier.weight(1f).height(52.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stage (${parsedEntries.size})", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (showDispatchModal && parsedEntries.isNotEmpty()) {
        TorrentClientDispatchModal(
            batchTitle = "Imported Batch (${parsedEntries.size})",
            items = parsedEntries.map { it.title to it.relayLink },
            torrentFallbackItems = parsedEntries.mapNotNull { e -> e.torrentUrl?.let { e.title to it } },
            onDismiss = { showDispatchModal = false }
        )
    }
}
