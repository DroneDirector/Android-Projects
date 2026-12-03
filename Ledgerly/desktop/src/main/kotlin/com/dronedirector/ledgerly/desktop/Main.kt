package com.dronedirector.ledgerly.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.dronedirector.ledgerly.core.I18n
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.ui.AppSession
import com.dronedirector.ledgerly.ui.LedgerlyApp
import com.dronedirector.ledgerly.ui.LedgerlyTheme
import kotlinx.coroutines.delay
import java.awt.Dimension
import java.net.InetAddress
import javax.swing.SwingUtilities
import javax.swing.Timer

fun main() {
    val dir = dataDir()
    val pcName = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC")
    val vault = Vault(dir, "Windows · $pcName", if (WindowsProtector.available) WindowsProtector else null) { delay, task ->
        if (delay <= 0) SwingUtilities.invokeLater { task() }
        else Timer(delay.toInt()) { task() }.apply { isRepeats = false; start() }
    }
    val prefs = Prefs(FileKeyValue(java.io.File(dir, "settings.json")))
    I18n.setLanguage(prefs.appLanguage)
    com.dronedirector.ledgerly.core.Formats.datePattern = prefs.datePattern
    val session = AppSession()
    // A fresh start (the app was fully closed) always asks you to unlock. Only minimizing skips it,
    // unless "Also lock when minimized" is on.
    session.locked = true

    application {
        val state = rememberWindowState(size = DpSize(1280.dp, 840.dp))
        var uiKey by remember { mutableIntStateOf(0) }
        Window(
            onCloseRequest = { vault.touchSession(); exitApplication() },
            state = state,
            title = "Ledgerly Pro",
            icon = painterResource("icon.png"),
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(420, 560)
                // App lock on PC: lock when Ledgerly Pro has been in the background long enough.
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) { session.stoppedAt = System.currentTimeMillis() }
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) {
                        if (prefs.appLock && prefs.lockAfterMin > 0 && session.store != null && session.stoppedAt > 0 &&
                            System.currentTimeMillis() - session.stoppedAt >= prefs.lockAfterMin * 60_000L) session.locked = true
                        if (session.store != null) vault.pullIfNewer()
                    }
                })
                // "Immediately": lock as soon as the window is minimized (it keeps running).
                window.addWindowStateListener { e ->
                    if (e.newState and java.awt.Frame.ICONIFIED != 0 && prefs.appLock && session.store != null) session.locked = true
                }
            }
            val platform = remember { DesktopPlatform(vault, prefs, session, { window }, { uiKey++ }) }
            LaunchedEffect(prefs.blockScreenshots) { ScreenshotBlocker.apply(window, prefs.blockScreenshots) }
            LedgerlyTheme(prefs.theme) {
                Box(Modifier.fillMaxSize()) {
                    key(uiKey) { LedgerlyApp(platform) }
                    platform.message?.let { msg ->
                        LaunchedEffect(msg) { delay(4000); platform.message = null }
                        Snackbar(Modifier.align(Alignment.BottomCenter).padding(24.dp)) { Text(msg) }
                    }
                }
            }
        }
    }
}
