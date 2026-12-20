package com.aniflow.core.ui.components

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.aniflow.core.common.util.AnimeTitleCleaner
import com.aniflow.core.network.HttpClientFactory
import com.aniflow.core.ui.dispatch.ExternalLinkDispatcher
import com.aniflow.core.ui.settings.ActivityCategory
import com.aniflow.core.ui.settings.AppActivityLogStore
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.AnimeArtworkMetadata
import com.aniflow.core.ui.util.AnimeArtworkRepository
import com.aniflow.core.ui.util.BidiFormatter
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import com.aniflow.core.ui.util.TorrentClientBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * High-craft anime poster loader backed by batched AniList GraphQL + Jikan v4 + Nyaa description images.
 * Features:
 * - Shared disk/memory Coil ImageLoader (`NyaaFlowImageLoader`)
 * - Adaptive portrait/landscape fitting (wide banners never get brutally cropped!)
 * - Real Pinch-to-Zoom + Double-Tap lightbox (`ImageZoomLightboxDialog`)
 */
@Composable
fun AnimePosterImage(
    rawTitle: String,
    descriptionHint: String? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    showScoreBadge: Boolean = true,
    allowTapToZoom: Boolean = false,
    highRes: Boolean = false,
    onMetadataLoaded: ((AnimeArtworkMetadata) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val imageLoader = remember(context) { NyaaFlowImageLoader.get(context) }
    val brokerState by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val fetchEnabled = brokerState.fetchAnimeArtwork

    val initialMeta = remember(rawTitle, descriptionHint, fetchEnabled) {
        if (fetchEnabled) AnimeArtworkRepository.peekMemory(rawTitle, descriptionHint) else null
    }
    var metadata by remember(rawTitle, descriptionHint, fetchEnabled) {
        mutableStateOf(initialMeta)
    }
    var isFetching by remember(rawTitle, descriptionHint, fetchEnabled) {
        mutableStateOf(fetchEnabled && initialMeta == null)
    }
    var isLandscapeAsset by remember(rawTitle, descriptionHint) { mutableStateOf(false) }
    var showZoomDialog by remember { mutableStateOf(false) }

    LaunchedEffect(rawTitle, descriptionHint, fetchEnabled) {
        if (!fetchEnabled) {
            metadata = null
            isFetching = false
            return@LaunchedEffect
        }
        val current = metadata
        if (current?.posterUrl != null) {
            isFetching = false
            onMetadataLoaded?.invoke(current)
            return@LaunchedEffect
        }
        isFetching = true
        val resolved = AnimeArtworkRepository.resolve(
            context = context,
            rawTitle = rawTitle,
            descriptionHint = descriptionHint
        )
        metadata = resolved
        isFetching = false
        if (resolved != null) {
            onMetadataLoaded?.invoke(resolved)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val cleanMonogram = remember(rawTitle) {
        val clean = AnimeTitleCleaner.extractCleanAnimeQuery(rawTitle)
        clean.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "NF" }
    }
    val gradientColors = remember(rawTitle, colors.isDark) {
        val palette = if (colors.isDark) {
            listOf(
                Color(0xFF1A2033) to Color(0xFF282246),
                Color(0xFF14242A) to Color(0xFF18332C),
                Color(0xFF261A2E) to Color(0xFF381E30),
                Color(0xFF212618) to Color(0xFF18222C)
            )
        } else {
            listOf(
                Color(0xFFE0E7FF) to Color(0xFFEDE9FE),
                Color(0xFFD1FAE5) to Color(0xFFE0F2FE),
                Color(0xFFFFE4E6) to Color(0xFFFAE8FF),
                Color(0xFFECFCCB) to Color(0xFFE0F2FE)
            )
        }
        val pair = palette[abs(rawTitle.hashCode()) % palette.size]
        listOf(pair.first, pair.second)
    }

    val fullPosterUrl = metadata?.posterUrl
    val displayPosterUrl = if (highRes) {
        fullPosterUrl ?: metadata?.cardPosterUrl
    } else {
        metadata?.cardPosterUrl ?: fullPosterUrl
    }
    val score = metadata?.score

    Surface(
        shape = shape,
        color = colors.surfaceVariant,
        border = if (cornerRadius > 0.dp) BorderStroke(1.dp, colors.border) else null,
        modifier = modifier
            .clip(shape)
            .then(
                if (allowTapToZoom && !displayPosterUrl.isNullOrBlank()) {
                    Modifier.clickable { showZoomDialog = true }
                } else {
                    Modifier
                }
            )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val shimmerBrush = if (isFetching) {
                val transition = rememberInfiniteTransition(label = "posterShimmer")
                val translate by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 600f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1050),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "shimmerOffset"
                )
                Brush.linearGradient(
                    colors = listOf(
                        gradientColors.first(),
                        colors.primary.copy(alpha = 0.16f),
                        gradientColors.last()
                    ),
                    start = Offset(translate - 200f, 0f),
                    end = Offset(translate, 220f)
                )
            } else {
                Brush.linearGradient(gradientColors)
            }

            val fallbackContent: @Composable () -> Unit = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(shimmerBrush)
                ) {
                    Text(
                        text = cleanMonogram,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = if (colors.isDark) colors.primary.copy(alpha = 0.88f) else colors.primary
                    )
                }
            }

            if (!displayPosterUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(displayPosterUrl)
                        .size(if (highRes) 600 else 320, if (highRes) 900 else 480)
                        .crossfade(160)
                        .scale(if (isLandscapeAsset) Scale.FIT else Scale.FILL)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = metadata?.title?.ifBlank { rawTitle } ?: rawTitle,
                    contentScale = if (isLandscapeAsset) ContentScale.Fit else ContentScale.Crop,
                    alignment = if (isLandscapeAsset) Alignment.Center else Alignment.TopCenter,
                    onSuccess = { state ->
                        val size = state.painter.intrinsicSize
                        if (size.width > 0f && size.height > 0f) {
                            isLandscapeAsset = size.width > size.height * 1.15f
                        }
                    },
                    loading = { fallbackContent() },
                    error = { fallbackContent() },
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isLandscapeAsset) colors.surfaceElevated else Color.Transparent)
                )
            } else {
                fallbackContent()
            }

            if (showScoreBadge && score != null && score > 0.0) {
                Surface(
                    color = Color(0xCC0D0E14),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(9.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", score),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    val zoomUrl = fullPosterUrl ?: displayPosterUrl
    if (showZoomDialog && !zoomUrl.isNullOrBlank()) {
        val subtitle = listOfNotNull(
            score?.let { "★ %.1f".format(Locale.US, it) },
            metadata?.episodes?.let { "$it episodes" },
            metadata?.year?.toString(),
            metadata?.status
        ).joinToString(" • ").ifBlank { null }

        ImageZoomLightboxDialog(
            imageUrl = zoomUrl,
            title = metadata?.title?.ifBlank { rawTitle } ?: rawTitle,
            subtitle = subtitle,
            onDismiss = { showZoomDialog = false }
        )
    }
}

/**
 * Horizontal preview gallery for embedded Nyaa release screenshots with adaptive fit & zoom.
 */
@Composable
fun ScreenshotGalleryRow(
    imageUrls: List<String>,
    title: String,
    modifier: Modifier = Modifier
) {
    if (imageUrls.isEmpty()) return
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val imageLoader = remember(context) { NyaaFlowImageLoader.get(context) }
    val cappedUrls = remember(imageUrls) { imageUrls.take(16) }
    var activeZoomIndex by remember { mutableStateOf<Int?>(null) }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        itemsIndexed(cappedUrls, key = { idx, url -> "${idx}_$url" }) { index, url ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .width(220.dp)
                    .height(132.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { activeZoomIndex = index }
            ) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(url)
                        .crossfade(180)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.surfaceElevated)
                )
            }
        }
    }

    activeZoomIndex?.let { startIndex ->
        ImageGalleryLightboxDialog(
            imageUrls = cappedUrls,
            initialIndex = startIndex,
            title = title,
            subtitle = "Swipe to browse • Pinch or double-tap to zoom",
            onDismiss = { activeZoomIndex = null }
        )
    }
}

/**
 * Fullscreen interactive image lightbox (single-image wrapper delegating to ImageGalleryLightboxDialog).
 */
@Composable
fun ImageZoomLightboxDialog(
    imageUrl: String,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit
) {
    ImageGalleryLightboxDialog(
        imageUrls = listOf(imageUrl),
        initialIndex = 0,
        title = title,
        subtitle = subtitle,
        onDismiss = onDismiss
    )
}

/**
 * Downloads an image URL and saves it safely into Pictures/NyaaFlow (MediaStore API 29+ or app pictures dir).
 */
private suspend fun saveImageUrlToGallery(
    context: Context,
    imageUrl: String,
    titleHint: String
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val client = HttpClientFactory.createOkHttpClient(
            connectTimeoutSec = 10,
            readTimeoutSec = 15,
            enableLogging = false
        )
        val request = Request.Builder()
            .url(imageUrl)
            .header("User-Agent", "Mozilla/5.0 (Android; Mobile) NyaaFlow/5.0")
            .build()
        val (bytes, contentType) = client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext false to "HTTP ${resp.code} — failed downloading image"
            val bodyBytes = resp.body?.bytes() ?: return@withContext false to "Empty image response"
            bodyBytes to (resp.header("Content-Type") ?: "")
        }

        val lowerUrl = imageUrl.lowercase()
        val lowerMime = contentType.lowercase()
        val (ext, mime) = when {
            lowerMime.contains("png") || lowerUrl.contains(".png") -> "png" to "image/png"
            lowerMime.contains("webp") || lowerUrl.contains(".webp") -> "webp" to "image/webp"
            lowerMime.contains("gif") || lowerUrl.contains(".gif") -> "gif" to "image/gif"
            else -> "jpg" to "image/jpeg"
        }
        val safeBase = titleHint.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .replace(Regex("""\s+"""), "_")
            .trim('_')
            .take(50)
            .ifBlank { "nyaaflow_image" }
        val fileName = "${safeBase}_${System.currentTimeMillis() % 100000}.$ext"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NyaaFlow")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false to "Unable to create gallery entry"
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: return@withContext false to "Unable to write image file"
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir,
                "NyaaFlow"
            ).apply { mkdirs() }
            FileOutputStream(File(dir, fileName)).use { it.write(bytes) }
        }

        AppActivityLogStore.getInstance(context).record(
            ActivityCategory.DOWNLOAD,
            "Saved image: $fileName",
            "Stored in Pictures/NyaaFlow"
        )
        true to "Saved to Pictures/NyaaFlow/$fileName"
    } catch (e: Exception) {
        false to (e.message?.take(80) ?: "Failed saving image")
    }
}

/**
 * Fullscreen multi-image swipeable lightbox with:
 * - Single-tap toggles chrome visibility cleanly (explicit Close button & BackHandler dismiss)
 * - Per-page pinch-to-zoom (1x–4x), clamped pan, double-tap zoom toggle (1x <-> 2.5x)
 * - Keyboard Left/Right/Escape navigation for tablets & desktops
 * - Save to Gallery (MediaStore), Image Info sheet (resolution, host, URL copy), Share, Open External
 * - Built-in loading spinner and explicit Error fallback with Retry button
 */
@Composable
fun ImageGalleryLightboxDialog(
    imageUrls: List<String>,
    initialIndex: Int = 0,
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit
) {
    val cleanUrls = remember(imageUrls) { imageUrls.filter { it.isNotBlank() }.distinct() }
    if (cleanUrls.isEmpty()) {
        onDismiss()
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AniFlowTheme.colors
    val imageLoader = remember(context) { NyaaFlowImageLoader.get(context) }
    val safeStart = initialIndex.coerceIn(0, cleanUrls.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart) { cleanUrls.size }
    val focusRequester = remember { FocusRequester() }

    var currentPageScale by remember { mutableFloatStateOf(1f) }
    var chromeVisible by remember { mutableStateOf(true) }
    var showInfoPanel by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    val dimensionsByPage = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }

    val activeIndex = pagerState.currentPage.coerceIn(0, cleanUrls.lastIndex)
    val activeUrl = cleanUrls[activeIndex]
    val activeHost = remember(activeUrl) {
        runCatching { URI(activeUrl).host }.getOrNull().orEmpty().ifBlank { "remote image" }
    }

    LaunchedEffect(activeIndex) {
        currentPageScale = 1f
    }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(enabled = true) { onDismiss() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.97f))
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionRight -> {
                            if (activeIndex < cleanUrls.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(activeIndex + 1) }
                            }
                            true
                        }
                        Key.DirectionLeft -> {
                            if (activeIndex > 0) {
                                scope.launch { pagerState.animateScrollToPage(activeIndex - 1) }
                            }
                            true
                        }
                        else -> false
                    }
                }
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentPageScale <= 1.05f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val pageUrl = cleanUrls[page]
                var scale by remember(pageUrl) { mutableFloatStateOf(1f) }
                var offsetX by remember(pageUrl) { mutableFloatStateOf(0f) }
                var offsetY by remember(pageUrl) { mutableFloatStateOf(0f) }
                var containerSize by remember { mutableStateOf(IntSize.Zero) }
                var reloadNonce by remember(pageUrl) { mutableIntStateOf(0) }

                LaunchedEffect(scale, pagerState.currentPage) {
                    if (page == pagerState.currentPage) {
                        currentPageScale = scale
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(pageUrl) {
                            detectTapGestures(
                                onTap = { chromeVisible = !chromeVisible },
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.5f
                                    }
                                }
                            )
                        }
                        .pointerInput(pageUrl) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                scale = nextScale
                                if (nextScale > 1f) {
                                    val maxX = (containerSize.width * (nextScale - 1f)) / 2f
                                    val maxY = (containerSize.height * (nextScale - 1f)) / 2f
                                    offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
                                    offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                ) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(pageUrl)
                            .setParameter("retry", reloadNonce)
                            .crossfade(true)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        onSuccess = { state ->
                            val sz = state.painter.intrinsicSize
                            if (sz.width > 0f && sz.height > 0f) {
                                dimensionsByPage[page] = sz.width.roundToInt() to sz.height.roundToInt()
                            }
                        },
                        loading = {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                CircularProgressIndicator(
                                    color = colors.primary,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        },
                        error = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BrokenImage,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = "Couldn't load image",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = BidiFormatter.isolateLtr(activeHost),
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { reloadNonce++ },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.primary,
                                            contentColor = colors.onPrimary
                                        ),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Retry", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { ExternalLinkDispatcher.openExternalUrl(context, pageUrl, title) },
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Browser", color = Color.White)
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offsetX,
                                translationY = offsetY
                            )
                    )
                }
            }

            // Top Chrome Toolbar (auto-toggles on single tap)
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (cleanUrls.size > 1) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                        ) {
                            Text(
                                text = BidiFormatter.isolateLtr("${activeIndex + 1} / ${cleanUrls.size}"),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            enabled = !isSaving,
                            onClick = {
                                isSaving = true
                                scope.launch {
                                    val (_, msg) = saveImageUrlToGallery(context, activeUrl, title)
                                    isSaving = false
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Default.Download, contentDescription = "Save image", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        IconButton(
                            onClick = { showInfoPanel = !showInfoPanel },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (showInfoPanel) colors.primary.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.68f))
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = "Image info",
                                tint = if (showInfoPanel) colors.onPrimary else Color.White,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { ExternalLinkDispatcher.shareTextSafely(context, title, activeUrl) },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share image link", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = { ExternalLinkDispatcher.openExternalUrl(context, activeUrl, title) },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = "Open image", tint = Color.White, modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.68f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }
            }

            // Bottom Caption + Optional Image Info Card
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .navigationBarsPadding()
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    AnimatedVisibility(visible = showInfoPanel) {
                        val dims = dimensionsByPage[activeIndex]
                        Surface(
                            color = Color(0xE60F131E),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                            ) {
                                Text(
                                    text = "Image Details",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary
                                )
                                Text(
                                    text = "Resolution: ${dims?.let { BidiFormatter.isolateLtr("${it.first} × ${it.second} px") } ?: "Detecting…"}",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = "Host: ${BidiFormatter.isolateLtr(activeHost)}  •  Item ${BidiFormatter.isolateLtr("${activeIndex + 1}/${cleanUrls.size}")}",
                                    fontSize = 11.5.sp,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = BidiFormatter.isolateLtr(activeUrl),
                                        fontSize = 10.sp,
                                        color = Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = colors.primary.copy(alpha = 0.2f),
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.clickable {
                                            TorrentClientBridge.copyToClipboard(context, activeUrl, "Image URL", "Image URL copied")
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.primary, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy URL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        color = Color(0xCC0D0E14),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle ?: "Tap image to toggle controls • Double-tap or pinch to zoom",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Circular developer avatar loader with graceful monogram fallback.
 */
@Composable
fun DeveloperAvatarImage(
    avatarUrl: String,
    initials: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val imageLoader = remember(context) { NyaaFlowImageLoader.get(context) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(CircleShape)
            .background(colors.primarySubtle)
            .border(2.dp, colors.primary, CircleShape)
    ) {
        val fallback: @Composable () -> Unit = {
            Text(
                text = initials,
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = colors.primary
            )
        }
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(avatarUrl)
                .crossfade(true)
                .build(),
            imageLoader = imageLoader,
            contentDescription = initials,
            contentScale = ContentScale.Crop,
            loading = { fallback() },
            error = { fallback() },
            modifier = Modifier.fillMaxSize()
        )
    }
}
