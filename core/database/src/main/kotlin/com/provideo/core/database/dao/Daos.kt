package com.provideo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.provideo.core.database.entity.CustomEqPresetEntity
import com.provideo.core.database.entity.FolderMetaEntity
import com.provideo.core.database.entity.NetworkStreamEntity
import com.provideo.core.database.entity.PlaybackHistoryEntity
import com.provideo.core.database.entity.SkipPointEntity
import com.provideo.core.database.entity.SubtitleEntity
import com.provideo.core.database.entity.VideoEntity
import com.provideo.core.database.entity.VideoWithHistory
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query(
        """
        SELECT v.id, v.uri, v.title, v.file_name, v.folder_name, v.folder_path,
               v.duration_ms, v.size_bytes, v.width, v.height, v.date_added_sec,
               v.mime_type, v.source, v.is_favorite,
               h.last_position_ms, h.last_played_at_ms, h.completed, h.playback_engine_preference
        FROM videos v
        LEFT JOIN playback_history h ON v.id = h.video_id
        WHERE v.source != 'NETWORK'
        ORDER BY v.date_added_sec DESC
        """
    )
    fun observeLocalVideosWithHistory(): Flow<List<VideoWithHistory>>

    @Query(
        """
        SELECT v.id, v.uri, v.title, v.file_name, v.folder_name, v.folder_path,
               v.duration_ms, v.size_bytes, v.width, v.height, v.date_added_sec,
               v.mime_type, v.source, v.is_favorite,
               h.last_position_ms, h.last_played_at_ms, h.completed, h.playback_engine_preference
        FROM videos v
        LEFT JOIN playback_history h ON v.id = h.video_id
        WHERE v.is_favorite = 1
        ORDER BY v.title ASC
        """
    )
    fun observeFavorites(): Flow<List<VideoWithHistory>>

    @Query(
        """
        SELECT v.id, v.uri, v.title, v.file_name, v.folder_name, v.folder_path,
               v.duration_ms, v.size_bytes, v.width, v.height, v.date_added_sec,
               v.mime_type, v.source, v.is_favorite,
               h.last_position_ms, h.last_played_at_ms, h.completed, h.playback_engine_preference
        FROM videos v
        INNER JOIN playback_history h ON v.id = h.video_id
        ORDER BY h.last_played_at_ms DESC
        """
    )
    fun observeHistory(): Flow<List<VideoWithHistory>>

    @Query(
        """
        SELECT v.id, v.uri, v.title, v.file_name, v.folder_name, v.folder_path,
               v.duration_ms, v.size_bytes, v.width, v.height, v.date_added_sec,
               v.mime_type, v.source, v.is_favorite,
               h.last_position_ms, h.last_played_at_ms, h.completed, h.playback_engine_preference
        FROM videos v
        LEFT JOIN playback_history h ON v.id = h.video_id
        WHERE v.id = :videoId
        LIMIT 1
        """
    )
    suspend fun getVideoWithHistoryById(videoId: Long): VideoWithHistory?

    @Query(
        """
        SELECT v.id, v.uri, v.title, v.file_name, v.folder_name, v.folder_path,
               v.duration_ms, v.size_bytes, v.width, v.height, v.date_added_sec,
               v.mime_type, v.source, v.is_favorite,
               h.last_position_ms, h.last_played_at_ms, h.completed, h.playback_engine_preference
        FROM videos v
        LEFT JOIN playback_history h ON v.id = h.video_id
        WHERE v.uri = :uri
        LIMIT 1
        """
    )
    suspend fun getVideoWithHistoryByUri(uri: String): VideoWithHistory?

    @Query("SELECT * FROM videos WHERE uri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE source = :source")
    suspend fun getBySource(source: String): List<VideoEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: VideoEntity): Long

    @Query(
        """
        UPDATE videos SET title = :title, file_name = :fileName, folder_name = :folderName,
            folder_path = :folderPath, duration_ms = :durationMs, size_bytes = :sizeBytes,
            width = :width, height = :height, date_added_sec = :dateAddedSec,
            mime_type = :mimeType, last_seen_scan_ms = :scanMs
        WHERE uri = :uri
        """
    )
    suspend fun updateMetadataByUri(
        uri: String,
        title: String,
        fileName: String,
        folderName: String,
        folderPath: String,
        durationMs: Long,
        sizeBytes: Long,
        width: Int,
        height: Int,
        dateAddedSec: Long,
        mimeType: String,
        scanMs: Long
    )

    @Query("DELETE FROM videos WHERE source = :source AND last_seen_scan_ms < :scanMs")
    suspend fun deleteStaleBySource(source: String, scanMs: Long): Int

    @Query("DELETE FROM videos WHERE id = :videoId")
    suspend fun deleteById(videoId: Long)

    @Query("DELETE FROM videos WHERE folder_path = :folderPath AND source = 'SAF'")
    suspend fun deleteSafVideosInFolder(folderPath: String)

    @Query("UPDATE videos SET is_favorite = :favorite WHERE id = :videoId")
    suspend fun setFavorite(videoId: Long, favorite: Boolean)

    @Query("SELECT is_favorite FROM videos WHERE id = :videoId")
    suspend fun isFavorite(videoId: Long): Boolean?
}

@Dao
interface PlaybackHistoryDao {
    @Upsert
    suspend fun upsert(entity: PlaybackHistoryEntity)

    @Query("SELECT * FROM playback_history WHERE video_id = :videoId LIMIT 1")
    suspend fun getByVideoId(videoId: Long): PlaybackHistoryEntity?

    @Query("DELETE FROM playback_history WHERE video_id = :videoId")
    suspend fun deleteForVideo(videoId: Long)

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}

@Dao
interface SubtitleDao {
    @Query("SELECT * FROM subtitles WHERE video_id = :videoId ORDER BY subtitle_id DESC")
    fun observeForVideo(videoId: Long): Flow<List<SubtitleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SubtitleEntity): Long

    @Query("DELETE FROM subtitles WHERE subtitle_id = :subtitleId")
    suspend fun deleteById(subtitleId: Long)
}

@Dao
interface FolderMetaDao {
    @Query("SELECT * FROM folder_meta")
    fun observeAll(): Flow<List<FolderMetaEntity>>

    @Query("SELECT * FROM folder_meta WHERE is_saf_folder = 1")
    suspend fun getSafFolders(): List<FolderMetaEntity>

    @Query("SELECT * FROM folder_meta WHERE folder_path = :path LIMIT 1")
    suspend fun getByPath(path: String): FolderMetaEntity?

    @Upsert
    suspend fun upsert(entity: FolderMetaEntity)

    @Query("DELETE FROM folder_meta WHERE tree_uri = :treeUri")
    suspend fun deleteByTreeUri(treeUri: String)
}

@Dao
interface SkipPointDao {
    @Query("SELECT * FROM skip_points WHERE video_id = :videoId LIMIT 1")
    suspend fun getForVideo(videoId: Long): SkipPointEntity?

    @Upsert
    suspend fun upsert(entity: SkipPointEntity)

    @Query("DELETE FROM skip_points WHERE video_id = :videoId")
    suspend fun deleteForVideo(videoId: Long)
}

@Dao
interface NetworkStreamDao {
    @Query("SELECT * FROM network_streams ORDER BY is_favorite DESC, last_played_at_ms DESC, title ASC")
    fun observeAll(): Flow<List<NetworkStreamEntity>>

    @Query("SELECT * FROM network_streams WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): NetworkStreamEntity?

    @Upsert
    suspend fun upsert(entity: NetworkStreamEntity): Long

    @Query("DELETE FROM network_streams WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE network_streams SET is_favorite = NOT is_favorite WHERE id = :id")
    suspend fun toggleFavorite(id: Long)

    @Query("UPDATE network_streams SET last_played_at_ms = :timestampMs WHERE id = :id")
    suspend fun updateLastPlayed(id: Long, timestampMs: Long)
}

@Dao
interface CustomEqPresetDao {
    @Query("SELECT * FROM custom_eq_presets ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomEqPresetEntity>>

    @Upsert
    suspend fun upsert(entity: CustomEqPresetEntity): Long

    @Query("DELETE FROM custom_eq_presets WHERE id = :id")
    suspend fun deleteById(id: Long)
}
