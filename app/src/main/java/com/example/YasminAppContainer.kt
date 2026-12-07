package com.example

import android.content.Context
import com.example.ai.AIBrainManager
import com.example.ai.GeminiManager
import com.example.ai.GroqManager
import com.example.ai.OfflineAIManager
import com.example.automation.AutomationManager
import com.example.automation.BroadcastRoomManager
import com.example.automation.ConnectorsManager
import com.example.avatar.AvatarManager
import com.example.core.SecurityManager
import com.example.core.SettingsManager
import com.example.data.MemoryManager
import com.example.data.YasminDatabase
import com.example.voice.ElevenLabsManager
import com.example.voice.VoiceManager

class YasminAppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: YasminDatabase = YasminDatabase.getInstance(appContext)
    val securityManager: SecurityManager = SecurityManager(appContext)
    val settingsManager: SettingsManager = SettingsManager(appContext)
    val memoryManager: MemoryManager = MemoryManager(database.memoryDao(), database.chatDao())
    val avatarManager: AvatarManager = AvatarManager()
    val geminiManager: GeminiManager = GeminiManager(appContext, securityManager)
    val groqManager: GroqManager = GroqManager(securityManager)
    val offlineAIManager: OfflineAIManager = OfflineAIManager(memoryManager)
    val aiBrainManager: AIBrainManager = AIBrainManager(
        geminiManager = geminiManager,
        groqManager = groqManager,
        offlineAIManager = offlineAIManager,
        memoryManager = memoryManager,
        avatarManager = avatarManager
    )
    val elevenLabsManager: ElevenLabsManager = ElevenLabsManager(appContext, securityManager)
    val voiceManager: VoiceManager = VoiceManager(appContext, elevenLabsManager, avatarManager, securityManager)
    val automationManager: AutomationManager = AutomationManager(appContext)
    val broadcastRoomManager: BroadcastRoomManager = BroadcastRoomManager(securityManager)
    val connectorsManager: ConnectorsManager = ConnectorsManager()
}
