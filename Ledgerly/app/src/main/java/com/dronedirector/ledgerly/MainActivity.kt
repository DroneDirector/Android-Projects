package com.dronedirector.ledgerly

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.fragment.app.FragmentActivity
import com.dronedirector.ledgerly.android.AndroidPlatform
import com.dronedirector.ledgerly.android.Reminders
import com.dronedirector.ledgerly.ui.LedgerlyApp
import com.dronedirector.ledgerly.ui.LedgerlyTheme

class MainActivity : FragmentActivity() {
    val app: LedgerlyApplication get() = application as LedgerlyApplication

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intent?.getStringExtra(Reminders.EXTRA_DOC)?.let { app.session.pendingDoc = it }
        intent?.getStringExtra(com.dronedirector.ledgerly.android.LedgerlyWidget.EXTRA_ROUTE)?.let { app.session.pendingRoute = it }
        val prefs = app.prefs
        val platform = AndroidPlatform(this, app.vault, prefs, app.session)
        setContent {
            LaunchedEffect(prefs.blockScreenshots) {
                if (prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LedgerlyTheme(prefs.theme) {
                LedgerlyApp(platform)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Reminders.EXTRA_DOC)?.let { app.session.pendingDoc = it }
        intent.getStringExtra(com.dronedirector.ledgerly.android.LedgerlyWidget.EXTRA_ROUTE)?.let { app.session.pendingRoute = it }
    }

    override fun onStop() {
        super.onStop()
        // Going to another app (not just split-screen focus changes, which don't stop the activity).
        if (!isChangingConfigurations) {
            app.session.stoppedAt = SystemClock.elapsedRealtime()
            app.vault.touchSession()
        }
    }

    override fun onStart() {
        super.onStart()
        val p = app.prefs
        val s = app.session
        if (p.appLock && s.store != null && s.stoppedAt > 0 &&
            SystemClock.elapsedRealtime() - s.stoppedAt >= p.lockAfterMin * 60_000L) s.locked = true
        // Back in the app: fetch anything changed on your other devices.
        if (s.store != null) app.vault.pullIfNewer()
    }
}
