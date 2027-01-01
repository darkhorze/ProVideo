package com.provideo.playback.audio

import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.PlaybackEngineType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates audio effects across Media3 (Android AudioEffect) and LibVLC (native 10-band EQ).
 */
@Singleton
class AudioEngineCoordinator @Inject constructor() {
    val media3Adapter = AudioEffectAdapter()
    private val _currentSettings = MutableStateFlow(AudioSettings())
    val currentSettings: StateFlow<AudioSettings> = _currentSettings.asStateFlow()

    fun onAudioSessionChanged(sessionId: Int) {
        if (sessionId > 0) {
            media3Adapter.attach(sessionId, _currentSettings.value)
        }
    }

    fun updateSettings(settings: AudioSettings, activeEngine: PlaybackEngineType) {
        _currentSettings.value = settings
        if (activeEngine == PlaybackEngineType.MEDIA3) {
            media3Adapter.apply(settings)
        }
    }

    fun getMedia3Bands(): List<EqBand> = media3Adapter.getBands()

    fun isMedia3AudioEffectSupported(): Boolean = media3Adapter.isSupportedOnDevice

    fun release() {
        media3Adapter.release()
    }
}
