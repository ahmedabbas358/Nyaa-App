package com.aniflow.feature.library

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.aniflow.core.common.anime.AniSkipInterval
import com.aniflow.core.common.anime.AniSkipType
import com.aniflow.core.common.anime.SubtitleTimeShifter
import com.aniflow.core.ui.R
import com.aniflow.core.ui.anime.EpisodePlaybackProgress
import com.aniflow.core.ui.anime.ExternalIntegrationsRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.media.ExternalPlayerBridge
import com.aniflow.core.ui.theme.AniFlowTheme
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Production AndroidX Media3 / ExoPlayer Video Player (Section 7):
 * - Plays local device files (`content://` via SAF picker) & authorized user-supplied HLS/DASH/MP4/MKV URLs
 * - External SRT / WebVTT subtitle attachment via SAF
 * - Real Audio & Subtitle track selection, Playback Speed (0.5x - 2.0x), Resize Mode (Fit/Zoom/Fill)
 * - Skip Intro (+85s), ±10s seek, Volume & Brightness sliders, Screen Lock, Immersive Fullscreen, PiP
 * - Auto-resume from saved timestamp + periodic persistence into [UserAnimeLibraryStore]
 * - Clear error recovery + Retry button. Zero DRM bypass, zero pirated scraping.
 */
@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Media3VideoPlayerScreen(
    mediaKey: String,
    title: String,
    episodeNumber: Int = 1,
    anilistId: Int? = null,
    coverUrl: String? = null,
    initialSourceUri: String? = null,
    initialSubtitleUri: String? = null,
    onBack: () -> Unit,
    onNextEpisode: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val store = remember { UserAnimeLibraryStore.getInstance(context) }
    val prefs = remember { com.aniflow.core.ui.settings.AppBrokerPreferences.getInstance(context) }
    val brokerSettings by prefs.state.collectAsState()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val activity = remember(context) { context.findActivity() }

    val savedProgress = remember(mediaKey) { store.getPlaybackProgress(mediaKey) }
    var activeUri by remember(initialSourceUri, mediaKey) {
        mutableStateOf(initialSourceUri?.takeIf { it.isNotBlank() } ?: savedProgress?.sourceUri)
    }
    var subtitleUri by remember(initialSubtitleUri, mediaKey) {
        mutableStateOf(initialSubtitleUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
    }
    var autoMarkedWatched by remember(mediaKey) { mutableStateOf(false) }
    var showConfirmWatchedDialog by remember(mediaKey) { mutableStateOf(false) }

    var showStreamUrlDialog by remember { mutableStateOf(false) }
    var streamUrlInput by remember { mutableStateOf("") }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showSlidersSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showExternalPlayerSheet by remember { mutableStateOf(false) }
    var subtitleOffsetMs by remember(mediaKey) { mutableLongStateOf(0L) }
    var originalSubtitleUri by remember(initialSubtitleUri, mediaKey) {
        mutableStateOf(initialSubtitleUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
    }
    val scope = rememberCoroutineScope()

    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var isBoost2x by remember { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentTracks by remember { mutableStateOf<Tracks>(Tracks.EMPTY) }
    var brightness by remember { mutableFloatStateOf(0.7f) }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1).toFloat()
        )
    }

    // AniSkip, Gesture HUD, Sleep Timer & Auto-Next Episode Countdown state
    val isArabic = remember { Locale.getDefault().language == "ar" }
    val resolvedMalId = remember(anilistId) {
        when {
            anilistId == null -> null
            anilistId < 0 -> -anilistId
            else -> store.getEntry(anilistId)?.malId
        }
    }
    var skipIntervals by remember(resolvedMalId, episodeNumber) { mutableStateOf<List<AniSkipInterval>>(emptyList()) }
    val autoSkippedTypes = remember(mediaKey) { mutableStateListOf<AniSkipType>() }
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudToken by remember { mutableLongStateOf(0L) }
    var sleepTimerEndMs by remember { mutableStateOf<Long?>(null) }
    var sleepAtEndOfEpisode by remember { mutableStateOf(false) }
    var upNextCountdownSec by remember(mediaKey) { mutableStateOf<Int?>(null) }
    val currentSleepAtEnd by rememberUpdatedState(sleepAtEndOfEpisode)
    val currentOnNextEpisode by rememberUpdatedState(onNextEpisode)
    val currentAutoNextPref by rememberUpdatedState(brokerSettings.autoNextEpisode)
    val currentPlaybackSpeed by rememberUpdatedState(playbackSpeed)

    val showGestureHud: (String) -> Unit = { label ->
        gestureHudLabel = label
        gestureHudToken = System.nanoTime()
    }

    LaunchedEffect(resolvedMalId, episodeNumber) {
        val mid = resolvedMalId ?: return@LaunchedEffect
        if (mid > 0) {
            skipIntervals = ExternalIntegrationsRepository.fetchAniSkipTimestamps(mid, episodeNumber)
        }
    }

    LaunchedEffect(gestureHudToken) {
        if (gestureHudLabel != null) {
            delay(900L)
            gestureHudLabel = null
        }
    }

    LaunchedEffect(upNextCountdownSec) {
        val sec = upNextCountdownSec ?: return@LaunchedEffect
        if (sec <= 0) {
            upNextCountdownSec = null
            currentOnNextEpisode?.invoke()
        } else {
            delay(1000L)
            if (upNextCountdownSec == sec) upNextCountdownSec = sec - 1
        }
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .build()
            .apply { playWhenReady = true }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activeUri = uri.toString()
            playerError = null
        }
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            originalSubtitleUri = uri
            subtitleOffsetMs = 0L
            subtitleUri = uri
            Toast.makeText(context, "Subtitle attached", Toast.LENGTH_SHORT).show()
        }
    }

    val externalPlayerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val (retPos, retDur) = ExternalPlayerBridge.parseReturnPositionMs(result.data)
        val src = activeUri
        if (!src.isNullOrBlank() && retPos != null && retPos > 2_000L) {
            val effectiveDur = retDur ?: durationMs.coerceAtLeast(0L)
            store.savePlaybackProgress(
                EpisodePlaybackProgress(
                    mediaKey = mediaKey,
                    anilistId = anilistId,
                    episodeNumber = episodeNumber,
                    title = title,
                    coverUrl = coverUrl,
                    sourceUri = src,
                    positionMs = retPos,
                    durationMs = effectiveDur
                )
            )
            if (anilistId != null && anilistId > 0 && effectiveDur > 30_000L && retPos.toFloat() / effectiveDur >= 0.85f) {
                store.markEpisodeWatchedById(anilistId, title, episodeNumber, coverUrl)
            }
            exoPlayer.seekTo(retPos)
        }
    }

    val applySubtitleOffset: (Long) -> Unit = { newOffsetMs ->
        val baseUri = originalSubtitleUri
        if (baseUri != null) {
            subtitleOffsetMs = newOffsetMs
            if (newOffsetMs == 0L) {
                subtitleUri = baseUri
            } else {
                scope.launch {
                    val shiftedUri = withContext(Dispatchers.IO) {
                        runCatching {
                            val raw = context.contentResolver.openInputStream(baseUri)?.bufferedReader()?.use { it.readText() }
                                ?: return@runCatching null
                            val shifted = SubtitleTimeShifter.shiftSubtitles(raw, newOffsetMs)
                            val ext = if (baseUri.toString().endsWith(".vtt", true)) "vtt" else "srt"
                            val outFile = File(context.cacheDir, "nyaaflow_sub_shifted_${mediaKey.hashCode()}.$ext")
                            outFile.writeText(shifted)
                            Uri.fromFile(outFile)
                        }.getOrNull()
                    }
                    if (shiftedUri != null) {
                        val savedPos = exoPlayer.currentPosition
                        subtitleUri = shiftedUri
                        Toast.makeText(context, "Subtitle offset: ${if (newOffsetMs > 0) "+" else ""}${newOffsetMs}ms", Toast.LENGTH_SHORT).show()
                        delay(250L)
                        if (savedPos > 1_000L) exoPlayer.seekTo(savedPos)
                    }
                }
            }
        }
    }

    // Build & prepare MediaItem whenever source or subtitle changes
    LaunchedEffect(activeUri, subtitleUri) {
        val raw = activeUri?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        playerError = null
        val parsed = Uri.parse(raw)
        val itemBuilder = MediaItem.Builder().setUri(parsed)
        val sub = subtitleUri
        if (sub != null) {
            val mime = if (sub.toString().endsWith(".vtt", ignoreCase = true)) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            itemBuilder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(sub)
                        .setMimeType(mime)
                        .setLanguage("und")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        val resumePos = store.getPlaybackProgress(mediaKey)?.takeIf { it.sourceUri == raw && it.positionMs > 5_000L }?.positionMs ?: 0L
        exoPlayer.setMediaItem(itemBuilder.build())
        exoPlayer.prepare()
        if (resumePos > 0L) exoPlayer.seekTo(resumePos)
    }

    // Listener + immersive fullscreen + cleanup
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    playerError = null
                    upNextCountdownSec = null
                } else if (playbackState == Player.STATE_ENDED) {
                    if (currentSleepAtEnd) {
                        sleepAtEndOfEpisode = false
                        exoPlayer.pause()
                    } else if (currentOnNextEpisode != null && currentAutoNextPref) {
                        upNextCountdownSec = 5
                    }
                }
            }
            override fun onTracksChanged(tracks: Tracks) { currentTracks = tracks }
            override fun onPlayerError(error: PlaybackException) {
                playerError = "${error.errorCodeName}: ${error.localizedMessage ?: "Playback failed"}"
            }
        }
        exoPlayer.addListener(listener)
        val insetsController = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.let {
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            // Persist final resume timestamp on exit
            val src = activeUri
            if (!src.isNullOrBlank() && exoPlayer.currentPosition > 2_000L) {
                store.savePlaybackProgress(
                    EpisodePlaybackProgress(
                        mediaKey = mediaKey,
                        anilistId = anilistId,
                        episodeNumber = episodeNumber,
                        title = title,
                        coverUrl = coverUrl,
                        sourceUri = src,
                        positionMs = exoPlayer.currentPosition,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    )
                )
            }
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll position, auto-save every 8s, AniSkip auto-skip, sleep timer, and auto-mark episode watched at 85%
    val markedToastTemplate = stringResource(R.string.player_marked_watched, episodeNumber)
    val autoSkipTemplate = stringResource(R.string.player_auto_skipped)
    val sleepTimerEndedMsg = stringResource(R.string.player_sleep_timer)
    LaunchedEffect(exoPlayer, activeUri, skipIntervals, brokerSettings.autoSkipIntroOutro, sleepTimerEndMs) {
        var tick = 0
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            tick++

            // Sleep timer check
            val endMs = sleepTimerEndMs
            if (endMs != null && System.currentTimeMillis() >= endMs) {
                sleepTimerEndMs = null
                exoPlayer.pause()
                Toast.makeText(context, sleepTimerEndedMsg, Toast.LENGTH_SHORT).show()
            }

            // AniSkip auto-skip check
            if (brokerSettings.autoSkipIntroOutro && skipIntervals.isNotEmpty() && isPlaying) {
                val match = skipIntervals.firstOrNull { it.containsMs(positionMs) && it.type !in autoSkippedTypes }
                if (match != null) {
                    autoSkippedTypes.add(match.type)
                    exoPlayer.seekTo((match.endTimeSec * 1000.0).toLong().coerceAtMost(durationMs.coerceAtLeast(0L)))
                    val lbl = if (isArabic) match.type.labelAr else match.type.labelEn
                    Toast.makeText(context, String.format(autoSkipTemplate, lbl), Toast.LENGTH_SHORT).show()
                }
            }

            val src = activeUri
            if (
                !autoMarkedWatched &&
                brokerSettings.autoMarkWatchedOnComplete &&
                anilistId != null &&
                anilistId > 0 &&
                durationMs > 30_000L &&
                positionMs.toFloat() / durationMs.toFloat() >= 0.85f
            ) {
                autoMarkedWatched = true
                com.aniflow.core.common.platform.PlatformEventBus.shared.emit(
                    com.aniflow.core.common.platform.PlatformEvent.EpisodeCompleted(
                        anilistId = anilistId,
                        malId = store.getEntry(anilistId)?.malId,
                        title = title,
                        episodeNumber = episodeNumber,
                        completedPercent = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    )
                )
                if (brokerSettings.confirmBeforeMalSync) {
                    showConfirmWatchedDialog = true
                } else {
                    store.markEpisodeWatchedById(anilistId, title, episodeNumber, coverUrl)
                    Toast.makeText(context, markedToastTemplate, Toast.LENGTH_SHORT).show()
                }
            }
            if (!src.isNullOrBlank() && tick % 16 == 0 && positionMs > 5_000L) {
                store.savePlaybackProgress(
                    EpisodePlaybackProgress(
                        mediaKey = mediaKey,
                        anilistId = anilistId,
                        episodeNumber = episodeNumber,
                        title = title,
                        coverUrl = coverUrl,
                        sourceUri = src,
                        positionMs = positionMs,
                        durationMs = durationMs
                    )
                )
            }
            delay(500)
        }
    }

    LaunchedEffect(controlsVisible, isPlaying, isLocked) {
        if (controlsVisible && isPlaying && !isLocked) {
            delay(4500)
            controlsVisible = false
        }
    }

    val activeSkip = remember(skipIntervals, positionMs) {
        skipIntervals.firstOrNull { it.containsMs(positionMs) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (activeUri.isNullOrBlank()) {
            // Source selector when no video file/stream was passed yet
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
            ) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("Episode $episodeNumber", fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.7f))
                Text(
                    stringResource(R.string.player_source_notice),
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.6f)
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.player_open_local), fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { showStreamUrlDialog = true },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.player_open_stream), color = Color.White, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onBack) { Text("Back", color = Color.White.copy(alpha = 0.8f)) }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    view.resizeMode = resizeMode
                    view.subtitleView?.apply {
                        setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, brokerSettings.subtitleFontSizeSp)
                        val bgColor = if (brokerSettings.subtitleShowBackground) {
                            android.graphics.Color.argb(170, 0, 0, 0)
                        } else {
                            android.graphics.Color.TRANSPARENT
                        }
                        val edgeType = if (brokerSettings.subtitleShowBackground) {
                            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE
                        } else {
                            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE
                        }
                        setStyle(
                            androidx.media3.ui.CaptionStyleCompat(
                                brokerSettings.subtitleColorHex.toInt(),
                                bgColor,
                                android.graphics.Color.TRANSPARENT,
                                edgeType,
                                android.graphics.Color.BLACK,
                                null
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // MX-Style Touch Gesture Layer: Tap HUD, Double-Tap ±10s/Play-Pause, Long-Press 2.0x, Vertical Brightness/Volume
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked, activeUri, durationMs) {
                        detectTapGestures(
                            onTap = { controlsVisible = !controlsVisible },
                            onDoubleTap = { offset ->
                                if (isLocked) return@detectTapGestures
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                when {
                                    offset.x < w * 0.35f -> {
                                        exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                        showGestureHud("-10s")
                                    }
                                    offset.x > w * 0.65f -> {
                                        exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L)))
                                        showGestureHud("+10s")
                                    }
                                    else -> {
                                        if (exoPlayer.isPlaying) {
                                            exoPlayer.pause()
                                            showGestureHud("❚❚")
                                        } else {
                                            exoPlayer.play()
                                            showGestureHud("▶")
                                        }
                                    }
                                }
                            },
                            onLongPress = {
                                if (!isLocked && exoPlayer.isPlaying) {
                                    isBoost2x = true
                                    exoPlayer.setPlaybackSpeed(2.0f)
                                }
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (isBoost2x) {
                                    isBoost2x = false
                                    exoPlayer.setPlaybackSpeed(currentPlaybackSpeed)
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked, activeUri) {
                        detectVerticalDragGestures { change, dragAmount ->
                            if (isLocked) return@detectVerticalDragGestures
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val delta = -dragAmount / h * 1.4f
                            if (change.position.x < w * 0.5f) {
                                val nextB = (brightness + delta).coerceIn(0.05f, 1f)
                                brightness = nextB
                                activity?.window?.let { win ->
                                    val lp = win.attributes
                                    lp.screenBrightness = nextB
                                    win.attributes = lp
                                }
                                showGestureHud("☀ ${(nextB * 100).toInt()}%")
                            } else {
                                val nextV = (volumeFraction + delta).coerceIn(0f, 1f)
                                volumeFraction = nextV
                                val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (nextV * max).toInt(), 0)
                                showGestureHud("🔊 ${(nextV * 100).toInt()}%")
                            }
                        }
                    }
            )

            // Floating 2.0x Hold-Boost Pill
            if (isBoost2x) {
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.player_boost_2x),
                        color = colors.onPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Floating Gesture HUD Pill (Brightness / Volume / Seek)
            gestureHudLabel?.let { hudText ->
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Text(
                        text = hudText,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }

            // Floating AniSkip Button (visible even when HUD hidden unless screen is locked)
            if (activeSkip != null && !isLocked && upNextCountdownSec == null) {
                val skipLabelRes = when (activeSkip.type) {
                    AniSkipType.OP, AniSkipType.MIXED_OP -> R.string.player_skip_op
                    AniSkipType.ED, AniSkipType.MIXED_ED -> R.string.player_skip_ed
                    AniSkipType.RECAP -> R.string.player_skip_recap
                }
                Surface(
                    color = colors.primary,
                    shape = RoundedCornerShape(50),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 18.dp, bottom = if (controlsVisible) 108.dp else 28.dp)
                        .clickable {
                            exoPlayer.seekTo((activeSkip.endTimeSec * 1000.0).toLong().coerceAtMost(durationMs.coerceAtLeast(0L)))
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.FastForward, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(skipLabelRes),
                            color = colors.onPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Auto-Next Episode 5-second Countdown Overlay
            upNextCountdownSec?.let { sec ->
                Surface(
                    color = Color.Black.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, colors.primary),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(18.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.player_up_next, episodeNumber + 1, sec),
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    upNextCountdownSec = null
                                    currentOnNextEpisode?.invoke()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.player_play_now), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { upNextCountdownSec = null },
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(stringResource(R.string.player_cancel), color = Color.White, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }

            if (isBuffering) {
                CircularProgressIndicator(color = colors.primary, modifier = Modifier.align(Alignment.Center))
            }

            playerError?.let { err ->
                Surface(
                    color = Color.Black.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, colors.error),
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(18.dp)) {
                        Text(err, color = Color.White, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { playerError = null; exoPlayer.prepare(); exoPlayer.play() }) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            OutlinedButton(onClick = { showStreamUrlDialog = true }) { Text("Change URL", color = Color.White) }
                        }
                    }
                }
            }

            // Locked overlay
            if (isLocked && controlsVisible) {
                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clickable { isLocked = false }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.player_unlock), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Full Player HUD
            AnimatedVisibility(visible = controlsVisible && !isLocked, enter = fadeIn(), exit = fadeOut()) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .statusBarsPadding()
                        .padding(14.dp)
                ) {
                    // Top bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(onClick = onBack) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                            Column {
                                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("EP $episodeNumber • ${playbackSpeed}x", color = Color.White.copy(alpha = 0.72f), fontSize = 10.5.sp)
                            }
                        }
                        Row {
                            IconButton(onClick = { showExternalPlayerSheet = true }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.player_external_btn),
                                    tint = Color.White
                                )
                            }
                            IconButton(onClick = { showSleepSheet = true }) {
                                Icon(
                                    Icons.Default.Bedtime,
                                    contentDescription = stringResource(R.string.player_sleep_timer),
                                    tint = if (sleepTimerEndMs != null || sleepAtEndOfEpisode) colors.primary else Color.White
                                )
                            }
                            if (activity != null) {
                                IconButton(
                                    onClick = {
                                        val nextLandscape = !isLandscapeLocked
                                        isLandscapeLocked = nextLandscape
                                        activity.requestedOrientation = if (nextLandscape) {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Default.ScreenRotation,
                                        contentDescription = stringResource(R.string.player_rotate_screen),
                                        tint = Color.White
                                    )
                                }
                            }
                            IconButton(onClick = { showSlidersSheet = true }) {
                                Icon(Icons.Default.Brightness6, contentDescription = "Brightness & Volume", tint = Color.White)
                            }
                            IconButton(onClick = { subtitlePicker.launch(arrayOf("*/*")) }) {
                                Icon(Icons.Default.Subtitles, contentDescription = stringResource(R.string.player_load_subtitle), tint = Color.White)
                            }
                            IconButton(onClick = { showTracksSheet = true }) {
                                Icon(Icons.Default.Audiotrack, contentDescription = "Tracks", tint = Color.White)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            val params = PictureInPictureParams.Builder()
                                                .setAspectRatio(Rational(16, 9))
                                                .build()
                                            activity.enterPictureInPictureMode(params)
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { isLocked = true }) {
                                Icon(Icons.Default.Lock, contentDescription = stringResource(R.string.player_lock), tint = Color.White)
                            }
                        }
                    }

                    // Center transport controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                            modifier = Modifier.size(50.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        IconButton(
                            onClick = { if (isPlaying) exoPlayer.pause() else exoPlayer.play() },
                            modifier = Modifier.size(66.dp).background(colors.primary, CircleShape)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = colors.onPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        IconButton(
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))) },
                            modifier = Modifier.size(50.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }

                    // Bottom seek bar + Skip Intro + Speed + Resize + Next Ep
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(formatTimeMs(positionMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    color = colors.primary.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.clickable {
                                        exoPlayer.seekTo((exoPlayer.currentPosition + 85_000L).coerceAtMost(durationMs.coerceAtLeast(0L)))
                                    }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                        Icon(Icons.Default.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(stringResource(R.string.player_skip_intro), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (onNextEpisode != null) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.clickable { onNextEpisode() }
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                            Icon(Icons.Default.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("Next", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            Text(formatTimeMs(durationMs), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                        }
                        if (skipIntervals.isNotEmpty() && durationMs > 0L) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .padding(horizontal = 8.dp)
                            ) {
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.18f),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                val durSec = (durationMs / 1000.0).coerceAtLeast(1.0)
                                skipIntervals.forEach { seg ->
                                    val startFrac = (seg.startTimeSec / durSec).toFloat().coerceIn(0f, 1f)
                                    val endFrac = (seg.endTimeSec / durSec).toFloat().coerceIn(startFrac, 1f)
                                    val segColor = when (seg.type) {
                                        AniSkipType.OP, AniSkipType.MIXED_OP -> Color(0xFFFFC107)
                                        AniSkipType.ED, AniSkipType.MIXED_ED -> Color(0xFF38BDF8)
                                        AniSkipType.RECAP -> Color(0xFF94A3B8)
                                    }
                                    drawRoundRect(
                                        color = segColor,
                                        topLeft = Offset(startFrac * size.width, 0f),
                                        size = Size(((endFrac - startFrac) * size.width).coerceAtLeast(6f), size.height),
                                        cornerRadius = CornerRadius(4f, 4f)
                                    )
                                }
                            }
                        }
                        Slider(
                            value = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { frac -> exoPlayer.seekTo((frac * durationMs).toLong()) },
                            colors = SliderDefaults.colors(thumbColor = colors.primary, activeTrackColor = colors.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { showSpeedSheet = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(Icons.Default.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("${playbackSpeed}x", color = Color.White, fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Fill"
                                        else -> "Fit"
                                    },
                                    color = Color.White,
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(onClick = { videoPicker.launch(arrayOf("video/*")) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("File", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStreamUrlDialog) {
        AlertDialog(
            onDismissRequest = { showStreamUrlDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.player_open_stream), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = streamUrlInput,
                    onValueChange = { streamUrlInput = it },
                    placeholder = { Text("https://… (.m3u8 / .mpd / .mp4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = streamUrlInput.trim()
                    if (clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("content://")) {
                        activeUri = clean
                        showStreamUrlDialog = false
                    } else {
                        Toast.makeText(context, "Enter a valid HTTP(S) or content:// URL", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Play") }
            },
            dismissButton = { TextButton(onClick = { showStreamUrlDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSpeedSheet) {
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }, containerColor = colors.background) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.player_speed), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.textPrimary)
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { sp ->
                    Surface(
                        color = if (playbackSpeed == sp) colors.primarySubtle else colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            playbackSpeed = sp
                            exoPlayer.setPlaybackSpeed(sp)
                            showSpeedSheet = false
                        }
                    ) {
                        Text("${sp}x", fontWeight = FontWeight.Bold, color = if (playbackSpeed == sp) colors.primary else colors.textPrimary, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }
    }

    if (showSlidersSheet) {
        ModalBottomSheet(onDismissRequest = { showSlidersSheet = false }, containerColor = colors.background) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Brightness6, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Brightness", color = colors.textPrimary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = brightness,
                    onValueChange = { b ->
                        brightness = b
                        activity?.window?.let { win ->
                            val lp = win.attributes
                            lp.screenBrightness = b.coerceIn(0.05f, 1f)
                            win.attributes = lp
                        }
                    }
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Volume", color = colors.textPrimary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = volumeFraction,
                    onValueChange = { v ->
                        volumeFraction = v
                        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).toInt(), 0)
                    }
                )
            }
        }
    }

    if (showTracksSheet) {
        ModalBottomSheet(onDismissRequest = { showTracksSheet = false }, containerColor = colors.background) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Audio & Subtitles", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = colors.textPrimary)
                currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_TEXT }.forEach { group ->
                    val kind = if (group.type == C.TRACK_TYPE_AUDIO) "Audio" else "Subtitle"
                    for (i in 0 until group.length) {
                        val fmt = group.getTrackFormat(i)
                        val label = "$kind: ${fmt.label ?: fmt.language ?: "Track ${i + 1}"}"
                        val selected = group.isTrackSelected(i)
                        Surface(
                            color = if (selected) colors.primarySubtle else colors.surface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().clickable {
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                    .build()
                                showTracksSheet = false
                            }
                        ) {
                            Text(label, color = if (selected) colors.primary else colors.textPrimary, modifier = Modifier.padding(12.dp))
                        }
                    }
                }
                OutlinedButton(onClick = { showTracksSheet = false; subtitlePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.player_load_subtitle))
                }
                OutlinedButton(
                    onClick = {
                        val enc = URLEncoder.encode(title.trim(), StandardCharsets.UTF_8.name()).replace("+", "%20")
                        ExternalLinkDispatcher.openExternalUrl(context, "https://subdl.com/search/$enc", "SubDL")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.player_search_subdl), color = colors.primary, fontWeight = FontWeight.Bold)
                }
                if (originalSubtitleUri != null) {
                    val sign = if (subtitleOffsetMs > 0L) "+" else ""
                    Text(
                        stringResource(R.string.player_sub_offset_title, "$sign${subtitleOffsetMs}ms"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf(-500L to "-0.5s", -100L to "-0.1s", 0L to "0s", 100L to "+0.1s", 500L to "+0.5s").forEach { (delta, lbl) ->
                            Surface(
                                color = if (delta == 0L && subtitleOffsetMs == 0L) colors.primarySubtle else colors.surface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.weight(1f).clickable {
                                    applySubtitleOffset(if (delta == 0L) 0L else subtitleOffsetMs + delta)
                                }
                            ) {
                                Text(
                                    lbl,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.player_subtitle_style), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(
                    stringResource(R.string.player_subtitle_size, brokerSettings.subtitleFontSizeSp.toInt()),
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
                Slider(
                    value = brokerSettings.subtitleFontSizeSp,
                    onValueChange = { sz ->
                        prefs.setSubtitleStyle(sz, brokerSettings.subtitleShowBackground, brokerSettings.subtitleColorHex)
                    },
                    valueRange = 12f..30f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    listOf(0xFFFFFFFFL to "White", 0xFFFFEB3BL to "Yellow", 0xFF80DEEAL to "Cyan").forEach { (argb, name) ->
                        val active = brokerSettings.subtitleColorHex == argb
                        Surface(
                            color = if (active) colors.primarySubtle else colors.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (active) colors.primary else colors.border),
                            modifier = Modifier.clickable {
                                prefs.setSubtitleStyle(brokerSettings.subtitleFontSizeSp, brokerSettings.subtitleShowBackground, argb)
                            }
                        ) {
                            Text(name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.player_subtitle_bg), fontSize = 10.5.sp, color = colors.textSecondary)
                    androidx.compose.material3.Switch(
                        checked = brokerSettings.subtitleShowBackground,
                        onCheckedChange = { bg ->
                            prefs.setSubtitleStyle(brokerSettings.subtitleFontSizeSp, bg, brokerSettings.subtitleColorHex)
                        }
                    )
                }
            }
        }
    }

    if (showExternalPlayerSheet) {
        val players = remember { ExternalPlayerBridge.getInstalledPlayers(context) }
        ModalBottomSheet(onDismissRequest = { showExternalPlayerSheet = false }, containerColor = colors.background) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.player_external_title), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.textPrimary)
                val launchExternal: (String?) -> Unit = { pkg ->
                    val raw = activeUri
                    if (!raw.isNullOrBlank()) {
                        exoPlayer.pause()
                        val intent = ExternalPlayerBridge.buildLaunchIntent(
                            packageName = pkg,
                            videoUri = Uri.parse(raw),
                            title = title,
                            subtitleUri = subtitleUri,
                            positionMs = exoPlayer.currentPosition
                        )
                        runCatching { externalPlayerLauncher.launch(intent) }.onFailure {
                            Toast.makeText(context, it.message ?: "Unable to launch player", Toast.LENGTH_SHORT).show()
                        }
                    }
                    showExternalPlayerSheet = false
                }
                players.forEach { app ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth().clickable { launchExternal(app.packageName) }
                    ) {
                        Text(app.displayName, fontWeight = FontWeight.Bold, color = colors.textPrimary, modifier = Modifier.padding(14.dp))
                    }
                }
                Surface(
                    color = colors.primarySubtle,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().clickable { launchExternal(null) }
                ) {
                    Text(stringResource(R.string.player_external_chooser), fontWeight = FontWeight.Bold, color = colors.primary, modifier = Modifier.padding(14.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showSleepSheet) {
        ModalBottomSheet(onDismissRequest = { showSleepSheet = false }, containerColor = colors.background) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.player_sleep_timer), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.textPrimary)
                val offActive = sleepTimerEndMs == null && !sleepAtEndOfEpisode
                Surface(
                    color = if (offActive) colors.primarySubtle else colors.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        sleepTimerEndMs = null
                        sleepAtEndOfEpisode = false
                        showSleepSheet = false
                    }
                ) {
                    Text(stringResource(R.string.player_sleep_off), fontWeight = FontWeight.Bold, color = if (offActive) colors.primary else colors.textPrimary, modifier = Modifier.padding(12.dp))
                }
                listOf(15, 30, 45, 60).forEach { minutes ->
                    Surface(
                        color = colors.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            sleepAtEndOfEpisode = false
                            sleepTimerEndMs = System.currentTimeMillis() + minutes * 60_000L
                            showSleepSheet = false
                            Toast.makeText(context, "${minutes}m", Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Text(stringResource(R.string.player_sleep_minutes, minutes), fontWeight = FontWeight.SemiBold, color = colors.textPrimary, modifier = Modifier.padding(12.dp))
                    }
                }
                Surface(
                    color = if (sleepAtEndOfEpisode) colors.primarySubtle else colors.surface,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        sleepTimerEndMs = null
                        sleepAtEndOfEpisode = true
                        showSleepSheet = false
                    }
                ) {
                    Text(stringResource(R.string.player_sleep_end_ep), fontWeight = FontWeight.Bold, color = if (sleepAtEndOfEpisode) colors.primary else colors.textPrimary, modifier = Modifier.padding(12.dp))
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showConfirmWatchedDialog && anilistId != null && anilistId > 0) {
        AlertDialog(
            onDismissRequest = { showConfirmWatchedDialog = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.player_confirm_mark_title), color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.player_confirm_mark_body, episodeNumber), color = colors.textSecondary) },
            confirmButton = {
                Button(onClick = {
                    showConfirmWatchedDialog = false
                    store.markEpisodeWatchedById(anilistId, title, episodeNumber, coverUrl)
                    Toast.makeText(context, markedToastTemplate, Toast.LENGTH_SHORT).show()
                }) {
                    Text(stringResource(R.string.player_confirm_mark_yes))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmWatchedDialog = false }) {
                    Text(stringResource(R.string.player_confirm_mark_no))
                }
            }
        )
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
