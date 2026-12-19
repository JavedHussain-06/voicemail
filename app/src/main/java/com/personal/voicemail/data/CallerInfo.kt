package com.personal.voicemail.data

/** What an unsaved caller looks like. Shown as a small tag on the call screen and in Recents. */
enum class CallerTag(val label: String) {
    SPAM("Spam"),
    PROMOTION("Promotional"),
    SERVICE("Bank / Govt")
}

/**
 * Judges a caller from what the phone already has: the network-registered name (where carriers such as Jio
 * write their spam warning), India's reserved number series, and caller-ID verification. Nothing leaves the phone.
 */
object CallerInfo {
    private val spamWords = Regex("\\b(spam|scam|fraud)", RegexOption.IGNORE_CASE)
    private val promoWords = Regex("\\b(telemarket|promotion|advertis)", RegexOption.IGNORE_CASE)

    /** A carrier warning such as "⛔ Spam Alert From Jio", alone or in brackets before the real name. */
    private val warning = Regex("\\(?\\s*⛔?\\s*(suspected\\s+)?(spam|scam|fraud)(\\s+(alert|caller|call|likely))?(\\s+from\\s+\\w+)?\\s*\\)?", RegexOption.IGNORE_CASE)

    /** The registered name without any carrier warning, or null when there is no real name in it. */
    fun cleanName(raw: String?, number: String): String? {
        val name = raw?.replace(warning, " ")?.replace("⛔", " ")?.trim()?.replace(Regex("\\s+"), " ")
        if (name.isNullOrBlank() || name.equals("null", ignoreCase = true)) return null
        // Some networks send the number itself as the name.
        if (name.none { it.isLetter() }) return null
        return name.takeUnless { it.filter(Char::isDigit) == number.filter(Char::isDigit) && it.any(Char::isDigit) }
    }

    /**
     * Only meant for numbers that are not saved contacts. [reported] is the owner's own say: true marks the number
     * as spam, false clears a spam warning, and it always wins over the carrier's.
     */
    fun tag(number: String, networkName: String?, verificationFailed: Boolean = false, reported: Boolean? = null): CallerTag? {
        val raw = networkName.orEmpty()
        val national = nationalIndian(number)
        return when {
            reported == true -> CallerTag.SPAM
            reported == null && (spamWords.containsMatchIn(raw) || verificationFailed) -> CallerTag.SPAM
            national?.startsWith("140") == true || promoWords.containsMatchIn(raw) -> CallerTag.PROMOTION
            national?.startsWith("160") == true -> CallerTag.SERVICE
            else -> null
        }
    }

    /** The ten digits of an Indian number, or null for foreign numbers, short codes and landlines typed with 0. */
    private fun nationalIndian(number: String): String? {
        val compact = number.filter { it.isDigit() || it == '+' }
        val rest = when {
            compact.startsWith("+91") -> compact.drop(3)
            compact.startsWith("+") -> return null
            else -> compact
        }
        return rest.takeIf { it.length == 10 }
    }
}
