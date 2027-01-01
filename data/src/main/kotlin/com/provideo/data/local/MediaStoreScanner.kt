package com.provideo.data.local

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.provideo.core.common.FormatUtils
import com.provideo.core.common.IoDispatcher
import com.provideo.core.common.PermissionHelper
import com.provideo.core.common.UriHelpers
import com.provideo.core.database.entity.VideoEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun scanDeviceVideos(scanTimestampMs: Long): List<VideoEntity> = withContext(ioDispatcher) {
        if (!PermissionHelper.hasVideoPermission(context)) {
            return@withContext emptyList()
        }

        val collectionUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        val results = mutableListOf<VideoEntity>()

        context.contentResolver.query(
            collectionUri,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Video.Media.TITLE)
            val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1
            @Suppress("DEPRECATION")
            val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(collectionUri, id).toString()
                val fileName = cursor.getString(displayCol)?.takeIf { it.isNotBlank() } ?: "Video_$id"
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                val title = rawTitle?.takeIf { it.isNotBlank() } ?: FormatUtils.stripExtension(fileName)
                val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val width = if (widthCol >= 0) cursor.getInt(widthCol).coerceAtLeast(0) else 0
                val height = if (heightCol >= 0) cursor.getInt(heightCol).coerceAtLeast(0) else 0
                val dateAddedSec = if (dateCol >= 0) cursor.getLong(dateCol).coerceAtLeast(0L) else 0L
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "video/*" else "video/*"

                val folderPath = when {
                    relPathCol >= 0 -> cursor.getString(relPathCol)?.trimEnd('/')?.ifBlank { "Internal Storage" }
                        ?: "Internal Storage"
                    dataCol >= 0 -> cursor.getString(dataCol)?.let { File(it).parent } ?: "Internal Storage"
                    else -> "Internal Storage"
                }
                val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                val folderName = bucketName?.takeIf { it.isNotBlank() }
                    ?: folderPath.substringAfterLast('/').ifBlank { "Internal Storage" }

                results.add(
                    VideoEntity(
                        uri = contentUri,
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
                        source = "MEDIA_STORE",
                        lastSeenScanMs = scanTimestampMs
                    )
                )
            }
        }
        results
    }

    suspend fun scanSafTree(
        treeUriString: String,
        displayName: String,
        scanTimestampMs: Long
    ): List<VideoEntity> = withContext(ioDispatcher) {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return@withContext emptyList()
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val results = mutableListOf<VideoEntity>()
        val folderPath = "saf://$treeUriString"
        traverseDocumentTree(
            node = root,
            folderName = displayName,
            folderPath = folderPath,
            scanTimestampMs = scanTimestampMs,
            depth = 0,
            out = results
        )
        results
    }

    private fun traverseDocumentTree(
        node: DocumentFile,
        folderName: String,
        folderPath: String,
        scanTimestampMs: Long,
        depth: Int,
        out: MutableList<VideoEntity>
    ) {
        if (depth > 5 || out.size >= 5000) return
        val children = runCatching { node.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (child.isDirectory) {
                val childName = child.name ?: continue
                if (childName.startsWith(".")) continue
                traverseDocumentTree(child, childName, folderPath, scanTimestampMs, depth + 1, out)
            } else if (child.isFile) {
                val name = child.name ?: continue
                val mime = child.type ?: ""
                val isVideo = mime.startsWith("video/") || UriHelpers.isVideoFileName(name)
                if (!isVideo) continue
                out.add(
                    VideoEntity(
                        uri = child.uri.toString(),
                        title = FormatUtils.stripExtension(name),
                        fileName = name,
                        folderName = folderName,
                        folderPath = folderPath,
                        durationMs = 0L,
                        sizeBytes = child.length().coerceAtLeast(0L),
                        width = 0,
                        height = 0,
                        dateAddedSec = (child.lastModified() / 1000L).coerceAtLeast(0L),
                        mimeType = if (mime.isNotBlank()) mime else "video/*",
                        source = "SAF",
                        lastSeenScanMs = scanTimestampMs
                    )
                )
            }
        }
    }
}
