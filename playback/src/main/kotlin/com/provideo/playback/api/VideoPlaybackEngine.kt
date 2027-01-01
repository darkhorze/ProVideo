package com.provideo.playback.api

import android.view.View
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.ExternalSubtitleRequest
import com.provideo.domain.model.MediaSourceRequest
import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.PlaybackSnapshot
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.TrackInfo
import kotlinx.coroutines.flow.StateFlow

/**
 * Unified playback engine abstraction implemented by both Media3 ExoPlayer and LibVLC.
 * Callers must inspect [capabilities] before assuming engine-specific features exist.
 */
interface VideoPlaybackEngine {
    val engineType: PlaybackEngineType
    val capabilities: PlaybackCapabilities
    val state: StateFlow<PlaybackSnapshot>

    fun prepare(request: MediaSourceRequest)
    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun seekBy(deltaMs: Long)
    fun setPlaybackSpeed(speed: Float)
    fun setVolume(volume: Float)
    fun getAvailableTracks(): List<TrackInfo>
    fun selectAudioTrack(trackId: String)
    fun selectSubtitleTrack(trackId: String?)
    fun addExternalSubtitle(subtitle: ExternalSubtitleRequest)
    fun setSubtitleDelay(delayMs: Long)
    fun setAudioDelay(delayMs: Long)
    fun setSubtitleStyle(style: SubtitleStyle)
    fun setAspectRatio(mode: AspectRatioMode, customScale: Float = 1.0f)
    fun applyAudioSettings(settings: AudioSettings)
    fun getEqualizerBands(): List<EqBand>
    fun attachVideoView(container: View)
    fun detachVideoView()
    fun setKeepScreenOn(keepOn: Boolean)
    fun stop()
    fun release()
}
