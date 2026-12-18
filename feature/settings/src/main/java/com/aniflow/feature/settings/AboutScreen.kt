package com.aniflow.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniDataRow
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.theme.AcidLime
import com.aniflow.core.ui.theme.AppShapes
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.theme.DarkBackground
import com.aniflow.core.ui.theme.DarkCardBorder
import com.aniflow.core.ui.theme.DarkSurface
import com.aniflow.core.ui.theme.InkOnAccent
import com.aniflow.core.ui.theme.TextMuted
import com.aniflow.core.ui.theme.TextPrimary

/**
 * AboutScreen — NyaaFlow v2.0.0 Identity & Multi-Download Relay Architecture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("About NyaaFlow", style = AppTypography.Title, color = TextPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Navigate back", tint = TextPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        containerColor = DarkBackground,
        modifier = modifier
    ) { paddingValues ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = AppSpacing.md,
                end = AppSpacing.md,
                top = AppSpacing.sm,
                bottom = AppSpacing.xxxl
            ),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.xl)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(76.dp)
                            .background(AcidLime, shape = CircleShape)
                    ) {
                        Text(
                            text = "NF",
                            style = AppTypography.Display.copy(fontSize = 28.sp),
                            fontWeight = FontWeight.Black,
                            color = InkOnAccent
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        text = "NyaaFlow",
                        style = AppTypography.LargeTitle,
                        fontWeight = FontWeight.ExtraBold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Nyaa.si Multi-Download Relay Broker & Live Portal",
                        style = AppTypography.BodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Text(
                        text = "Version 2.2.0 (Build 220)",
                        style = AppTypography.Caption,
                        color = AcidLime,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item {
                Column {
                    AniSectionHeader(
                        title = "Broker Architecture",
                        subtitle = "Pure relay design — delegates transfers to dedicated downloaders"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.sm)) {
                            AniDataRow(property = "UI System", value = "Jetpack Compose Bento Obsidian")
                            AniDataRow(property = "External Relays", value = "1DM, ADM, FDM, Flud, LibreTorrent")
                            AniDataRow(property = "Server RPC", value = "Aria2 JSON-RPC & qBittorrent v2")
                            AniDataRow(property = "Live Portal", value = "Cookie-Synced WebView + JS Batch")
                            AniDataRow(property = "Metadata", value = "Pure Kotlin Bencode + OkHttp + DoH")
                            AniDataRow(property = "Local Store", value = "Room SQLite Cache & Queue")
                        }
                    }
                }
            }

            item {
                Column {
                    AniSectionHeader(
                        title = "Privacy & Open Standards",
                        subtitle = "Local-first, zero telemetry"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(22.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkCardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            AniSettingRow(
                                title = "No Internal P2P Bloat",
                                description = "All heavy torrent/HTTP transfers execute cleanly inside your chosen downloader app or remote NAS",
                                icon = Icons.Default.PrivacyTip
                            )
                            AniSettingRow(
                                title = "Open Source Licenses",
                                description = "Apache 2.0 & MIT libraries (OkHttp, Jsoup, Room, Compose)",
                                icon = Icons.Default.Code
                            )
                            AniSettingRow(
                                title = "Zero Telemetry",
                                description = "No analytics SDKs, ads, or external tracking",
                                icon = Icons.Default.Security
                            )
                        }
                    }
                }
            }
        }
    }
}
