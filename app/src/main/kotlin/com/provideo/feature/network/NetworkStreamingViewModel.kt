package com.provideo.feature.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.provideo.domain.model.NetworkStreamItem
import com.provideo.domain.model.PlaybackEngineType
import com.provideo.domain.model.StreamProtocol
import com.provideo.domain.repository.SettingsRepository
import com.provideo.domain.repository.StreamRepository
import com.provideo.domain.usecase.ResolveStreamProtocolUseCase
import com.provideo.playback.manager.PlaybackEngineManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NetworkStreamingUiState(
    val urlInput: String = "",
    val titleInput: String = "",
    val usernameInput: String = "",
    val passwordInput: String = "",
    val saveAsFavorite: Boolean = false,
    val detectedProtocol: StreamProtocol? = null,
    val recommendedEngine: PlaybackEngineType = PlaybackEngineType.MEDIA3,
    val validationError: String? = null,
    val streams: List<NetworkStreamItem> = emptyList(),
    val isLibVlcAvailable: Boolean = true
)

@HiltViewModel
class NetworkStreamingViewModel @Inject constructor(
    private val streamRepository: StreamRepository,
    private val settingsRepository: SettingsRepository,
    private val resolveStreamProtocol: ResolveStreamProtocolUseCase,
    private val engineManager: PlaybackEngineManager
) : ViewModel() {

    private data class Draft(
        val url: String = "",
        val title: String = "",
        val username: String = "",
        val password: String = "",
        val favorite: Boolean = false,
        val error: String? = null
    )

    private val draft = MutableStateFlow(Draft())

    val uiState: StateFlow<NetworkStreamingUiState> = combine(
        draft,
        streamRepository.observeStreams()
    ) { d, streams ->
        val proto = resolveStreamProtocol(d.url)
        val recommended = resolveStreamProtocol.recommendEngineForProtocol(
            protocol = proto,
            userDefault = PlaybackEngineType.AUTO,
            perVideoPreference = null,
            libVlcAvailable = engineManager.isLibVlcAvailable()
        )
        NetworkStreamingUiState(
            urlInput = d.url,
            titleInput = d.title,
            usernameInput = d.username,
            passwordInput = d.password,
            saveAsFavorite = d.favorite,
            detectedProtocol = proto,
            recommendedEngine = recommended,
            validationError = d.error,
            streams = streams,
            isLibVlcAvailable = engineManager.isLibVlcAvailable()
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = NetworkStreamingUiState(isLibVlcAvailable = engineManager.isLibVlcAvailable())
    )

    fun updateUrl(value: String) = draft.update { it.copy(url = value, error = null) }
    fun updateTitle(value: String) = draft.update { it.copy(title = value) }
    fun updateUsername(value: String) = draft.update { it.copy(username = value) }
    fun updatePassword(value: String) = draft.update { it.copy(password = value) }
    fun setSaveFavorite(fav: Boolean) = draft.update { it.copy(favorite = fav) }

    fun submitAndPlay(onPlay: (url: String, title: String, engine: PlaybackEngineType, streamId: Long) -> Unit) {
        val d = draft.value
        val trimmedUrl = d.url.trim()
        if (!resolveStreamProtocol.isValidStreamUrl(trimmedUrl)) {
            draft.update {
                it.copy(error = "Enter a valid stream URL (http, https, rtsp, smb, ftp, or sftp with a hostname).")
            }
            return
        }
        val protocol = resolveStreamProtocol(trimmedUrl) ?: StreamProtocol.HTTP
        val title = d.title.trim().ifBlank {
            trimmedUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Network Stream" }
        }
        viewModelScope.launch {
            val defaultEngine = settingsRepository.settings.first().defaultEngine
            val engine = resolveStreamProtocol.recommendEngineForProtocol(
                protocol = protocol,
                userDefault = defaultEngine,
                perVideoPreference = null,
                libVlcAvailable = engineManager.isLibVlcAvailable()
            )
            val savedId = streamRepository.saveStream(
                NetworkStreamItem(
                    title = title,
                    url = trimmedUrl,
                    protocol = protocol,
                    username = d.username.trim().ifBlank { null },
                    hasStoredPassword = d.password.isNotEmpty(),
                    isFavorite = d.favorite,
                    lastPlayedAtMs = System.currentTimeMillis()
                ),
                password = d.password.ifEmpty { null }
            )
            // Clear password field from in-memory UI state immediately after persisting encrypted copy.
            draft.update { it.copy(password = "", error = null) }
            onPlay(trimmedUrl, title, engine, savedId)
        }
    }

    fun toggleFavorite(id: Long) {
        viewModelScope.launch { streamRepository.toggleFavorite(id) }
    }

    fun deleteStream(id: Long) {
        viewModelScope.launch { streamRepository.deleteStream(id) }
    }

    fun recommendEngineFor(stream: NetworkStreamItem): PlaybackEngineType =
        resolveStreamProtocol.recommendEngineForProtocol(
            protocol = stream.protocol,
            userDefault = PlaybackEngineType.AUTO,
            perVideoPreference = null,
            libVlcAvailable = engineManager.isLibVlcAvailable()
        )
}
