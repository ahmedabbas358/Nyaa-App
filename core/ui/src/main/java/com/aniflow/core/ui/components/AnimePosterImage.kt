package com.aniflow.core.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.AnimeArtworkMetadata
import com.aniflow.core.ui.util.AnimeArtworkRepository
import com.aniflow.core.ui.util.NyaaFlowImageLoader
import com.aniflow.core.ui.util.TorrentClientBridge
import java.util.Locale
import kotlin.math.abs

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
 * Fullscreen multi-image swipeable lightbox with per-page pinch-to-zoom (1x–4x),
 * pan clamping, double-tap zoom toggle, `1 / N` counter, and Share / Open actions.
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
    val colors = AniFlowTheme.colors
    val imageLoader = remember(context) { NyaaFlowImageLoader.get(context) }
    val safeStart = initialIndex.coerceIn(0, cleanUrls.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart) { cleanUrls.size }
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    val activeUrl = cleanUrls[pagerState.currentPage.coerceIn(0, cleanUrls.lastIndex)]

    LaunchedEffect(pagerState.currentPage) {
        currentPageScale = 1f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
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

                LaunchedEffect(scale, pagerState.currentPage) {
                    if (page == pagerState.currentPage) {
                        currentPageScale = scale
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(pageUrl) {
                            detectTapGestures(
                                onTap = { if (scale <= 1.05f) onDismiss() },
                                onDoubleTap = {
                                    if (scale > 1.2f) {
                                        scale = 1f
                                        offsetX = 0f
                                        offsetY = 0f
                                    } else {
                                        scale = 2.4f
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
                            .crossfade(true)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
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

            // Top bar: Counter + Share / Open + Close
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (cleanUrls.size > 1) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${cleanUrls.size}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = { TorrentClientBridge.shareText(context, title, activeUrl) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share image link", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = { TorrentClientBridge.openWebPage(context, activeUrl) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Open image", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }

            // Bottom metadata caption
            Surface(
                color = Color(0xCC0D0E14),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .padding(16.dp)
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
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.primary
                        )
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
