package com.personal.voicemail.data

import android.content.Context

/** The numbers the owner has reported as spam, or cleared as "not spam". Kept on this phone only. */
object SpamMarks {
    private const val PREFS = "spam_marks"

    /** The last ten digits, so +91 98765 43210 and 9876543210 count as one number. */
    private fun key(number: String) = number.filter { it.isDigit() }.takeLast(10)

    /** True if reported, false if cleared, null if the owner has not said. */
    fun get(context: Context, number: String): Boolean? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val k = key(number)
        return if (k.isNotEmpty() && prefs.contains(k)) prefs.getBoolean(k, false) else null
    }

    fun set(context: Context, number: String, spam: Boolean) {
        val k = key(number)
        if (k.isNotEmpty()) context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(k, spam).apply()
    }
}
