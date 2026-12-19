package com.personal.voicemail.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshots.SnapshotStateList
import com.personal.voicemail.contacts.ContactsScreen

/** Shows the top screen of the contacts navigation stack (detail, editor, groups, trash…). Back pops one screen. */
@Composable
fun ContactsHost(stack: SnapshotStateList<ContactsScreen>) {
    val top = stack.lastOrNull() ?: return
    val pop: () -> Unit = { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    val push: (ContactsScreen) -> Unit = { stack.add(it) }
    // Drop focus from the screen underneath, so its keyboard cannot pop back up over this one.
    val focus = LocalFocusManager.current
    LaunchedEffect(top) { focus.clearFocus() }
    key(top) {
        if (top !is ContactsScreen.Detail && top !is ContactsScreen.Editor) BackHandler { pop() }
        when (top) {
            is ContactsScreen.Detail -> PersonDetailScreen(top.name, top.number, top.contactId, onNavigate = push, onClose = pop)
            is ContactsScreen.Editor -> ContactEditorScreen(top.rawId, top.prefillNumber, top.prefillName, onClose = pop, profile = top.profile)
            ContactsScreen.MyCard -> MyCardScreen(onBack = pop, onNavigate = push)
            ContactsScreen.Accounts -> AccountsScreen(onBack = pop, onNavigate = push)
            ContactsScreen.Groups -> GroupsScreen(onBack = pop, onNavigate = push)
            is ContactsScreen.GroupMembers -> GroupMembersScreen(top.groupId, onBack = pop) { r -> push(ContactsScreen.Detail(r.name, r.firstNumber, r.id)) }
            ContactsScreen.Trash -> TrashScreen(onBack = pop)
            ContactsScreen.Duplicates -> DuplicatesScreen(onBack = pop)
            ContactsScreen.ImportExport -> ImportExportScreen(onBack = pop)
            ContactsScreen.Settings -> ContactsSettingsScreen(onBack = pop, onNavigate = push)
            ContactsScreen.Blocked -> BlockedScreen(onBack = pop)
            ContactsScreen.SpeedDial -> SpeedDialScreen(onBack = pop)
        }
    }
}
