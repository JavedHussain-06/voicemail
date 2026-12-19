package com.personal.voicemail.data

import android.content.Context
import android.provider.CallLog
import android.util.Log

/**
 * The network-registered name last seen for each number. Vivo (and some other makers) keep it in a "cnap" column
 * of the call log; phones without that column simply return nothing. A carrier's spam warning on any call from a
 * number wins over a later plain name, so the number stays marked.
 */
fun networkNames(context: Context, numbers: List<String>): Map<String, String> {
    if (numbers.isEmpty()) return emptyMap()
    val out = HashMap<String, String>()
    runCatching {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, "cnap"),
            "${CallLog.Calls.NUMBER} IN (${numbers.joinToString(",") { "?" }})", numbers.toTypedArray(),
            "${CallLog.Calls.DATE} DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(0) ?: continue
                val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val old = out[number]
                if (old == null || (CallerInfo.tag(number, old) != CallerTag.SPAM && CallerInfo.tag(number, name) == CallerTag.SPAM)) out[number] = name
            }
        }
    }.onFailure { Log.d("NetworkNames", "No network names in this call log: ${it.message}") }
    return out
}
