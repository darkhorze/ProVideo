package com.provideo.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.provideo.core.design.components.EmptyStatePanel
import com.provideo.core.design.components.VideoListRow
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.SortOption
import com.provideo.domain.model.SortOrder
import com.provideo.domain.model.VideoItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideosScreen(
    state: LibraryUiState,
    onQueryChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleSortOrder: () -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onToggleUnwatchedOnly: () -> Unit,
    onSetMinResolution: (Int?) -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onOpenVideoInfo: (Long) -> Unit,
    onRescan: () -> Unit
) {
    var sortMenuOpen by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Videos", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "${state.filteredVideos.size} items",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProVideoColors.TextSecondary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onToggleSortOrder) {
                        Icon(
                            imageVector = if (state.filter.sortOrder == SortOrder.ASC) {
                                Icons.Rounded.ArrowUpward
                            } else {
                                Icons.Rounded.ArrowDownward
                            },
                            contentDescription = "Toggle sort order",
                            tint = ProVideoColors.TextSecondary
                        )
                    }
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.Sort,
                            contentDescription = "Sort options",
                            tint = ProVideoColors.AccentGold
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuOpen,
                        onDismissRequest = { sortMenuOpen = false }
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = when (option) {
                                            SortOption.NAME -> "Name"
                                            SortOption.DATE_ADDED -> "Date added"
                                            SortOption.DURATION -> "Duration"
                                            SortOption.SIZE -> "File size"
                                            SortOption.RESOLUTION -> "Resolution"
                                            SortOption.LAST_PLAYED -> "Last played"
                                        },
                                        color = if (option == state.filter.sortOption) {
                                            ProVideoColors.AccentGold
                                        } else {
                                            ProVideoColors.TextPrimary
                                        }
                                    )
                                },
                                onClick = {
                                    onSortChange(option)
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = state.filter.query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                placeholder = { Text("Search titles, filenames, or folders") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.filter.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ProVideoColors.AccentGold,
                    unfocusedBorderColor = ProVideoColors.BorderSubtle,
                    focusedContainerColor = ProVideoColors.SurfaceCard,
                    unfocusedContainerColor = ProVideoColors.SurfaceCard
                )
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = state.filter.onlyFavorites,
                        onClick = onToggleFavoritesOnly,
                        label = { Text("Favorites") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ProVideoColors.AccentGold.copy(alpha = 0.2f),
                            selectedLabelColor = ProVideoColors.AccentGold
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter.onlyUnwatched,
                        onClick = onToggleUnwatchedOnly,
                        label = { Text("Unwatched") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ProVideoColors.AccentGold.copy(alpha = 0.2f),
                            selectedLabelColor = ProVideoColors.AccentGold
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter.minResolutionHeight == 1080,
                        onClick = {
                            onSetMinResolution(if (state.filter.minResolutionHeight == 1080) null else 1080)
                        },
                        label = { Text("1080p+") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ProVideoColors.AccentTeal.copy(alpha = 0.2f),
                            selectedLabelColor = ProVideoColors.AccentTeal
                        )
                    )
                }
                item {
                    FilterChip(
                        selected = state.filter.minResolutionHeight == 2160,
                        onClick = {
                            onSetMinResolution(if (state.filter.minResolutionHeight == 2160) null else 2160)
                        },
                        label = { Text("4K") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ProVideoColors.AccentGold.copy(alpha = 0.2f),
                            selectedLabelColor = ProVideoColors.AccentGold
                        )
                    )
                }
            }

            if (state.filteredVideos.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Rounded.VideoLibrary,
                    title = if (state.allVideos.isEmpty()) "Library is empty" else "No matching videos",
                    message = if (state.allVideos.isEmpty()) {
                        "Tap Rescan after granting media permission or adding a folder."
                    } else {
                        "Try adjusting your search or filter chips."
                    },
                    actionLabel = if (state.allVideos.isEmpty()) "Rescan" else null,
                    onAction = if (state.allVideos.isEmpty()) onRescan else null,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(state.filteredVideos, key = { it.id }) { video ->
                        VideoListRow(
                            video = video,
                            onClick = { onPlayVideo(video) },
                            onToggleFavorite = { onToggleFavorite(video.id) },
                            onMoreClick = { onOpenVideoInfo(video.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }
}
