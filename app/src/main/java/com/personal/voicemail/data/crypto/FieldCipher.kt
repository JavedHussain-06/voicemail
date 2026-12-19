package com.personal.voicemail.data.crypto

import java.util.Base64
import javax.crypto.SecretKey

/** Encrypts one text value. Values without the marker are older plain text and are returned as they are. */
object FieldCipher {
    private const val PREFIX = "enc1:"

    fun isEncrypted(value: String) = value.startsWith(PREFIX)

    fun encrypt(key: SecretKey, value: String, field: String): String {
        if (value.isEmpty() || isEncrypted(value)) return value
        val sealed = Gcm.seal(key, field.toByteArray(), value.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.getEncoder().encodeToString(sealed.iv + sealed.ciphertext)
    }

    fun decrypt(key: SecretKey, value: String, field: String): String {
        if (!isEncrypted(value)) return value
        val bytes = Base64.getDecoder().decode(value.substring(PREFIX.length))
        val iv = bytes.copyOfRange(0, Gcm.IV_BYTES)
        return Gcm.open(key, iv, field.toByteArray(), bytes.copyOfRange(Gcm.IV_BYTES, bytes.size)).toString(Charsets.UTF_8)
    }
}
