package com.provideo.core.network.opensubtitles

import com.provideo.core.common.IoDispatcher
import com.provideo.domain.model.DownloadedSubtitle
import com.provideo.domain.model.OnlineSubtitleResult
import com.provideo.domain.model.OnlineSubtitleSearchQuery
import com.provideo.domain.model.SubtitleFormat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.SocketTimeoutException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates OpenSubtitles REST API v1 searches & downloads.
 * Supports either a user-configured backend proxy URL (recommended to protect API keys)
 * or a user-supplied OpenSubtitles API key stored in Android Keystore.
 * No private API keys are hardcoded in the APK.
 */
@Singleton
class OpenSubtitlesDataSource @Inject constructor(
    private val api: OpenSubtitlesApi,
    private val validator: SubtitleDownloadValidator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun search(
        query: OnlineSubtitleSearchQuery,
        apiKey: String?,
        proxyUrl: String?
    ): Result<List<OnlineSubtitleResult>> = withContext(ioDispatcher) {
        val baseUrl = resolveBaseUrl(proxyUrl)
        val usingProxy = !proxyUrl.isNullOrBlank()
        if (!usingProxy && apiKey.isNullOrBlank()) {
            return@withContext Result.failure(
                IllegalStateException(
                    "OpenSubtitles requires either a backend proxy URL or your personal API key. " +
                        "Configure one in Settings > Subtitles (no private keys are bundled in the app)."
                )
            )
        }

        val searchText = query.query.trim().ifBlank { query.fileName.trim() }.ifBlank { null }
        val hash = query.movieHash?.trim()?.ifBlank { null }
        val imdb = query.imdbId?.trim()?.removePrefix("tt")?.ifBlank { null }
        if (searchText == null && hash == null && imdb == null) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a movie name, release filename, IMDb ID, or file hash.")
            )
        }

        val langs = query.languages.filter { it.isNotBlank() }.joinToString(",").ifBlank { null }
        try {
            val response = api.searchSubtitles(
                url = "$baseUrl/subtitles",
                apiKey = if (usingProxy && apiKey.isNullOrBlank()) null else apiKey,
                userAgent = DEFAULT_USER_AGENT,
                query = searchText,
                movieHash = hash,
                imdbId = imdb,
                languages = langs
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(mapHttpError(response.code(), "search"))
            }
            val body = response.body() ?: return@withContext Result.success(emptyList())
            val results = body.data.mapNotNull { entry ->
                val fileRef = entry.attributes.files.firstOrNull() ?: return@mapNotNull null
                if (fileRef.fileId <= 0) return@mapNotNull null
                val title = entry.attributes.featureDetails?.title
                    ?: entry.attributes.featureDetails?.movieName
                    ?: entry.attributes.release.ifBlank { fileRef.fileName }
                val ext = fileRef.fileName.substringAfterLast('.', "").lowercase()
                val format = when (ext) {
                    "srt" -> SubtitleFormat.SRT
                    "ass" -> SubtitleFormat.ASS
                    "ssa" -> SubtitleFormat.SSA
                    "vtt" -> SubtitleFormat.VTT
                    else -> SubtitleFormat.SRT
                }
                OnlineSubtitleResult(
                    fileId = fileRef.fileId,
                    title = title,
                    releaseName = entry.attributes.release.ifBlank { fileRef.fileName },
                    language = entry.attributes.language,
                    format = format,
                    downloadCount = entry.attributes.downloadCount,
                    rating = entry.attributes.ratings,
                    hearingImpaired = entry.attributes.hearingImpaired,
                    imdbId = entry.attributes.featureDetails?.imdbId?.let { "tt$it" }
                )
            }
            Result.success(results)
        } catch (e: SocketTimeoutException) {
            Result.failure(IOException("OpenSubtitles request timed out. Please check your connection and retry.", e))
        } catch (e: IOException) {
            Result.failure(IOException("Unable to reach subtitle service. Check network connectivity or proxy URL.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun download(
        fileId: Int,
        language: String,
        apiKey: String?,
        proxyUrl: String?
    ): Result<DownloadedSubtitle> = withContext(ioDispatcher) {
        val baseUrl = resolveBaseUrl(proxyUrl)
        val usingProxy = !proxyUrl.isNullOrBlank()
        if (!usingProxy && apiKey.isNullOrBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Configure a proxy URL or API key in Settings > Subtitles before downloading.")
            )
        }
        try {
            val response = api.requestDownloadLink(
                url = "$baseUrl/download",
                apiKey = if (usingProxy && apiKey.isNullOrBlank()) null else apiKey,
                userAgent = DEFAULT_USER_AGENT,
                request = OpenSubtitlesDownloadRequest(fileId = fileId)
            )
            if (!response.isSuccessful) {
                return@withContext Result.failure(mapHttpError(response.code(), "download"))
            }
            val payload = response.body()
                ?: return@withContext Result.failure(IOException("Empty response from subtitle service."))
            if (payload.link.isBlank()) {
                return@withContext Result.failure(
                    IOException(payload.message ?: "Download link unavailable for this subtitle.")
                )
            }
            val suggested = payload.fileName.ifBlank { "subtitle_$fileId.srt" }
            validator.downloadAndValidate(payload.link, suggested, language)
        } catch (e: SocketTimeoutException) {
            Result.failure(IOException("Subtitle download timed out.", e))
        } catch (e: IOException) {
            Result.failure(IOException("Network error while downloading subtitle.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveBaseUrl(proxyUrl: String?): String {
        val trimmed = proxyUrl?.trim()?.trimEnd('/')
        return if (!trimmed.isNullOrEmpty() && (trimmed.startsWith("https://") || trimmed.startsWith("http://"))) {
            trimmed
        } else {
            DEFAULT_BASE_URL
        }
    }

    private fun mapHttpError(code: Int, action: String): Exception = when (code) {
        401, 403 -> IllegalStateException(
            "Authentication failed (HTTP $code). Verify your OpenSubtitles API key or backend proxy credentials."
        )
        404 -> IllegalStateException("Requested subtitle was not found on the server (HTTP 404).")
        406 -> IllegalStateException("Subtitle request parameters were rejected (HTTP 406).")
        429 -> IllegalStateException(
            "OpenSubtitles rate limit reached (HTTP 429). Please wait before retrying $action."
        )
        503 -> IllegalStateException("OpenSubtitles service is temporarily unavailable (HTTP 503).")
        else -> IOException("Subtitle $action failed with HTTP $code.")
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.opensubtitles.com/api/v1"
        const val DEFAULT_USER_AGENT = "ProVideoAndroid v1.0.0"
    }
}
