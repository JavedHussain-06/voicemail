package com.personal.voicemail.ui

import com.personal.voicemail.contacts.SpeedDialRules
import androidx.compose.ui.unit.em
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.personal.voicemail.contacts.AccountRef
import com.personal.voicemail.contacts.ContactDetail
import com.personal.voicemail.contacts.ContactTrash
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.ContactsScreen
import com.personal.voicemail.data.CallerInfo
import com.personal.voicemail.data.CallerTag
import com.personal.voicemail.data.SpamMarks
import com.personal.voicemail.data.networkNames
import com.personal.voicemail.contacts.LabeledValue
import com.personal.voicemail.contacts.RawInfo
import com.personal.voicemail.ui.screens.placeOutgoingCall
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HistoryItem(val id: Long, val date: Long, val type: Int, val durationSec: Long)

private fun loadHistory(context: Context, numbers: List<String>): List<HistoryItem> = runCatching {
    val wanted = numbers.map { it.filter(Char::isDigit).takeLast(10) }.filter { it.isNotEmpty() }.toSet()
    if (wanted.isEmpty()) return@runCatching emptyList()
    val out = ArrayList<HistoryItem>()
    context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION),
        null, null, "${CallLog.Calls.DATE} DESC LIMIT 400"
    )?.use { c ->
        while (c.moveToNext()) {
            val n = (c.getString(1) ?: "").filter { it.isDigit() }.takeLast(10)
            if (n in wanted) out.add(HistoryItem(c.getLong(0), c.getLong(2), c.getInt(3), c.getLong(4)))
        }
    }
    out
}.getOrDefault(emptyList())

private fun typeLabel(type: Int): String = when (type) {
    CallLog.Calls.INCOMING_TYPE -> "Incoming"
    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
    CallLog.Calls.MISSED_TYPE -> "Missed"
    CallLog.Calls.REJECTED_TYPE -> "Declined"
    CallLog.Calls.BLOCKED_TYPE -> "Blocked"
    CallLog.Calls.VOICEMAIL_TYPE -> "Voicemail"
    else -> "Call"
}

private fun copyText(context: Context, label: String, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

private fun isNumberBlocked(context: Context, number: String) =
    runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)

private fun setNumberBlocked(context: Context, number: String, block: Boolean): Boolean = try {
    if (block) {
        val v = ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
        context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v)
    } else BlockedNumberContract.unblock(context, number)
    true
} catch (t: Throwable) {
    Toast.makeText(context, "Couldn't change blocking (is this the default phone app?)", Toast.LENGTH_LONG).show()
    false
}

private fun placeVideoCall(context: Context, number: String) {
    runCatching {
        val extras = Bundle().apply { putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL) }
        context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", number, null), extras)
    }.onFailure { Toast.makeText(context, "Video calling is not available", Toast.LENGTH_SHORT).show() }
}

/** Short vCard used for the QR business card (kept small so the code stays scannable). */
private fun smallVcard(d: ContactDetail): String = buildString {
    append("BEGIN:VCARD\nVERSION:3.0\n")
    append("FN:").append(d.name).append('\n')
    d.phones.take(3).forEach { append("TEL:").append(it.value).append('\n') }
    d.emails.take(2).forEach { append("EMAIL:").append(it.value).append('\n') }
    if (d.company.isNotBlank()) append("ORG:").append(d.company).append('\n')
    if (d.title.isNotBlank()) append("TITLE:").append(d.title).append('\n')
    append("END:VCARD")
}

/**
 * Detail page for a contact or a number from Recents. Shows every field, which account each copy of the contact is
 * saved in, and everything you can do: call, message, video, email, star, edit, delete, share, QR, shortcut,
 * ringtone, voicemail routing, groups, move or copy between accounts, link or unlink, block and call history.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PersonDetailScreen(
    name: String?,
    number: String,
    contactId: Long?,
    onNavigate: (ContactsScreen) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<ContactDetail?>(null) }
    var loadedOnce by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
    var blocked by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val version = ContactsEvents.version

    var confirmHistoryDelete by remember { mutableStateOf(false) }
    var topMenu by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<String?>(null) }
    var deleteDialog by remember { mutableStateOf(false) }
    var removeFromRaw by remember { mutableStateOf<RawInfo?>(null) }
    var editPick by remember { mutableStateOf(false) }
    var groupPick by remember { mutableStateOf(false) }
    var movePick by remember { mutableStateOf<Boolean?>(null) } // true = move, false = copy
    var speedDialFor by remember { mutableStateOf<String?>(null) }
    var speedNumberPick by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var confirmUnlink by remember { mutableStateOf(false) }
    var rawNames by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var linkedPick by remember { mutableStateOf<RawInfo?>(null) }
    var changeName by remember { mutableStateOf(false) }
    var networkName by remember { mutableStateOf<String?>(null) }
    var callerTag by remember { mutableStateOf<CallerTag?>(null) }
    var reportPick by remember { mutableStateOf(false) }

    LaunchedEffect(number, contactId, refreshKey, version) {
        withContext(Dispatchers.IO) {
            val id = contactId ?: if (number.isNotBlank()) ContactsRepo.findContactIdByNumber(context, number) else null
            val d = id?.let { ContactsRepo.loadDetail(context, it) }
            val numbers = if (d != null) d.phones.map { it.value } + number else listOf(number)
            val h = loadHistory(context, numbers.filter { it.isNotBlank() })
            val b = numbers.filter { it.isNotBlank() && isNumberBlocked(context, it) }.toSet()
            val names = d?.rawContacts?.associate { it.rawId to ContactsRepo.displayNameOfRaw(context, it.rawId) }.orEmpty()
            // Unsaved numbers: the network's registered name and any spam / promotion tag.
            val raw = if (d == null) networkNames(context, listOf(number))[number] else null
            val tag = if (d == null) CallerInfo.tag(number, raw, reported = SpamMarks.get(context, number)) else null
            val registered = CallerInfo.cleanName(raw, number)
            withContext(Dispatchers.Main) { detail = d; history = h; blocked = b; rawNames = names; networkName = registered; callerTag = tag; loadedOnce = true }
        }
    }
    BackHandler { onClose() }

    val d = detail
    val shownName = d?.name?.takeIf { it.isNotBlank() } ?: name?.takeIf { it.isNotBlank() && it != number } ?: networkName
    val callNumber = d?.phones?.firstOrNull { it.isPrimary }?.value ?: d?.phones?.firstOrNull()?.value ?: number
    val writableRaws = d?.rawContacts?.filter { it.account.isWritable }.orEmpty()
    val ringtoneLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val id = d?.id ?: return@rememberLauncherForActivityResult
        if (res.resultCode == android.app.Activity.RESULT_OK && res.data != null) {
            val uri = IntentCompat.getParcelableExtra(res.data!!, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            scope.launch(Dispatchers.IO) { ContactsRepo.setRingtone(context, id, uri?.toString()); withContext(Dispatchers.Main) { refreshKey++ } }
        }
    }

    fun startSafely(intent: Intent) {
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "No app available for this action", Toast.LENGTH_SHORT).show() }
    }
    fun toast(s: String) = Toast.makeText(context, s, Toast.LENGTH_SHORT).show()

    // ---------------- actions shared by the pop-up menu and the blue action list
    fun shareContact(d: ContactDetail) {
        val vcard = ContactsRepo.vcardUri(listOf(d.lookupKey))
        if (vcard != null) startSafely(Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, vcard).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share contact"))
    }
    fun showQr(d: ContactDetail) {
        runCatching { qr = QrCode.generate(smallVcard(d), 720) }.onFailure { toast("Couldn't create the QR code") }
    }
    fun addToHome(d: ContactDetail) {
        runCatching {
            val lookup = ContactsContract.Contacts.getLookupUri(d.id, d.lookupKey)
            val info = ShortcutInfoCompat.Builder(context, "contact_" + d.id)
                .setShortLabel(d.name.ifBlank { callNumber })
                .setIcon(IconCompat.createWithResource(context, com.personal.voicemail.R.mipmap.ic_launcher))
                .setIntent(Intent(Intent.ACTION_VIEW, lookup).also { it.setClass(context, MainActivity::class.java) })
                .build()
            if (ShortcutManagerCompat.isRequestPinShortcutSupported(context)) ShortcutManagerCompat.requestPinShortcut(context, info, null)
            else toast("Your launcher can't add shortcuts")
        }.onFailure { toast("Couldn't add the shortcut") }
    }
    fun pickRingtone(d: ContactDetail) {
        ringtoneLauncher.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, d.ringtone?.let { Uri.parse(it) }))
    }
    fun setVoicemail(d: ContactDetail, on: Boolean) {
        scope.launch(Dispatchers.IO) { ContactsRepo.setSendToVoicemail(context, d.id, on); withContext(Dispatchers.Main) { refreshKey++ } }
    }
    fun toggleStar(d: ContactDetail) {
        scope.launch(Dispatchers.IO) { ContactsRepo.setStarred(context, d.id, !d.starred); withContext(Dispatchers.Main) { ContactsEvents.bump() } }
    }
    fun sendMessage(num: String) = startSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))))
    fun toggleBlock(num: String) { if (num.isNotBlank() && setNumberBlocked(context, num, num !in blocked)) refreshKey++ }
    fun markSpam(spam: Boolean, alsoBlock: Boolean = false) {
        SpamMarks.set(context, number, spam)
        if (alsoBlock && number !in blocked) toggleBlock(number)
        toast(if (!spam) "Marked as not spam" else if (alsoBlock) "Reported and blocked" else "Reported as spam")
        ContactsEvents.bump() // refreshes this page and the tags in Recents
    }

    val speedDialMap = remember(refreshKey, speedDialFor, version) { ContactsPrefs.speedDial(context) }
    val myLines = d?.phones?.map { it.value }.orEmpty()
    val speedKey = SpeedDialRules.keyOf(speedDialMap, myLines)
    /** The row on the page: the number already on a key, else the only one, else ask which. */
    fun openSpeedDial() {
        val assigned = speedKey?.let { speedDialMap[it] }
        when {
            assigned != null -> speedDialFor = assigned
            myLines.distinctBy { SpeedDialRules.line(it) }.size > 1 -> speedNumberPick = true
            else -> speedDialFor = callNumber
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
    ) {
        // ---------------- navigation bar
        NavBar(onBack = onClose, backLabel = "Contacts") {
            if (d != null) {
                BarIcon(if (d.starred) Sf.StarFilled else Sf.Star, if (d.starred) "Remove favorite" else "Add to favorites",
                    tint = if (d.starred) Color(0xFFFFD60A) else AccentBlue) { toggleStar(d) }
                Box {
                    BarIcon(Sf.MoreCircle, "More") { topMenu = true }
                    SfMenu(
                        topMenu, { topMenu = false },
                        buildList {
                            add(SfItem("Share Contact", Sf.Share) { shareContact(d) })
                            add(SfItem("QR Business Card", Sf.Qr) { showQr(d) })
                            add(SfItem("Add to Home Screen", Sf.AddHome) { addToHome(d) })
                            add(SfItem("Ringtone", Sf.Bell) { pickRingtone(d) })
                            add(SfItem(if (d.sendToVoicemail) "Stop Sending to Voicemail" else "Send to Voicemail", Sf.Voicemail) { setVoicemail(d, !d.sendToVoicemail) })
                            if (writableRaws.isNotEmpty()) {
                                add(SfItem("Move to Account", Sf.MoveTo) { movePick = true })
                                add(SfItem("Copy to Account", Sf.CopyTo) { movePick = false })
                            }
                            if (d.rawContacts.size > 1) add(SfItem("Unlink Contacts", Sf.Unlink) { confirmUnlink = true })
                            add(SfItem(if (callNumber in blocked) "Unblock this Caller" else "Block this Caller", Sf.Block, true) { toggleBlock(callNumber) })
                            add(SfItem("Delete Contact", Sf.Trash, true) { deleteDialog = true })
                        }
                    )
                }
                NavText("Edit") {
                    when {
                        writableRaws.size == 1 -> onNavigate(ContactsScreen.Editor(rawId = writableRaws[0].rawId, contactId = d.id))
                        writableRaws.size > 1 -> editPick = true
                        else -> startSafely(Intent(Intent.ACTION_EDIT).setDataAndType(ContactsContract.Contacts.getLookupUri(d.id, d.lookupKey), ContactsContract.Contacts.CONTENT_ITEM_TYPE))
                    }
                }
            }
        }

        // ---------------- header
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(shownName ?: number, d?.photoUri, 112.dp)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shownName ?: number, fontSize = 30.sp, lineHeight = 1.2.em, color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
                // A merged contact gets its own rename pencil right beside the name.
                if (d != null && d.rawContacts.size > 1 && writableRaws.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    BarIcon(Sf.Edit, "Change name") { changeName = true }
                }
            }
            if (d != null) {
                val sub = listOf(d.title, d.company).filter { it.isNotBlank() }.joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, fontSize = 15.sp, color = TextSecondary, modifier = Modifier.padding(top = 3.dp))
                if (d.nickname.isNotBlank()) Text("\"${d.nickname}\"", fontSize = 14.sp, color = TextSecondary)
                // Which account is this contact saved in
                d.rawContacts.filter { it.account.isWritable }.distinctBy { it.account.key }.forEachIndexed { i, r ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = if (i == 0) 8.dp else 3.dp)) {
                        AccountBadge(r.account, size = 18.dp)
                        Spacer(Modifier.width(7.dp))
                        Text(r.account.title(context), fontSize = 14.sp, color = TextSecondary)
                    }
                }
            } else if (shownName != null) {
                Text(number, fontSize = 16.sp, color = TextSecondary, modifier = Modifier.padding(top = 3.dp))
            }
            callerTag?.let { CallerTagChip(it, Modifier.padding(top = 8.dp), 14.sp) }
            if (callNumber in blocked) Text("Blocked", fontSize = 14.sp, color = DangerRed, modifier = Modifier.padding(top = 6.dp))
            if (d?.sendToVoicemail == true) Text("Calls go to voicemail", fontSize = 13.sp, color = TextSecondary, modifier = Modifier.padding(top = 4.dp))
        }

        // ---------------- four action tiles
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val canCall = callNumber.isNotBlank()
            val mail = d?.emails?.firstOrNull()?.value
            ActionTile(Sf.Message, "message", canCall, Modifier.weight(1f)) { sendMessage(callNumber) }
            ActionTile(Sf.Phone, "call", canCall, Modifier.weight(1f)) { placeOutgoingCall(context, callNumber, null) }
            ActionTile(Sf.Video, "video", canCall, Modifier.weight(1f)) { placeVideoCall(context, callNumber) }
            ActionTile(Sf.Mail, "mail", mail != null, Modifier.weight(1f)) { startSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + mail))) }
        }

        if (d == null && loadedOnce) {
            Group {
                ActionRow("Create New Contact") { onNavigate(ContactsScreen.Editor(prefillNumber = number, prefillName = shownName)) }
                RowDivider()
                ActionRow("Add to Existing Contact") {
                    startSafely(Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                        type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
                        putExtra(ContactsContract.Intents.Insert.PHONE, number)
                    })
                }
            }
        }

        // ---------------- fields
        if (d != null) {
            if (d.phones.isNotEmpty()) {
                Group {
                    d.phones.forEachIndexed { i, p ->
                        if (i > 0) RowDivider()
                        val tags = listOfNotNull(
                            p.label.lowercase(), if (p.isPrimary && d.phones.size > 1) "default" else null, if (p.value in blocked) "blocked" else null
                        ).joinToString(" · ")
                        FieldRow(
                            label = tags, value = p.value, valueColor = AccentBlue,
                            onClick = { placeOutgoingCall(context, p.value, null) },
                            trailing = {
                                Box {
                                    BarIcon(Sf.MoreCircle, "Number options") { rowMenu = "p:" + p.value }
                                    SfMenu(
                                        rowMenu == "p:" + p.value, { rowMenu = null },
                                        buildList {
                                            add(SfItem("Send Message", Sf.Message) { sendMessage(p.value) })
                                            add(SfItem("Copy Number", Sf.Copy) { copyText(context, "Phone number", p.value) })
                                            add(SfItem("Edit Before Calling", Sf.Edit) { startSafely(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", p.value, null))) })
                                            add(SfItem("Video Call", Sf.Video) { placeVideoCall(context, p.value) })
                                            if (d.phones.size > 1) add(SfItem("Set as Default", Sf.Check) {
                                                scope.launch(Dispatchers.IO) { ContactsRepo.setDefaultData(context, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE, p.value, d.id); withContext(Dispatchers.Main) { refreshKey++ } }
                                            })
                                            add(SfItem(if (SpeedDialRules.keyOf(speedDialMap, listOf(p.value)) != null) "Change Speed Dial" else "Assign Speed Dial", Sf.Speed) { speedDialFor = p.value })
                                            add(SfItem(if (p.value in blocked) "Unblock Number" else "Block Number", Sf.Block, true) { toggleBlock(p.value) })
                                        }
                                    )
                                }
                            }
                        )
                    }
                }
            }
            if (d.emails.isNotEmpty()) {
                Group {
                    d.emails.forEachIndexed { i, e ->
                        if (i > 0) RowDivider()
                        FieldRow(
                            label = listOfNotNull(e.label.lowercase(), if (e.isPrimary && d.emails.size > 1) "default" else null).joinToString(" · "),
                            value = e.value, valueColor = AccentBlue,
                            onClick = { startSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + e.value))) },
                            onLongClick = { copyText(context, "Email", e.value) }
                        )
                    }
                }
            }

            // address, dates, website, chat and related people share one card
            val others = buildList<Triple<String, String, (() -> Unit)?>> {
                d.addresses.forEach { a ->
                    val text = a.formatted.ifBlank { listOf(a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotBlank() }.joinToString(", ") }
                    add(Triple(a.label.lowercase().ifBlank { "address" } + " address", text) {
                        startSafely(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(a.formatted.ifBlank { a.street + " " + a.city }))))
                    })
                }
                d.events.forEach { add(Triple(it.label.lowercase(), it.value, null)) }
                d.websites.forEach { w ->
                    add(Triple("website", w.value) { startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(if (w.value.contains("://")) w.value else "https://" + w.value))) })
                }
                d.ims.forEach { add(Triple(it.label.lowercase().ifBlank { "chat" }, it.value, null)) }
                d.relations.forEach { add(Triple(it.label.lowercase().ifBlank { "related" }, it.value, null)) }
            }
            if (others.isNotEmpty()) {
                Group {
                    others.forEachIndexed { i, (label, value, click) ->
                        if (i > 0) RowDivider()
                        FieldRow(label, value, valueColor = if (click != null) AccentBlue else Color.White, onClick = click)
                    }
                }
            }
            if (d.notes.isNotBlank()) {
                Group { FieldRow("notes", d.notes, Color.White) }
            }

            // Merged card: the copies behind it, with their names
            if (d.rawContacts.size > 1) {
                SectionLabel("Linked contacts")
                Card {
                    d.rawContacts.forEachIndexed { i, r ->
                        if (i > 0) RowDivider(58.dp)
                        Row(Modifier.fillMaxWidth().clickable { linkedPick = r }.padding(start = 16.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            AccountBadge(r.account, size = 30.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(rawNames[r.rawId].orEmpty().ifBlank { "No name" }, color = Color.White, fontSize = 17.sp)
                                Text(r.account.title(context), color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            Icon(Sf.Chevron, null, tint = Color(0xFF636366), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Groups and the accounts that hold a copy
            Group {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("groups", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        d.groups.forEach { g ->
                            Row(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF2C2C2E)).padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(g.title, color = Color.White, fontSize = 15.sp)
                                Icon(Sf.Close, "Remove from ${g.title}", tint = TextSecondary, modifier = Modifier.padding(start = 6.dp).size(14.dp).clickable {
                                    scope.launch(Dispatchers.IO) { ContactsRepo.removeFromGroup(context, g.id, d.id); withContext(Dispatchers.Main) { refreshKey++; ContactsEvents.bump() } }
                                })
                            }
                        }
                        Row(Modifier.clip(RoundedCornerShape(16.dp)).background(AccentBlue).clickable { groupPick = true }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Sf.Plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add to List", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                d.rawContacts.distinctBy { it.account.key }.forEach { r ->
                    RowDivider()
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        AccountBadge(r.account, size = 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.account.title(context), color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text("Saved in · " + r.account.kindLabel(), color = TextSecondary, fontSize = 13.sp)
                        }
                        if (r.account.isWritable && d.rawContacts.size > 1) {
                            Text("Remove", color = DangerRed, fontSize = 15.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { removeFromRaw = r }.padding(horizontal = 8.dp, vertical = 10.dp))
                        }
                    }
                }
            }

            // Calling
            Group {
                NavRow("Ringtone", trailing = if (d.ringtone.isNullOrBlank()) "Default" else RingtoneManager.getRingtone(context, Uri.parse(d.ringtone))?.getTitle(context) ?: "Custom") { pickRingtone(d) }
                RowDivider()
                ToggleRow("Send to Voicemail", null, d.sendToVoicemail) { on -> setVoicemail(d, on) }
                RowDivider()
                NavRow("Speed Dial", trailing = if (speedKey != null) "Key $speedKey" else "None") { openSpeedDial() }
            }
        }

        // ---------------- recent calls
        SectionLabel("Recent calls")
        Card {
            if (history.isEmpty()) Text("No calls", color = TextSecondary, fontSize = 17.sp, modifier = Modifier.padding(16.dp))
            val fmt = remember { SimpleDateFormat("EEE, d MMM, h:mm a", Locale.getDefault()) }
            history.take(30).forEachIndexed { i, h ->
                if (i > 0) RowDivider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(fmt.format(Date(h.date)), color = if (h.type == CallLog.Calls.MISSED_TYPE) DangerRed else Color.White, fontSize = 17.sp)
                        Text(typeLabel(h.type), color = TextSecondary, fontSize = 13.sp)
                    }
                    if (h.durationSec > 0) Text("${h.durationSec / 60} min ${h.durationSec % 60} s", color = TextSecondary, fontSize = 15.sp)
                }
            }
        }

        // ---------------- blue action list
        if (d != null) {
            Group(top = 22.dp) {
                var first = true
                @Composable fun row(label: String, action: () -> Unit) { if (!first) RowDivider(); first = false; ActionRow(label, AccentBlue, action) }
                if (callNumber.isNotBlank()) row("Send Message") { sendMessage(callNumber) }
                row("Share Contact") { shareContact(d) }
                row(if (d.starred) "Remove from Favorites" else "Add to Favorites") { toggleStar(d) }
                row("Add to Home Screen") { addToHome(d) }
                row("QR Business Card") { showQr(d) }
                if (writableRaws.isNotEmpty()) {
                    row("Move to Another Account") { movePick = true }
                    row("Copy to Another Account") { movePick = false }
                }
                if (d.rawContacts.size > 1) row("Unlink Contacts") { confirmUnlink = true }
            }
        }

        // ---------------- red list
        Group(top = 22.dp) {
            var first = true
            @Composable fun row(label: String, action: () -> Unit) { if (!first) RowDivider(); first = false; ActionRow(label, DangerRed, action) }
            if (d == null && loadedOnce && number.any { it.isDigit() }) {
                if (callerTag == CallerTag.SPAM) row("Not Spam") { markSpam(false) }
                else row("Report Spam") { reportPick = true }
            }
            if (callNumber.isNotBlank()) row(if (callNumber in blocked) "Unblock this Caller" else "Block this Caller") { toggleBlock(callNumber) }
            if (history.isNotEmpty()) row("Delete Call History") { confirmHistoryDelete = true }
            if (d != null) row("Delete Contact") { deleteDialog = true }
        }
        Spacer(Modifier.height(40.dp))
    }

    // ---------------- dialogs
    if (reportPick) {
        val options = if (number in blocked) listOf("Report spam") else listOf("Report spam", "Report and block")
        PickDialog("Report $number as spam?", options, label = { Text(it, color = if (it == "Report spam") Color.White else DangerRed, fontSize = 17.sp) },
            onPick = { reportPick = false; markSpam(true, alsoBlock = it == "Report and block") }, onDismiss = { reportPick = false })
    }

    if (confirmHistoryDelete) {
        ConfirmDialog("Delete call history?", "All ${history.size} calls with this contact will be removed from Recents.", "Delete", true,
            onConfirm = {
                runCatching { history.forEach { h -> context.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} = ?", arrayOf(h.id.toString())) } }
                confirmHistoryDelete = false; refreshKey++
            }, onDismiss = { confirmHistoryDelete = false })
    }

    if (deleteDialog && d != null) {
        val where = d.rawContacts.filter { it.account.isWritable }.map { it.account.title(context) }.distinct().joinToString(", ")
        ConfirmDialog(
            "Delete ${shownName ?: "contact"}?",
            "This removes the contact${if (where.isNotEmpty()) " from: $where" else ""}. You can restore it for 30 days from Recently deleted.",
            "Delete", true,
            onConfirm = {
                deleteDialog = false
                scope.launch(Dispatchers.IO) {
                    val before = ContactTrash.list(context).map { it.key }.toSet()
                    val n = ContactsRepo.deleteContacts(context, listOf(d.id))
                    val added = ContactTrash.list(context).filter { it.key !in before }
                    withContext(Dispatchers.Main) {
                        if (n > 0) {
                            ContactsEvents.pendingUndo = added.takeIf { it.isNotEmpty() }
                            ContactsEvents.pendingMessage = "Deleted ${shownName ?: "contact"}"
                            ContactsEvents.bump(); onClose()
                        } else toast("This contact belongs to an app account and can't be deleted here")
                    }
                }
            }, onDismiss = { deleteDialog = false })
    }

    removeFromRaw?.let { r ->
        ConfirmDialog("Remove from ${r.account.title(context)}?", "Only the copy saved in this account is deleted. The other copies stay.", "Remove", true,
            onConfirm = {
                removeFromRaw = null
                scope.launch(Dispatchers.IO) { ContactsRepo.deleteRawContact(context, r.rawId); withContext(Dispatchers.Main) { ContactsEvents.bump(); refreshKey++ } }
            }, onDismiss = { removeFromRaw = null })
    }

    if (editPick && d != null) {
        PickDialog("Edit which copy?", writableRaws, label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountBadge(it.account); Spacer(Modifier.width(10.dp))
                Column { Text(rawNames[it.rawId].orEmpty().ifBlank { "No name" }, color = Color.White, fontSize = 17.sp); Text(it.account.title(context), color = TextSecondary, fontSize = 13.sp) }
            }
        }, onPick = { editPick = false; onNavigate(ContactsScreen.Editor(rawId = it.rawId, contactId = d.id)) }, onDismiss = { editPick = false })
    }

    if (groupPick && d != null) {
        var groups by remember { mutableStateOf<List<ContactsRepo.GroupInfo>?>(null) } // null while loading
        LaunchedEffect(Unit) {
            groups = withContext(Dispatchers.IO) {
                val accounts = d.rawContacts.map { it.account }
                ContactsRepo.loadGroups(context).filter { g -> g.account in accounts && d.groups.none { x -> x.id == g.id } }
            }
        }
        PickDialog(if (groups?.isEmpty() == true) "No groups to add to. Create one under Lists › Groups." else "Add to group", groups.orEmpty(), label = { Text(it.title + "  ·  " + it.account.title(context), color = Color.White) },
            onPick = { g ->
                groupPick = false
                scope.launch(Dispatchers.IO) { ContactsRepo.addToGroup(context, g.id, g.account, d.id); withContext(Dispatchers.Main) { refreshKey++; ContactsEvents.bump() } }
            }, onDismiss = { groupPick = false })
    }

    movePick?.let { isMove ->
        val src = writableRaws.firstOrNull()
        if (d != null && src != null) {
            var targets by remember { mutableStateOf<List<AccountRef>>(emptyList()) }
            // A SIM keeps only a name and number, so it is offered for copying but not for moving.
            LaunchedEffect(Unit) { targets = withContext(Dispatchers.IO) { ContactsRepo.writableAccounts(context).map { it.ref }.filter { it != src.account && !(isMove && it.isSim) } } }
            PickDialog(if (isMove) "Move to…" else "Copy to…", targets, label = {
                Row(verticalAlignment = Alignment.CenterVertically) { AccountBadge(it); Spacer(Modifier.width(10.dp)); Text(it.title(context), color = Color.White) }
            }, onPick = { target ->
                movePick = null
                scope.launch(Dispatchers.IO) {
                    val newId = if (isMove) ContactsRepo.moveToAccount(context, src.rawId, target) else ContactsRepo.copyToAccount(context, src.rawId, target)
                    withContext(Dispatchers.Main) {
                        if (newId != null) { toast((if (isMove) "Moved to " else "Copied to ") + target.title(context)); ContactsEvents.bump(); if (isMove) onClose() else refreshKey++ }
                        else toast("That account didn't accept the contact")
                    }
                }
            }, onDismiss = { movePick = null })
        } else movePick = null
    }

    if (changeName && d != null && writableRaws.isNotEmpty()) {
        RenameDialog(d.name, writableRaws.first().rawId) { changeName = false; refreshKey++ }
    }

    linkedPick?.let { r ->
        if (d != null) {
            val options = buildList {
                if (r.account.isWritable) { add("Use this name"); add("Edit this contact") }
                add("Unlink from this card")
            }
            PickDialog(rawNames[r.rawId].orEmpty().ifBlank { r.account.title(context) }, options, label = { Text(it, color = Color.White, fontSize = 17.sp) }, onPick = { choice ->
                linkedPick = null
                when (choice) {
                    "Use this name" -> scope.launch(Dispatchers.IO) { ContactsRepo.useName(context, r.rawId); withContext(Dispatchers.Main) { ContactsEvents.bump(); refreshKey++ } }
                    "Edit this contact" -> onNavigate(ContactsScreen.Editor(rawId = r.rawId, contactId = d.id))
                    else -> scope.launch(Dispatchers.IO) {
                        ContactsRepo.separate(context, d.id, r.rawId)
                        withContext(Dispatchers.Main) { toast("Unlinked"); ContactsEvents.bump(); onClose() }
                    }
                }
            }, onDismiss = { linkedPick = null })
        }
    }

    speedDialFor?.let { num ->
        SpeedDialDialog(shownName ?: num, num, myLines) { speedDialFor = null }
    }

    if (speedNumberPick && d != null) {
        PickDialog("Which number for speed dial?", d.phones.distinctBy { SpeedDialRules.line(it.value) }, label = {
            Column { Text(it.value, color = Color.White, fontSize = 16.sp); Text(it.label.lowercase(), color = TextSecondary, fontSize = 12.sp) }
        }, onPick = { speedNumberPick = false; speedDialFor = it.value }, onDismiss = { speedNumberPick = false })
    }

    if (confirmUnlink && d != null) {
        ConfirmDialog("Unlink contacts?", "The copies saved in different accounts will show as separate contacts again.", "Unlink", false,
            onConfirm = {
                confirmUnlink = false
                scope.launch(Dispatchers.IO) { ContactsRepo.unlink(context, d.id); withContext(Dispatchers.Main) { ContactsEvents.bump(); onClose() } }
            }, onDismiss = { confirmUnlink = false })
    }

    qr?.let { bmp ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { qr = null },
            title = { Text(d?.name ?: "QR code") },
            text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Image(bmp.asImageBitmap(), "QR code", modifier = Modifier.size(260.dp))
                Text("Scan with another phone to save this contact", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            } },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { qr = null }) { Text("Done") } }
        )
    }
}

/** A grouped card with 18 dp of space above it, like the sections of the iPhone contact card. */
@Composable
private fun Group(top: androidx.compose.ui.unit.Dp = 18.dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = top)) { Card(content = content) }
}

/** Small grey label over a value, e.g. "mobile" over a phone number. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FieldRow(
    label: String, value: String, valueColor: Color,
    onClick: (() -> Unit)? = null, onLongClick: (() -> Unit)? = null,
    trailing: @Composable (androidx.compose.foundation.layout.RowScope.() -> Unit) = {}
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null || onLongClick != null) Modifier.combinedClickable(onClick = { onClick?.invoke() }, onLongClick = onLongClick) else Modifier)
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            if (label.isNotBlank()) Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(value, color = valueColor, fontSize = 17.sp, lineHeight = 22.sp)
        }
        trailing()
    }
}

@Composable
private fun ActionRow(label: String, tint: Color = AccentBlue, onClick: () -> Unit) {
    Text(
        label, color = tint, fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 13.dp)
    )
}

@Composable
private fun ActionTile(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = if (enabled) AccentBlue else Color(0xFF48484A)
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(RowBg).clickable(enabled = enabled) { onClick() }.padding(top = 11.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(25.dp))
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = tint)
    }
}
