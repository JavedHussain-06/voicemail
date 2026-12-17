package com.personal.voicemail.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.personal.voicemail.ui.screens.CallLogEntry
import com.personal.voicemail.ui.screens.ContactEntry
import com.personal.voicemail.ui.screens.SimAccountOption
import com.personal.voicemail.ui.screens.fetchCallLogs
import com.personal.voicemail.ui.screens.loadContacts
import com.personal.voicemail.ui.screens.placeOutgoingCall
import com.personal.voicemail.ui.screens.querySimAccounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val T9_MAP = mapOf(
    'a' to '2', 'b' to '2', 'c' to '2', 'd' to '3', 'e' to '3', 'f' to '3', 'g' to '4', 'h' to '4', 'i' to '4',
    'j' to '5', 'k' to '5', 'l' to '5', 'm' to '6', 'n' to '6', 'o' to '6', 'p' to '7', 'q' to '7', 'r' to '7', 's' to '7',
    't' to '8', 'u' to '8', 'v' to '8', 'w' to '9', 'x' to '9', 'y' to '9', 'z' to '9'
)

/** Smart-dial match: typed digits appear in the number, or spell part of the name on a phone keypad (T9). */
internal fun smartDialMatches(digits: String, name: String?, number: String): Boolean {
    if (digits.isEmpty()) return true
    if (number.filter { it.isDigit() }.contains(digits)) return true
    val t9 = name?.lowercase()?.mapNotNull { T9_MAP[it] }?.joinToString("") ?: return false
    return t9.contains(digits)
}

/**
 * "Add call" screen: a small dialer on top of the call. Type a number, smart-search contacts and recents,
 * pick a SIM, and the current call is put on hold by the phone system when the new one connects.
 */
@Composable
fun AddCallScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var digits by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    var recents by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }
    val sims = remember { querySimAccounts(context) }

    LaunchedEffect(Unit) {
        contacts = withContext(Dispatchers.IO) { loadContacts(context) }
        recents = fetchCallLogs(context)
    }
    BackHandler { onClose() }

    fun call(number: String, sim: SimAccountOption?) {
        if (number.isBlank()) return
        placeOutgoingCall(context, number, sim?.phoneAccountHandle)
        onClose()
    }

    data class Row(val name: String?, val number: String, val subtitle: String)

    val rows: List<Row> = remember(digits, contacts, recents) {
        if (digits.isEmpty()) {
            recents.distinctBy { it.number }.take(15).map { Row(it.name, it.number, "Recent") }
        } else {
            val fromContacts = contacts.filter { smartDialMatches(digits, it.name, it.number) }
                .map { Row(it.name, it.number, "Contact") }
            val fromRecents = recents.filter { smartDialMatches(digits, it.name, it.number) }
                .distinctBy { it.number }
                .map { Row(it.name, it.number, "Recent") }
            (fromContacts + fromRecents).distinctBy { it.number.filter { c -> c.isDigit() } }.take(30)
        }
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
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Add call", fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f))
            Text(
                "Cancel",
                fontSize = 18.sp,
                color = Color(0xFF0A84FF),
                modifier = Modifier.clickable { onClose() }.padding(8.dp)
            )
        }

        Text(
            text = digits.ifEmpty { "Enter number or name" },
            fontSize = if (digits.isEmpty()) 20.sp else 32.sp,
            color = if (digits.isEmpty()) Color(0xFF8E8E93) else Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
        )

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (digits.isNotEmpty()) {
                item {
                    SuggestionRow(title = "Call $digits", subtitle = "New number", onClick = { call(digits, sims.firstOrNull()) })
                }
            }
            items(rows) { r ->
                SuggestionRow(
                    title = r.name?.takeIf { it.isNotBlank() } ?: r.number,
                    subtitle = if (r.name.isNullOrBlank()) r.subtitle else r.number + " · " + r.subtitle,
                    onClick = { call(r.number, sims.firstOrNull()) }
                )
            }
        }

        val keys = listOf(
            listOf("1" to "", "2" to "ABC", "3" to "DEF"),
            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            listOf("*" to "", "0" to "+", "#" to "")
        )
        keys.forEach { rowKeys ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                rowKeys.forEach { (d, letters) ->
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2C2C2E))
                            .pointerInput(d) {
                                detectTapGestures(
                                    onTap = { digits += d },
                                    onLongPress = { if (d == "0") digits += "+" }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(d, fontSize = 26.sp, color = Color.White)
                            if (letters.isNotEmpty()) Text(letters, fontSize = 9.sp, color = Color(0xFF8E8E93))
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Spacer(modifier = Modifier.weight(1f))
            val callEnabled = digits.isNotEmpty()
            if (sims.size > 1) {
                sims.forEach { sim ->
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(30.dp))
                            .background(if (callEnabled) Color(0xFF34C759) else Color(0xFF2C5A39))
                            .clickable(enabled = callEnabled) { call(digits, sim) }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SIM ${sim.slotIndex + 1}", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (callEnabled) Color(0xFF34C759) else Color(0xFF2C5A39))
                        .clickable(enabled = callEnabled) { call(digits, sims.firstOrNull()) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Call, contentDescription = "Call", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (digits.isNotEmpty()) {
                    Icon(
                        Icons.Default.Backspace,
                        contentDescription = "Delete",
                        tint = Color(0xFFD1D1D6),
                        modifier = Modifier
                            .size(30.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = { digits = digits.dropLast(1) },
                                    onLongPress = { digits = "" }
                                )
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 24.dp, vertical = 10.dp)
    ) {
        Text(title, fontSize = 18.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, fontSize = 13.sp, color = Color(0xFF8E8E93), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
