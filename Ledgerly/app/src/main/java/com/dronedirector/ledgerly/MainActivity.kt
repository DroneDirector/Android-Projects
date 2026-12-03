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
        // Started fresh (fully closed, swiped away, or after the power button): always ask to unlock.
        // Coming back from minimized keeps the same screen (or is restored with saved state) — no lock,
        // unless "Also lock when minimized" is on (handled in onStart).
        if (savedInstanceState == null) app.session.locked = true
        enableEdgeToEdge()
        intent?.getStringExtra(Reminders.EXTRA_DOC)?.let { app.session.pendingDoc = it }
        intent?.getStringExtra(com.dronedirector.ledgerly.android.LedgerlyWidget.EXTRA_ROUTE)?.let { app.session.pendingRoute = it }
        val prefs = app.prefs
        val platform = AndroidPlatform(this, app.vault, prefs, app.session)
        if (android.os.Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        applyFullScreen()
        setContent {
            LaunchedEffect(prefs.fullScreen) { applyFullScreen() }
            LaunchedEffect(prefs.blockScreenshots) {
                if (prefs.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            LedgerlyTheme(prefs.theme) {
                LedgerlyApp(platform)
            }
        }
    }

    /** Full screen: the Android bars stay hidden; a swipe from the top or bottom shows them for a moment. */
    private fun applyFullScreen() {
        val c = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        if (app.prefs.fullScreen && !isInMultiWindowMode) {
            c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Back to full screen after the notification shade, a dialog or another app.
        if (hasFocus) applyFullScreen()
    }

    override fun onResume() { super.onResume(); applyFullScreen() }

    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        applyFullScreen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(Reminders.EXTRA_DOC)?.let { app.session.pendingDoc = it }
        intent.getStringExtra(com.dronedirector.ledgerly.android.LedgerlyWidget.EXTRA_ROUTE)?.let { app.session.pendingRoute = it }
    }

    override fun onStop() {
        super.onStop()
        // Going to another app (not just split-screen focus changes, which don't stop the activity).
        // (Not while the lock screen is up: the phone's own unlock screen must not lock us again.)
        if (!isChangingConfigurations && !app.session.locked) {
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
