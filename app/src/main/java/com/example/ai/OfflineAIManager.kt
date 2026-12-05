package com.example.ai

import com.example.core.YasminLanguage
import com.example.core.YasminSettings
import com.example.data.MemoryManager

/**
 * Honest on-device local brain fallback used when offline mode is selected or
 * cloud providers are unreachable. Retrieves local Room memories and explains
 * local model status transparently without faking cloud intelligence.
 */
class OfflineAIManager(
    private val memoryManager: MemoryManager
) {
    suspend fun generateLocalReply(
        prompt: String,
        settings: YasminSettings
    ): Pair<String, String> {
        val relevant = memoryManager.retrieveRelevantMemories(prompt, limit = 4)
        val reply = buildString {
            when (settings.language) {
                YasminLanguage.HINDI -> {
                    appendLine("मैं अभी **Offline Local Brain** मोड में हूँ (${settings.assistantName})।")
                    if (relevant.isNotEmpty()) {
                        appendLine("\nआपकी सेव की गई मेमोरी से जुड़ी जानकारी:")
                        relevant.forEach { appendLine("• **${it.title}**: ${it.content}") }
                    } else {
                        appendLine("\nपूरी AI चैट के लिए इंटरनेट चालू करें या Settings में Gemini / Groq चुनें। लोकल ऐप्स खोलना और मेमोरी सर्च अभी भी काम कर रहा है।")
                    }
                }
                YasminLanguage.HINGLISH, YasminLanguage.AUTO -> {
                    appendLine("Main abhi **Offline Local Brain** mode mein hoon (${settings.assistantName}).")
                    if (relevant.isNotEmpty()) {
                        appendLine("\nAapki saved Room memory se matching notes:")
                        relevant.forEach { appendLine("• **${it.title}**: ${it.content}") }
                    } else {
                        appendLine("\nFull AI replies ke liye internet connect karein ya Settings mein Gemini / Groq select karein. Local app launch commands aur Room memory search offline bhi ready hain.")
                    }
                }
                YasminLanguage.ENGLISH -> {
                    appendLine("I am currently running in **Offline Local Brain** mode (${settings.assistantName}).")
                    if (relevant.isNotEmpty()) {
                        appendLine("\nRelevant facts recalled from your local Room memory:")
                        relevant.forEach { appendLine("• **${it.title}**: ${it.content}") }
                    } else {
                        appendLine("\nReconnect to the internet or switch to Gemini / Groq in Settings for full generative responses. Local memory recall and Android app automation remain available offline.")
                    }
                }
            }
        }
        return reply.trim() to "Offline Local Brain"
    }
}
