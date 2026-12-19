package com.personal.voicemail.contacts

import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.util.Base64

/** Small vCard 2.1/3.0/4.0 reader: names, phones, emails, addresses, company, title, note, URL, birthday, nickname, photo. */
object VCardParser {
    fun parse(text: String): List<ContactDraft> {
        val lines = ArrayList<String>()
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { raw ->
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && lines.isNotEmpty()) lines[lines.size - 1] = lines.last() + raw.substring(1)
            else lines.add(raw)
        }
        // Quoted-printable soft breaks
        val joined = ArrayList<String>()
        var carry = ""
        for (l in lines) {
            val cur = carry + l
            if (cur.endsWith("=") && cur.contains("QUOTED-PRINTABLE", true)) { carry = cur.dropLast(1); continue }
            carry = ""; joined.add(cur)
        }
        val out = ArrayList<ContactDraft>()
        var d: ContactDraft? = null
        for (line in joined) {
            if (line.equals("BEGIN:VCARD", true)) { d = ContactDraft(); continue }
            if (line.equals("END:VCARD", true)) { d?.let { out.add(finish(it)) }; d = null; continue }
            val card = d ?: continue
            val colon = line.indexOf(':')
            if (colon <= 0) continue
            val head = line.substring(0, colon).split(';')
            val key = head[0].substringAfterLast('.').uppercase()
            val params = head.drop(1).map { it.uppercase() }
            var value = line.substring(colon + 1)
            if (params.any { it.contains("QUOTED-PRINTABLE") }) value = decodeQp(value)
            val types = params.flatMap { p -> p.removePrefix("TYPE=").split(',') }
            fun parts() = splitEscaped(value)
            when (key) {
                "N" -> { val p = parts(); card.last = p.getOrElse(0) { "" }; card.first = p.getOrElse(1) { "" }; card.middle = p.getOrElse(2) { "" }; card.prefix = p.getOrElse(3) { "" }; card.suffix = p.getOrElse(4) { "" } }
                "FN" -> if (card.first.isEmpty() && card.last.isEmpty()) card.first = unescape(value)
                "NICKNAME" -> card.nickname = unescape(value)
                "TEL" -> card.phones.add(LabeledValue(phoneType(types), "", unescape(value).removePrefix("tel:")))
                "EMAIL" -> card.emails.add(LabeledValue(if (types.any { it == "WORK" }) Email.TYPE_WORK else if (types.any { it == "HOME" }) Email.TYPE_HOME else Email.TYPE_OTHER, "", unescape(value)))
                "ORG" -> card.company = parts().firstOrNull().orEmpty()
                "TITLE" -> card.title = unescape(value)
                "NOTE" -> card.notes = unescape(value)
                "URL" -> card.websites.add(LabeledValue(1, "", unescape(value)))
                "BDAY" -> card.events.add(LabeledValue(Event.TYPE_BIRTHDAY, "", unescape(value)))
                "ADR" -> { val p = parts(); card.addresses.add(AddressValue(if (types.any { it == "WORK" }) StructuredPostal.TYPE_WORK else StructuredPostal.TYPE_HOME, "", "", p.getOrElse(2) { "" }, p.getOrElse(3) { "" }, p.getOrElse(4) { "" }, p.getOrElse(5) { "" }, p.getOrElse(6) { "" })) }
                "PHOTO" -> if (params.any { it.contains("BASE64") || it.startsWith("ENCODING=B") } || !value.startsWith("http")) {
                    runCatching { card.photo = Base64.decode(value.substringAfter("base64,", value).trim(), Base64.DEFAULT); card.photoChanged = true }
                }
            }
        }
        return out
    }

    private fun finish(d: ContactDraft): ContactDraft = d

    private fun phoneType(types: List<String>): Int = when {
        types.any { it == "CELL" || it == "MOBILE" } -> Phone.TYPE_MOBILE
        types.any { it == "FAX" } && types.any { it == "WORK" } -> Phone.TYPE_FAX_WORK
        types.any { it == "FAX" } -> Phone.TYPE_FAX_HOME
        types.any { it == "WORK" } -> Phone.TYPE_WORK
        types.any { it == "HOME" } -> Phone.TYPE_HOME
        types.any { it == "PAGER" } -> Phone.TYPE_PAGER
        else -> Phone.TYPE_OTHER
    }

    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun splitEscaped(s: String): List<String> {
        val out = ArrayList<String>(); val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { sb.append(c).append(s[i + 1]); i += 2; continue }
            if (c == ';') { out.add(unescape(sb.toString())); sb.clear() } else sb.append(c)
            i++
        }
        out.add(unescape(sb.toString()))
        return out
    }

    private fun decodeQp(s: String): String {
        val bytes = java.io.ByteArrayOutputStream(); var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '=' && i + 2 < s.length + 0 && i + 2 <= s.length - 1 + 0) {
                val h = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (h != null) { bytes.write(h); i += 3; continue }
            }
            bytes.write(c.code); i++
        }
        return bytes.toString("UTF-8")
    }
}
