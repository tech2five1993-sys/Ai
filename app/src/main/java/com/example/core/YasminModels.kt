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

enum class VoiceGender(val label: String) {
    ALL("All"),
    FEMALE("Female"),
    MALE("Male")
}

enum class UserGender(val label: String) {
    MALE("Male (Ladka)"),
    FEMALE("Female (Ladki)"),
    OTHER("Other")
}

enum class VoicePreset(
    val displayName: String,
    val trait: String,
    val gender: VoiceGender,
    val pitchMultiplier: Float,
    val rateMultiplier: Float
) {
    AOEDE("Aoede", "Breezy · Female", VoiceGender.FEMALE, 1.10f, 1.04f),
    KORE("Kore", "Firm · Female", VoiceGender.FEMALE, 0.98f, 1.00f),
    ZEPHYR("Zephyr", "Bright · Female", VoiceGender.FEMALE, 1.15f, 1.07f),
    LEDA("Leda", "Youthful · Female", VoiceGender.FEMALE, 1.20f, 1.06f),
    CALLIRRHOE("Callirrhoe", "Easy-going · Female", VoiceGender.FEMALE, 1.03f, 0.95f),
    AUTONOE("Autonoe", "Warm · Female", VoiceGender.FEMALE, 1.12f, 1.05f),
    DESPINA("Despina", "Smooth · Female", VoiceGender.FEMALE, 1.02f, 0.94f),
    ERINOME("Erinome", "Clear · Female", VoiceGender.FEMALE, 1.06f, 1.02f),
    ORION("Orion", "Deep · Male", VoiceGender.MALE, 0.78f, 0.97f),
    FENRIR("Fenrir", "Bold · Male", VoiceGender.MALE, 0.72f, 1.00f),
    CHARON("Charon", "Calm · Male", VoiceGender.MALE, 0.80f, 0.92f),
    PUCK("Puck", "Upbeat · Male", VoiceGender.MALE, 0.86f, 1.08f),
    ACHERNAR("Achernar", "Soft · Male", VoiceGender.MALE, 0.84f, 0.94f),
    SULAFAT("Sulafat", "Warm · Male", VoiceGender.MALE, 0.76f, 0.96f)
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
    val outfitTitle: String,
    val subtitle: String
) {
    STUDIO_SAREE_GIRL("studio_saree", "Yasmin Studio", "Royal Purple Saree", "Photorealistic studio companion with live lip-sync"),
    CASUAL_GIRL("casual", "Casual Girl", "Modern Casual Outfit", "Pastel lavender denim top & soft wavy hair"),
    TRADITIONAL_GIRL("traditional", "Traditional Girl", "Traditional Indian Outfit", "Royal teal & gold embroidered kurti with jhumkas"),
    BRIDAL_GIRL("bridal", "Bridal Girl", "Red Bridal Lehenga", "Crimson & gold bridal lehenga with maang tikka"),
    DANCE_GIRL("dance", "Dance Girl", "Black Sequin Lehenga", "Shimmering obsidian black & gold stage lehenga"),
    HEADPHONES_GIRL("headphones", "Headphones Girl", "Neon Streetwear + Headphones", "Violet cyber jacket with glowing studio headphones"),
    ELEGANT_GIRL("elegant", "Elegant Girl", "Premium Evening Gown", "Midnight velvet couture & luminous pearl jewelry")
}

enum class HomeVisualMode(val label: String, val subtitle: String) {
    CHARACTER("Virtual Character", "Animated live female companion"),
    ORB("AI Orb", "Classic glowing plasma orb"),
    COMBINED("Combined Mode", "Virtual character & AI orb together")
}

enum class AvatarBackgroundStyle(val label: String) {
    MIDNIGHT_AURA("Midnight Aura"),
    COSMIC_VIOLET("Cosmic Violet"),
    WARM_STUDIO("Warm Studio"),
    EMERALD_GLOW("Emerald Glow"),
    MINIMAL_OBSIDIAN("Minimal Obsidian")
}

enum class CharacterPosition(val label: String) {
    CENTER("Center"),
    LEFT("Left"),
    RIGHT("Right")
}

enum class LipSyncQuality(val label: String, val frameDelayMs: Long) {
    HIGH("High (60 FPS)", 16L),
    BALANCED("Balanced (45 FPS)", 22L),
    BATTERY_SAVER("Battery Saver (30 FPS)", 33L)
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    MIDNIGHT("Midnight Violet")
}

enum class AvatarState(val jsKey: String, val displayLabel: String) {
    IDLE("idle", "Idle"),
    GREETING("greeting", "Greeting"),
    LISTENING("listening", "Listening"),
    THINKING("thinking", "Thinking"),
    PROCESSING("processing", "Processing"),
    SPEAKING("speaking", "Speaking"),
    HAPPY("happy", "Happy"),
    INTERRUPTED("interrupted", "Interrupted"),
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
    val selectedSystemVoiceName: String = "",
    val voiceGenderFilter: VoiceGender = VoiceGender.ALL,
    val elevenLabsEnabled: Boolean = false,
    val elevenLabsVoiceId: String = "EXAVITQu4vr4xnSDxMaL",
    val elevenLabsVoiceName: String = "Sarah (Natural Female)",
    val speechSpeed: Float = 1.05f,
    val voicePitch: Float = 1.0f,
    val voiceVolume: Float = 1.0f,
    val listenOnAppOpen: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeWord: String = "Hey Yasmin",
    val continuousVoiceMode: Boolean = true,
    val glowIntensity: Float = 0.85f,
    val autoSpeakReplies: Boolean = false,
    val orbStyle: OrbStyle = OrbStyle.CLASSIC,
    val homeCharacter: HomeCharacterStyle = HomeCharacterStyle.STUDIO_SAREE_GIRL,
    val homeVisualMode: HomeVisualMode = HomeVisualMode.CHARACTER,
    val characterAnimationEnabled: Boolean = true,
    val characterSizeScale: Float = 1.0f,
    val characterPosition: CharacterPosition = CharacterPosition.CENTER,
    val avatarBackground: AvatarBackgroundStyle = AvatarBackgroundStyle.MIDNIGHT_AURA,
    // Character Behavior
    val autoGreetingEnabled: Boolean = true,
    val eyeContactEnabled: Boolean = true,
    val naturalBlinkingEnabled: Boolean = true,
    val idleAnimationEnabled: Boolean = true,
    val speakingGesturesEnabled: Boolean = true,
    val facialExpressionsEnabled: Boolean = true,
    // Voice Synchronization & Lip Sync
    val lipSyncEnabled: Boolean = true,
    val lipSyncQuality: LipSyncQuality = LipSyncQuality.HIGH,
    val mouthSensitivity: Float = 1.05f,
    val audioSyncEnabled: Boolean = true,
    val speakingAnimationEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.MIDNIGHT,
    val reduceMotion: Boolean = false,
    // Voice Security (5-Sample Owner Voice Lock + Noise Filter)
    val voiceLockEnabled: Boolean = false,
    val noiseCancellationEnabled: Boolean = true,
    val ownerVoiceprintJson: String = "",
    val enrolledVoiceSamplesCount: Int = 0,
    val voiceLockSensitivity: Float = 0.70f,
    // Connected Apps Hub toggles
    val connectWhatsApp: Boolean = true,
    val connectSocialApps: Boolean = true,
    val connectPhoneCalls: Boolean = true,
    val connectYouTube: Boolean = true,
    val connectedCustomPackagesCsv: String = "",
    // Personal Profile Folder
    val userGender: UserGender = UserGender.MALE,
    val userMobileNumber: String = "",
    val userMusicLink: String = "",
    val userYouTubeLink: String = "",
    val userInstagramLink: String = "",
    val userFacebookLink: String = "",
    val userTwitterLink: String = "",
    val userTelegramLink: String = "",
    val userPersonalNotes: String = "",
    // Battery & Charging Voice Alerts
    val batteryVoiceAlertsEnabled: Boolean = true,
    // Connectors Folder (Google, Telegram, GitHub, Custom Webhook)
    val connectorGoogleEnabled: Boolean = true,
    val connectorTelegramEnabled: Boolean = false,
    val connectorTelegramChatId: String = "",
    val connectorGitHubEnabled: Boolean = false,
    val connectorGitHubUsername: String = "",
    val connectorWebhookEnabled: Boolean = false,
    val connectorWebhookName: String = "Custom Automation",
    val connectorWebhookUrl: String = ""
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
