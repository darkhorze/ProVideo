package com.provideo.domain.usecase

import com.provideo.domain.model.EqPreset
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.SortOption
import com.provideo.domain.model.SortOrder
import com.provideo.domain.model.StreamProtocol
import com.provideo.domain.model.VideoFilter
import com.provideo.domain.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreUseCasesTest {
    private val filterUseCase = FilterAndSortVideosUseCase()
    private val streamUseCase = ResolveStreamProtocolUseCase()

    private val sampleVideos = listOf(
        VideoItem(1, "content://1", "Interstellar", "interstellar.mkv", "SciFi", "/Movies/SciFi", 10_140_000L, 4_000_000_000L, 3840, 2160, 200L, isFavorite = true),
        VideoItem(2, "content://2", "Short Clip", "clip.mp4", "Camera", "/DCIM/Camera", 45_000L, 50_000_000L, 1920, 1080, 300L, lastPositionMs = 15_000L),
        VideoItem(3, "content://3", "Secret Clip", "secret.mp4", "Private", "/Private", 60_000L, 20_000_000L, 1280, 720, 400L, completed = true)
    )

    @Test
    fun `filters out hidden folders by default`() {
        val out = filterUseCase(sampleVideos, VideoFilter(), hiddenFolderPaths = setOf("/Private"))
        assertEquals(listOf(2L, 1L), out.map { it.id })
    }

    @Test
    fun `filters by query, favorites, and 4K resolution`() {
        val byQuery = filterUseCase(sampleVideos, VideoFilter(query = "inter"))
        assertEquals(listOf(1L), byQuery.map { it.id })

        val favs = filterUseCase(sampleVideos, VideoFilter(onlyFavorites = true))
        assertEquals(listOf(1L), favs.map { it.id })

        val fourK = filterUseCase(sampleVideos, VideoFilter(minResolutionHeight = 2160))
        assertEquals(listOf(1L), fourK.map { it.id })
    }

    @Test
    fun `sorts ascending and descending by duration and name`() {
        val byDurationAsc = filterUseCase(
            sampleVideos,
            VideoFilter(sortOption = SortOption.DURATION, sortOrder = SortOrder.ASC)
        )
        assertEquals(listOf(2L, 3L, 1L), byDurationAsc.map { it.id })

        val byNameAsc = filterUseCase(
            sampleVideos,
            VideoFilter(sortOption = SortOption.NAME, sortOrder = SortOrder.ASC)
        )
        assertEquals(listOf("Interstellar", "Secret Clip", "Short Clip"), byNameAsc.map { it.title })
    }

    @Test
    fun `video resolution label and progress fraction are computed accurately`() {
        assertEquals("4K", sampleVideos[0].resolutionLabel)
        assertEquals("1080p", sampleVideos[1].resolutionLabel)
        assertEquals("720p", sampleVideos[2].resolutionLabel)
        assertEquals(1f / 3f, sampleVideos[1].progressFraction, 0.001f)
    }

    @Test
    fun `resolves stream protocols and validates URLs`() {
        assertEquals(StreamProtocol.HLS, streamUseCase("https://cdn.example.com/live/master.m3u8"))
        assertEquals(StreamProtocol.DASH, streamUseCase("https://cdn.example.com/video.mpd"))
        assertEquals(StreamProtocol.RTSP, streamUseCase("rtsp://192.168.1.10:554/stream"))
        assertEquals(StreamProtocol.SMB, streamUseCase("smb://nas.local/movies/film.mkv"))
        assertEquals(StreamProtocol.SFTP, streamUseCase("sftp://server.local/videos/a.mp4"))
        assertNull(streamUseCase("ftp"))
        assertTrue(streamUseCase.isValidStreamUrl("https://example.com/a.mp4"))
        assertFalse(streamUseCase.isValidStreamUrl("javascript:alert(1)"))
        assertFalse(streamUseCase.isValidStreamUrl("https://"))
    }

    @Test
    fun `recommends LibVLC for SMB in auto mode and falls back if unavailable`() {
        assertEquals(
            PlaybackEngineType.LIBVLC,
            streamUseCase.recommendEngineForProtocol(StreamProtocol.SMB, PlaybackEngineType.AUTO, null, true)
        )
        assertEquals(
            PlaybackEngineType.MEDIA3,
            streamUseCase.recommendEngineForProtocol(StreamProtocol.SMB, PlaybackEngineType.AUTO, null, false)
        )
        assertEquals(
            PlaybackEngineType.MEDIA3,
            streamUseCase.recommendEngineForProtocol(StreamProtocol.HLS, PlaybackEngineType.AUTO, null, true)
        )
    }

    @Test
    fun `eq preset curves resample cleanly for 5 and 10 bands within limits`() {
        val five = EqPresetCurves.gainsForPreset(EqPreset.CINEMA, 5, -1500, 1500)
        val ten = EqPresetCurves.gainsForPreset(EqPreset.BASS, 10, -2000, 2000)
        assertEquals(5, five.size)
        assertEquals(10, ten.size)
        assertTrue(five.all { it in -1500..1500 })
        assertTrue(ten.all { it in -2000..2000 })
        assertTrue(ten.first() > ten.last())
    }
}
