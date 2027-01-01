package com.provideo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppThemeMode {
    AMOLED_DARK,
    DARK
}

@Serializable
enum class OrientationPreference {
    AUTO,
    SENSOR_LANDSCAPE,
    PORTRAIT,
    SYSTEM
}

@Serializable
enum class StreamProtocol {
    HTTP,
    HTTPS,
    HLS,
    DASH,
    RTSP,
    SMB,
    FTP,
    SFTP
}

data class NetworkStreamItem(
    val id: Long = 0L,
    val title: String,
    val url: String,
    val protocol: StreamProtocol,
    val username: String? = null,
    val hasStoredPassword: Boolean = false,
    val isFavorite: Boolean = false,
    val lastPlayedAtMs: Long = 0L
)

@Serializable
data class GestureSettings(
    val singleTapToggleControls: Boolean = true,
    val doubleTapPlayPause: Boolean = true,
    val doubleTapSeek: Boolean = true,
    val verticalLeftBrightness: Boolean = true,
    val verticalRightVolume: Boolean = true,
    val horizontalSeek: Boolean = true,
    val longPressSpeedBoost: Boolean = true,
    val pinchZoom: Boolean = true,
    val twoFingerVerticalZoomReset: Boolean = false,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val hapticsEnabled: Boolean = true
)

@Serializable
data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.AMOLED_DARK,
    val appLanguage: String = "system",
    val defaultEngine: PlaybackEngineType = PlaybackEngineType.AUTO,
    val autoFallbackEnabled: Boolean = true,
    val hardwareDecoding: Boolean = true,
    val softwareDecodingFallback: Boolean = true,
    val resumePlayback: Boolean = true,
    val autoPipEnabled: Boolean = true,
    val backgroundPlaybackEnabled: Boolean = true,
    val autoHideControlsMs: Long = 3500L,
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.ORIGINAL,
    val defaultOrientation: OrientationPreference = OrientationPreference.SENSOR_LANDSCAPE,
    val defaultCinemaPreset: CinemaPreset = CinemaPreset.OFF,
    val preferredSubtitleLanguage: String = "en",
    val preferredAudioLanguage: String = "en",
    val openSubtitlesProxyUrl: String = "",
    val scanHiddenFolders: Boolean = false,
    val startupTab: String = "home",
    val gestureSettings: GestureSettings = GestureSettings(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val audioSettings: AudioSettings = AudioSettings(),
    val cinemaConfig: CinemaConfig = CinemaConfig(),
    val vlcNetworkCachingMs: Int = 1500,
    val vlcHardwareAccelMode: String = "auto"
)
