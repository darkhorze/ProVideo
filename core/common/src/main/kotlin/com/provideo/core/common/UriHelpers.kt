package com.provideo.core.common

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

object UriHelpers {
    private val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")
    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "m2ts", "flv", "wmv", "3gp", "ogv", "mpg", "mpeg"
    )

    fun sanitizeFileName(raw: String, fallback: String = "file"): String {
        val cleaned = raw
            .replace('\\', '_')
            .replace('/', '_')
            .replace("..", "_")
            .replace(Regex("[^a-zA-Z0-9._()\\- ]"), "_")
            .trim()
        return cleaned.ifBlank { fallback }.take(180)
    }

    fun extensionOf(nameOrUri: String): String {
        val withoutQuery = nameOrUri.substringBefore('?').substringBefore('#')
        val lastSegment = withoutQuery.substringAfterLast('/')
        val dot = lastSegment.lastIndexOf('.')
        return if (dot >= 0 && dot < lastSegment.lastIndex) {
            lastSegment.substring(dot + 1).lowercase(Locale.US)
        } else {
            ""
        }
    }

    fun isSubtitleFileName(name: String): Boolean = extensionOf(name) in SUBTITLE_EXTENSIONS

    fun isVideoFileName(name: String): Boolean = extensionOf(name) in VIDEO_EXTENSIONS

    fun subtitleMimeType(extensionOrName: String): String {
        return when (extensionOf(extensionOrName)) {
            "srt" -> "application/x-subrip"
            "ass", "ssa" -> "text/x-ssa"
            "vtt" -> "text/vtt"
            else -> "application/x-subrip"
        }
    }

    fun getDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
            } else {
                uri.lastPathSegment
            }
        }.getOrNull()
    }

    fun isUriReadable(context: Context, uriString: String): Boolean {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return when (uri.scheme?.lowercase(Locale.US)) {
            "http", "https", "rtsp", "rtsps", "smb", "ftp", "ftps", "sftp" -> true
            ContentResolver.SCHEME_CONTENT, ContentResolver.SCHEME_FILE -> {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
            }
            else -> false
        }
    }
}

/**
 * Computes the standard 64-bit OpenSubtitles movie hash (first 64 KB + last 64 KB + file size).
 */
object OpenSubtitlesHashCalculator {
    private const val CHUNK_SIZE_BYTES = 65536

    fun computeHash(context: Context, uri: Uri): String? {
        return runCatching {
            val afd = context.contentResolver.openAssetFileDescriptor(uri, "r") ?: return null
            afd.use {
                val fileSize = it.length
                if (fileSize < CHUNK_SIZE_BYTES) return null
                it.createInputStream().use { stream ->
                    computeFromFileChannel(stream, fileSize)
                }
            }
        }.getOrNull()
    }

    private fun computeFromFileChannel(stream: InputStream, fileSize: Long): String? {
        val head = ByteArray(CHUNK_SIZE_BYTES)
        if (!readFully(stream, head)) return null

        val skipTarget = fileSize - CHUNK_SIZE_BYTES.toLong() * 2L
        var skipped = 0L
        while (skipped < skipTarget) {
            val n = stream.skip(skipTarget - skipped)
            if (n <= 0L) {
                val b = stream.read()
                if (b == -1) return null
                skipped += 1L
            } else {
                skipped += n
            }
        }

        val tail = ByteArray(CHUNK_SIZE_BYTES)
        if (!readFully(stream, tail)) return null

        val hash = fileSize + sumLongsLittleEndian(head) + sumLongsLittleEndian(tail)
        return String.format(Locale.US, "%016x", hash)
    }

    internal fun sumLongsLittleEndian(bytes: ByteArray): Long {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var sum = 0L
        while (buffer.remaining() >= 8) {
            sum += buffer.long
        }
        return sum
    }

    private fun readFully(stream: InputStream, dest: ByteArray): Boolean {
        var offset = 0
        while (offset < dest.size) {
            val read = stream.read(dest, offset, dest.size - offset)
            if (read == -1) return false
            offset += read
        }
        return true
    }
}
