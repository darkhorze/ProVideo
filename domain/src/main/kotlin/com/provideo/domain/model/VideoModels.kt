package com.provideo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class VideoSource {
    MEDIA_STORE,
    SAF,
    NETWORK
}

data class VideoItem(
    val id: Long,
    val uri: String,
    val title: String,
    val fileName: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val mimeType: String = "video/*",
    val source: VideoSource = VideoSource.MEDIA_STORE,
    val isFavorite: Boolean = false,
    val lastPositionMs: Long = 0L,
    val lastPlayedAtMs: Long = 0L,
    val completed: Boolean = false,
    val preferredEngine: PlaybackEngineType? = null
) {
    val resolutionLabel: String
        get() = when {
            width >= 3840 || height >= 2160 -> "4K"
            width >= 2560 || height >= 1440 -> "1440p"
            width >= 1920 || height >= 1080 -> "1080p"
            width >= 1280 || height >= 720 -> "720p"
            width >= 854 || height >= 480 -> "480p"
            width > 0 && height > 0 -> "${width}x${height}"
            else -> ""
        }

    val progressFraction: Float
        get() = if (durationMs > 0L && lastPositionMs > 0L) {
            (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

data class VideoFolder(
    val path: String,
    val name: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val latestDateAddedSec: Long,
    val isHidden: Boolean = false,
    val isSafFolder: Boolean = false,
    val treeUri: String? = null
)

enum class SortOption {
    NAME,
    DATE_ADDED,
    DURATION,
    SIZE,
    RESOLUTION,
    LAST_PLAYED
}

enum class SortOrder {
    ASC,
    DESC
}

data class VideoFilter(
    val query: String = "",
    val folderPath: String? = null,
    val onlyFavorites: Boolean = false,
    val onlyWatched: Boolean = false,
    val onlyUnwatched: Boolean = false,
    val minResolutionHeight: Int? = null,
    val includeHiddenFolders: Boolean = false,
    val sortOption: SortOption = SortOption.DATE_ADDED,
    val sortOrder: SortOrder = SortOrder.DESC
)

data class SkipPoints(
    val videoId: Long,
    val introStartMs: Long? = null,
    val introEndMs: Long? = null,
    val outroStartMs: Long? = null
)
