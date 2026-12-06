package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) vault for storing user-configured
 * API keys (optional personal Gemini key, Groq multi-keys, ElevenLabs key, RTC token) locally.
 *
 * Security note: Keys are encrypted at rest with Android Keystore AES-256-GCM and never logged
 * in plaintext. Firebase AI Logic remains active even when no custom Gemini key is entered.
 */
class SecurityManager(context: Context) {

    companion object {
        private const val TAG = "SecurityManager"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "yasmin_ai_master_aes_gcm_key"
        private const val PREFS_NAME = "yasmin_encrypted_vault"
        private const val PREF_GEMINI_KEY = "enc_gemini_key"
        private const val PREF_GROQ_KEYS = "enc_groq_keys"
        private const val PREF_ELEVENLABS_KEY = "enc_elevenlabs_key"
        private const val PREF_RTC_URL = "enc_rtc_url"
        private const val PREF_RTC_TOKEN = "enc_rtc_token"
        private const val PREF_TELEGRAM_TOKEN = "enc_telegram_bot_token"
        private const val PREF_GITHUB_TOKEN = "enc_github_token"
        private const val PREF_GOOGLE_KEY = "enc_google_connector_key"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _geminiApiKey = MutableStateFlow("")
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _groqKeys = MutableStateFlow<List<String>>(emptyList())
    val groqKeys: StateFlow<List<String>> = _groqKeys.asStateFlow()

    private val _elevenLabsKey = MutableStateFlow("")
    val elevenLabsKey: StateFlow<String> = _elevenLabsKey.asStateFlow()

    private val _rtcServerUrl = MutableStateFlow("")
    val rtcServerUrl: StateFlow<String> = _rtcServerUrl.asStateFlow()

    private val _rtcToken = MutableStateFlow("")
    val rtcToken: StateFlow<String> = _rtcToken.asStateFlow()

    private val _telegramBotToken = MutableStateFlow("")
    val telegramBotToken: StateFlow<String> = _telegramBotToken.asStateFlow()

    private val _githubToken = MutableStateFlow("")
    val githubToken: StateFlow<String> = _githubToken.asStateFlow()

    private val _googleConnectorKey = MutableStateFlow("")
    val googleConnectorKey: StateFlow<String> = _googleConnectorKey.asStateFlow()

    init {
        refreshCachedSecrets()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String?): String {
        if (encoded.isNullOrBlank()) return ""
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return ""
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt vaulted secret", e)
            ""
        }
    }

    private fun refreshCachedSecrets() {
        _geminiApiKey.value = decrypt(prefs.getString(PREF_GEMINI_KEY, null))
        _groqKeys.value = readGroqKeysInternal()
        _elevenLabsKey.value = decrypt(prefs.getString(PREF_ELEVENLABS_KEY, null))
        _rtcServerUrl.value = decrypt(prefs.getString(PREF_RTC_URL, null))
        _rtcToken.value = decrypt(prefs.getString(PREF_RTC_TOKEN, null))
        _telegramBotToken.value = decrypt(prefs.getString(PREF_TELEGRAM_TOKEN, null))
        _githubToken.value = decrypt(prefs.getString(PREF_GITHUB_TOKEN, null))
        _googleConnectorKey.value = decrypt(prefs.getString(PREF_GOOGLE_KEY, null))
    }

    fun saveGeminiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(PREF_GEMINI_KEY).apply()
            _geminiApiKey.value = ""
        } else {
            prefs.edit().putString(PREF_GEMINI_KEY, encrypt(trimmed)).apply()
            _geminiApiKey.value = trimmed
        }
    }

    fun deleteGeminiKey() {
        prefs.edit().remove(PREF_GEMINI_KEY).apply()
        _geminiApiKey.value = ""
    }

    private fun readGroqKeysInternal(): List<String> {
        val raw = decrypt(prefs.getString(PREF_GROQ_KEYS, null))
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                arr.optString(idx).takeIf { it.isNotBlank() }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse stored Groq key list", e)
            emptyList()
        }
    }

    private fun persistGroqKeys(keys: List<String>) {
        val arr = JSONArray()
        keys.forEach { arr.put(it) }
        prefs.edit().putString(PREF_GROQ_KEYS, encrypt(arr.toString())).apply()
        _groqKeys.value = keys
    }

    fun saveGroqKeysCommaSeparated(raw: String): Int {
        val parsed = raw
            .split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        persistGroqKeys(parsed)
        return parsed.size
    }

    fun addGroqKey(apiKey: String): Boolean {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return false
        val current = _groqKeys.value.toMutableList()
        if (!current.contains(trimmed)) {
            current.add(trimmed)
            persistGroqKeys(current)
        }
        return true
    }

    fun updateGroqKey(index: Int, newApiKey: String): Boolean {
        val trimmed = newApiKey.trim()
        val current = _groqKeys.value.toMutableList()
        if (trimmed.isEmpty() || index !in current.indices) return false
        current[index] = trimmed
        persistGroqKeys(current)
        return true
    }

    fun removeGroqKey(index: Int) {
        val current = _groqKeys.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            persistGroqKeys(current)
        }
    }

    fun saveElevenLabsKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(PREF_ELEVENLABS_KEY).apply()
            _elevenLabsKey.value = ""
        } else {
            prefs.edit().putString(PREF_ELEVENLABS_KEY, encrypt(trimmed)).apply()
            _elevenLabsKey.value = trimmed
        }
    }

    fun deleteElevenLabsKey() {
        prefs.edit().remove(PREF_ELEVENLABS_KEY).apply()
        _elevenLabsKey.value = ""
    }

    fun saveRtcCredentials(serverUrl: String, token: String) {
        val cleanUrl = serverUrl.trim()
        val cleanToken = token.trim()
        prefs.edit()
            .putString(PREF_RTC_URL, if (cleanUrl.isEmpty()) "" else encrypt(cleanUrl))
            .putString(PREF_RTC_TOKEN, if (cleanToken.isEmpty()) "" else encrypt(cleanToken))
            .apply()
        _rtcServerUrl.value = cleanUrl
        _rtcToken.value = cleanToken
    }

    fun saveTelegramBotToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(PREF_TELEGRAM_TOKEN).apply()
            _telegramBotToken.value = ""
        } else {
            prefs.edit().putString(PREF_TELEGRAM_TOKEN, encrypt(trimmed)).apply()
            _telegramBotToken.value = trimmed
        }
    }

    fun saveGitHubToken(token: String) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(PREF_GITHUB_TOKEN).apply()
            _githubToken.value = ""
        } else {
            prefs.edit().putString(PREF_GITHUB_TOKEN, encrypt(trimmed)).apply()
            _githubToken.value = trimmed
        }
    }

    fun saveGoogleConnectorKey(key: String) {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(PREF_GOOGLE_KEY).apply()
            _googleConnectorKey.value = ""
        } else {
            prefs.edit().putString(PREF_GOOGLE_KEY, encrypt(trimmed)).apply()
            _googleConnectorKey.value = trimmed
        }
    }

    fun clearAllSecrets() {
        prefs.edit().clear().apply()
        _geminiApiKey.value = ""
        _groqKeys.value = emptyList()
        _elevenLabsKey.value = ""
        _rtcServerUrl.value = ""
        _rtcToken.value = ""
        _telegramBotToken.value = ""
        _githubToken.value = ""
        _googleConnectorKey.value = ""
    }

    fun isKeystoreReady(): Boolean {
        return try {
            getOrCreateSecretKey()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Android Keystore unavailable", e)
            false
        }
    }

    fun maskKey(key: String): String {
        if (key.isBlank()) return "Not configured"
        if (key.length <= 8) return "••••••••"
        return "${key.take(4)}••••••${key.takeLast(4)}"
    }
}
