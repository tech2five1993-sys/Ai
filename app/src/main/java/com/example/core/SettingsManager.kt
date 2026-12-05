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
        val ASSISTANT_NAME = stringPreferencesKey("assistant_name")
        val PERSONALITY = stringPreferencesKey("personality")
        val LANGUAGE = stringPreferencesKey("language")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val CUSTOM_INSTRUCTIONS = stringPreferencesKey("custom_instructions")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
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
    }

    val settingsFlow: Flow<YasminSettings> = context.yasminDataStore.data.map { prefs ->
        YasminSettings(
            assistantName = prefs[Keys.ASSISTANT_NAME]?.takeIf { it.isNotBlank() } ?: "YASMIN",
            personality = prefs[Keys.PERSONALITY]?.let { name ->
                runCatching { PersonalityMode.valueOf(name) }.getOrNull()
            } ?: PersonalityMode.FRIENDLY,
            language = prefs[Keys.LANGUAGE]?.let { name ->
                runCatching { YasminLanguage.valueOf(name) }.getOrNull()
            } ?: YasminLanguage.HINGLISH,
            responseStyle = prefs[Keys.RESPONSE_STYLE]?.let { name ->
                runCatching { ResponseStyle.valueOf(name) }.getOrNull()
            } ?: ResponseStyle.BALANCED,
            customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS] ?: "",
            activeProvider = prefs[Keys.ACTIVE_PROVIDER]?.let { name ->
                runCatching { AiProviderType.valueOf(name) }.getOrNull()
            } ?: AiProviderType.GEMINI,
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-4-hydrogen",
            groqModel = prefs[Keys.GROQ_MODEL] ?: "llama-3.3-70b-versatile",
            elevenLabsEnabled = prefs[Keys.ELEVENLABS_ENABLED] ?: false,
            elevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID] ?: "EXAVITQu4vr4xnSDxMaL",
            elevenLabsVoiceName = prefs[Keys.ELEVENLABS_VOICE_NAME] ?: "Sarah (Natural Female)",
            speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
            voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
            listenOnAppOpen = prefs[Keys.LISTEN_ON_OPEN] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWord = prefs[Keys.WAKE_WORD]?.takeIf { it.isNotBlank() } ?: "YASMIN",
            continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: false,
            glowIntensity = prefs[Keys.GLOW_INTENSITY] ?: 0.85f,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false
        )
    }

    suspend fun updateSettings(transform: (YasminSettings) -> YasminSettings) {
        context.yasminDataStore.edit { prefs ->
            val current = YasminSettings(
                assistantName = prefs[Keys.ASSISTANT_NAME] ?: "YASMIN",
                personality = prefs[Keys.PERSONALITY]?.let { runCatching { PersonalityMode.valueOf(it) }.getOrNull() } ?: PersonalityMode.FRIENDLY,
                language = prefs[Keys.LANGUAGE]?.let { runCatching { YasminLanguage.valueOf(it) }.getOrNull() } ?: YasminLanguage.HINGLISH,
                responseStyle = prefs[Keys.RESPONSE_STYLE]?.let { runCatching { ResponseStyle.valueOf(it) }.getOrNull() } ?: ResponseStyle.BALANCED,
                customInstructions = prefs[Keys.CUSTOM_INSTRUCTIONS] ?: "",
                activeProvider = prefs[Keys.ACTIVE_PROVIDER]?.let { runCatching { AiProviderType.valueOf(it) }.getOrNull() } ?: AiProviderType.GEMINI,
                geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-4-hydrogen",
                groqModel = prefs[Keys.GROQ_MODEL] ?: "llama-3.3-70b-versatile",
                elevenLabsEnabled = prefs[Keys.ELEVENLABS_ENABLED] ?: false,
                elevenLabsVoiceId = prefs[Keys.ELEVENLABS_VOICE_ID] ?: "EXAVITQu4vr4xnSDxMaL",
                elevenLabsVoiceName = prefs[Keys.ELEVENLABS_VOICE_NAME] ?: "Sarah (Natural Female)",
                speechSpeed = prefs[Keys.SPEECH_SPEED] ?: 1.0f,
                voiceVolume = prefs[Keys.VOICE_VOLUME] ?: 1.0f,
                listenOnAppOpen = prefs[Keys.LISTEN_ON_OPEN] ?: false,
                wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
                wakeWord = prefs[Keys.WAKE_WORD] ?: "YASMIN",
                continuousVoiceMode = prefs[Keys.CONTINUOUS_VOICE] ?: false,
                glowIntensity = prefs[Keys.GLOW_INTENSITY] ?: 0.85f,
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false
            )
            val updated = transform(current)
            prefs[Keys.ASSISTANT_NAME] = updated.assistantName.trim().ifEmpty { "YASMIN" }
            prefs[Keys.PERSONALITY] = updated.personality.name
            prefs[Keys.LANGUAGE] = updated.language.name
            prefs[Keys.RESPONSE_STYLE] = updated.responseStyle.name
            prefs[Keys.CUSTOM_INSTRUCTIONS] = updated.customInstructions
            prefs[Keys.ACTIVE_PROVIDER] = updated.activeProvider.name
            prefs[Keys.GEMINI_MODEL] = updated.geminiModel
            prefs[Keys.GROQ_MODEL] = updated.groqModel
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
        }
    }

    suspend fun resetAll() {
        context.yasminDataStore.edit { it.clear() }
    }
}
