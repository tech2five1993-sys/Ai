package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yasminDataStore: DataStore<Preferences> by preferencesDataStore(name = "yasmin_settings")

class SettingsManager(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val PERSONALITY = stringPreferencesKey("personality")
        val LANGUAGE = stringPreferencesKey("language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val SELECTED_VOICE = stringPreferencesKey("selected_voice")
        val VOICE_MODEL = stringPreferencesKey("voice_model")
        val SELECTED_SYSTEM_VOICE = stringPreferencesKey("selected_system_voice")
        val VOICE_GENDER_FILTER = stringPreferencesKey("voice_gender_filter")
        val ELEVENLABS_ENABLED = booleanPreferencesKey("elevenlabs_enabled")
        val ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
        val ELEVENLABS_VOICE_NAME = stringPreferencesKey("elevenlabs_voice_name")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val LISTEN_ON_OPEN = booleanPreferencesKey("listen_on_open")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val ORB_STYLE = stringPreferencesKey("orb_style")
        val HOME_CHARACTER = stringPreferencesKey("home_character")
        val HOME_VISUAL_MODE = stringPreferencesKey("home_visual_mode")
        val CHAR_ANIM_ENABLED = booleanPreferencesKey("char_anim_enabled")
        val CHAR_SIZE_SCALE = floatPreferencesKey("char_size_scale")
        val CHAR_POSITION = stringPreferencesKey("char_position")
        val AVATAR_BG = stringPreferencesKey("avatar_bg")
        val AUTO_GREETING = booleanPreferencesKey("auto_greeting")
        val EYE_CONTACT = booleanPreferencesKey("eye_contact")
        val NATURAL_BLINKING = booleanPreferencesKey("natural_blinking")
        val IDLE_ANIMATION = booleanPreferencesKey("idle_animation")
        val SPEAKING_GESTURES = booleanPreferencesKey("speaking_gestures")
        val FACIAL_EXPRESSIONS = booleanPreferencesKey("facial_expressions")
        val LIP_SYNC_ENABLED = booleanPreferencesKey("lip_sync_enabled")
        val LIP_SYNC_QUALITY = stringPreferencesKey("lip_sync_quality")
        val MOUTH_SENSITIVITY = floatPreferencesKey("mouth_sensitivity")
        val AUDIO_SYNC_ENABLED = booleanPreferencesKey("audio_sync_enabled")
        val SPEAKING_ANIM_ENABLED = booleanPreferencesKey("speaking_anim_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val VOICE_LOCK_ENABLED = booleanPreferencesKey("voice_lock_enabled")
        val NOISE_CANCELLATION = booleanPreferencesKey("noise_cancellation")
        val OWNER_VOICEPRINT_JSON = stringPreferencesKey("owner_voiceprint_json")
        val ENROLLED_SAMPLES_COUNT = intPreferencesKey("enrolled_samples_count")
        val VOICE_LOCK_SENSITIVITY = floatPreferencesKey("voice_lock_sensitivity")
        val CONNECT_WHATSAPP = booleanPreferencesKey("connect_whatsapp")
        val CONNECT_SOCIAL_APPS = booleanPreferencesKey("connect_social_apps")
        val CONNECT_PHONE_CALLS = booleanPreferencesKey("connect_phone_calls")
        val CONNECT_YOUTUBE = booleanPreferencesKey("connect_youtube")
        val CONNECTED_CUSTOM_PKGS = stringPreferencesKey("connected_custom_pkgs")
        val USER_GENDER = stringPreferencesKey("user_gender")
        val USER_MOBILE = stringPreferencesKey("user_mobile")
        val USER_MUSIC_LINK = stringPreferencesKey("user_music_link")
        val USER_YOUTUBE_LINK = stringPreferencesKey("user_youtube_link")
        val USER_INSTAGRAM_LINK = stringPreferencesKey("user_instagram_link")
        val USER_FACEBOOK_LINK = stringPreferencesKey("user_facebook_link")
        val USER_TWITTER_LINK = stringPreferencesKey("user_twitter_link")
        val USER_TELEGRAM_LINK = stringPreferencesKey("user_telegram_link")
        val USER_PERSONAL_NOTES = stringPreferencesKey("user_personal_notes")
        val BATTERY_VOICE_ALERTS = booleanPreferencesKey("battery_voice_alerts")
        val CONNECTOR_GOOGLE = booleanPreferencesKey("connector_google")
        val CONNECTOR_TELEGRAM = booleanPreferencesKey("connector_telegram")
        val CONNECTOR_TELEGRAM_CHAT_ID = stringPreferencesKey("connector_telegram_chat_id")
        val CONNECTOR_GITHUB = booleanPreferencesKey("connector_github")
        val CONNECTOR_GITHUB_USER = stringPreferencesKey("connector_github_user")
        val CONNECTOR_WEBHOOK = booleanPreferencesKey("connector_webhook")
        val CONNECTOR_WEBHOOK_NAME = stringPreferencesKey("connector_webhook_name")
        val CONNECTOR_WEBHOOK_URL = stringPreferencesKey("connector_webhook_url")
    }

    private fun resolveCharacterStyle(raw: String?): HomeCharacterStyle {
        if (raw.isNullOrBlank()) return HomeCharacterStyle.STUDIO_SAREE_GIRL
        runCatching { return HomeCharacterStyle.valueOf(raw) }
        return when (raw) {
            "CYBER_YASMIN" -> HomeCharacterStyle.ELEGANT_GIRL
            "DANCE_GOLD" -> HomeCharacterStyle.DANCE_GIRL
            "CASUAL_HEADPHONES" -> HomeCharacterStyle.HEADPHONES_GIRL
            "BRIDAL_ROYAL" -> HomeCharacterStyle.BRIDAL_GIRL
            else -> HomeCharacterStyle.STUDIO_SAREE_GIRL
        }
    }

    private fun readSettings(prefs: Preferences): YasminSettings = YasminSettings(
        userName = prefs[Keys.USER_NAME]?.takeIf { it.isNotBlank() } ?: "Boss",
        assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() } ?: "YASMIN",
        personality = prefs[Keys.PERSONALITY]?.let { runCatching { PersonalityMode.valueOf(it) }.getOrNull() }
            ?: PersonalityMode.FRIENDLY,
        language = prefs[Keys.LANGUAGE]?.let { runCatching { YasminLanguage.valueOf(it) }.getOrNull() }
            ?: YasminLanguage.HINGLISH,
        responseStyle = prefs[Keys.RESPONSE_STYLE]?.let { runCatching { ResponseStyle.valueOf(it) }.getOrNull() }
            ?: ResponseStyle.NATURAL,
        customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS] ?: "",
        activeProvider = prefs[Keys.ACTIVE_PROVIDER]?.let { runCatching { AiProviderType.valueOf(it) }.getOrNull() }
            ?: AiProviderType.GEMINI,
        geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-3.8-flash",
        groqModel = prefs[Keys.GROQ_MODEL] ?: "llama-3.3-70b-versatile",
        selectedVoice = prefs[Keys.SELECTED_VOICE]?.let { runCatching { VoicePreset.valueOf(it) }.getOrNull() }
            ?: VoicePreset.KORE,
        voiceModel = prefs[Keys.VOICE_MODEL] ?: "Gemini 3.8 Live (gemini-3.8-flash)",
        selectedSystemVoiceName = prefs[Keys.SELECTED_SYSTEM_VOICE] ?: "",
        voiceGenderFilter = prefs[Keys.VOICE_GENDER_FILTER]?.let { runCatching { VoiceGender.valueOf(it) }.getOrNull() }
            ?: VoiceGender.ALL,
        elevenLabsEnabled = prefs[Keys.ELEVENLABS_ENABLED] ?: false,
        elevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID] ?: "EXAVITQu4vr4xnSDxMaL",
        elevenLabsVoiceName = prefs[Keys.ELEVENLABS_VOICE_NAME] ?: "Sarah (Natural Female)",
        speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.05f,
        voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.0f,
        voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
        listenOnAppOpen = prefs[Keys.LISTEN_ON_OPEN] ?: false,
        wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
        wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() } ?: "Hey Yasmin",
        continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: true,
        glowIntensity = prefs[Keys.GLOW_INTENSITY] ?: 0.85f,
        autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
        orbStyle = prefs[Keys.ORB_STYLE]?.let { runCatching { OrbStyle.valueOf(it) }.getOrNull() }
            ?: OrbStyle.CLASSIC,
        homeCharacter = resolveCharacterStyle(prefs[Keys.HOME_CHARACTER]),
        homeVisualMode = prefs[Keys.HOME_VISUAL_MODE]?.let { runCatching { HomeVisualMode.valueOf(it) }.getOrNull() }
            ?: HomeVisualMode.CHARACTER,
        characterAnimationEnabled = prefs[Keys.CHAR_ANIM_ENABLED] ?: true,
        characterSizeScale = prefs[Keys.CHAR_SIZE_SCALE] ?: 1.0f,
        characterPosition = prefs[Keys.CHAR_POSITION]?.let { runCatching { CharacterPosition.valueOf(it) }.getOrNull() }
            ?: CharacterPosition.CENTER,
        avatarBackground = prefs[Keys.AVATAR_BG]?.let { runCatching { AvatarBackgroundStyle.valueOf(it) }.getOrNull() }
            ?: AvatarBackgroundStyle.MIDNIGHT_AURA,
        autoGreetingEnabled = prefs[Keys.AUTO_GREETING] ?: true,
        eyeContactEnabled = prefs[Keys.EYE_CONTACT] ?: true,
        naturalBlinkingEnabled = prefs[Keys.NATURAL_BLINKING] ?: true,
        idleAnimationEnabled = prefs[Keys.IDLE_ANIMATION] ?: true,
        speakingGesturesEnabled = prefs[Keys.SPEAKING_GESTURES] ?: true,
        facialExpressionsEnabled = prefs[Keys.FACIAL_EXPRESSIONS] ?: true,
        lipSyncEnabled = prefs[Keys.LIP_SYNC_ENABLED] ?: true,
        lipSyncQuality = prefs[Keys.LIP_SYNC_QUALITY]?.let { runCatching { LipSyncQuality.valueOf(it) }.getOrNull() }
            ?: LipSyncQuality.HIGH,
        mouthSensitivity = prefs[Keys.MOUTH_SENSITIVITY] ?: 1.05f,
        audioSyncEnabled = prefs[Keys.AUDIO_SYNC_ENABLED] ?: true,
        speakingAnimationEnabled = prefs[Keys.SPEAKING_ANIM_ENABLED] ?: true,
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
            ?: AppThemeMode.MIDNIGHT,
        reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false,
        voiceLockEnabled = prefs[Keys.VOICE_LOCK_ENABLED] ?: false,
        noiseCancellationEnabled = prefs[Keys.NOISE_CANCELLATION] ?: true,
        ownerVoiceprintJson = prefs[Keys.OWNER_VOICEPRINT_JSON] ?: "",
        enrolledVoiceSamplesCount = prefs[Keys.ENROLLED_SAMPLES_COUNT] ?: 0,
        voiceLockSensitivity = prefs[Keys.VOICE_LOCK_SENSITIVITY] ?: 0.70f,
        connectWhatsApp = prefs[Keys.CONNECT_WHATSAPP] ?: true,
        connectSocialApps = prefs[Keys.CONNECT_SOCIAL_APPS] ?: true,
        connectPhoneCalls = prefs[Keys.CONNECT_PHONE_CALLS] ?: true,
        connectYouTube = prefs[Keys.CONNECT_YOUTUBE] ?: true,
        connectedCustomPackagesCsv = prefs[Keys.CONNECTED_CUSTOM_PKGS] ?: "",
        userGender = prefs[Keys.USER_GENDER]?.let { runCatching { UserGender.valueOf(it) }.getOrNull() }
            ?: UserGender.MALE,
        userMobileNumber = prefs[Keys.USER_MOBILE] ?: "",
        userMusicLink = prefs[Keys.USER_MUSIC_LINK] ?: "",
        userYouTubeLink = prefs[Keys.USER_YOUTUBE_LINK] ?: "",
        userInstagramLink = prefs[Keys.USER_INSTAGRAM_LINK] ?: "",
        userFacebookLink = prefs[Keys.USER_FACEBOOK_LINK] ?: "",
        userTwitterLink = prefs[Keys.USER_TWITTER_LINK] ?: "",
        userTelegramLink = prefs[Keys.USER_TELEGRAM_LINK] ?: "",
        userPersonalNotes = prefs[Keys.USER_PERSONAL_NOTES] ?: "",
        batteryVoiceAlertsEnabled = prefs[Keys.BATTERY_VOICE_ALERTS] ?: true,
        connectorGoogleEnabled = prefs[Keys.CONNECTOR_GOOGLE] ?: true,
        connectorTelegramEnabled = prefs[Keys.CONNECTOR_TELEGRAM] ?: false,
        connectorTelegramChatId = prefs[Keys.CONNECTOR_TELEGRAM_CHAT_ID] ?: "",
        connectorGitHubEnabled = prefs[Keys.CONNECTOR_GITHUB] ?: false,
        connectorGitHubUsername = prefs[Keys.CONNECTOR_GITHUB_USER] ?: "",
        connectorWebhookEnabled = prefs[Keys.CONNECTOR_WEBHOOK] ?: false,
        connectorWebhookName = prefs[Keys.CONNECTOR_WEBHOOK_NAME]?.takeIf { it.isNotBlank() } ?: "Custom Automation",
        connectorWebhookUrl = prefs[Keys.CONNECTOR_WEBHOOK_URL] ?: ""
    )

    val settingsFlow: Flow<YasminSettings> = context.yasminDataStore.data.map { readSettings(it) }

    suspend fun updateSettings(transform: (YasminSettings) -> YasminSettings) {
        context.yasminDataStore.edit { prefs ->
            val updated = transform(readSettings(prefs))
            prefs[Keys.USER_NAME] = updated.userName.trim().ifEmpty { "Boss" }
            prefs[Keys.ASSISTANT_NAME] = updated.assistantName.trim().ifEmpty { "YASMIN" }
            prefs[Keys.PERSONALITY] = updated.personality.name
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.RESPONSE_STYLE] = updated.responseStyle.name
            prefs[Keys.CUSTOM_INSTRUCTIONS] = updated.customInstructions
            prefs[Keys.ACTIVE_PROVIDER] = updated.activeProvider.name
            prefs[Keys.GEMINI_MODEL] = updated.geminiModel
            prefs[Keys.GROQ_MODEL] = updated.groqModel
            prefs[Keys.SELECTED_VOICE] = updated.selectedVoice.name
            prefs[Keys.VOICE_MODEL] = updated.voiceModel
            prefs[Keys.SELECTED_SYSTEM_VOICE] = updated.selectedSystemVoiceName
            prefs[Keys.VOICE_GENDER_FILTER] = updated.voiceGenderFilter.name
            prefs[Keys.ELEVENLABS_ENABLED] = updated.elevenLabsEnabled
            prefs[Keys.ELEVENLABS_VOICE_ID] = updated.elevenLabsVoiceId
            prefs[Keys.ELEVENLABS_VOICE_NAME] = updated.elevenLabsVoiceName
            prefs[Keys.SPEECH_SPEED] = updated.speechSpeed.coerceIn(0.6f, 1.8f)
            prefs[Keys.VOICE_PITCH] = updated.voicePitch.coerceIn(0.6f, 1.5f)
            prefs[Keys.VOICE_VOLUME] = updated.voiceVolume.coerceIn(0.1f, 1.0f)
            prefs[Keys.LISTEN_ON_OPEN] = updated.listenOnAppOpen
            prefs[Keys.WAKE_WORD_ENABLED] = updated.wakeWordEnabled
            prefs[Keys.WAKE_WORD] = updated.wakeWord.trim().ifEmpty { "Hey Yasmin" }
            prefs[Keys.CONTINUOUS_VOICE] = updated.continuousVoiceMode
            prefs[Keys.GLOW_INTENSITY] = updated.glowIntensity.coerceIn(0.2f, 1.0f)
            prefs[Keys.AUTO_SPEAK_REPLIES] = updated.autoSpeakReplies
            prefs[Keys.ORB_STYLE] = updated.orbStyle.name
            prefs[Keys.HOME_CHARACTER] = updated.homeCharacter.name
            prefs[Keys.HOME_VISUAL_MODE] = updated.homeVisualMode.name
            prefs[Keys.CHAR_ANIM_ENABLED] = updated.characterAnimationEnabled
            prefs[Keys.CHAR_SIZE_SCALE] = updated.characterSizeScale.coerceIn(0.75f, 1.25f)
            prefs[Keys.CHAR_POSITION] = updated.characterPosition.name
            prefs[Keys.AVATAR_BG] = updated.avatarBackground.name
            prefs[Keys.AUTO_GREETING] = updated.autoGreetingEnabled
            prefs[Keys.EYE_CONTACT] = updated.eyeContactEnabled
            prefs[Keys.NATURAL_BLINKING] = updated.naturalBlinkingEnabled
            prefs[Keys.IDLE_ANIMATION] = updated.idleAnimationEnabled
            prefs[Keys.SPEAKING_GESTURES] = updated.speakingGesturesEnabled
            prefs[Keys.FACIAL_EXPRESSIONS] = updated.facialExpressionsEnabled
            prefs[Keys.LIP_SYNC_ENABLED] = updated.lipSyncEnabled
            prefs[Keys.LIP_SYNC_QUALITY] = updated.lipSyncQuality.name
            prefs[Keys.MOUTH_SENSITIVITY] = updated.mouthSensitivity.coerceIn(0.6f, 1.5f)
            prefs[Keys.AUDIO_SYNC_ENABLED] = updated.audioSyncEnabled
            prefs[Keys.SPEAKING_ANIM_ENABLED] = updated.speakingAnimationEnabled
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.REDUCE_MOTION] = updated.reduceMotion
            prefs[Keys.VOICE_LOCK_ENABLED] = updated.voiceLockEnabled
            prefs[Keys.NOISE_CANCELLATION] = updated.noiseCancellationEnabled
            prefs[Keys.OWNER_VOICEPRINT_JSON] = updated.ownerVoiceprintJson
            prefs[Keys.ENROLLED_SAMPLES_COUNT] = updated.enrolledVoiceSamplesCount.coerceIn(0, 5)
            prefs[Keys.VOICE_LOCK_SENSITIVITY] = updated.voiceLockSensitivity.coerceIn(0.55f, 0.88f)
            prefs[Keys.CONNECT_WHATSAPP] = updated.connectWhatsApp
            prefs[Keys.CONNECT_SOCIAL_APPS] = updated.connectSocialApps
            prefs[Keys.CONNECT_PHONE_CALLS] = updated.connectPhoneCalls
            prefs[Keys.CONNECT_YOUTUBE] = updated.connectYouTube
            prefs[Keys.CONNECTED_CUSTOM_PKGS] = updated.connectedCustomPackagesCsv
            prefs[Keys.USER_GENDER] = updated.userGender.name
            prefs[Keys.USER_MOBILE] = updated.userMobileNumber.trim()
            prefs[Keys.USER_MUSIC_LINK] = updated.userMusicLink.trim()
            prefs[Keys.USER_YOUTUBE_LINK] = updated.userYouTubeLink.trim()
            prefs[Keys.USER_INSTAGRAM_LINK] = updated.userInstagramLink.trim()
            prefs[Keys.USER_FACEBOOK_LINK] = updated.userFacebookLink.trim()
            prefs[Keys.USER_TWITTER_LINK] = updated.userTwitterLink.trim()
            prefs[Keys.USER_TELEGRAM_LINK] = updated.userTelegramLink.trim()
            prefs[Keys.USER_PERSONAL_NOTES] = updated.userPersonalNotes.trim()
            prefs[Keys.BATTERY_VOICE_ALERTS] = updated.batteryVoiceAlertsEnabled
            prefs[Keys.CONNECTOR_GOOGLE] = updated.connectorGoogleEnabled
            prefs[Keys.CONNECTOR_TELEGRAM] = updated.connectorTelegramEnabled
            prefs[Keys.CONNECTOR_TELEGRAM_CHAT_ID] = updated.connectorTelegramChatId.trim()
            prefs[Keys.CONNECTOR_GITHUB] = updated.connectorGitHubEnabled
            prefs[Keys.CONNECTOR_GITHUB_USER] = updated.connectorGitHubUsername.trim()
            prefs[Keys.CONNECTOR_WEBHOOK] = updated.connectorWebhookEnabled
            prefs[Keys.CONNECTOR_WEBHOOK_NAME] = updated.connectorWebhookName.trim().ifEmpty { "Custom Automation" }
            prefs[Keys.CONNECTOR_WEBHOOK_URL] = updated.connectorWebhookUrl.trim()
        }
    }

    suspend fun resetAll() {
        context.yasminDataStore.edit { it.clear() }
    }
}
