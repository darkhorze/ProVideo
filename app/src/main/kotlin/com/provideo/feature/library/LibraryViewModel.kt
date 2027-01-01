package com.provideo.feature.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provideo.core.common.PermissionHelper
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.SortOption
import com.provideo.domain.model.SortOrder
import com.provideo.domain.model.VideoFilter
import com.provideo.domain.model.VideoFolder
import com.provideo.domain.model.VideoItem
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.VideoLibraryRepository
import com.provideo.domain.usecase.FilterAndSortVideosUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val hasPermission: Boolean = false,
    val hasPartialAccessOnly: Boolean = false,
    val isScanning: Boolean = false,
    val statusMessage: String? = null,
    val allVideos: List<VideoItem> = emptyList(),
    val filteredVideos: List<VideoItem> = emptyList(),
    val continueWatching: List<VideoItem> = emptyList(),
    val recentlyAdded: List<VideoItem> = emptyList(),
    val favorites: List<VideoItem> = emptyList(),
    val history: List<VideoItem> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val filter: VideoFilter = VideoFilter(),
    val showHiddenFolders: Boolean = false,
    val settings: AppSettings = AppSettings()
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val libraryRepository: VideoLibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val filterAndSortVideos: FilterAndSortVideosUseCase
) : ViewModel() {

    private val permissionState = MutableStateFlow(PermissionHelper.hasVideoPermission(context))
    private val partialAccessState = MutableStateFlow(PermissionHelper.hasPartialVideoPermissionOnly(context))
    private val isScanning = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val filterState = MutableStateFlow(VideoFilter())
    private val showHiddenFolders = MutableStateFlow(false)

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            libraryRepository.observeVideos(),
            libraryRepository.observeFavorites(),
            libraryRepository.observeHistory(),
            libraryRepository.observeFolders(),
            settingsRepository.settings
        ) { videos, favorites, history, folders, settings ->
            LibraryDataBundle(videos, favorites, history, folders, settings)
        },
        combine(
            permissionState,
            partialAccessState,
            isScanning,
            statusMessage,
            filterState
        ) { hasPerm, partial, scanning, msg, filter ->
            LibraryMetaBundle(hasPerm, partial, scanning, msg, filter)
        },
        showHiddenFolders
    ) { data, meta, showHidden ->
        val hiddenPaths = data.folders.filter { it.isHidden }.map { it.path }.toSet()
        val effectiveFilter = meta.filter.copy(
            includeHiddenFolders = showHidden || data.settings.scanHiddenFolders
        )
        val filtered = filterAndSortVideos(data.videos, effectiveFilter, hiddenPaths)
        val continueList = data.history.filter { !it.completed && it.lastPositionMs > 0L }.take(12)
        val recentList = data.videos
            .filter { it.folderPath !in hiddenPaths || showHidden }
            .sortedByDescending { it.dateAddedSec }
            .take(15)
        LibraryUiState(
            hasPermission = meta.hasPermission,
            hasPartialAccessOnly = meta.partialAccess,
            isScanning = meta.isScanning,
            statusMessage = meta.statusMessage,
            allVideos = data.videos,
            filteredVideos = filtered,
            continueWatching = continueList,
            recentlyAdded = recentList,
            favorites = data.favorites,
            history = data.history,
            folders = if (showHidden || data.settings.scanHiddenFolders) {
                data.folders
            } else {
                data.folders.filter { !it.isHidden }
            },
            filter = effectiveFilter,
            showHiddenFolders = showHidden || data.settings.scanHiddenFolders,
            settings = data.settings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LibraryUiState(
            hasPermission = PermissionHelper.hasVideoPermission(context),
            hasPartialAccessOnly = PermissionHelper.hasPartialVideoPermissionOnly(context)
        )
    )

    init {
        if (permissionState.value) {
            scanLibrary(force = false)
        }
    }

    fun refreshPermissionState() {
        val granted = PermissionHelper.hasVideoPermission(context)
        permissionState.value = granted
        partialAccessState.value = PermissionHelper.hasPartialVideoPermissionOnly(context)
        if (granted) {
            scanLibrary(force = true)
        }
    }

    fun scanLibrary(force: Boolean = true) {
        viewModelScope.launch {
            isScanning.value = true
            val result = libraryRepository.scanLibrary(forceFullRescan = force)
            isScanning.value = false
            result.onSuccess { count ->
                if (force) {
                    statusMessage.value = "Scanned $count video${if (count == 1) "" else "s"}."
                }
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Scan failed."
            }
        }
    }

    fun addSafFolder(treeUri: Uri) {
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            val displayName = treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')
                ?.ifBlank { "Selected Folder" } ?: "Selected Folder"
            isScanning.value = true
            val result = libraryRepository.addSafFolder(treeUri.toString(), displayName)
            isScanning.value = false
            result.onSuccess { count ->
                statusMessage.value = "Added $displayName ($count videos)."
            }.onFailure { err ->
                statusMessage.value = err.localizedMessage ?: "Unable to read selected folder."
            }
        }
    }

    fun removeSafFolder(treeUri: String) {
        viewModelScope.launch {
            libraryRepository.removeSafFolder(treeUri)
            statusMessage.value = "Removed folder from library."
        }
    }

    fun setFolderHidden(folderPath: String, hidden: Boolean) {
        viewModelScope.launch {
            libraryRepository.setFolderHidden(folderPath, hidden)
            statusMessage.value = if (hidden) "Folder hidden." else "Folder visible again."
        }
    }

    fun toggleShowHiddenFolders() {
        showHiddenFolders.update { !it }
    }

    fun updateSearchQuery(query: String) {
        filterState.update { it.copy(query = query) }
    }

    fun setSort(option: SortOption, order: SortOrder = filterState.value.sortOrder) {
        filterState.update { it.copy(sortOption = option, sortOrder = order) }
    }

    fun toggleSortOrder() {
        filterState.update {
            it.copy(sortOrder = if (it.sortOrder == SortOrder.ASC) SortOrder.DESC else SortOrder.ASC)
        }
    }

    fun toggleFavoritesFilter() {
        filterState.update { it.copy(onlyFavorites = !it.onlyFavorites) }
    }

    fun toggleUnwatchedFilter() {
        filterState.update { it.copy(onlyUnwatched = !it.onlyUnwatched, onlyWatched = false) }
    }

    fun setMinResolutionFilter(minHeight: Int?) {
        filterState.update { it.copy(minResolutionHeight = minHeight) }
    }

    fun toggleFavorite(videoId: Long) {
        viewModelScope.launch {
            libraryRepository.toggleFavorite(videoId)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            libraryRepository.clearHistory()
            statusMessage.value = "Playback history cleared."
        }
    }

    fun removeHistoryEntry(videoId: Long) {
        viewModelScope.launch {
            libraryRepository.removeHistoryEntry(videoId)
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    private data class LibraryDataBundle(
        val videos: List<VideoItem>,
        val favorites: List<VideoItem>,
        val history: List<VideoItem>,
        val folders: List<VideoFolder>,
        val settings: AppSettings
    )

    private data class LibraryMetaBundle(
        val hasPermission: Boolean,
        val partialAccess: Boolean,
        val isScanning: Boolean,
        val statusMessage: String?,
        val filter: VideoFilter
    )
}
