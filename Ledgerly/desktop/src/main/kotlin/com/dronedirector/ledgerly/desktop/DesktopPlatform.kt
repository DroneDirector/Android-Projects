package com.dronedirector.ledgerly.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Updates
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import com.dronedirector.ledgerly.ui.AppSession
import com.dronedirector.ledgerly.ui.PlatformApi
import com.dronedirector.ledgerly.ui.RemindersApi
import org.apache.pdfbox.Loader
import org.apache.pdfbox.printing.PDFPageable
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.Desktop
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.print.PrinterJob
import java.io.File
import java.net.URI
import java.net.URLEncoder
import kotlin.system.exitProcess

/** Windows' side of the shared app: file dialogs, printing, e-mail, PDF preview and installer updates. */
class DesktopPlatform(
    override val vault: Vault,
    override val prefs: Prefs,
    override val session: AppSession,
    private val window: () -> Frame?,
    private val onRestartUi: () -> Unit,
) : PlatformApi {
    override val isDesktop = true
    override val workDir: File = File(System.getProperty("java.io.tmpdir"), "Ledgerly").apply { mkdirs() }

    /** Shown as a small message at the bottom of the window. */
    var message by mutableStateOf<String?>(null)

    // ---------- documents ----------
    override val pdf: PdfFactory = PdfBoxPdf

    override fun pdfPageCount(f: File): Int = runCatching { Loader.loadPDF(f).use { it.numberOfPages } }.getOrDefault(1)

    override fun pdfPage(f: File, index: Int, widthPx: Int): ImageBitmap? = runCatching {
        Loader.loadPDF(f).use { doc ->
            val i = index.coerceIn(0, doc.numberOfPages - 1)
            val pageW = doc.getPage(i).mediaBox.width
            PDFRenderer(doc).renderImage(i, widthPx / pageW).toComposeImageBitmap()
        }
    }.getOrNull()

    override fun pdfPageImage(f: File, index: Int, widthPx: Int, jpeg: Boolean): ByteArray? = runCatching {
        Loader.loadPDF(f).use { doc ->
            val i = index.coerceIn(0, doc.numberOfPages - 1)
            val pageW = doc.getPage(i).mediaBox.width
            val img = PDFRenderer(doc).renderImage(i, widthPx / pageW, org.apache.pdfbox.rendering.ImageType.RGB)
            val out = java.io.ByteArrayOutputStream()
            javax.imageio.ImageIO.write(img, if (jpeg) "jpg" else "png", out)
            out.toByteArray()
        }
    }.getOrNull()

    /** Saves the file in Documents\Ledgerly, shows it in Explorer and opens a new e-mail with the text ready. */
    override fun share(f: File, mime: String, subject: String, text: String, email: String) {
        val docs = File(System.getProperty("user.home"), "Documents" + File.separator + "Ledgerly").apply { mkdirs() }
        val copy = File(docs, f.name)
        runCatching { f.copyTo(copy, overwrite = true) }
        runCatching { ProcessBuilder("explorer.exe", "/select,", copy.absolutePath).start() }
        if (subject.isNotBlank() || text.isNotBlank() || email.isNotBlank()) {
            fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
            openUri("mailto:${email}?subject=${enc(subject)}&body=${enc(text)}")
        }
        toast(trf("Saved to {0} — attach it to the e-mail.", copy.parent))
    }

    override fun print(f: File, jobName: String) {
        Thread {
            runCatching {
                Loader.loadPDF(f).use { doc ->
                    val job = PrinterJob.getPrinterJob()
                    job.jobName = jobName
                    job.setPageable(PDFPageable(doc))
                    if (job.printDialog()) job.print()
                }
            }.onFailure { toast(tr("Couldn't print.")) }
        }.start()
    }

    override fun openUri(uri: String): Boolean = runCatching {
        val d = Desktop.getDesktop()
        if (uri.startsWith("mailto:")) d.mail(URI(uri)) else if (uri.startsWith("tel:")) error("no phone") else d.browse(URI(uri))
    }.isSuccess

    override fun copyText(label: String, text: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    }

    override fun toast(message: String) { this.message = message }
    override fun restartUi() = onRestartUi()

    // ---------- files ----------
    private fun choose(title: String, mode: Int, name: String = "", filter: ((String) -> Boolean)? = null): File? {
        val dlg = FileDialog(window(), title, mode)
        if (name.isNotBlank()) dlg.file = name
        if (filter != null) dlg.setFilenameFilter { _, n -> filter(n.lowercase()) }
        dlg.isVisible = true
        val f = dlg.file ?: return null
        return File(dlg.directory, f)
    }

    @Composable
    override fun rememberOpenFile(onResult: (ByteArray?) -> Unit): () -> Unit = {
        onResult(choose(tr("Open"), FileDialog.LOAD)?.let { runCatching { it.readBytes() }.getOrNull() })
    }

    @Composable
    override fun rememberSaveFile(mime: String, onDone: (Boolean) -> Unit): (String, ByteArray) -> Unit = { name, bytes ->
        val f = choose(tr("Save"), FileDialog.SAVE, name)
        if (f != null) onDone(runCatching { f.writeBytes(bytes) }.isSuccess)
    }

    @Composable
    override fun rememberPickImage(onResult: (ByteArray?) -> Unit): () -> Unit = {
        onResult(choose(tr("Choose image"), FileDialog.LOAD, filter = { n ->
            n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".bmp")
        })?.let { runCatching { it.readBytes() }.getOrNull() })
    }

    @Composable
    override fun rememberTakePhoto(onResult: (ByteArray?) -> Unit): (() -> Unit)? = null

    // ---------- images & receipts ----------
    override fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap? =
        runCatching { org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
    override fun prepareReceipt(bytes: ByteArray): ByteArray = runCatching {
        val max = prefs.imageMaxSide
        val img = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(bytes)) ?: return bytes
        if (max <= 0 || maxOf(img.width, img.height) <= max) return bytes
        val s = max.toDouble() / maxOf(img.width, img.height)
        val w = (img.width * s).toInt(); val h = (img.height * s).toInt()
        val out = java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB)
        out.createGraphics().apply {
            setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(img, 0, 0, w, h, null); dispose()
        }
        java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(out, "jpg", it) }.toByteArray()
    }.getOrDefault(bytes)
    override val canReadReceipts = false
    override suspend fun readReceiptText(bytes: ByteArray): String = ""

    // ---------- security ----------
    override val canAppLock = false
    override fun promptUnlock(onSuccess: () -> Unit) = onSuccess()
    override val canBlockScreenshots = ScreenshotBlocker.available

    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) {}

    override val reminders: RemindersApi? = null

    // ---------- updates ----------
    override val versionName: String = System.getProperty("ledgerly.version") ?: "1.0.0"
    override val versionCode: Int = System.getProperty("ledgerly.build")?.toIntOrNull() ?: 0

    override fun latestRelease(): Updates.Release? = Updates.latest("ledgerly-pc-", ".msi", versionCode)

    override fun downloadUpdate(r: Updates.Release, progress: (Float) -> Unit): File =
        Updates.download(r, File(workDir, r.fileName.ifBlank { "Ledgerly-update.msi" }), null, progress)

    /** Starts the Windows installer and closes Ledgerly so it can be replaced. */
    override fun exitApp() { exitProcess(0) }

    override fun printPdf(f: File, jobName: String) {
        Thread {
            runCatching {
                Loader.loadPDF(f).use { doc ->
                    val job = java.awt.print.PrinterJob.getPrinterJob()
                    job.jobName = jobName
                    job.setPageable(org.apache.pdfbox.printing.PDFPageable(doc))
                    if (job.printDialog()) job.print()
                }
            }.onFailure { toast(tr("Couldn't print: ") + (it.message ?: "")) }
        }.start()
    }

    override fun installUpdate(f: File): String? {
        return runCatching {
            ProcessBuilder("msiexec", "/i", f.absolutePath).start()
            exitProcess(0)
        }.exceptionOrNull()?.let { tr("Couldn't start the installer.") }
    }
}
