package com.dronedirector.ledgerly.android

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.dronedirector.ledgerly.core.Crypto
import com.dronedirector.ledgerly.core.KeyProtector
import com.dronedirector.ledgerly.core.KeyValue
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.Updates
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.ui.AppSession
import com.dronedirector.ledgerly.ui.PlatformApi
import com.dronedirector.ledgerly.ui.RemindersApi
import java.io.File
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** Android's side of the shared app: files, camera, sharing, printing, fingerprint, updates, reminders. */
class AndroidPlatform(
    private val activity: FragmentActivity,
    override val vault: Vault,
    override val prefs: Prefs,
    override val session: AppSession,
) : PlatformApi {
    private val ctx: Context get() = activity
    override val isDesktop = false
    override val workDir: File get() = File(ctx.cacheDir, "pdf").apply { mkdirs() }

    // ---------- documents ----------
    override val pdf: PdfFactory = AndroidPdf

    override fun pdfPageCount(f: File): Int = runCatching {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrDefault(1)

    override fun pdfPage(f: File, index: Int, widthPx: Int): ImageBitmap? = runCatching {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(index.coerceIn(0, r.pageCount - 1)).use { p ->
                    val h = (widthPx * p.height.toFloat() / p.width).toInt()
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp.asImageBitmap()
                }
            }
        }
    }.getOrNull()

    override fun pdfPageImage(f: File, index: Int, widthPx: Int, jpeg: Boolean): ByteArray? = runCatching {
        ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(index.coerceIn(0, r.pageCount - 1)).use { p ->
                    val h = (widthPx * p.height.toFloat() / p.width).toInt()
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    val out = java.io.ByteArrayOutputStream()
                    bmp.compress(if (jpeg) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, 92, out)
                    bmp.recycle()
                    out.toByteArray()
                }
            }
        }
    }.getOrNull()

    override fun share(f: File, mime: String, subject: String, text: String, email: String) =
        Platform.share(activity, f, mime, subject, text, email)

    override fun print(f: File, jobName: String) = Platform.print(activity, f, jobName)

    override fun openUri(uri: String): Boolean = runCatching {
        val action = when {
            uri.startsWith("mailto:") -> Intent.ACTION_SENDTO
            uri.startsWith("tel:") -> Intent.ACTION_DIAL
            else -> Intent.ACTION_VIEW
        }
        activity.startActivity(Intent(action, Uri.parse(uri)))
    }.isSuccess

    override fun copyText(label: String, text: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
    }

    override fun toast(message: String) { Toast.makeText(activity, message, Toast.LENGTH_LONG).show() }
    override fun restartUi() = activity.recreate()

    // ---------- files ----------
    @Composable
    override fun rememberOpenFile(onResult: (ByteArray?) -> Unit): () -> Unit {
        val l = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            onResult(uri?.let { Platform.readBytes(activity, it) })
        }
        return { l.launch(arrayOf("*/*")) }
    }

    @Composable
    override fun rememberSaveFile(mime: String, onDone: (Boolean) -> Unit): (String, ByteArray) -> Unit {
        val holder = remember { arrayOfNulls<ByteArray>(1) }
        val l = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
            val b = holder[0]; holder[0] = null
            if (uri != null && b != null) onDone(Platform.writeBytes(activity, uri, b))
        }
        return { name, bytes -> holder[0] = bytes; l.launch(name) }
    }

    @Composable
    override fun rememberPickImage(onResult: (ByteArray?) -> Unit): () -> Unit {
        val l = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            onResult(uri?.let { Platform.readBytes(activity, it) })
        }
        return { l.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }

    @Composable
    override fun rememberTakePhoto(onResult: (ByteArray?) -> Unit): (() -> Unit)? {
        val capture = remember { File(workDir, "capture.jpg") }
        val l = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
            onResult(if (ok && capture.exists()) capture.readBytes() else null)
        }
        return { runCatching { l.launch(Platform.uriFor(activity, capture)) } }
    }

    // ---------- images & receipts ----------
    override fun decodeImage(bytes: ByteArray, maxSide: Int): ImageBitmap? = Images.thumbnail(bytes, maxSide)?.asImageBitmap()
    override fun prepareReceipt(bytes: ByteArray): ByteArray = Images.prepare(bytes, prefs.imageMaxSide)
    override val canReadReceipts = true
    override suspend fun readReceiptText(bytes: ByteArray): String = Images.readText(bytes)

    // ---------- security ----------
    override val canAppLock: Boolean
        get() = (activity.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isDeviceSecure

    override val canBiometric: Boolean
        get() = BiometricManager.from(activity).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    override fun promptBiometric(onSuccess: () -> Unit) {
        if (!canBiometric) return
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(tr("Unlock Ledgerly Pro"))
                .setSubtitle(tr("Use your fingerprint or face"))
                .setNegativeButtonText(tr("Use PIN"))
                .setAllowedAuthenticators(BIOMETRIC_WEAK)
                .build()
        )
    }

    override fun promptUnlock(onSuccess: () -> Unit) {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(tr("Unlock Ledgerly Pro"))
                .setSubtitle(tr("Use your fingerprint, face or phone PIN"))
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        )
    }

    override val canBlockScreenshots = true

    @Composable
    override fun BackHandler(enabled: Boolean, onBack: () -> Unit) = androidx.activity.compose.BackHandler(enabled, onBack)

    // ---------- reminders ----------
    override val reminders: RemindersApi = object : RemindersApi {
        override fun isOn() = Reminders.isOn(ctx)
        override fun setOn(v: Boolean) = Reminders.setOn(ctx, v)
        override fun daysBefore() = Reminders.daysBefore(ctx)
        override fun setDaysBefore(v: Int) = Reminders.setDaysBefore(ctx, v)
        override fun overdueEvery() = Reminders.overdueEvery(ctx)
        override fun setOverdueEvery(v: Int) = Reminders.setOverdueEvery(ctx, v)
        override fun canNotify() = Reminders.canNotify(ctx)
        @Composable
        override fun rememberAskPermission(onResult: (Boolean) -> Unit): () -> Unit {
            val l = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult(it) }
            return { if (Build.VERSION.SDK_INT >= 33) l.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        override fun saveSchedule(st: Store) = Reminders.saveSchedule(ctx, st)
        override fun check() = Reminders.check(ctx)
        override fun schedule() = Reminders.schedule(ctx)
        override fun clear() = Reminders.clear(ctx)
    }

    // ---------- updates ----------
    private val pkg get() = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    override val versionName: String get() = pkg.versionName ?: ""
    override val versionCode: Int
        get() = if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode.toInt() else @Suppress("DEPRECATION") pkg.versionCode

    override fun latestRelease(): Updates.Release? = Updates.latest("ledgerly-", ".apk", versionCode)

    override fun downloadUpdate(r: Updates.Release, progress: (Float) -> Unit): File =
        Updates.download(r, File(workDir, "update.apk"), File(ctx.applicationInfo.sourceDir), progress)

    override fun installUpdate(f: File): String? {
        if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
            activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)))
            return "Allow Ledgerly to install updates, then tap Install again."
        }
        activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Platform.uriFor(ctx, f), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        // Close the running app fully, so "Open" after the update starts the new version fresh.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ exitApp() }, 1500)
        return null
    }

    override fun printPdf(f: File, jobName: String) {
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as android.print.PrintManager
        pm.print(jobName, object : android.print.PrintDocumentAdapter() {
            override fun onLayout(old: android.print.PrintAttributes?, new: android.print.PrintAttributes?, cancel: android.os.CancellationSignal?,
                                  cb: LayoutResultCallback, extras: android.os.Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(android.print.PrintDocumentInfo.Builder(f.name)
                    .setContentType(android.print.PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
            }
            override fun onWrite(pages: Array<out android.print.PageRange>?, dest: ParcelFileDescriptor, cancel: android.os.CancellationSignal?, cb: WriteResultCallback) {
                runCatching {
                    f.inputStream().use { input -> java.io.FileOutputStream(dest.fileDescriptor).use { input.copyTo(it) } }
                    cb.onWriteFinished(arrayOf(android.print.PageRange.ALL_PAGES))
                }.onFailure { cb.onWriteFailed(it.message) }
            }
        }, android.print.PrintAttributes.Builder().setMediaSize(android.print.PrintAttributes.MediaSize.ISO_A4).build())
    }

    override fun exitApp() {
        runCatching { vault.touchSession() }
        activity.finishAndRemoveTask()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 300)
    }

    companion object {
        /** The phone's hardware keystore protects the "stay signed in" copy of the data key. */
        val keyProtector: KeyProtector = object : KeyProtector {
            private val alias = "ledgerly_remember"
            private fun key(): SecretKey {
                val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
                (ks.getKey(alias, null) as? SecretKey)?.let { return it }
                val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                gen.init(
                    KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                return gen.generateKey()
            }
            override fun protect(data: ByteArray) = Crypto.encrypt(key(), data)
            override fun unprotect(data: ByteArray) = Crypto.decrypt(key(), data)
        }

        fun keyValue(ctx: Context, name: String): KeyValue {
            val sp = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)
            return object : KeyValue {
                override fun getString(key: String, def: String) = sp.getString(key, def) ?: def
                override fun putString(key: String, value: String) { sp.edit().putString(key, value).apply() }
                override fun getBoolean(key: String, def: Boolean) = sp.getBoolean(key, def)
                override fun putBoolean(key: String, value: Boolean) { sp.edit().putBoolean(key, value).apply() }
                override fun getInt(key: String, def: Int) = sp.getInt(key, def)
                override fun putInt(key: String, value: Int) { sp.edit().putInt(key, value).apply() }
                override fun getLong(key: String, def: Long) = sp.getLong(key, def)
                override fun putLong(key: String, value: Long) { sp.edit().putLong(key, value).apply() }
            }
        }
    }

    override fun publishSummary(st: Store, hideAmounts: Boolean) = LedgerlyWidget.publish(ctx, st, hideAmounts)
}
