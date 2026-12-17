package com.personal.voicemail.ui

import android.content.Context
import org.json.JSONObject
import java.io.File

/** Saves short notes written during a call to files/call_notes.jsonl (one JSON object per line). */
object CallNotes {
    fun save(context: Context, number: String, name: String?, text: String) {
        val line = JSONObject()
            .put("time", System.currentTimeMillis())
            .put("number", number)
            .put("name", name ?: "")
            .put("note", text)
            .toString()
        File(context.filesDir, "call_notes.jsonl").appendText(line + "\n")
    }
}
