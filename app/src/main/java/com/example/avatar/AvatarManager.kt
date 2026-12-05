package com.example.avatar

import com.example.core.AvatarState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AvatarSnapshot(
    val state: AvatarState = AvatarState.IDLE,
    val lipSyncLevel: Float = 0f,
    val statusCaption: String = "Standing by",
    val isWebGlReady: Boolean = false
)

class AvatarManager {
    private val _snapshot = MutableStateFlow(AvatarSnapshot())
    val snapshot: StateFlow<AvatarSnapshot> = _snapshot.asStateFlow()

    fun setState(state: AvatarState, caption: String = state.displayLabel) {
        _snapshot.value = _snapshot.value.copy(
            state = state,
            statusCaption = caption,
            lipSyncLevel = if (state == AvatarState.SPEAKING) _snapshot.value.lipSyncLevel else 0f
        )
    }

    fun updateLipSync(level: Float) {
        _snapshot.value = _snapshot.value.copy(
            lipSyncLevel = level.coerceIn(0f, 1f)
        )
    }

    fun markWebGlReady(ready: Boolean) {
        _snapshot.value = _snapshot.value.copy(isWebGlReady = ready)
    }
}
