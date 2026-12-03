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
    var lockAfterMin by mutableStateOf(kv.getInt("lockAfterMin", 0))
        private set
    /** App-lock methods (each only used where the device supports it). */
    var useBiometric by mutableStateOf(kv.getBoolean("useBiometric", true))
        private set
    var useDeviceLock by mutableStateOf(kv.getBoolean("useDeviceLock", true))
        private set
    var hasPin by mutableStateOf(kv.getString("pinHash", "").isNotBlank())
        private set
    /** Settings → Preferences. */
    var datePattern by mutableStateOf(kv.getString("datePattern", "dd.MM.yyyy"))
        private set
    /** "home", "sales", "expenses", "customers", "time". */
    var openingScreen by mutableStateOf(kv.getString("openingScreen", "home"))
        private set
    /** Longest side of uploaded receipt images in pixels (0 = original size). */
    var imageMaxSide by mutableStateOf(kv.getInt("imageMaxSide", 2000))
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
    fun putFlag(key: String, v: Boolean) = kv.putBoolean(key, v)
    fun text(key: String): String = kv.getString(key, "")
    fun putText(key: String, v: String) = kv.putString(key, v)

    fun putAppLanguage(v: String) { appLanguage = v; kv.putString("appLanguage", v) }
    fun putTheme(v: String) { theme = v; kv.putString("theme", v) }
    fun putAppLock(v: Boolean) { appLock = v; kv.putBoolean("appLock", v) }
    fun putLockAfter(v: Int) { lockAfterMin = v; kv.putInt("lockAfterMin", v) }
    // ---------- app activation (placeholder until the licence server exists) ----------
    var licenseKey by mutableStateOf(kv.getString("licenseKey", ""))
        private set
    val activatedAt: Long get() = kv.getLong("activatedAt", 0L)
    /** First start of the app on this device (for the trial period). */
    val firstRun: Long get() = kv.getLong("firstRun", 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also { kv.putLong("firstRun", it) }
    val deviceId: String get() = kv.getString("deviceId", "").ifBlank { java.util.UUID.randomUUID().toString().take(13).uppercase().also { kv.putString("deviceId", it) } }
    fun putLicense(key: String) {
        licenseKey = key; kv.putString("licenseKey", key)
        kv.putLong("activatedAt", if (key.isBlank()) 0L else System.currentTimeMillis())
    }

    /** Phone/tablet: hide the status and navigation bars (swipe from the edge to see them). */
    var fullScreen by mutableStateOf(kv.getBoolean("fullScreen", true))
        private set
    /** Settings → Badges (silent; can be switched off completely). */
    var showBadges by mutableStateOf(kv.getBoolean("showBadges", true))
        private set
    fun putShowBadges(v: Boolean) { showBadges = v; kv.putBoolean("showBadges", v) }

    fun putFullScreen(v: Boolean) { fullScreen = v; kv.putBoolean("fullScreen", v) }

    fun putDatePattern(v: String) { datePattern = v; kv.putString("datePattern", v); Formats.datePattern = v }
    fun putOpeningScreen(v: String) { openingScreen = v; kv.putString("openingScreen", v) }
    fun putImageMaxSide(v: Int) { imageMaxSide = v; kv.putInt("imageMaxSide", v) }
    fun putUseBiometric(v: Boolean) { useBiometric = v; kv.putBoolean("useBiometric", v) }
    fun putUseDeviceLock(v: Boolean) { useDeviceLock = v; kv.putBoolean("useDeviceLock", v) }

    // ---------- Ledgerly's own app PIN (stored only as a salted PBKDF2 hash) ----------
    fun setPin(pin: String?) {
        if (pin.isNullOrBlank()) { kv.putString("pinHash", ""); kv.putString("pinSalt", ""); hasPin = false; return }
        val salt = Crypto.random(16)
        val h = Crypto.deriveKey(pin.toCharArray(), salt, 60_000).encoded
        kv.putString("pinSalt", java.util.Base64.getEncoder().encodeToString(salt))
        kv.putString("pinHash", java.util.Base64.getEncoder().encodeToString(h))
        kv.putInt("pinFails", 0)
        kv.putInt("pinLength", pin.length)
        hasPin = true
    }

    // ---------- unlock pattern (dots 1–9 in drawing order, stored only as a salted hash) ----------
    var hasPattern by mutableStateOf(kv.getString("patternHash", "").isNotBlank())
        private set

    fun setPattern(seq: String?) {
        if (seq.isNullOrBlank()) { kv.putString("patternHash", ""); kv.putString("patternSalt", ""); hasPattern = false; return }
        val salt = Crypto.random(16)
        val h = Crypto.deriveKey("pattern:$seq".toCharArray(), salt, 60_000).encoded
        kv.putString("patternSalt", java.util.Base64.getEncoder().encodeToString(salt))
        kv.putString("patternHash", java.util.Base64.getEncoder().encodeToString(h))
        kv.putInt("pinFails", 0)
        hasPattern = true
    }

    /** Checks the pattern; wrong tries count together with wrong PINs. */
    fun checkPattern(seq: String): Boolean {
        val salt = runCatching { java.util.Base64.getDecoder().decode(kv.getString("patternSalt", "")) }.getOrNull() ?: return false
        val want = runCatching { java.util.Base64.getDecoder().decode(kv.getString("patternHash", "")) }.getOrNull() ?: return false
        val got = Crypto.deriveKey("pattern:$seq".toCharArray(), salt, 60_000).encoded
        val ok = java.security.MessageDigest.isEqual(want, got)
        kv.putInt("pinFails", if (ok) 0 else kv.getInt("pinFails", 0) + 1)
        return ok
    }

    /** Checks the PIN; counts wrong tries. */
    fun checkPin(pin: String): Boolean {
        val salt = runCatching { java.util.Base64.getDecoder().decode(kv.getString("pinSalt", "")) }.getOrNull() ?: return false
        val want = runCatching { java.util.Base64.getDecoder().decode(kv.getString("pinHash", "")) }.getOrNull() ?: return false
        val got = Crypto.deriveKey(pin.toCharArray(), salt, 60_000).encoded
        val ok = java.security.MessageDigest.isEqual(want, got)
        kv.putInt("pinFails", if (ok) 0 else kv.getInt("pinFails", 0) + 1)
        return ok
    }
    val pinFails: Int get() = kv.getInt("pinFails", 0)
    val pinLength: Int get() = kv.getInt("pinLength", 0)
    fun resetPinFails() = kv.putInt("pinFails", 0)
    fun putHideAmounts(v: Boolean) { hideAmounts = v; kv.putBoolean("hideAmounts", v) }
    fun putBlockScreenshots(v: Boolean) { blockScreenshots = v; kv.putBoolean("blockScreenshots", v) }
    fun putAutoUpdateCheck(v: Boolean) { autoUpdateCheck = v; kv.putBoolean("autoUpdateCheck", v) }
    fun putBackupReminder(v: Boolean) { backupReminder = v; kv.putBoolean("backupReminder", v) }
    fun markBackup() { lastBackup = System.currentTimeMillis(); kv.putLong("lastBackup", lastBackup) }
}
