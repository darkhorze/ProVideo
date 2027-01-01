package com.provideo.playback.manager

import com.provideo.domain.model.AspectRatioMode
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.CinemaConfig
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.SubtitleStyle
import javax.inject.Inject
import javax.inject.Singleton

data class CinemaApplicationEffect(
    val preset: CinemaPreset,
    val aspectRatio: AspectRatioMode,
    val subtitleStyle: SubtitleStyle,
    val audioSettings: AudioSettings,
    val hideSystemBars: Boolean,
    val forceLandscape: Boolean,
    val keepScreenOn: Boolean,
    val theatreLock: Boolean,
    val autoHideControlsMs: Long,
    val targetBrightness: Float?
)

/**
 * Dedicated Cinema Experience Mode controller producing engine-agnostic viewing profiles
 * across Cinema Dark, Home Theatre, and Pure Immersion presets.
 */
@Singleton
class CinemaController @Inject constructor() {

    fun buildEffect(
        preset: CinemaPreset,
        baseConfig: CinemaConfig,
        baseAudio: AudioSettings,
        baseSubtitleStyle: SubtitleStyle
    ): CinemaApplicationEffect = when (preset) {
        CinemaPreset.OFF -> CinemaApplicationEffect(
            preset = CinemaPreset.OFF,
            aspectRatio = AspectRatioMode.ORIGINAL,
            subtitleStyle = baseSubtitleStyle,
            audioSettings = baseAudio,
            hideSystemBars = true,
            forceLandscape = baseConfig.autoLandscape,
            keepScreenOn = true,
            theatreLock = false,
            autoHideControlsMs = 3500L,
            targetBrightness = null
        )
        CinemaPreset.CINEMA_DARK -> CinemaApplicationEffect(
            preset = CinemaPreset.CINEMA_DARK,
            aspectRatio = baseConfig.aspectRatio,
            subtitleStyle = baseConfig.subtitleStyle.copy(
                backgroundOpacity = 0f,
                shadowEnabled = true,
                fontSizeSp = baseConfig.subtitleStyle.fontSizeSp.coerceAtLeast(20f)
            ),
            audioSettings = baseAudio.copy(
                enabled = true,
                preset = EqPreset.CINEMA,
                bassBoostStrength = maxOf(baseAudio.bassBoostStrength, 280),
                loudnessGainMb = baseAudio.loudnessGainMb.coerceAtMost(900)
            ),
            hideSystemBars = true,
            forceLandscape = true,
            keepScreenOn = true,
            theatreLock = false,
            autoHideControlsMs = baseConfig.autoHideControlsMs.coerceIn(1800L, 4000L),
            targetBrightness = if (baseConfig.autoBrightnessEnabled) baseConfig.cinemaBrightness.coerceIn(0.15f, 1f) else null
        )
        CinemaPreset.HOME_THEATRE -> CinemaApplicationEffect(
            preset = CinemaPreset.HOME_THEATRE,
            aspectRatio = baseConfig.aspectRatio,
            subtitleStyle = baseConfig.subtitleStyle.copy(
                fontSizeSp = maxOf(baseConfig.subtitleStyle.fontSizeSp, 22f),
                shadowEnabled = true
            ),
            audioSettings = baseAudio.copy(
                enabled = true,
                preset = EqPreset.CINEMA,
                bassBoostStrength = maxOf(baseAudio.bassBoostStrength, 420),
                vocalBoostStrength = maxOf(baseAudio.vocalBoostStrength, 380),
                virtualizerStrength = maxOf(baseAudio.virtualizerStrength, 350),
                loudnessGainMb = baseAudio.loudnessGainMb.coerceAtLeast(300).coerceAtMost(1000)
            ),
            hideSystemBars = true,
            forceLandscape = true,
            keepScreenOn = true,
            theatreLock = false,
            autoHideControlsMs = 4500L,
            targetBrightness = if (baseConfig.autoBrightnessEnabled) baseConfig.cinemaBrightness.coerceIn(0.45f, 1f) else 0.72f
        )
        CinemaPreset.PURE_IMMERSION -> CinemaApplicationEffect(
            preset = CinemaPreset.PURE_IMMERSION,
            aspectRatio = baseConfig.aspectRatio,
            subtitleStyle = SubtitleStyle.CinemaWhite.copy(
                textColorHex = baseConfig.subtitleStyle.textColorHex,
                fontFamily = baseConfig.subtitleStyle.fontFamily,
                fontSizeSp = baseConfig.subtitleStyle.fontSizeSp
            ),
            audioSettings = baseAudio.copy(
                enabled = true,
                preset = baseConfig.audioPreset
            ),
            hideSystemBars = true,
            forceLandscape = true,
            keepScreenOn = true,
            theatreLock = true,
            autoHideControlsMs = 1800L,
            targetBrightness = if (baseConfig.autoBrightnessEnabled) baseConfig.cinemaBrightness.coerceIn(0.1f, 1f) else null
        )
    }
}
