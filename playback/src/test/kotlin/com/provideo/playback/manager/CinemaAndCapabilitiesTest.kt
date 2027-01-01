package com.provideo.playback.manager

import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.CinemaConfig
import com.provideo.domain.model.CinemaPreset
import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.SubtitleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaAndCapabilitiesTest {
    private val cinemaController = CinemaController()
    private val capabilityManager = PlaybackCapabilityManager()

    @Test
    fun `pure immersion enables theatre lock and keeps screen on`() {
        val effect = cinemaController.buildEffect(
            preset = CinemaPreset.PURE_IMMERSION,
            baseConfig = CinemaConfig(),
            baseAudio = AudioSettings(),
            baseSubtitleStyle = SubtitleStyle()
        )
        assertTrue(effect.theatreLock)
        assertTrue(effect.hideSystemBars)
        assertTrue(effect.forceLandscape)
        assertTrue(effect.keepScreenOn)
    }

    @Test
    fun `home theatre caps loudness gain safely and boosts dialogue`() {
        val effect = cinemaController.buildEffect(
            preset = CinemaPreset.HOME_THEATRE,
            baseConfig = CinemaConfig(),
            baseAudio = AudioSettings(loudnessGainMb = 2500),
            baseSubtitleStyle = SubtitleStyle()
        )
        assertTrue(effect.audioSettings.enabled)
        assertEquals(EqPreset.CINEMA, effect.audioSettings.preset)
        assertTrue(effect.audioSettings.vocalBoostStrength >= 380)
        assertTrue(effect.audioSettings.loudnessGainMb <= 1000)
    }

    @Test
    fun `capability matrix honestly differentiates Media3 and LibVLC`() {
        assertFalse(capabilityManager.media3Capabilities.supportsSmb)
        assertTrue(capabilityManager.libVlcCapabilities.supportsSmb)
        assertFalse(capabilityManager.media3Capabilities.supportsAssStyling)
        assertTrue(capabilityManager.libVlcCapabilities.supportsAssStyling)
        assertEquals(5, capabilityManager.media3Capabilities.equalizerBands)
        assertEquals(10, capabilityManager.libVlcCapabilities.equalizerBands)
    }
}
