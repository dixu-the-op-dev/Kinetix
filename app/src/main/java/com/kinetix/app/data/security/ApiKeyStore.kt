package com.kinetix.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.kinetix.app.ai.AiProvider

/**
 * Hardware-backed Android Keystore storage for Gemini and Groq API keys.
 * Excluded from Android cloud backup via data_extraction_rules.xml.
 */
class ApiKeyStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }.getOrElse {
        // Fallback only if Keystore is unavailable on a broken emulator image
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)
    }

    fun getKey(provider: AiProvider): String {
        return prefs.getString(keyFor(provider), "").orEmpty().trim()
    }

    fun setKey(provider: AiProvider, key: String) {
        val sanitized = key.trim()
        prefs.edit().putString(keyFor(provider), sanitized).apply()
    }

    fun hasKey(provider: AiProvider): Boolean = getKey(provider).isNotEmpty()

    fun clearKey(provider: AiProvider) {
        prefs.edit().remove(keyFor(provider)).apply()
    }

    private fun keyFor(provider: AiProvider): String = when (provider) {
        AiProvider.GEMINI -> "api_key_gemini"
        AiProvider.GROQ -> "api_key_groq"
    }

    companion object {
        private const val FILE_NAME = "kinetix_secure_keys"
    }
}
