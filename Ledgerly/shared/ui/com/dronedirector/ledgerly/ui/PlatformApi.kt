package com.dronedirector.ledgerly.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.Updates
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import java.io.File

/**
 * Everything the shared screens need from the device. The phone app (Android) and the PC app
 * (Windows) each provide one; the screens themselves are the same code.
 */
interface PlatformApi {
    val isDesktop: Boolean
    val vault: Vault
    val prefs: Prefs
    val session: AppSession

    /** Where generated PDFs, exports and downloads go temporarily. */
    val workDir: File

    // ---------- documents ----------
    val pdf: PdfFactory
    fun pdfPageCount(f: File): Int
    fun pdfPage(f: File, index: Int, widthPx: Int): ImageBitmap?
    /** One PDF page as a PNG or JPEG file (white background), [widthPx] wide. */
    fun pdfPageImage(f: File, index: Int, widthPx: Int, jpeg: Boolean): ByteArray?
    /** Phone: share sheet (e-mail, Drive…). PC: e-mail with the file attached when possible, else save + open the mail program. */
    fun share(f: File, mime: String, subject: String = "", text: String = "", email: String = "")
    fun print(f: File, jobName: String)
    fun openUri(uri: String): Boolean
    fun copyText(label: String, text: String)
    fun toast(message: String)
    /** Redraws everything (after changing the language); you stay on the same screen. */
    fun restartUi()

    // ---------- files ----------
    /** Returns a function that opens a file picker; [onResult] gets the file's bytes (null if cancelled). */
    @Composable fun rememberOpenFile(onResult: (ByteArray?) -> Unit): () -> Unit
    /** Returns a function(suggestedName) that asks where to save [bytes] (from [provide]); [onDone] gets success. */
    @Composable fun rememberSaveFile(mime: String, onDone: (Boolean) -> Unit): (suggestedName: String, bytes: ByteArray) -> Unit
    @Composable fun rememberPickImage(onResult: (ByteArray?) -> Unit): () -> Unit
    /** Camera; null where there is none (PC). */
    @Composable fun rememberTakePhoto(onResult: (ByteArray?) -> Unit): (() -> Unit)?

    // ---------- images & receipts ----------
    fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap?
    fun prepareReceipt(bytes: ByteArray): ByteArray
    val canReadReceipts: Boolean
    suspend fun readReceiptText(bytes: ByteArray): String

    // ---------- security ----------
    /** The device has a screen lock (PIN, pattern, password) that can unlock Ledgerly. */
    val canAppLock: Boolean
    /** Unlock with the device's screen lock (fingerprint/face allowed too). */
    fun promptUnlock(onSuccess: () -> Unit)
    /** A fingerprint or face is set up on this device. */
    val canBiometric: Boolean get() = false
    /** Fingerprint / face only. */
    fun promptBiometric(onSuccess: () -> Unit) {}
    val canBlockScreenshots: Boolean

    // ---------- navigation ----------
    @Composable fun BackHandler(enabled: Boolean, onBack: () -> Unit)

    // ---------- reminders (phone only) ----------
    val reminders: RemindersApi?

    // ---------- updates ----------
    val versionName: String
    val versionCode: Int
    fun latestRelease(): Updates.Release?
    fun downloadUpdate(r: Updates.Release, progress: (Float) -> Unit): File
    /** Returns a message when something must happen first (e.g. allow installs), else starts the install. */
    fun installUpdate(f: File): String?

    // ---------- home-screen widget (phone only) ----------
    /** Saves the small summary the home-screen widget shows. */
    fun publishSummary(st: Store, hideAmounts: Boolean) {}

    /** Opens the system print dialog for a PDF (printer, copies, paper). */
    fun printPdf(f: File, jobName: String) {}

    /** Closes Ledgerly Pro completely (not just to the background). */
    fun exitApp() {}
}

interface RemindersApi {
    fun isOn(): Boolean
    fun setOn(v: Boolean)
    fun daysBefore(): Int
    fun setDaysBefore(v: Int)
    fun overdueEvery(): Int
    fun setOverdueEvery(v: Int)
    fun canNotify(): Boolean
    @Composable fun rememberAskPermission(onResult: (Boolean) -> Unit): () -> Unit
    fun saveSchedule(st: Store)
    fun check()
    fun schedule()
    fun clear()
}

/** App-wide state that outlives windows/screens (held by the Application on Android, by main() on PC). */
class AppSession {
    var store by mutableStateOf<Store?>(null)
    var locked by mutableStateOf(false)
    /** An invoice to open (from a reminder notification). */
    var pendingDoc by mutableStateOf<String?>(null)
    /** A screen to open (from the home-screen widget), as Route.encode text. */
    var pendingRoute by mutableStateOf<String?>(null)
    var stoppedAt = 0L
}

/** Writes [d] as a PDF in the work folder and returns the file. Off the UI thread. */
fun PlatformApi.invoicePdf(d: com.dronedirector.ledgerly.core.Doc, st: Store): File =
    com.dronedirector.ledgerly.core.pdf.InvoiceLayout.write(
        pdf, File(workDir, com.dronedirector.ledgerly.core.pdf.InvoiceLayout.fileName(d)),
        d, st.company, st.customer(d.customerId), st.logoBytes(),
    )

/** A file in the work folder with [bytes] (for sharing exports). */
fun PlatformApi.workFile(name: String, bytes: ByteArray): File = File(workDir, name).apply { parentFile?.mkdirs(); writeBytes(bytes) }
