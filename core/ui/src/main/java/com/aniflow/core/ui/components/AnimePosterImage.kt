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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import java.util.Locale
import kotlin.math.abs

/**
 * High-craft anime poster loader backed by AniList + MyAnimeList (Jikan v4) + Nyaa description images.
 * Strictly renders inside :core:ui so feature modules need zero direct Coil dependencies.
 */
@Composable
fun AnimePosterImage(
    rawTitle: String,
    descriptionHint: String? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    showScoreBadge: Boolean = true,
    allowTapToZoom: Boolean = false,
    onMetadataLoaded: ((AnimeArtworkMetadata) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val brokerState by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val fetchEnabled = brokerState.fetchAnimeArtwork

    var metadata by remember(rawTitle, descriptionHint, fetchEnabled) {
        mutableStateOf<AnimeArtworkMetadata?>(null)
    }
    var isFetching by remember(rawTitle, descriptionHint, fetchEnabled) {
        mutableStateOf(fetchEnabled)
    }
    var showZoomDialog by remember { mutableStateOf(false) }

    LaunchedEffect(rawTitle, descriptionHint, fetchEnabled) {
        if (!fetchEnabled) {
            metadata = null
            isFetching = false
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
                Color(0xFF1E2235) to Color(0xFF2D254B),
                Color(0xFF16282E) to Color(0xFF1B3A32),
                Color(0xFF2B1D32) to Color(0xFF3E2235),
                Color(0xFF252A1A) to Color(0xFF1A252F)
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

    val posterUrl = metadata?.posterUrl
    val score = metadata?.score

    Surface(
        shape = shape,
        color = colors.surfaceVariant,
        border = if (cornerRadius > 0.dp) BorderStroke(1.dp, colors.border) else null,
        modifier = modifier
            .clip(shape)
            .then(
                if (allowTapToZoom && !posterUrl.isNullOrBlank()) {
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
                        colors.primary.copy(alpha = 0.18f),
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
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = if (colors.isDark) colors.primary.copy(alpha = 0.85f) else colors.primary
                    )
                }
            }

            if (!posterUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(posterUrl)
                        .crossfade(220)
                        .scale(Scale.FILL)
                        .build(),
                    contentDescription = metadata?.title?.ifBlank { rawTitle } ?: rawTitle,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    loading = { fallbackContent() },
                    error = { fallbackContent() },
                    modifier = Modifier.fillMaxSize()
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
                        .padding(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(10.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f", score),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showZoomDialog && !posterUrl.isNullOrBlank()) {
        Dialog(
            onDismissRequest = { showZoomDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.88f))
                    .clickable { showZoomDialog = false }
                    .padding(24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = false) {}
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(2f / 3f)
                        ) {
                            SubcomposeAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(posterUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = metadata?.title ?: rawTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black)
                            )
                            IconButton(
                                onClick = { showZoomDialog = false },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = metadata?.title?.ifBlank { rawTitle } ?: rawTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val facts = listOfNotNull(
                                score?.let { "★ %.1f".format(Locale.US, it) },
                                metadata?.episodes?.let { "$it episodes" },
                                metadata?.year?.toString(),
                                metadata?.status
                            ).joinToString(" • ")
                            if (facts.isNotBlank()) {
                                Text(text = facts, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
                            }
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
            contentDescription = initials,
            contentScale = ContentScale.Crop,
            loading = { fallback() },
            error = { fallback() },
            modifier = Modifier.fillMaxSize()
        )
    }
}
