package com.personal.voicemail.contacts

import com.personal.voicemail.data.crypto.FieldCipher
import com.personal.voicemail.data.crypto.ContentKey
import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A deleted contact kept for 30 days so it can be restored ("Recently deleted"). */
data class TrashEntry(
    val key: String,
    val name: String,
    val deletedAt: Long,
    val accountKey: String,
    val json: JSONObject
)

/**
 * Local 30-day trash. The system contacts provider deletes contacts for good, so before deleting we keep a copy of
 * the editable fields (and photo) in a private file and can re-create the contact in its original account.
 */
object ContactTrash {
    const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
    private const val FILE = "contact_trash.json"
    private const val FIELD = "trash"
    private val lock = Any()

    private fun file(context: Context) = File(context.filesDir, FILE)

    /** The stored list as text, decrypted; null if the file is there but cannot be read. */
    private fun readText(context: Context): String? {
        val f = file(context)
        if (!f.exists()) return "[]"
        return runCatching {
            val text = f.readText()
            if (FieldCipher.isEncrypted(text)) FieldCipher.decrypt(ContentKey.get(context), text, FIELD) else text
        }.getOrNull()
    }

    private fun readAll(context: Context): MutableList<TrashEntry> {
        val text = readText(context) ?: return ArrayList()
        return runCatching {
            val arr = JSONArray(text)
            val out = ArrayList<TrashEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(TrashEntry(o.getString("key"), o.getString("name"), o.getLong("at"), o.optString("acc"), o.getJSONObject("data")))
            }
            out
        }.getOrDefault(ArrayList())
    }

    private fun writeAll(context: Context, list: List<TrashEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("key", it.key).put("name", it.name).put("at", it.deletedAt).put("acc", it.accountKey).put("data", it.json))
        }
        val text = arr.toString()
        // Deleted contacts hold names and numbers, so the list is encrypted like the messages.
        val stored = runCatching { FieldCipher.encrypt(ContentKey.get(context), text, FIELD) }.getOrDefault(text)
        runCatching { file(context).writeText(stored) }
    }

    /** Encrypts a list saved in plain text by an earlier version. */
    fun protect(context: Context) = synchronized(lock) {
        val f = file(context)
        if (f.exists() && !FieldCipher.isEncrypted(f.readText())) writeAll(context, readAll(context))
    }

    /** Entries still inside the 30 days, newest first. Expired ones are dropped. */
    fun list(context: Context): List<TrashEntry> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val all = readAll(context)
        val live = all.filter { now - it.deletedAt < RETENTION_MS }
        if (live.size != all.size) writeAll(context, live)
        live.sortedByDescending { it.deletedAt }
    }

    fun add(context: Context, entry: TrashEntry) = synchronized(lock) {
        // Set an unreadable list aside instead of writing over it.
        if (readText(context) == null) file(context).renameTo(File(context.filesDir, "$FILE.unreadable"))
        val all = readAll(context)
        all.add(entry)
        writeAll(context, all)
    }

    fun remove(context: Context, key: String) = synchronized(lock) {
        writeAll(context, readAll(context).filter { it.key != key })
    }

    fun clear(context: Context) = synchronized(lock) { writeAll(context, emptyList()) }

    fun daysLeft(entry: TrashEntry): Int {
        val left = RETENTION_MS - (System.currentTimeMillis() - entry.deletedAt)
        return (left / (24L * 60 * 60 * 1000)).toInt().coerceAtLeast(0) + if (left > 0) 1 else 0
    }

    private fun lv(list: List<LabeledValue>) = JSONArray().also { a ->
        list.forEach { a.put(JSONObject().put("t", it.type).put("l", it.label).put("v", it.value)) }
    }

    private fun readLv(a: JSONArray?): List<LabeledValue> {
        if (a == null) return emptyList()
        return (0 until a.length()).map { val o = a.getJSONObject(it); LabeledValue(o.getInt("t"), o.optString("l"), o.optString("v")) }
    }

    /** Captures everything we can re-create: name parts, all fields, photo, and the account of the first writable raw contact. */
    fun snapshot(context: Context, d: ContactDetail): TrashEntry {
        val writableRaw = d.rawContacts.firstOrNull { it.account.isWritable } ?: d.rawContacts.firstOrNull()
        val draft = writableRaw?.let { ContactsRepo.draftFromRaw(context, it.rawId) } ?: ContactDraft()
        // Fall back to the aggregated view when the raw contact had no structured fields we could read.
        if (draft.displayName().isBlank()) { draft.first = d.name }
        if (draft.phones.isEmpty()) d.phones.forEach { draft.phones.add(LabeledValue(it.type, "", it.value)) }
        if (draft.emails.isEmpty()) d.emails.forEach { draft.emails.add(LabeledValue(it.type, "", it.value)) }
        val photo = writableRaw?.let { ContactsRepo.loadRawPhoto(context, it.rawId) }
        val data = JSONObject()
            .put("prefix", draft.prefix).put("first", draft.first).put("middle", draft.middle).put("last", draft.last)
            .put("suffix", draft.suffix).put("nick", draft.nickname).put("company", draft.company).put("title", draft.title)
            .put("notes", draft.notes).put("phones", lv(draft.phones)).put("emails", lv(draft.emails))
            .put("events", lv(draft.events)).put("sites", lv(draft.websites)).put("ims", lv(draft.ims)).put("rels", lv(draft.relations))
            .put("addrs", JSONArray().also { a ->
                draft.addresses.forEach {
                    a.put(JSONObject().put("t", it.type).put("l", it.label).put("f", it.formatted).put("s", it.street)
                        .put("c", it.city).put("r", it.region).put("p", it.postcode).put("k", it.country))
                }
            })
            .put("starred", d.starred)
        if (photo != null) data.put("photo", Base64.encodeToString(photo, Base64.NO_WRAP))
        val acc = writableRaw?.account ?: AccountRef(null, null)
        return TrashEntry(d.id.toString() + "@" + System.currentTimeMillis(), d.name.ifBlank { "(No name)" }, System.currentTimeMillis(), acc.key, data)
    }

    fun toDraft(entry: TrashEntry): ContactDraft {
        val o = entry.json
        val d = ContactDraft()
        d.prefix = o.optString("prefix"); d.first = o.optString("first"); d.middle = o.optString("middle")
        d.last = o.optString("last"); d.suffix = o.optString("suffix"); d.nickname = o.optString("nick")
        d.company = o.optString("company"); d.title = o.optString("title"); d.notes = o.optString("notes")
        d.phones.addAll(readLv(o.optJSONArray("phones"))); d.emails.addAll(readLv(o.optJSONArray("emails")))
        d.events.addAll(readLv(o.optJSONArray("events"))); d.websites.addAll(readLv(o.optJSONArray("sites")))
        d.ims.addAll(readLv(o.optJSONArray("ims"))); d.relations.addAll(readLv(o.optJSONArray("rels")))
        o.optJSONArray("addrs")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                d.addresses.add(AddressValue(x.getInt("t"), x.optString("l"), x.optString("f"), x.optString("s"), x.optString("c"), x.optString("r"), x.optString("p"), x.optString("k")))
            }
        }
        o.optString("photo").takeIf { it.isNotEmpty() }?.let { d.photo = Base64.decode(it, Base64.NO_WRAP); d.photoChanged = true }
        return d
    }

    /** Re-creates the contact in its original account (or the device if that account is gone). Returns the new contact id. */
    fun restore(context: Context, entry: TrashEntry): Long? {
        val wanted = AccountRef.fromKey(entry.accountKey) ?: AccountRef(null, null)
        val available = ContactsRepo.writableAccounts(context).map { it.ref }
        val account = if (wanted in available) wanted else AccountRef(null, null)
        val id = ContactsRepo.createContact(context, toDraft(entry), account)
        if (id != null) {
            if (entry.json.optBoolean("starred")) ContactsRepo.setStarred(context, id, true)
            remove(context, entry.key)
        }
        return id
    }
}
