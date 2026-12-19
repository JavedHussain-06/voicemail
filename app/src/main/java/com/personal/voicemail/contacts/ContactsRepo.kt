package com.personal.voicemail.contacts

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.telephony.SubscriptionManager

/** Where a raw contact lives: Google account, device only ("Phone"), a SIM, or an app such as WhatsApp. */
data class AccountRef(val name: String?, val type: String?) {
    val isPhone: Boolean get() = name == null && type == null
    val isGoogle: Boolean get() = type == "com.google"
    val isSim: Boolean get() = type != null && (type.contains("SIM", ignoreCase = true))
    /** Only Google, device-only and SIM accounts can have contacts created or edited by a dialer. */
    val isWritable: Boolean get() = isPhone || isGoogle || isSim
    val key: String get() = (type ?: "") + "|" + (name ?: "")

    fun title(context: Context): String = when {
        isPhone -> "Phone"
        isGoogle -> name ?: "Google"
        isSim -> simLabel(context)
        type == "com.whatsapp" -> "WhatsApp"
        type == "com.whatsapp.w4b" -> "WhatsApp Business"
        type == "org.telegram.messenger" -> "Telegram"
        type == "com.google.android.apps.tachyon" -> "Google Meet"
        else -> name ?: type ?: "Other"
    }

    fun kindLabel(): String = when {
        isPhone -> "Device only"
        isGoogle -> "Google"
        isSim -> "SIM"
        else -> "App account"
    }

    private fun simLabel(context: Context): String {
        val subId = name?.filter { it.isDigit() }?.toIntOrNull()
        val slot = runCatching {
            if (subId == null) null else
                context.getSystemService(SubscriptionManager::class.java).getActiveSubscriptionInfo(subId)?.simSlotIndex
        }.getOrNull()
        return if (slot != null) "SIM ${slot + 1}" else "SIM (${name ?: "USIM"})"
    }

    companion object {
        fun fromKey(key: String?): AccountRef? {
            if (key == null) return null
            val parts = key.split("|", limit = 2)
            if (parts.size < 2) return null
            return AccountRef(parts[1].ifEmpty { null }, parts[0].ifEmpty { null })
        }
    }
}

data class AccountInfo(val ref: AccountRef, val count: Int)

data class ContactRow(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val starred: Boolean,
    val photoThumb: String?,
    val accounts: List<AccountRef>,
    val numbers: List<String>,
    val company: String?,
    val sortKey: String
) {
    val firstNumber: String get() = numbers.firstOrNull().orEmpty()
}

data class LabeledValue(val type: Int, val label: String, val value: String, val rawId: Long = 0L, val isPrimary: Boolean = false)
data class AddressValue(val type: Int, val label: String, val formatted: String, val street: String, val city: String, val region: String, val postcode: String, val country: String)
data class GroupRef(val id: Long, val title: String, val account: AccountRef)
data class RawInfo(val rawId: Long, val account: AccountRef)

data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val prefix: String, val first: String, val middle: String, val last: String, val suffix: String,
    val nickname: String,
    val starred: Boolean,
    val ringtone: String?,
    val sendToVoicemail: Boolean,
    val photoUri: String?,
    val rawContacts: List<RawInfo>,
    val phones: List<LabeledValue>,
    val emails: List<LabeledValue>,
    val addresses: List<AddressValue>,
    val company: String,
    val title: String,
    val events: List<LabeledValue>,
    val websites: List<LabeledValue>,
    val ims: List<LabeledValue>,
    val relations: List<LabeledValue>,
    val notes: String,
    val groups: List<GroupRef>
)

/** The editable form. Used for new contacts and for editing one raw contact. */
class ContactDraft {
    var prefix = ""; var first = ""; var middle = ""; var last = ""; var suffix = ""; var nickname = ""
    var company = ""; var title = ""; var notes = ""
    val phones = ArrayList<LabeledValue>()
    val emails = ArrayList<LabeledValue>()
    val addresses = ArrayList<AddressValue>()
    val events = ArrayList<LabeledValue>()
    val websites = ArrayList<LabeledValue>()
    val ims = ArrayList<LabeledValue>()
    val relations = ArrayList<LabeledValue>()
    var photo: ByteArray? = null
    var photoChanged = false
    fun displayName(): String = listOf(prefix, first, middle, last, suffix).filter { it.isNotBlank() }.joinToString(" ").trim()
}

/**
 * WhatsApp, Telegram and the like keep their own copy of a person, and Android does not always join it to the
 * real contact. For display, such a copy is folded into the contact that has the same number, or, when the copy
 * has no number at all, into the contact with exactly the same name.
 */
fun foldAppCopies(rows: List<ContactRow>): List<ContactRow> {
    fun numberKeys(r: ContactRow) = r.numbers.map { n -> n.filter { it.isDigit() }.takeLast(10) }.filter { it.length >= 7 }
    fun appOnly(r: ContactRow) = r.accounts.isNotEmpty() && r.accounts.none { it.isWritable }

    val kept = LinkedHashMap<Long, ContactRow>()
    val byNumber = HashMap<String, MutableList<Long>>()
    val byName = HashMap<String, Long>()
    fun keep(r: ContactRow) {
        kept[r.id] = r
        r.name.trim().lowercase().takeIf { it.isNotEmpty() }?.let { byName.putIfAbsent(it, r.id) }
        numberKeys(r).forEach { byNumber.getOrPut(it) { ArrayList() }.add(r.id) }
    }
    rows.filterNot(::appOnly).forEach(::keep)
    rows.filter(::appOnly).forEach { copy ->
        val sameNumber = numberKeys(copy).flatMap { byNumber[it].orEmpty() }.mapNotNull { kept[it] }
        val host = sameNumber.firstOrNull { it.name.equals(copy.name, ignoreCase = true) } ?: sameNumber.firstOrNull()
            ?: if (numberKeys(copy).isEmpty()) byName[copy.name.trim().lowercase()]?.let { kept[it] } else null
        if (host == null) keep(copy)
        else kept[host.id] = host.copy(
            accounts = (host.accounts + copy.accounts).distinct(),
            starred = host.starred || copy.starred,
            photoThumb = host.photoThumb ?: copy.photoThumb
        )
    }
    return rows.mapNotNull { kept[it.id] }
}

object ContactsRepo {

    private val EDITABLE_MIMES = listOf(
        StructuredName.CONTENT_ITEM_TYPE, Nickname.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE,
        StructuredPostal.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE,
        Website.CONTENT_ITEM_TYPE, Im.CONTENT_ITEM_TYPE, Relation.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE
    )

    // ---------------------------------------------------------------- accounts

    /** Accounts the provider knows about, with how many contacts each holds (like the stock "Display by account"). */
    fun loadAccounts(context: Context): List<AccountInfo> {
        val counts = HashMap<String, Int>()
        runCatching {
            context.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts.DELETED}=0", null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val k = AccountRef(c.getString(0), c.getString(1)).key
                    counts[k] = (counts[k] ?: 0) + 1
                }
            }
        }
        val refs = LinkedHashMap<String, AccountRef>()
        refs[AccountRef(null, null).key] = AccountRef(null, null)
        runCatching {
            context.contentResolver.query(
                ContactsContract.Settings.CONTENT_URI,
                arrayOf(ContactsContract.Settings.ACCOUNT_NAME, ContactsContract.Settings.ACCOUNT_TYPE), null, null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val ref = AccountRef(c.getString(0), c.getString(1))
                    refs[ref.key] = ref
                }
            }
        }
        counts.keys.forEach { k -> AccountRef.fromKey(k)?.let { refs.putIfAbsent(k, it) } }
        return refs.values
            .map { AccountInfo(it, counts[it.key] ?: 0) }
            .sortedWith(compareBy({ !it.ref.isWritable }, { !it.ref.isGoogle && !it.ref.isPhone }, { it.ref.name ?: "" }))
    }

    fun writableAccounts(context: Context): List<AccountInfo> = loadAccounts(context).filter { it.ref.isWritable }

    // ---------------------------------------------------------------- list

    fun loadList(context: Context, sortByLast: Boolean): List<ContactRow> {
        val cr = context.contentResolver
        val accountsByContact = HashMap<Long, MutableList<AccountRef>>()
        runCatching {
            cr.query(
                RawContacts.CONTENT_URI,
                arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts.DELETED}=0", null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val list = accountsByContact.getOrPut(c.getLong(0)) { ArrayList() }
                    val ref = AccountRef(c.getString(1), c.getString(2))
                    if (ref !in list) list.add(ref)
                }
            }
        }
        val numbersByContact = HashMap<Long, MutableList<String>>()
        runCatching {
            cr.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(1)?.trim().orEmpty()
                    if (n.isEmpty()) continue
                    val list = numbersByContact.getOrPut(c.getLong(0)) { ArrayList() }
                    if (list.none { it.filter(Char::isDigit) == n.filter(Char::isDigit) }) list.add(n)
                }
            }
        }
        val companyByContact = HashMap<Long, String>()
        runCatching {
            cr.query(
                Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Organization.COMPANY),
                "${Data.MIMETYPE}=?", arrayOf(Organization.CONTENT_ITEM_TYPE), null
            )?.use { c ->
                while (c.moveToNext()) {
                    val co = c.getString(1)?.trim().orEmpty()
                    if (co.isNotEmpty()) companyByContact.putIfAbsent(c.getLong(0), co)
                }
            }
        }
        val out = ArrayList<ContactRow>()
        val nameCol = if (sortByLast) ContactsContract.Contacts.DISPLAY_NAME_ALTERNATIVE else ContactsContract.Contacts.DISPLAY_NAME_PRIMARY
        val sortCol = if (sortByLast) ContactsContract.Contacts.SORT_KEY_ALTERNATIVE else ContactsContract.Contacts.SORT_KEY_PRIMARY
        runCatching {
            cr.query(
                ContactsContract.Contacts.CONTENT_URI,
                arrayOf(
                    ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, nameCol,
                    ContactsContract.Contacts.STARRED, ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, sortCol
                ),
                null, null, "$sortCol COLLATE NOCASE ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val numbers = numbersByContact[id].orEmpty()
                    val name = c.getString(2)?.trim().orEmpty().ifEmpty { numbers.firstOrNull().orEmpty() }
                    out.add(
                        ContactRow(
                            id = id, lookupKey = c.getString(1).orEmpty(), name = name, starred = c.getInt(3) == 1,
                            photoThumb = c.getString(4), accounts = accountsByContact[id].orEmpty(), numbers = numbers,
                            company = companyByContact[id], sortKey = c.getString(5).orEmpty()
                        )
                    )
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- detail

    data class Person(val id: Long, val name: String)

    /** The contact a number belongs to, or null if it is not saved. */
    fun personByNumber(context: Context, number: String): Person? = runCatching {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(1)?.takeIf { it.isNotBlank() }?.let { Person(c.getLong(0), it) } else null
        }
    }.getOrNull()

    fun findContactIdByNumber(context: Context, number: String): Long? = runCatching {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }
    }.getOrNull()

    fun loadDetail(context: Context, contactId: Long): ContactDetail? {
        val cr = context.contentResolver
        var lookup = ""; var display = ""; var starred = false; var ringtone: String? = null
        var toVoicemail = false; var photo: String? = null
        val found = runCatching {
            cr.query(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
                arrayOf(
                    ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                    ContactsContract.Contacts.STARRED, ContactsContract.Contacts.CUSTOM_RINGTONE,
                    ContactsContract.Contacts.SEND_TO_VOICEMAIL, ContactsContract.Contacts.PHOTO_URI
                ), null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    lookup = c.getString(0).orEmpty(); display = c.getString(1).orEmpty(); starred = c.getInt(2) == 1
                    ringtone = c.getString(3); toVoicemail = c.getInt(4) == 1; photo = c.getString(5); true
                } else false
            }
        }.getOrNull() ?: false
        if (!found) return null

        val raws = ArrayList<RawInfo>()
        runCatching {
            cr.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(contactId.toString()), null
            )?.use { c -> while (c.moveToNext()) raws.add(RawInfo(c.getLong(0), AccountRef(c.getString(1), c.getString(2)))) }
        }

        var prefix = ""; var first = ""; var middle = ""; var last = ""; var suffix = ""; var nick = ""
        var company = ""; var title = ""; var notes = ""
        val phones = ArrayList<LabeledValue>(); val emails = ArrayList<LabeledValue>(); val events = ArrayList<LabeledValue>()
        val websites = ArrayList<LabeledValue>(); val ims = ArrayList<LabeledValue>(); val relations = ArrayList<LabeledValue>()
        val addresses = ArrayList<AddressValue>()
        val groupIds = ArrayList<Long>()
        val res = context.resources
        runCatching {
            cr.query(Data.CONTENT_URI, null, "${Data.CONTACT_ID}=?", arrayOf(contactId.toString()), null)?.use { c ->
                val iMime = c.getColumnIndex(Data.MIMETYPE); val iRaw = c.getColumnIndex(Data.RAW_CONTACT_ID)
                val iSuper = c.getColumnIndex(Data.IS_SUPER_PRIMARY)
                fun s(i: Int) = c.getString(c.getColumnIndex("data$i")).orEmpty()
                fun n(i: Int) = c.getInt(c.getColumnIndex("data$i"))
                while (c.moveToNext()) {
                    val raw = c.getLong(iRaw); val sup = iSuper >= 0 && c.getInt(iSuper) != 0
                    when (c.getString(iMime)) {
                        StructuredName.CONTENT_ITEM_TYPE -> if (first.isEmpty() && last.isEmpty() && middle.isEmpty()) {
                            prefix = c.getString(c.getColumnIndex(StructuredName.PREFIX)).orEmpty()
                            first = c.getString(c.getColumnIndex(StructuredName.GIVEN_NAME)).orEmpty()
                            middle = c.getString(c.getColumnIndex(StructuredName.MIDDLE_NAME)).orEmpty()
                            last = c.getString(c.getColumnIndex(StructuredName.FAMILY_NAME)).orEmpty()
                            suffix = c.getString(c.getColumnIndex(StructuredName.SUFFIX)).orEmpty()
                        }
                        Nickname.CONTENT_ITEM_TYPE -> if (nick.isEmpty()) nick = s(1)
                        Phone.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank())
                            phones.add(LabeledValue(n(2), Phone.getTypeLabel(res, n(2), s(3)).toString(), s(1), raw, sup))
                        Email.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank())
                            emails.add(LabeledValue(n(2), Email.getTypeLabel(res, n(2), s(3)).toString(), s(1), raw, sup))
                        StructuredPostal.CONTENT_ITEM_TYPE -> addresses.add(
                            AddressValue(
                                n(2), StructuredPostal.getTypeLabel(res, n(2), s(3)).toString(), s(1),
                                c.getString(c.getColumnIndex(StructuredPostal.STREET)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.CITY)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.REGION)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.POSTCODE)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.COUNTRY)).orEmpty()
                            )
                        )
                        Organization.CONTENT_ITEM_TYPE -> if (company.isEmpty()) { company = s(1); title = s(4) }
                        Event.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank())
                            events.add(LabeledValue(n(2), Event.getTypeLabel(res, n(2), s(3)).toString(), s(1), raw))
                        Website.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank()) websites.add(LabeledValue(n(2), "Website", s(1), raw))
                        Im.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank())
                            ims.add(LabeledValue(n(5), Im.getProtocolLabel(res, n(5), s(6)).toString(), s(1), raw))
                        Relation.CONTENT_ITEM_TYPE -> if (s(1).isNotBlank())
                            relations.add(LabeledValue(n(2), Relation.getTypeLabel(res, n(2), s(3)).toString(), s(1), raw))
                        Note.CONTENT_ITEM_TYPE -> if (notes.isEmpty()) notes = s(1)
                        GroupMembership.CONTENT_ITEM_TYPE -> groupIds.add(c.getLong(c.getColumnIndex(GroupMembership.GROUP_ROW_ID)))
                    }
                }
            }
        }
        val allGroups = loadGroups(context)
        val groups = groupIds.distinct().mapNotNull { gid -> allGroups.firstOrNull { it.id == gid }?.let { GroupRef(it.id, it.title, it.account) } }
        return ContactDetail(
            id = contactId, lookupKey = lookup, name = display,
            prefix = prefix, first = first, middle = middle, last = last, suffix = suffix, nickname = nick,
            starred = starred, ringtone = ringtone, sendToVoicemail = toVoicemail, photoUri = photo,
            rawContacts = raws, phones = dedupe(phones) { it.value.filter(Char::isDigit).takeLast(10).ifEmpty { it.value } }, emails = dedupe(emails) { it.value.trim().lowercase() },
            addresses = addresses.distinctBy { it.formatted.ifBlank { it.street + it.city }.lowercase() }, company = company, title = title,
            events = dedupe(events) { it.value }, websites = dedupe(websites) { it.value.lowercase() }, ims = dedupe(ims) { it.value.lowercase() },
            relations = dedupe(relations) { it.value.lowercase() }, notes = notes, groups = groups
        )
    }

    /** The same number is often saved in several accounts (Google + WhatsApp). Keep one row, preferring the default one. */
    private fun dedupe(list: List<LabeledValue>, key: (LabeledValue) -> String): List<LabeledValue> =
        list.groupBy(key).values.map { g -> g.firstOrNull { it.isPrimary } ?: g.first() }

    // ---------------------------------------------------------------- simple flags

    fun setStarred(context: Context, id: Long, starred: Boolean) = updateContact(context, id, ContactsContract.Contacts.STARRED, if (starred) 1 else 0)
    fun setSendToVoicemail(context: Context, id: Long, on: Boolean) = updateContact(context, id, ContactsContract.Contacts.SEND_TO_VOICEMAIL, if (on) 1 else 0)
    fun setRingtone(context: Context, id: Long, ringtoneUri: String?) {
        val v = ContentValues().apply { put(ContactsContract.Contacts.CUSTOM_RINGTONE, ringtoneUri) }
        runCatching { context.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), v, null, null) }
    }

    private fun updateContact(context: Context, id: Long, column: String, value: Int) {
        val v = ContentValues().apply { put(column, value) }
        runCatching { context.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), v, null, null) }
    }

    /** Makes one phone number or email the default for the contact (the stock "Set default"). */
    fun setDefaultData(context: Context, mime: String, value: String, contactId: Long) {
        runCatching {
            val cr = context.contentResolver
            val ids = ArrayList<Pair<Long, String>>()
            cr.query(
                Data.CONTENT_URI, arrayOf(Data._ID, Data.DATA1), "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
                arrayOf(contactId.toString(), mime), null
            )?.use { c -> while (c.moveToNext()) ids.add(c.getLong(0) to c.getString(1).orEmpty()) }
            ids.forEach { (rowId, v) ->
                val cv = ContentValues().apply {
                    put(Data.IS_SUPER_PRIMARY, if (v == value) 1 else 0)
                    put(Data.IS_PRIMARY, if (v == value) 1 else 0)
                }
                cr.update(ContentUris.withAppendedId(Data.CONTENT_URI, rowId), cv, null, null)
            }
        }
    }

    // ---------------------------------------------------------------- delete / restore

    /** Saves a snapshot to the 30-day trash, then deletes the contacts from every account. Returns how many were deleted. */
    fun deleteContacts(context: Context, contactIds: List<Long>): Int {
        var deleted = 0
        for (id in contactIds) {
            val detail = loadDetail(context, id)
            val entry = if (detail != null) ContactTrash.snapshot(context, detail) else null
            val lookup = detail?.lookupKey.orEmpty()
            val uri = if (lookup.isNotEmpty()) ContactsContract.Contacts.getLookupUri(id, lookup)
            else ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
            val n = runCatching { context.contentResolver.delete(uri, null, null) }.getOrDefault(0)
            if (n > 0) { deleted++; if (entry != null) ContactTrash.add(context, entry) }
        }
        return deleted
    }

    /** Removes the contact from one account only (the other accounts keep it). */
    fun deleteRawContact(context: Context, rawId: Long): Boolean =
        runCatching { context.contentResolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null) > 0 }.getOrDefault(false)

    // ---------------------------------------------------------------- create / update

    private fun appendDraftOps(ops: ArrayList<ContentProviderOperation>, draft: ContactDraft, rawBackRef: Int?, rawId: Long?, includePhoto: Boolean, dataUri: Uri = Data.CONTENT_URI) {
        fun builder(mime: String): ContentProviderOperation.Builder {
            val b = ContentProviderOperation.newInsert(dataUri)
            if (rawId != null) b.withValue(Data.RAW_CONTACT_ID, rawId) else b.withValueBackReference(Data.RAW_CONTACT_ID, rawBackRef ?: 0)
            return b.withValue(Data.MIMETYPE, mime)
        }
        val hasName = listOf(draft.prefix, draft.first, draft.middle, draft.last, draft.suffix).any { it.isNotBlank() }
        if (hasName) ops.add(
            builder(StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.PREFIX, draft.prefix.trim()).withValue(StructuredName.GIVEN_NAME, draft.first.trim())
                .withValue(StructuredName.MIDDLE_NAME, draft.middle.trim()).withValue(StructuredName.FAMILY_NAME, draft.last.trim())
                .withValue(StructuredName.SUFFIX, draft.suffix.trim()).build()
        )
        if (draft.nickname.isNotBlank()) ops.add(builder(Nickname.CONTENT_ITEM_TYPE).withValue(Nickname.NAME, draft.nickname.trim()).withValue(Nickname.TYPE, Nickname.TYPE_DEFAULT).build())
        draft.phones.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, it.value.trim()).withValue(Phone.TYPE, it.type).withValue(Phone.LABEL, if (it.type == 0) it.label else null).build())
        }
        draft.emails.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, it.value.trim()).withValue(Email.TYPE, it.type).withValue(Email.LABEL, if (it.type == 0) it.label else null).build())
        }
        draft.addresses.filter { it.formatted.isNotBlank() || it.street.isNotBlank() || it.city.isNotBlank() }.forEach {
            ops.add(
                builder(StructuredPostal.CONTENT_ITEM_TYPE)
                    .withValue(StructuredPostal.TYPE, it.type).withValue(StructuredPostal.LABEL, if (it.type == 0) it.label else null)
                    .withValue(StructuredPostal.STREET, it.street.ifBlank { it.formatted }).withValue(StructuredPostal.CITY, it.city)
                    .withValue(StructuredPostal.REGION, it.region).withValue(StructuredPostal.POSTCODE, it.postcode)
                    .withValue(StructuredPostal.COUNTRY, it.country).build()
            )
        }
        if (draft.company.isNotBlank() || draft.title.isNotBlank()) ops.add(
            builder(Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, draft.company.trim()).withValue(Organization.TITLE, draft.title.trim()).withValue(Organization.TYPE, Organization.TYPE_WORK).build()
        )
        draft.events.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, it.value.trim()).withValue(Event.TYPE, it.type).withValue(Event.LABEL, if (it.type == 0) it.label else null).build())
        }
        draft.websites.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Website.CONTENT_ITEM_TYPE).withValue(Website.URL, it.value.trim()).withValue(Website.TYPE, Website.TYPE_HOMEPAGE).build())
        }
        draft.ims.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Im.CONTENT_ITEM_TYPE).withValue(Im.DATA, it.value.trim()).withValue(Im.PROTOCOL, it.type).withValue(Im.CUSTOM_PROTOCOL, if (it.type == -1) it.label else null).withValue(Im.TYPE, Im.TYPE_OTHER).build())
        }
        draft.relations.filter { it.value.isNotBlank() }.forEach {
            ops.add(builder(Relation.CONTENT_ITEM_TYPE).withValue(Relation.NAME, it.value.trim()).withValue(Relation.TYPE, it.type).withValue(Relation.LABEL, if (it.type == 0) it.label else null).build())
        }
        if (draft.notes.isNotBlank()) ops.add(builder(Note.CONTENT_ITEM_TYPE).withValue(Note.NOTE, draft.notes.trim()).build())
        if (includePhoto && draft.photo != null) ops.add(builder(Photo.CONTENT_ITEM_TYPE).withValue(Photo.PHOTO, draft.photo).build())
    }

    /** Creates a contact in [account]. Returns the new contact id, or null if the provider refused. */
    fun createContact(context: Context, draft: ContactDraft, account: AccountRef): Long? = runCatching {
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, account.type).withValue(RawContacts.ACCOUNT_NAME, account.name).build()
        )
        appendDraftOps(ops, draft, 0, null, true)
        val res = context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        val rawId = ContentUris.parseId(res[0].uri!!)
        contactIdOfRaw(context, rawId)
    }.getOrNull()

    /** Replaces the editable fields of one raw contact with the draft. */
    fun updateRawContact(context: Context, rawId: Long, draft: ContactDraft, dataUri: Uri = Data.CONTENT_URI): Boolean = runCatching {
        val oldName = if (dataUri == Data.CONTENT_URI) displayNameOfRaw(context, rawId) else ""
        val ops = ArrayList<ContentProviderOperation>()
        val mimes = if (draft.photoChanged) EDITABLE_MIMES + Photo.CONTENT_ITEM_TYPE else EDITABLE_MIMES
        ops.add(
            ContentProviderOperation.newDelete(dataUri)
                .withSelection("${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE} IN (${mimes.joinToString(",") { "?" }})", arrayOf(rawId.toString()) + mimes).build()
        )
        appendDraftOps(ops, draft, null, rawId, draft.photoChanged, dataUri)
        context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        // On a merged card, a changed name should be the one that shows.
        if (dataUri == Data.CONTENT_URI && draft.displayName().isNotBlank() && draft.displayName() != oldName) {
            val contactId = contactIdOfRaw(context, rawId)
            if (contactId != null && rawIdsOf(context, contactId).size > 1) useName(context, rawId)
        }
        true
    }.getOrDefault(false)

    private fun contactIdOfRaw(context: Context, rawId: Long): Long? = runCatching {
        context.contentResolver.query(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use {
            if (it.moveToFirst()) it.getLong(0) else null
        }
    }.getOrNull()

    /** Builds an editor draft from one raw contact (so only that account's data is edited). */
    fun draftFromRaw(context: Context, rawId: Long, dataUri: Uri = Data.CONTENT_URI): ContactDraft {
        val d = ContactDraft()
        val res = context.resources
        runCatching {
            context.contentResolver.query(dataUri, null, "${Data.RAW_CONTACT_ID}=?", arrayOf(rawId.toString()), null)?.use { c ->
                val iMime = c.getColumnIndex(Data.MIMETYPE)
                fun s(i: Int) = c.getString(c.getColumnIndex("data$i")).orEmpty()
                fun n(i: Int) = c.getInt(c.getColumnIndex("data$i"))
                fun rawLabel(type: Int, i: Int) = if (type == 0) s(i) else ""
                while (c.moveToNext()) {
                    when (c.getString(iMime)) {
                        StructuredName.CONTENT_ITEM_TYPE -> {
                            d.prefix = c.getString(c.getColumnIndex(StructuredName.PREFIX)).orEmpty()
                            d.first = c.getString(c.getColumnIndex(StructuredName.GIVEN_NAME)).orEmpty()
                            d.middle = c.getString(c.getColumnIndex(StructuredName.MIDDLE_NAME)).orEmpty()
                            d.last = c.getString(c.getColumnIndex(StructuredName.FAMILY_NAME)).orEmpty()
                            d.suffix = c.getString(c.getColumnIndex(StructuredName.SUFFIX)).orEmpty()
                            if (d.first.isEmpty() && d.last.isEmpty()) d.first = s(1)
                        }
                        Nickname.CONTENT_ITEM_TYPE -> d.nickname = s(1)
                        Phone.CONTENT_ITEM_TYPE -> d.phones.add(LabeledValue(n(2), rawLabel(n(2), 3), s(1)))
                        Email.CONTENT_ITEM_TYPE -> d.emails.add(LabeledValue(n(2), rawLabel(n(2), 3), s(1)))
                        StructuredPostal.CONTENT_ITEM_TYPE -> d.addresses.add(
                            AddressValue(
                                n(2), rawLabel(n(2), 3), s(1), c.getString(c.getColumnIndex(StructuredPostal.STREET)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.CITY)).orEmpty(), c.getString(c.getColumnIndex(StructuredPostal.REGION)).orEmpty(),
                                c.getString(c.getColumnIndex(StructuredPostal.POSTCODE)).orEmpty(), c.getString(c.getColumnIndex(StructuredPostal.COUNTRY)).orEmpty()
                            )
                        )
                        Organization.CONTENT_ITEM_TYPE -> { d.company = s(1); d.title = s(4) }
                        Event.CONTENT_ITEM_TYPE -> d.events.add(LabeledValue(n(2), rawLabel(n(2), 3), s(1)))
                        Website.CONTENT_ITEM_TYPE -> d.websites.add(LabeledValue(n(2), "", s(1)))
                        Im.CONTENT_ITEM_TYPE -> d.ims.add(LabeledValue(n(5), s(6), s(1)))
                        Relation.CONTENT_ITEM_TYPE -> d.relations.add(LabeledValue(n(2), rawLabel(n(2), 3), s(1)))
                        Note.CONTENT_ITEM_TYPE -> d.notes = s(1)
                    }
                }
            }
        }
        // Street rows were stored with the full text in the street column; show it as one line in the editor.
        return d.also { _ -> res }
    }

    /** Copies one raw contact's data into a new raw contact in [target]. Returns the new contact id. */
    fun copyToAccount(context: Context, sourceRawId: Long, target: AccountRef): Long? {
        val draft = draftFromRaw(context, sourceRawId)
        val photo = loadRawPhoto(context, sourceRawId)
        if (photo != null) { draft.photo = photo; draft.photoChanged = true }
        return createContact(context, draft, target)
    }

    /** Moves a raw contact to another account: copy, then remove from the original account. */
    fun moveToAccount(context: Context, sourceRawId: Long, target: AccountRef): Long? {
        // Star, ringtone and "send to voicemail" live on the contact card, not in the copied rows.
        val options = runCatching {
            context.contentResolver.query(
                ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactIdOfRaw(context, sourceRawId)!!),
                arrayOf(ContactsContract.Contacts.STARRED, ContactsContract.Contacts.CUSTOM_RINGTONE, ContactsContract.Contacts.SEND_TO_VOICEMAIL),
                null, null, null
            )?.use { c -> if (c.moveToFirst()) Triple(c.getInt(0) == 1, c.getString(1), c.getInt(2) == 1) else null }
        }.getOrNull()
        val id = copyToAccount(context, sourceRawId, target) ?: return null
        deleteRawContact(context, sourceRawId)
        options?.let { (starred, ringtone, toVoicemail) ->
            if (starred) setStarred(context, id, true)
            if (ringtone != null) setRingtone(context, id, ringtone)
            if (toVoicemail) setSendToVoicemail(context, id, true)
        }
        return id
    }

    fun loadRawPhoto(context: Context, rawId: Long, dataUri: Uri = Data.CONTENT_URI): ByteArray? = runCatching {
        context.contentResolver.query(
            dataUri, arrayOf(Photo.PHOTO), "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
            arrayOf(rawId.toString(), Photo.CONTENT_ITEM_TYPE), null
        )?.use { if (it.moveToFirst()) it.getBlob(0) else null }
    }.getOrNull()

    // ---------------------------------------------------------------- link / unlink / duplicates

    private fun rawIdsOf(context: Context, contactId: Long): List<Long> {
        val out = ArrayList<Long>()
        runCatching {
            context.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID), "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0",
                arrayOf(contactId.toString()), null
            )?.use { c -> while (c.moveToNext()) out.add(c.getLong(0)) }
        }
        return out
    }

    private fun aggregation(context: Context, a: Long, b: Long, type: Int) {
        val v = ContentValues().apply {
            put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, a)
            put(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, b)
            put(ContactsContract.AggregationExceptions.TYPE, type)
        }
        runCatching { context.contentResolver.update(ContactsContract.AggregationExceptions.CONTENT_URI, v, null, null) }
    }

    /** Joins the given contacts into one. */
    fun link(context: Context, contactIds: List<Long>): Boolean {
        if (contactIds.size < 2) return false
        val raws = contactIds.map { rawIdsOf(context, it) }
        val anchor = raws.first().firstOrNull() ?: return false
        raws.flatten().filter { it != anchor }.forEach { aggregation(context, anchor, it, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER) }
        return true
    }

    /** Splits a joined contact back into its separate raw contacts. */
    fun unlink(context: Context, contactId: Long): Boolean {
        val raws = rawIdsOf(context, contactId)
        if (raws.size < 2) return false
        for (i in raws.indices) for (j in i + 1 until raws.size) aggregation(context, raws[i], raws[j], ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE)
        return true
    }

    /** Groups of contacts that share a phone number or a name. */
    fun findDuplicates(rows: List<ContactRow>): List<List<ContactRow>> {
        val byKey = LinkedHashMap<String, MutableSet<ContactRow>>()
        for (r in rows) {
            val nameKey = r.name.trim().lowercase()
            if (nameKey.isNotEmpty() && nameKey.any { it.isLetter() }) byKey.getOrPut("n:$nameKey") { LinkedHashSet() }.add(r)
            for (n in r.numbers) {
                val d = n.filter { it.isDigit() }.takeLast(10)
                if (d.length >= 7) byKey.getOrPut("p:$d") { LinkedHashSet() }.add(r)
            }
        }
        val groups = byKey.values.filter { it.size > 1 }.map { it.toList() }
        // Merge overlapping groups so one contact appears in only one suggestion.
        val merged = ArrayList<MutableSet<Long>>()
        val byId = rows.associateBy { it.id }
        for (g in groups) {
            val ids = g.map { it.id }.toMutableSet()
            val overlapping = merged.filter { m -> m.any { it in ids } }
            overlapping.forEach { ids.addAll(it); merged.remove(it) }
            merged.add(ids)
        }
        return merged.map { set -> set.mapNotNull { byId[it] } }.filter { it.size > 1 }
    }

    // ---------------------------------------------------------------- names on a merged card

    data class NameChoice(val name: String, val rawId: Long)

    /** The different names held by the editable copies of these contacts. */
    fun nameChoices(context: Context, contactIds: List<Long>): List<NameChoice> =
        contactIds.flatMap { loadRawIdsWithAccounts(context, it) }.filter { it.account.isWritable }
            .map { NameChoice(displayNameOfRaw(context, it.rawId), it.rawId) }
            .filter { it.name.isNotBlank() }.distinctBy { it.name }

    /** Makes this copy's name the one the merged card shows. */
    fun useName(context: Context, rawId: Long): Boolean = runCatching {
        var rowId = -1L
        context.contentResolver.query(
            Data.CONTENT_URI, arrayOf(Data._ID), "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
            arrayOf(rawId.toString(), StructuredName.CONTENT_ITEM_TYPE), null
        )?.use { if (it.moveToFirst()) rowId = it.getLong(0) }
        if (rowId < 0) return false
        val v = ContentValues().apply { put(Data.IS_SUPER_PRIMARY, 1); put(Data.IS_PRIMARY, 1) }
        context.contentResolver.update(ContentUris.withAppendedId(Data.CONTENT_URI, rowId), v, null, null) > 0
    }.getOrDefault(false)

    /** Gives one copy a new name and shows that name on the card. */
    fun renameRaw(context: Context, rawId: Long, name: String): Boolean = runCatching {
        val ops = arrayListOf(
            ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection("${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(rawId.toString(), StructuredName.CONTENT_ITEM_TYPE)).build(),
            ContentProviderOperation.newInsert(Data.CONTENT_URI)
                .withValue(Data.RAW_CONTACT_ID, rawId).withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.DISPLAY_NAME, name).build()
        )
        context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
        useName(context, rawId)
    }.getOrDefault(false)

    /** Renames a merged card: every copy that can be edited gets the new name, so they stay in step. */
    fun renameCard(context: Context, rawId: Long, name: String) {
        val contactId = contactIdOfRaw(context, rawId)
        // Pin the copies together first, so a read-only copy with the old name cannot split off.
        if (contactId != null) keepTogether(context, rawIdsOf(context, contactId))
        val others = contactId?.let { id -> loadRawIdsWithAccounts(context, id).filter { it.account.isWritable }.map { it.rawId } }.orEmpty()
        (others - rawId + rawId).forEach { renameRaw(context, it, name) } // rawId last, so its name row wins
    }

    private fun keepTogether(context: Context, raws: List<Long>) {
        val anchor = raws.firstOrNull() ?: return
        raws.drop(1).forEach { aggregation(context, anchor, it, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER) }
    }

    /** Takes one copy off a merged card, leaving the others together. */
    fun separate(context: Context, contactId: Long, rawId: Long) {
        rawIdsOf(context, contactId).filter { it != rawId }.forEach { aggregation(context, rawId, it, ContactsContract.AggregationExceptions.TYPE_KEEP_SEPARATE) }
    }

    // ---------------------------------------------------------------- my card (the owner's profile)

    private val profileDataUri: Uri get() = Uri.withAppendedPath(ContactsContract.Profile.CONTENT_URI, "data")

    fun myCardRawId(context: Context): Long? = runCatching {
        context.contentResolver.query(
            ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI, arrayOf(RawContacts._ID), "${RawContacts.DELETED}=0", null, null
        )?.use { if (it.moveToFirst()) it.getLong(0) else null }
    }.getOrNull()

    /** The owner's card, or null if none has been set up. */
    fun loadMyCard(context: Context): ContactDraft? {
        val rawId = myCardRawId(context) ?: return null
        val d = draftFromRaw(context, rawId, profileDataUri)
        d.photo = loadRawPhoto(context, rawId, profileDataUri)
        val empty = d.displayName().isBlank() && d.phones.isEmpty() && d.emails.isEmpty() && d.company.isBlank() && d.photo == null
        return if (empty) null else d
    }

    /** The full-size photo on the owner's card, or null. */
    fun myCardPhotoUri(context: Context): String? = runCatching {
        context.contentResolver.query(ContactsContract.Profile.CONTENT_URI, arrayOf(ContactsContract.Contacts.PHOTO_URI), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()

    fun saveMyCard(context: Context, draft: ContactDraft): Boolean {
        val rawId = myCardRawId(context)
        if (rawId != null) return updateRawContact(context, rawId, draft, profileDataUri)
        return runCatching {
            val ops = ArrayList<ContentProviderOperation>()
            ops.add(
                ContentProviderOperation.newInsert(ContactsContract.Profile.CONTENT_RAW_CONTACTS_URI)
                    .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build()
            )
            appendDraftOps(ops, draft, 0, null, true, profileDataUri)
            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            true
        }.getOrDefault(false)
    }

    // ---------------------------------------------------------------- groups / labels

    data class GroupInfo(val id: Long, val title: String, val account: AccountRef, val count: Int, val systemId: String?)

    fun loadGroups(context: Context): List<GroupInfo> {
        val out = ArrayList<GroupInfo>()
        runCatching {
            context.contentResolver.query(
                ContactsContract.Groups.CONTENT_SUMMARY_URI,
                arrayOf(
                    ContactsContract.Groups._ID, ContactsContract.Groups.TITLE, ContactsContract.Groups.ACCOUNT_NAME,
                    ContactsContract.Groups.ACCOUNT_TYPE, ContactsContract.Groups.SUMMARY_COUNT, ContactsContract.Groups.SYSTEM_ID
                ),
                "${ContactsContract.Groups.DELETED}=0", null, "${ContactsContract.Groups.TITLE} COLLATE NOCASE ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(1).orEmpty()
                    if (title.isBlank()) continue
                    out.add(GroupInfo(c.getLong(0), title, AccountRef(c.getString(2), c.getString(3)), c.getInt(4), c.getString(5)))
                }
            }
        }
        return out
    }

    fun createGroup(context: Context, title: String, account: AccountRef): Boolean = runCatching {
        val v = ContentValues().apply {
            put(ContactsContract.Groups.TITLE, title.trim()); put(ContactsContract.Groups.ACCOUNT_NAME, account.name)
            put(ContactsContract.Groups.ACCOUNT_TYPE, account.type); put(ContactsContract.Groups.GROUP_VISIBLE, 1)
        }
        context.contentResolver.insert(ContactsContract.Groups.CONTENT_URI, v) != null
    }.getOrDefault(false)

    fun renameGroup(context: Context, groupId: Long, title: String): Boolean = runCatching {
        val v = ContentValues().apply { put(ContactsContract.Groups.TITLE, title.trim()) }
        context.contentResolver.update(ContentUris.withAppendedId(ContactsContract.Groups.CONTENT_URI, groupId), v, null, null) > 0
    }.getOrDefault(false)

    fun deleteGroup(context: Context, groupId: Long): Boolean = runCatching {
        context.contentResolver.delete(ContentUris.withAppendedId(ContactsContract.Groups.CONTENT_URI, groupId), null, null) > 0
    }.getOrDefault(false)

    fun groupMembers(context: Context, groupId: Long): List<Long> {
        val out = LinkedHashSet<Long>()
        runCatching {
            context.contentResolver.query(
                Data.CONTENT_URI, arrayOf(Data.CONTACT_ID), "${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=?",
                arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString()), null
            )?.use { c -> while (c.moveToNext()) out.add(c.getLong(0)) }
        }
        return out.toList()
    }

    /** Adds the contact to a group. The contact needs a raw contact in the same account as the group. */
    fun addToGroup(context: Context, groupId: Long, groupAccount: AccountRef, contactId: Long): Boolean = runCatching {
        val raw = loadRawIdsWithAccounts(context, contactId).firstOrNull { it.account == groupAccount }?.rawId ?: return false
        val v = ContentValues().apply {
            put(Data.RAW_CONTACT_ID, raw); put(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE); put(GroupMembership.GROUP_ROW_ID, groupId)
        }
        context.contentResolver.insert(Data.CONTENT_URI, v) != null
    }.getOrDefault(false)

    fun removeFromGroup(context: Context, groupId: Long, contactId: Long): Boolean = runCatching {
        context.contentResolver.delete(
            Data.CONTENT_URI,
            "${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID}=? AND ${Data.RAW_CONTACT_ID} IN (${rawIdsOf(context, contactId).joinToString(",").ifEmpty { "-1" }})",
            arrayOf(GroupMembership.CONTENT_ITEM_TYPE, groupId.toString())
        ) > 0
    }.getOrDefault(false)

    fun loadRawIdsWithAccounts(context: Context, contactId: Long): List<RawInfo> {
        val out = ArrayList<RawInfo>()
        runCatching {
            context.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(contactId.toString()), null
            )?.use { c -> while (c.moveToNext()) out.add(RawInfo(c.getLong(0), AccountRef(c.getString(1), c.getString(2)))) }
        }
        return out
    }

    fun loadRawAccount(context: Context, rawId: Long): AccountRef? = runCatching {
        context.contentResolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), null, null, null
        )?.use { if (it.moveToFirst()) AccountRef(it.getString(0), it.getString(1)) else null }
    }.getOrNull()

    /** Raw contact ids saved in one account (used to copy a whole account's contacts to another). */
    fun rawIdsInAccount(context: Context, account: AccountRef): List<Long> {
        val out = ArrayList<Long>()
        val sel = if (account.isPhone) "${RawContacts.ACCOUNT_NAME} IS NULL AND ${RawContacts.DELETED}=0"
        else "${RawContacts.ACCOUNT_NAME}=? AND ${RawContacts.ACCOUNT_TYPE}=? AND ${RawContacts.DELETED}=0"
        val args = if (account.isPhone) null else arrayOf(account.name ?: "", account.type ?: "")
        runCatching {
            context.contentResolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID), sel, args, null)?.use { c ->
                while (c.moveToNext()) out.add(c.getLong(0))
            }
        }
        return out
    }

    fun displayNameOfRaw(context: Context, rawId: Long): String = runCatching {
        context.contentResolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.DISPLAY_NAME_PRIMARY), null, null, null
        )?.use { if (it.moveToFirst()) it.getString(0).orEmpty() else "" }.orEmpty()
    }.getOrDefault("")

    // ---------------------------------------------------------------- vCard

    /** Uri of a vCard that holds all the given contacts (for sharing or saving to a file). */
    fun vcardUri(lookupKeys: List<String>): Uri? {
        val keys = lookupKeys.filter { it.isNotEmpty() }
        if (keys.isEmpty()) return null
        return if (keys.size == 1) Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, keys[0])
        else Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(keys.joinToString(":")))
    }

    /** vCard text for one contact (used for the QR business card). */
    fun vcardText(context: Context, lookupKey: String): String? = runCatching {
        context.contentResolver.openInputStream(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey))
            ?.bufferedReader()?.use { it.readText() }
    }.getOrNull()
}
