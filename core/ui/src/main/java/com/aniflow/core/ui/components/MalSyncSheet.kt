package com.aniflow.core.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aniflow.core.common.anime.MalConflictPolicy
import com.aniflow.core.common.anime.MalSyncDirection
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.MalIntegrationRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Interactive MyAnimeList Sync Modal Sheet:
 * - Official MAL API v2 OAuth2 PKCE Login & Disconnect
 * - Bidirectional / Pull / Push sync with Conflict Policy
 * - Zero-config Public MAL Username Import (`load.json`)
 * - Official MAL XML Import & Export
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MalSyncSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val prefs = remember { AppBrokerPreferences.getInstance(context) }
    val settings by prefs.state.collectAsState()
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val libState by store.state.collectAsState()
    val isArabic = remember { Locale.getDefault().language == "ar" }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var clientIdDraft by remember(settings.malClientId) { mutableStateOf(settings.malClientId) }
    var usernameDraft by remember(settings.malUsername) { mutableStateOf(settings.malUsername) }
    var isWorking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isStatusError by remember { mutableStateOf(false) }

    val pendingDirtyCount = remember(libState.entries) {
        libState.entries.values.count { it.malDirty && (it.malId ?: 0) > 0 }
    }
    val activePolicy = remember(settings.malConflictPolicy) {
        MalConflictPolicy.fromKey(settings.malConflictPolicy)
    }

    val xmlImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                isWorking = true
                statusText = null
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    isStatusError = true
                    statusText = "Could not read XML file"
                } else {
                    val res = MalIntegrationRepository.importLibraryFromMalXml(context, raw)
                    isStatusError = res.isFailure
                    statusText = res.fold(
                        onSuccess = { it.message },
                        onFailure = { it.message ?: "XML import failed" }
                    )
                }
                isWorking = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.background
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (settings.isMalOAuthConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                        contentDescription = null,
                        tint = if (settings.isMalOAuthConnected) colors.success else colors.warning
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.mal_sync_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (settings.isMalOAuthConnected) {
                                stringResource(R.string.mal_connected_as, settings.malUsername.ifBlank { "MAL User" })
                            } else {
                                stringResource(R.string.mal_not_connected)
                            },
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                }
                if (pendingDirtyCount > 0) {
                    Surface(color = colors.warning.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                        Text(
                            text = "$pendingDirtyCount pending",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.warning,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (settings.malLastSyncedAtMs > 0L) {
                val formattedDate = remember(settings.malLastSyncedAtMs) {
                    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(settings.malLastSyncedAtMs))
                }
                Text(
                    text = stringResource(R.string.mal_last_synced, formattedDate),
                    fontSize = 11.sp,
                    color = colors.textMuted
                )
            }

            statusText?.let { msg ->
                Surface(
                    color = if (isStatusError) colors.error.copy(alpha = 0.14f) else colors.success.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isStatusError) colors.error else colors.success),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isStatusError) colors.error else colors.success,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (isWorking) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Syncing with MyAnimeList…", fontSize = 12.sp, color = colors.textSecondary)
                }
            }

            // 1. OAuth2 PKCE API v2 Section
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    OutlinedTextField(
                        value = clientIdDraft,
                        onValueChange = { clientIdDraft = it },
                        label = { Text(stringResource(R.string.mal_client_id_label), fontSize = 11.5.sp) },
                        supportingText = { Text(stringResource(R.string.mal_client_id_hint), fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val res = MalIntegrationRepository.launchOAuthLogin(context, clientIdDraft)
                                if (res.isFailure) {
                                    isStatusError = true
                                    statusText = res.exceptionOrNull()?.message
                                }
                            },
                            enabled = !isWorking && clientIdDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.mal_connect_oauth), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        if (settings.isMalOAuthConnected) {
                            OutlinedButton(
                                onClick = {
                                    prefs.disconnectMalOAuth()
                                    statusText = "Disconnected from MAL"
                                    isStatusError = false
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.mal_auto_sync), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(stringResource(R.string.mal_auto_sync_desc), fontSize = 10.sp, color = colors.textMuted)
                        }
                        Switch(
                            checked = settings.malAutoSync,
                            onCheckedChange = { prefs.setMalAutoSync(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                        )
                    }

                    Text(stringResource(R.string.mal_conflict_policy), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        MalConflictPolicy.entries.forEach { policy ->
                            val selected = activePolicy == policy
                            FilterChip(
                                selected = selected,
                                onClick = { prefs.setMalConflictPolicy(policy.storageKey) },
                                label = { Text(if (isArabic) policy.labelAr else policy.labelEn, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (settings.isMalOAuthConnected) {
                        Button(
                            onClick = {
                                scope.launch {
                                    isWorking = true
                                    statusText = null
                                    val res = MalIntegrationRepository.syncWithAuthenticatedMal(
                                        context, MalSyncDirection.BIDIRECTIONAL, activePolicy
                                    )
                                    isStatusError = res.isFailure
                                    statusText = res.fold({ it.message }, { it.message ?: "Sync failed" })
                                    isWorking = false
                                }
                            },
                            enabled = !isWorking,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.mal_sync_now), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isWorking = true
                                        val res = MalIntegrationRepository.syncWithAuthenticatedMal(context, MalSyncDirection.PULL, activePolicy)
                                        isStatusError = res.isFailure
                                        statusText = res.fold({ it.message }, { it.message ?: "Pull failed" })
                                        isWorking = false
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.mal_pull_only), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        isWorking = true
                                        val res = MalIntegrationRepository.syncWithAuthenticatedMal(context, MalSyncDirection.PUSH, activePolicy)
                                        isStatusError = res.isFailure
                                        statusText = res.fold({ it.message }, { it.message ?: "Push failed" })
                                        isWorking = false
                                    }
                                },
                                enabled = !isWorking,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(stringResource(R.string.mal_push_only), fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.border)

            // 2. Zero-Config Public Username Import
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    OutlinedTextField(
                        value = usernameDraft,
                        onValueChange = { usernameDraft = it },
                        label = { Text(stringResource(R.string.mal_username_label), fontSize = 11.5.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            prefs.setMalUsername(usernameDraft)
                            scope.launch {
                                isWorking = true
                                statusText = null
                                val listRes = MalIntegrationRepository.fetchPublicAnimeListByUsername(usernameDraft)
                                if (listRes.isFailure) {
                                    isStatusError = true
                                    statusText = listRes.exceptionOrNull()?.message
                                } else {
                                    val importRes = MalIntegrationRepository.importMalEntriesIntoLibrary(
                                        context, listRes.getOrDefault(emptyList()), activePolicy
                                    )
                                    isStatusError = importRes.isFailure
                                    statusText = importRes.fold({ it.message }, { it.message ?: "Import failed" })
                                }
                                isWorking = false
                            }
                        },
                        enabled = !isWorking && usernameDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primarySubtle, contentColor = colors.primary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.mal_import_public), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }

            // 3. Official MAL XML Import / Export
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        val xml = MalIntegrationRepository.exportLibraryToMalXml(context)
                        ExternalLinkDispatcher.shareTextSafely(context, "myanimelist_export.xml", xml)
                        Toast.makeText(context, "Prepared MAL XML export", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.mal_export_xml), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { xmlImportLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.mal_import_xml), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            // 4. Sync Logs, Dead-Letter Status & Confirm-Before-Update Toggle
            val syncLogs by MalIntegrationRepository.syncLogs.collectAsState()
            val deadLetters by com.aniflow.core.common.platform.BackgroundJobQueue.shared.deadLetters.collectAsState()
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.mal_confirm_before_sync), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            Text(stringResource(R.string.mal_confirm_before_sync_desc), fontSize = 10.sp, color = colors.textMuted)
                        }
                        Switch(
                            checked = settings.confirmBeforeMalSync,
                            onCheckedChange = { prefs.setConfirmBeforeMalSync(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = colors.primary)
                        )
                    }
                    if (deadLetters.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.mal_dlq_count, deadLetters.size),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.error
                        )
                    }
                    if (syncLogs.isNotEmpty()) {
                        HorizontalDivider(color = colors.border)
                        Text(stringResource(R.string.mal_sync_logs_title, syncLogs.size), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
                        syncLogs.take(5).forEach { entry ->
                            val prefix = if (entry.success) "✓" else "✕"
                            Text(
                                text = "$prefix [${entry.direction}] ${entry.detail}",
                                fontSize = 10.sp,
                                color = if (entry.success) colors.textMuted else colors.error,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Close", color = colors.textSecondary)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}
