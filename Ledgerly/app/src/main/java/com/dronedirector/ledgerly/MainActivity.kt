package com.dronedirector.ledgerly

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.fragment.app.FragmentActivity
import com.dronedirector.ledgerly.android.Reminders
import com.dronedirector.ledgerly.ui.LedgerlyApp
import com.dronedirector.ledgerly.ui.LedgerlyTheme

class MainActivity : FragmentActivity() {
    val app: LedgerlyApplication get() = application as LedgerlyApplication

    var locked: Boolean
        get() = app.locked
        set(v) { app.locked = v }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.getStringExtra(Reminders.EXTRA_DOC)?.let { app.pendingDoc = it }
        val prefs = app.prefs
        setContent {
            LaunchedEffect(prefs.blockScreenshots) {
                if (prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LedgerlyTheme(prefs.theme) {
                LedgerlyApp(this, app.vault, prefs)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Reminders.EXTRA_DOC)?.let { app.pendingDoc = it }
    }

    override fun onStop() {
        super.onStop()
        // Going to another app (not just split-screen focus changes, which don't stop the activity).
        if (!isChangingConfigurations) {
            app.stoppedAt = SystemClock.elapsedRealtime()
            app.vault.touchSession()
        }
    }

    override fun onStart() {
        super.onStart()
        val p = app.prefs
        if (p.appLock && app.store != null && app.stoppedAt > 0 &&
            SystemClock.elapsedRealtime() - app.stoppedAt >= p.lockAfterMin * 60_000L) app.locked = true
    }
}
