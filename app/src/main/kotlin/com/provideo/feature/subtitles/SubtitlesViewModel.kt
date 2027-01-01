package com.provideo.feature.subtitles

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provideo.core.common.IoDispatcher
import com.provideo.core.common.OpenSubtitlesHashCalculator
import com.provideo.core.common.UriHelpers
import com.provideo.domain.model.AppSettings
import com.provideo.domain.model.ExternalSubtitleRequest
import com.provideo.domain.model.OnlineSubtitleResult
import com.provideo.domain.model.OnlineSubtitleSearchQuery
import com.provideo.domain.model.SubtitleFormat
import com.provideo.domain.model.SubtitleItem
import com.provideo.domain.model.SubtitleSource
import com.provideo.domain.model.SubtitleStyle
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.SubtitleRepository
import com.provideo.playback.manager.PlaybackEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class OnlineSubtitlesUiState(
    val query: String = "",
    val imdbId: String = "",
    val computedHash: String? = null,
    val selectedLanguages: Set<String> = setOf("en"),
    val isSearching: Boolean = false,
    val isDownloadingId: Int? = null,
    val results: List<OnlineSubtitleResult> = emptyList(),
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val hasApiKeyConfigured: Boolean = false,
    val proxyUrl: String = ""
)

@HiltViewModel
class SubtitlesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val subtitleRepository: SubtitleRepository,
    private val settingsRepository: SettingsRepository,
    private val engineManager: PlaybackEngineManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings()
    )

    private val _online = MutableStateFlow(OnlineSubtitlesUiState())
    val onlineState: StateFlow<OnlineSubtitlesUiState> = _online.asStateFlow()

    init {
        viewModelScope.launch {
            val s = settingsRepository.settings.first()
            val hasKey = !settingsRepository.getOpenSubtitlesApiKey().isNullOrBlank()
            _online.update {
                it.copy(
                    selectedLanguages = setOf(s.preferredSubtitleLanguage.ifBlank { "en" }),
                    hasApiKeyConfigured = hasKey,
                    proxyUrl = s.openSubtitlesProxyUrl
                )
            }
        }
    }

    fun initializeForVideo(title: String, uriString: String) {
        if (_online.value.query.isBlank() && title.isNotBlank()) {
            _online.update { it.copy(query = title) }
        }
        if (uriString.isNotBlank() && (uriString.startsWith("content://") || uriString.startsWith("file://"))) {
            viewModelScope.launch {
                val hash = withContext(ioDispatcher) {
                    OpenSubtitlesHashCalculator.computeHash(context, Uri.parse(uriString))
                }
                if (hash != null) {
                    _online.update { it.copy(computedHash = hash) }
                }
            }
        }
    }

    fun updateQuery(value: String) = _online.update { it.copy(query = value, errorMessage = null) }
    fun updateImdbId(value: String) = _online.update { it.copy(imdbId = value, errorMessage = null) }

    fun toggleLanguage(code: String) {
        _online.update { state ->
            val next = if (code in state.selectedLanguages && state.selectedLanguages.size > 1) {
                state.selectedLanguages - code
            } else {
                state.selectedLanguages + code
            }
            state.copy(selectedLanguages = next)
        }
    }

    fun search() {
        viewModelScope.launch {
            _online.update { it.copy(isSearching = true, errorMessage = null, successMessage = null) }
            val currentSettings = settingsRepository.settings.first()
            val apiKey = settingsRepository.getOpenSubtitlesApiKey()
            val state = _online.value
            val result = subtitleRepository.searchOnline(
                query = OnlineSubtitleSearchQuery(
                    query = state.query,
                    movieHash = state.computedHash,
                    imdbId = state.imdbId,
                    languages = state.selectedLanguages.toList()
                ),
                apiKey = apiKey,
                proxyUrl = currentSettings.openSubtitlesProxyUrl
            )
            result.onSuccess { list ->
                _online.update {
                    it.copy(
                        isSearching = false,
                        results = list,
                        errorMessage = if (list.isEmpty()) "No subtitles found matching your query." else null
                    )
                }
            }.onFailure { err ->
                _online.update {
                    it.copy(
                        isSearching = false,
                        errorMessage = err.localizedMessage ?: "Subtitle search failed."
                    )
                }
            }
        }
    }

    fun downloadAndLoad(item: OnlineSubtitleResult, videoId: Long) {
        viewModelScope.launch {
            _online.update { it.copy(isDownloadingId = item.fileId, errorMessage = null, successMessage = null) }
            val currentSettings = settingsRepository.settings.first()
            val apiKey = settingsRepository.getOpenSubtitlesApiKey()
            val result = subtitleRepository.downloadOnlineSubtitle(
                fileId = item.fileId,
                language = item.language,
                apiKey = apiKey,
                proxyUrl = currentSettings.openSubtitlesProxyUrl
            )
            result.onSuccess { downloaded ->
                if (videoId > 0L) {
                    subtitleRepository.saveSubtitle(
                        SubtitleItem(
                            id = 0L,
                            videoId = videoId,
                            language = downloaded.language,
                            label = downloaded.fileName,
                            fileUri = downloaded.localUri,
                            format = downloaded.format,
                            source = SubtitleSource.OPENSUBTITLES
                        )
                    )
                }
                if (engineManager.playbackState.value.currentUri != null) {
                    engineManager.addExternalSubtitle(
                        ExternalSubtitleRequest(
                            uri = downloaded.localUri,
                            label = downloaded.fileName,
                            language = downloaded.language,
                            mimeType = UriHelpers.subtitleMimeType(downloaded.fileName)
                        )
                    )
                }
                _online.update {
                    it.copy(
                        isDownloadingId = null,
                        successMessage = "Downloaded & validated ${downloaded.fileName} (${downloaded.format.name})."
                    )
                }
            }.onFailure { err ->
                _online.update {
                    it.copy(
                        isDownloadingId = null,
                        errorMessage = err.localizedMessage ?: "Subtitle download failed."
                    )
                }
            }
        }
    }

    fun saveProxyAndKey(proxyUrl: String, newApiKey: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(openSubtitlesProxyUrl = proxyUrl.trim()) }
            if (newApiKey.isNotBlank()) {
                settingsRepository.saveOpenSubtitlesApiKey(newApiKey.trim())
            }
            val hasKey = !settingsRepository.getOpenSubtitlesApiKey().isNullOrBlank()
            _online.update {
                it.copy(
                    proxyUrl = proxyUrl.trim(),
                    hasApiKeyConfigured = hasKey,
                    successMessage = "Subtitle API configuration saved securely."
                )
            }
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            settingsRepository.clearOpenSubtitlesApiKey()
            _online.update { it.copy(hasApiKeyConfigured = false, successMessage = "Stored API key removed.") }
        }
    }

    fun updateSubtitleStyle(transform: (SubtitleStyle) -> SubtitleStyle) {
        viewModelScope.launch {
            settingsRepository.updateSubtitles(transform)
            val updated = settingsRepository.settings.first().subtitleStyle
            engineManager.setSubtitleStyle(updated)
            engineManager.setSubtitleDelay(updated.delayMs)
        }
    }

    fun setPreferredLanguage(lang: String) {
        viewModelScope.launch {
            settingsRepository.update { it.copy(preferredSubtitleLanguage = lang) }
        }
    }

    fun saveLocalSubtitleRecord(videoId: Long, uri: Uri, label: String, format: SubtitleFormat) {
        if (videoId <= 0L) return
        viewModelScope.launch {
            subtitleRepository.saveSubtitle(
                SubtitleItem(
                    id = 0L,
                    videoId = videoId,
                    language = settings.value.preferredSubtitleLanguage,
                    label = label,
                    fileUri = uri.toString(),
                    format = format,
                    source = SubtitleSource.LOCAL_FILE
                )
            )
        }
    }
}
