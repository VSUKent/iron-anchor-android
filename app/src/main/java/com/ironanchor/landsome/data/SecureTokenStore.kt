package com.ironanchor.landsome.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class AuthTokens(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresAtEpochSec: Long? = null,
) {
    fun hasAnyToken(): Boolean = !accessToken.isNullOrBlank() || !refreshToken.isNullOrBlank()
}

interface TokenVault {
    fun loadTokens(userUuid: String): AuthTokens
    fun saveTokens(userUuid: String, tokens: AuthTokens)
    fun clearTokens(userUuid: String)
    fun clearAll()
}

class InMemoryTokenVault : TokenVault {
    private val store = LinkedHashMap<String, AuthTokens>()

    override fun loadTokens(userUuid: String): AuthTokens = store[userUuid] ?: AuthTokens()

    override fun saveTokens(userUuid: String, tokens: AuthTokens) {
        if (tokens.hasAnyToken()) {
            store[userUuid] = tokens
        } else {
            store.remove(userUuid)
        }
    }

    override fun clearTokens(userUuid: String) {
        store.remove(userUuid)
    }

    override fun clearAll() {
        store.clear()
    }
}

/**
 * Encrypts Supabase access and refresh tokens at rest using an Android Keystore
 * AES-256-GCM key, stored in a backup-excluded SharedPreferences file.
 */
class AndroidKeystoreTokenVault(context: Context) : TokenVault {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun loadTokens(userUuid: String): AuthTokens {
        val encoded = prefs.getString(keyFor(userUuid), null) ?: return AuthTokens()
        return runCatching {
            val decrypted = decrypt(encoded) ?: return AuthTokens()
            val obj = JSONObject(decrypted)
            val access = obj.optString("accessToken").takeIf(String::isNotBlank)
            val refresh = obj.optString("refreshToken").takeIf(String::isNotBlank)
            val expires = if (obj.has("expiresAtEpochSec") && !obj.isNull("expiresAtEpochSec")) {
                obj.optLong("expiresAtEpochSec", 0L).takeIf { it > 0L }
            } else {
                null
            }
            AuthTokens(accessToken = access, refreshToken = refresh, expiresAtEpochSec = expires)
        }.getOrDefault(AuthTokens())
    }

    override fun saveTokens(userUuid: String, tokens: AuthTokens) {
        if (!tokens.hasAnyToken()) {
            clearTokens(userUuid)
            return
        }
        val payload = JSONObject()
            .put("accessToken", tokens.accessToken ?: JSONObject.NULL)
            .put("refreshToken", tokens.refreshToken ?: JSONObject.NULL)
            .put("expiresAtEpochSec", tokens.expiresAtEpochSec ?: JSONObject.NULL)
            .toString()
        val encrypted = runCatching { encrypt(payload) }.getOrNull() ?: return
        prefs.edit().putString(keyFor(userUuid), encrypted).apply()
    }

    override fun clearTokens(userUuid: String) {
        prefs.edit().remove(keyFor(userUuid)).apply()
    }

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun keyFor(userUuid: String): String = "tok_$userUuid"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 2) return null
        val ivLength = combined[0].toInt() and 0xFF
        if (combined.size <= 1 + ivLength) return null
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "landsome_auth_token_aes_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val PREFS_NAME = "landsome_secure_tokens"
    }
}
