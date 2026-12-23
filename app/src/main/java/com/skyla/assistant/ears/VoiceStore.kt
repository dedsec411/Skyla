package com.skyla.assistant.ears

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.skyla.assistant.core.Prefs
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Worker thread only. An unreadable enrolled profile must never turn filtering off. */
internal object VoiceStore {
    private const val ALIAS = "skyla.owner.campplus.v1"
    private const val STORE = "AndroidKeyStore"
    private const val MODE = "AES/GCM/NoPadding"

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun save(profile: SpeakerProfile, bluetooth: Boolean = false): Boolean {
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.ENCRYPT_MODE, key(!bluetooth))
        if (bluetooth) cipher.updateAAD("skyla.bluetooth.v1".toByteArray())
        val raw = profile.encode()
        return try {
            check(cipher.iv.size == 12)
            val encrypted = cipher.iv + cipher.doFinal(raw)
            Prefs.storeVoice(Base64.encodeToString(encrypted, Base64.NO_WRAP), bluetooth)
        } finally {
            raw.fill(0)
        }
    }

    fun read(sealed: String, bluetooth: Boolean = false): SpeakerProfile {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        require(bytes.size in 32..4124)
        val cipher = Cipher.getInstance(MODE)
        cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 0, 12))
        if (bluetooth) cipher.updateAAD("skyla.bluetooth.v1".toByteArray())
        val raw = cipher.doFinal(bytes, 12, bytes.size - 12)
        return try {
            checkNotNull(SpeakerProfile.decode(raw))
        } finally {
            raw.fill(0)
        }
    }

    fun forget(bluetooth: Boolean = false) = Prefs.storeVoice(null, bluetooth)
}
