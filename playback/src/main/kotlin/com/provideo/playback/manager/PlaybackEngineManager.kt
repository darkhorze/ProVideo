package com.provideo.playback.manager

import android.content.Context
import android.view.View
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EngineRuntimeState
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.ExternalSubtitleRequest
import com.provideo.domain.model.MediaSourceRequest
import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.PlaybackSnapshot
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.TrackInfo
import com.provideo.playback.api.VideoPlaybackEngine
import com.provideo.playback.audio.AudioEngineCoordinator
import com.provideo.playback.libvlc.LibVLCPlaybackEngine
import com.provideo.playback.media3.Media3PlaybackEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates dual [VideoPlaybackEngine] implementations (Media3 ExoPlayer and LibVLC),
 * preserving playback position/preferences across switches and performing automatic fallback
 * when an engine encounters an unrecoverable decoding/format error.
 */
@Singleton
class PlaybackEngineManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val capabilityManager: PlaybackCapabilityManager,
    private val stateManager: PlaybackStateManager,
    val audioCoordinator: AudioEngineCoordinator
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var forwardJob: Job? = null
    private var activeEngine: VideoPlaybackEngine? = null
    private var lastRequest: MediaSourceRequest? = null
    private var attachedContainer: View? = null
    private var currentSubtitleStyle = SubtitleStyle()
    private var currentAspectRatio = AspectRatioMode.ORIGINAL
    private var currentCustomScale = 1.0f
    private var currentAudioSettings = AudioSettings()
    private var keepScreenOn = true
    private var autoFallbackEnabled = true
    private var vlcNetworkCachingMs = 1500
    private var fallbackAttemptedUri: String? = null
    private var onFallbackListener: ((PlaybackEngineType, PlaybackEngineType) -> Unit)? = null

    val playbackState: StateFlow<PlaybackSnapshot> = stateManager.snapshot

    val currentEngineType: PlaybackEngineType
        get() = activeEngine?.engineType ?: PlaybackEngineType.MEDIA3

    val currentCapabilities: PlaybackCapabilities
        get() = activeEngine?.capabilities ?: capabilityManager.media3Capabilities

    fun setAutoFallbackEnabled(enabled: Boolean) {
        autoFallbackEnabled = enabled
    }

    fun setVlcNetworkCachingMs(ms: Int) {
        vlcNetworkCachingMs = ms.coerceIn(300, 10_000)
    }

    fun setOnFallbackListener(listener: ((from: PlaybackEngineType, to: PlaybackEngineType) -> Unit)?) {
        onFallbackListener = listener
    }

    fun availableEngines(): List<PlaybackEngineType> = buildList {
        add(PlaybackEngineType.MEDIA3)
        if (capabilityManager.isLibVlcAvailable()) {
            add(PlaybackEngineType.LIBVLC)
        }
    }

    fun isLibVlcAvailable(): Boolean = capabilityManager.isLibVlcAvailable()

    fun getOrCreateEngine(requested: PlaybackEngineType): VideoPlaybackEngine {
        val resolved = resolveEngineType(requested)
        val existing = activeEngine
        if (existing != null && existing.engineType == resolved) return existing

        releaseActiveEngine()
        val created = createEngineInstance(resolved)
        activeEngine = created
        created.setKeepScreenOn(keepScreenOn)
        created.setAspectRatio(currentAspectRatio, currentCustomScale)
        created.setSubtitleStyle(currentSubtitleStyle)
        created.applyAudioSettings(currentAudioSettings)
        attachedContainer?.let { created.attachVideoView(it) }
        observeEngine(created)
        return created
    }

    fun prepare(
        request: MediaSourceRequest,
        requestedEngine: PlaybackEngineType = PlaybackEngineType.AUTO
    ) {
        fallbackAttemptedUri = null
        lastRequest = request
        val engine = getOrCreateEngine(requestedEngine)
        engine.prepare(request)
    }

    fun switchEngine(target: PlaybackEngineType): Boolean {
        val resolved = resolveEngineType(target)
        val current = activeEngine
        if (current != null && current.engineType == resolved) return false

        val snapshot = stateManager.snapshot.value
        val req = lastRequest ?: return false
        val selectedAudioLang = snapshot.tracks.firstOrNull {
            it.type == com.provideo.domain.model.TrackType.AUDIO && it.isSelected
        }?.language
        val selectedSubLang = snapshot.tracks.firstOrNull {
            it.type == com.provideo.domain.model.TrackType.SUBTITLE && it.isSelected
        }?.language

        val preservedRequest = req.copy(
            startPositionMs = snapshot.positionMs.coerceAtLeast(0L),
            startPlaying = snapshot.isPlaying,
            preferredAudioLanguage = selectedAudioLang ?: req.preferredAudioLanguage,
            preferredSubtitleLanguage = selectedSubLang ?: req.preferredSubtitleLanguage
        )
        val previousSpeed = snapshot.playbackSpeed
        val previousSubDelay = snapshot.subtitleDelayMs
        val previousAudioDelay = snapshot.audioDelayMs

        releaseActiveEngine()
        val next = createEngineInstance(resolved)
        activeEngine = next
        next.setKeepScreenOn(keepScreenOn)
        next.setAspectRatio(currentAspectRatio, currentCustomScale)
        next.setSubtitleStyle(currentSubtitleStyle)
        attachedContainer?.let { next.attachVideoView(it) }
        observeEngine(next)
        next.prepare(preservedRequest)
        next.setPlaybackSpeed(previousSpeed)
        next.applyAudioSettings(currentAudioSettings)
        if (next.capabilities.supportsSubtitleDelay && previousSubDelay != 0L) {
            next.setSubtitleDelay(previousSubDelay)
        }
        if (next.capabilities.supportsAudioDelay && previousAudioDelay != 0L) {
            next.setAudioDelay(previousAudioDelay)
        }
        return true
    }

    fun attachVideoView(container: View) {
        attachedContainer = container
        activeEngine?.attachVideoView(container)
    }

    fun detachVideoView() {
        attachedContainer = null
        activeEngine?.detachVideoView()
    }

    fun play() = activeEngine?.play() ?: Unit
    fun pause() = activeEngine?.pause() ?: Unit
    fun togglePlayPause() = activeEngine?.togglePlayPause() ?: Unit
    fun seekTo(positionMs: Long) = activeEngine?.seekTo(positionMs) ?: Unit
    fun seekBy(deltaMs: Long) = activeEngine?.seekBy(deltaMs) ?: Unit
    fun setPlaybackSpeed(speed: Float) = activeEngine?.setPlaybackSpeed(speed) ?: Unit
    fun setVolume(volume: Float) = activeEngine?.setVolume(volume) ?: Unit
    fun selectAudioTrack(trackId: String) = activeEngine?.selectAudioTrack(trackId) ?: Unit
    fun selectSubtitleTrack(trackId: String?) = activeEngine?.selectSubtitleTrack(trackId) ?: Unit

    fun addExternalSubtitle(subtitle: ExternalSubtitleRequest) {
        lastRequest = lastRequest?.let {
            it.copy(externalSubtitles = (it.externalSubtitles + subtitle).distinctBy { s -> s.uri })
        }
        activeEngine?.addExternalSubtitle(subtitle)
    }

    fun setSubtitleDelay(delayMs: Long) = activeEngine?.setSubtitleDelay(delayMs) ?: Unit
    fun setAudioDelay(delayMs: Long) = activeEngine?.setAudioDelay(delayMs) ?: Unit

    fun setSubtitleStyle(style: SubtitleStyle) {
        currentSubtitleStyle = style
        activeEngine?.setSubtitleStyle(style)
    }

    fun setAspectRatio(mode: AspectRatioMode, customScale: Float = 1.0f) {
        currentAspectRatio = mode
        currentCustomScale = customScale
        activeEngine?.setAspectRatio(mode, customScale)
    }

    fun applyAudioSettings(settings: AudioSettings) {
        currentAudioSettings = settings
        audioCoordinator.updateSettings(settings, currentEngineType)
        activeEngine?.applyAudioSettings(settings)
    }

    fun getEqualizerBands(): List<EqBand> {
        return when (currentEngineType) {
            PlaybackEngineType.LIBVLC -> activeEngine?.getEqualizerBands().orEmpty()
            else -> audioCoordinator.getMedia3Bands()
        }
    }

    fun getAvailableTracks(): List<TrackInfo> = activeEngine?.getAvailableTracks().orEmpty()

    fun setKeepScreenOn(keepOn: Boolean) {
        keepScreenOn = keepOn
        activeEngine?.setKeepScreenOn(keepOn)
    }

    fun getActiveMedia3Player(): androidx.media3.exoplayer.ExoPlayer? {
        return (activeEngine as? Media3PlaybackEngine)?.getExoPlayerInstance()
    }

    fun stop() {
        activeEngine?.stop()
    }

    fun release() {
        releaseActiveEngine()
        audioCoordinator.release()
        attachedContainer = null
        lastRequest = null
        fallbackAttemptedUri = null
        stateManager.reset()
    }

    private fun resolveEngineType(requested: PlaybackEngineType): PlaybackEngineType {
        return when (requested) {
            PlaybackEngineType.AUTO, PlaybackEngineType.MEDIA3 -> PlaybackEngineType.MEDIA3
            PlaybackEngineType.LIBVLC -> {
                if (capabilityManager.isLibVlcAvailable()) PlaybackEngineType.LIBVLC
                else PlaybackEngineType.MEDIA3
            }
        }
    }

    private fun createEngineInstance(type: PlaybackEngineType): VideoPlaybackEngine {
        return when (type) {
            PlaybackEngineType.LIBVLC -> LibVLCPlaybackEngine(
                context = context,
                capabilityManager = capabilityManager,
                networkCachingMs = vlcNetworkCachingMs
            )
            PlaybackEngineType.MEDIA3, PlaybackEngineType.AUTO -> Media3PlaybackEngine(
                context = context,
                okHttpClient = okHttpClient,
                capabilityManager = capabilityManager,
                onRequestAudioApply = { sessionId ->
                    audioCoordinator.onAudioSessionChanged(sessionId)
                }
            )
        }
    }

    private fun observeEngine(engine: VideoPlaybackEngine) {
        forwardJob?.cancel()
        forwardJob = scope.launch {
            engine.state.collect { snapshot ->
                stateManager.publish(snapshot)
                val err = snapshot.error
                val target = err?.suggestFallbackTo
                val uri = snapshot.currentUri
                if (autoFallbackEnabled &&
                    snapshot.state == EngineRuntimeState.ERROR &&
                    target != null &&
                    target != engine.engineType &&
                    uri != null &&
                    fallbackAttemptedUri != uri
                ) {
                    fallbackAttemptedUri = uri
                    val from = engine.engineType
                    if (switchEngine(target)) {
                        onFallbackListener?.invoke(from, target)
                    }
                }
            }
        }
    }

    private fun releaseActiveEngine() {
        forwardJob?.cancel()
        forwardJob = null
        if (activeEngine is Media3PlaybackEngine) {
            audioCoordinator.release()
        }
        activeEngine?.release()
        activeEngine = null
    }
}
