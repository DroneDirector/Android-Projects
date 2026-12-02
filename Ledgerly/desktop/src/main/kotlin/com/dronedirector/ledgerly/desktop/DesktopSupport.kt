package com.dronedirector.ledgerly.desktop

import com.dronedirector.ledgerly.core.KeyProtector
import com.dronedirector.ledgerly.core.KeyValue
import com.sun.jna.platform.win32.Crypt32Util
import org.json.JSONObject
import java.io.File

/** Windows' own data protection (DPAPI): only this Windows user on this PC can unprotect the data. */
object WindowsProtector : KeyProtector {
    override fun protect(data: ByteArray): ByteArray = Crypt32Util.cryptProtectData(data)
    override fun unprotect(data: ByteArray): ByteArray = Crypt32Util.cryptUnprotectData(data)

    val available: Boolean by lazy {
        System.getProperty("os.name").orEmpty().startsWith("Windows") &&
            runCatching { unprotect(protect(byteArrayOf(1, 2, 3))).contentEquals(byteArrayOf(1, 2, 3)) }.getOrDefault(false)
    }
}

/** App settings in a small JSON file next to the data. */
class FileKeyValue(private val file: File) : KeyValue {
    private val o: JSONObject = runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject())
    private fun save() = runCatching {
        val tmp = File(file.parentFile, file.name + ".tmp"); tmp.writeText(o.toString(2))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
    @Synchronized override fun getString(key: String, def: String): String = o.optString(key, def)
    @Synchronized override fun putString(key: String, value: String) { o.put(key, value); save() }
    @Synchronized override fun getBoolean(key: String, def: Boolean): Boolean = o.optBoolean(key, def)
    @Synchronized override fun putBoolean(key: String, value: Boolean) { o.put(key, value); save() }
    @Synchronized override fun getInt(key: String, def: Int): Int = o.optInt(key, def)
    @Synchronized override fun putInt(key: String, value: Int) { o.put(key, value); save() }
    @Synchronized override fun getLong(key: String, def: Long): Long = o.optLong(key, def)
    @Synchronized override fun putLong(key: String, value: Long) { o.put(key, value); save() }
}

/** Where Ledgerly keeps its (encrypted) data on this PC: %APPDATA%\Ledgerly. */
fun dataDir(): File {
    val base = System.getenv("APPDATA")?.let { File(it) } ?: File(System.getProperty("user.home"), ".ledgerly")
    return File(base, "Ledgerly").apply { mkdirs() }
}

/** Windows: keeps the Ledgerly Pro window out of screenshots, screen recordings and screen sharing. */
object ScreenshotBlocker {
    private interface User32Ex : com.sun.jna.win32.StdCallLibrary {
        fun SetWindowDisplayAffinity(hWnd: com.sun.jna.platform.win32.WinDef.HWND, affinity: Int): Boolean
    }
    private val lib: User32Ex? = runCatching {
        if (System.getProperty("os.name").lowercase().contains("win"))
            com.sun.jna.Native.load("user32", User32Ex::class.java, com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS) else null
    }.getOrNull()
    val available: Boolean get() = lib != null

    fun apply(window: java.awt.Window, block: Boolean) {
        val l = lib ?: return
        runCatching {
            val hwnd = com.sun.jna.platform.win32.WinDef.HWND(com.sun.jna.Native.getComponentPointer(window))
            // WDA_EXCLUDEFROMCAPTURE (Windows 10 2004+); falls back to WDA_MONITOR (shows black) on older Windows.
            if (!l.SetWindowDisplayAffinity(hwnd, if (block) 0x11 else 0)) if (block) l.SetWindowDisplayAffinity(hwnd, 0x01)
        }
    }
}
