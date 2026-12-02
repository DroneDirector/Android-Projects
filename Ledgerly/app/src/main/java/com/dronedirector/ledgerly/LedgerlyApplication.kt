package com.dronedirector.ledgerly

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dronedirector.ledgerly.android.Prefs
import com.dronedirector.ledgerly.android.Vault
import com.dronedirector.ledgerly.core.Store

/**
 * Holds the signed-in session for as long as the app process lives, so switching apps,
 * rotating, split screen or a recreated window never signs you out or reloads anything.
 */
class LedgerlyApplication : Application() {
    lateinit var vault: Vault
    lateinit var prefs: Prefs

    /** The open (decrypted) data, or null when signed out. */
    var store by mutableStateOf<Store?>(null)

    /** True while the app-lock screen is showing. */
    var locked by mutableStateOf(false)

    /** An invoice to open (from a reminder notification). */
    var pendingDoc by mutableStateOf<String?>(null)

    /** When the app last went to the background (elapsedRealtime), 0 = never. */
    var stoppedAt = 0L

    override fun onCreate() {
        super.onCreate()
        vault = Vault(this)
        prefs = Prefs(this)
        com.dronedirector.ledgerly.core.I18n.setLanguage(prefs.appLanguage)
        locked = prefs.appLock
    }
}
