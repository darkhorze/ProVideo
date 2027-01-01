package com.provideo.domain.repository

import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.AudioSettings
import com.provideo.domain.model.CinemaConfig
import com.provideo.domain.model.CustomEqPreset
import com.provideo.domain.model.DownloadedSubtitle
import com.provideo.domain.model.GestureSettings
import com.provideo.domain.model.NetworkStreamItem
import com.provideo.domain.model.OnlineSubtitleResult
import com.provideo.domain.model.OnlineSubtitleSearchQuery
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.SkipPoints
import com.provideo.domain.model.SubtitleItem
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.model.VideoFolder
import com.provideo.domain.model.VideoItem
import kotlinx.coroutines.flow.Flow

interface VideoLibraryRepository {
    fun observeVideos(): Flow<List<VideoItem>>
    fun observeFavorites(): Flow<List<VideoItem>>
    fun observeHistory(): Flow<List<VideoItem>>
    fun observeFolders(): Flow<List<VideoFolder>>
    suspend fun getVideoById(videoId: Long): VideoItem?
    suspend fun getVideoByUri(uri: String): VideoItem?
    suspend fun scanLibrary(forceFullRescan: Boolean = false): Result<Int>
    suspend fun addSafFolder(treeUri: String, displayName: String): Result<Int>
    suspend fun removeSafFolder(treeUri: String)
    suspend fun setFolderHidden(folderPath: String, hidden: Boolean)
    suspend fun toggleFavorite(videoId: Long): Boolean
    suspend fun savePlaybackProgress(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        engine: PlaybackEngineType?
    )
    suspend fun ensureVideoRecord(item: VideoItem): Long
    suspend fun clearHistory()
    suspend fun removeHistoryEntry(videoId: Long)
    suspend fun getSkipPoints(videoId: Long): SkipPoints?
    suspend fun saveSkipPoints(skipPoints: SkipPoints)
    suspend fun deleteSkipPoints(videoId: Long)
    suspend fun validateAndPruneMissingVideos(): Int
}

interface SubtitleRepository {
    fun observeSubtitlesForVideo(videoId: Long): Flow<List<SubtitleItem>>
    suspend fun saveSubtitle(item: SubtitleItem): Long
    suspend fun deleteSubtitle(subtitleId: Long)
    suspend fun searchOnline(
        query: OnlineSubtitleSearchQuery,
        apiKey: String?,
        proxyUrl: String?
    ): Result<List<OnlineSubtitleResult>>
    suspend fun downloadOnlineSubtitle(
        fileId: Int,
        language: String,
        apiKey: String?,
        proxyUrl: String?
    ): Result<DownloadedSubtitle>
}

interface StreamRepository {
    fun observeStreams(): Flow<List<NetworkStreamItem>>
    suspend fun saveStream(item: NetworkStreamItem, password: String? = null): Long
    suspend fun deleteStream(id: Long)
    suspend fun toggleFavorite(id: Long)
    suspend fun markPlayed(id: Long)
    suspend fun getStoredPassword(id: Long): String?
}

interface EqualizerRepository {
    fun observeCustomPresets(): Flow<List<CustomEqPreset>>
    suspend fun saveCustomPreset(preset: CustomEqPreset): Long
    suspend fun deleteCustomPreset(id: Long)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun update(transform: (AppSettings) -> AppSettings)
    suspend fun updateCinema(transform: (CinemaConfig) -> CinemaConfig)
    suspend fun updateGestures(transform: (GestureSettings) -> GestureSettings)
    suspend fun updateSubtitles(transform: (SubtitleStyle) -> SubtitleStyle)
    suspend fun updateAudio(transform: (AudioSettings) -> AudioSettings)
    suspend fun saveOpenSubtitlesApiKey(apiKey: String)
    suspend fun getOpenSubtitlesApiKey(): String?
    suspend fun clearOpenSubtitlesApiKey()
}
