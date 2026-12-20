package com.aniflow.feature.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Work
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.ui.components.AniDataRow
import com.aniflow.core.ui.components.AniSectionHeader
import com.aniflow.core.ui.components.AniSettingRow
import com.aniflow.core.ui.components.DeveloperAvatarImage
import com.aniflow.core.ui.components.UpdateAvailableDialog
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.theme.AppSpacing
import com.aniflow.core.ui.theme.AppTypography
import com.aniflow.core.ui.util.GitHubReleaseInfo
import com.aniflow.core.ui.util.GitHubUpdateChecker
import com.aniflow.core.ui.util.UpdateCheckResult
import kotlinx.coroutines.launch

/**
 * AboutScreen — NyaaFlow Identity, GitHub Releases Updater, and Developer Profile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AniFlowTheme.colors
    val context = LocalContext.current
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val scope = rememberCoroutineScope()
    val installedVersion = remember { GitHubUpdateChecker.getInstalledVersionName(context) }

    var isChecking by remember { mutableStateOf(false) }
    var updateStatusMessage by remember { mutableStateOf<String?>(null) }
    var updateAvailableRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text("About NyaaFlow", style = AppTypography.Title, color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
            )
        },
        containerColor = colors.background,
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
                .navigationBarsPadding()
        ) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = AppSpacing.lg)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(76.dp)
                            .background(colors.primary, shape = CircleShape)
                    ) {
                        Text(
                            text = "NF",
                            style = AppTypography.Display.copy(fontSize = 28.sp),
                            fontWeight = FontWeight.Black,
                            color = colors.onPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Text(
                        text = "NyaaFlow",
                        style = AppTypography.LargeTitle,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Nyaa.si Multi-Download Relay Broker & Live Portal",
                        style = AppTypography.BodySmall,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.xs))
                    Surface(
                        color = colors.primarySubtle,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "Version $installedVersion (Build 400)",
                            style = AppTypography.Caption,
                            color = colors.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Developer Profile Card (Ahmed Abbas)
            item {
                Column {
                    AniSectionHeader(
                        title = "Developer",
                        subtitle = "Designed & engineered by Ahmed Abbas"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                DeveloperAvatarImage(
                                    avatarUrl = GitHubUpdateChecker.DEVELOPER_AVATAR_URL,
                                    initials = "AA",
                                    modifier = Modifier.size(60.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = GitHubUpdateChecker.DEVELOPER_NAME,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = GitHubUpdateChecker.DEVELOPER_ROLE,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                    Text(
                                        text = "Clean Android architecture, Jetpack Compose systems & open-source tooling.",
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { GitHubUpdateChecker.openExternalUrl(context, GitHubUpdateChecker.GITHUB_PROFILE_URL) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("GitHub", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                Button(
                                    onClick = { GitHubUpdateChecker.openExternalUrl(context, GitHubUpdateChecker.LINKEDIN_URL) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primarySubtle,
                                        contentColor = colors.primary
                                    ),
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Work, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("LinkedIn", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }

                            OutlinedButton(
                                onClick = { GitHubUpdateChecker.openExternalUrl(context, GitHubUpdateChecker.GITHUB_REPO_URL) },
                                border = BorderStroke(1.dp, colors.border),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "View Source on GitHub (${GitHubUpdateChecker.GITHUB_OWNER}/${GitHubUpdateChecker.GITHUB_REPO})",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // GitHub Releases Update Checker Card
            item {
                Column {
                    AniSectionHeader(
                        title = "App Updates",
                        subtitle = "Direct release check from GitHub Releases API"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "NyaaFlow Releases",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = updateStatusMessage ?: "Installed: v$installedVersion",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                }
                                Button(
                                    enabled = !isChecking,
                                    onClick = {
                                        isChecking = true
                                        updateStatusMessage = "Checking GitHub Releases…"
                                        scope.launch {
                                            when (val res = GitHubUpdateChecker.checkForUpdate(context)) {
                                                is UpdateCheckResult.UpdateAvailable -> {
                                                    updateStatusMessage = "Update ${res.release.tagName} ready!"
                                                    updateAvailableRelease = res.release
                                                }
                                                is UpdateCheckResult.UpToDate -> {
                                                    updateStatusMessage = "Up to date (v${res.currentVersion})"
                                                    Toast.makeText(context, "Up to date (v${res.currentVersion})", Toast.LENGTH_SHORT).show()
                                                }
                                                is UpdateCheckResult.Error -> {
                                                    updateStatusMessage = res.message
                                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            isChecking = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primary,
                                        contentColor = colors.onPrimary
                                    ),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    if (isChecking) {
                                        CircularProgressIndicator(
                                            color = colors.onPrimary,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    } else {
                                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Check Updates", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column {
                    AniSectionHeader(
                        title = "Broker Architecture",
                        subtitle = "Pure relay design — delegates transfers to dedicated downloaders"
                    )
                    Card(
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.sm)) {
                            AniDataRow(property = "UI System", value = "Compose Multi-Palette + Daylight")
                            AniDataRow(property = "Artwork", value = "MyAnimeList (Jikan v4) + Nyaa")
                            AniDataRow(property = "External Relays", value = "1DM, ADM, FDM, Flud, LibreTorrent")
                            AniDataRow(property = "Server RPC", value = "Aria2 JSON-RPC & qBittorrent v2")
                            AniDataRow(property = "Live Portal", value = "Adaptive Skin WebView + JS Batch")
                            AniDataRow(property = "Metadata", value = "Pure Kotlin Bencode + OkHttp + DoH")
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
                        colors = CardDefaults.cardColors(containerColor = colors.surface),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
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
                                description = "Apache 2.0 & MIT libraries (OkHttp, Jsoup, Room, Compose, Coil)",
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

    updateAvailableRelease?.let { rel ->
        UpdateAvailableDialog(
            release = rel,
            currentVersion = installedVersion,
            onDismiss = { updateAvailableRelease = null },
            onIgnoreVersion = {
                prefs.setDismissedUpdateTag(rel.tagName)
                updateAvailableRelease = null
            }
        )
    }
}
