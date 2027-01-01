package com.provideo.feature.equalizer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.CustomEqPreset
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.repository.EqualizerRepository
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.usecase.EqPresetCurves
import com.provideo.playback.manager.PlaybackEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EqualizerUiState(
    val audioSettings: AudioSettings = AudioSettings(),
    val bands: List<EqBand> = emptyList(),
    val customPresets: List<CustomEqPreset> = emptyList(),
    val activeEngine: PlaybackEngineType = PlaybackEngineType.MEDIA3,
    val supportsVirtualizer: Boolean = false,
    val supportsAudioDelay: Boolean = false
)

@HiltViewModel
class EqualizerViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val equalizerRepository: EqualizerRepository,
    private val engineManager: PlaybackEngineManager
) : ViewModel() {

    private val localBands = MutableStateFlow(refreshBandsFromEngine())

    val uiState: StateFlow<EqualizerUiState> = combine(
        settingsRepository.settings,
        equalizerRepository.observeCustomPresets(),
        localBands
    ) { appSettings, customPresets, bands ->
        val caps = engineManager.currentCapabilities
        EqualizerUiState(
            audioSettings = appSettings.audioSettings,
            bands = bands,
            customPresets = customPresets,
            activeEngine = engineManager.currentEngineType,
            supportsVirtualizer = caps.supportsVirtualSurround,
            supportsAudioDelay = caps.supportsAudioDelay
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = EqualizerUiState(bands = refreshBandsFromEngine())
    )

    private fun refreshBandsFromEngine(): List<EqBand> {
        val current = engineManager.getEqualizerBands()
        if (current.isNotEmpty()) return current
        val count = engineManager.currentCapabilities.equalizerBands
        val freqs = if (count == 10) {
            listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        } else {
            listOf(60, 230, 910, 3600, 14000)
        }
        return freqs.mapIndexed { idx, hz ->
            EqBand(index = idx, centerFreqHz = hz, minLevelMb = -1500, maxLevelMb = 1500, levelMb = 0)
        }
    }

    fun setEnabled(enabled: Boolean) = updateAudio { it.copy(enabled = enabled) }

    fun selectPreset(preset: EqPreset) {
        val bands = localBands.value
        val minMb = bands.firstOrNull()?.minLevelMb ?: -1500
        val maxMb = bands.firstOrNull()?.maxLevelMb ?: 1500
        val curve = EqPresetCurves.gainsForPreset(preset, bands.size, minMb, maxMb)
        localBands.value = bands.mapIndexed { idx, b -> b.copy(levelMb = curve.getOrElse(idx) { 0 }) }
        updateAudio {
            it.copy(
                enabled = true,
                preset = preset,
                bandLevelsMb = curve,
                nightModeEnabled = preset == EqPreset.NIGHT,
                headphoneProfileEnabled = preset == EqPreset.HEADPHONE,
                vocalBoostStrength = if (preset == EqPreset.VOCAL) 650 else it.vocalBoostStrength,
                bassBoostStrength = if (preset == EqPreset.BASS) 700 else if (preset == EqPreset.NIGHT) 100 else it.bassBoostStrength
            )
        }
    }

    fun setBandLevel(index: Int, levelMb: Int) {
        val bands = localBands.value.toMutableList()
        if (index !in bands.indices) return
        val b = bands[index]
        val clamped = levelMb.coerceIn(b.minLevelMb, b.maxLevelMb)
        bands[index] = b.copy(levelMb = clamped)
        localBands.value = bands
        updateAudio {
            it.copy(
                enabled = true,
                preset = EqPreset.CUSTOM,
                bandLevelsMb = bands.map { band -> band.levelMb }
            )
        }
    }

    fun setBassBoost(strength: Int) = updateAudio { it.copy(bassBoostStrength = strength.coerceIn(0, 1000)) }
    fun setTreble(gainMb: Int) = updateAudio { it.copy(trebleGainMb = gainMb.coerceIn(-600, 600)) }
    fun setVocalBoost(strength: Int) = updateAudio { it.copy(vocalBoostStrength = strength.coerceIn(0, 1000)) }
    fun setVirtualizer(strength: Int) = updateAudio { it.copy(virtualizerStrength = strength.coerceIn(0, 1000)) }
    fun setLoudnessGain(gainMb: Int, acknowledged: Boolean = false) = updateAudio {
        it.copy(
            loudnessGainMb = gainMb.coerceIn(0, AudioSettings.MAX_SAFE_GAIN_MB),
            hearingSafetyAcknowledged = it.hearingSafetyAcknowledged || acknowledged
        )
    }
    fun setAudioDelay(delayMs: Long) {
        engineManager.setAudioDelay(delayMs)
        updateAudio { it.copy(audioDelayMs = delayMs.coerceIn(-5000L, 5000L)) }
    }
    fun setNightMode(enabled: Boolean) = updateAudio { it.copy(nightModeEnabled = enabled) }
    fun setHeadphoneProfile(enabled: Boolean) = updateAudio { it.copy(headphoneProfileEnabled = enabled) }
    fun setClippingProtection(enabled: Boolean) = updateAudio { it.copy(clippingProtectionEnabled = enabled) }

    fun saveCustomPreset(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val s = settingsRepository.settings.first().audioSettings
            equalizerRepository.saveCustomPreset(
                CustomEqPreset(
                    name = name.trim(),
                    bandLevelsMb = localBands.value.map { it.levelMb },
                    bassBoostStrength = s.bassBoostStrength,
                    virtualizerStrength = s.virtualizerStrength,
                    loudnessGainMb = s.loudnessGainMb
                )
            )
        }
    }

    fun applyCustomPreset(preset: CustomEqPreset) {
        val currentBands = localBands.value
        localBands.value = currentBands.mapIndexed { idx, band ->
            val v = preset.bandLevelsMb.getOrElse(idx) { 0 }.coerceIn(band.minLevelMb, band.maxLevelMb)
            band.copy(levelMb = v)
        }
        updateAudio {
            it.copy(
                enabled = true,
                preset = EqPreset.CUSTOM,
                bandLevelsMb = localBands.value.map { b -> b.levelMb },
                bassBoostStrength = preset.bassBoostStrength,
                virtualizerStrength = preset.virtualizerStrength,
                loudnessGainMb = preset.loudnessGainMb.coerceIn(0, AudioSettings.MAX_SAFE_GAIN_MB)
            )
        }
    }

    fun deleteCustomPreset(id: Long) {
        viewModelScope.launch { equalizerRepository.deleteCustomPreset(id) }
    }

    fun resetAll() {
        val reset = AudioSettings(enabled = false)
        localBands.value = localBands.value.map { it.copy(levelMb = 0) }
        viewModelScope.launch {
            settingsRepository.updateAudio { reset }
            engineManager.applyAudioSettings(reset)
        }
    }

    private fun updateAudio(transform: (AudioSettings) -> AudioSettings) {
        viewModelScope.launch {
            settingsRepository.updateAudio(transform)
            val latest = settingsRepository.settings.first().audioSettings
            engineManager.applyAudioSettings(latest)
        }
    }
}
