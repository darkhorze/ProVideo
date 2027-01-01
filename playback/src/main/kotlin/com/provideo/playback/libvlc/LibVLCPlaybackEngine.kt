package com.provideo.playback.libvlc

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EngineRuntimeState
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.ExternalSubtitleRequest
import com.provideo.domain.model.MediaSourceRequest
import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.PlaybackError
import com.provideo.domain.model.PlaybackSnapshot
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.TrackInfo
import com.provideo.domain.model.TrackType
import com.provideo.playback.api.VideoPlaybackEngine
import com.provideo.playback.audio.LibVLCEqualizerAdapter
import com.provideo.playback.manager.PlaybackCapabilityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

class LibVLCPlaybackEngine(
    private val context: Context,
    private val capabilityManager: PlaybackCapabilityManager,
    private val networkCachingMs: Int = 1500
) : VideoPlaybackEngine {

    override val engineType: PlaybackEngineType = PlaybackEngineType.LIBVLC
    override val capabilities: PlaybackCapabilities = capabilityManager.libVlcCapabilities

    private val mainHandler = Handler(Looper.getMainLooper())
    private val eqAdapter = LibVLCEqualizerAdapter()
    private val _state = MutableStateFlow(PlaybackSnapshot(activeEngine = engineType))
    override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var videoLayout: VLCVideoLayout? = null
    private var pendingStartPositionMs: Long = 0L
    private var pendingStartPlaying: Boolean = true
    private var currentAudioSettings: AudioSettings = AudioSettings()
    private var currentAspectMode: AspectRatioMode = AspectRatioMode.ORIGINAL
    private var currentCustomScale: Float = 1.0f
    private var keepScreenOnFlag: Boolean = true
    private var subtitleDelayMs: Long = 0L
    private var audioDelayMs: Long = 0L
    private var currentRequest: MediaSourceRequest? = null

    private val progressTicker = object : Runnable {
        override fun run() {
            val mp = mediaPlayer ?: return
            if (mp.isPlaying) {
                val pos = mp.time.coerceAtLeast(0L)
                val dur = mp.length.coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = if (dur > 0L) dur else it.durationMs,
                        isPlaying = true
                    )
                }
                refreshTracks()
                mainHandler.postDelayed(this, PROGRESS_INTERVAL_MS)
            }
        }
    }

    private fun ensurePlayer(preferHardware: Boolean): MediaPlayer {
        val existing = mediaPlayer
        if (existing != null) return existing

        val options = arrayListOf(
            "--no-drop-late-frames",
            "--no-skip-frames",
            "--network-caching=${networkCachingMs.coerceIn(300, 10_000)}",
            "--file-caching=500",
            "--audio-time-stretch",
            "-vvv".takeIf { false } ?: "--verbose=0"
        )
        val vlc = LibVLC(context.applicationContext, options)
        val mp = MediaPlayer(vlc)
        mp.setEventListener { event ->
            mainHandler.post { handleVlcEvent(event, preferHardware) }
        }
        libVlc = vlc
        mediaPlayer = mp
        videoLayout?.let { layout ->
            mp.attachViews(layout, null, true, false)
            applyAspectRatio()
        }
        return mp
    }

    private fun handleVlcEvent(event: MediaPlayer.Event, preferHardware: Boolean) {
        val mp = mediaPlayer ?: return
        when (event.type) {
            MediaPlayer.Event.Opening -> {
                _state.update {
                    it.copy(
                        state = EngineRuntimeState.PREPARING,
                        isHardwareAccelerated = preferHardware,
                        error = null
                    )
                }
            }
            MediaPlayer.Event.Buffering -> {
                val buffering = event.buffering
                _state.update {
                    it.copy(
                        state = if (buffering < 100f && !mp.isPlaying) {
                            EngineRuntimeState.BUFFERING
                        } else if (mp.isPlaying) {
                            EngineRuntimeState.PLAYING
                        } else it.state
                    )
                }
            }
            MediaPlayer.Event.Playing -> {
                if (pendingStartPositionMs > 0L) {
                    val target = pendingStartPositionMs
                    pendingStartPositionMs = 0L
                    mp.time = target
                }
                if (!pendingStartPlaying) {
                    pendingStartPlaying = true
                    mp.pause()
                }
                eqAdapter.apply(mp, currentAudioSettings)
                if (subtitleDelayMs != 0L) mp.setSpuDelay(subtitleDelayMs * 1000L)
                if (audioDelayMs != 0L) mp.setAudioDelay(audioDelayMs * 1000L)
                refreshTracks()
                _state.update {
                    it.copy(
                        state = EngineRuntimeState.PLAYING,
                        isPlaying = true,
                        durationMs = mp.length.takeIf { d -> d > 0L } ?: it.durationMs,
                        error = null
                    )
                }
                restartTicker()
            }
            MediaPlayer.Event.Paused -> {
                mainHandler.removeCallbacks(progressTicker)
                _state.update { it.copy(state = EngineRuntimeState.PAUSED, isPlaying = false) }
            }
            MediaPlayer.Event.EndReached -> {
                mainHandler.removeCallbacks(progressTicker)
                _state.update {
                    it.copy(
                        state = EngineRuntimeState.ENDED,
                        isPlaying = false,
                        positionMs = it.durationMs
                    )
                }
            }
            MediaPlayer.Event.EncounteredError -> {
                mainHandler.removeCallbacks(progressTicker)
                _state.update {
                    it.copy(
                        state = EngineRuntimeState.ERROR,
                        isPlaying = false,
                        error = PlaybackError(
                            code = "LIBVLC_ERROR",
                            title = "LibVLC playback error",
                            message = "LibVLC encountered an error playing this media. Check format, URI access, or stream credentials.",
                            engine = engineType,
                            recoverable = true,
                            suggestFallbackTo = PlaybackEngineType.MEDIA3
                        )
                    )
                }
            }
            MediaPlayer.Event.LengthChanged -> {
                val dur = event.lengthChanged
                if (dur > 0L) _state.update { it.copy(durationMs = dur) }
            }
            MediaPlayer.Event.TimeChanged -> {
                _state.update { it.copy(positionMs = event.timeChanged.coerceAtLeast(0L)) }
            }
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESDeleted,
            MediaPlayer.Event.ESSelected -> {
                refreshTracks()
            }
        }
    }

    override fun prepare(request: MediaSourceRequest) {
        currentRequest = request
        pendingStartPositionMs = request.startPositionMs.coerceAtLeast(0L)
        pendingStartPlaying = request.startPlaying

        val mp = ensurePlayer(request.preferHardwareDecoding)
        val vlc = libVlc ?: return

        val uri = Uri.parse(request.uri)
        val media = if (uri.scheme == "content" || uri.scheme == "file") {
            Media(vlc, uri)
        } else {
            Media(vlc, request.uri)
        }
        media.setHWDecoderEnabled(request.preferHardwareDecoding, false)
        request.externalSubtitles.forEach { sub ->
            runCatching {
                media.addSlave(IMedia.Slave(IMedia.Slave.Type.Subtitle, 4, sub.uri))
            }
        }

        _state.update {
            it.copy(
                activeEngine = engineType,
                state = EngineRuntimeState.PREPARING,
                currentUri = request.uri,
                currentTitle = request.title,
                videoId = request.videoId,
                positionMs = request.startPositionMs,
                error = null
            )
        }
        mp.media = media
        media.release()
        mp.play()
    }

    override fun play() {
        mediaPlayer?.play()
    }

    override fun pause() {
        mediaPlayer?.pause()
    }

    override fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) mp.pause() else mp.play()
    }

    override fun seekTo(positionMs: Long) {
        val mp = mediaPlayer ?: return
        val target = positionMs.coerceAtLeast(0L)
        mp.time = target
        _state.update { it.copy(positionMs = target) }
    }

    override fun seekBy(deltaMs: Long) {
        val mp = mediaPlayer ?: return
        val dur = mp.length.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (mp.time + deltaMs).coerceIn(0L, dur)
        mp.time = target
        _state.update { it.copy(positionMs = target) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(capabilities.minSpeed, capabilities.maxSpeed)
        mediaPlayer?.rate = clamped
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    override fun setVolume(volume: Float) {
        mediaPlayer?.volume = (volume.coerceIn(0f, 1f) * 100f).toInt()
    }

    override fun getAvailableTracks(): List<TrackInfo> = _state.value.tracks

    override fun selectAudioTrack(trackId: String) {
        val id = trackId.removePrefix("AUDIO_").toIntOrNull() ?: return
        mediaPlayer?.audioTrack = id
        refreshTracks()
    }

    override fun selectSubtitleTrack(trackId: String?) {
        val id = if (trackId == null) -1 else trackId.removePrefix("SUBTITLE_").toIntOrNull() ?: -1
        mediaPlayer?.spuTrack = id
        refreshTracks()
    }

    override fun addExternalSubtitle(subtitle: ExternalSubtitleRequest) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.addSlave(IMedia.Slave.Type.Subtitle, Uri.parse(subtitle.uri), true)
        }
        refreshTracks()
    }

    override fun setSubtitleDelay(delayMs: Long) {
        subtitleDelayMs = delayMs
        mediaPlayer?.setSpuDelay(delayMs * 1000L) // LibVLC expects microseconds
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    override fun setAudioDelay(delayMs: Long) {
        audioDelayMs = delayMs
        mediaPlayer?.setAudioDelay(delayMs * 1000L)
        _state.update { it.copy(audioDelayMs = delayMs) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        // LibVLC renders embedded ASS/SSA native styling directly; font size changes take effect via media options on reload.
    }

    override fun setAspectRatio(mode: AspectRatioMode, customScale: Float) {
        currentAspectMode = mode
        currentCustomScale = customScale.coerceIn(0.5f, 3.0f)
        applyAspectRatio()
    }

    override fun applyAudioSettings(settings: AudioSettings) {
        currentAudioSettings = settings
        eqAdapter.apply(mediaPlayer, settings)
    }

    override fun getEqualizerBands(): List<EqBand> = eqAdapter.getBands()

    override fun attachVideoView(container: View) {
        val frame = container as? FrameLayout ?: return
        val layout = videoLayout ?: VLCVideoLayout(context).apply {
            keepScreenOn = keepScreenOnFlag
        }
        (layout.parent as? ViewGroup)?.removeView(layout)
        frame.removeAllViews()
        frame.addView(
            layout,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        videoLayout = layout
        mediaPlayer?.let { mp ->
            runCatching { mp.detachViews() }
            mp.attachViews(layout, null, true, false)
            applyAspectRatio()
        }
    }

    override fun detachVideoView() {
        runCatching { mediaPlayer?.detachViews() }
        (videoLayout?.parent as? ViewGroup)?.removeView(videoLayout)
        videoLayout = null
    }

    override fun setKeepScreenOn(keepOn: Boolean) {
        keepScreenOnFlag = keepOn
        videoLayout?.keepScreenOn = keepOn
    }

    override fun stop() {
        mainHandler.removeCallbacks(progressTicker)
        runCatching { mediaPlayer?.stop() }
        _state.update { it.copy(state = EngineRuntimeState.IDLE, isPlaying = false) }
    }

    override fun release() {
        mainHandler.removeCallbacks(progressTicker)
        detachVideoView()
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { libVlc?.release() }
        libVlc = null
        _state.value = PlaybackSnapshot(activeEngine = engineType)
    }

    private fun applyAspectRatio() {
        val mp = mediaPlayer ?: return
        when (currentAspectMode) {
            AspectRatioMode.ORIGINAL, AspectRatioMode.FIT -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = null
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.FILL -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_FILL
                mp.aspectRatio = null
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.ZOOM -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
                mp.aspectRatio = null
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.RATIO_16_9 -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = "16:9"
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.RATIO_21_9 -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = "21:9"
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.RATIO_2_35_1 -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = "235:100"
                videoLayout?.scaleX = 1f
                videoLayout?.scaleY = 1f
            }
            AspectRatioMode.CUSTOM -> {
                mp.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                mp.aspectRatio = null
                videoLayout?.scaleX = currentCustomScale
                videoLayout?.scaleY = currentCustomScale
            }
        }
    }

    private fun refreshTracks() {
        val mp = mediaPlayer ?: return
        val result = mutableListOf<TrackInfo>()
        val selectedAudio = mp.audioTrack
        mp.audioTracks?.forEach { track ->
            if (track.id >= 0) {
                result.add(
                    TrackInfo(
                        id = "AUDIO_${track.id}",
                        type = TrackType.AUDIO,
                        label = track.name ?: "Audio ${track.id}",
                        isSelected = track.id == selectedAudio
                    )
                )
            }
        }
        val selectedSpu = mp.spuTrack
        mp.spuTracks?.forEach { track ->
            if (track.id >= 0) {
                result.add(
                    TrackInfo(
                        id = "SUBTITLE_${track.id}",
                        type = TrackType.SUBTITLE,
                        label = track.name ?: "Subtitle ${track.id}",
                        isSelected = track.id == selectedSpu
                    )
                )
            }
        }
        _state.update { it.copy(tracks = result) }
    }

    private fun restartTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.post(progressTicker)
    }

    companion object {
        private const val PROGRESS_INTERVAL_MS = 250L
    }
}
