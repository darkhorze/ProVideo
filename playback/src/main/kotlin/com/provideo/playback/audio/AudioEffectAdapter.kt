package com.provideo.playback.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.EqBand
import com.provideo.domain.model.EqPreset
import com.provideo.domain.usecase.EqPresetCurves
import kotlin.math.roundToInt

/**
 * Wraps Android's standard AudioEffect APIs attached to a Media3 ExoPlayer audioSessionId.
 * Device support varies; every effect creation is safely guarded.
 * Note: Android Virtualizer is NOT Dolby Atmos or DTS and is never advertised as such.
 */
class AudioEffectAdapter {
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    @Suppress("DEPRECATION")
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    var isSupportedOnDevice: Boolean = false
        private set

    fun attach(audioSessionId: Int, settings: AudioSettings) {
        if (audioSessionId <= 0) return
        if (attachedSessionId != audioSessionId) {
            release()
            attachedSessionId = audioSessionId
            equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
            bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
            @Suppress("DEPRECATION")
            virtualizer = runCatching { Virtualizer(0, audioSessionId) }.getOrNull()
            loudnessEnhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
            isSupportedOnDevice = equalizer != null || bassBoost != null || loudnessEnhancer != null
        }
        apply(settings)
    }

    fun apply(settings: AudioSettings) {
        val active = settings.enabled
        val eq = equalizer
        if (eq != null) {
            runCatching {
                eq.enabled = active
                val bandCount = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minMb = range[0].toInt()
                val maxMb = range[1].toInt()

                val targetBands = if (settings.preset != EqPreset.CUSTOM && settings.bandLevelsMb.size != bandCount) {
                    EqPresetCurves.gainsForPreset(settings.preset, bandCount, minMb, maxMb)
                } else if (settings.bandLevelsMb.size == bandCount) {
                    settings.bandLevelsMb
                } else {
                    EqPresetCurves.gainsForPreset(settings.preset, bandCount, minMb, maxMb)
                }

                for (i in 0 until bandCount) {
                    var level = targetBands.getOrElse(i) { 0 }
                    // Layer treble / vocal / night adjustments tastefully without clipping
                    val freqHz = eq.getCenterFreq(i.toShort()) / 1000
                    if (freqHz >= 3000) level += settings.trebleGainMb / 2
                    if (freqHz in 800..3200) level += (settings.vocalBoostStrength * 0.35f).roundToInt()
                    if (settings.nightModeEnabled && freqHz < 200) level -= 250
                    if (settings.clippingProtectionEnabled) {
                        level = level.coerceIn(minMb, (maxMb * 0.90f).roundToInt())
                    } else {
                        level = level.coerceIn(minMb, maxMb)
                    }
                    eq.setBandLevel(i.toShort(), level.toShort())
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                if (bb.strengthSupported) {
                    val effective = if (settings.nightModeEnabled) {
                        (settings.bassBoostStrength * 0.35f).roundToInt()
                    } else {
                        settings.bassBoostStrength
                    }
                    bb.setStrength(effective.coerceIn(0, 1000).toShort())
                }
                bb.enabled = active && settings.bassBoostStrength > 0
            }
        }

        @Suppress("DEPRECATION")
        virtualizer?.let { virt ->
            runCatching {
                if (virt.strengthSupported) {
                    val strength = if (settings.headphoneProfileEnabled) {
                        maxOf(settings.virtualizerStrength, 450)
                    } else {
                        settings.virtualizerStrength
                    }
                    virt.setStrength(strength.coerceIn(0, 1000).toShort())
                }
                virt.enabled = active && (settings.virtualizerStrength > 0 || settings.headphoneProfileEnabled)
            }
        }

        loudnessEnhancer?.let { le ->
            runCatching {
                // Hard-cap gain at safe limit; apply conservative headroom if clipping protection enabled.
                val requested = settings.loudnessGainMb.coerceIn(0, AudioSettings.MAX_SAFE_GAIN_MB)
                val safeGain = when {
                    settings.nightModeEnabled -> maxOf(requested, 450).coerceAtMost(900)
                    settings.clippingProtectionEnabled -> requested.coerceAtMost(1200)
                    else -> requested
                }
                le.setTargetGain(safeGain)
                le.enabled = active && safeGain > 0
            }
        }
    }

    fun getBands(): List<EqBand> {
        val eq = equalizer ?: return defaultVirtualBands()
        return runCatching {
            val count = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            List(count) { idx ->
                EqBand(
                    index = idx,
                    centerFreqHz = eq.getCenterFreq(idx.toShort()) / 1000,
                    minLevelMb = minMb,
                    maxLevelMb = maxMb,
                    levelMb = eq.getBandLevel(idx.toShort()).toInt()
                )
            }
        }.getOrElse { defaultVirtualBands() }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        @Suppress("DEPRECATION")
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        attachedSessionId = 0
        isSupportedOnDevice = false
    }

    private fun defaultVirtualBands(): List<EqBand> {
        val freqs = listOf(60, 230, 910, 3600, 14000)
        return freqs.mapIndexed { idx, hz ->
            EqBand(index = idx, centerFreqHz = hz, minLevelMb = -1500, maxLevelMb = 1500, levelMb = 0)
        }
    }
}
