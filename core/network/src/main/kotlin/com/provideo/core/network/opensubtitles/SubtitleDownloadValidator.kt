package com.provideo.core.network.opensubtitles

import android.content.Context
import android.net.Uri
import com.provideo.core.common.UriHelpers
import com.provideo.domain.model.DownloadedSubtitle
import com.provideo.domain.model.SubtitleFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads, validates, and safely extracts subtitle files (protects against zip-slip,
 * zip-bombs, non-subtitle MIME payloads, and path traversal).
 */
@Singleton
class SubtitleDownloadValidator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    fun downloadAndValidate(
        downloadUrl: String,
        suggestedFileName: String,
        language: String
    ): Result<DownloadedSubtitle> = runCatching {
        val parsed = Uri.parse(downloadUrl)
        val scheme = parsed.scheme?.lowercase(Locale.US)
        require(scheme == "https" || scheme == "http") {
            "Subtitle download URL must use HTTP or HTTPS."
        }
        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", OpenSubtitlesDataSource.DEFAULT_USER_AGENT)
            .build()

        okHttpClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) {
                "Download failed with HTTP ${response.code}."
            }
            val body = response.body ?: error("Subtitle response body was empty.")
            val contentLength = body.contentLength()
            check(contentLength <= MAX_DOWNLOAD_BYTES) {
                "Subtitle file exceeds safe size limit."
            }
            val rawBytes = readBounded(body.byteStream(), MAX_DOWNLOAD_BYTES)
            saveValidatedBytes(rawBytes, suggestedFileName, language)
        }
    }

    internal fun saveValidatedBytes(
        rawBytes: ByteArray,
        suggestedFileName: String,
        language: String
    ): DownloadedSubtitle {
        val subtitlesDir = File(context.filesDir, "subtitles").apply { mkdirs() }
        return saveValidatedBytesToDir(
            rawBytes = rawBytes,
            suggestedFileName = suggestedFileName,
            language = language,
            subtitlesDir = subtitlesDir,
            toUriString = { file -> Uri.fromFile(file).toString() }
        )
    }

    internal fun saveValidatedBytesToDir(
        rawBytes: ByteArray,
        suggestedFileName: String,
        language: String,
        subtitlesDir: File,
        toUriString: (File) -> String = { it.toURI().toString() }
    ): DownloadedSubtitle {
        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() &&
            rawBytes[1] == 0x4B.toByte() &&
            (rawBytes[2] == 0x03.toByte() || rawBytes[2] == 0x05.toByte())

        val (finalName, contentBytes) = if (isZip) {
            extractFirstValidSubtitleFromZip(rawBytes)
        } else {
            val safeName = UriHelpers.sanitizeFileName(suggestedFileName, "subtitle.srt")
            val withExt = if (UriHelpers.isSubtitleFileName(safeName)) safeName else "$safeName.srt"
            withExt to rawBytes
        }

        check(contentBytes.isNotEmpty()) { "Downloaded subtitle file is empty." }
        check(contentBytes.size <= MAX_EXTRACTED_BYTES) { "Extracted subtitle exceeds safe size limit." }
        check(looksLikeTextSubtitle(contentBytes)) {
            "Downloaded content does not appear to be a valid text subtitle file."
        }

        val format = detectFormat(finalName, contentBytes)
        subtitlesDir.mkdirs()
        val targetName = "${System.currentTimeMillis()}_${UriHelpers.sanitizeFileName(finalName, "sub.srt")}"
        val targetFile = File(subtitlesDir, targetName).canonicalFile
        val canonicalParent = subtitlesDir.canonicalPath + File.separator
        check(targetFile.path.startsWith(canonicalParent)) { "Invalid destination path." }

        targetFile.writeBytes(contentBytes)
        return DownloadedSubtitle(
            localUri = toUriString(targetFile),
            fileName = finalName,
            language = language,
            format = format,
            sizeBytes = contentBytes.size.toLong()
        )
    }

    private fun extractFirstValidSubtitleFromZip(zipBytes: ByteArray): Pair<String, ByteArray> {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            var entriesInspected = 0
            while (entry != null && entriesInspected < MAX_ZIP_ENTRIES) {
                entriesInspected++
                val entryName = entry.name
                if (!entry.isDirectory &&
                    !entryName.contains("..") &&
                    !entryName.startsWith("/") &&
                    !entryName.contains("\\") &&
                    UriHelpers.isSubtitleFileName(entryName)
                ) {
                    val baseName = UriHelpers.sanitizeFileName(entryName.substringAfterLast('/'), "subtitle.srt")
                    val extracted = readBounded(zis, MAX_EXTRACTED_BYTES)
                    return baseName to extracted
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        error("Archive did not contain a supported subtitle file (.srt, .ass, .ssa, .vtt).")
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n == -1) break
            total += n
            check(total <= maxBytes) { "Subtitle payload exceeds maximum allowed size." }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    internal fun looksLikeTextSubtitle(bytes: ByteArray): Boolean {
        val sampleLen = minOf(bytes.size, 4096)
        var nullCount = 0
        for (i in 0 until sampleLen) {
            if (bytes[i] == 0.toByte()) nullCount++
        }
        // Allow UTF-16 BOM files, otherwise reject binary payloads with many null bytes
        val hasUtf16Bom = bytes.size >= 2 && (
            (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) ||
                (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte())
            )
        return hasUtf16Bom || nullCount == 0
    }

    internal fun detectFormat(fileName: String, bytes: ByteArray): SubtitleFormat {
        return when (UriHelpers.extensionOf(fileName)) {
            "srt" -> SubtitleFormat.SRT
            "ass" -> SubtitleFormat.ASS
            "ssa" -> SubtitleFormat.SSA
            "vtt" -> SubtitleFormat.VTT
            else -> {
                val head = String(bytes, 0, minOf(bytes.size, 256), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\n', '\r')
                when {
                    head.startsWith("WEBVTT") -> SubtitleFormat.VTT
                    head.contains("[Script Info]", ignoreCase = true) -> SubtitleFormat.ASS
                    Regex("^\\d+\\s*\\r?\\n\\d{2}:\\d{2}:\\d{2}").containsMatchIn(head) -> SubtitleFormat.SRT
                    else -> SubtitleFormat.UNKNOWN
                }
            }
        }
    }

    companion object {
        const val MAX_DOWNLOAD_BYTES = 5 * 1024 * 1024 // 5 MB
        const val MAX_EXTRACTED_BYTES = 10 * 1024 * 1024 // 10 MB
        const val MAX_ZIP_ENTRIES = 32
    }
}
