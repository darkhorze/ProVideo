package com.provideo.core.network.opensubtitles

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import retrofit2.http.Url

@Serializable
data class OpenSubtitlesSearchResponse(
    @SerialName("total_count") val totalCount: Int = 0,
    val data: List<OpenSubtitlesEntry> = emptyList()
)

@Serializable
data class OpenSubtitlesEntry(
    val id: String = "",
    val attributes: OpenSubtitlesAttributes = OpenSubtitlesAttributes()
)

@Serializable
data class OpenSubtitlesAttributes(
    val language: String = "en",
    @SerialName("download_count") val downloadCount: Int = 0,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    val ratings: Double = 0.0,
    val release: String = "",
    @SerialName("feature_details") val featureDetails: OpenSubtitlesFeatureDetails? = null,
    val files: List<OpenSubtitlesFileRef> = emptyList()
)

@Serializable
data class OpenSubtitlesFeatureDetails(
    val title: String? = null,
    @SerialName("movie_name") val movieName: String? = null,
    @SerialName("imdb_id") val imdbId: Long? = null
)

@Serializable
data class OpenSubtitlesFileRef(
    @SerialName("file_id") val fileId: Int = 0,
    @SerialName("file_name") val fileName: String = ""
)

@Serializable
data class OpenSubtitlesDownloadRequest(
    @SerialName("file_id") val fileId: Int
)

@Serializable
data class OpenSubtitlesDownloadResponse(
    val link: String = "",
    @SerialName("file_name") val fileName: String = "",
    val remaining: Int? = null,
    val message: String? = null
)

interface OpenSubtitlesApi {
    @GET
    suspend fun searchSubtitles(
        @Url url: String,
        @Header("Api-Key") apiKey: String?,
        @Header("User-Agent") userAgent: String,
        @Query("query") query: String? = null,
        @Query("moviehash") movieHash: String? = null,
        @Query("imdb_id") imdbId: String? = null,
        @Query("languages") languages: String? = null,
        @Query("order_by") orderBy: String = "download_count",
        @Query("order_direction") orderDirection: String = "desc"
    ): Response<OpenSubtitlesSearchResponse>

    @POST
    suspend fun requestDownloadLink(
        @Url url: String,
        @Header("Api-Key") apiKey: String?,
        @Header("User-Agent") userAgent: String,
        @Body request: OpenSubtitlesDownloadRequest
    ): Response<OpenSubtitlesDownloadResponse>
}
