package com.dronedirector.ledgerly.core

import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app updates from the GitHub Releases page. Phone releases are tagged "ledgerly-1.0.N"
 * (APK + delta patches), PC releases "ledgerly-pc-1.0.N" (Windows installer).
 *
 * Delta updates: when the release has a patch from the installed version, only the patch is
 * downloaded and the new file is rebuilt from the installed one, then checked against the
 * release's SHA-256. If anything doesn't match, it falls back to the full download.
 */
object Updates {
    private const val API = "https://api.github.com/repos/DroneDirector/Android-Projects/releases?per_page=60"

    data class Release(
        val versionCode: Int, val name: String, val notes: String, val fileUrl: String, val sizeBytes: Long,
        val fileName: String = "", val shaUrl: String = "", val deltaUrl: String = "", val deltaSize: Long = 0L,
    ) {
        val hasDelta: Boolean get() = deltaUrl.isNotBlank() && shaUrl.isNotBlank()
        /** What will actually be downloaded. */
        val downloadSize: Long get() = if (hasDelta) deltaSize else sizeBytes
    }

    /** Newest release whose tag is [tagPrefix] + "1.0.N" and that has a file ending in [suffix]. Off the UI thread. */
    fun latest(tagPrefix: String, suffix: String, currentCode: Int): Release? = runCatching {
        val c = URL(API).openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.connectTimeout = 15_000; c.readTimeout = 20_000
        val arr = c.inputStream.use { JSONArray(String(it.readBytes())) }
        c.disconnect()
        val tag = Regex("^" + Regex.escape(tagPrefix) + """1\.0\.(\d+)$""")
        (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { !it.optBoolean("draft") }
            .mapNotNull { r ->
                val code = tag.find(r.optString("tag_name"))?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
                val assets = r.optJSONArray("assets") ?: return@mapNotNull null
                val list = (0 until assets.length()).map { assets.getJSONObject(it) }
                val file = list.firstOrNull { it.optString("name").endsWith(suffix) } ?: return@mapNotNull null
                val sha = list.firstOrNull { it.optString("name").endsWith("$suffix.sha256") }
                val delta = list.firstOrNull { it.optString("name").endsWith("-1.0.$currentCode-to-1.0.$code.delta") || it.optString("name").endsWith("1.0.$currentCode-to-1.0.$code.delta") }
                Release(
                    code, r.optString("name"), r.optString("body"), file.optString("browser_download_url"), file.optLong("size"),
                    file.optString("name"), sha?.optString("browser_download_url") ?: "",
                    delta?.optString("browser_download_url") ?: "", delta?.optLong("size") ?: 0L,
                )
            }
            .maxByOrNull { it.versionCode }
    }.getOrNull()

    /** Gets the new file into [out] — by delta patch from [installed] when possible — reporting progress 0..1. */
    fun download(r: Release, out: File, installed: File?, progress: (Float) -> Unit): File {
        out.parentFile?.mkdirs()
        if (r.hasDelta && installed != null && installed.exists()) {
            val ok = runCatching {
                val expected = String(fetch(r.shaUrl)).trim().substringBefore(" ").lowercase()
                val patch = fetch(r.deltaUrl) { p -> progress(p * 0.8f) }
                progress(0.85f)
                val rebuilt = DeltaPatch.apply(installed.readBytes(), patch)
                progress(0.95f)
                if (DeltaPatch.sha256(rebuilt) != expected) error("checksum mismatch")
                out.writeBytes(rebuilt)
                progress(1f)
            }.isSuccess
            if (ok) return out
        }
        out.writeBytes(fetch(r.fileUrl, r.sizeBytes, progress))
        return out
    }

    private fun fetch(startUrl: String, sizeHint: Long = 0L, progress: ((Float) -> Unit)? = null): ByteArray {
        var url = startUrl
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
        if (c.responseCode !in 200..299) { c.disconnect(); error("HTTP ${c.responseCode}") }
        val total = c.contentLengthLong.takeIf { it > 0 } ?: sizeHint
        val o = ByteArrayOutputStream(if (total in 1L..Int.MAX_VALUE.toLong()) total.toInt() else 1 shl 20)
        c.inputStream.use { inp ->
            val buf = ByteArray(64 * 1024); var done = 0L
            while (true) {
                val n = inp.read(buf); if (n < 0) break
                o.write(buf, 0, n); done += n
                if (total > 0) progress?.invoke((done.toFloat() / total).coerceIn(0f, 1f))
            }
        }
        c.disconnect()
        return o.toByteArray()
    }
}
