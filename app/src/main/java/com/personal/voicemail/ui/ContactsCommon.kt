package com.personal.voicemail.ui

import androidx.compose.ui.unit.em
import com.personal.voicemail.contacts.ContactsEvents
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.personal.voicemail.contacts.AccountRef
import com.personal.voicemail.ui.theme.AccentBlue
import com.personal.voicemail.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val RowBg = Color(0xFF1C1C1E)
val Divider = Color(0xFF38383A)
val DangerRed = Color(0xFFFF453A)
val SwitchGreen = Color(0xFF30D158)
private val SheetBg = Color(0xFF2C2C2E)

private val photoCache = LruCache<String, Bitmap>(64)

/** Loads a contact photo from a content uri (cached). */
@Composable
fun rememberPhoto(uri: String?): Bitmap? {
    val context = LocalContext.current
    // A contact's thumbnail uri stays the same when the picture changes, so reload after any contacts change.
    val key = uri?.let { "${ContactsEvents.version}|$it" }
    var bmp by remember(uri) { mutableStateOf(key?.let { photoCache.get(it) }) }
    LaunchedEffect(key) {
        if (uri != null && key != null) {
            bmp = photoCache.get(key) ?: withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()?.also { photoCache.put(key, it) }
            }
        }
    }
    return bmp
}

private fun initialsOf(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { w -> w.any { it.isLetterOrDigit() } }
    return when {
        words.isEmpty() -> "#"
        words.size == 1 -> words[0].first { it.isLetterOrDigit() }.uppercase()
        else -> (words.first().first { it.isLetterOrDigit() }.toString() + words.last().first { it.isLetterOrDigit() }).uppercase()
    }
}

/** iPhone-style contact picture: the photo, or soft grey monogram initials. */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp, modifier: Modifier = Modifier) {
    val photo = rememberPhoto(photoUri)
    Box(
        modifier = modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(0xFFA6ADBB), Color(0xFF7C8493)))),
        contentAlignment = Alignment.Center
    ) {
        if (photo != null) {
            Image(photo.asImageBitmap(), null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text(initialsOf(name), color = Color.White, fontWeight = FontWeight.Medium, fontSize = (size.value * 0.4f).sp)
        }
    }
}

fun avatarColor(name: String): Color = Color(0xFF7C8493)

/** Small "G" / phone / SIM badge showing which account a contact is saved in. */
@Composable
fun AccountBadge(ref: AccountRef, modifier: Modifier = Modifier, size: Dp = 20.dp) {
    val (bg, label) = when {
        ref.isGoogle -> Color(0xFF4285F4) to "G"
        ref.isPhone -> Color(0xFF636366) to "P"
        ref.isSim -> Color(0xFF30D158) to "S"
        ref.type == "com.whatsapp" || ref.type == "com.whatsapp.w4b" -> Color(0xFF25D366) to "W"
        ref.type == "org.telegram.messenger" -> Color(0xFF2AABEE) to "T"
        ref.type == "com.google.android.apps.tachyon" -> Color(0xFF00897B) to "M"
        else -> Color(0xFF8E8E93) to (ref.type?.firstOrNull()?.uppercase() ?: "?")
    }
    Box(modifier.size(size).clip(RoundedCornerShape(size / 4)).background(bg), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White, fontSize = (size.value * 0.55f).sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * Full-screen page in the iPhone style: a blue "< Contacts" back button on the left, actions on the right,
 * then a large bold title. Blocks touches from reaching what is underneath.
 */
@Composable
fun ContactsPage(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    backLabel: String = "Contacts",
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding().navigationBarsPadding()
    ) {
        NavBar(onBack = onBack, backLabel = backLabel, actions = actions)
        Text(
            title, color = Color.White, fontSize = 34.sp, lineHeight = 1.2.em, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp)
        )
        content()
    }
}

/** Slim navigation row: "< Back label" on the left, actions on the right. */
@Composable
fun NavBar(onBack: (() -> Unit)?, backLabel: String = "Contacts", actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Row(
                Modifier.clip(RoundedCornerShape(10.dp)).clickable { onBack() }.padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Sf.Back, "Back", tint = AccentBlue, modifier = Modifier.size(22.dp))
                Text(backLabel, color = AccentBlue, fontSize = 17.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** A blue text button used in navigation bars ("Edit", "Done", "Delete All"). */
@Composable
fun NavText(text: String, enabled: Boolean = true, bold: Boolean = false, tint: Color = AccentBlue, onClick: () -> Unit) {
    Text(
        text, color = if (enabled) tint else Color(0xFF48484A), fontSize = 17.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled) { onClick() }.padding(horizontal = 10.dp, vertical = 10.dp)
    )
}

@Composable
fun BarIcon(icon: ImageVector, desc: String, tint: Color = AccentBlue, onClick: () -> Unit) {
    Icon(icon, desc, tint = tint, modifier = Modifier.clip(CircleShape).clickable { onClick() }.padding(8.dp).size(24.dp))
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = TextSecondary, fontSize = 13.sp, letterSpacing = 0.3.sp,
        modifier = modifier.padding(start = 32.dp, end = 20.dp, top = 26.dp, bottom = 7.dp))
}

/** Rounded grouped card (inset, 12 dp corners). */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RowBg), content = content)
}

/** A tappable row used in settings-like lists. */
@Composable
fun NavRow(
    title: String, subtitle: String? = null, icon: ImageVector? = null, tint: Color = Color.White,
    trailing: String? = null, chevron: Boolean = true, onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { onClick() }.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = AccentBlue, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, color = tint, fontSize = 17.sp)
            if (subtitle != null) Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        if (trailing != null) Text(trailing, color = TextSecondary, fontSize = 17.sp)
        if (chevron) Icon(Sf.Chevron, null, tint = Color(0xFF636366), modifier = Modifier.padding(start = 6.dp).size(18.dp))
    }
}

@Composable
fun RowDivider(start: Dp = 16.dp) = HorizontalDivider(color = Divider, thickness = 0.5.dp, modifier = Modifier.padding(start = start))

/** iPhone-style green switch. */
@Composable
fun SfSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, label = "switch")
    val track by animateColorAsState(if (checked) SwitchGreen else Color(0xFF39393D), label = "track")
    Box(
        Modifier.size(51.dp, 31.dp).clip(RoundedCornerShape(16.dp)).background(track)
            .clickable(role = Role.Switch) { onChange(!checked) }.padding(2.dp)
    ) {
        Box(Modifier.offset(x = x).size(27.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { onChange(!checked) }.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp)
            if (subtitle != null) Text(subtitle, color = TextSecondary, fontSize = 13.sp)
        }
        SfSwitch(checked, onChange)
    }
}

/** iPhone-style alert: centred title and message, buttons side by side under a hairline. */
@Composable
fun ConfirmDialog(
    title: String, text: String, confirmLabel: String, destructive: Boolean = false,
    onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.width(290.dp).clip(RoundedCornerShape(16.dp)).background(SheetBg)) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(text, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            }
            HorizontalDivider(color = Color(0xFF48484A), thickness = 0.5.dp)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.weight(1f).clickable { onDismiss() }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text("Cancel", color = AccentBlue, fontSize = 17.sp)
                }
                VerticalDivider(color = Color(0xFF48484A), thickness = 0.5.dp)
                Box(Modifier.weight(1f).clickable { onConfirm() }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) {
                    Text(confirmLabel, color = if (destructive) DangerRed else AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Dialog that lets the user pick one item from a list. */
@Composable
fun <T> PickDialog(title: String, items: List<T>, label: @Composable (T) -> Unit, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetBg, shape = RoundedCornerShape(16.dp),
        title = { Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                items.forEachIndexed { i, item ->
                    if (i > 0) HorizontalDivider(color = Color(0xFF48484A), thickness = 0.5.dp)
                    Box(Modifier.fillMaxWidth().clickable { onPick(item) }.padding(vertical = 12.dp)) { label(item) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AccentBlue, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) } }
    )
}

/** Plain text field used in dialogs and the editor. */
@Composable
fun FieldInput(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default, singleLine: Boolean = true, plain: Boolean = false
) {
    val shape = if (plain) Modifier.padding(vertical = 12.dp)
    else Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF3A3A3C)).padding(horizontal = 12.dp, vertical = 11.dp)
    Box(modifier.then(shape)) {
        if (value.isEmpty()) Text(placeholder, color = Color(0xFF636366), fontSize = 17.sp)
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = singleLine,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(AccentBlue),
            keyboardOptions = keyboardOptions, modifier = Modifier.fillMaxWidth()
        )
    }
}

data class SfItem(val label: String, val icon: ImageVector? = null, val destructive: Boolean = false, val action: () -> Unit)

/** iPhone-style pop-up menu: dark rounded panel, hairline separators, icon on the right of each row. */
@Composable
fun SfMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<SfItem>) {
    val base = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = base.copy(surface = SheetBg, surfaceTint = Color.Transparent, surfaceContainer = SheetBg),
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(14.dp))
    ) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.width(264.dp)) {
            items.forEachIndexed { i, it ->
                if (i > 0) HorizontalDivider(color = Color(0xFF48484A), thickness = 0.5.dp)
                DropdownMenuItem(
                    text = { Text(it.label, color = if (it.destructive) DangerRed else Color.White, fontSize = 17.sp) },
                    trailingIcon = it.icon?.let { ic -> { Icon(ic, null, tint = if (it.destructive) DangerRed else Color.White, modifier = Modifier.size(20.dp)) } },
                    onClick = { onDismiss(); it.action() },
                    modifier = Modifier.heightIn(min = 46.dp)
                )
            }
        }
    }
}

@Composable
fun MoreMenu(expanded: Boolean, onDismiss: () -> Unit, items: List<Pair<String, () -> Unit>>) =
    SfMenu(expanded, onDismiss, items.map { (l, a) -> SfItem(l, null, false, a) })

@Composable
fun EmptyState(text: String) {
    Box(Modifier.fillMaxSize().padding(bottom = 80.dp), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 17.sp)
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun SpaceRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically, content = content)
