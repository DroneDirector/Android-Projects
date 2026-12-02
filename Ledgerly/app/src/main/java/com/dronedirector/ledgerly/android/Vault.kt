package com.dronedirector.ledgerly.android

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dronedirector.ledgerly.core.Cloud
import com.dronedirector.ledgerly.core.Cloud.Companion.b64
import com.dronedirector.ledgerly.core.Cloud.Companion.unb64
import com.dronedirector.ledgerly.core.Crypto
import com.dronedirector.ledgerly.core.Store
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * The account, the encrypted data file and Ledgerly Cloud sync.
 *
 * - Creating an account makes a random 256-bit data key, stored only wrapped (encrypted)
 *   with a key derived from the password. All business data is kept in data.enc,
 *   encrypted with the data key (AES-256-GCM); attachments are encrypted in the cloud.
 * - "Stay signed in" keeps a copy of the data key wrapped by the phone's hardware keystore.
 * - With the cloud switched on, the same wrapped key and encrypted data are mirrored to
 *   Supabase, so signing in on a new phone (or the PC version) brings everything back.
 */
class Vault(private val context: Context) {
    private val acctFile = File(context.filesDir, "account.json")
    private val dataFile = File(context.filesDir, "data.enc")
    private val rememberFile = File(context.filesDir, "remember.bin")
    val attachDir: File = File(context.filesDir, "attachments").apply { mkdirs() }
    val cloud = Cloud()

    private var dk: ByteArray? = null
    private var store: Store? = null
    private var session: Cloud.Session? = null
    private var applyingRemote = false
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var pushScheduled = false

    var syncStatus by mutableStateOf("")
        private set
    var syncing by mutableStateOf(false)
        private set

    data class Account(val name: String, val email: String, val created: Long, val cloud: Boolean)

    fun hasAccount(): Boolean = acctFile.exists()

    fun account(): Account? = runCatching {
        val o = acct()
        Account(o.optString("name"), o.optString("email"), o.optLong("created"), o.optBoolean("cloud"))
    }.getOrNull()

    private fun acct(): JSONObject = JSONObject(acctFile.readText())
    private fun saveAcct(o: JSONObject) = atomicWrite(acctFile, o.toString().toByteArray())

    // ---------------- local account ----------------

    /** Must be called off the main thread (key derivation takes about a second). */
    fun createAccount(name: String, email: String, password: CharArray, remember: Boolean): Store {
        val key = Crypto.random(32)
        val salt = Crypto.random(16)
        val wrapped = Crypto.encrypt(Crypto.deriveKey(password, salt), key)
        saveAcct(JSONObject().apply {
            put("name", name); put("email", email.trim()); put("created", System.currentTimeMillis())
            put("salt", b64(salt)); put("wrapped", b64(wrapped)); put("iterations", Crypto.ITERATIONS)
            put("cloud", false); put("version", 0L)
        })
        dataFile.delete()
        attachDir.listFiles()?.forEach { it.delete() }
        if (remember) remember(key) else forget()
        return open(key)
    }

    /** Returns the store, or null if the password is wrong. Off the main thread. */
    fun signIn(password: CharArray, remember: Boolean): Store? {
        val key = unwrap(password) ?: return null
        if (remember) remember(key) else forget()
        return open(key).also { syncNow() }
    }

    /** Opens without a password when "Stay signed in" was chosen. */
    fun resume(): Store? = runCatching {
        if (!rememberFile.exists() || !hasAccount()) return null
        open(Crypto.decrypt(keystoreKey(), rememberFile.readBytes())).also { syncNow() }
    }.getOrNull()

    fun signOut() {
        forget(); dk = null; store = null; session = null; syncStatus = ""
    }

    fun checkPassword(password: CharArray): Boolean = unwrap(password) != null

    /** Off the main thread. Also updates the cloud sign-in when the cloud is on. */
    fun changePassword(old: CharArray, new: CharArray): String? {
        val key = unwrap(old) ?: return "The current password is wrong."
        val o = acct()
        if (o.optBoolean("cloud")) {
            try {
                val s = ensureSession() ?: return "Couldn't reach Ledgerly Cloud. Try again when you're online."
                cloud.updatePassword(s, cloud.authPassword(o.optString("email"), new))
            } catch (e: Exception) { return e.message }
        }
        val salt = Crypto.random(16)
        o.put("salt", b64(salt)); o.put("wrapped", b64(Crypto.encrypt(Crypto.deriveKey(new, salt), key)))
        saveAcct(o)
        if (o.optBoolean("cloud")) schedulePush(immediate = true)
        return null
    }

    fun updateName(name: String) {
        val o = acct(); o.put("name", name); saveAcct(o)
        if (o.optBoolean("cloud")) schedulePush()
    }

    /** Wipes the account and all data on this phone (and in the cloud if [cloudToo]). Off the main thread. */
    fun deleteEverything(cloudToo: Boolean) {
        if (cloudToo) runCatching { ensureSession()?.let { cloud.deleteVault(it) } }
        forget(); acctFile.delete(); dataFile.delete()
        attachDir.listFiles()?.forEach { it.delete() }
        dk = null; store = null; session = null
    }

    // ---------------- cloud ----------------

    sealed class CloudResult {
        data class Ready(val store: Store) : CloudResult()
        data class ConfirmEmail(val store: Store) : CloudResult()
        data class Failed(val message: String) : CloudResult()
    }

    /**
     * New account with the cloud on. Creates the local account, then the cloud user.
     * If Supabase wants the e-mail confirmed first, the account still works offline and
     * the first sync happens after confirming (Settings → Account → Finish cloud setup).
     */
    fun createCloudAccount(name: String, email: String, password: CharArray, remember: Boolean): CloudResult {
        val authPw = cloud.authPassword(email, password)
        val s = try { cloud.signUp(email, authPw, name) } catch (e: Exception) { return CloudResult.Failed(e.message ?: "Cloud error") }
        val st = createAccount(name, email, password, remember)
        val o = acct(); o.put("cloud", true); saveAcct(o)
        if (s == null) { syncStatus = "Waiting for e-mail confirmation"; return CloudResult.ConfirmEmail(st) }
        setSession(s)
        pushNow()
        return CloudResult.Ready(st)
    }

    /** Finishes cloud setup after the e-mail was confirmed, or turns the cloud on for a local account. */
    fun connectCloud(password: CharArray): String? {
        val key = unwrap(password) ?: return "Wrong password."
        val o = acct()
        val email = o.optString("email")
        if (email.isBlank()) return "Add an e-mail address to your account first."
        val authPw = cloud.authPassword(email, password)
        val s = try {
            cloud.signIn(email, authPw)
        } catch (e: Cloud.CloudException) {
            if (e.message?.contains("Wrong e-mail") == true) {
                // No cloud user yet — create one.
                try { cloud.signUp(email, authPw, o.optString("name")) ?: run {
                    o.put("cloud", true); saveAcct(o)
                    syncStatus = "Waiting for e-mail confirmation"
                    return "We sent a confirmation link to $email. Tap it, then press Finish cloud setup."
                } } catch (e2: Exception) { return e2.message }
            } else return e.message
        }
        if (dk == null) dk = key
        o.put("cloud", true); saveAcct(o)
        setSession(s)
        val remote = runCatching { cloud.getVault(s) }.getOrNull()
        if (remote != null && remote.version > o.optLong("version")) pullFrom(remote, key) else pushNow()
        return null
    }

    fun disconnectCloud() {
        val o = acct(); o.put("cloud", false); o.remove("rt"); o.remove("uid"); saveAcct(o)
        session?.let { s -> io.execute { cloud.signOut(s) } }
        session = null; syncStatus = "Cloud off"
    }

    /**
     * Signs in on a new phone (or after a reinstall): fetches the encrypted vault and opens it
     * with the password. Off the main thread.
     */
    fun signInFromCloud(email: String, password: CharArray, remember: Boolean): CloudResult {
        return try {
            val s = cloud.signIn(email, cloud.authPassword(email, password))
            val remote = cloud.getVault(s)
            if (remote == null) {
                // Cloud user exists but nothing was uploaded yet: start a fresh vault for it.
                val name = email.substringBefore("@")
                createAccount(name, email, password, remember)
                val o = acct(); o.put("cloud", true); saveAcct(o)
                setSession(s); pushNow()
                return CloudResult.Ready(store!!)
            }
            val key = runCatching {
                Crypto.decrypt(Crypto.deriveKey(password, unb64(remote.salt), remote.iterations), unb64(remote.wrappedKey))
            }.getOrNull() ?: return CloudResult.Failed("This password can't open the cloud data.")
            saveAcct(JSONObject().apply {
                put("name", remote.displayName.ifBlank { email.substringBefore("@") }); put("email", email.trim())
                put("created", System.currentTimeMillis()); put("salt", remote.salt); put("wrapped", remote.wrappedKey)
                put("iterations", remote.iterations); put("cloud", true); put("version", 0L)
            })
            dataFile.delete(); attachDir.listFiles()?.forEach { it.delete() }
            if (remember) remember(key) else forget()
            val st = open(key)
            setSession(s)
            pullFrom(remote, key)
            CloudResult.Ready(st)
        } catch (e: Exception) {
            CloudResult.Failed(e.message ?: "Cloud error")
        }
    }

    fun resendConfirmation() { io.execute { runCatching { cloud.resendConfirmation(acct().optString("email")) } } }

    /** Pull newer data, then push local changes. Safe to call any time. */
    fun syncNow() {
        if (account()?.cloud != true || dk == null) return
        io.execute { syncBlocking() }
    }

    private fun syncBlocking() {
        val key = dk ?: return
        setSyncing(true, "Syncing…")
        try {
            val s = ensureSession() ?: run { setSyncing(false, "Cloud sign-in needed (Settings → Account)"); return }
            val o = acct()
            val remoteVer = cloud.remoteVersion(s)
            if (remoteVer != null && remoteVer > o.optLong("version")) {
                cloud.getVault(s)?.let { pullFrom(it, key) }
            } else {
                pushBlocking(s, key)
            }
            setSyncing(false, "Synced " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
        } catch (e: Exception) {
            setSyncing(false, "Offline — will sync later")
        }
    }

    private fun pushNow() = io.execute { syncBlocking() }

    private fun schedulePush(immediate: Boolean = false) {
        if (account()?.cloud != true || applyingRemote) return
        if (pushScheduled) return
        pushScheduled = true
        main.postDelayed({ pushScheduled = false; io.execute { syncBlocking() } }, if (immediate) 0L else 2500L)
    }

    private fun pushBlocking(s: Cloud.Session, key: ByteArray) {
        val o = acct()
        val st = store ?: return
        val ver = o.optLong("version") + 1
        // Attachments first, so the data never points at a file the cloud doesn't have.
        val uploaded = o.optJSONArray("uploaded").toSet().toMutableSet()
        val local = attachDir.listFiles()?.filter { it.isFile }?.map { it.name }?.toSet() ?: emptySet()
        (local - uploaded).forEach { n ->
            cloud.uploadFile(s, n, Crypto.encrypt(Crypto.keyOf(key), File(attachDir, n).readBytes()))
            uploaded += n
        }
        (uploaded - local).forEach { n -> runCatching { cloud.deleteFile(s, n) }; uploaded -= n }
        val data = b64(Crypto.encrypt(Crypto.keyOf(key), st.exportJson().toByteArray()))
        cloud.putVault(s, Cloud.RemoteVault(
            o.optString("name"), o.optString("salt"), o.optInt("iterations", Crypto.ITERATIONS),
            o.optString("wrapped"), data, ver, Build.MODEL ?: "Android", "",
        ))
        val o2 = acct(); o2.put("version", ver); o2.put("uploaded", JSONArray(uploaded.toList())); saveAcct(o2)
    }

    private fun pullFrom(remote: Cloud.RemoteVault, key: ByteArray) {
        val s = session ?: return
        val json = if (remote.data.isBlank()) null else String(Crypto.decrypt(Crypto.keyOf(key), unb64(remote.data)))
        val names = runCatching { cloud.listFiles(s) }.getOrDefault(emptyList())
        names.forEach { n ->
            val f = File(attachDir, File(n).name)
            if (!f.exists()) runCatching { f.writeBytes(Crypto.decrypt(Crypto.keyOf(key), cloud.downloadFile(s, n))) }
        }
        val o = acct()
        o.put("version", remote.version); o.put("uploaded", JSONArray(names))
        if (remote.displayName.isNotBlank()) o.put("name", remote.displayName)
        // A password changed on another device: keep this phone in step.
        o.put("salt", remote.salt); o.put("wrapped", remote.wrappedKey); o.put("iterations", remote.iterations)
        saveAcct(o)
        if (json != null) main.post {
            applyingRemote = true
            runCatching { store?.replaceAll(json) }
            applyingRemote = false
        }
    }

    private fun ensureSession(): Cloud.Session? {
        session?.let { if (it.expiresAt > System.currentTimeMillis() + 60_000) return it }
        val key = dk ?: return null
        val o = acct()
        val rt = o.optString("rt").takeIf { it.isNotBlank() } ?: return null
        val token = String(Crypto.decrypt(Crypto.keyOf(key), unb64(rt)))
        val s = cloud.refresh(token)
        setSession(s)
        return s
    }

    private fun setSession(s: Cloud.Session) {
        session = s
        val key = dk ?: return
        val o = acct()
        o.put("uid", s.uid); o.put("rt", b64(Crypto.encrypt(Crypto.keyOf(key), s.refresh.toByteArray())))
        saveAcct(o)
    }

    private fun setSyncing(on: Boolean, status: String) = main.post { syncing = on; syncStatus = status }

    // ---------------- internals ----------------

    private fun unwrap(password: CharArray): ByteArray? = runCatching {
        val o = acct()
        val key = Crypto.deriveKey(password, unb64(o.getString("salt")), o.optInt("iterations", Crypto.ITERATIONS))
        Crypto.decrypt(key, unb64(o.getString("wrapped")))
    }.getOrNull()

    private fun open(key: ByteArray): Store {
        dk = key
        val k = Crypto.keyOf(key)
        val st = Store(
            dir = attachDir,
            read = { if (dataFile.exists()) String(Crypto.decrypt(k, dataFile.readBytes())) else null },
            write = { json -> atomicWrite(dataFile, Crypto.encrypt(k, json.toByteArray())); schedulePush() },
        )
        store = st
        return st
    }

    private fun remember(key: ByteArray) = runCatching { atomicWrite(rememberFile, Crypto.encrypt(keystoreKey(), key)) }

    private fun forget() { rememberFile.delete() }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun atomicWrite(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    private fun JSONArray?.toSet(): Set<String> =
        if (this == null) emptySet() else (0 until length()).map { optString(it) }.toSet()

    companion object { private const val ALIAS = "ledgerly_remember" }
}
