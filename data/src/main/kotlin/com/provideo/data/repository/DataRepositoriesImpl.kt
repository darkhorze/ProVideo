package com.provideo.data.repository

import android.content.Context
import com.provideo.core.common.IoDispatcher
import com.provideo.core.common.SecureSecretStore
import com.provideo.core.common.UriHelpers
import com.provideo.core.database.dao.CustomEqPresetDao
import com.provideo.core.database.dao.FolderMetaDao
import com.provideo.core.database.dao.NetworkStreamDao
import com.provideo.core.database.dao.PlaybackHistoryDao
import com.provideo.core.database.dao.SkipPointDao
import com.provideo.core.database.dao.SubtitleDao
import com.provideo.core.database.dao.VideoDao
import com.provideo.core.database.entity.CustomEqPresetEntity
import com.provideo.core.database.entity.FolderMetaEntity
import com.provideo.core.database.entity.NetworkStreamEntity
import com.provideo.core.database.entity.PlaybackHistoryEntity
import com.provideo.core.database.entity.SkipPointEntity
import com.provideo.core.database.entity.SubtitleEntity
import com.provideo.core.database.entity.VideoEntity
import com.provideo.core.database.entity.VideoWithHistory
import com.provideo.core.network.opensubtitles.OpenSubtitlesDataSource
import com.provideo.data.local.MediaStoreScanner
import com.provideo.domain.model.CustomEqPreset
import com.provideo.domain.model.DownloadedSubtitle
import com.provideo.domain.model.NetworkStreamItem
import com.provideo.domain.model.OnlineSubtitleResult
import com.provideo.domain.model.OnlineSubtitleSearchQuery
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.SkipPoints
import com.provideo.domain.model.StreamProtocol
import com.provideo.domain.model.SubtitleFormat
import com.provideo.domain.model.SubtitleItem
import com.provideo.domain.model.SubtitleSource
import com.provideo.domain.model.VideoFolder
import com.provideo.domain.model.VideoItem
import com.provideo.domain.model.VideoSource
import com.provideo.domain.repository.EqualizerRepository
import com.provideo.domain.repository.StreamRepository
import com.provideo.domain.repository.SubtitleRepository
import com.provideo.domain.repository.VideoLibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoLibraryRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao,
    private val historyDao: PlaybackHistoryDao,
    private val folderMetaDao: FolderMetaDao,
    private val skipPointDao: SkipPointDao,
    private val scanner: MediaStoreScanner,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : VideoLibraryRepository {

    private val scanMutex = Mutex()
    @Volatile
    private var lastScanTimestampMs: Long = 0L

    override fun observeVideos(): Flow<List<VideoItem>> =
        videoDao.observeLocalVideosWithHistory().map { list -> list.map { it.toDomain() } }

    override fun observeFavorites(): Flow<List<VideoItem>> =
        videoDao.observeFavorites().map { list -> list.map { it.toDomain() } }

    override fun observeHistory(): Flow<List<VideoItem>> =
        videoDao.observeHistory().map { list -> list.map { it.toDomain() } }

    override fun observeFolders(): Flow<List<VideoFolder>> = combine(
        videoDao.observeLocalVideosWithHistory(),
        folderMetaDao.observeAll()
    ) { videos, metas ->
        val metaByPath = metas.associateBy { it.folderPath }
        val grouped = videos.groupBy { it.folderPath }
        val folderPaths = (grouped.keys + metas.filter { it.isSafFolder }.map { it.folderPath }).toSet()

        folderPaths.map { path ->
            val items = grouped[path].orEmpty()
            val meta = metaByPath[path]
            val name = meta?.displayName
                ?: items.firstOrNull()?.folderName
                ?: path.substringAfterLast('/').ifBlank { "Folder" }
            VideoFolder(
                path = path,
                name = name,
                videoCount = items.size,
                totalSizeBytes = items.sumOf { it.sizeBytes },
                latestDateAddedSec = items.maxOfOrNull { it.dateAddedSec } ?: 0L,
                isHidden = meta?.isHidden ?: false,
                isSafFolder = meta?.isSafFolder ?: path.startsWith("saf://"),
                treeUri = meta?.treeUri
            )
        }.sortedByDescending { it.latestDateAddedSec }
    }

    override suspend fun getVideoById(videoId: Long): VideoItem? = withContext(ioDispatcher) {
        videoDao.getVideoWithHistoryById(videoId)?.toDomain()
    }

    override suspend fun getVideoByUri(uri: String): VideoItem? = withContext(ioDispatcher) {
        videoDao.getVideoWithHistoryByUri(uri)?.toDomain()
    }

    override suspend fun scanLibrary(forceFullRescan: Boolean): Result<Int> = withContext(ioDispatcher) {
        scanMutex.withLock {
            runCatching {
                val now = System.currentTimeMillis()
                if (!forceFullRescan && lastScanTimestampMs > 0L && (now - lastScanTimestampMs) < MIN_RESCAN_INTERVAL_MS) {
                    return@runCatching 0
                }
                var totalDiscovered = 0

                val mediaStoreItems = scanner.scanDeviceVideos(now)
                upsertScannedItems(mediaStoreItems, now)
                if (mediaStoreItems.isNotEmpty() || forceFullRescan) {
                    videoDao.deleteStaleBySource("MEDIA_STORE", now)
                }
                totalDiscovered += mediaStoreItems.size

                val safFolders = folderMetaDao.getSafFolders()
                for (folder in safFolders) {
                    val treeUri = folder.treeUri ?: continue
                    val safItems = scanner.scanSafTree(treeUri, folder.displayName, now)
                    upsertScannedItems(safItems, now)
                    totalDiscovered += safItems.size
                }
                if (safFolders.isNotEmpty()) {
                    videoDao.deleteStaleBySource("SAF", now)
                }

                lastScanTimestampMs = now
                totalDiscovered
            }
        }
    }

    private suspend fun upsertScannedItems(items: List<VideoEntity>, scanMs: Long) {
        for (item in items) {
            val insertedId = videoDao.insertIgnore(item)
            if (insertedId == -1L) {
                videoDao.updateMetadataByUri(
                    uri = item.uri,
                    title = item.title,
                    fileName = item.fileName,
                    folderName = item.folderName,
                    folderPath = item.folderPath,
                    durationMs = item.durationMs,
                    sizeBytes = item.sizeBytes,
                    width = item.width,
                    height = item.height,
                    dateAddedSec = item.dateAddedSec,
                    mimeType = item.mimeType,
                    scanMs = scanMs
                )
            }
        }
    }

    override suspend fun addSafFolder(treeUri: String, displayName: String): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            val folderPath = "saf://$treeUri"
            folderMetaDao.upsert(
                FolderMetaEntity(
                    folderPath = folderPath,
                    displayName = displayName.ifBlank { "External Folder" },
                    isHidden = false,
                    isSafFolder = true,
                    treeUri = treeUri
                )
            )
            val now = System.currentTimeMillis()
            val items = scanner.scanSafTree(treeUri, displayName, now)
            upsertScannedItems(items, now)
            items.size
        }
    }

    override suspend fun removeSafFolder(treeUri: String) = withContext(ioDispatcher) {
        val folderPath = "saf://$treeUri"
        videoDao.deleteSafVideosInFolder(folderPath)
        folderMetaDao.deleteByTreeUri(treeUri)
    }

    override suspend fun setFolderHidden(folderPath: String, hidden: Boolean) = withContext(ioDispatcher) {
        val existing = folderMetaDao.getByPath(folderPath)
        folderMetaDao.upsert(
            existing?.copy(isHidden = hidden) ?: FolderMetaEntity(
                folderPath = folderPath,
                displayName = folderPath.substringAfterLast('/').ifBlank { "Folder" },
                isHidden = hidden,
                isSafFolder = false
            )
        )
    }

    override suspend fun toggleFavorite(videoId: Long): Boolean = withContext(ioDispatcher) {
        val current = videoDao.isFavorite(videoId) ?: false
        val updated = !current
        videoDao.setFavorite(videoId, updated)
        updated
    }

    override suspend fun savePlaybackProgress(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        engine: PlaybackEngineType?
    ) = withContext(ioDispatcher) {
        if (videoId <= 0L) return@withContext
        val existing = historyDao.getByVideoId(videoId)
        val completed = durationMs > 0L && positionMs >= (durationMs * 0.94f).toLong()
        val storedPosition = if (completed) 0L else positionMs.coerceAtLeast(0L)
        historyDao.upsert(
            PlaybackHistoryEntity(
                videoId = videoId,
                lastPositionMs = storedPosition,
                durationMs = durationMs.coerceAtLeast(existing?.durationMs ?: 0L),
                lastPlayedAtMs = System.currentTimeMillis(),
                completed = completed,
                playbackEnginePreference = engine?.name ?: existing?.playbackEnginePreference
            )
        )
    }

    override suspend fun ensureVideoRecord(item: VideoItem): Long = withContext(ioDispatcher) {
        val existing = videoDao.findByUri(item.uri)
        if (existing != null) return@withContext existing.id
        val entity = VideoEntity(
            uri = item.uri,
            title = item.title,
            fileName = item.fileName,
            folderName = item.folderName,
            folderPath = item.folderPath,
            durationMs = item.durationMs,
            sizeBytes = item.sizeBytes,
            width = item.width,
            height = item.height,
            dateAddedSec = item.dateAddedSec,
            mimeType = item.mimeType,
            source = item.source.name,
            isFavorite = item.isFavorite,
            lastSeenScanMs = System.currentTimeMillis()
        )
        val inserted = videoDao.insertIgnore(entity)
        if (inserted != -1L) inserted else videoDao.findByUri(item.uri)?.id ?: -1L
    }

    override suspend fun clearHistory() = withContext(ioDispatcher) {
        historyDao.clearAll()
    }

    override suspend fun removeHistoryEntry(videoId: Long) = withContext(ioDispatcher) {
        historyDao.deleteForVideo(videoId)
    }

    override suspend fun getSkipPoints(videoId: Long): SkipPoints? = withContext(ioDispatcher) {
        skipPointDao.getForVideo(videoId)?.let {
            SkipPoints(
                videoId = it.videoId,
                introStartMs = it.introStartMs,
                introEndMs = it.introEndMs,
                outroStartMs = it.outroStartMs
            )
        }
    }

    override suspend fun saveSkipPoints(skipPoints: SkipPoints) = withContext(ioDispatcher) {
        skipPointDao.upsert(
            SkipPointEntity(
                videoId = skipPoints.videoId,
                introStartMs = skipPoints.introStartMs,
                introEndMs = skipPoints.introEndMs,
                outroStartMs = skipPoints.outroStartMs
            )
        )
    }

    override suspend fun deleteSkipPoints(videoId: Long) = withContext(ioDispatcher) {
        skipPointDao.deleteForVideo(videoId)
    }

    override suspend fun validateAndPruneMissingVideos(): Int = withContext(ioDispatcher) {
        var removed = 0
        val local = videoDao.getBySource("MEDIA_STORE") + videoDao.getBySource("SAF")
        for (item in local) {
            if (!UriHelpers.isUriReadable(context, item.uri)) {
                videoDao.deleteById(item.id)
                removed++
            }
        }
        removed
    }

    private fun VideoWithHistory.toDomain(): VideoItem = VideoItem(
        id = id,
        uri = uri,
        title = title,
        fileName = fileName,
        folderName = folderName,
        folderPath = folderPath,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        width = width,
        height = height,
        dateAddedSec = dateAddedSec,
        mimeType = mimeType,
        source = runCatching { VideoSource.valueOf(source) }.getOrDefault(VideoSource.MEDIA_STORE),
        isFavorite = isFavorite,
        lastPositionMs = lastPositionMs ?: 0L,
        lastPlayedAtMs = lastPlayedAtMs ?: 0L,
        completed = completed ?: false,
        preferredEngine = playbackEnginePreference?.let {
            runCatching { PlaybackEngineType.valueOf(it) }.getOrNull()
        }
    )

    companion object {
        private const val MIN_RESCAN_INTERVAL_MS = 15_000L
    }
}

@Singleton
class SubtitleRepositoryImpl @Inject constructor(
    private val subtitleDao: SubtitleDao,
    private val openSubtitlesDataSource: OpenSubtitlesDataSource,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : SubtitleRepository {
    override fun observeSubtitlesForVideo(videoId: Long): Flow<List<SubtitleItem>> =
        subtitleDao.observeForVideo(videoId).map { list ->
            list.map {
                SubtitleItem(
                    id = it.subtitleId,
                    videoId = it.videoId,
                    language = it.language,
                    label = it.label,
                    fileUri = it.fileUri,
                    format = runCatching { SubtitleFormat.valueOf(it.format) }.getOrDefault(SubtitleFormat.SRT),
                    source = runCatching { SubtitleSource.valueOf(it.source) }.getOrDefault(SubtitleSource.LOCAL_FILE)
                )
            }
        }

    override suspend fun saveSubtitle(item: SubtitleItem): Long = withContext(ioDispatcher) {
        subtitleDao.insert(
            SubtitleEntity(
                subtitleId = item.id,
                videoId = item.videoId,
                language = item.language,
                label = item.label,
                fileUri = item.fileUri,
                format = item.format.name,
                source = item.source.name
            )
        )
    }

    override suspend fun deleteSubtitle(subtitleId: Long) = withContext(ioDispatcher) {
        subtitleDao.deleteById(subtitleId)
    }

    override suspend fun searchOnline(
        query: OnlineSubtitleSearchQuery,
        apiKey: String?,
        proxyUrl: String?
    ): Result<List<OnlineSubtitleResult>> = openSubtitlesDataSource.search(query, apiKey, proxyUrl)

    override suspend fun downloadOnlineSubtitle(
        fileId: Int,
        language: String,
        apiKey: String?,
        proxyUrl: String?
    ): Result<DownloadedSubtitle> = openSubtitlesDataSource.download(fileId, language, apiKey, proxyUrl)
}

@Singleton
class StreamRepositoryImpl @Inject constructor(
    private val streamDao: NetworkStreamDao,
    private val secretStore: SecureSecretStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : StreamRepository {
    override fun observeStreams(): Flow<List<NetworkStreamItem>> = streamDao.observeAll().map { list ->
        list.map {
            NetworkStreamItem(
                id = it.id,
                title = it.title,
                url = it.url,
                protocol = runCatching { StreamProtocol.valueOf(it.protocol) }.getOrDefault(StreamProtocol.HTTP),
                username = it.username,
                hasStoredPassword = it.hasStoredPassword && secretStore.hasSecret(secretKey(it.id)),
                isFavorite = it.isFavorite,
                lastPlayedAtMs = it.lastPlayedAtMs
            )
        }
    }

    override suspend fun saveStream(item: NetworkStreamItem, password: String?): Long = withContext(ioDispatcher) {
        val id = streamDao.upsert(
            NetworkStreamEntity(
                id = item.id,
                title = item.title.trim(),
                url = item.url.trim(),
                protocol = item.protocol.name,
                username = item.username?.trim()?.ifBlank { null },
                hasStoredPassword = !password.isNullOrEmpty() || item.hasStoredPassword,
                isFavorite = item.isFavorite,
                lastPlayedAtMs = item.lastPlayedAtMs
            )
        )
        val resolvedId = if (id > 0L) id else item.id
        if (!password.isNullOrEmpty() && resolvedId > 0L) {
            secretStore.putSecret(secretKey(resolvedId), password)
        }
        resolvedId
    }

    override suspend fun deleteStream(id: Long) = withContext(ioDispatcher) {
        secretStore.removeSecret(secretKey(id))
        streamDao.deleteById(id)
    }

    override suspend fun toggleFavorite(id: Long) = withContext(ioDispatcher) {
        streamDao.toggleFavorite(id)
    }

    override suspend fun markPlayed(id: Long) = withContext(ioDispatcher) {
        streamDao.updateLastPlayed(id, System.currentTimeMillis())
    }

    override suspend fun getStoredPassword(id: Long): String? = withContext(ioDispatcher) {
        secretStore.getSecret(secretKey(id))
    }

    private fun secretKey(id: Long) = "stream_password_$id"
}

@Singleton
class EqualizerRepositoryImpl @Inject constructor(
    private val presetDao: CustomEqPresetDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : EqualizerRepository {
    override fun observeCustomPresets(): Flow<List<CustomEqPreset>> = presetDao.observeAll().map { list ->
        list.map { entity ->
            val levels = entity.bandLevelsCsv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            CustomEqPreset(
                id = entity.id,
                name = entity.name,
                bandLevelsMb = levels,
                bassBoostStrength = entity.bassBoostStrength,
                virtualizerStrength = entity.virtualizerStrength,
                loudnessGainMb = entity.loudnessGainMb
            )
        }
    }

    override suspend fun saveCustomPreset(preset: CustomEqPreset): Long = withContext(ioDispatcher) {
        presetDao.upsert(
            CustomEqPresetEntity(
                id = preset.id,
                name = preset.name.trim(),
                bandLevelsCsv = preset.bandLevelsMb.joinToString(","),
                bassBoostStrength = preset.bassBoostStrength,
                virtualizerStrength = preset.virtualizerStrength,
                loudnessGainMb = preset.loudnessGainMb
            )
        )
    }

    override suspend fun deleteCustomPreset(id: Long) = withContext(ioDispatcher) {
        presetDao.deleteById(id)
    }
}
