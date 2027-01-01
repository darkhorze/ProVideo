package com.provideo.playback.audio

import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.EqPreset
import com.provideo.domain.usecase.EqPresetCurves
import org.videolan.libvlc.MediaPlayer
import kotlin.math.roundToInt

/**
 * Adapter driving LibVLC's built-in 10-band graphic equalizer + preamp with safe gain caps.
 */
class LibVLCEqualizerAdapter {
    private var currentBands: List<EqBand> = defaultVlcBands()

    fun apply(mediaPlayer: MediaPlayer?, settings: AudioSettings) {
        val mp = mediaPlayer ?: return
        if (!settings.enabled) {
            runCatching { mp.setEqualizer(null) }
            return
        }
        runCatching {
            val eq = MediaPlayer.Equalizer.create()
            val bandCount = MediaPlayer.Equalizer.getBandCount()
            val minMb = -2000
            val maxMb = 2000
            val targets = if (settings.bandLevelsMb.size == bandCount) {
                settings.bandLevelsMb
            } else {
                EqPresetCurves.gainsForPreset(settings.preset, bandCount, minMb, maxMb)
            }

            // Convert safe loudness boost (0..1500 mB = 0..15 dB) to VLC preamp (-20..+20 dB)
            val preampDb = (settings.loudnessGainMb.coerceIn(0, AudioSettings.MAX_SAFE_GAIN_MB) / 100f)
                .let { if (settings.clippingProtectionEnabled) it.coerceAtMost(10f) else it.coerceAtMost(14f) }
            eq.setPreAmp(preampDb)

            val updated = mutableListOf<EqBand>()
            for (i in 0 until bandCount) {
                val freqHz = MediaPlayer.Equalizer.getBandFrequency(i).roundToInt()
                var levelMb = targets.getOrElse(i) { 0 }
                if (freqHz <= 170) {
                    val bassAdd = (settings.bassBoostStrength * 0.6f).roundToInt()
                    levelMb += if (settings.nightModeEnabled) bassAdd / 3 else bassAdd
                }
                if (freqHz in 1000..4000) {
                    levelMb += (settings.vocalBoostStrength * 0.45f).roundToInt()
                }
                if (freqHz >= 6000) {
                    levelMb += settings.trebleGainMb
                }
                val maxAllowedMb = if (settings.clippingProtectionEnabled) 1500 else 2000
                levelMb = levelMb.coerceIn(minMb, maxAllowedMb)
                val ampDb = levelMb / 100f
                eq.setAmp(i, ampDb)
                updated.add(
                    EqBand(
                        index = i,
                        centerFreqHz = freqHz,
                        minLevelMb = minMb,
                        maxLevelMb = maxMb,
                        levelMb = levelMb
                    )
                )
            }
            currentBands = updated
            mp.setEqualizer(eq)
        }
    }

    fun getBands(): List<EqBand> = currentBands

    private fun defaultVlcBands(): List<EqBand> {
        val count = runCatching { MediaPlayer.Equalizer.getBandCount() }.getOrDefault(10)
        val fallbackFreqs = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        return List(count) { i ->
            val hz = runCatching { MediaPlayer.Equalizer.getBandFrequency(i).roundToInt() }
                .getOrElse { fallbackFreqs.getOrElse(i) { 1000 } }
            EqBand(index = i, centerFreqHz = hz, minLevelMb = -2000, maxLevelMb = 2000, levelMb = 0)
        }
    }

    fun presetPreview(preset: EqPreset): List<Int> {
        val count = runCatching { MediaPlayer.Equalizer.getBandCount() }.getOrDefault(10)
        return EqPresetCurves.gainsForPreset(preset, count, -2000, 2000)
    }
}
