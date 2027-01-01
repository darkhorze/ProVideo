package com.provideo.core.design.components

import android.net.Uri
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.VideoItem

@Composable
fun VideoThumbnail(
    videoUri: String,
    durationMs: Long,
    resolutionLabel: String,
    progressFraction: Float,
    modifier: Modifier = Modifier,
    showOverlayGradient: Boolean = true
) {
    val context = LocalContext.current
    val frameTimeMs = remember(durationMs) {
        if (durationMs > 10_000L) (durationMs * 0.15).toLong().coerceAtMost(30_000L) else 0L
    }
    val model = remember(videoUri, frameTimeMs) {
        ImageRequest.Builder(context)
            .data(Uri.parse(videoUri))
            .videoFrameMillis(frameTimeMs)
            .crossfade(180)
            .build()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ProVideoColors.SurfaceElevated)
    ) {
        Icon(
            imageVector = Icons.Rounded.Movie,
            contentDescription = null,
            tint = ProVideoColors.TextTertiary,
            modifier = Modifier
                .size(28.dp)
                .align(Alignment.Center)
        )

        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (showOverlayGradient) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
        }

        if (resolutionLabel.isNotBlank()) {
            BadgePill(
                text = resolutionLabel,
                containerColor = if (resolutionLabel == "4K") {
                    ProVideoColors.AccentGold
                } else {
                    Color.Black.copy(alpha = 0.72f)
                },
                contentColor = if (resolutionLabel == "4K") {
                    ProVideoColors.OnAccent
                } else {
                    Color.White
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
        }

        if (durationMs > 0L) {
            BadgePill(
                text = FormatUtils.formatDuration(durationMs),
                containerColor = Color.Black.copy(alpha = 0.78f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            )
        }

        if (progressFraction > 0.01f) {
            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter),
                color = ProVideoColors.AccentGold,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
        }
    }
}

@Composable
fun BadgePill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = ProVideoColors.SurfaceHighest,
    contentColor: Color = ProVideoColors.TextPrimary
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun VideoListRow(
    video: VideoItem,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoThumbnail(
            videoUri = video.uri,
            durationMs = video.durationMs,
            resolutionLabel = video.resolutionLabel,
            progressFraction = video.progressFraction,
            modifier = Modifier
                .width(132.dp)
                .aspectRatio(16f / 9f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                color = ProVideoColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = buildString {
                    append(video.folderName)
                    if (video.sizeBytes > 0L) {
                        append(" • ")
                        append(FormatUtils.formatFileSize(video.sizeBytes))
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = ProVideoColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (video.lastPositionMs > 0L && !video.completed) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Resume at ${FormatUtils.formatDuration(video.lastPositionMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ProVideoColors.AccentGold,
                    maxLines = 1
                )
            } else if (video.completed) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Watched",
                    style = MaterialTheme.typography.labelMedium,
                    color = ProVideoColors.AccentTeal,
                    maxLines = 1
                )
            }
        }
        if (onToggleFavorite != null) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (video.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (video.isFavorite) "Remove favorite" else "Add favorite",
                    tint = if (video.isFavorite) ProVideoColors.AccentGold else ProVideoColors.TextTertiary
                )
            }
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = ProVideoColors.TextSecondary
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = ProVideoColors.TextPrimary,
            fontWeight = FontWeight.SemiBold
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = ProVideoColors.AccentGold,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector = Icons.Outlined.PlayCircleOutline,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ProVideoColors.SurfaceCard,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = ProVideoColors.AccentGold,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = ProVideoColors.TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = ProVideoColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(18.dp))
            androidx.compose.material3.Button(
                onClick = onAction,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = ProVideoColors.AccentGold,
                    contentColor = ProVideoColors.OnAccent
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = actionLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
