package com.dronedirector.ledgerly.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Simple key–value storage supplied by the platform (SharedPreferences on Android, a settings file on PC). */
interface KeyValue {
    fun getString(key: String, def: String): String
    fun putString(key: String, value: String)
    fun getBoolean(key: String, def: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getInt(key: String, def: Int): Int
    fun putInt(key: String, value: Int)
    fun getLong(key: String, def: Long): Long
    fun putLong(key: String, value: Long)
}

/** Device-only app settings (not business data, so not encrypted or synced). */
class Prefs(private val kv: KeyValue) {
    var theme by mutableStateOf(kv.getString("theme", "system"))
        private set
    var appLock by mutableStateOf(kv.getBoolean("appLock", false))
        private set
    var lockAfterMin by mutableStateOf(kv.getInt("lockAfterMin", 1))
        private set
    var hideAmounts by mutableStateOf(kv.getBoolean("hideAmounts", false))
        private set
    var blockScreenshots by mutableStateOf(kv.getBoolean("blockScreenshots", false))
        private set
    var autoUpdateCheck by mutableStateOf(kv.getBoolean("autoUpdateCheck", true))
        private set
    var backupReminder by mutableStateOf(kv.getBoolean("backupReminder", true))
        private set
    var lastBackup by mutableStateOf(kv.getLong("lastBackup", 0L))
        private set
    /** "" = follow the device language; "en", "da" or "fo". */
    var appLanguage by mutableStateOf(kv.getString("appLanguage", ""))
        private set

    /** The open screens, so the app reopens exactly where you were. */
    val navStack: String get() = kv.getString("navStack", "")
    fun putNavStack(v: String) = kv.putString("navStack", v)

    fun flag(key: String): Boolean = kv.getBoolean(key, false)
    fun setFlag(key: String) = kv.putBoolean(key, true)

    fun putAppLanguage(v: String) { appLanguage = v; kv.putString("appLanguage", v) }
    fun putTheme(v: String) { theme = v; kv.putString("theme", v) }
    fun putAppLock(v: Boolean) { appLock = v; kv.putBoolean("appLock", v) }
    fun putLockAfter(v: Int) { lockAfterMin = v; kv.putInt("lockAfterMin", v) }
    fun putHideAmounts(v: Boolean) { hideAmounts = v; kv.putBoolean("hideAmounts", v) }
    fun putBlockScreenshots(v: Boolean) { blockScreenshots = v; kv.putBoolean("blockScreenshots", v) }
    fun putAutoUpdateCheck(v: Boolean) { autoUpdateCheck = v; kv.putBoolean("autoUpdateCheck", v) }
    fun putBackupReminder(v: Boolean) { backupReminder = v; kv.putBoolean("backupReminder", v) }
    fun markBackup() { lastBackup = System.currentTimeMillis(); kv.putLong("lastBackup", lastBackup) }
}
