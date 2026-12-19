package com.personal.voicemail.util

import android.content.Context
import android.content.SharedPreferences

/**
 * The owner's choices about auto-answer. Kept in device-protected storage, so a call that arrives after a restart,
 * before the first unlock, still follows them.
 */
object CallSettings {
    val DELAY_CHOICES = listOf(10, 15, 22, 30, 45)
    const val DEFAULT_DELAY_SECONDS = 22

    private const val KEY_AUTO_ANSWER = "auto_answer"
    private const val KEY_DELAY = "auto_answer_delay_seconds"

    private fun prefs(context: Context): SharedPreferences =
        context.createDeviceProtectedStorageContext().getSharedPreferences("call_settings", Context.MODE_PRIVATE)

    fun autoAnswer(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_ANSWER, true)

    fun setAutoAnswer(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_AUTO_ANSWER, on).apply()

    fun delaySeconds(context: Context): Int = prefs(context).getInt(KEY_DELAY, DEFAULT_DELAY_SECONDS)

    fun setDelaySeconds(context: Context, seconds: Int) = prefs(context).edit().putInt(KEY_DELAY, seconds).apply()
}
