package com.personal.voicemail.data.crypto

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The key that protects saved messages. A random AES-256 data key does the work; it is stored only after being
 * encrypted by a key that lives in the Android Keystore and cannot leave this phone. Neither key is backed up, so
 * uninstalling the app makes the messages unreadable, just as it removes them.
 */
object ContentKey {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "voicemail_wrapping_key_v1"
    private const val PREFS = "content_key"
    private const val WRAPPED = "wrapped_data_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12

    @Volatile
    private var cached: SecretKey? = null

    fun get(context: Context): SecretKey = cached ?: synchronized(this) {
        cached ?: load(context.applicationContext).also { cached = it }
    }

    private fun load(context: Context): SecretKey {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(WRAPPED, null)
        // A data key is only ever made when none is stored: replacing one would orphan every saved message.
        val raw = if (stored != null) unwrap(Base64.getDecoder().decode(stored)) else ByteArray(32).also { fresh ->
            SecureRandom().nextBytes(fresh)
            val saved = prefs.edit().putString(WRAPPED, Base64.getEncoder().encodeToString(wrap(fresh))).commit()
            check(saved) { "Could not store the message key" }
        }
        return SecretKeySpec(raw, "AES")
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build() // no unlock requirement: calls are answered and saved while the screen is locked
        )
        return generator.generateKey()
    }

    private fun wrap(raw: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        return cipher.iv + cipher.doFinal(raw)
    }

    private fun unwrap(wrapped: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, wrapped, 0, IV_BYTES))
        return cipher.doFinal(wrapped, IV_BYTES, wrapped.size - IV_BYTES)
    }
}
