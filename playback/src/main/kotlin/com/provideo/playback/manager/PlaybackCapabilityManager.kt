package com.provideo.playback.manager

import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackCapabilityManager @Inject constructor() {
    val media3Capabilities: PlaybackCapabilities = PlaybackCapabilities(
        engine = PlaybackEngineType.MEDIA3,
        supportsHls = true,
        supportsDash = true,
        supportsRtsp = true,
        supportsSmb = false,
        supportsFtpSftp = false,
        supportsHardwareDecoding = true,
        supportsSoftwareDecoding = true,
        supportsSpeedControl = true,
        minSpeed = 0.25f,
        maxSpeed = 4.0f,
        supportsExternalSubtitles = true,
        supportsAssStyling = false, // ExoPlayer renders basic SSA/ASS text; full styling requires LibVLC
        supportsSubtitleDelay = false, // Not natively supported by stock Media3 renderer without custom offset wrapper
        supportsAudioDelay = false,
        supportsEqualizer = true, // Via Android AudioEffect attached to ExoPlayer audioSessionId
        supportsVirtualSurround = true, // Via Android Virtualizer where device supports it
        supportsDynamicRangeCompression = true, // Via Android DynamicsProcessing/LoudnessEnhancer where available
        supportsPip = true,
        supportsBackgroundPlayback = true,
        supportsCustomAspectRatio = true,
        equalizerBands = 5
    )

    val libVlcCapabilities: PlaybackCapabilities = PlaybackCapabilities(
        engine = PlaybackEngineType.LIBVLC,
        supportsHls = true,
        supportsDash = true,
        supportsRtsp = true,
        supportsSmb = true,
        supportsFtpSftp = true,
        supportsHardwareDecoding = true,
        supportsSoftwareDecoding = true,
        supportsSpeedControl = true,
        minSpeed = 0.25f,
        maxSpeed = 4.0f,
        supportsExternalSubtitles = true,
        supportsAssStyling = true,
        supportsSubtitleDelay = true,
        supportsAudioDelay = true,
        supportsEqualizer = true,
        supportsVirtualSurround = false, // Uses LibVLC audio filter/eq without claiming Dolby/DTS
        supportsDynamicRangeCompression = true,
        supportsPip = true,
        supportsBackgroundPlayback = true,
        supportsCustomAspectRatio = true,
        equalizerBands = 10
    )

    fun capabilitiesFor(engine: PlaybackEngineType): PlaybackCapabilities = when (engine) {
        PlaybackEngineType.LIBVLC -> libVlcCapabilities
        PlaybackEngineType.MEDIA3, PlaybackEngineType.AUTO -> media3Capabilities
    }

    fun isLibVlcAvailable(): Boolean = runCatching {
        Class.forName("org.videolan.libvlc.LibVLC")
        true
    }.getOrDefault(false)
}
