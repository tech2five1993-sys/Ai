package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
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
        val ELEVENLABS_ENABLED = booleanPreferencesKey("elevenlabs_enabled")
        val ELEVENLABS_VOICE_ID = stringPreferencesKey("elevenlabs_voice_id")
        val ELEVENLABS_VOICE_NAME = stringPreferencesKey("elevenlabs_voice_name")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val VOICE_VOLUME = floatPreferencesKey("voice_volume")
        val LISTEN_ON_OPEN = booleanPreferencesKey("listen_on_open")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD = stringPreferencesKey("wake_word")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val GLOW_INTENSITY = floatPreferencesKey("glow_intensity")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val ORB_STYLE = stringPreferencesKey("orb_style")
        val HOME_CHARACTER = stringPreferencesKey("home_character")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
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
        elevenLabsEnabled = prefs[Keys.ELEVENLABS_ENABLED] ?: false,
        elevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID] ?: "EXAVITQu4vr4xnSDxMaL",
        elevenLabsVoiceName = prefs[Keys.ELEVENLABS_VOICE_NAME] ?: "Sarah (Natural Female)",
        speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.05f,
        voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
        listenOnAppOpen = prefs[Keys.LISTEN_ON_OPEN] ?: false,
        wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
        wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() } ?: "YASMIN",
        continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: true,
        glowIntensity = prefs[Keys.GLOW_INTENSITY] ?: 0.85f,
        autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
        orbStyle = prefs[Keys.ORB_STYLE]?.let { runCatching { OrbStyle.valueOf(it) }.getOrNull() }
            ?: OrbStyle.CLASSIC,
        homeCharacter = prefs[Keys.HOME_CHARACTER]?.let { runCatching { HomeCharacterStyle.valueOf(it) }.getOrNull() }
            ?: HomeCharacterStyle.CYBER_YASMIN,
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
            ?: AppThemeMode.MIDNIGHT,
        reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false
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
            prefs[Keys.ELEVENLABS_ENABLED] = updated.elevenLabsEnabled
            prefs[Keys.ELEVENLABS_VOICE_ID] = updated.elevenLabsVoiceId
            prefs[Keys.ELEVENLABS_VOICE_NAME] = updated.elevenLabsVoiceName
            prefs[Keys.SPEECH_SPEED] = updated.speechSpeed.coerceIn(0.6f, 1.8f)
            prefs[Keys.VOICE_VOLUME] = updated.voiceVolume.coerceIn(0.1f, 1.0f)
            prefs[Keys.LISTEN_ON_OPEN] = updated.listenOnAppOpen
            prefs[Keys.WAKE_WORD_ENABLED] = updated.wakeWordEnabled
            prefs[Keys.WAKE_WORD] = updated.wakeWord.trim().ifEmpty { "YASMIN" }
            prefs[Keys.CONTINUOUS_VOICE] = updated.continuousVoiceMode
            prefs[Keys.GLOW_INTENSITY] = updated.glowIntensity.coerceIn(0.2f, 1.0f)
            prefs[Keys.AUTO_SPEAK_REPLIES] = updated.autoSpeakReplies
            prefs[Keys.ORB_STYLE] = updated.orbStyle.name
            prefs[Keys.HOME_CHARACTER] = updated.homeCharacter.name
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.REDUCE_MOTION] = updated.reduceMotion
        }
    }

    suspend fun resetAll() {
        context.yasminDataStore.edit { it.clear() }
    }
}
