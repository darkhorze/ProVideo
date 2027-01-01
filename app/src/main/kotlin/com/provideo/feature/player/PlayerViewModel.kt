package com.provideo.feature.player

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provideo.core.common.UriHelpers
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.ExternalSubtitleRequest
import com.provideo.domain.model.MediaSourceRequest
import com.provideo.domain.model.PlaybackCapabilities
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.PlaybackSnapshot
import com.provideo.domain.model.SkipPoints
import com.provideo.domain.model.SubtitleFormat
import com.provideo.domain.model.SubtitleItem
import com.provideo.domain.model.SubtitleSource
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.VideoItem
import com.provideo.domain.model.VideoSource
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.StreamRepository
import com.provideo.domain.repository.SubtitleRepository
import com.provideo.domain.repository.VideoLibraryRepository
import com.provideo.domain.usecase.ResolveStreamProtocolUseCase
import com.provideo.playback.manager.CinemaApplicationEffect
import com.provideo.playback.manager.CinemaController
import com.provideo.playback.manager.PlaybackEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Base64
import javax.inject.Inject

data class PlayerUiMeta(
    val isLocked: Boolean = false,
    val aspectRatio: AspectRatioMode = AspectRatioMode.ORIGINAL,
    val customScale: Float = 1.0f,
    val cinemaPreset: CinemaPreset = CinemaPreset.OFF,
    val cinemaEffect: CinemaApplicationEffect? = null,
    val skipPoints: SkipPoints? = null,
    val savedSubtitles: List<SubtitleItem> = emptyList(),
    val statusBanner: String? = null,
    val resolvedVideoId: Long = -1L,
    val resolvedTitle: String = "",
    val resolvedUri: String = ""
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engineManager: PlaybackEngineManager,
    private val cinemaController: CinemaController,
    private val libraryRepository: VideoLibraryRepository,
    private val subtitleRepository: SubtitleRepository,
    private val streamRepository: StreamRepository,
    private val settingsRepository: SettingsRepository,
    private val resolveStreamProtocol: ResolveStreamProtocolUseCase
) : ViewModel() {

    init {
        engineManager.setOnFallbackListener { from, to ->
            _meta.update {
                it.copy(statusBanner = "${from.name} failed; switched automatically to ${to.name}")
            }
        }
    }

    val playbackState: StateFlow<PlaybackSnapshot> = engineManager.playbackState

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings()
    )

    private val _meta = MutableStateFlow(PlayerUiMeta())
    val meta: StateFlow<PlayerUiMeta> = _meta.asStateFlow()

    private var saveProgressJob: Job? = null
    private var subtitleObserveJob: Job? = null
    private var preparedKey: String? = null
    private var lastSavedPosMs: Long = -1L

    val capabilities: PlaybackCapabilities
        get() = engineManager.currentCapabilities

    fun availableEngines(): List<PlaybackEngineType> = engineManager.availableEngines()

    fun isLibVlcAvailable(): Boolean = engineManager.isLibVlcAvailable()

    fun loadMedia(
        videoId: Long,
        uriArg: String,
        titleArg: String,
        startMsArg: Long,
        engineArg: String,
        streamId: Long
    ) {
        val key = "$videoId|$uriArg|$startMsArg|$engineArg|$streamId"
        if (preparedKey == key && playbackState.value.currentUri != null) return
        preparedKey = key

        viewModelScope.launch {
            val currentSettings = settingsRepository.settings.first()
            val dbVideo = when {
                videoId > 0L -> libraryRepository.getVideoById(videoId)
                uriArg.isNotBlank() -> libraryRepository.getVideoByUri(uriArg)
                else -> null
            }

            val resolvedUri = dbVideo?.uri ?: uriArg
            if (resolvedUri.isBlank()) {
                _meta.update { it.copy(statusBanner = "No playable video URI provided.") }
                return@launch
            }

            val resolvedTitle = dbVideo?.title
                ?: titleArg.takeIf { it.isNotBlank() }
                ?: UriHelpers.getDisplayName(context, Uri.parse(resolvedUri))
                ?: "Video"

            val resolvedVideoId = dbVideo?.id ?: if (streamId <= 0L) {
                libraryRepository.ensureVideoRecord(
                    VideoItem(
                        id = 0L,
                        uri = resolvedUri,
                        title = resolvedTitle,
                        fileName = resolvedTitle,
                        folderName = if (resolvedUri.startsWith("http") || resolvedUri.startsWith("rtsp")) "Streams" else "External",
                        folderPath = "external",
                        durationMs = 0L,
                        sizeBytes = 0L,
                        width = 0,
                        height = 0,
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        source = if (resolvedUri.startsWith("http") || resolvedUri.startsWith("rtsp") || resolvedUri.startsWith("smb") || resolvedUri.startsWith("ftp") || resolvedUri.startsWith("sftp")) {
                            VideoSource.NETWORK
                        } else VideoSource.MEDIA_STORE
                    )
                )
            } else -1L

            val startPos = when {
                startMsArg >= 0L -> startMsArg
                currentSettings.resumePlayback && dbVideo != null && !dbVideo.completed -> dbVideo.lastPositionMs
                else -> 0L
            }

            val savedSubs: List<SubtitleItem> = if (resolvedVideoId > 0L) {
                subtitleObserveJob?.cancel()
                subtitleObserveJob = viewModelScope.launch {
                    subtitleRepository.observeSubtitlesForVideo(resolvedVideoId).collect { list ->
                        _meta.update { it.copy(savedSubtitles = list) }
                    }
                }
                emptyList()
            } else {
                emptyList()
            }

            val skipPoints = if (resolvedVideoId > 0L) {
                libraryRepository.getSkipPoints(resolvedVideoId)
            } else null

            val headers = buildStreamHeaders(streamId)
            val protocol = resolveStreamProtocol(resolvedUri)
            val requestedEnum = runCatching { PlaybackEngineType.valueOf(engineArg) }
                .getOrDefault(PlaybackEngineType.AUTO)
            val chosenEngine = resolveStreamProtocol.recommendEngineForProtocol(
                protocol = protocol,
                userDefault = if (requestedEnum != PlaybackEngineType.AUTO) requestedEnum else currentSettings.defaultEngine,
                perVideoPreference = dbVideo?.preferredEngine,
                libVlcAvailable = engineManager.isLibVlcAvailable()
            )

            engineManager.setAutoFallbackEnabled(currentSettings.autoFallbackEnabled)
            engineManager.setVlcNetworkCachingMs(currentSettings.vlcNetworkCachingMs)
            engineManager.applyAudioSettings(currentSettings.audioSettings)
            val initialCinema = cinemaController.buildEffect(
                preset = currentSettings.defaultCinemaPreset,
                baseConfig = currentSettings.cinemaConfig,
                baseAudio = currentSettings.audioSettings,
                baseSubtitleStyle = currentSettings.subtitleStyle
            )
            _meta.update {
                it.copy(
                    resolvedVideoId = resolvedVideoId,
                    resolvedTitle = resolvedTitle,
                    resolvedUri = resolvedUri,
                    aspectRatio = if (currentSettings.defaultCinemaPreset != CinemaPreset.OFF) {
                        initialCinema.aspectRatio
                    } else currentSettings.defaultAspectRatio,
                    cinemaPreset = currentSettings.defaultCinemaPreset,
                    cinemaEffect = initialCinema,
                    isLocked = initialCinema.theatreLock,
                    skipPoints = skipPoints,
                    savedSubtitles = savedSubs
                )
            }

            engineManager.setAspectRatio(_meta.value.aspectRatio, 1.0f)
            engineManager.setSubtitleStyle(initialCinema.subtitleStyle)
            if (currentSettings.defaultCinemaPreset != CinemaPreset.OFF) {
                engineManager.applyAudioSettings(initialCinema.audioSettings)
            }
            engineManager.prepare(
                request = MediaSourceRequest(
                    uri = resolvedUri,
                    title = resolvedTitle,
                    videoId = resolvedVideoId.takeIf { id -> id > 0L },
                    startPositionMs = startPos,
                    headers = headers,
                    preferredAudioLanguage = currentSettings.preferredAudioLanguage,
                    preferredSubtitleLanguage = currentSettings.preferredSubtitleLanguage,
                    preferHardwareDecoding = currentSettings.hardwareDecoding,
                    startPlaying = true
                ),
                requestedEngine = chosenEngine
            )
            if (currentSettings.defaultPlaybackSpeed != 1.0f) {
                engineManager.setPlaybackSpeed(currentSettings.defaultPlaybackSpeed)
            }
            if (streamId > 0L) {
                streamRepository.markPlayed(streamId)
            }
            startProgressAutoSaver()
        }
    }

    private suspend fun buildStreamHeaders(streamId: Long): Map<String, String> {
        if (streamId <= 0L) return emptyMap()
        val password = streamRepository.getStoredPassword(streamId) ?: return emptyMap()
        var username = ""
        streamRepository.observeStreams().first().firstOrNull { it.id == streamId }?.let {
            username = it.username.orEmpty()
        }
        val token = Base64.getEncoder().encodeToString("$username:$password".toByteArray(Charsets.UTF_8))
        return mapOf("Authorization" to "Basic $token")
    }

    fun attachVideoView(container: View) {
        engineManager.attachVideoView(container)
    }

    fun detachVideoView() {
        engineManager.detachVideoView()
    }

    fun play() = engineManager.play()
    fun pause() {
        engineManager.pause()
        persistProgressNow()
    }

    fun togglePlayPause() {
        engineManager.togglePlayPause()
        persistProgressNow()
    }

    fun seekTo(positionMs: Long) = engineManager.seekTo(positionMs)
    fun seekBy(deltaMs: Long) = engineManager.seekBy(deltaMs)
    fun setPlaybackSpeed(speed: Float) = engineManager.setPlaybackSpeed(speed)
    fun selectAudioTrack(trackId: String) = engineManager.selectAudioTrack(trackId)
    fun selectSubtitleTrack(trackId: String?) = engineManager.selectSubtitleTrack(trackId)

    fun addExternalSubtitle(uri: Uri, label: String? = null) {
        val display = label ?: UriHelpers.getDisplayName(context, uri) ?: "External Subtitle"
        val mime = UriHelpers.subtitleMimeType(display)
        engineManager.addExternalSubtitle(
            ExternalSubtitleRequest(
                uri = uri.toString(),
                label = display,
                mimeType = mime
            )
        )
        val vid = _meta.value.resolvedVideoId
        if (vid > 0L) {
            val ext = UriHelpers.extensionOf(display)
            val format = when (ext) {
                "ass" -> SubtitleFormat.ASS
                "ssa" -> SubtitleFormat.SSA
                "vtt" -> SubtitleFormat.VTT
                else -> SubtitleFormat.SRT
            }
            viewModelScope.launch {
                subtitleRepository.saveSubtitle(
                    SubtitleItem(
                        id = 0L,
                        videoId = vid,
                        language = settings.value.preferredSubtitleLanguage,
                        label = display,
                        fileUri = uri.toString(),
                        format = format,
                        source = SubtitleSource.LOCAL_FILE
                    )
                )
            }
        }
        _meta.update { it.copy(statusBanner = "Loaded subtitle: $display") }
    }

    fun setSubtitleDelay(delayMs: Long) {
        engineManager.setSubtitleDelay(delayMs)
        viewModelScope.launch {
            settingsRepository.updateSubtitles { it.copy(delayMs = delayMs) }
        }
    }

    fun setAudioDelay(delayMs: Long) {
        engineManager.setAudioDelay(delayMs)
        viewModelScope.launch {
            settingsRepository.updateAudio { it.copy(audioDelayMs = delayMs) }
        }
    }

    fun setSubtitleStyle(style: SubtitleStyle) {
        engineManager.setSubtitleStyle(style)
        viewModelScope.launch {
            settingsRepository.updateSubtitles { style }
        }
    }

    fun setAspectRatio(mode: AspectRatioMode, customScale: Float = _meta.value.customScale) {
        _meta.update { it.copy(aspectRatio = mode, customScale = customScale) }
        engineManager.setAspectRatio(mode, customScale)
    }

    fun setLocked(locked: Boolean) {
        _meta.update { it.copy(isLocked = locked) }
    }

    fun setCinemaPreset(preset: CinemaPreset) {
        val current = settings.value
        val effect = cinemaController.buildEffect(
            preset = preset,
            baseConfig = current.cinemaConfig,
            baseAudio = current.audioSettings,
            baseSubtitleStyle = current.subtitleStyle
        )
        _meta.update {
            it.copy(
                cinemaPreset = preset,
                cinemaEffect = effect,
                aspectRatio = effect.aspectRatio,
                isLocked = effect.theatreLock,
                statusBanner = "Cinema: ${preset.displayName}"
            )
        }
        engineManager.setAspectRatio(effect.aspectRatio, _meta.value.customScale)
        engineManager.setSubtitleStyle(effect.subtitleStyle)
        engineManager.applyAudioSettings(effect.audioSettings)
        engineManager.setKeepScreenOn(effect.keepScreenOn)
        viewModelScope.launch {
            settingsRepository.updateCinema {
                it.copy(
                    preset = preset,
                    lastCinemaVideoId = _meta.value.resolvedVideoId.takeIf { id -> id > 0L },
                    lastCinemaPositionMs = playbackState.value.positionMs
                )
            }
        }
    }

    fun switchEngine(target: PlaybackEngineType) {
        val switched = engineManager.switchEngine(target)
        if (switched) {
            _meta.update { it.copy(statusBanner = "Switched engine to ${target.name}") }
        } else if (target == PlaybackEngineType.LIBVLC && !engineManager.isLibVlcAvailable()) {
            _meta.update { it.copy(statusBanner = "LibVLC engine is not available in this build.") }
        }
    }

    fun saveIntroSkipStart() = updateSkipPoint { it.copy(introStartMs = playbackState.value.positionMs) }
    fun saveIntroSkipEnd() = updateSkipPoint { it.copy(introEndMs = playbackState.value.positionMs) }
    fun saveOutroSkipStart() = updateSkipPoint { it.copy(outroStartMs = playbackState.value.positionMs) }

    private fun updateSkipPoint(transform: (SkipPoints) -> SkipPoints) {
        val vid = _meta.value.resolvedVideoId
        if (vid <= 0L) return
        val current = _meta.value.skipPoints ?: SkipPoints(videoId = vid)
        val updated = transform(current)
        _meta.update { it.copy(skipPoints = updated, statusBanner = "Skip point saved.") }
        viewModelScope.launch {
            libraryRepository.saveSkipPoints(updated)
        }
    }

    fun clearStatusBanner() {
        _meta.update { it.copy(statusBanner = null) }
    }

    fun setKeepScreenOn(keepOn: Boolean) = engineManager.setKeepScreenOn(keepOn)

    fun persistProgressNow() {
        val snap = playbackState.value
        val vid = _meta.value.resolvedVideoId
        if (vid <= 0L || snap.durationMs <= 0L) return
        lastSavedPosMs = snap.positionMs
        viewModelScope.launch {
            libraryRepository.savePlaybackProgress(
                videoId = vid,
                positionMs = snap.positionMs,
                durationMs = snap.durationMs,
                engine = snap.activeEngine
            )
        }
    }

    private fun startProgressAutoSaver() {
        saveProgressJob?.cancel()
        saveProgressJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val snap = playbackState.value
                val vid = _meta.value.resolvedVideoId
                if (vid > 0L && snap.isPlaying && snap.durationMs > 0L &&
                    kotlin.math.abs(snap.positionMs - lastSavedPosMs) >= 2_000L
                ) {
                    lastSavedPosMs = snap.positionMs
                    libraryRepository.savePlaybackProgress(
                        videoId = vid,
                        positionMs = snap.positionMs,
                        durationMs = snap.durationMs,
                        engine = snap.activeEngine
                    )
                }
            }
        }
    }

    fun releaseOnExit(keepBackground: Boolean) {
        persistProgressNow()
        saveProgressJob?.cancel()
        subtitleObserveJob?.cancel()
        if (!keepBackground) {
            engineManager.release()
            preparedKey = null
        }
    }

    override fun onCleared() {
        saveProgressJob?.cancel()
        subtitleObserveJob?.cancel()
        super.onCleared()
    }
}
