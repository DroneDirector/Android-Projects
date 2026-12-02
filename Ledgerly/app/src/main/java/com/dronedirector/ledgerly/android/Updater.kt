package com.dronedirector.ledgerly.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app updates from the GitHub Releases page (releases tagged "ledgerly-1.0.N").
 * Downloads the new APK and hands it to Android's installer; the app's fixed signing key
 * means it installs over the current version and keeps all data.
 */
object Updater {
    private const val API = "https://api.github.com/repos/DroneDirector/Android-Projects/releases?per_page=40"

    data class Release(val versionCode: Int, val name: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

    fun currentVersionCode(context: Context): Int {
        val pi = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
    }

    fun currentVersionName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""

    /** Newest Ledgerly release, or null. Network call: run off the main thread. */
    fun latest(): Release? = runCatching {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 15_000; c.readTimeout = 20_000
        val arr = c.inputStream.use { JSONArray(String(it.readBytes())) }
        c.disconnect()
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.optString("tag_name").startsWith("ledgerly-") && !it.optBoolean("draft") }
            .mapNotNull { r ->
                val code = r.optString("tag_name").substringAfterLast(".").toIntOrNull() ?: return@mapNotNull null
                val assets = r.optJSONArray("assets") ?: return@mapNotNull null
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") } ?: return@mapNotNull null
                Release(code, r.optString("name"), r.optString("body"), apk.optString("browser_download_url"), apk.optLong("size"))
            }
            .maxByOrNull { it.versionCode }
    }.getOrNull()

    /** Downloads the APK, reporting progress 0..1. Off the main thread. */
    fun download(context: Context, r: Release, progress: (Float) -> Unit): File {
        val out = File(context.cacheDir, "pdf/update.apk").apply { parentFile?.mkdirs() }
        var url = r.apkUrl
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000; c.readTimeout = 60_000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) { url = c.getHeaderField("Location"); c.disconnect(); hops++; continue }
            break
        }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: r.sizeBytes
        c.inputStream.use { inp ->
            out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    val n = inp.read(buf); if (n < 0) break
                    o.write(buf, 0, n); done += n
                    if (total > 0) progress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        c.disconnect()
        return out
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun install(context: Context, apk: File) {
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Platform.uriFor(context, apk), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(i)
    }
}
