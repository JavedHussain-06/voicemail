package com.personal.voicemail.data

import com.personal.voicemail.data.crypto.FieldCipher
import javax.crypto.SecretKey

private const val NAME = "name"
private const val PHONE = "phone"
private const val TRANSCRIPT = "transcript"

/** The row as it is stored: who called and what they said are encrypted. */
internal fun VoicemailEntity.sealed(key: SecretKey) = copy(
    callerName = callerName?.let { FieldCipher.encrypt(key, it, NAME) },
    phoneNumber = FieldCipher.encrypt(key, phoneNumber, PHONE),
    transcript = FieldCipher.encrypt(key, transcript, TRANSCRIPT)
)

/** The row as the app shows it. A value that cannot be decrypted is said to be so, rather than shown as noise. */
internal fun VoicemailEntity.revealed(key: SecretKey?): VoicemailEntity {
    fun read(value: String, field: String, otherwise: String): String =
        if (!FieldCipher.isEncrypted(value)) value
        else key?.let { runCatching { FieldCipher.decrypt(it, value, field) }.getOrNull() } ?: otherwise

    return copy(
        callerName = callerName?.let { read(it, NAME, "") }?.takeIf { it.isNotEmpty() },
        phoneNumber = read(phoneNumber, PHONE, "Unknown"),
        transcript = read(transcript, TRANSCRIPT, "(This message's text can't be read)")
    )
}

internal fun sealedTranscript(key: SecretKey, transcript: String) = FieldCipher.encrypt(key, transcript, TRANSCRIPT)
