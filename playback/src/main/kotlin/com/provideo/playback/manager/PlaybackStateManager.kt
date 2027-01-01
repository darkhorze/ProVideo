package com.provideo.playback.manager

import com.provideo.domain.model.PlaybackSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackStateManager @Inject constructor() {
    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    fun publish(newSnapshot: PlaybackSnapshot) {
        _snapshot.value = newSnapshot
    }

    fun update(transform: (PlaybackSnapshot) -> PlaybackSnapshot) {
        _snapshot.update(transform)
    }

    fun reset() {
        _snapshot.value = PlaybackSnapshot()
    }
}
