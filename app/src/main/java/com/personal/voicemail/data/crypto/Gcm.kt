package com.personal.voicemail.data.crypto

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM with a fresh random IV each time. [aad] ties the result to its place, so it cannot be moved elsewhere. */
internal object Gcm {
    const val IV_BYTES = 12
    const val TAG_BYTES = 16
    private val random = SecureRandom()

    class Sealed(val iv: ByteArray, val ciphertext: ByteArray)

    fun seal(key: SecretKey, aad: ByteArray, plaintext: ByteArray, length: Int = plaintext.size): Sealed {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, iv))
        cipher.updateAAD(aad)
        return Sealed(iv, cipher.doFinal(plaintext, 0, length))
    }

    /** Throws if the data was altered or the key or [aad] is wrong. */
    fun open(key: SecretKey, iv: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BYTES * 8, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }
}
