package com.provideo.feature.folders

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.components.EmptyStatePanel
import com.provideo.core.design.components.VideoListRow
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.VideoFolder
import com.provideo.domain.model.VideoItem
import com.provideo.feature.library.LibraryUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(
    state: LibraryUiState,
    onAddSafFolder: (android.net.Uri) -> Unit,
    onRemoveSafFolder: (String) -> Unit,
    onToggleHideFolder: (String, Boolean) -> Unit,
    onToggleShowHidden: () -> Unit,
    onOpenFolder: (VideoFolder) -> Unit
) {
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
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Folders", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    IconButton(onClick = onToggleShowHidden) {
                        Icon(
                            imageVector = if (state.showHiddenFolders) {
                                Icons.Outlined.Visibility
                            } else {
                                Icons.Outlined.VisibilityOff
                            },
                            contentDescription = "Toggle hidden folders",
                            tint = if (state.showHiddenFolders) ProVideoColors.AccentGold else ProVideoColors.TextSecondary
                        )
                    }
                    IconButton(onClick = { folderPicker.launch(null) }) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = "Add SAF folder",
                            tint = ProVideoColors.AccentGold
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (state.folders.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.Folder,
                title = "No video folders yet",
                message = "Grant media access or manually pick a folder using Storage Access Framework.",
                actionLabel = "Add Folder",
                onAction = { folderPicker.launch(null) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(state.folders, key = { it.path }) { folder ->
                    FolderCard(
                        folder = folder,
                        onClick = { onOpenFolder(folder) },
                        onToggleHidden = { onToggleHideFolder(folder.path, !folder.isHidden) },
                        onRemoveSaf = folder.treeUri?.let { uri -> { onRemoveSafFolder(uri) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderCard(
    folder: VideoFolder,
    onClick: () -> Unit,
    onToggleHidden: () -> Unit,
    onRemoveSaf: (() -> Unit)?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Folder,
                contentDescription = null,
                tint = if (folder.isHidden) ProVideoColors.TextTertiary else ProVideoColors.AccentGold,
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = ProVideoColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (folder.isSafFolder) {
                        Spacer(modifier = Modifier.width(6.dp))
                        BadgePill(text = "SAF", contentColor = ProVideoColors.AccentTeal)
                    }
                    if (folder.isHidden) {
                        Spacer(modifier = Modifier.width(6.dp))
                        BadgePill(text = "Hidden", contentColor = ProVideoColors.TextSecondary)
                    }
                }
                Text(
                    text = "${folder.videoCount} video${if (folder.videoCount == 1) "" else "s"} • ${FormatUtils.formatFileSize(folder.totalSizeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ProVideoColors.TextSecondary
                )
            }
            IconButton(onClick = onToggleHidden) {
                Icon(
                    imageVector = if (folder.isHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = if (folder.isHidden) "Unhide folder" else "Hide folder",
                    tint = ProVideoColors.TextSecondary
                )
            }
            if (onRemoveSaf != null) {
                IconButton(onClick = onRemoveSaf) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove SAF folder",
                        tint = ProVideoColors.AccentCrimson
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderDetailScreen(
    folderName: String,
    videos: List<VideoItem>,
    onBack: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenVideoInfo: (Long) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(folderName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${videos.size} video${if (videos.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProVideoColors.TextSecondary
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (videos.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.Folder,
                title = "No playable videos in folder",
                message = "Try rescanning the library from the Home screen.",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(videos, key = { it.id }) { video ->
                    VideoListRow(
                        video = video,
                        onClick = { onPlayVideo(video) },
                        onToggleFavorite = { onToggleFavorite(video.id) },
                        onMoreClick = { onOpenVideoInfo(video.id) }
                    )
                }
            }
        }
    }
}
