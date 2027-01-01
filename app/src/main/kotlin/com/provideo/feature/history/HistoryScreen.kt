package com.provideo.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.provideo.core.design.components.EmptyStatePanel
import com.provideo.core.design.components.VideoListRow
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.VideoItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    history: List<VideoItem>,
    onResume: (VideoItem) -> Unit,
    onStartOver: (VideoItem) -> Unit,
    onRemoveEntry: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = ProVideoColors.SurfaceElevated,
            title = { Text("Clear playback history?") },
            text = { Text("This removes saved resume positions and watch timestamps. Your video files will not be deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearHistory()
                    }
                ) {
                    Text("Clear", color = ProVideoColors.AccentCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("History", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteSweep,
                                contentDescription = "Clear history",
                                tint = ProVideoColors.AccentCrimson
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (history.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.History,
                title = "No playback history",
                message = "Videos you play will appear here so you can resume right where you left off.",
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
                items(history, key = { it.id }) { video ->
                    Column {
                        VideoListRow(
                            video = video,
                            onClick = { onResume(video) }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { onStartOver(video) }) {
                                Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("Start over")
                            }
                            TextButton(onClick = { onRemoveEntry(video.id) }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                                Text("Remove", color = ProVideoColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    favorites: List<VideoItem>,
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
                title = { Text("Favorites", style = MaterialTheme.typography.headlineMedium) }
            )
        }
    ) { padding ->
        if (favorites.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.FavoriteBorder,
                title = "No favorites yet",
                message = "Tap the heart icon on any video to keep it handy here.",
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
                items(favorites, key = { it.id }) { video ->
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
