package com.provideo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AspectRatioMode(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    FIT("Fit", null),
    FILL("Fill", null),
    ZOOM("Zoom", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_21_9("21:9", 21f / 9f),
    RATIO_2_35_1("2.35:1", 2.35f),
    CUSTOM("Custom", null)
}

@Serializable
enum class CinemaPreset(val displayName: String, val description: String) {
    OFF("Standard", "Regular player layout and audio settings"),
    CINEMA_DARK(
        "Cinema Dark",
        "True black AMOLED framing, minimal auto-hiding controls, cinematic subtitles, balanced audio"
    ),
    HOME_THEATRE(
        "Home Theatre",
        "Enhanced audio profile, comfortable brightness, larger controls, dialogue clarity"
    ),
    PURE_IMMERSION(
        "Pure Immersion",
        "System bars hidden, screen-lock protection, landscape lock, distraction-free playback"
    )
}

@Serializable
data class CinemaConfig(
    val preset: CinemaPreset = CinemaPreset.OFF,
    val aspectRatio: AspectRatioMode = AspectRatioMode.ORIGINAL,
    val customScale: Float = 1.0f,
    val autoLandscape: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoHideControlsMs: Long = 2800L,
    val autoBrightnessEnabled: Boolean = false,
    val cinemaBrightness: Float = 0.65f,
    val theatreLockEnabled: Boolean = false,
    val subtitleStyle: SubtitleStyle = SubtitleStyle.CinemaWhite,
    val audioPreset: EqPreset = EqPreset.CINEMA,
    val lastCinemaVideoId: Long? = null,
    val lastCinemaPositionMs: Long = 0L
)

@Serializable
enum class EqPreset(val displayName: String) {
    NORMAL("Normal"),
    CINEMA("Cinema"),
    BASS("Bass"),
    TREBLE("Treble"),
    VOCAL("Vocal"),
    NIGHT("Night"),
    HEADPHONE("Headphone"),
    CUSTOM("Custom")
}

data class EqBand(
    val index: Int,
    val centerFreqHz: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int,
    val levelMb: Int
)

@Serializable
data class AudioSettings(
    val enabled: Boolean = false,
    val preset: EqPreset = EqPreset.NORMAL,
    val bandLevelsMb: List<Int> = emptyList(),
    val bassBoostStrength: Int = 0,          // 0..1000
    val virtualizerStrength: Int = 0,        // 0..1000 (Android Virtualizer — not Dolby/DTS)
    val trebleGainMb: Int = 0,               // -600..600
    val vocalBoostStrength: Int = 0,         // 0..1000
    val loudnessGainMb: Int = 0,             // 0..MAX_SAFE_GAIN_MB (1500 mB = +15 dB)
    val audioDelayMs: Long = 0L,             // -5000..5000
    val nightModeEnabled: Boolean = false,
    val headphoneProfileEnabled: Boolean = false,
    val clippingProtectionEnabled: Boolean = true,
    val hearingSafetyAcknowledged: Boolean = false
) {
    companion object {
        const val MAX_SAFE_GAIN_MB = 1500 // +15 dB max capped for hearing & speaker safety
        const val WARNING_GAIN_THRESHOLD_MB = 600 // +6 dB displays safety caution
    }
}

data class CustomEqPreset(
    val id: Long = 0L,
    val name: String,
    val bandLevelsMb: List<Int>,
    val bassBoostStrength: Int,
    val virtualizerStrength: Int,
    val loudnessGainMb: Int
)
