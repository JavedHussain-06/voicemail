package com.personal.voicemail.ui

import com.personal.voicemail.contacts.SpeedDialRules
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.contacts.AccountInfo
import com.personal.voicemail.contacts.AccountRef
import com.personal.voicemail.contacts.ContactRow
import com.personal.voicemail.contacts.foldAppCopies
import com.personal.voicemail.contacts.ContactTrash
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.ContactsScreen
import com.personal.voicemail.contacts.TrashEntry
import com.personal.voicemail.contacts.VCardParser
import com.personal.voicemail.ui.screens.SearchField
import com.personal.voicemail.ui.screens.matchesSearch
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun toast(c: Context, s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()

// =====================================================================================================
// Contact picker (single or multiple)
// =====================================================================================================

@Composable
fun ContactPickerDialog(
    title: String, single: Boolean, filter: (ContactRow) -> Boolean = { true },
    note: (ContactRow) -> String? = { null },
    onDismiss: () -> Unit, onPicked: (List<ContactRow>) -> Unit
) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<ContactRow>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<Long>() }
    LaunchedEffect(Unit) { rows = withContext(Dispatchers.IO) { visibleContacts(context, ContactsPrefs.sortByLast(context)) } }
    val shown = remember(rows, query) { rows.filter(filter).filter { matchesSearch(query, it.name, it.numbers.joinToString(" ")) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
        title = { Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.height(380.dp)) {
                SearchField(query, { query = it }, "Search")
                LazyColumn(Modifier.weight(1f)) {
                    items(shown, key = { it.id }) { r ->
                        Row(Modifier.fillMaxWidth().clickable {
                            if (single) onPicked(listOf(r)) else if (r.id in chosen) chosen.remove(r.id) else chosen.add(r.id)
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(r.name, r.photoThumb, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (r.firstNumber.isNotEmpty()) Text(r.firstNumber, color = TextSecondary, fontSize = 12.sp)
                                note(r)?.let { Text(it, color = AccentBlue, fontSize = 12.sp) }
                            }
                            if (!single) Box(Modifier.size(22.dp).clip(CircleShape).background(if (r.id in chosen) AccentBlue else Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                                if (r.id in chosen) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { if (!single) TextButton(onClick = { onPicked(rows.filter { it.id in chosen }) }, enabled = chosen.isNotEmpty()) { Text("Add (${chosen.size})", color = if (chosen.isNotEmpty()) AccentBlue else TextSecondary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AccentBlue) } }
    )
}

@Composable
private fun TextPromptDialog(title: String, initial: String, hint: String, confirm: String, keyboard: KeyboardType = KeyboardType.Text, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { FieldInput(text, { text = it }, hint, Modifier.fillMaxWidth(), KeyboardOptions(keyboardType = keyboard)) },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) onOk(text.trim()) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// =====================================================================================================
// Groups
// =====================================================================================================

@Composable
fun GroupsScreen(onBack: () -> Unit, onNavigate: (ContactsScreen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<ContactsRepo.GroupInfo>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<AccountRef>>(emptyList()) }
    var create by remember { mutableStateOf(false) }
    var createName by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<ContactsRepo.GroupInfo?>(null) }
    var delete by remember { mutableStateOf<ContactsRepo.GroupInfo?>(null) }
    var menuFor by remember { mutableStateOf<Long?>(null) }
    val version = ContactsEvents.version
    LaunchedEffect(version) {
        withContext(Dispatchers.IO) {
            val g = ContactsRepo.loadGroups(context); val a = ContactsRepo.writableAccounts(context).map { it.ref }
            withContext(Dispatchers.Main) { groups = g; accounts = a }
        }
    }
    ContactsPage("Groups", onBack, actions = { BarIcon(Sf.Plus, "New group") { create = true } }) {
        if (groups.isEmpty()) EmptyState("No groups yet. Tap + to create one.")
        else Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            groups.groupBy { it.account.key }.forEach { (_, list) ->
                SectionLabel(list.first().account.title(context))
                Card {
                    list.forEachIndexed { i, g ->
                        if (i > 0) RowDivider()
                        Row(Modifier.fillMaxWidth().clickable { onNavigate(ContactsScreen.GroupMembers(g.id)) }.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(g.title, color = Color.White, fontSize = 17.sp); Text("${g.count} contact${if (g.count == 1) "" else "s"}", color = TextSecondary, fontSize = 13.sp) }
                            Box {
                                BarIcon(Sf.MoreCircle, "Group options") { menuFor = g.id }
                                MoreMenu(menuFor == g.id, { menuFor = null }, buildList {
                                    if (g.systemId.isNullOrEmpty()) { add("Rename" to { rename = g }); add("Delete group" to { delete = g }) }
                                    else add("Built-in group" to {})
                                })
                            }
                        }
                    }
                }
            }
        }
    }
    if (create) TextPromptDialog("New group", "", "Group name", "Next", onDismiss = { create = false }) { createName = it; create = false }
    createName?.let { name ->
        PickDialog("Create in…", accounts, label = {
            Row(verticalAlignment = Alignment.CenterVertically) { AccountBadge(it); Spacer(Modifier.width(10.dp)); Text(it.title(context), color = Color.White) }
        }, onPick = { acc ->
            createName = null
            scope.launch(Dispatchers.IO) {
                val ok = ContactsRepo.createGroup(context, name, acc)
                withContext(Dispatchers.Main) { toast(context, if (ok) "Group created" else "Couldn't create the group"); ContactsEvents.bump() }
            }
        }, onDismiss = { createName = null })
    }
    rename?.let { g ->
        TextPromptDialog("Rename group", g.title, "Group name", "Rename", onDismiss = { rename = null }) { n ->
            rename = null
            scope.launch(Dispatchers.IO) { ContactsRepo.renameGroup(context, g.id, n); withContext(Dispatchers.Main) { ContactsEvents.bump() } }
        }
    }
    delete?.let { g ->
        ConfirmDialog("Delete group \"${g.title}\"?", "The contacts stay. Only the group is removed.", "Delete", true, onConfirm = {
            delete = null
            scope.launch(Dispatchers.IO) { ContactsRepo.deleteGroup(context, g.id); withContext(Dispatchers.Main) { ContactsEvents.bump() } }
        }, onDismiss = { delete = null })
    }
}

@Composable
fun GroupMembersScreen(groupId: Long, onBack: () -> Unit, onOpenContact: (ContactRow) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var group by remember { mutableStateOf<ContactsRepo.GroupInfo?>(null) }
    var members by remember { mutableStateOf<List<ContactRow>>(emptyList()) }
    var add by remember { mutableStateOf(false) }
    val version = ContactsEvents.version
    LaunchedEffect(groupId, version) {
        withContext(Dispatchers.IO) {
            val g = ContactsRepo.loadGroups(context).firstOrNull { it.id == groupId }
            val ids = ContactsRepo.groupMembers(context, groupId).toSet()
            val all = ContactsRepo.loadList(context, ContactsPrefs.sortByLast(context)).filter { it.id in ids }
            withContext(Dispatchers.Main) { group = g; members = all }
        }
    }
    ContactsPage(group?.title ?: "Group", onBack, backLabel = "Groups", actions = {
        val numbers = members.mapNotNull { it.numbers.firstOrNull() }
        if (numbers.isNotEmpty()) BarIcon(Sf.Message, "Message group") {
            runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + numbers.joinToString(";") { Uri.encode(it) }))) }
        }
        BarIcon(Sf.Plus, "Add members") { add = true }
    }) {
        if (members.isEmpty()) EmptyState("No contacts in this group")
        else LazyColumn(Modifier.fillMaxSize()) {
            items(members, key = { it.id }) { r ->
                Row(Modifier.fillMaxWidth().clickable { onOpenContact(r) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.name, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (r.firstNumber.isNotEmpty()) Text(r.firstNumber, color = TextSecondary, fontSize = 13.sp)
                    }
                    BarIcon(Sf.Close, "Remove from group", TextSecondary) {
                        scope.launch(Dispatchers.IO) { ContactsRepo.removeFromGroup(context, groupId, r.id); withContext(Dispatchers.Main) { ContactsEvents.bump() } }
                    }
                }
                RowDivider()
            }
        }
    }
    if (add) {
        val g = group
        ContactPickerDialog("Add to ${g?.title ?: "group"}", single = false,
            filter = { r -> r.id !in members.map { it.id } && (g == null || r.accounts.contains(g.account)) },
            onDismiss = { add = false }, onPicked = { picked ->
                add = false
                scope.launch(Dispatchers.IO) {
                    var n = 0
                    if (g != null) picked.forEach { if (ContactsRepo.addToGroup(context, groupId, g.account, it.id)) n++ }
                    withContext(Dispatchers.Main) { toast(context, "Added $n contact${if (n == 1) "" else "s"}"); ContactsEvents.bump() }
                }
            })
    }
}

// =====================================================================================================
// Recently deleted
// =====================================================================================================

@Composable
fun TrashScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }
    var emptyAll by remember { mutableStateOf(false) }
    var forever by remember { mutableStateOf<TrashEntry?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) { entries = withContext(Dispatchers.IO) { ContactTrash.list(context) } }
    val fmt = remember { SimpleDateFormat("d MMM yyyy", Locale.getDefault()) }
    ContactsPage("Recently Deleted", onBack, actions = {
        if (entries.isNotEmpty()) NavText("Delete All") { emptyAll = true }
    }) {
        Text("Contacts are kept here for 30 days, then removed for good.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
        if (entries.isEmpty()) EmptyState("Nothing here")
        else Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            Card {
                entries.forEachIndexed { i, e ->
                    if (i > 0) RowDivider()
                    val acc = AccountRef.fromKey(e.accountKey)
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${ContactTrash.daysLeft(e)} days left" + (acc?.let { " · " + it.title(context) } ?: ""), color = TextSecondary, fontSize = 13.sp)
                        }
                        NavText("Recover") {
                            scope.launch(Dispatchers.IO) {
                                val id = ContactTrash.restore(context, e)
                                withContext(Dispatchers.Main) { toast(context, if (id != null) "Restored ${e.name}" else "Couldn't restore"); ContactsEvents.bump(); tick++ }
                            }
                        }
                        BarIcon(Sf.Trash, "Delete forever", DangerRed) { forever = e }
                    }
                }
            }
        }
    }
    if (emptyAll) ConfirmDialog("Empty Recently deleted?", "All ${entries.size} contacts will be removed for good.", "Empty", true,
        onConfirm = { ContactTrash.clear(context); emptyAll = false; tick++ }, onDismiss = { emptyAll = false })
    forever?.let { e -> ConfirmDialog("Delete ${e.name} for good?", "This can't be undone.", "Delete forever", true,
        onConfirm = { ContactTrash.remove(context, e.key); forever = null; tick++ }, onDismiss = { forever = null }) }
}

// =====================================================================================================
// Merge duplicates
// =====================================================================================================

@Composable
fun DuplicatesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<List<ContactRow>>?>(null) }
    var tick by remember { mutableStateOf(0) }
    var mergeNames by remember { mutableStateOf<Pair<List<ContactsRepo.NameChoice>, Long>?>(null) }
    val version = ContactsEvents.version
    LaunchedEffect(tick, version) {
        groups = withContext(Dispatchers.IO) {
            // Only contacts the user can see: skip the per-app copies (WhatsApp, Meet, Telegram) that always repeat names.
            ContactsRepo.findDuplicates(ContactsRepo.loadList(context, false).filter { r -> r.accounts.isEmpty() || r.accounts.any { it.isWritable } })
        }
    }
    ContactsPage("Duplicates Found", onBack, actions = {
        if (!groups.isNullOrEmpty()) NavText("Merge All") {
            val g = groups.orEmpty()
            scope.launch(Dispatchers.IO) {
                g.forEach { ContactsRepo.link(context, it.map { r -> r.id }) }
                withContext(Dispatchers.Main) { toast(context, "Merged ${g.size} groups of duplicates"); ContactsEvents.bump(); tick++ }
            }
        }
    }) {
        val g = groups
        when {
            g == null -> EmptyState("Looking for duplicates…")
            g.isEmpty() -> EmptyState("No duplicates found")
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
                Text("Merging links contacts into one card. Nothing is deleted.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp))
                g.forEach { group ->
                    Gap(10.dp)
                    Card {
                        group.forEachIndexed { i, r ->
                            if (i > 0) RowDivider()
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.name, color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.numbers.joinToString(", ").ifEmpty { "No number" }, color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                r.accounts.filter { it.isWritable }.distinctBy { it.key }.forEach { AccountBadge(it, Modifier.padding(start = 3.dp), 18.dp) }
                            }
                        }
                        RowDivider()
                        Text("Merge", color = AccentBlue, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().clickable {
                            scope.launch(Dispatchers.IO) {
                                val ids = group.map { it.id }
                                val choices = ContactsRepo.nameChoices(context, ids)
                                val ok = ContactsRepo.link(context, ids)
                                withContext(Dispatchers.Main) {
                                    toast(context, if (ok) "Merged" else "Couldn't merge these")
                                    if (ok && choices.size > 1) mergeNames = choices to choices.first().rawId
                                    ContactsEvents.bump(); tick++
                                }
                            }
                        }.padding(14.dp))
                    }
                }
            }
        }
    }
    mergeNames?.let { (choices, rawId) -> MergeNameDialog(choices, rawId) { mergeNames = null } }
}

// =====================================================================================================
// Import / Export
// =====================================================================================================

private fun csvEscape(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

/** What the contacts list shows: hidden accounts (by default Telegram, Meet, WhatsApp…) stay out of exports and pickers. */
private fun visibleContacts(context: Context, sortByLast: Boolean = false): List<ContactRow> {
    val hidden = ContactsPrefs.effectiveHidden(context, ContactsRepo.loadAccounts(context))
    return foldAppCopies(ContactsRepo.loadList(context, sortByLast)).filter { r -> r.accounts.isEmpty() || r.accounts.any { it.key !in hidden } }
}

@Composable
fun ImportExportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf<List<AccountInfo>>(emptyList()) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var copyFrom by remember { mutableStateOf<AccountRef?>(null) }
    var pickSource by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { accounts = withContext(Dispatchers.IO) { ContactsRepo.loadAccounts(context) } }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            val text = runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            withContext(Dispatchers.Main) { if (text.isNullOrBlank()) toast(context, "Couldn't read that file") else pendingImport = text }
        }
    }
    val exportVcf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        if (uri != null) {
            busy = "Exporting…"
            scope.launch(Dispatchers.IO) {
                val keys = visibleContacts(context).map { it.lookupKey }.filter { it.isNotEmpty() }
                var n = 0
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        keys.chunked(40).forEach { chunk ->
                            ContactsRepo.vcardUri(chunk)?.let { u -> context.contentResolver.openInputStream(u)?.use { it.copyTo(out) } }
                            n += chunk.size
                        }
                    }
                }
                withContext(Dispatchers.Main) { busy = null; toast(context, "Exported $n contacts") }
            }
        }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            busy = "Exporting…"
            scope.launch(Dispatchers.IO) {
                val rows = visibleContacts(context)
                var n = 0
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { w ->
                        w.write("Name,Given Name,Family Name,Phone 1 - Value,Phone 2 - Value,E-mail 1 - Value,Organization 1 - Name,Organization 1 - Title,Notes\n")
                        rows.forEach { r ->
                            val d = ContactsRepo.loadDetail(context, r.id) ?: return@forEach
                            w.write(listOf(d.name, d.first, d.last, d.phones.getOrNull(0)?.value.orEmpty(), d.phones.getOrNull(1)?.value.orEmpty(),
                                d.emails.getOrNull(0)?.value.orEmpty(), d.company, d.title, d.notes).joinToString(",") { csvEscape(it) } + "\n")
                            n++
                        }
                    }
                }
                withContext(Dispatchers.Main) { busy = null; toast(context, "Exported $n contacts") }
            }
        }
    }

    ContactsPage("Import / Export", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            if (busy != null) Text(busy!!, color = AccentBlue, modifier = Modifier.padding(20.dp))
            SectionLabel("Import")
            Card {
                NavRow("Import from .vcf file", "Contacts from another phone, Outlook or iCloud", Icons.Default.FileDownload) {
                    importLauncher.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "text/plain", "*/*"))
                }
            }
            SectionLabel("Export")
            Card {
                NavRow("Export all to .vcf file", "Backup that any phone can import", Icons.Default.FileUpload) { exportVcf.launch("contacts.vcf") }
                RowDivider()
                NavRow("Export all to .csv file", "For Excel and Google Contacts on the web", Icons.Default.FileUpload) { exportCsv.launch("contacts.csv") }
            }
            SectionLabel("Copy between accounts")
            Card { NavRow("Copy contacts…", "Copy everything saved in one account into another", Icons.Default.ContentCopy) { pickSource = true } }
            SectionLabel("SIM contacts")
            Text("Contacts stored on a SIM card appear in your list with a green S badge. Android doesn't let apps other than the system Contacts app read the SIM directly.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
        }
    }

    pendingImport?.let { text ->
        val drafts = remember(text) { VCardParser.parse(text) }
        var targets by remember { mutableStateOf<List<AccountRef>>(emptyList()) }
        LaunchedEffect(Unit) { targets = withContext(Dispatchers.IO) { ContactsRepo.writableAccounts(context).map { it.ref } } }
        if (drafts.isEmpty()) { toast(context, "No contacts found in that file"); pendingImport = null }
        else PickDialog("Import ${drafts.size} contact${if (drafts.size == 1) "" else "s"} to…", targets, label = {
            Row(verticalAlignment = Alignment.CenterVertically) { AccountBadge(it); Spacer(Modifier.width(10.dp)); Text(it.title(context), color = Color.White) }
        }, onPick = { acc ->
            pendingImport = null; busy = "Importing…"
            scope.launch(Dispatchers.IO) {
                var n = 0
                drafts.forEach { if (ContactsRepo.createContact(context, it, acc) != null) n++ }
                withContext(Dispatchers.Main) { busy = null; toast(context, "Imported $n of ${drafts.size}"); ContactsEvents.bump() }
            }
        }, onDismiss = { pendingImport = null })
    }

    if (pickSource) PickDialog("Copy from…", accounts.filter { it.ref.isWritable && it.count > 0 }, label = {
        Row(verticalAlignment = Alignment.CenterVertically) { AccountBadge(it.ref); Spacer(Modifier.width(10.dp)); Text(it.ref.title(context) + "  (${it.count})", color = Color.White) }
    }, onPick = { copyFrom = it.ref; pickSource = false }, onDismiss = { pickSource = false })

    copyFrom?.let { src ->
        PickDialog("Copy ${src.title(context)} contacts to…", accounts.filter { it.ref.isWritable && it.ref != src }, label = {
            Row(verticalAlignment = Alignment.CenterVertically) { AccountBadge(it.ref); Spacer(Modifier.width(10.dp)); Text(it.ref.title(context), color = Color.White) }
        }, onPick = { t ->
            copyFrom = null; busy = "Copying…"
            scope.launch(Dispatchers.IO) {
                val raws = ContactsRepo.rawIdsInAccount(context, src)
                var n = 0
                raws.forEach { if (ContactsRepo.copyToAccount(context, it, t.ref) != null) n++ }
                withContext(Dispatchers.Main) { busy = null; toast(context, "Copied $n of ${raws.size}"); ContactsEvents.bump() }
            }
        }, onDismiss = { copyFrom = null })
    }
}

// =====================================================================================================
// Blocked numbers
// =====================================================================================================

@Composable
fun BlockedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var numbers by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    var add by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tick) {
        withContext(Dispatchers.IO) {
            val out = ArrayList<Pair<Long, String>>()
            val err = runCatching {
                context.contentResolver.query(BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                    arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ID, BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null)?.use { c ->
                    while (c.moveToNext()) out.add(c.getLong(0) to c.getString(1).orEmpty())
                }
                null
            }.getOrElse { "Only the default phone app can read the blocked list." }
            withContext(Dispatchers.Main) { numbers = out; error = err }
        }
    }
    ContactsPage("Blocked numbers", onBack, backLabel = "Back", actions = { BarIcon(Sf.Plus, "Block a number") { add = true } }) {
        when {
            error != null -> EmptyState(error!!)
            numbers.isEmpty() -> EmptyState("No blocked numbers")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(numbers, key = { it.first }) { (id, num) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Block, null, tint = DangerRed, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(num, color = Color.White, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text("Unblock", color = AccentBlue, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            runCatching { BlockedNumberContract.unblock(context, num) }; tick++
                        }.padding(8.dp))
                    }
                    RowDivider()
                }
            }
        }
    }
    if (add) TextPromptDialog("Block a number", "", "Phone number", "Block", KeyboardType.Phone, { add = false }) { n ->
        add = false
        runCatching {
            context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, n) })
        }.onFailure { toast(context, "Couldn't block (is this the default phone app?)") }
        tick++
    }
}

// =====================================================================================================
// Speed dial
// =====================================================================================================

/** Who is on a key: the contact's name, and the number too when the contact has several. */
private data class KeyHolder(val name: String, val detail: String?, val numbers: List<String>)

@Composable
fun SpeedDialScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val version = ContactsEvents.version
    var map by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var holders by remember { mutableStateOf<Map<Int, KeyHolder>>(emptyMap()) }
    var pickFor by remember { mutableStateOf<Int?>(null) }
    var optionsFor by remember { mutableStateOf<Int?>(null) }
    var numberPick by remember { mutableStateOf<Pair<Int, ContactRow>?>(null) }
    LaunchedEffect(version) {
        val loaded = withContext(Dispatchers.IO) {
            var stored = ContactsPrefs.speedDial(context)
            val people = stored.values.associateWith { ContactsRepo.personByNumber(context, it) }
            // One person on two keys through two different numbers (from before the rule): keep the lowest.
            val clean = SpeedDialRules.withoutRepeats(stored) { n -> people[n]?.id ?: SpeedDialRules.line(n) }
            if (clean != stored) { ContactsPrefs.saveSpeedDial(context, clean); stored = clean }
            stored to stored.mapValues { (_, n) ->
                val person = people[n]
                val numbers = person?.let { ContactsRepo.loadDetail(context, it.id)?.phones?.map { p -> p.value } }.orEmpty()
                KeyHolder(person?.name ?: n, n.takeIf { numbers.distinctBy(SpeedDialRules::line).size > 1 }, numbers.ifEmpty { listOf(n) })
            }
        }
        map = loaded.first
        holders = loaded.second
    }

    fun remove(key: Int) {
        val holder = holders[key] ?: return
        takeOffSpeedDial(context, holder.name, holder.numbers)
    }

    ContactsPage("Speed dial", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            Text("Press and hold a number on the keypad to call that person. 1 is reserved for voicemail.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp))
            Card {
                SpeedDialRules.KEYS.forEachIndexed { i, k ->
                    if (i > 0) RowDivider()
                    val holder = holders[k]
                    Row(Modifier.fillMaxWidth().clickable { if (map[k] == null) pickFor = k else optionsFor = k }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        KeyCircle(k)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(holder?.name ?: if (map[k] == null) "Empty" else "", color = if (map[k] == null) TextSecondary else Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            holder?.detail?.let { Text(it, color = TextSecondary, fontSize = 13.sp) }
                        }
                        if (holder != null) BarIcon(Icons.Default.Close, "Remove ${holder.name} from speed dial", TextSecondary) { remove(k) }
                    }
                }
            }
        }
    }

    optionsFor?.let { k ->
        PickDialog("$k · ${holders[k]?.name.orEmpty()}", listOf("Change contact", "Remove from speed dial"),
            label = { Text(it, color = if (it.startsWith("Remove")) DangerRed else Color.White, fontSize = 17.sp) },
            onPick = { if (it.startsWith("Remove")) remove(k) else pickFor = k; optionsFor = null }, onDismiss = { optionsFor = null })
    }
    pickFor?.let { k ->
        ContactPickerDialog("Speed dial $k", single = true, filter = { it.numbers.isNotEmpty() },
            note = { r -> SpeedDialRules.keyOf(map, r.numbers)?.let { "On key $it" } }, onDismiss = { pickFor = null }) { picked ->
            val r = picked.first()
            pickFor = null
            if (r.numbers.distinctBy(SpeedDialRules::line).size == 1) putOnSpeedDial(context, k, r.name, r.numbers[0], r.numbers)
            else numberPick = k to r
        }
    }
    numberPick?.let { (k, r) ->
        PickDialog("Which number for ${r.name}?", r.numbers.distinctBy(SpeedDialRules::line), label = { Text(it, color = Color.White, fontSize = 16.sp) },
            onPick = { putOnSpeedDial(context, k, r.name, it, r.numbers); numberPick = null }, onDismiss = { numberPick = null })
    }
}

// =====================================================================================================
// Settings
// =====================================================================================================

@Composable
fun ContactsSettingsScreen(onBack: () -> Unit, onNavigate: (ContactsScreen) -> Unit) {
    val context = LocalContext.current
    var accounts by remember { mutableStateOf<List<AccountInfo>>(emptyList()) }
    var sortLast by remember { mutableStateOf(ContactsPrefs.sortByLast(context)) }
    var onlyNumbers by remember { mutableStateOf(ContactsPrefs.showOnlyWithNumbers(context)) }
    var showNumber by remember { mutableStateOf(ContactsPrefs.showNumber(context)) }
    var showCompany by remember { mutableStateOf(ContactsPrefs.showCompany(context)) }
    var hidden by remember { mutableStateOf<Set<String>>(emptySet()) }
    var defaultKey by remember { mutableStateOf(ContactsPrefs.defaultAccountKey(context)) }
    var pickDefault by remember { mutableStateOf(false) }
    var showAccounts by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        accounts = withContext(Dispatchers.IO) { ContactsRepo.loadAccounts(context) }
        hidden = ContactsPrefs.effectiveHidden(context, accounts)
    }
    val defaultName = AccountRef.fromKey(defaultKey)?.title(context) ?: "Ask every time"

    ContactsPage("Contacts settings", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 30.dp)) {
            SectionLabel("Display")
            Card {
                ToggleRow("Sort by last name", "Off = sort and show by first name", sortLast) { sortLast = it; ContactsPrefs.setSortByLast(context, it) }
                RowDivider()
                ToggleRow("Show phone number", null, showNumber) { showNumber = it; ContactsPrefs.setShowNumber(context, it) }
                RowDivider()
                ToggleRow("Show company and title", null, showCompany) { showCompany = it; ContactsPrefs.setShowCompany(context, it) }
                RowDivider()
                ToggleRow("Only contacts with phone numbers", null, onlyNumbers) { onlyNumbers = it; ContactsPrefs.setShowOnlyWithNumbers(context, it) }
                RowDivider()
                NavRow("Display by account", if (hidden.isEmpty()) "All accounts shown" else "${hidden.size} hidden") { showAccounts = true }
            }
            SectionLabel("Save location")
            Card { NavRow("Default account for new contacts", defaultName) { pickDefault = true } }
            SectionLabel("Manage")
            Card {
                NavRow("Import / Export", null, Icons.Default.FileDownload) { onNavigate(ContactsScreen.ImportExport) }
                RowDivider()
                NavRow("Merge duplicate contacts", null, Icons.Default.Group) { onNavigate(ContactsScreen.Duplicates) }
                RowDivider()
                NavRow("Recently deleted", "Kept for 30 days", Icons.Default.Restore) { onNavigate(ContactsScreen.Trash) }
                RowDivider()
                NavRow("Groups", null, Icons.Default.Group) { onNavigate(ContactsScreen.Groups) }
                RowDivider()
                NavRow("Speed dial", null, Icons.Default.Edit) { onNavigate(ContactsScreen.SpeedDial) }
                RowDivider()
                NavRow("Blocked numbers", null, Icons.Default.Block) { onNavigate(ContactsScreen.Blocked) }
            }
            SectionLabel("Accounts")
            Card {
                accounts.filter { it.count > 0 || it.ref.isPhone }.forEachIndexed { i, a ->
                    if (i > 0) RowDivider()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AccountBadge(a.ref, size = 24.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text(a.ref.title(context), color = Color.White, fontSize = 16.sp); Text(a.ref.kindLabel(), color = TextSecondary, fontSize = 12.sp) }
                        Text("${a.count}", color = TextSecondary, fontSize = 15.sp)
                    }
                }
            }
            Text("Accounts are added in Android Settings > Passwords & accounts.", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }

    if (pickDefault) {
        val options = listOf<AccountRef?>(null) + accounts.filter { it.ref.isWritable }.map { it.ref }
        PickDialog("Default account", options, label = { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (a != null) { AccountBadge(a); Spacer(Modifier.width(10.dp)) }
                Text(a?.title(context) ?: "Ask every time", color = Color.White)
                Spacer(Modifier.weight(1f))
                if (a?.key == defaultKey) Icon(Icons.Default.Check, null, tint = AccentBlue)
            }
        }, onPick = { a -> defaultKey = a?.key; ContactsPrefs.setDefaultAccountKey(context, a?.key); pickDefault = false }, onDismiss = { pickDefault = false })
    }

    if (showAccounts) {
        val working = remember { mutableStateListOf<String>().apply { addAll(hidden) } }
        AlertDialog(
            onDismissRequest = { showAccounts = false },
            title = { Text("Display by account") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    accounts.forEach { a ->
                        val on = a.ref.key !in working
                        Row(Modifier.fillMaxWidth().clickable { if (on) working.add(a.ref.key) else working.remove(a.ref.key) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            AccountBadge(a.ref); Spacer(Modifier.width(10.dp))
                            Text(a.ref.title(context) + "  (${a.count})", color = Color.White, modifier = Modifier.weight(1f))
                            Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(if (on) AccentBlue else Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
                                if (on) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { hidden = working.toSet(); ContactsPrefs.setHiddenAccounts(context, hidden); showAccounts = false }) { Text("Done") } },
            dismissButton = { TextButton(onClick = { showAccounts = false }) { Text("Cancel") } }
        )
    }
}
