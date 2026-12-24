package dev.aether.core.storage.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.aether.core.storage.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AiStudioSettings(
    val apiKey: String = "",
    val modelId: String = AiStudioConfigStore.DEFAULT_MODEL,
    val syncedModels: List<String> = emptyList()
) {
    val hasApiKey: Boolean
        get() = apiKey.isNotBlank()

    fun maskedKey(): String {
        val k = apiKey.trim()
        if (k.isBlank()) return ""
        if (k.length <= 10) return "••••••••"
        return "${k.take(4)}••••${k.takeLast(4)}"
    }

    fun availableModels(): List<String> = AiStudioConfigStore.DEFAULT_MODELS
}

class AiStudioConfigStore(
    private val preferences: PreferencesStore
) {
    @Volatile
    var lastSettings: AiStudioSettings = AiStudioSettings()
        private set

    val settings: Flow<AiStudioSettings> = preferences.dataStore.data.map { prefs ->
        val rawEnc = prefs[KEY_API_KEY_ENC].orEmpty()
        val decryptedKey = if (rawEnc.isBlank()) "" else decryptKey(rawEnc)
        AiStudioSettings(
            apiKey = decryptedKey,
            modelId = DEFAULT_MODEL,
            syncedModels = emptyList()
        )
    }
        .onEach { lastSettings = it }
        .flowOn(Dispatchers.IO)

    suspend fun currentSettings(): AiStudioSettings = settings.first()

    suspend fun saveApiKey(rawKey: String) {
        val trimmed = rawKey.trim()
        preferences.dataStore.edit { prefs ->
            if (trimmed.isBlank()) {
                prefs.remove(KEY_API_KEY_ENC)
            } else {
                prefs[KEY_API_KEY_ENC] = encryptKey(trimmed)
            }
        }
    }

    suspend fun clearApiKey() {
        preferences.dataStore.edit { prefs ->
            prefs.remove(KEY_API_KEY_ENC)
            prefs.remove(KEY_SYNCED_MODELS)
        }
    }

    suspend fun saveModelId(@Suppress("UNUSED_PARAMETER") modelId: String) {
        preferences.dataStore.edit { prefs ->
            prefs[KEY_MODEL_ID] = DEFAULT_MODEL
        }
    }

    suspend fun saveSyncedModels(models: List<String>) {
        val cleaned = models
            .map { it.trim().removePrefix("models/") }
            .filter { it.isNotBlank() }
            .distinct()
            .take(24)
        preferences.dataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(KEY_SYNCED_MODELS)
            } else {
                prefs[KEY_SYNCED_MODELS] = cleaned.joinToString("\n")
            }
        }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptKey(plain: String): String {
        val plainBytes = plain.toByteArray(Charsets.UTF_8)
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(cipher.doFinal(plainBytes), Base64.NO_WRAP)
            "ks1:$ivB64:$ctB64"
        }.getOrElse {
            val rawB64 = Base64.encodeToString(plainBytes, Base64.NO_WRAP)
            "fb1:$rawB64"
        }
    }

    private fun decryptKey(stored: String): String {
        return when {
            stored.startsWith("ks1:") -> runCatching {
                val parts = stored.split(':')
                if (parts.size != 3) return ""
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val ct = Base64.decode(parts[2], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ct), Charsets.UTF_8)
            }.getOrDefault("")

            stored.startsWith("fb1:") -> runCatching {
                String(Base64.decode(stored.removePrefix("fb1:"), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")

            else -> ""
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-flash-lite-latest"
        val DEFAULT_MODELS = listOf(DEFAULT_MODEL)

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aether_ai_studio_aes_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        private val KEY_API_KEY_ENC = stringPreferencesKey("ai_studio_api_key_enc_v1")
        private val KEY_MODEL_ID = stringPreferencesKey("ai_studio_model_v1")
        private val KEY_SYNCED_MODELS = stringPreferencesKey("ai_studio_synced_models_v1")
    }
}
