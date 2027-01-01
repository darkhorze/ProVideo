package com.provideo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SubtitleFormat {
    SRT,
    ASS,
    SSA,
    VTT,
    EMBEDDED,
    UNKNOWN
}

@Serializable
enum class SubtitleSource {
    EMBEDDED,
    LOCAL_FILE,
    OPENSUBTITLES
}

@Serializable
enum class SubtitleFontFamily {
    SANS_SERIF,
    SERIF,
    MONOSPACE,
    CONDENSED
}

@Serializable
data class SubtitleStyle(
    val fontSizeSp: Float = 18f,
    val fontFamily: SubtitleFontFamily = SubtitleFontFamily.SANS_SERIF,
    val textColorHex: Long = 0xFFFFFFFFL,
    val backgroundOpacity: Float = 0.45f,
    val shadowEnabled: Boolean = true,
    val bottomMarginFraction: Float = 0.08f,
    val delayMs: Long = 0L
) {
    companion object {
        val CinemaWhite = SubtitleStyle(
            fontSizeSp = 20f,
            fontFamily = SubtitleFontFamily.SANS_SERIF,
            textColorHex = 0xFFFFFFFFL,
            backgroundOpacity = 0.0f,
            shadowEnabled = true,
            bottomMarginFraction = 0.09f
        )
        val CinemaYellow = SubtitleStyle(
            fontSizeSp = 20f,
            fontFamily = SubtitleFontFamily.SANS_SERIF,
            textColorHex = 0xFFFFD54FL,
            backgroundOpacity = 0.0f,
            shadowEnabled = true,
            bottomMarginFraction = 0.09f
        )
    }
}

data class SubtitleItem(
    val id: Long,
    val videoId: Long,
    val language: String,
    val label: String,
    val fileUri: String,
    val format: SubtitleFormat,
    val source: SubtitleSource
)

data class OnlineSubtitleSearchQuery(
    val query: String = "",
    val fileName: String = "",
    val movieHash: String? = null,
    val imdbId: String? = null,
    val languages: List<String> = listOf("en")
)

data class OnlineSubtitleResult(
    val fileId: Int,
    val title: String,
    val releaseName: String,
    val language: String,
    val format: SubtitleFormat,
    val downloadCount: Int,
    val rating: Double,
    val hearingImpaired: Boolean,
    val imdbId: String? = null
)

data class DownloadedSubtitle(
    val localUri: String,
    val fileName: String,
    val language: String,
    val format: SubtitleFormat,
    val sizeBytes: Long
)
