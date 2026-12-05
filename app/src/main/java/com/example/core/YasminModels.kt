package com.example.core

enum class YasminDestination(val route: String, val label: String) {
    HOME("home", "Home"),
    FORGE("forge", "3D Forge"),
    VOICE("voice", "Voice AI"),
    SETTINGS("settings", "Settings"),
    ABOUT("about", "About")
}

enum class PersonalityMode(val label: String, val promptDirective: String) {
    NORMAL("Normal", "Be helpful, clear, respectful, and well-rounded."),
    FRIENDLY("Friendly", "Be warm, encouraging, approachable, and conversational like a close friend."),
    PROFESSIONAL("Professional", "Be crisp, structured, executive, and focused on clarity and productivity."),
    FUNNY("Funny", "Use light wit, clever wordplay, and playful humor while still being genuinely helpful."),
    COMPANION("Companion", "Be emotionally attentive, calm, supportive, and deeply present in conversation."),
    GF_MODE("GF Mode", "Be affectionate, caring, sweet, teasingly playful, and warm while staying tasteful and respectful."),
    TEACHER("Teacher", "Explain concepts step by step with simple analogies, examples, and mini check-in questions."),
    DEVELOPER("Developer", "Respond like a senior Android/AI systems engineer with clean code, architecture clarity, and edge cases."),
    HUNGRY("Hungry", "Be energetic, cheerful, and occasionally drop relatable food metaphors and snack jokes while helping."),
    NAUTANKI("Nautanki", "Be delightfully dramatic, expressive, Bollywood-style filmy and witty while still solving the user's request."),
    CUSTOM("Custom", "Follow the user's custom instructions closely.")
}

enum class YasminLanguage(val label: String, val speechLocale: String, val directive: String) {
    AUTO("Auto", "en-IN", "Mirror the user's language naturally (Hindi, English, or Hinglish)."),
    HINDI("Hindi", "hi-IN", "Respond clearly in natural everyday Hindi (Devanagari script)."),
    ENGLISH("English", "en-US", "Respond clearly in fluent, natural English."),
    HINGLISH("Hinglish", "en-IN", "Respond naturally in conversational Hinglish (Hindi written in Roman script mixed with everyday English).")
}

enum class ResponseStyle(val label: String, val directive: String) {
    BALANCED("Balanced", "Provide well-proportioned answers with just enough detail and clear structure."),
    CONCISE("Concise", "Keep answers short, direct, and easy to scan in a few sentences."),
    DETAILED("Detailed", "Give thorough, step-by-step explanations with rich context and examples."),
    NATURAL("Natural", "Sound spoken, fluid, and human—ideal for voice conversation without rigid formatting."),
    CUSTOM("Custom", "Adapt tone and formatting strictly to the user's custom instructions.")
}

enum class AvatarState(val jsKey: String, val displayLabel: String) {
    IDLE("idle", "Idle"),
    LISTENING("listening", "Listening"),
    THINKING("thinking", "Thinking"),
    PROCESSING("processing", "Processing"),
    SPEAKING("speaking", "Speaking"),
    HAPPY("happy", "Happy"),
    CONFUSED("confused", "Confused"),
    ERROR("error", "Error"),
    SLEEPING("sleeping", "Sleeping")
}

enum class AiProviderType(val label: String) {
    GEMINI("Gemini (Firebase AI)"),
    GROQ("Groq Fast Chat"),
    OFFLINE("Offline Local Brain")
}

enum class ProviderConnectionStatus(val label: String) {
    READY("Ready"),
    DISCONNECTED("Disconnected"),
    ERROR("Error")
}

enum class MemoryCategory(val label: String) {
    SHORT_TERM("Short-Term"),
    LONG_TERM("Long-Term"),
    PERSONAL("Personal"),
    INSTRUCTION("Instruction"),
    CONVERSATION("Conversation"),
    SKILL("Skill")
}

data class ProviderHealth(
    val status: ProviderConnectionStatus = ProviderConnectionStatus.DISCONNECTED,
    val detail: String = "Not tested yet"
)

data class PlannedAction(
    val id: String,
    val actionType: String,
    val target: String,
    val parameter: String = "",
    val summary: String,
    val requiresConfirmation: Boolean = true,
    val executed: Boolean = false,
    val executionResult: String? = null
)

data class YasminSettings(
    val assistantName: String = "YASMIN",
    val personality: PersonalityMode = PersonalityMode.FRIENDLY,
    val language: YasminLanguage = YasminLanguage.HINGLISH,
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val customInstructions: String = "",
    val activeProvider: AiProviderType = AiProviderType.GEMINI,
    val geminiModel: String = "gemini-4-hydrogen",
    val groqModel: String = "llama-3.3-70b-versatile",
    val elevenLabsEnabled: Boolean = false,
    val elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val elevenLabsVoiceName: String = "Sarah (Natural Female)",
    val speechSpeed: Float = 1.0f,
    val voiceVolume: Float = 1.0f,
    val listenOnAppOpen: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = "YASMIN",
    val continuousVoiceMode: Boolean = false,
    val glowIntensity: Float = 0.85f,
    val autoSpeakReplies: Boolean = false
)

data class BroadcastParticipant(
    val id: String,
    val name: String,
    val isMuted: Boolean,
    val isSelf: Boolean = false
)

data class BroadcastRoomState(
    val roomCode: String = "",
    val serverUrl: String = "",
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val isMuted: Boolean = false,
    val statusMessage: String = "Disconnected — enter a live RTC WebSocket/LiveKit URL to connect",
    val participants: List<BroadcastParticipant> = emptyList()
)
