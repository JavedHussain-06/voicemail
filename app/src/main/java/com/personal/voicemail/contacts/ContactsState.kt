package com.personal.voicemail.contacts

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Bumped after any change to contacts so open screens reload. */
object ContactsEvents {
    var version by mutableIntStateOf(0)
        private set

    fun bump() { version++ }

    /** A message (and optional undo list) the contacts list shows after a delete made on another screen. */
    var pendingMessage by mutableStateOf<String?>(null)
    var pendingUndo by mutableStateOf<List<TrashEntry>?>(null)
}

/** Where the dialer's contact screens can go. The stack lives in MainActivity; Back pops it. */
sealed class ContactsScreen {
    /** A person from Recents or Contacts. [contactId] is null for a number that is not saved. */
    data class Detail(val name: String?, val number: String, val contactId: Long? = null) : ContactsScreen()
    /** New contact ([rawId] null) or edit one raw contact. */
    data class Editor(val rawId: Long? = null, val contactId: Long? = null, val prefillNumber: String? = null, val prefillName: String? = null, val profile: Boolean = false) : ContactsScreen()
    data object MyCard : ContactsScreen()
    data object Accounts : ContactsScreen()
    data object Groups : ContactsScreen()
    data class GroupMembers(val groupId: Long) : ContactsScreen()
    data object Trash : ContactsScreen()
    data object Duplicates : ContactsScreen()
    data object ImportExport : ContactsScreen()
    data object Settings : ContactsScreen()
    data object Blocked : ContactsScreen()
    data object SpeedDial : ContactsScreen()
}

/** The contact settings (same options as the stock Contacts app). */
object ContactsPrefs {
    private const val FILE = "contacts_prefs"
    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun sortByLast(c: Context) = sp(c).getBoolean("sort_last", false)
    fun setSortByLast(c: Context, v: Boolean) { sp(c).edit().putBoolean("sort_last", v).apply(); ContactsEvents.bump() }

    fun showOnlyWithNumbers(c: Context) = sp(c).getBoolean("only_numbers", false)
    fun setShowOnlyWithNumbers(c: Context, v: Boolean) { sp(c).edit().putBoolean("only_numbers", v).apply(); ContactsEvents.bump() }

    fun showCompany(c: Context) = sp(c).getBoolean("show_company", true)
    fun setShowCompany(c: Context, v: Boolean) { sp(c).edit().putBoolean("show_company", v).apply(); ContactsEvents.bump() }

    fun showNumber(c: Context) = sp(c).getBoolean("show_number", true)
    fun setShowNumber(c: Context, v: Boolean) { sp(c).edit().putBoolean("show_number", v).apply(); ContactsEvents.bump() }

    /** Account keys the user switched off in "Display by account". Empty means show everything. */
    fun hiddenAccounts(c: Context): Set<String>? = if (sp(c).contains("hidden_accounts")) sp(c).getStringSet("hidden_accounts", emptySet()) else null

    /** Until the user chooses, accounts that belong to apps (WhatsApp, Meet, Telegram) are hidden, like the stock Contacts app. */
    fun effectiveHidden(c: Context, accounts: List<AccountInfo>): Set<String> =
        hiddenAccounts(c) ?: accounts.filter { !it.ref.isWritable }.map { it.ref.key }.toSet()
    fun setHiddenAccounts(c: Context, keys: Set<String>) { sp(c).edit().putStringSet("hidden_accounts", keys).apply(); ContactsEvents.bump() }

    /** Where new contacts are saved by default (AccountRef.key). Null means ask every time. */
    fun defaultAccountKey(c: Context): String? = sp(c).getString("default_account", null)
    fun setDefaultAccountKey(c: Context, key: String?) { sp(c).edit().putString("default_account", key).apply() }

    // Speed dial: key 2..9 -> number, one key per person (see SpeedDialRules)
    fun speedDial(c: Context): Map<Int, String> {
        val stored = SpeedDialRules.KEYS.mapNotNull { k -> sp(c).getString("speed_$k", null)?.let { k to it } }.toMap()
        val clean = SpeedDialRules.withoutRepeats(stored)
        // Tidy up repeats left from before the one-key rule.
        if (clean != stored) write(c, clean)
        return clean
    }
    fun saveSpeedDial(c: Context, map: Map<Int, String>) { write(c, map); ContactsEvents.bump() }
    private fun write(c: Context, map: Map<Int, String>) {
        val edit = sp(c).edit()
        SpeedDialRules.KEYS.forEach { k -> val number = map[k]; if (number.isNullOrBlank()) edit.remove("speed_$k") else edit.putString("speed_$k", number) }
        edit.apply()
    }
}
