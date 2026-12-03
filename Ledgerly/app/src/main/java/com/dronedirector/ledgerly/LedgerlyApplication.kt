package com.dronedirector.ledgerly

import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.dronedirector.ledgerly.android.AndroidPlatform
import com.dronedirector.ledgerly.core.I18n
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.ui.AppSession

/**
 * Holds the signed-in session for as long as the app process lives, so switching apps,
 * rotating, split screen or a recreated window never signs you out or reloads anything.
 */
class LedgerlyApplication : Application() {
    lateinit var vault: Vault
    lateinit var prefs: Prefs
    val session = AppSession()

    override fun onCreate() {
        super.onCreate()
        val main = Handler(Looper.getMainLooper())
        vault = Vault(filesDir, Build.MODEL ?: "Android", AndroidPlatform.keyProtector) { delay, task -> main.postDelayed({ task() }, delay) }
        prefs = Prefs(AndroidPlatform.keyValue(this, "ledgerly_prefs"))
        I18n.setLanguage(prefs.appLanguage)
        com.dronedirector.ledgerly.core.Formats.datePattern = prefs.datePattern
        // Locking on a fresh start is decided in MainActivity (it can tell a new start from a return).
    }
}
