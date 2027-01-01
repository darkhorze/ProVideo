package com.provideo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PlaybackEngineType {
    AUTO,
    MEDIA3,
    LIBVLC
}

enum class EngineRuntimeState {
    IDLE,
    PREPARING,
    BUFFERING,
    READY,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR
}

enum class TrackType {
    VIDEO,
    AUDIO,
    SUBTITLE
}

@Serializable
data class TrackInfo(
    val id: String,
    val type: TrackType,
    val label: String,
    val language: String? = null,
    val codec: String? = null,
    val channels: Int? = null,
    val bitrate: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val isSelected: Boolean = false,
    val isExternal: Boolean = false
)

@Serializable
data class PlaybackError(
    val code: String,
    val title: String,
    val message: String,
    val engine: PlaybackEngineType,
    val recoverable: Boolean = true,
    val suggestFallbackTo: PlaybackEngineType? = null
)

data class PlaybackCapabilities(
    val engine: PlaybackEngineType,
    val supportsHls: Boolean,
    val supportsDash: Boolean,
    val supportsRtsp: Boolean,
    val supportsSmb: Boolean,
    val supportsFtpSftp: Boolean,
    val supportsHardwareDecoding: Boolean,
    val supportsSoftwareDecoding: Boolean,
    val supportsSpeedControl: Boolean,
    val minSpeed: Float,
    val maxSpeed: Float,
    val supportsExternalSubtitles: Boolean,
    val supportsAssStyling: Boolean,
    val supportsSubtitleDelay: Boolean,
    val supportsAudioDelay: Boolean,
    val supportsEqualizer: Boolean,
    val supportsVirtualSurround: Boolean,
    val supportsDynamicRangeCompression: Boolean,
    val supportsPip: Boolean,
    val supportsBackgroundPlayback: Boolean,
    val supportsCustomAspectRatio: Boolean,
    val equalizerBands: Int = 5
)

data class PlaybackSnapshot(
    val activeEngine: PlaybackEngineType = PlaybackEngineType.MEDIA3,
    val state: EngineRuntimeState = EngineRuntimeState.IDLE,
    val currentUri: String? = null,
    val currentTitle: String = "",
    val videoId: Long? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val videoRotation: Int = 0,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val frameRate: Float = 0f,
    val tracks: List<TrackInfo> = emptyList(),
    val subtitleDelayMs: Long = 0L,
    val audioDelayMs: Long = 0L,
    val activeCueText: String? = null,
    val audioSessionId: Int = 0,
    val isHardwareAccelerated: Boolean? = null,
    val error: PlaybackError? = null
)

data class MediaSourceRequest(
    val uri: String,
    val title: String,
    val videoId: Long? = null,
    val startPositionMs: Long = 0L,
    val headers: Map<String, String> = emptyMap(),
    val mimeType: String? = null,
    val externalSubtitles: List<ExternalSubtitleRequest> = emptyList(),
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val preferHardwareDecoding: Boolean = true,
    val startPlaying: Boolean = true
)

data class ExternalSubtitleRequest(
    val uri: String,
    val label: String,
    val language: String? = null,
    val mimeType: String? = null
)
