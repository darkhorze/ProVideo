package com.provideo.navigation

import android.net.Uri

object Routes {
    const val HOME = "home"
    const val VIDEOS = "videos"
    const val FOLDERS = "folders"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val FAVORITES = "favorites"
    const val FOLDER_DETAIL = "folder_detail/{folderPath}/{folderName}"
    const val PLAYER = "player?videoId={videoId}&uri={uri}&title={title}&startMs={startMs}&engine={engine}&streamId={streamId}"
    const val SUBTITLES = "subtitles/{videoId}"
    const val ONLINE_SUBTITLES = "online_subtitles?videoId={videoId}&title={title}&uri={uri}"
    const val EQUALIZER = "equalizer"
    const val NETWORK_STREAMING = "network_streaming"
    const val ENGINE_SETTINGS = "engine_settings"
    const val CINEMA_SETTINGS = "cinema_settings"
    const val GESTURE_SETTINGS = "gesture_settings"
    const val SUBTITLE_SETTINGS = "subtitle_settings"
    const val VIDEO_INFO = "video_info/{videoId}"
    const val ABOUT = "about"

    fun folderDetail(path: String, name: String): String =
        "folder_detail/${Uri.encode(path)}/${Uri.encode(name)}"

    fun player(
        videoId: Long = -1L,
        uri: String = "",
        title: String = "",
        startMs: Long = -1L,
        engine: String = "AUTO",
        streamId: Long = -1L
    ): String =
        "player?videoId=$videoId&uri=${Uri.encode(uri)}&title=${Uri.encode(title)}&startMs=$startMs&engine=$engine&streamId=$streamId"

    fun onlineSubtitles(videoId: Long = -1L, title: String = "", uri: String = ""): String =
        "online_subtitles?videoId=$videoId&title=${Uri.encode(title)}&uri=${Uri.encode(uri)}"

    fun subtitles(videoId: Long): String = "subtitles/$videoId"
    fun videoInfo(videoId: Long): String = "video_info/$videoId"

    val bottomNavRoutes = setOf(HOME, VIDEOS, FOLDERS, HISTORY, SETTINGS)
}
