package com.dronedirector.ledgerly

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.dronedirector.ledgerly.android.Prefs
import com.dronedirector.ledgerly.android.Vault
import com.dronedirector.ledgerly.ui.LedgerlyApp
import com.dronedirector.ledgerly.ui.LedgerlyTheme

class MainActivity : FragmentActivity() {
    private lateinit var vault: Vault
    private lateinit var prefs: Prefs
    private var stoppedAt = 0L

    /** True while the app-lock screen (fingerprint / face / phone PIN) is showing. */
    var locked by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vault = Vault(applicationContext)
        prefs = Prefs(applicationContext)
        locked = prefs.appLock
        setContent {
            LaunchedEffect(prefs.blockScreenshots) {
                if (prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LedgerlyTheme(prefs.theme) {
                LedgerlyApp(this, vault, prefs)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        if (prefs.appLock && stoppedAt > 0 &&
            SystemClock.elapsedRealtime() - stoppedAt >= prefs.lockAfterMin * 60_000L) locked = true
    }
}
