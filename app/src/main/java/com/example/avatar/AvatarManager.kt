package com.example.avatar

import com.example.core.AvatarState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AvatarSnapshot(
    val state: AvatarState = AvatarState.IDLE,
    val lipSyncLevel: Float = 0f,
    val visemeFrame: VisemeFrame = VisemeFrame.NEUTRAL,
    val currentWord: String = "",
    val greetingPulseId: Int = 0,
    val statusCaption: String = "Standing by",
    val isWebGlReady: Boolean = true
)

class AvatarManager {
    private val _snapshot = MutableStateFlow(AvatarSnapshot())
    val snapshot: StateFlow<AvatarSnapshot> = _snapshot.asStateFlow()

    fun setState(state: AvatarState, caption: String = state.displayLabel) {
        val keepMouth = state == AvatarState.SPEAKING
        _snapshot.value = _snapshot.value.copy(
            state = state,
            statusCaption = caption,
            lipSyncLevel = if (keepMouth) _snapshot.value.lipSyncLevel else 0f,
            visemeFrame = if (keepMouth) _snapshot.value.visemeFrame else VisemeFrame.NEUTRAL,
            currentWord = if (keepMouth) _snapshot.value.currentWord else ""
        )
    }

    fun triggerGreeting(caption: String = "Hello! Ready to help") {
        _snapshot.value = _snapshot.value.copy(
            state = AvatarState.GREETING,
            statusCaption = caption,
            greetingPulseId = _snapshot.value.greetingPulseId + 1,
            lipSyncLevel = 0f,
            visemeFrame = VisemeFrame.NEUTRAL
        )
    }

    fun onSpeechInterrupted() {
        _snapshot.value = _snapshot.value.copy(
            state = AvatarState.INTERRUPTED,
            statusCaption = "Listening to you...",
            lipSyncLevel = 0f,
            visemeFrame = VisemeFrame.NEUTRAL,
            currentWord = ""
        )
    }

    fun updateViseme(frame: VisemeFrame, activeWord: String = "") {
        _snapshot.value = _snapshot.value.copy(
            visemeFrame = frame,
            lipSyncLevel = frame.jawOpen.coerceIn(0f, 1f),
            currentWord = activeWord.ifBlank { _snapshot.value.currentWord }
        )
    }

    fun updateLipSync(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        _snapshot.value = _snapshot.value.copy(
            lipSyncLevel = clamped,
            visemeFrame = if (clamped < 0.04f) VisemeFrame.NEUTRAL else _snapshot.value.visemeFrame.copy(
                jawOpen = clamped.coerceAtLeast(_snapshot.value.visemeFrame.jawOpen * 0.6f),
                energy = clamped
            )
        )
    }

    fun resetMouthToNeutral() {
        _snapshot.value = _snapshot.value.copy(
            lipSyncLevel = 0f,
            visemeFrame = VisemeFrame.NEUTRAL,
            currentWord = ""
        )
    }

    fun markWebGlReady(ready: Boolean) {
        _snapshot.value = _snapshot.value.copy(isWebGlReady = ready)
    }
}
