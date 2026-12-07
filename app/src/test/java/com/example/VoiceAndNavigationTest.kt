package com.example

import com.example.ai.GeminiLiveWebSocketClient
import com.example.core.HomeCharacterStyle
import com.example.core.VoiceGender
import com.example.core.VoicePreset
import com.example.core.YasminSettings
import com.example.ui.screens.SettingsNavigationState
import com.example.ui.screens.SettingsRoute
import com.example.voice.VoiceLatencyTracker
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
        VoiceLatencyTracker.markWsConnected("models/gemini-2.5-flash-native-audio-preview-12-2025")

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
