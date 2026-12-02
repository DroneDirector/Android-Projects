package com.dronedirector.ledgerly.android

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Device-only app settings (not business data, so not encrypted or synced). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("ledgerly_prefs", Context.MODE_PRIVATE)

    var theme by mutableStateOf(sp.getString("theme", "system") ?: "system")
        private set
    var appLock by mutableStateOf(sp.getBoolean("appLock", false))
        private set
    var lockAfterMin by mutableStateOf(sp.getInt("lockAfterMin", 1))
        private set
    var hideAmounts by mutableStateOf(sp.getBoolean("hideAmounts", false))
        private set
    var blockScreenshots by mutableStateOf(sp.getBoolean("blockScreenshots", false))
        private set
    var autoUpdateCheck by mutableStateOf(sp.getBoolean("autoUpdateCheck", true))
        private set
    var backupReminder by mutableStateOf(sp.getBoolean("backupReminder", true))
        private set
    var lastBackup by mutableStateOf(sp.getLong("lastBackup", 0L))
        private set

    /** The open screens, so the app reopens exactly where you were. */
    val navStack: String get() = sp.getString("navStack", "") ?: ""
    fun putNavStack(v: String) { sp.edit().putString("navStack", v).apply() }

    /** "" = follow the phone's language; "en", "da" or "fo". */
    var appLanguage by mutableStateOf(sp.getString("appLanguage", "") ?: "")
        private set
    fun putAppLanguage(v: String) { appLanguage = v; sp.edit().putString("appLanguage", v).apply() }

    fun putTheme(v: String) { theme = v; sp.edit().putString("theme", v).apply() }
    fun putAppLock(v: Boolean) { appLock = v; sp.edit().putBoolean("appLock", v).apply() }
    fun putLockAfter(v: Int) { lockAfterMin = v; sp.edit().putInt("lockAfterMin", v).apply() }
    fun putHideAmounts(v: Boolean) { hideAmounts = v; sp.edit().putBoolean("hideAmounts", v).apply() }
    fun putBlockScreenshots(v: Boolean) { blockScreenshots = v; sp.edit().putBoolean("blockScreenshots", v).apply() }
    fun putAutoUpdateCheck(v: Boolean) { autoUpdateCheck = v; sp.edit().putBoolean("autoUpdateCheck", v).apply() }
    fun putBackupReminder(v: Boolean) { backupReminder = v; sp.edit().putBoolean("backupReminder", v).apply() }
    fun markBackup() { lastBackup = System.currentTimeMillis(); sp.edit().putLong("lastBackup", lastBackup).apply() }
}
