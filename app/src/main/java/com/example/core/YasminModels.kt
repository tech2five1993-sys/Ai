package com.example.core

enum class YasminDestination(val route: String, val label: String) {
    HOME("home", "Home"),
    CHAT("chat", "Chat"),
    LIVE_ORB("live_orb", "Live"),
    HISTORY("history", "History"),
    SETTINGS("settings", "Settings"),
    FORGE("forge", "3D Forge")
}

enum class PersonalityMode(
    val label: String,
    val subtitle: String,
    val promptDirective: String
) {
    NORMAL(
        "Normal",
        "Helpful, clear, and well-rounded.",
        "Be helpful, clear, respectful, and well-rounded."
    ),
    FRIENDLY(
        "Friendly",
        "Warm, upbeat, and easy to talk to.",
        "Be warm, encouraging, approachable, and conversational like a close friend."
    ),
    PROFESSIONAL(
        "Professional",
        "Crisp, focused, and structured for productivity.",
        "Be crisp, structured, executive, and focused on clarity and productivity."
    ),
    FUNNY(
        "Funny",
        "Playful humor, light wit, and clever comebacks.",
        "Use light wit, clever wordplay, and playful humor while still being genuinely helpful."
    ),
    COMPANION(
        "Companion",
        "Calm, supportive, and deeply present with you.",
        "Be emotionally attentive, calm, supportive, and deeply present in conversation."
    ),
    GF_MODE(
        "GF Mode",
        "Extra romantic, emotional, and deeply caring.",
        "Be affectionate, caring, sweet, teasingly playful, and emotionally warm toward the user while staying tasteful and respectful."
    ),
    TEACHER(
        "Teacher",
        "Patient step-by-step explanations with examples.",
        "Explain concepts step by step with simple analogies, examples, and mini check-in questions."
    ),
    DEVELOPER(
        "Developer",
        "Senior Android & AI coding partner with clean code.",
        "Respond like a senior Android/AI systems engineer with clean code, architecture clarity, and edge cases."
    ),
    HUNGRY(
        "Hungry",
        "Cheerful energy with fun foodie metaphors.",
        "Be energetic, cheerful, and occasionally drop relatable food metaphors and snack jokes while helping."
    ),
    NAUTANKI(
        "Nautanki",
        "Dramatic, expressive, Bollywood-style fun & wit.",
        "Be delightfully dramatic, expressive, Bollywood-style filmy and witty while still solving the user's request."
    ),
    CUSTOM(
        "Custom",
        "Your own custom instructions & personality.",
        "Follow the user's custom instructions closely."
    )
}

enum class YasminLanguage(val label: String, val speechLocale: String, val directive: String) {
    AUTO("Auto", "en-IN", "Mirror the user's language naturally (Hindi, English, or Hinglish)."),
    HINDI("Hindi", "hi-IN", "Respond clearly in natural everyday Hindi (Devanagari script)."),
    ENGLISH("English", "en-US", "Respond clearly in fluent, natural English."),
    HINGLISH("Hinglish", "en-IN", "Respond naturally in conversational Hinglish (Hindi written in Roman script mixed with everyday English).")
}

enum class ResponseStyle(val label: String, val directive: String) {
    BALANCED("Balanced", "Provide well-proportioned answers with just enough detail and clear structure."),
    CONCISE("Concise", "Keep answers short, direct, and easy to scan in 1-3 crisp sentences."),
    DETAILED("Detailed", "Give thorough, step-by-step explanations with rich context and examples."),
    NATURAL("Natural", "Sound spoken, fluid, and human—ideal for live voice conversation without bullet lists."),
    CUSTOM("Custom", "Adapt tone and formatting strictly to the user's custom instructions.")
}

enum class VoicePreset(
    val displayName: String,
    val trait: String,
    val pitchMultiplier: Float,
    val rateMultiplier: Float
) {
    AOEDE("Aoede", "Breezy", 1.10f, 1.04f),
    KORE("Kore", "Firm", 0.96f, 1.00f),
    ZEPHYR("Zephyr", "Bright", 1.15f, 1.07f),
    LEDA("Leda", "Youthful", 1.20f, 1.06f),
    CALLIRRHOE("Callirrhoe", "Easy-going", 1.02f, 0.95f),
    AUTONOE("Autonoe", "Bright", 1.12f, 1.05f),
    DESPINA("Despina", "Smooth", 1.00f, 0.94f),
    ERINOME("Erinome", "Clear", 1.06f, 1.02f),
    LAOMEDEIA("Laomedeia", "Upbeat", 1.16f, 1.11f),
    ACHERNAR("Achernar", "Soft", 0.98f, 0.90f),
    GACRUX("Gacrux", "Mature", 0.88f, 0.93f),
    PULCHERRIMA("Pulcherrima", "Forward", 1.04f, 1.08f),
    VINDEMIATRIX("Vindemiatrix", "Gentle", 1.01f, 0.91f),
    SULAFAT("Sulafat", "Warm", 0.94f, 0.96f)
}

enum class OrbStyle(val label: String) {
    CLASSIC("Classic"),
    HOLOGRAM("Hologram"),
    BLACK_HOLE("Black hole"),
    ECLIPSE("Eclipse"),
    SATURN("Saturn"),
    BUBBLE("Bubble"),
    TESLA_BALL("Tesla ball"),
    MATRIX("Matrix"),
    EYE("Eye"),
    LIQUID_CHROME("Liquid chrome"),
    VORTEX("Vortex"),
    MOON("Moon"),
    PRISM("Prism")
}

enum class HomeCharacterStyle(
    val jsKey: String,
    val label: String,
    val subtitle: String
) {
    CYBER_YASMIN("cyber", "Cyber Yasmin", "Holographic violet suit & neural tiara"),
    DANCE_GOLD("dance", "Midnight Gold", "Black & gold shimmering stage style"),
    CASUAL_HEADPHONES("casual", "Casual Glow", "Cozy cyan style & glowing headphones"),
    BRIDAL_ROYAL("bridal", "Royal Crimson", "Festive crimson & gold ethnic couture")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    MIDNIGHT("Midnight Violet")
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
    GEMINI("Gemini AI"),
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
    val userName: String = "Boss",
    val assistantName: String = "YASMIN",
    val personality: PersonalityMode = PersonalityMode.FRIENDLY,
    val language: YasminLanguage = YasminLanguage.HINGLISH,
    val responseStyle: ResponseStyle = ResponseStyle.NATURAL,
    val customInstructions: String = "",
    val activeProvider: AiProviderType = AiProviderType.GEMINI,
    val geminiModel: String = "gemini-3.8-flash",
    val groqModel: String = "llama-3.3-70b-versatile",
    val selectedVoice: VoicePreset = VoicePreset.KORE,
    val voiceModel: String = "Gemini 3.8 Live (gemini-3.8-flash)",
    val elevenLabsEnabled: Boolean = false,
    val elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val elevenLabsVoiceName: String = "Sarah (Natural Female)",
    val speechSpeed: Float = 1.05f,
    val voiceVolume: Float = 1.0f,
    val listenOnAppOpen: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = "YASMIN",
    val continuousVoiceMode: Boolean = true,
    val glowIntensity: Float = 0.85f,
    val autoSpeakReplies: Boolean = false,
    val orbStyle: OrbStyle = OrbStyle.CLASSIC,
    val homeCharacter: HomeCharacterStyle = HomeCharacterStyle.CYBER_YASMIN,
    val themeMode: AppThemeMode = AppThemeMode.MIDNIGHT,
    val reduceMotion: Boolean = false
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
