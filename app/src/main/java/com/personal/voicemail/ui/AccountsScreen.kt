package com.personal.voicemail.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.personal.voicemail.contacts.AccountInfo
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.ContactsScreen
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun openSystem(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
        .onFailure { Toast.makeText(context, "Couldn't open the phone's account settings", Toast.LENGTH_SHORT).show() }
}

/**
 * "Lists": groups plus every account that holds contacts. Accounts can be shown or hidden and picked as the place for
 * new contacts. Android only lets the system add or remove an account, so those buttons open the phone's own screens.
 */
@Composable
fun AccountsScreen(onBack: () -> Unit, onNavigate: (ContactsScreen) -> Unit) {
    val context = LocalContext.current
    var accounts by remember { mutableStateOf<List<AccountInfo>>(emptyList()) }
    var picked by remember { mutableStateOf<AccountInfo?>(null) }
    var resumed by remember { mutableIntStateOf(0) }
    val version = ContactsEvents.version

    // Reload after coming back from the system screens, where accounts may have been added or removed.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumed++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(version, resumed) { accounts = withContext(Dispatchers.IO) { ContactsRepo.loadAccounts(context) } }

    val hidden = remember(version, accounts) { ContactsPrefs.effectiveHidden(context, accounts) }
    val defaultKey = remember(version, accounts) { ContactsPrefs.defaultAccountKey(context) }
    fun setShown(key: String, shown: Boolean) = ContactsPrefs.setHiddenAccounts(context, if (shown) hidden - key else hidden + key)

    ContactsPage("Lists", onBack) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            Card { NavRow("Groups", icon = Sf.Group) { onNavigate(ContactsScreen.Groups) } }

            SectionLabel("Accounts")
            Card {
                accounts.forEachIndexed { i, a ->
                    if (i > 0) RowDivider(58.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable { picked = a }.padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccountBadge(a.ref, size = 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(a.ref.title(context), color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val extra = buildList {
                                add("${a.count} contact${if (a.count == 1) "" else "s"}")
                                add(a.ref.kindLabel())
                                if (a.ref.key == defaultKey) add("default")
                            }.joinToString(" · ")
                            Text(extra, color = TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SfSwitch(a.ref.key !in hidden) { setShown(a.ref.key, it) }
                    }
                }
            }
            Text("The switch shows or hides an account's contacts in the list. Tap an account for more.",
                color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, end = 24.dp, top = 8.dp))

            Gap(22.dp)
            Card {
                NavRow("Add Account", icon = Sf.Plus, chevron = true) { openSystem(context, Intent(Settings.ACTION_ADD_ACCOUNT)) }
                RowDivider()
                NavRow("Remove or Sync Accounts", icon = Sf.Settings, chevron = true) { openSystem(context, Intent(Settings.ACTION_SYNC_SETTINGS)) }
            }
            Text("Android only lets the phone itself add or remove accounts, so these open the phone's settings.",
                color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(start = 32.dp, end = 24.dp, top = 8.dp))
        }
    }

    picked?.let { a ->
        val isShown = a.ref.key !in hidden
        val choices = buildList {
            add(if (isShown) "Hide from list" else "Show in list")
            if (a.ref.isWritable) add("Save new contacts here")
            if (!a.ref.isPhone && !a.ref.isSim) add("Remove account in phone settings")
        }
        PickDialog(a.ref.title(context), choices, label = {
            Text(it, color = if (it.startsWith("Remove")) DangerRed else Color.White, fontSize = 17.sp)
        }, onPick = { choice ->
            picked = null
            when (choice) {
                "Hide from list" -> setShown(a.ref.key, false)
                "Show in list" -> setShown(a.ref.key, true)
                "Save new contacts here" -> {
                    ContactsPrefs.setDefaultAccountKey(context, a.ref.key)
                    ContactsEvents.bump()
                    Toast.makeText(context, "New contacts will be saved to ${a.ref.title(context)}", Toast.LENGTH_SHORT).show()
                }
                else -> openSystem(context, Intent(Settings.ACTION_SYNC_SETTINGS))
            }
        }, onDismiss = { picked = null })
    }
}

/**
 * Shown after contacts are merged (or from a merged card): pick which name the card shows, or type a new one.
 * [fallbackRawId] receives a typed name.
 */
@Composable
fun MergeNameDialog(choices: List<ContactsRepo.NameChoice>, fallbackRawId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    var typing by remember { mutableStateOf(false) }
    if (typing) {
        RenameDialog(choices.firstOrNull()?.name.orEmpty(), fallbackRawId, onDone)
    } else {
        val custom = ContactsRepo.NameChoice("Type a new name…", -1L)
        PickDialog("Which name should this contact show?", choices + custom, label = {
            Text(it.name, color = if (it.rawId < 0) AccentBlue else Color.White, fontSize = 17.sp)
        }, onPick = {
            if (it.rawId < 0) typing = true
            else { ContactsRepo.useName(context, it.rawId); ContactsEvents.bump(); onDone() }
        }, onDismiss = onDone)
    }
}

/** Types a new name for a merged contact. */
@Composable
fun RenameDialog(current: String, rawId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
        title = { Text("Contact name", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = { FieldInput(text, { text = it }, "Name", Modifier.fillMaxWidth()) },
        confirmButton = {
            TextButton(onClick = {
                if (text.isNotBlank()) {
                    if (text.trim() != current) { ContactsRepo.renameCard(context, rawId, text.trim()); ContactsEvents.bump() }
                    onDone()
                }
            }) { Text("Save", color = AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel", color = AccentBlue, fontSize = 17.sp) } }
    )
}
