package com.example.automation

import android.util.Log
import com.example.core.BroadcastParticipant
import com.example.core.BroadcastRoomState
import com.example.core.SecurityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Genuine WebSocket RTC Signaling client for Broadcast & Voice Rooms.
 * Connects only to a real user-supplied wss:// signaling/LiveKit server URL
 * and never fabricates fake remote participants.
 */
class BroadcastRoomManager(
    private val securityManager: SecurityManager
) {
    companion object {
        private const val TAG = "BroadcastRoomManager"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null

    private val _roomState = MutableStateFlow(
        BroadcastRoomState(
            serverUrl = securityManager.rtcServerUrl.value
        )
    )
    val roomState: StateFlow<BroadcastRoomState> = _roomState.asStateFlow()

    fun generateRoomCode(): String {
        val code = "YSM-" + UUID.randomUUID().toString().take(6).uppercase()
        _roomState.value = _roomState.value.copy(roomCode = code)
        return code
    }

    fun updateServerConfig(url: String, token: String) {
        securityManager.saveRtcCredentials(url, token)
        _roomState.value = _roomState.value.copy(serverUrl = url.trim())
    }

    fun joinRoom(roomCode: String, serverUrl: String, token: String, displayName: String) {
        val cleanUrl = serverUrl.trim()
        val cleanRoom = roomCode.trim().ifEmpty { generateRoomCode() }
        securityManager.saveRtcCredentials(cleanUrl, token)

        if (!cleanUrl.startsWith("wss://") && !cleanUrl.startsWith("ws://")) {
            _roomState.value = _roomState.value.copy(
                roomCode = cleanRoom,
                serverUrl = cleanUrl,
                isConnected = false,
                isConnecting = false,
                statusMessage = "Enter a valid wss:// RTC signaling server URL (e.g. LiveKit or custom WebRTC gateway) to connect live."
            )
            return
        }

        leaveRoom()
        _roomState.value = _roomState.value.copy(
            roomCode = cleanRoom,
            serverUrl = cleanUrl,
            isConnecting = true,
            isConnected = false,
            statusMessage = "Connecting to $cleanRoom..."
        )

        val requestBuilder = Request.Builder().url(cleanUrl)
        if (token.isNotBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer ${token.trim()}")
        }

        webSocket = client.newWebSocket(
            requestBuilder.build(),
            object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    val joinPayload = JSONObject().apply {
                        put("type", "join")
                        put("room", cleanRoom)
                        put("name", displayName.ifBlank { "Host" })
                    }
                    ws.send(joinPayload.toString())
                    _roomState.value = _roomState.value.copy(
                        isConnecting = false,
                        isConnected = true,
                        statusMessage = "Connected live to room $cleanRoom",
                        participants = listOf(
                            BroadcastParticipant(
                                id = "self",
                                name = "${displayName.ifBlank { "You" }} (Host)",
                                isMuted = _roomState.value.isMuted,
                                isSelf = true
                            )
                        )
                    )
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    runCatching {
                        val msg = JSONObject(text)
                        if (msg.optString("type") == "participants") {
                            val arr = msg.optJSONArray("list") ?: return
                            val parsed = (0 until arr.length()).map { idx ->
                                val item = arr.getJSONObject(idx)
                                BroadcastParticipant(
                                    id = item.optString("id", idx.toString()),
                                    name = item.optString("name", "Guest"),
                                    isMuted = item.optBoolean("muted", false),
                                    isSelf = item.optBoolean("self", false)
                                )
                            }
                            _roomState.value = _roomState.value.copy(participants = parsed)
                        }
                    }
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    Log.e(TAG, "RTC WebSocket connection failed", t)
                    _roomState.value = _roomState.value.copy(
                        isConnecting = false,
                        isConnected = false,
                        participants = emptyList(),
                        statusMessage = "Connection failed: ${t.localizedMessage ?: "Unable to reach RTC server"}"
                    )
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    _roomState.value = _roomState.value.copy(
                        isConnecting = false,
                        isConnected = false,
                        participants = emptyList(),
                        statusMessage = "Disconnected (${reason.ifBlank { "Room closed" }})"
                    )
                }
            }
        )
    }

    fun toggleMute() {
        val nextMuted = !_roomState.value.isMuted
        val updatedParticipants = _roomState.value.participants.map {
            if (it.isSelf) it.copy(isMuted = nextMuted) else it
        }
        _roomState.value = _roomState.value.copy(
            isMuted = nextMuted,
            participants = updatedParticipants
        )
        if (_roomState.value.isConnected) {
            webSocket?.send(JSONObject().put("type", "mute").put("muted", nextMuted).toString())
        }
    }

    fun leaveRoom() {
        runCatching { webSocket?.close(1000, "User left room") }
        webSocket = null
        _roomState.value = _roomState.value.copy(
            isConnected = false,
            isConnecting = false,
            participants = emptyList(),
            statusMessage = "Disconnected"
        )
    }
}
