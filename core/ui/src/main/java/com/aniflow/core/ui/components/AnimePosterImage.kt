package com.aniflow.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.aniflow.core.common.util.AnimeTitleCleaner
import com.aniflow.core.ui.settings.AppBrokerPreferences
import com.aniflow.core.ui.theme.AniFlowTheme
import com.aniflow.core.ui.util.AnimeArtworkMetadata
import com.aniflow.core.ui.util.AnimeArtworkRepository
import java.util.Locale
import kotlin.math.abs

/**
 * High-craft anime poster loader backed by MyAnimeList (Jikan v4) + Nyaa embedded image fallback.
 * Strictly renders inside :core:ui so feature modules need zero direct Coil dependencies.
 */
@Composable
fun AnimePosterImage(
    rawTitle: String,
    descriptionHint: String? = null,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    showScoreBadge: Boolean = true,
    onMetadataLoaded: ((AnimeArtworkMetadata) -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = AniFlowTheme.colors
    val brokerState by remember { AppBrokerPreferences.getInstance(context) }.state.collectAsState()
    val fetchEnabled = brokerState.fetchAnimeArtwork

    var metadata by remember(rawTitle, descriptionHint, fetchEnabled) {
        mutableStateOf<AnimeArtworkMetadata?>(null)
    }

    LaunchedEffect(rawTitle, descriptionHint, fetchEnabled) {
        if (!fetchEnabled) {
            metadata = null
            return@LaunchedEffect
        }
        val resolved = AnimeArtworkRepository.resolve(
            context = context,
            rawTitle = rawTitle,
            descriptionHint = descriptionHint
        )
        metadata = resolved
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
    val gradientColors = remember(rawTitle, colors.isDark, colors.primary) {
        val palette = if (colors.isDark) {
            listOf(
                Color(0xFF1F2335) to Color(0xFF2D2548),
                Color(0xFF18292F) to Color(0xFF1D3B32),
                Color(0xFF2C1E33) to Color(0xFF3E2235),
                Color(0xFF262A1B) to Color(0xFF1A252E)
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
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.clip(shape)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val fallbackContent: @Composable () -> Unit = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(gradientColors))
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
                        .crossfade(250)
                        .build(),
                    contentDescription = metadata?.title?.ifBlank { rawTitle } ?: rawTitle,
                    contentScale = ContentScale.Crop,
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
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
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
