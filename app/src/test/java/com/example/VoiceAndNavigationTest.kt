package com.example

import com.example.ai.GeminiLiveWebSocketClient
import com.example.core.HomeCharacterStyle
import com.example.core.VoiceGender
import com.example.core.VoicePreset
import com.example.core.YasminSettings
import com.example.ui.screens.SettingsNavigationState
import com.example.ui.screens.SettingsRoute
import com.example.voice.LiveAudioRecorder
import com.example.voice.VoiceLatencyTracker
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VoiceAndNavigationTest {

    @Before
    fun setUp() {
        VoiceLatencyTracker.reset()
    }

    @Test
    fun voiceLatencyTracker_measuresWebSocketTurnAndBargeInMetrics() {
        VoiceLatencyTracker.markWsConnectStart()
        VoiceLatencyTracker.markWsConnected("models/gemini-3.8-live")

        val connectedSnap = VoiceLatencyTracker.snapshot.value
        assertTrue(connectedSnap.wsConnected)
        assertTrue(connectedSnap.wsConnectMs >= 1L)
        assertEquals("Gemini Live WebSocket", connectedSnap.transportMode)

        VoiceLatencyTracker.markTurnStarted("Gemini Live WebSocket", micToSendMs = 40L)
        VoiceLatencyTracker.markFirstAiByte()
        VoiceLatencyTracker.markFirstAudioPlayed()
        VoiceLatencyTracker.markTurnCompleted()

        val afterTurn1 = VoiceLatencyTracker.snapshot.value
        assertEquals(40L, afterTurn1.lastMicToAiMs)
        assertTrue(afterTurn1.lastFirstByteMs >= 1L)
        assertTrue(afterTurn1.lastFirstAudioMs >= 1L)
        assertTrue(afterTurn1.lastTotalTurnMs >= 1L)
        assertEquals(1, afterTurn1.completedTurns)
        assertEquals(afterTurn1.lastFirstAudioMs, afterTurn1.averageFirstAudioMs)

        VoiceLatencyTracker.markBargeInStopped(8L)
        assertEquals(8L, VoiceLatencyTracker.snapshot.value.lastBargeInStopMs)

        VoiceLatencyTracker.markWsDisconnected("done")
        assertFalse(VoiceLatencyTracker.snapshot.value.wsConnected)
    }

    @Test
    fun geminiLiveWebSocketClient_resolvesSupportedVoicesForAllPresets() {
        val client = GeminiLiveWebSocketClient()
        val allowed = setOf("Aoede", "Kore", "Leda", "Zephyr", "Puck", "Charon", "Fenrir", "Orus")
        VoicePreset.entries.forEach { preset ->
            val resolved = client.resolveLiveVoiceName(preset)
            assertTrue("Resolved voice '$resolved' for $preset should be supported", resolved in allowed)
            if (preset.gender == VoiceGender.MALE && preset.displayName !in allowed) {
                assertEquals("Puck", resolved)
            }
        }
    }

    @Test
    fun gemini38LiveProtocol_usesOfficialVadConfigAndModernRealtimeInput() {
        assertEquals("models/gemini-3.8-live", GeminiLiveWebSocketClient.LIVE_AUDIO_MODELS.first())

        val setup38 = JSONObject(
            GeminiLiveWebSocketClient.buildSetupMessage(
                modelId = "models/gemini-3.8-live",
                systemInstruction = "You are YASMIN.",
                voiceName = "Aoede"
            )
        ).getJSONObject("setup")

        assertEquals("models/gemini-3.8-live", setup38.getString("model"))
        val rtConfig = setup38.getJSONObject("realtimeInputConfig")
        assertEquals("START_OF_ACTIVITY_INTERRUPTS", rtConfig.getString("activityHandling"))
        val vad = rtConfig.getJSONObject("automaticActivityDetection")
        assertFalse(vad.getBoolean("disabled"))
        assertEquals("START_SENSITIVITY_LOW", vad.getString("startOfSpeechSensitivity"))
        assertEquals("END_SENSITIVITY_LOW", vad.getString("endOfSpeechSensitivity"))
        assertEquals(240, vad.getInt("prefixPaddingMs"))
        assertEquals(1100, vad.getInt("silenceDurationMs"))

        // Legacy 2.0 fallback omits realtimeInputConfig for compatibility
        val setup20 = JSONObject(
            GeminiLiveWebSocketClient.buildSetupMessage(
                modelId = "models/gemini-2.0-flash-live-001",
                systemInstruction = "You are YASMIN.",
                voiceName = "Aoede"
            )
        ).getJSONObject("setup")
        assertFalse(setup20.has("realtimeInputConfig"))

        // Official realtimeInput.audio + audioStreamEnd (not deprecated mediaChunks)
        val audioPayload = JSONObject(GeminiLiveWebSocketClient.buildRealtimeAudioPayload("AAAA"))
        val rtAudio = audioPayload.getJSONObject("realtimeInput")
        assertFalse(rtAudio.has("mediaChunks"))
        assertEquals("audio/pcm;rate=16000", rtAudio.getJSONObject("audio").getString("mimeType"))
        assertEquals("AAAA", rtAudio.getJSONObject("audio").getString("data"))

        val endPayload = JSONObject(GeminiLiveWebSocketClient.buildAudioStreamEndPayload())
        assertTrue(endPayload.getJSONObject("realtimeInput").getBoolean("audioStreamEnd"))
    }

    @Test
    fun liveAudioRecorder_zcrFilterAcceptsSpeechAndRejectsRumbleOrFanHiss() {
        // 640 samples (40ms @ 16kHz): ~52 zero crossings = 0.081 ZCR (natural vocal band)
        assertTrue(LiveAudioRecorder.isHumanSpeechZcr(zeroCrossings = 52, sampleCount = 640))
        // Low-frequency rumble/thump: 3 crossings = 0.0047 ZCR -> rejected
        assertFalse(LiveAudioRecorder.isHumanSpeechZcr(zeroCrossings = 3, sampleCount = 640))
        // High-frequency fan/static hiss: 288 crossings = 0.45 ZCR -> rejected
        assertFalse(LiveAudioRecorder.isHumanSpeechZcr(zeroCrossings = 288, sampleCount = 640))
    }

    @Test
    fun settingsNavigationState_preservesBackstackAndExactScrollOffsets() {
        val nav = SettingsNavigationState()
        assertEquals(SettingsRoute.HUB, nav.currentRoute)
        assertFalse(nav.canGoBack)

        // User scrolls deep down the Settings Hub to 840px and opens Connectors
        nav.push(SettingsRoute.CONNECTORS, currentScrollOffset = 840)
        assertEquals(SettingsRoute.CONNECTORS, nav.currentRoute)
        assertEquals(0, nav.savedScrollFor(SettingsRoute.CONNECTORS))
        assertEquals(840, nav.savedScrollFor(SettingsRoute.HUB))

        // Inside Connectors, user scrolls to 260px and opens Connected Apps
        nav.push(SettingsRoute.CONNECTED_APPS, currentScrollOffset = 260)
        assertEquals(SettingsRoute.CONNECTED_APPS, nav.currentRoute)
        assertEquals(
            listOf(SettingsRoute.HUB, SettingsRoute.CONNECTORS, SettingsRoute.CONNECTED_APPS),
            nav.stackSnapshot
        )

        // Popping returns directly to Connectors at its exact 260px offset
        assertTrue(nav.pop())
        assertEquals(SettingsRoute.CONNECTORS, nav.currentRoute)
        assertEquals(260, nav.savedScrollFor(SettingsRoute.CONNECTORS))

        // Popping again returns to Hub at its exact 840px offset (no jump to top!)
        assertTrue(nav.pop())
        assertEquals(SettingsRoute.HUB, nav.currentRoute)
        assertEquals(840, nav.savedScrollFor(SettingsRoute.HUB))
        assertFalse(nav.canGoBack)
    }

    @Test
    fun homeCharacterStyles_includeNewStudioPortraitAndPreserveAllSixOriginals() {
        assertEquals(HomeCharacterStyle.STUDIO_SAREE_GIRL, YasminSettings().homeCharacter)
        assertEquals(7, HomeCharacterStyle.entries.size)
        assertTrue(HomeCharacterStyle.CASUAL_GIRL in HomeCharacterStyle.entries)
        assertTrue(HomeCharacterStyle.TRADITIONAL_GIRL in HomeCharacterStyle.entries)
        assertTrue(HomeCharacterStyle.BRIDAL_GIRL in HomeCharacterStyle.entries)
        assertTrue(HomeCharacterStyle.DANCE_GIRL in HomeCharacterStyle.entries)
        assertTrue(HomeCharacterStyle.HEADPHONES_GIRL in HomeCharacterStyle.entries)
        assertTrue(HomeCharacterStyle.ELEGANT_GIRL in HomeCharacterStyle.entries)
    }
}
