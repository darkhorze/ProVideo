package com.provideo.feature.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.provideo.core.common.FormatUtils
import com.provideo.core.common.PermissionHelper
import com.provideo.core.design.components.EmptyStatePanel
import com.provideo.core.design.components.SectionHeader
import com.provideo.core.design.components.VideoListRow
import com.provideo.core.design.components.VideoThumbnail
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.VideoItem
import com.provideo.feature.library.LibraryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: LibraryUiState,
    onPermissionResult: () -> Unit,
    onRefreshScan: () -> Unit,
    onAddSafFolder: (android.net.Uri) -> Unit,
    onPlayVideo: (VideoItem, Long?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenVideoInfo: (Long) -> Unit,
    onOpenAllVideos: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenNetworkStream: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenCinemaSettings: () -> Unit
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionResult()
    }
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onAddSafFolder(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = ProVideoColors.TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Pro",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = ProVideoColors.AccentGold
                        )
                        Text(
                            text = "Video",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ProVideoColors.TextPrimary
                        )
                    }
                },
                actions = {
                    if (state.isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp,
                            color = ProVideoColors.AccentGold
                        )
                    } else {
                        IconButton(onClick = onRefreshScan) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan library",
                                tint = ProVideoColors.TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = { folderPicker.launch(null) }) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = "Add folder",
                            tint = ProVideoColors.TextSecondary
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            if (!state.hasPermission) {
                item {
                    PermissionBannerCard(
                        title = "Access your local videos",
                        message = "Grant media access so ProVideo can discover your videos, build thumbnails, and track playback history locally.",
                        buttonLabel = "Grant Access",
                        onClick = {
                            permissionLauncher.launch(PermissionHelper.requiredVideoPermissions())
                        }
                    )
                }
            } else if (state.hasPartialAccessOnly) {
                item {
                    PermissionBannerCard(
                        title = "Limited video access active",
                        message = "You granted access to selected videos only. You can allow all videos or add folders manually using the folder picker.",
                        buttonLabel = "Update Access",
                        onClick = {
                            permissionLauncher.launch(PermissionHelper.requiredVideoPermissions())
                        }
                    )
                }
            }

            // Quick Actions Row
            item {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        QuickActionChip(
                            icon = Icons.Outlined.Theaters,
                            label = "Cinema",
                            accent = ProVideoColors.AccentGold,
                            onClick = onOpenCinemaSettings
                        )
                    }
                    item {
                        QuickActionChip(
                            icon = Icons.Outlined.Public,
                            label = "Stream",
                            accent = ProVideoColors.AccentTeal,
                            onClick = onOpenNetworkStream
                        )
                    }
                    item {
                        QuickActionChip(
                            icon = Icons.Outlined.Equalizer,
                            label = "Equalizer",
                            accent = Color(0xFF9FB4FF),
                            onClick = onOpenEqualizer
                        )
                    }
                    item {
                        QuickActionChip(
                            icon = Icons.Outlined.FavoriteBorder,
                            label = "Favorites",
                            accent = ProVideoColors.AccentAmber,
                            onClick = onOpenFavorites
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Hero Resume Card if available
            state.continueWatching.firstOrNull()?.let { latest ->
                item {
                    HeroContinueCard(
                        video = latest,
                        onPlay = { onPlayVideo(latest, latest.lastPositionMs) }
                    )
                }
            }

            // Continue Watching Carousel
            if (state.continueWatching.size > 1) {
                item {
                    SectionHeader(title = "Continue Watching")
                }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.continueWatching.drop(1), key = { "cw_${it.id}" }) { video ->
                            ContinueCard(
                                video = video,
                                onClick = { onPlayVideo(video, video.lastPositionMs) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // Recently Added
            if (state.recentlyAdded.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = "Recently Added",
                        actionLabel = "See All",
                        onActionClick = onOpenAllVideos
                    )
                }
                items(state.recentlyAdded, key = { "ra_${it.id}" }) { video ->
                    VideoListRow(
                        video = video,
                        onClick = { onPlayVideo(video, null) },
                        onToggleFavorite = { onToggleFavorite(video.id) },
                        onMoreClick = { onOpenVideoInfo(video.id) }
                    )
                }
            } else if (state.hasPermission && !state.isScanning) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.VideoLibrary,
                        title = "No videos found",
                        message = "Copy videos onto your device, add a folder using Storage Access Framework, or open a network stream.",
                        actionLabel = "Open Stream",
                        onAction = onOpenNetworkStream
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBannerCard(
    title: String,
    message: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = ProVideoColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ProVideoColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ProVideoColors.AccentGold,
                    contentColor = ProVideoColors.OnAccent
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(text = buttonLabel, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = ProVideoColors.SurfaceCard,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = ProVideoColors.TextPrimary
            )
        }
    }
}

@Composable
private fun HeroContinueCard(
    video: VideoItem,
    onPlay: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onPlay),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            VideoThumbnail(
                videoUri = video.uri,
                durationMs = video.durationMs,
                resolutionLabel = video.resolutionLabel,
                progressFraction = video.progressFraction,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONTINUE WATCHING",
                        style = MaterialTheme.typography.labelSmall,
                        color = ProVideoColors.AccentGold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = ProVideoColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${FormatUtils.formatDuration(video.lastPositionMs)} watched • ${video.folderName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ProVideoColors.TextSecondary,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ProVideoColors.AccentGold,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Resume playback",
                            tint = ProVideoColors.OnAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(
    video: VideoItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(184.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        VideoThumbnail(
            videoUri = video.uri,
            durationMs = video.durationMs,
            resolutionLabel = video.resolutionLabel,
            progressFraction = video.progressFraction,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = video.title,
            style = MaterialTheme.typography.bodyMedium,
            color = ProVideoColors.TextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = FormatUtils.formatDuration(video.lastPositionMs) + " left",
            style = MaterialTheme.typography.labelMedium,
            color = ProVideoColors.AccentGold,
            maxLines = 1
        )
    }
}
