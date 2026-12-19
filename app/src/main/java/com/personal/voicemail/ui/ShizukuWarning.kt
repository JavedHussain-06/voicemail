package com.personal.voicemail.ui

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.personal.voicemail.VoicemailApplication
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.delay

private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

private enum class ShizukuProblem(val title: String, val action: String) {
    NOT_INSTALLED("Shizuku isn't installed", "Tap for setup."),
    NOT_RUNNING("Shizuku is off", "Tap to start it."),
    NOT_ALLOWED("Shizuku hasn't allowed this app", "Tap to allow it.")
}

/** Null when messages can be captured straight from the call. */
private fun shizukuProblem(context: Context): ShizukuProblem? {
    val controller = VoicemailApplication.shizukuController
    if (controller.updateShizukuStatus()) return null
    val granted = listOf("android.permission.CAPTURE_AUDIO_OUTPUT", "android.permission.MODIFY_AUDIO_ROUTING")
        .all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    return when {
        granted -> null
        controller.isShizukuInstalledAndRunning.value -> ShizukuProblem.NOT_ALLOWED
        context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) == null -> ShizukuProblem.NOT_INSTALLED
        else -> ShizukuProblem.NOT_RUNNING
    }
}

/** A warning across the main screen while Shizuku is unavailable, because message quality depends on it. */
@Composable
fun ShizukuWarning(onOpenSetup: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var problem by remember { mutableStateOf<ShizukuProblem?>(null) }
    // Shizuku can stop at any time (restart, cable unplugged), so keep checking while the app is on screen.
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                problem = shizukuProblem(context)
                delay(3000)
            }
        }
    }
    val current = problem ?: return

    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0x26FF9500)).clickable {
            val open = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            when {
                current == ShizukuProblem.NOT_ALLOWED -> VoicemailApplication.shizukuController.requestShizukuPermission()
                current == ShizukuProblem.NOT_RUNNING && open != null -> context.startActivity(open)
                else -> onOpenSetup()
            }
        }.padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Warning, null, tint = Color(0xFFFF9500), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(current.title, color = Color(0xFFFF9500), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Messages may record poorly. ${current.action}", color = TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}
