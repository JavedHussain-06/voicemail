package com.personal.voicemail.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.contacts.ContactsPrefs
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.SpeedDialRules
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The name shown for a number on a key: its contact's, or the number itself if it has none. */
fun speedDialName(context: Context, number: String): String = ContactsRepo.personByNumber(context, number)?.name ?: number

/** Saves a person onto a key (moving them off any other) and says what happened. */
fun putOnSpeedDial(context: Context, key: Int, name: String, number: String, personNumbers: Collection<String>) {
    val before = ContactsPrefs.speedDial(context)
    val from = SpeedDialRules.keyOf(before, personNumbers + number)
    ContactsPrefs.saveSpeedDial(context, SpeedDialRules.assign(before, key, number, personNumbers))
    val message = if (from != null && from != key) "$name moved from $from to $key" else "Hold $key on the keypad to call $name"
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

fun takeOffSpeedDial(context: Context, name: String, personNumbers: Collection<String>) {
    ContactsPrefs.saveSpeedDial(context, SpeedDialRules.remove(ContactsPrefs.speedDial(context), personNumbers))
    Toast.makeText(context, "$name removed from speed dial", Toast.LENGTH_SHORT).show()
}

/**
 * Chooses the speed dial key for one person. Shows who holds each key by name, marks this person's key, offers to
 * remove them, and asks before pushing someone else off a key.
 */
@Composable
fun SpeedDialDialog(name: String, number: String, personNumbers: List<String>, onDone: () -> Unit) {
    val context = LocalContext.current
    val map = remember { ContactsPrefs.speedDial(context) }
    val mine = personNumbers + number
    val current = SpeedDialRules.keyOf(map, mine)
    var holders by remember { mutableStateOf<Map<Int, String>?>(null) }
    var replace by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        holders = withContext(Dispatchers.IO) {
            map.mapValues { (key, n) -> if (key == current) name else speedDialName(context, n) }
        }
    }
    val names = holders ?: return

    fun choose(key: Int) {
        val held = map[key]
        when {
            held != null && SpeedDialRules.sameLine(held, number) -> onDone() // already exactly there
            SpeedDialRules.takenByOther(map, key, mine) -> replace = key
            else -> { putOnSpeedDial(context, key, name, number, personNumbers); onDone() }
        }
    }

    val asking = replace
    if (asking != null) {
        ConfirmDialog("Replace ${names[asking]}?", "${names[asking]} is on $asking. $name will take that key.", "Replace",
            onConfirm = { putOnSpeedDial(context, asking, name, number, personNumbers); onDone() }, onDismiss = { replace = null })
        return
    }

    AlertDialog(
        onDismissRequest = onDone,
        containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
        title = {
            Column {
                Text("Speed dial", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(if (current == null) "Choose a key for $name" else "$name is on $current", color = TextSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SpeedDialRules.KEYS.forEach { key ->
                    Row(Modifier.fillMaxWidth().clickable { choose(key) }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        KeyCircle(key, key == current)
                        Spacer(Modifier.width(12.dp))
                        Text(names[key] ?: "Empty", color = if (names[key] == null) TextSecondary else Color.White, fontSize = 16.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (key == current) Icon(Sf.Check, "This contact's key", tint = AccentBlue, modifier = Modifier.size(18.dp))
                    }
                }
                if (current != null) {
                    HorizontalDivider(color = Color(0xFF48484A), thickness = 0.5.dp)
                    Spacer(Modifier.height(4.dp))
                    Text("Remove from speed dial", color = DangerRed, fontSize = 16.sp,
                        modifier = Modifier.fillMaxWidth().clickable { takeOffSpeedDial(context, name, mine); onDone() }.padding(vertical = 10.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Cancel", color = AccentBlue, fontSize = 17.sp) } }
    )
}

@Composable
fun KeyCircle(key: Int, chosen: Boolean = false) {
    Box(Modifier.size(32.dp).clip(CircleShape).background(if (chosen) AccentBlue else Color(0xFF3A3A3C)), contentAlignment = Alignment.Center) {
        Text("$key", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}
