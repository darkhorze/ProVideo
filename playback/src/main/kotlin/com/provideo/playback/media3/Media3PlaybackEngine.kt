package com.provideo.playback.media3

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.provideo.core.common.UriHelpers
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
import com.provideo.domain.model.SubtitleFontFamily
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.TrackInfo
import com.provideo.domain.model.TrackType
import com.provideo.playback.api.VideoPlaybackEngine
import com.provideo.playback.manager.PlaybackCapabilityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import java.util.Locale

@OptIn(UnstableApi::class)
class Media3PlaybackEngine(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val capabilityManager: PlaybackCapabilityManager,
    private val onRequestAudioApply: ((Int) -> Unit)? = null
) : VideoPlaybackEngine {

    override val engineType: PlaybackEngineType = PlaybackEngineType.MEDIA3
    override val capabilities: PlaybackCapabilities = capabilityManager.media3Capabilities

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(PlaybackSnapshot(activeEngine = engineType))
    override val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var attachedView: PlayerView? = null
    private var currentRequest: MediaSourceRequest? = null
    private val externalSubtitles = mutableListOf<ExternalSubtitleRequest>()
    private val trackGroupsById = mutableMapOf<String, Pair<Tracks.Group, Int>>()
    private var currentSubtitleStyle = SubtitleStyle()
    private var currentAspectMode = AspectRatioMode.ORIGINAL
    private var currentCustomScale = 1.0f
    private var keepScreenOnFlag = true

    private val progressTicker = object : Runnable {
        override fun run() {
            val p = player ?: return
            _state.update {
                it.copy(
                    positionMs = p.currentPosition.coerceAtLeast(0L),
                    durationMs = p.duration.takeIf { d -> d != C.TIME_UNSET && d > 0L } ?: it.durationMs,
                    bufferedPositionMs = p.bufferedPosition.coerceAtLeast(0L),
                    isPlaying = p.isPlaying,
                    audioSessionId = p.audioSessionId.takeIf { id -> id != C.AUDIO_SESSION_ID_UNSET } ?: 0
                )
            }
            if (p.isPlaying || p.playbackState == Player.STATE_BUFFERING) {
                mainHandler.postDelayed(this, PROGRESS_INTERVAL_MS)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val mapped = when (playbackState) {
                Player.STATE_IDLE -> EngineRuntimeState.IDLE
                Player.STATE_BUFFERING -> EngineRuntimeState.BUFFERING
                Player.STATE_READY -> if (player?.playWhenReady == true) {
                    EngineRuntimeState.PLAYING
                } else {
                    EngineRuntimeState.PAUSED
                }
                Player.STATE_ENDED -> EngineRuntimeState.ENDED
                else -> EngineRuntimeState.IDLE
            }
            _state.update {
                it.copy(
                    state = mapped,
                    isPlaying = player?.isPlaying == true,
                    durationMs = player?.duration?.takeIf { d -> d != C.TIME_UNSET && d > 0L } ?: it.durationMs,
                    error = if (mapped != EngineRuntimeState.ERROR) null else it.error
                )
            }
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING) {
                restartTicker()
            } else {
                mainHandler.removeCallbacks(progressTicker)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val p = player
            _state.update {
                val nextState = when {
                    p?.playbackState == Player.STATE_ENDED -> EngineRuntimeState.ENDED
                    p?.playbackState == Player.STATE_BUFFERING -> EngineRuntimeState.BUFFERING
                    isPlaying -> EngineRuntimeState.PLAYING
                    p?.playbackState == Player.STATE_READY -> EngineRuntimeState.PAUSED
                    else -> it.state
                }
                it.copy(isPlaying = isPlaying, state = nextState)
            }
            if (isPlaying) restartTicker() else mainHandler.removeCallbacks(progressTicker)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _state.update {
                it.copy(
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height
                )
            }
            applyAspectRatioToView()
        }

        override fun onTracksChanged(tracks: Tracks) {
            rebuildTracks(tracks)
        }

        override fun onCues(cueGroup: CueGroup) {
            val text = cueGroup.cues.mapNotNull { it.text?.toString() }
                .joinToString("\n")
                .ifBlank { null }
            _state.update { it.copy(activeCueText = text) }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId > 0) {
                _state.update { it.copy(audioSessionId = audioSessionId) }
                onRequestAudioApply?.invoke(audioSessionId)
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            _state.update { it.copy(playbackSpeed = playbackParameters.speed) }
        }

        override fun onPlayerError(error: PlaybackException) {
            mainHandler.removeCallbacks(progressTicker)
            val fallbackEngine = if (capabilityManager.isLibVlcAvailable()) {
                PlaybackEngineType.LIBVLC
            } else null
            val message = when (error.errorCode) {
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                    "Media3 could not decode this video format on this device (${error.errorCodeName})."
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                    "Network connection failed while loading the stream."
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                    "Video file could not be accessed. It may have been moved, deleted, or permission was revoked."
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                    "The streaming server returned an error response."
                else -> error.localizedMessage ?: "Playback failed (${error.errorCodeName})."
            }
            _state.update {
                it.copy(
                    state = EngineRuntimeState.ERROR,
                    isPlaying = false,
                    error = PlaybackError(
                        code = error.errorCodeName,
                        title = "Playback error",
                        message = message,
                        engine = engineType,
                        recoverable = true,
                        suggestFallbackTo = fallbackEngine
                    )
                )
            }
        }
    }

    fun getExoPlayerInstance(): ExoPlayer? = player

    private fun ensurePlayer(preferHardware: Boolean, headers: Map<String, String>): ExoPlayer {
        val existing = player
        if (existing != null) return existing

        val renderersFactory = DefaultRenderersFactory(context).apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
            setEnableDecoderFallback(true)
        }

        val httpFactory = OkHttpDataSource.Factory(okHttpClient).apply {
            if (headers.isNotEmpty()) {
                setDefaultRequestProperties(headers)
            }
        }
        val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val exo = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        exo.addListener(playerListener)
        player = exo
        _state.update {
            it.copy(
                isHardwareAccelerated = preferHardware,
                audioSessionId = exo.audioSessionId.takeIf { id -> id != C.AUDIO_SESSION_ID_UNSET } ?: 0
            )
        }
        attachedView?.player = exo
        return exo
    }

    override fun prepare(request: MediaSourceRequest) {
        currentRequest = request
        externalSubtitles.clear()
        externalSubtitles.addAll(request.externalSubtitles)

        val exo = ensurePlayer(request.preferHardwareDecoding, request.headers)
        if (!request.preferredAudioLanguage.isNullOrBlank()) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(request.preferredAudioLanguage)
                .build()
        }
        if (!request.preferredSubtitleLanguage.isNullOrBlank()) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setPreferredTextLanguage(request.preferredSubtitleLanguage)
                .build()
        }

        val mediaItem = buildMediaItem(request, externalSubtitles)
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
        exo.setMediaItem(mediaItem, request.startPositionMs.coerceAtLeast(0L))
        exo.playWhenReady = request.startPlaying
        exo.prepare()
    }

    private fun buildMediaItem(
        request: MediaSourceRequest,
        subtitles: List<ExternalSubtitleRequest>
    ): MediaItem {
        val subtitleConfigs = subtitles.map { sub ->
            val mime = sub.mimeType ?: UriHelpers.subtitleMimeType(sub.label.ifBlank { sub.uri })
            MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.uri))
                .setMimeType(mime)
                .setLanguage(sub.language)
                .setLabel(sub.label.ifBlank { "External Subtitle" })
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        }

        val builder = MediaItem.Builder()
            .setUri(Uri.parse(request.uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(request.title)
                    .build()
            )
            .setSubtitleConfigurations(subtitleConfigs)

        if (!request.mimeType.isNullOrBlank()) {
            builder.setMimeType(request.mimeType)
        }
        return builder.build()
    }

    override fun play() {
        player?.play()
    }

    override fun pause() {
        player?.pause()
    }

    override fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    override fun seekTo(positionMs: Long) {
        val p = player ?: return
        val target = positionMs.coerceAtLeast(0L)
        p.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    override fun seekBy(deltaMs: Long) {
        val p = player ?: return
        val duration = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: Long.MAX_VALUE
        val target = (p.currentPosition + deltaMs).coerceIn(0L, duration)
        p.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(capabilities.minSpeed, capabilities.maxSpeed)
        player?.setPlaybackSpeed(clamped)
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    override fun setVolume(volume: Float) {
        player?.volume = volume.coerceIn(0f, 1f)
    }

    override fun getAvailableTracks(): List<TrackInfo> = _state.value.tracks

    override fun selectAudioTrack(trackId: String) {
        val p = player ?: return
        val pair = trackGroupsById[trackId] ?: return
        val override = TrackSelectionOverride(pair.first.mediaTrackGroup, pair.second)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setOverrideForType(override)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
            .build()
    }

    override fun selectSubtitleTrack(trackId: String?) {
        val p = player ?: return
        if (trackId == null) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            return
        }
        val pair = trackGroupsById[trackId] ?: return
        val override = TrackSelectionOverride(pair.first.mediaTrackGroup, pair.second)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(override)
            .build()
    }

    override fun addExternalSubtitle(subtitle: ExternalSubtitleRequest) {
        val p = player ?: return
        val req = currentRequest ?: return
        val pos = p.currentPosition.coerceAtLeast(0L)
        val wasPlaying = p.isPlaying
        externalSubtitles.removeAll { it.uri == subtitle.uri }
        externalSubtitles.add(subtitle)
        val mediaItem = buildMediaItem(req, externalSubtitles)
        p.setMediaItem(mediaItem, pos)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .build()
        p.playWhenReady = wasPlaying
        p.prepare()
    }

    override fun setSubtitleDelay(delayMs: Long) {
        // Stock Media3 ExoPlayer does not expose live subtitle offset shifting without a custom renderer wrapper.
        _state.update { it.copy(subtitleDelayMs = delayMs) }
    }

    override fun setAudioDelay(delayMs: Long) {
        _state.update { it.copy(audioDelayMs = delayMs) }
    }

    override fun setSubtitleStyle(style: SubtitleStyle) {
        currentSubtitleStyle = style
        applySubtitleStyleToView()
    }

    override fun setAspectRatio(mode: AspectRatioMode, customScale: Float) {
        currentAspectMode = mode
        currentCustomScale = customScale.coerceIn(0.5f, 3.0f)
        applyAspectRatioToView()
    }

    override fun applyAudioSettings(settings: AudioSettings) {
        val sessionId = _state.value.audioSessionId
        if (sessionId > 0) {
            onRequestAudioApply?.invoke(sessionId)
        }
    }

    override fun getEqualizerBands(): List<EqBand> = emptyList()

    override fun attachVideoView(container: View) {
        val frame = container as? FrameLayout ?: return
        val view = attachedView ?: PlayerView(context).apply {
            useController = false
            keepScreenOn = keepScreenOnFlag
            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
            setShutterBackgroundColor(Color.BLACK)
        }
        (view.parent as? ViewGroup)?.removeView(view)
        frame.removeAllViews()
        frame.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
        )
        attachedView = view
        view.player = player
        applyAspectRatioToView()
        applySubtitleStyleToView()
    }

    override fun detachVideoView() {
        attachedView?.player = null
        (attachedView?.parent as? ViewGroup)?.removeView(attachedView)
        attachedView = null
    }

    override fun setKeepScreenOn(keepOn: Boolean) {
        keepScreenOnFlag = keepOn
        attachedView?.keepScreenOn = keepOn
    }

    override fun stop() {
        mainHandler.removeCallbacks(progressTicker)
        player?.stop()
        _state.update { it.copy(state = EngineRuntimeState.IDLE, isPlaying = false) }
    }

    override fun release() {
        mainHandler.removeCallbacks(progressTicker)
        detachVideoView()
        player?.removeListener(playerListener)
        player?.release()
        player = null
        trackGroupsById.clear()
        _state.value = PlaybackSnapshot(activeEngine = engineType)
    }

    private fun applyAspectRatioToView() {
        val view = attachedView ?: return
        val contentFrame = view.findViewById<AspectRatioFrameLayout>(
            androidx.media3.ui.R.id.exo_content_frame
        )
        when (currentAspectMode) {
            AspectRatioMode.ORIGINAL, AspectRatioMode.FIT -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                contentFrame?.scaleX = 1f
                contentFrame?.scaleY = 1f
            }
            AspectRatioMode.FILL -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                contentFrame?.scaleX = 1f
                contentFrame?.scaleY = 1f
            }
            AspectRatioMode.ZOOM -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                contentFrame?.scaleX = 1f
                contentFrame?.scaleY = 1f
            }
            AspectRatioMode.RATIO_16_9,
            AspectRatioMode.RATIO_21_9,
            AspectRatioMode.RATIO_2_35_1 -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                val targetRatio = currentAspectMode.ratio
                if (targetRatio != null && contentFrame != null) {
                    contentFrame.setAspectRatio(targetRatio)
                }
                contentFrame?.scaleX = 1f
                contentFrame?.scaleY = 1f
            }
            AspectRatioMode.CUSTOM -> {
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                contentFrame?.scaleX = currentCustomScale
                contentFrame?.scaleY = currentCustomScale
            }
        }
    }

    private fun applySubtitleStyleToView() {
        val view = attachedView ?: return
        val subtitleView = view.subtitleView ?: return
        val bgAlpha = (currentSubtitleStyle.backgroundOpacity.coerceIn(0f, 1f) * 255).toInt()
        val bgColor = Color.argb(bgAlpha, 0, 0, 0)
        val edgeType = if (currentSubtitleStyle.shadowEnabled) {
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        } else {
            CaptionStyleCompat.EDGE_TYPE_NONE
        }
        val typeface = when (currentSubtitleStyle.fontFamily) {
            SubtitleFontFamily.SANS_SERIF -> Typeface.SANS_SERIF
            SubtitleFontFamily.SERIF -> Typeface.SERIF
            SubtitleFontFamily.MONOSPACE -> Typeface.MONOSPACE
            SubtitleFontFamily.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        }
        val style = CaptionStyleCompat(
            currentSubtitleStyle.textColorHex.toInt(),
            bgColor,
            Color.TRANSPARENT,
            edgeType,
            Color.BLACK,
            typeface
        )
        subtitleView.setStyle(style)
        subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, currentSubtitleStyle.fontSizeSp)
        subtitleView.setBottomPaddingFraction(currentSubtitleStyle.bottomMarginFraction.coerceIn(0.02f, 0.35f))
    }

    private fun rebuildTracks(tracks: Tracks) {
        trackGroupsById.clear()
        val list = mutableListOf<TrackInfo>()
        var videoCodec: String? = null
        var audioCodec: String? = null
        var frameRate = 0f

        tracks.groups.forEachIndexed { gIndex, group ->
            val trackType = when (group.type) {
                C.TRACK_TYPE_VIDEO -> TrackType.VIDEO
                C.TRACK_TYPE_AUDIO -> TrackType.AUDIO
                C.TRACK_TYPE_TEXT -> TrackType.SUBTITLE
                else -> return@forEachIndexed
            }
            for (tIndex in 0 until group.length) {
                val format = group.getTrackFormat(tIndex)
                val selected = group.isTrackSelected(tIndex)
                val id = "${trackType.name}_${gIndex}_${tIndex}"
                trackGroupsById[id] = group to tIndex

                if (selected && trackType == TrackType.VIDEO) {
                    videoCodec = format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                    if (format.frameRate > 0f) frameRate = format.frameRate
                }
                if (selected && trackType == TrackType.AUDIO) {
                    audioCodec = format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                }

                list.add(
                    TrackInfo(
                        id = id,
                        type = trackType,
                        label = buildTrackLabel(trackType, format, tIndex),
                        language = format.language,
                        codec = format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US),
                        channels = format.channelCount.takeIf { it > 0 },
                        bitrate = format.bitrate.takeIf { it > 0 },
                        width = format.width.takeIf { it > 0 },
                        height = format.height.takeIf { it > 0 },
                        isSelected = selected,
                        isExternal = format.id?.contains("external") == true
                    )
                )
            }
        }

        _state.update {
            it.copy(
                tracks = list,
                videoCodec = videoCodec ?: it.videoCodec,
                audioCodec = audioCodec ?: it.audioCodec,
                frameRate = if (frameRate > 0f) frameRate else it.frameRate
            )
        }
    }

    private fun buildTrackLabel(type: TrackType, format: Format, index: Int): String {
        val parts = mutableListOf<String>()
        format.label?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (parts.isEmpty() && !format.language.isNullOrBlank()) {
            val lang = format.language!!
            parts.add(Locale.forLanguageTag(lang).displayLanguage.ifBlank { lang })
        }
        when (type) {
            TrackType.VIDEO -> {
                if (format.width > 0 && format.height > 0) parts.add("${format.width}×${format.height}")
            }
            TrackType.AUDIO -> {
                if (format.channelCount > 0) {
                    parts.add(
                        when (format.channelCount) {
                            1 -> "Mono"
                            2 -> "Stereo"
                            6 -> "5.1"
                            8 -> "7.1"
                            else -> "${format.channelCount} ch"
                        }
                    )
                }
            }
            TrackType.SUBTITLE -> Unit
        }
        val codec = format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
        if (!codec.isNullOrBlank()) parts.add(codec)
        return parts.joinToString(" • ").ifBlank {
            "${type.name.lowercase().replaceFirstChar(Char::uppercase)} Track ${index + 1}"
        }
    }

    private fun restartTicker() {
        mainHandler.removeCallbacks(progressTicker)
        mainHandler.post(progressTicker)
    }

    companion object {
        private const val PROGRESS_INTERVAL_MS = 250L
    }
}
