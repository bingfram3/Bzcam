package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts user-supplied third-party AI API keys using an Android Keystore AES-256-GCM key.
 * Keys are never written in plaintext, never logged, and never included in preset exports.
 */
class SecureKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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

    fun saveSecret(keyName: String, value: String) {
        if (value.isBlank()) {
            prefs.edit().remove(keyName).remove("${keyName}_iv").apply()
            return
        }
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            prefs.edit()
                .putString(keyName, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .putString("${keyName}_iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt secret for $keyName", e)
        }
    }

    fun readSecret(keyName: String): String {
        val encB64 = prefs.getString(keyName, null) ?: return ""
        val ivB64 = prefs.getString("${keyName}_iv", null) ?: return ""
        return try {
            val encrypted = Base64.decode(encB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt secret for $keyName", e)
            ""
        }
    }

    fun hasSecret(keyName: String): Boolean = prefs.contains(keyName)

    fun saveString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    fun readString(key: String, default: String = ""): String =
        prefs.getString(key, default) ?: default

    fun saveBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun readBoolean(key: String, default: Boolean = false): Boolean =
        prefs.getBoolean(key, default)

    companion object {
        private const val TAG = "SecureKeyStore"
        private const val PREFS_NAME = "optik_studio_secure_config"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "optik_studio_ai_key_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
