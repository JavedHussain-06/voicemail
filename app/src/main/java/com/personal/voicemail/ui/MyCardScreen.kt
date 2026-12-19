package com.personal.voicemail.ui

import androidx.compose.ui.unit.em
import android.content.Intent
import android.graphics.Bitmap
import android.provider.ContactsContract
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.voicemail.contacts.ContactDraft
import com.personal.voicemail.contacts.ContactsEvents
import com.personal.voicemail.contacts.ContactsRepo
import com.personal.voicemail.contacts.ContactsScreen
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun vcardOf(d: ContactDraft): String = buildString {
    append("BEGIN:VCARD\nVERSION:3.0\n")
    append("FN:").append(d.displayName()).append('\n')
    d.phones.take(3).forEach { append("TEL:").append(it.value).append('\n') }
    d.emails.take(2).forEach { append("EMAIL:").append(it.value).append('\n') }
    if (d.company.isNotBlank()) append("ORG:").append(d.company).append('\n')
    if (d.title.isNotBlank()) append("TITLE:").append(d.title).append('\n')
    append("END:VCARD")
}

/** The phone owner's own card (Android's "profile"): view it, edit it, share it or show it as a QR code. */
@Composable
fun MyCardScreen(onBack: () -> Unit, onNavigate: (ContactsScreen) -> Unit) {
    val context = LocalContext.current
    var card by remember { mutableStateOf<ContactDraft?>(null) }
    var photoUri by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    val version = ContactsEvents.version
    LaunchedEffect(version) {
        card = withContext(Dispatchers.IO) { ContactsRepo.loadMyCard(context) }
        photoUri = withContext(Dispatchers.IO) { ContactsRepo.myCardPhotoUri(context) }
        loaded = true
    }

    ContactsPage("My Card", onBack, actions = {
        if (loaded) NavText(if (card == null) "Set Up" else "Edit") { onNavigate(ContactsScreen.Editor(profile = true)) }
    }) {
        val d = card
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            if (loaded && d == null) {
                Text("Add your own name, number and email so you can share them quickly.", color = TextSecondary, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                Gap(12.dp)
                Card { NavRow("Set Up My Card", icon = Sf.Person) { onNavigate(ContactsScreen.Editor(profile = true)) } }
            }
            if (d != null) {
                val name = d.displayName().ifBlank { d.phones.firstOrNull()?.value ?: "My Card" }
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(name, photoUri, 112.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(name, color = Color.White, fontSize = 30.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                    val sub = listOf(d.title, d.company).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, color = TextSecondary, fontSize = 15.sp)
                }
                val rows = buildList {
                    d.phones.forEach { add("phone" to it.value) }
                    d.emails.forEach { add("email" to it.value) }
                    d.addresses.forEach { a -> add("address" to listOf(a.street, a.city, a.region, a.postcode, a.country).filter { it.isNotBlank() }.joinToString(", ")) }
                    d.websites.forEach { add("website" to it.value) }
                    if (d.notes.isNotBlank()) add("notes" to d.notes)
                }
                if (rows.isNotEmpty()) {
                    Gap(20.dp)
                    Card {
                        rows.forEachIndexed { i, (label, value) ->
                            if (i > 0) RowDivider()
                            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                                Text(label, color = TextSecondary, fontSize = 13.sp)
                                Text(value, color = Color.White, fontSize = 17.sp)
                            }
                        }
                    }
                }
                Gap(20.dp)
                Card {
                    Text("Share My Card", color = AccentBlue, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().clickable {
                        runCatching {
                            context.startActivity(Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE)
                                    .putExtra(Intent.EXTRA_STREAM, ContactsContract.Profile.CONTENT_VCARD_URI)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share my card"))
                        }.onFailure { Toast.makeText(context, "Couldn't share the card", Toast.LENGTH_SHORT).show() }
                    }.padding(horizontal = 16.dp, vertical = 13.dp))
                    RowDivider()
                    Text("Show QR Code", color = AccentBlue, fontSize = 17.sp, modifier = Modifier.fillMaxWidth().clickable {
                        runCatching { qr = QrCode.generate(vcardOf(d), 720) }
                            .onFailure { Toast.makeText(context, "Couldn't create the QR code", Toast.LENGTH_SHORT).show() }
                    }.padding(horizontal = 16.dp, vertical = 13.dp))
                }
            }
        }
    }

    qr?.let { bmp ->
        AlertDialog(
            onDismissRequest = { qr = null },
            containerColor = Color(0xFF2C2C2E), shape = RoundedCornerShape(16.dp),
            title = { Text("My Card", color = Color.White) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Image(bmp.asImageBitmap(), "QR code", modifier = Modifier.size(260.dp).background(Color.White))
                    Text("Scan with another phone to save your contact", color = TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = { TextButton(onClick = { qr = null }) { Text("Done", color = AccentBlue) } }
        )
    }
}
