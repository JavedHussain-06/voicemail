package com.personal.voicemail.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.personal.voicemail.contacts.foldAppCopies
import com.personal.voicemail.ui.Avatar
import com.personal.voicemail.contacts.AccountInfo
import com.personal.voicemail.contacts.AccountRef
import com.personal.voicemail.contacts.ContactRow
import com.personal.voicemail.contacts.ContactTrash
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.ContactsScreen
import com.personal.voicemail.ui.AccountBadge
import com.personal.voicemail.ui.BarIcon
import com.personal.voicemail.ui.ConfirmDialog
import com.personal.voicemail.ui.DangerRed
import com.personal.voicemail.ui.Divider
import com.personal.voicemail.ui.NavText
import com.personal.voicemail.ui.PickDialog
import com.personal.voicemail.ui.Sf
import com.personal.voicemail.ui.SfItem
import com.personal.voicemail.ui.SfMenu
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextPrimary
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ListItem {
    data class Header(val letter: String) : ListItem
    data class Person(val row: ContactRow) : ListItem
}

private fun letterOf(row: ContactRow): String {
    val c = row.name.trim().firstOrNull() ?: return "#"
    return if (c.isLetter()) c.uppercaseChar().toString() else "#"
}

private const val FILTER_ALL = "all"
private const val FILTER_FAV = "fav"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactsListScreen(onNavigate: (ContactsScreen) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    var hasRead by remember { mutableStateOf(granted(Manifest.permission.READ_CONTACTS)) }
    var hasWrite by remember { mutableStateOf(granted(Manifest.permission.WRITE_CONTACTS)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        hasRead = granted(Manifest.permission.READ_CONTACTS)
        hasWrite = granted(Manifest.permission.WRITE_CONTACTS)
    }
    LaunchedEffect(Unit) {
        val missing = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS).filter { !granted(it) }
        if (hasRead && missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray())
    }

    var rows by remember { mutableStateOf<List<ContactRow>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<AccountInfo>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val version = ContactsEvents.version
    LaunchedEffect(hasRead, version) {
        if (hasRead) withContext(Dispatchers.IO) {
            val r = foldAppCopies(ContactsRepo.loadList(context, ContactsPrefs.sortByLast(context)))
            val a = ContactsRepo.loadAccounts(context)
            withContext(Dispatchers.Main) { rows = r; accounts = a; loaded = true }
        }
    }

    var myName by remember { mutableStateOf<String?>(null) }
    var myPhoto by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(hasRead, version) {
        if (hasRead) withContext(Dispatchers.IO) {
            val name = ContactsRepo.loadMyCard(context)?.displayName()?.takeIf { it.isNotBlank() }
            val photo = ContactsRepo.myCardPhotoUri(context)
            withContext(Dispatchers.Main) { myName = name; myPhoto = photo }
        }
    }
    var mergeNames by remember { mutableStateOf<Pair<List<ContactsRepo.NameChoice>, Long>?>(null) }

    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(FILTER_ALL) }
    var menuOpen by remember { mutableStateOf(false) }
    LaunchedEffect(accounts, loaded) {
        if (loaded && filter != FILTER_ALL && filter != FILTER_FAV && (accounts.none { it.ref.key == filter } || filter in ContactsPrefs.effectiveHidden(context, accounts))) filter = FILTER_ALL
    }
    val selected = remember { mutableStateListOf<Long>() }
    var selectMode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var groupPick by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<List<com.personal.voicemail.contacts.TrashEntry>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val pending = ContactsEvents.pendingMessage
    LaunchedEffect(pending) {
        if (pending != null) { message = pending; undo = ContactsEvents.pendingUndo; ContactsEvents.pendingMessage = null; ContactsEvents.pendingUndo = null }
    }

    fun exitSelect() { selected.clear(); selectMode = false }
    BackHandler(enabled = selectMode) { exitSelect() }

    val hidden = remember(version, accounts) { ContactsPrefs.effectiveHidden(context, accounts) }
    val onlyNumbers = remember(version) { ContactsPrefs.showOnlyWithNumbers(context) }
    val showNumber = remember(version) { ContactsPrefs.showNumber(context) }
    val showCompany = remember(version) { ContactsPrefs.showCompany(context) }

    val visibleCount = remember(rows, hidden, onlyNumbers) {
        rows.count { r -> (r.accounts.isEmpty() || r.accounts.any { it.key !in hidden }) && (!onlyNumbers || r.numbers.isNotEmpty()) }
    }
    val shown = remember(rows, query, filter, hidden, onlyNumbers) {
        rows.filter { r ->
            (r.accounts.isEmpty() || r.accounts.any { it.key !in hidden }) &&
                (!onlyNumbers || r.numbers.isNotEmpty()) &&
                when (filter) {
                    FILTER_ALL -> true
                    FILTER_FAV -> r.starred
                    else -> r.accounts.any { it.key == filter }
                } &&
                (query.isBlank() || matchesSearch(query, r.name, r.numbers.joinToString(" ")) ||
                    (r.company?.contains(query.trim(), ignoreCase = true) == true))
        }
    }
    val items = remember(shown) {
        val out = ArrayList<ListItem>()
        var last = ""
        shown.sortedWith(compareBy({ if (letterOf(it) == "#") 1 else 0 }, { it.sortKey.lowercase() })).forEach { r ->
            val l = letterOf(r)
            if (l != last) { out.add(ListItem.Header(l)); last = l }
            out.add(ListItem.Person(r))
        }
        out
    }
    val letterIndex = remember(items) {
        val m = LinkedHashMap<String, Int>()
        items.forEachIndexed { i, it -> if (it is ListItem.Header) m[it.letter] = i }
        m
    }
    val listState = rememberLazyListState()

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // ---- header
            if (selectMode) {
                Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    NavText("Done", bold = true) { exitSelect() }
                    Text("${selected.size} Selected", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    val all = shown.isNotEmpty() && selected.size == shown.size
                    NavText(if (all) "Deselect All" else "Select All") {
                        if (all) selected.clear() else { selected.clear(); selected.addAll(shown.map { it.id }) }
                    }
                }
                Text("Contacts", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 6.dp))
            } else {
                Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    NavText("Lists") { onNavigate(ContactsScreen.Accounts) }
                    Spacer(Modifier.weight(1f))
                    BarIcon(Sf.CheckCircle, "Select contacts") { selectMode = true }
                    Box {
                        BarIcon(Sf.MoreCircle, "More") { menuOpen = true }
                        SfMenu(
                            menuOpen, { menuOpen = false },
                            listOf(
                                SfItem("Accounts", Sf.Person) { onNavigate(ContactsScreen.Accounts) },
                                SfItem("Groups", Sf.Group) { onNavigate(ContactsScreen.Groups) },
                                SfItem("Recently Deleted", Sf.Restore) { onNavigate(ContactsScreen.Trash) },
                                SfItem("Merge Duplicates", Sf.Merge) { onNavigate(ContactsScreen.Duplicates) },
                                SfItem("Import / Export", Sf.Download) { onNavigate(ContactsScreen.ImportExport) },
                                SfItem("Speed Dial", Sf.Speed) { onNavigate(ContactsScreen.SpeedDial) },
                                SfItem("Blocked Numbers", Sf.Block) { onNavigate(ContactsScreen.Blocked) },
                                SfItem("Contacts Settings", Sf.Settings) { onNavigate(ContactsScreen.Settings) }
                            )
                        )
                    }
                    BarIcon(Sf.Plus, "New contact") { onNavigate(ContactsScreen.Editor()) }
                }
                Text("Contacts", color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 6.dp))
            }

            if (!hasRead) {
                Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Allow contacts access to see, search and manage your contacts.", color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.size(16.dp))
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(AccentBlue)
                        .clickable { permLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)) {
                        Text("Allow contacts", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
                return@Column
            }

            SearchField(
                value = query, onValueChange = { query = it },
                placeholder = "Search $visibleCount contacts",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
            )

            // ---- filter pills on one line that scrolls sideways: All, Favorites, one per account switched on (even if empty)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipItem("All", filter == FILTER_ALL) { filter = FILTER_ALL }
                FilterChipItem("Favorites", filter == FILTER_FAV) { filter = FILTER_FAV }
                accounts.filter { it.ref.key !in hidden }.forEach { a ->
                    FilterChipItem(a.ref.title(context), filter == a.ref.key) { filter = a.ref.key }
                }
            }
            Spacer(Modifier.height(10.dp))

            if (items.isEmpty() && loaded) {
                Box(Modifier.fillMaxSize().padding(bottom = 60.dp), contentAlignment = Alignment.Center) {
                    Text(
                        when {
                            query.isNotBlank() -> "No results for \"$query\""
                            filter == FILTER_FAV -> "No favorites yet. Open a contact and tap the star."
                            filter != FILTER_ALL -> "No contacts in this account yet."
                            else -> "No contacts found"
                        }, color = TextSecondary, fontSize = 16.sp
                    )
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        if (query.isBlank() && filter == FILTER_ALL && !selectMode) {
                            item(key = "profile") {
                                MyCardRow(myName, myPhoto) { onNavigate(ContactsScreen.MyCard) }
                            }
                        }
                        itemsIndexed(items, key = { _, it -> when (it) { is ListItem.Header -> "h" + it.letter; is ListItem.Person -> "c" + it.row.id } }) { _, item ->
                            when (item) {
                                is ListItem.Header -> Text(
                                    item.letter, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth().background(Color(0xFF1C1C1E)).padding(start = 16.dp, top = 5.dp, bottom = 5.dp)
                                )
                                is ListItem.Person -> {
                                    val r = item.row
                                    val isSel = r.id in selected
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .background(if (isSel) Color(0x33007AFF) else Color.Transparent)
                                            .combinedClickable(
                                                onClick = {
                                                    if (selectMode) { if (isSel) selected.remove(r.id) else selected.add(r.id); if (selected.isEmpty()) selectMode = false }
                                                    else onNavigate(ContactsScreen.Detail(r.name, r.firstNumber, r.id))
                                                },
                                                onLongClick = { selectMode = true; if (!isSel) selected.add(r.id) }
                                            )
                                            .heightIn(min = 48.dp)
                                            .padding(start = 16.dp, end = 40.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (selectMode) {
                                            Box(Modifier.size(22.dp).clip(CircleShape).background(if (isSel) AccentBlue else Color.Transparent)
                                                .border(1.5.dp, if (isSel) AccentBlue else Color(0xFF636366), CircleShape), contentAlignment = Alignment.Center) {
                                                if (isSel) Icon(Sf.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                val (first, last) = splitName(r.name)
                                                Text(
                                                    buildAnnotatedString {
                                                        append(first)
                                                        if (last.isNotEmpty()) { if (first.isNotEmpty()) append(" "); withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(last) } }
                                                    },
                                                    color = TextPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (r.starred) Icon(Sf.StarFilled, null, tint = Color(0xFFFFD60A), modifier = Modifier.padding(start = 6.dp).size(13.dp))
                                            }
                                            val sub = buildList {
                                                if (showNumber && r.firstNumber.isNotEmpty() && r.firstNumber != r.name) add(r.firstNumber)
                                                if (showCompany && !r.company.isNullOrBlank()) add(r.company)
                                            }.joinToString(" · ")
                                            if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            r.accounts.filter { it.key !in hidden }
                                                .distinctBy { if (it.isWritable) it.key else it.type.orEmpty().removeSuffix(".w4b") }
                                                .take(3).forEach { AccountBadge(it, size = 18.dp) }
                                        }
                                    }
                                    HorizontalDivider(color = Divider, thickness = 0.5.dp, modifier = Modifier.padding(start = if (selectMode) 50.dp else 16.dp))
                                }
                            }
                        }
                    }
                    // Fast scroll rail
                    if (query.isBlank() && letterIndex.size > 1) {
                        AlphabetRail(
                            letterIndex.keys.toList(),
                            onPick = { l -> letterIndex[l]?.let { idx -> scope.launch { listState.scrollToItem(idx + if (query.isBlank() && filter == FILTER_ALL && !selectMode) 1 else 0) } } },
                            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 8.dp)
                        )
                    }
                }
            }

            if (selectMode) {
                HorizontalDivider(color = Divider, thickness = 0.5.dp)
                Row(Modifier.fillMaxWidth().background(Color(0xFF161618)).padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    SelectAction(Sf.Trash, "Delete", DangerRed, selected.isNotEmpty()) { confirmDelete = true }
                    SelectAction(Sf.Share, "Share", AccentBlue, selected.isNotEmpty()) {
                        val keys = rows.filter { it.id in selected }.map { it.lookupKey }
                        val uri = ContactsRepo.vcardUri(keys)
                        if (uri != null) runCatching {
                            context.startActivity(Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                "Share contacts"))
                        }
                    }
                    val allStar = selected.isNotEmpty() && rows.filter { it.id in selected }.all { it.starred }
                    SelectAction(if (allStar) Sf.Star else Sf.StarFilled, if (allStar) "Unfavorite" else "Favorite", AccentBlue, selected.isNotEmpty()) {
                        val ids = selected.toList()
                        scope.launch(Dispatchers.IO) { ids.forEach { ContactsRepo.setStarred(context, it, !allStar) }; withContext(Dispatchers.Main) { ContactsEvents.bump(); exitSelect() } }
                    }
                    SelectAction(Sf.AddToList, "Add to List", AccentBlue, selected.isNotEmpty()) { groupPick = true }
                    SelectAction(Sf.Merge, "Merge", AccentBlue, selected.size >= 2) {
                        val ids = selected.toList()
                        scope.launch(Dispatchers.IO) {
                            val choices = ContactsRepo.nameChoices(context, ids)
                            val ok = ContactsRepo.link(context, ids)
                            withContext(Dispatchers.Main) {
                                message = if (ok) "Linked ${ids.size} contacts into one" else "Could not link these contacts"
                                if (ok && choices.isNotEmpty()) mergeNames = choices to choices.first().rawId
                                ContactsEvents.bump(); exitSelect()
                            }
                        }
                    }
                }
            }
        }

        // Undo / info strip
        val u = undo
        val m = message
        if (u != null || m != null) {
            Row(
                Modifier.align(Alignment.BottomCenter).padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2C2C2E)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(m ?: "", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                if (u != null) TextButton(onClick = {
                    scope.launch(Dispatchers.IO) {
                        var n = 0
                        u.forEach { if (ContactTrash.restore(context, it) != null) n++ }
                        withContext(Dispatchers.Main) { undo = null; message = "Restored $n contact${if (n == 1) "" else "s"}"; ContactsEvents.bump() }
                    }
                }) { Text("Undo", color = AccentBlue, fontWeight = FontWeight.Bold) }
            }
            LaunchedEffect(u, m) { delay(6000); undo = null; message = null }
        }
    }

    mergeNames?.let { (choices, rawId) -> com.personal.voicemail.ui.MergeNameDialog(choices, rawId) { mergeNames = null } }

    if (confirmDelete) {
        val n = selected.size
        ConfirmDialog(
            title = if (n == 1) "Delete contact?" else "Delete $n contacts?",
            text = "They will be removed from every account they are saved in. You can restore them for 30 days from Recently deleted.",
            confirmLabel = "Delete", destructive = true,
            onConfirm = {
                confirmDelete = false
                val ids = selected.toList()
                scope.launch(Dispatchers.IO) {
                    val before = ContactTrash.list(context).map { it.key }.toSet()
                    val count = ContactsRepo.deleteContacts(context, ids)
                    val added = ContactTrash.list(context).filter { it.key !in before }
                    withContext(Dispatchers.Main) {
                        exitSelect(); ContactsEvents.bump()
                        undo = added.takeIf { it.isNotEmpty() }
                        message = if (count == ids.size) "Deleted $count contact${if (count == 1) "" else "s"}"
                        else "Deleted $count of ${ids.size}. Some contacts belong to apps like WhatsApp and cannot be deleted here."
                    }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }

    if (groupPick) {
        var groups by remember { mutableStateOf<List<ContactsRepo.GroupInfo>?>(null) } // null while loading
        // Only groups from accounts the selected contacts are saved in; others would silently add nobody.
        LaunchedEffect(Unit) {
            groups = withContext(Dispatchers.IO) {
                val accounts = selected.toList().flatMap { ContactsRepo.loadRawIdsWithAccounts(context, it) }.map { it.account }.toSet()
                ContactsRepo.loadGroups(context).filter { it.account in accounts }
            }
        }
        PickDialog(
            if (groups?.isEmpty() == true) "No groups to add to. Create one under Lists › Groups." else "Add to group", groups.orEmpty(),
            label = { g -> Text(g.title + "  ·  " + g.account.title(context), color = Color.White) },
            onPick = { g ->
                groupPick = false
                val ids = selected.toList()
                scope.launch(Dispatchers.IO) {
                    var n = 0
                    ids.forEach { if (ContactsRepo.addToGroup(context, g.id, g.account, it)) n++ }
                    withContext(Dispatchers.Main) {
                        message = if (n == ids.size) "Added $n to ${g.title}" else "Added $n of ${ids.size}. A contact can only join groups in an account it is saved in."
                        ContactsEvents.bump(); exitSelect()
                    }
                }
            },
            onDismiss = { groupPick = false }
        )
    }
}

@Composable
private fun FilterChipItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(32.dp).widthIn(max = 180.dp).clip(RoundedCornerShape(16.dp)).background(if (selected) Color.White else Color(0xFF1C1C1E))
            .clickable { onClick() }.padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) Color.Black else Color(0xFFEBEBF5), fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** The "My Card" row at the top of the list. */
@Composable
private fun MyCardRow(name: String?, photoUri: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(start = 16.dp, end = 40.dp, top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (photoUri != null) Avatar(name.orEmpty(), photoUri, 60.dp)
        else Box(
            Modifier.size(60.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFA6ADBB), Color(0xFF7C8493)))),
            contentAlignment = Alignment.Center
        ) { Icon(Sf.Person, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(name ?: "My profile", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (name == null) "Set up My Card" else "My Card", color = TextSecondary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun SelectAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled) { onClick() }.padding(horizontal = 8.dp, vertical = 4.dp).width(64.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = if (enabled) tint else Color(0xFF48484A), modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (enabled) tint else Color(0xFF48484A), fontSize = 10.5.sp, maxLines = 1)
    }
}

private fun splitName(name: String): Pair<String, String> {
    val t = name.trim()
    if (t.isEmpty() || t.all { !it.isLetter() }) return t to ""
    val i = t.lastIndexOf(' ')
    return if (i <= 0) t to "" else t.substring(0, i) to t.substring(i + 1)
}

@Composable
private fun AlphabetRail(letters: List<String>, onPick: (String) -> Unit, modifier: Modifier) {
    Column(
        modifier.width(26.dp).pointerInput(letters) {
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    val p = e.changes.firstOrNull() ?: continue
                    if (p.pressed && size.height > 0) {
                        val idx = (p.position.y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
                        onPick(letters[idx])
                        p.consume()
                    }
                }
            }
        },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        letters.forEach { Text(it, color = AccentBlue, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
    }
}
