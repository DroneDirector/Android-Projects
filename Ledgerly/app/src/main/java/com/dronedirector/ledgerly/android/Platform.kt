package com.dronedirector.ledgerly.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File

/** Android-only helpers: sharing, printing and reading/writing files the user picks. */
object Platform {
    fun uriFor(context: Context, f: File): Uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)

    fun share(context: Context, f: File, mime: String, subject: String = "", text: String = "", email: String = "") {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uriFor(context, f))
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (text.isNotBlank()) putExtra(Intent.EXTRA_TEXT, text)
            if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(i, "Send with…"))
    }

    fun print(context: Context, f: File, jobName: String) {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(jobName, object : PrintDocumentAdapter() {
            override fun onLayout(
                old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?,
                cb: LayoutResultCallback, extras: Bundle?,
            ) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(
                    PrintDocumentInfo.Builder(f.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true,
                )
            }

            override fun onWrite(
                pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback,
            ) {
                runCatching {
                    f.inputStream().use { inp -> ParcelFileDescriptor.AutoCloseOutputStream(dest).use { inp.copyTo(it) } }
                    cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { cb.onWriteFailed(it.message) }
            }
        }, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    fun readBytes(context: Context, uri: Uri): ByteArray? =
        runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()

    fun writeBytes(context: Context, uri: Uri, bytes: ByteArray): Boolean =
        runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }; true }.getOrDefault(false)

    fun cacheFile(context: Context, name: String, bytes: ByteArray): File =
        File(context.cacheDir, "pdf").apply { mkdirs() }.let { File(it, name).apply { writeBytes(bytes) } }
}
