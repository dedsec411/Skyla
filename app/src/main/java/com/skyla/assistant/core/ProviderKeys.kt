package com.skyla.assistant.core

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** All key operations run on a worker thread. Bind each ciphertext to its provider. */
internal object ProviderKeys {
    private const val ALIAS = "skyla.provider-keys.v1"
    private const val STORE = "AndroidKeyStore"
    private const val CIPHER = "AES/GCM/NoPadding"

    private fun master(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        val spec = KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
            init(spec)
            generateKey()
        }
    }

    fun has(sp: SharedPreferences, endpoint: String) = sp.contains("sealed_key@$endpoint")

    @Synchronized
    fun save(sp: SharedPreferences, endpoint: String, value: String): Boolean {
        val entry = "sealed_key@$endpoint"
        val edit = sp.edit().remove("ai_key@$endpoint")
        if (value.isBlank()) return edit.remove(entry).commit()
        return try {
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.ENCRYPT_MODE, master(create = true))
            cipher.updateAAD(endpoint.toByteArray())
            val bytes = cipher.doFinal(value.trim().toByteArray())
            val sealed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + "." +
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            edit.putString(entry, sealed).commit()
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun read(sp: SharedPreferences, endpoint: String): String {
        val sealed = sp.getString("sealed_key@$endpoint", null) ?: return ""
        return try {
            val iv = Base64.decode(sealed.substringBefore('.'), Base64.NO_WRAP)
            val bytes = Base64.decode(sealed.substringAfter('.'), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(CIPHER)
            cipher.init(Cipher.DECRYPT_MODE, master(create = false), GCMParameterSpec(128, iv))
            cipher.updateAAD(endpoint.toByteArray())
            cipher.doFinal(bytes).toString(Charsets.UTF_8)
        } catch (_: Exception) {
            // Restoring preferences without the device key must never enable plaintext fallback.
            ""
        }
    }

    @Synchronized
    fun migrate(sp: SharedPreferences, originalEndpoint: String) {
        for ((name, value) in sp.all) {
            if (value !is String || (name != "ai_key" && !name.startsWith("ai_key@"))) continue
            val endpoint = if (name == "ai_key") originalEndpoint else name.substringAfter('@')
            // A provider-specific entry takes precedence over an older global key.
            if (has(sp, endpoint) || (name == "ai_key" && sp.contains("ai_key@$endpoint"))) {
                sp.edit().remove(name).apply()
            } else if (save(sp, endpoint, value) && name == "ai_key") {
                sp.edit().remove(name).apply()
            }
        }
    }
}
