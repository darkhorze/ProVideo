package com.provideo.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "videos",
    indices = [
        Index(value = ["uri"], unique = true),
        Index(value = ["folder_path"]),
        Index(value = ["date_added_sec"])
    ]
)
data class VideoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val uri: String,
    val title: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "folder_name")
    val folderName: String,
    @ColumnInfo(name = "folder_path")
    val folderPath: String,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "date_added_sec")
    val dateAddedSec: Long,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    val source: String = "MEDIA_STORE",
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "last_seen_scan_ms")
    val lastSeenScanMs: Long = 0L
)

@Entity(
    tableName = "playback_history",
    foreignKeys = [
        ForeignKey(
            entity = VideoEntity::class,
            parentColumns = ["id"],
            childColumns = ["video_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["last_played_at_ms"])]
)
data class PlaybackHistoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: Long,
    @ColumnInfo(name = "last_position_ms")
    val lastPositionMs: Long,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long,
    val completed: Boolean,
    @ColumnInfo(name = "playback_engine_preference")
    val playbackEnginePreference: String? = null
)

@Entity(
    tableName = "subtitles",
    foreignKeys = [
        ForeignKey(
            entity = VideoEntity::class,
            parentColumns = ["id"],
            childColumns = ["video_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["video_id"])]
)
data class SubtitleEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "subtitle_id")
    val subtitleId: Long = 0L,
    @ColumnInfo(name = "video_id")
    val videoId: Long,
    val language: String,
    val label: String,
    @ColumnInfo(name = "file_uri")
    val fileUri: String,
    val format: String,
    val source: String
)

@Entity(tableName = "folder_meta")
data class FolderMetaEntity(
    @PrimaryKey
    @ColumnInfo(name = "folder_path")
    val folderPath: String,
    @ColumnInfo(name = "display_name")
    val displayName: String,
    @ColumnInfo(name = "is_hidden")
    val isHidden: Boolean = false,
    @ColumnInfo(name = "is_saf_folder")
    val isSafFolder: Boolean = false,
    @ColumnInfo(name = "tree_uri")
    val treeUri: String? = null
)

@Entity(
    tableName = "skip_points",
    foreignKeys = [
        ForeignKey(
            entity = VideoEntity::class,
            parentColumns = ["id"],
            childColumns = ["video_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class SkipPointEntity(
    @PrimaryKey
    @ColumnInfo(name = "video_id")
    val videoId: Long,
    @ColumnInfo(name = "intro_start_ms")
    val introStartMs: Long? = null,
    @ColumnInfo(name = "intro_end_ms")
    val introEndMs: Long? = null,
    @ColumnInfo(name = "outro_start_ms")
    val outroStartMs: Long? = null
)

@Entity(
    tableName = "network_streams",
    indices = [Index(value = ["url"], unique = true)]
)
data class NetworkStreamEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val url: String,
    val protocol: String,
    val username: String? = null,
    @ColumnInfo(name = "has_stored_password")
    val hasStoredPassword: Boolean = false,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long = 0L
)

@Entity(tableName = "custom_eq_presets")
data class CustomEqPresetEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "band_levels_csv")
    val bandLevelsCsv: String,
    @ColumnInfo(name = "bass_boost_strength")
    val bassBoostStrength: Int,
    @ColumnInfo(name = "virtualizer_strength")
    val virtualizerStrength: Int,
    @ColumnInfo(name = "loudness_gain_mb")
    val loudnessGainMb: Int
)

data class VideoWithHistory(
    val id: Long,
    val uri: String,
    val title: String,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "folder_name")
    val folderName: String,
    @ColumnInfo(name = "folder_path")
    val folderPath: String,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "date_added_sec")
    val dateAddedSec: Long,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    val source: String,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean,
    @ColumnInfo(name = "last_position_ms")
    val lastPositionMs: Long?,
    @ColumnInfo(name = "last_played_at_ms")
    val lastPlayedAtMs: Long?,
    val completed: Boolean?,
    @ColumnInfo(name = "playback_engine_preference")
    val playbackEnginePreference: String?
)
