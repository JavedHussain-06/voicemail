package com.personal.voicemail.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import com.personal.voicemail.util.CallSettings

/** Turns Live Voicemail's auto-answer on or off and sets how long a call rings first. Changes apply at once. */
@Composable
fun AutoAnswerDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(CallSettings.autoAnswer(context)) }
    var seconds by remember { mutableIntStateOf(CallSettings.delaySeconds(context)) }
    fun turn(value: Boolean) { on = value; CallSettings.setAutoAnswer(context, value) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
        title = { Text("Auto-answer", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().clickable { turn(!on) }, verticalAlignment = Alignment.CenterVertically) {
                    Text("Answer unanswered calls", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    SfSwitch(on) { turn(it) }
                }
                Spacer(Modifier.height(12.dp))
                Text(if (on) "Answer after" else "Calls ring until you or the network end them.", color = TextSecondary, fontSize = 13.sp)
                if (on) CallSettings.DELAY_CHOICES.forEach { choice ->
                    Row(
                        Modifier.fillMaxWidth().clickable { seconds = choice; CallSettings.setDelaySeconds(context, choice) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$choice seconds", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        if (choice == seconds) Icon(Sf.Check, "Selected", tint = AccentBlue, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) } }
    )
}
