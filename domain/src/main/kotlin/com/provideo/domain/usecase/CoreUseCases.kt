package com.provideo.domain.usecase

import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.SortOption
import com.provideo.domain.model.SortOrder
import com.provideo.domain.model.StreamProtocol
import com.provideo.domain.model.VideoFilter
import com.provideo.domain.model.VideoItem
import java.net.URI
import javax.inject.Inject

class FilterAndSortVideosUseCase @Inject constructor() {
    operator fun invoke(
        videos: List<VideoItem>,
        filter: VideoFilter,
        hiddenFolderPaths: Set<String> = emptySet()
    ): List<VideoItem> {
        val normalizedQuery = filter.query.trim().lowercase()
        val filtered = videos.filter { video ->
            val hidden = video.folderPath in hiddenFolderPaths
            if (hidden && !filter.includeHiddenFolders && filter.folderPath != video.folderPath) {
                return@filter false
            }
            if (filter.folderPath != null && video.folderPath != filter.folderPath) {
                return@filter false
            }
            if (filter.onlyFavorites && !video.isFavorite) {
                return@filter false
            }
            if (filter.onlyWatched && !video.completed) {
                return@filter false
            }
            if (filter.onlyUnwatched && (video.completed || video.lastPositionMs > 0L)) {
                return@filter false
            }
            if (filter.minResolutionHeight != null &&
                video.height < filter.minResolutionHeight &&
                video.width < filter.minResolutionHeight
            ) {
                return@filter false
            }
            if (normalizedQuery.isNotEmpty()) {
                val matchesTitle = video.title.lowercase().contains(normalizedQuery)
                val matchesFile = video.fileName.lowercase().contains(normalizedQuery)
                val matchesFolder = video.folderName.lowercase().contains(normalizedQuery)
                if (!matchesTitle && !matchesFile && !matchesFolder) return@filter false
            }
            true
        }

        val comparator: Comparator<VideoItem> = when (filter.sortOption) {
            SortOption.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            SortOption.DATE_ADDED -> compareBy { it.dateAddedSec }
            SortOption.DURATION -> compareBy { it.durationMs }
            SortOption.SIZE -> compareBy { it.sizeBytes }
            SortOption.RESOLUTION -> compareBy<VideoItem> { it.width.toLong() * it.height.toLong() }
            SortOption.LAST_PLAYED -> compareBy { it.lastPlayedAtMs }
        }

        return if (filter.sortOrder == SortOrder.ASC) {
            filtered.sortedWith(comparator)
        } else {
            filtered.sortedWith(comparator.reversed())
        }
    }
}

class ResolveStreamProtocolUseCase @Inject constructor() {
    operator fun invoke(rawUrl: String): StreamProtocol? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase() ?: return null
        val path = (parsed.path ?: "").lowercase()
        return when (scheme) {
            "http" -> when {
                path.endsWith(".m3u8") || path.contains(".m3u8?") -> StreamProtocol.HLS
                path.endsWith(".mpd") -> StreamProtocol.DASH
                else -> StreamProtocol.HTTP
            }
            "https" -> when {
                path.endsWith(".m3u8") || path.contains(".m3u8?") -> StreamProtocol.HLS
                path.endsWith(".mpd") -> StreamProtocol.DASH
                else -> StreamProtocol.HTTPS
            }
            "rtsp", "rtsps" -> StreamProtocol.RTSP
            "smb" -> StreamProtocol.SMB
            "ftp", "ftps" -> StreamProtocol.FTP
            "sftp" -> StreamProtocol.SFTP
            else -> null
        }
    }

    fun isValidStreamUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme !in SUPPORTED_SCHEMES) return false
        return !parsed.host.isNullOrBlank()
    }

    fun recommendEngineForProtocol(
        protocol: StreamProtocol?,
        userDefault: PlaybackEngineType,
        perVideoPreference: PlaybackEngineType?,
        libVlcAvailable: Boolean
    ): PlaybackEngineType {
        if (perVideoPreference != null && perVideoPreference != PlaybackEngineType.AUTO) {
            return if (perVideoPreference == PlaybackEngineType.LIBVLC && !libVlcAvailable) {
                PlaybackEngineType.MEDIA3
            } else {
                perVideoPreference
            }
        }
        if (userDefault != PlaybackEngineType.AUTO) {
            return if (userDefault == PlaybackEngineType.LIBVLC && !libVlcAvailable) {
                PlaybackEngineType.MEDIA3
            } else {
                userDefault
            }
        }
        return when (protocol) {
            StreamProtocol.SMB, StreamProtocol.FTP, StreamProtocol.SFTP ->
                if (libVlcAvailable) PlaybackEngineType.LIBVLC else PlaybackEngineType.MEDIA3
            else -> PlaybackEngineType.MEDIA3
        }
    }

    companion object {
        private val SUPPORTED_SCHEMES = setOf(
            "http", "https", "rtsp", "rtsps", "smb", "ftp", "ftps", "sftp"
        )
    }
}

object EqPresetCurves {
    /**
     * Returns millibel offsets scaled into [minLevelMb, maxLevelMb] for an N-band equalizer.
     */
    fun gainsForPreset(
        preset: EqPreset,
        bandCount: Int,
        minLevelMb: Int,
        maxLevelMb: Int
    ): List<Int> {
        if (bandCount <= 0) return emptyList()
        val normalizedCurve: List<Float> = when (preset) {
            EqPreset.NORMAL -> List(bandCount) { 0f }
            EqPreset.CINEMA -> sampleCurve(listOf(0.42f, 0.22f, -0.05f, 0.28f, 0.36f), bandCount)
            EqPreset.BASS -> sampleCurve(listOf(0.75f, 0.55f, 0.15f, -0.05f, 0.0f), bandCount)
            EqPreset.TREBLE -> sampleCurve(listOf(-0.10f, 0.0f, 0.15f, 0.45f, 0.72f), bandCount)
            EqPreset.VOCAL -> sampleCurve(listOf(-0.20f, 0.05f, 0.52f, 0.42f, 0.05f), bandCount)
            EqPreset.NIGHT -> sampleCurve(listOf(-0.35f, -0.10f, 0.25f, 0.10f, -0.25f), bandCount)
            EqPreset.HEADPHONE -> sampleCurve(listOf(0.32f, 0.18f, 0.0f, 0.22f, 0.35f), bandCount)
            EqPreset.CUSTOM -> List(bandCount) { 0f }
        }
        return normalizedCurve.map { factor ->
            val raw = if (factor >= 0f) factor * maxLevelMb else factor * -minLevelMb
            raw.toInt().coerceIn(minLevelMb, maxLevelMb)
        }
    }

    private fun sampleCurve(anchors: List<Float>, count: Int): List<Float> {
        if (count == 1) return listOf(anchors[anchors.size / 2])
        if (count == anchors.size) return anchors
        return List(count) { i ->
            val pos = i.toFloat() / (count - 1).toFloat() * (anchors.size - 1)
            val lo = pos.toInt().coerceIn(0, anchors.lastIndex)
            val hi = (lo + 1).coerceIn(0, anchors.lastIndex)
            val t = pos - lo
            anchors[lo] * (1f - t) + anchors[hi] * t
        }
    }
}
