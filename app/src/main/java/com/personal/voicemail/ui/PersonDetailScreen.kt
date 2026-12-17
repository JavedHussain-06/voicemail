package com.personal.voicemail.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.BlockedNumberContract
import android.provider.CallLog
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.ui.screens.placeOutgoingCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ContactInfo(val id: Long, val lookupKey: String, val name: String)
private data class HistoryItem(val id: Long, val date: Long, val type: Int, val durationSec: Long)

private fun lookupContact(context: Context, number: String): ContactInfo? = runCatching {
    val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
    context.contentResolver.query(
        uri,
        arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY, ContactsContract.PhoneLookup.DISPLAY_NAME),
        null, null, null
    )?.use { c -> if (c.moveToFirst()) ContactInfo(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "") else null }
}.getOrNull()

private fun loadHistory(context: Context, number: String): List<HistoryItem> = runCatching {
    val last10 = number.filter { it.isDigit() }.takeLast(10)
    val out = ArrayList<HistoryItem>()
    context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION),
        null, null, "${CallLog.Calls.DATE} DESC LIMIT 300"
    )?.use { c ->
        while (c.moveToNext()) {
            val n = (c.getString(1) ?: "").filter { it.isDigit() }
            if (last10.isNotEmpty() && n.takeLast(10) == last10) {
                out.add(HistoryItem(c.getLong(0), c.getLong(2), c.getInt(3), c.getLong(4)))
            }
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

/**
 * Detail page for a contact or a number from Recents: call, message, share, edit or save (the system contacts
 * editor lets you choose where to save: phone, Google/email account or SIM), block, call history and delete history.
 */
@Composable
fun PersonDetailScreen(
    name: String?,
    number: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var contact by remember { mutableStateOf<ContactInfo?>(null) }
    var history by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }
    var isBlocked by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(number, refreshKey) {
        withContext(Dispatchers.IO) {
            contact = lookupContact(context, number)
            history = loadHistory(context, number)
            isBlocked = runCatching { BlockedNumberContract.isBlocked(context, number) }.getOrDefault(false)
        }
    }
    BackHandler { onClose() }

    val shownName = contact?.name ?: name?.takeIf { it.isNotBlank() }

    fun startSafely(intent: Intent) {
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "No app available for this action", Toast.LENGTH_SHORT).show() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null
            ) { }
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(28.dp).clickable { onClose() }
            )
            Spacer(Modifier.weight(1f))
            val c = contact
            if (c != null) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Edit contact",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp).clickable {
                        val uri = ContactsContract.Contacts.getLookupUri(c.id, c.lookupKey)
                        startSafely(Intent(Intent.ACTION_EDIT).setDataAndType(uri, ContactsContract.Contacts.CONTENT_ITEM_TYPE))
                    }
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(110.dp).clip(CircleShape).background(Color(0xFF3A3A3C)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    (shownName ?: number).firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "#",
                    fontSize = 46.sp, color = Color.White, fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(shownName ?: number, fontSize = 30.sp, color = Color.White, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (shownName != null) Text(number, fontSize = 16.sp, color = Color(0xFF8E8E93))
            if (isBlocked) Text("Blocked", fontSize = 14.sp, color = Color(0xFFFF453A), modifier = Modifier.padding(top = 4.dp))
        }

        Spacer(Modifier.height(20.dp))

        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            DetailAction(Icons.Default.Call, "Call", Color(0xFF34C759)) { placeOutgoingCall(context, number, null) }
            DetailAction(Icons.Default.Message, "Message", Color(0xFF0A84FF)) {
                startSafely(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))
            }
            if (contact != null) {
                DetailAction(Icons.Default.Share, "Share", Color(0xFF8E8E93)) {
                    val c = contact!!
                    val vcard = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, c.lookupKey)
                    startSafely(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
                                .putExtra(Intent.EXTRA_STREAM, vcard)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            "Share contact"
                        )
                    )
                }
            } else {
                // Not saved yet: the system editor asks where to save (phone, SIM, Google/email account).
                DetailAction(Icons.Default.PersonAdd, "New contact", Color(0xFFFF9F0A)) {
                    startSafely(
                        Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, number)
                    )
                }
            }
        }

        if (contact == null) {
            Spacer(Modifier.height(10.dp))
            DetailRow("Add to existing contact", Icons.Default.PersonAdd, Color.White) {
                startSafely(
                    Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
                        type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
                        putExtra(ContactsContract.Intents.Insert.PHONE, number)
                    }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text("Call history", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        Column(modifier = Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1C1E)).fillMaxWidth()) {
            if (history.isEmpty()) {
                Text("No calls", color = Color(0xFF8E8E93), modifier = Modifier.padding(16.dp))
            }
            val fmt = remember { SimpleDateFormat("EEE, d MMM  h:mm a", Locale.getDefault()) }
            history.take(30).forEach { h ->
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(fmt.format(Date(h.date)), color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    val dur = if (h.durationSec > 0) " · ${h.durationSec / 60}m ${h.durationSec % 60}s" else ""
                    Text(
                        typeLabel(h.type) + dur,
                        color = if (h.type == CallLog.Calls.MISSED_TYPE) Color(0xFFFF453A) else Color(0xFF8E8E93),
                        fontSize = 14.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        DetailRow(if (isBlocked) "Unblock number" else "Block number", Icons.Default.Block, Color(0xFFFF453A)) {
            try {
                if (isBlocked) {
                    BlockedNumberContract.unblock(context, number)
                } else {
                    val v = android.content.ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
                    context.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v)
                }
                refreshKey++
            } catch (t: Throwable) {
                Toast.makeText(context, "Couldn't change blocking (is this the default phone app?)", Toast.LENGTH_LONG).show()
            }
        }
        if (history.isNotEmpty()) {
            DetailRow("Delete call history", Icons.Default.Delete, Color(0xFFFF453A)) { confirmDelete = true }
        }
        Spacer(Modifier.height(30.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete call history?") },
            text = { Text("All ${history.size} calls with this number will be removed from Recents.") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        history.forEach { h ->
                            context.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID} = ?", arrayOf(h.id.toString()))
                        }
                    }
                    confirmDelete = false
                    refreshKey++
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DetailAction(icon: ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }.padding(8.dp)) {
        Box(
            modifier = Modifier.size(60.dp).clip(CircleShape).background(Color(0xFF2C2C2E)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 13.sp, color = Color.White)
    }
}

@Composable
private fun DetailRow(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1C1C1E))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp, color = tint)
    }
}
