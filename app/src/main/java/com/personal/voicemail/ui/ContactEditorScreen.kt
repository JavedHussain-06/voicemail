package com.personal.voicemail.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Relation
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.contacts.AccountRef
import com.personal.voicemail.contacts.AddressValue
import com.personal.voicemail.contacts.ContactDraft
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.LabeledValue
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private class EditorState {
    var prefix by mutableStateOf(""); var first by mutableStateOf(""); var middle by mutableStateOf("")
    var last by mutableStateOf(""); var suffix by mutableStateOf(""); var nickname by mutableStateOf("")
    var company by mutableStateOf(""); var title by mutableStateOf(""); var notes by mutableStateOf("")
    val phones = mutableStateListOf<LabeledValue>(); val emails = mutableStateListOf<LabeledValue>()
    val addresses = mutableStateListOf<AddressValue>(); val events = mutableStateListOf<LabeledValue>()
    val websites = mutableStateListOf<LabeledValue>(); val ims = mutableStateListOf<LabeledValue>()
    val relations = mutableStateListOf<LabeledValue>()
    var photo by mutableStateOf<ByteArray?>(null); var photoChanged by mutableStateOf(false)
    var initialized = false

    fun load(d: ContactDraft) {
        prefix = d.prefix; first = d.first; middle = d.middle; last = d.last; suffix = d.suffix; nickname = d.nickname
        company = d.company; title = d.title; notes = d.notes
        phones.addAll(d.phones); emails.addAll(d.emails); addresses.addAll(d.addresses); events.addAll(d.events)
        websites.addAll(d.websites); ims.addAll(d.ims); relations.addAll(d.relations)
    }

    fun toDraft(): ContactDraft = ContactDraft().also { d ->
        d.prefix = prefix; d.first = first; d.middle = middle; d.last = last; d.suffix = suffix; d.nickname = nickname
        d.company = company; d.title = title; d.notes = notes
        d.phones.addAll(phones); d.emails.addAll(emails); d.addresses.addAll(addresses); d.events.addAll(events)
        d.websites.addAll(websites); d.ims.addAll(ims); d.relations.addAll(relations)
        d.photo = photo; d.photoChanged = photoChanged
    }

    fun signature(): String = listOf(prefix, first, middle, last, suffix, nickname, company, title, notes,
        phones.joinToString { "${it.type}:${it.label}:${it.value}" }, emails.joinToString { "${it.type}:${it.label}:${it.value}" },
        addresses.joinToString { it.toString() }, events.joinToString { "${it.type}:${it.value}" }, websites.joinToString { it.value },
        ims.joinToString { it.value }, relations.joinToString { it.value }, photoChanged.toString()).joinToString("|")
}

private val PHONE_TYPES = listOf(2, 1, 3, 17, 4, 5, 6, 18, 12, 10, 8, 9, 7, 19, 20, 13, 14, 11, 15, 16, 0)
private val EMAIL_TYPES = listOf(1, 2, 4, 3, 0)
private val ADDRESS_TYPES = listOf(1, 2, 3, 0)
private val EVENT_TYPES = listOf(3, 1, 2, 0)
private val RELATION_TYPES = listOf(14, 10, 5, 8, 9, 3, 2, 13, 6, 7, 1, 11, 12, 4, 0)
private val IM_PROTOCOLS = listOf(5, 3, 0, 1, 2, 4, 6, 7, 8, -1)

private fun decodePhoto(context: android.content.Context, uri: Uri): ByteArray? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (opts.outWidth / sample > 1024 || opts.outHeight / sample > 1024) sample *= 2
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val side = minOf(bmp.width, bmp.height)
    val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    val out = ByteArrayOutputStream()
    square.compress(Bitmap.CompressFormat.JPEG, 90, out)
    out.toByteArray()
}.getOrNull()

/** Create a contact (rawId == null) or edit the copy saved in one account. */
@Composable
fun ContactEditorScreen(
    rawId: Long?, prefillNumber: String?, prefillName: String?,
    onClose: () -> Unit,
    profile: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st = remember { EditorState() }
    var baseline by remember { mutableStateOf<String?>(null) }
    var accounts by remember { mutableStateOf<List<AccountRef>>(emptyList()) }
    var account by remember { mutableStateOf<AccountRef?>(null) }
    var accountPick by remember { mutableStateOf(false) }
    var moreNames by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var photoBmp by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit) {
        if (st.initialized) return@LaunchedEffect
        st.initialized = true
        withContext(Dispatchers.IO) {
            val infos = ContactsRepo.writableAccounts(context)
            val acc = infos.map { it.ref }
            var editAccount: AccountRef? = null
            if (profile) {
                val mine = ContactsRepo.loadMyCard(context)
                if (mine != null) { st.load(mine); st.photo = mine.photo }
            } else if (rawId != null) {
                st.load(ContactsRepo.draftFromRaw(context, rawId))
                ContactsRepo.loadRawPhoto(context, rawId)?.let { st.photo = it }
                editAccount = ContactsRepo.loadRawAccount(context, rawId)
            } else {
                if (!prefillName.isNullOrBlank()) st.first = prefillName
                if (!prefillNumber.isNullOrBlank()) st.phones.add(LabeledValue(Phone.TYPE_MOBILE, "", prefillNumber))
            }
            val stored = AccountRef.fromKey(ContactsPrefs.defaultAccountKey(context))
            // With no default chosen, start on an account that is switched on (the busiest Google one), so a new
            // contact never disappears into a hidden account.
            val hidden = ContactsPrefs.effectiveHidden(context, ContactsRepo.loadAccounts(context))
            val visible = infos.filter { it.ref.key !in hidden }
            val usual = visible.filter { it.ref.isGoogle }.maxByOrNull { it.count } ?: visible.firstOrNull()
            val initial = editAccount ?: acc.firstOrNull { it == stored } ?: usual?.ref ?: acc.firstOrNull() ?: AccountRef(null, null)
            withContext(Dispatchers.Main) {
                accounts = acc; account = initial
                if (st.phones.isEmpty() && rawId == null) st.phones.add(LabeledValue(Phone.TYPE_MOBILE, "", ""))
                if (st.middle.isNotEmpty() || st.prefix.isNotEmpty() || st.suffix.isNotEmpty()) moreNames = true
                st.photo?.let { photoBmp = BitmapFactory.decodeByteArray(it, 0, it.size) }
                baseline = st.signature()
            }
        }
    }

    val dirty = baseline != null && st.signature() != baseline
    BackHandler { if (dirty) discard = true else onClose() }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val bytes = decodePhoto(context, uri)
            withContext(Dispatchers.Main) {
                if (bytes != null) { st.photo = bytes; st.photoChanged = true; photoBmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                else Toast.makeText(context, "Couldn't read that picture", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun save() {
        val d = st.toDraft()
        val hasContent = d.displayName().isNotBlank() || d.phones.any { it.value.isNotBlank() } || d.emails.any { it.value.isNotBlank() } || d.company.isNotBlank()
        if (!hasContent) { Toast.makeText(context, "Add a name, number or email first", Toast.LENGTH_SHORT).show(); return }
        saving = true
        scope.launch(Dispatchers.IO) {
            val ok = if (profile) ContactsRepo.saveMyCard(context, d)
            else if (rawId != null) ContactsRepo.updateRawContact(context, rawId, d)
            else ContactsRepo.createContact(context, d, account ?: AccountRef(null, null)) != null
            withContext(Dispatchers.Main) {
                saving = false
                if (ok) { ContactsEvents.bump(); Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show(); onClose() }
                else Toast.makeText(context, "Couldn't save. Is contacts permission allowed?", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding().navigationBarsPadding()
    ) {
        // navigation bar: Cancel, title, Done
        Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            NavText("Cancel") { if (dirty) discard = true else onClose() }
            Text(if (profile) "My Card" else if (rawId == null) "New Contact" else "Edit Contact", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.weight(1f))
            NavText(if (saving) "Saving…" else "Done", enabled = !saving, bold = true) { save() }
        }
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            // photo
            Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(112.dp).clip(CircleShape)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFA6ADBB), Color(0xFF7C8493))))
                        .clickable { photoPicker.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    val b = photoBmp
                    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(112.dp), contentScale = ContentScale.Crop)
                    else Icon(Sf.Person, "Add photo", tint = Color.White, modifier = Modifier.size(54.dp))
                }
                Row {
                    NavText(if (photoBmp == null) "Add Photo" else "Change Photo") { photoPicker.launch("image/*") }
                    if (photoBmp != null) NavText("Remove", tint = DangerRed) { st.photo = null; st.photoChanged = true; photoBmp = null }
                }
            }

            // names
            Gap(8.dp)
            Card {
                if (moreNames) { Line { FieldInput(st.prefix, { st.prefix = it }, "Name prefix", Modifier.fillMaxWidth(), plain = true) }; RowDivider() }
                Line { FieldInput(st.first, { st.first = it }, "First name", Modifier.fillMaxWidth(), plain = true) }
                if (moreNames) { RowDivider(); Line { FieldInput(st.middle, { st.middle = it }, "Middle name", Modifier.fillMaxWidth(), plain = true) } }
                RowDivider()
                Line { FieldInput(st.last, { st.last = it }, "Last name", Modifier.fillMaxWidth(), plain = true) }
                if (moreNames) { RowDivider(); Line { FieldInput(st.suffix, { st.suffix = it }, "Name suffix", Modifier.fillMaxWidth(), plain = true) } }
                RowDivider()
                Line { FieldInput(st.nickname, { st.nickname = it }, "Nickname", Modifier.fillMaxWidth(), plain = true) }
                RowDivider()
                Line { FieldInput(st.company, { st.company = it }, "Company", Modifier.fillMaxWidth(), plain = true) }
                RowDivider()
                Line { FieldInput(st.title, { st.title = it }, "Job title", Modifier.fillMaxWidth(), plain = true) }
                if (!moreNames) {
                    RowDivider()
                    Text("Show more name fields", color = AccentBlue, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().clickable { moreNames = true }.padding(horizontal = 16.dp, vertical = 12.dp))
                }
            }

            // account (the owner's card always stays on this phone)
            if (!profile) Gap(18.dp)
            if (!profile) Card {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 46.dp).then(if (rawId == null) Modifier.clickable { accountPick = true } else Modifier).padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (rawId == null) "Save to" else "Saved in", color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    account?.let { AccountBadge(it, size = 20.dp) }
                    Spacer(Modifier.width(7.dp))
                    Text(account?.title(context) ?: "…", color = TextSecondary, fontSize = 17.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 190.dp))
                    if (rawId == null) Icon(Sf.Chevron, null, tint = Color(0xFF636366), modifier = Modifier.padding(start = 6.dp).size(18.dp))
                }
            }

            LabeledSection("phone", "Phone", st.phones, PHONE_TYPES, KeyboardType.Phone, Phone.TYPE_MOBILE) { t, l -> Phone.getTypeLabel(context.resources, t, l).toString() }
            LabeledSection("email", "Email", st.emails, EMAIL_TYPES, KeyboardType.Email, Email.TYPE_HOME) { t, l -> Email.getTypeLabel(context.resources, t, l).toString() }

            // addresses
            Gap(18.dp)
            Card {
                st.addresses.forEachIndexed { i, a ->
                    if (i > 0) RowDivider()
                    Column(Modifier.padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MinusButton { st.addresses.removeAt(i) }
                            Spacer(Modifier.width(10.dp))
                            LabelButton(StructuredPostal.getTypeLabel(context.resources, a.type, a.label).toString(), ADDRESS_TYPES, { StructuredPostal.getTypeLabel(context.resources, it, "Custom").toString() },
                                { t, l -> st.addresses[i] = a.copy(type = t, label = l ?: "") })
                        }
                        Column(Modifier.padding(start = 32.dp)) {
                            FieldInput(a.street, { st.addresses[i] = a.copy(street = it, formatted = "") }, "Street", Modifier.fillMaxWidth(), plain = true)
                            RowDivider(0.dp)
                            FieldInput(a.city, { st.addresses[i] = a.copy(city = it, formatted = "") }, "City", Modifier.fillMaxWidth(), plain = true)
                            RowDivider(0.dp)
                            FieldInput(a.region, { st.addresses[i] = a.copy(region = it, formatted = "") }, "State / region", Modifier.fillMaxWidth(), plain = true)
                            RowDivider(0.dp)
                            FieldInput(a.postcode, { st.addresses[i] = a.copy(postcode = it, formatted = "") }, "Postcode", Modifier.fillMaxWidth(), plain = true)
                            RowDivider(0.dp)
                            FieldInput(a.country, { st.addresses[i] = a.copy(country = it, formatted = "") }, "Country", Modifier.fillMaxWidth(), plain = true)
                        }
                    }
                }
                if (st.addresses.isNotEmpty()) RowDivider()
                AddRow("add address") { st.addresses.add(AddressValue(StructuredPostal.TYPE_HOME, "", "", "", "", "", "", "")) }
            }

            LabeledSection("birthday or date", "Date (YYYY-MM-DD)", st.events, EVENT_TYPES, KeyboardType.Text, Event.TYPE_BIRTHDAY) { t, l -> Event.getTypeLabel(context.resources, t, l).toString() }
            LabeledSection("website", "Website", st.websites, null, KeyboardType.Uri, 1) { _, _ -> "website" }
            LabeledSection("chat", "Username or ID", st.ims, IM_PROTOCOLS, KeyboardType.Text, Im.PROTOCOL_GOOGLE_TALK) { t, l -> Im.getProtocolLabel(context.resources, t, l).toString() }
            LabeledSection("related person", "Name", st.relations, RELATION_TYPES, KeyboardType.Text, Relation.TYPE_FRIEND) { t, l -> Relation.getTypeLabel(context.resources, t, l).toString() }

            Gap(18.dp)
            Card {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("Notes", color = TextSecondary, fontSize = 13.sp)
                    FieldInput(st.notes, { st.notes = it }, "Add a note", Modifier.fillMaxWidth().heightIn(min = 56.dp), singleLine = false, plain = true)
                }
            }
        }
    }

    if (accountPick) {
        PickDialog("Save to", accounts, label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountBadge(it); Spacer(Modifier.width(10.dp))
                Column { Text(it.title(context), color = Color.White); Text(it.kindLabel(), color = TextSecondary, fontSize = 12.sp) }
                Spacer(Modifier.weight(1f))
                if (it == account) Icon(Icons.Default.Check, null, tint = AccentBlue)
            }
        }, onPick = { account = it; accountPick = false }, onDismiss = { accountPick = false })
    }

    if (discard) {
        ConfirmDialog("Discard changes?", "Your edits will be lost.", "Discard", true, onConfirm = { discard = false; onClose() }, onDismiss = { discard = false })
    }
}

@Composable
private fun Line(content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
}

/** The red "minus" button that removes a row. */
@Composable
private fun MinusButton(onClick: () -> Unit) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(DangerRed).clickable { onClick() }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 11.dp, height = 2.2.dp).clip(RoundedCornerShape(1.dp)).background(Color.White))
    }
}

/** The green "plus" row that adds a field, e.g. "add phone". */
@Composable
private fun AddRow(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { onClick() }.padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(SwitchGreen), contentAlignment = Alignment.Center) {
            Icon(Sf.Plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Color.White, fontSize = 17.sp)
    }
}

/** The label chip ("mobile", "home"…) that opens a list of labels plus Custom. */
@Composable
private fun LabelButton(current: String, types: List<Int>, nameOf: (Int) -> String, onPick: (Int, String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = true }.padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(current.lowercase(), color = AccentBlue, fontSize = 17.sp)
        Icon(Sf.Chevron, null, tint = Color(0xFF636366), modifier = Modifier.padding(start = 4.dp).size(14.dp))
    }
    if (open) PickDialog("Label", types, label = { Text(nameOf(it), color = Color.White, fontSize = 17.sp) }, onPick = { t ->
        open = false
        if (t == 0 || t == -1) { customText = ""; custom = true } else onPick(t, null)
    }, onDismiss = { open = false })
    if (custom) {
        AlertDialog(
            onDismissRequest = { custom = false },
            containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
            title = { Text("Custom label", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = { FieldInput(customText, { customText = it }, "Label name", Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { if (customText.isNotBlank()) { onPick(if (types.contains(-1)) -1 else 0, customText.trim()); custom = false } }) { Text("OK", color = AccentBlue, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("Cancel", color = AccentBlue) } }
        )
    }
}

@Composable
private fun LabeledSection(
    addLabel: String, placeholder: String, list: MutableList<LabeledValue>, types: List<Int>?, keyboard: KeyboardType,
    defaultType: Int, nameOf: (Int, String) -> String
) {
    Gap(18.dp)
    Card {
        list.forEachIndexed { i, v ->
            if (i > 0) RowDivider()
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                MinusButton { list.removeAt(i) }
                Spacer(Modifier.width(8.dp))
                if (types != null) {
                    LabelButton(nameOf(v.type, v.label), types, { nameOf(it, "Custom") }, { t, l -> list[i] = v.copy(type = t, label = l ?: "") })
                    Box(Modifier.width(0.5.dp).height(26.dp).background(Divider))
                    Spacer(Modifier.width(12.dp))
                }
                FieldInput(v.value, { list[i] = v.copy(value = it) }, placeholder, Modifier.weight(1f), KeyboardOptions(keyboardType = keyboard), plain = true)
            }
        }
        if (list.isNotEmpty()) RowDivider()
        AddRow("add $addLabel") { list.add(LabeledValue(defaultType, "", "")) }
    }
}
