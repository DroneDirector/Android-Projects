package com.dronedirector.ledgerly.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dronedirector.ledgerly.core.Cloud.Companion.b64
import com.dronedirector.ledgerly.core.Cloud.Companion.unb64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The account, the encrypted data file and Ledgerly Cloud sync.
 *
 * - Creating an account makes a random 256-bit data key, stored only wrapped (encrypted)
 *   with a key derived from the password. All business data is kept in data.enc,
 *   encrypted with the data key (AES-256-GCM); attachments are encrypted in the cloud.
 * - "Stay signed in" keeps a copy of the data key protected by the device ([KeyProtector]:
 *   the phone's hardware keystore on Android, Windows' own data protection on a PC).
 * - With the cloud switched on, the same wrapped key and encrypted data are mirrored to
 *   Supabase, so signing in on a new phone (or the PC version) brings everything back.
 */
/** Protects small secrets with a key the device keeps (never leaves this device). */
interface KeyProtector {
    fun protect(data: ByteArray): ByteArray
    fun unprotect(data: ByteArray): ByteArray
}

class Vault(
    private val baseDir: File,
    private val deviceName: String,
    private val protector: KeyProtector?,
    /** Runs a task on the UI thread after [delayMs]. */
    private val postUi: (delayMs: Long, task: () -> Unit) -> Unit,
) {
    private val acctFile = File(baseDir, "account.json")
    private val dataFile = File(baseDir, "data.enc")
    private val rememberFile = File(baseDir, "remember.bin")
    // Short-lived copy so the app reopens where you left it if the system closed it in the background.
    private val sessionFile = File(baseDir, "session.bin")
    private val sessionTime = File(baseDir, "session.time")
    val attachDir: File = File(baseDir, "attachments").apply { mkdirs() }
    val cloud = Cloud()

    private var dk: ByteArray? = null
    private var store: Store? = null
    private var session: Cloud.Session? = null
    private var applyingRemote = false
    private val io = Executors.newSingleThreadExecutor()
    private var pushScheduled = false

    var syncStatus by mutableStateOf("")
        private set
    var syncing by mutableStateOf(false)
        private set
    /** Cloud space: bytes used and the account's limit (null = unlimited); -1 = not known yet. */
    var cloudUsed by mutableStateOf(-1L)
        private set
    var cloudQuota by mutableStateOf<Long?>(null)
        private set
    /** True when the account's cloud space is full: new receipts then stay on this device only. */
    var cloudFull by mutableStateOf(false)
        private set

    fun refreshUsage() {
        if (account()?.cloud != true) return
        io.execute {
            runCatching {
                val s = ensureSession() ?: return@runCatching
                val (u, q) = cloud.usage(s)
                postUi(0L) { cloudUsed = u; cloudQuota = q; cloudFull = q != null && u >= q }
            }
        }
    }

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

    /**
     * Opens without a password when "Stay signed in" was chosen, or when Android closed the
     * app in the background less than [SESSION_MINUTES] minutes ago (the app lock still applies).
     */
    fun resume(): Store? = runCatching {
        if (!hasAccount()) return null
        val key = when {
            rememberFile.exists() && protector != null -> protector.unprotect(rememberFile.readBytes())
            sessionFile.exists() && protector != null && sessionAgeMs() < SESSION_MINUTES * 60_000L -> protector.unprotect(sessionFile.readBytes())
            else -> { sessionFile.delete(); return null }
        }
        open(key).also { syncNow() }
    }.getOrNull()

    /** Called when the app goes to the background. */
    fun touchSession() { runCatching { sessionTime.writeText(System.currentTimeMillis().toString()) } }

    private fun sessionAgeMs(): Long =
        System.currentTimeMillis() - (runCatching { sessionTime.readText().trim().toLong() }.getOrDefault(0L))

    fun signOut() {
        forget(); sessionFile.delete(); sessionTime.delete()
        dk = null; store = null; session = null; syncStatus = ""; privKey = null; bookKeys.clear()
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
        forget(); acctFile.delete(); dataFile.delete(); sessionFile.delete(); sessionTime.delete()
        attachDir.listFiles()?.forEach { it.delete() }
        dk = null; store = null; session = null
    }

    // ---------------- cloud ----------------

    sealed class CloudResult {
        data class Ready(val store: Store) : CloudResult()
        /** Two-step verification is on: ask for the authenticator code and call again with it. */
        data object NeedsCode : CloudResult()
        data class Failed(val message: String) : CloudResult()
    }

    /** New account with the cloud on. Off the main thread. */
    fun createCloudAccount(name: String, email: String, password: CharArray, remember: Boolean): CloudResult {
        val authPw = cloud.authPassword(email, password)
        val s = try {
            cloud.createUser(email, authPw, name)
            cloud.signIn(email, authPw)
        } catch (e: Exception) { return CloudResult.Failed(e.message ?: "Cloud error") }
        val st = createAccount(name, email, password, remember)
        val o = acct(); o.put("cloud", true); saveAcct(o)
        setSession(s)
        pushNow()
        return CloudResult.Ready(st)
    }

    /** Turns the cloud on for a local account (or signs in to it again). Returns an error, [NEEDS_CODE] or null. */
    fun connectCloud(password: CharArray, code: String? = null): String? {
        val key = unwrap(password) ?: return "Wrong password."
        val o = acct()
        val email = o.optString("email")
        if (email.isBlank()) return "Add an e-mail address to your account first."
        val authPw = cloud.authPassword(email, password)
        var s = try {
            cloud.signIn(email, authPw)
        } catch (e: Cloud.CloudException) {
            if (e.message?.contains("Wrong e-mail") == true && o.optString("uid").isBlank()) {
                // No cloud user yet — create one.
                try { cloud.createUser(email, authPw, o.optString("name")); cloud.signIn(email, authPw) }
                catch (e2: Exception) { return e2.message }
            } else return e.message
        }
        try {
            val fid = cloud.verifiedTotp(s)
            if (fid != null) { if (code.isNullOrBlank()) return NEEDS_CODE; s = cloud.verifyTotp(s, fid, code) }
        } catch (e: Exception) { return e.message }
        if (dk == null) dk = key
        o.put("cloud", true); o.put("recoveryUploaded", recoveryEntries().isEmpty()); saveAcct(o)
        setSession(s)
        if (recoveryEntries().isEmpty()) fetchRecoveryCopy(s)
        val remote = runCatching { cloud.getVault(s) }.getOrNull()
        if (remote != null && remote.version > o.optLong("version")) io.execute { runCatching { pullFrom(remote, key) } } else pushNow()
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
    fun signInFromCloud(email: String, password: CharArray, remember: Boolean, code: String? = null): CloudResult {
        return try {
            var s = cloud.signIn(email, cloud.authPassword(email, password))
            val fid = cloud.verifiedTotp(s)
            if (fid != null) { if (code.isNullOrBlank()) return CloudResult.NeedsCode; s = cloud.verifyTotp(s, fid, code) }
            val remote = cloud.getVault(s)
            if (remote == null) {
                // Cloud user exists but nothing was uploaded yet: start a fresh vault for it.
                createAccount(email.substringBefore("@"), email, password, remember)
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
            fetchRecoveryCopy(s)
            CloudResult.Ready(st)
        } catch (e: Exception) {
            CloudResult.Failed(e.message ?: "Cloud error")
        }
    }

    // ---------------- password recovery (security questions) ----------------

    fun recoveryEntries(): List<RecoveryKeys.Entry> =
        runCatching { RecoveryKeys.fromJsonArray(acct().optJSONArray("recovery")) }.getOrDefault(emptyList())

    /** Sets (or with an empty list, turns off) the recovery questions. Off the main thread; needs to be signed in. */
    fun setRecovery(qa: List<Pair<String, String>>) {
        val key = dk ?: return
        val entries = qa.map { (q, a) -> RecoveryKeys.make(q, a, key) }
        val o = acct(); o.put("recovery", RecoveryKeys.toJsonArray(entries)); o.put("recoveryUploaded", false); saveAcct(o)
        if (o.optBoolean("cloud")) schedulePush(immediate = true)
    }

    /** Local accounts: checks an answer and sets a new password, fully offline. Off the main thread. */
    fun resetLocal(index: Int, answer: String, newPassword: CharArray, remember: Boolean): Store? {
        val e = recoveryEntries().getOrNull(index) ?: return null
        val key = RecoveryKeys.unwrap(answer, e.saltWrap, e.iterations, e.wrapped) ?: return null
        val o = acct()
        val salt = Crypto.random(16)
        o.put("salt", b64(salt)); o.put("wrapped", b64(Crypto.encrypt(Crypto.deriveKey(newPassword, salt), key)))
        o.put("iterations", Crypto.ITERATIONS)
        saveAcct(o)
        if (remember) remember(key) else forget()
        return open(key)
    }

    fun cloudRecoveryQuestions(email: String): Result<List<Cloud.RecoveryQuestion>> = runCatching { cloud.recoveryQuestions(email) }

    private class PendingRecovery(val email: String, val newPw: CharArray, val key: ByteArray, val remember: Boolean)
    private var pending: PendingRecovery? = null

    /** Cloud accounts: checks one answer, sets the new password and opens the data. Off the main thread. */
    fun recoverCloud(email: String, index: Int, q: Cloud.RecoveryQuestion, answer: String, newPassword: CharArray, remember: Boolean): CloudResult {
        return try {
            val rec = cloud.recover(email, index, RecoveryKeys.verifier(answer, q.saltVerify, q.iterations), cloud.authPassword(email, newPassword))
            val key = RecoveryKeys.unwrap(answer, rec.saltWrap, rec.iterations, rec.wrapped)
                ?: return CloudResult.Failed("That answer isn't right.")
            pending = PendingRecovery(email.trim(), newPassword.copyOf(), key, remember)
            finishCloudRecovery(null)
        } catch (e: Exception) { CloudResult.Failed(e.message ?: "Cloud error") }
    }

    /** Second half of [recoverCloud]; called again with the authenticator code when two-step is on. */
    fun finishCloudRecovery(code: String?): CloudResult {
        val p = pending ?: return CloudResult.Failed("Please start again.")
        return try {
            var s = cloud.signIn(p.email, cloud.authPassword(p.email, p.newPw))
            val fid = cloud.verifiedTotp(s)
            if (fid != null) { if (code.isNullOrBlank()) return CloudResult.NeedsCode; s = cloud.verifyTotp(s, fid, code) }
            val remote = cloud.getVault(s)
            val same = hasAccount() && acct().optString("email").equals(p.email, true)
            val o = if (same) acct() else JSONObject().put("created", System.currentTimeMillis()).put("version", 0L)
            if (!same) { dataFile.delete(); attachDir.listFiles()?.forEach { it.delete() } }
            val salt = Crypto.random(16)
            o.put("name", remote?.displayName?.ifBlank { null } ?: o.optString("name").ifBlank { p.email.substringBefore("@") })
            o.put("email", p.email); o.put("salt", b64(salt)); o.put("wrapped", b64(Crypto.encrypt(Crypto.deriveKey(p.newPw, salt), p.key)))
            o.put("iterations", Crypto.ITERATIONS); o.put("cloud", true)
            saveAcct(o)
            if (p.remember) remember(p.key) else forget()
            val st = open(p.key)
            setSession(s)
            if (remote != null && remote.version > o.optLong("version")) pullFrom(remote, p.key, adoptWrap = false)
            fetchRecoveryCopy(s)
            pushBlocking(s, p.key) // stores the new password's wrap in the cloud
            pending = null
            CloudResult.Ready(st)
        } catch (e: Exception) { CloudResult.Failed(e.message ?: "Cloud error") }
    }

    /** Keeps the recovery questions on this phone in step with the cloud copy. */
    private fun fetchRecoveryCopy(s: Cloud.Session) {
        runCatching {
            val arr = cloud.getRecovery(s) ?: return
            val o = acct(); o.put("recovery", arr); o.put("recoveryUploaded", true); saveAcct(o)
        }
    }

    fun recoveryQuestionsShown(): List<String> = recoveryEntries().map { it.question }

    // ---------------- two-step verification ----------------

    /** True / false, or null when it can't be checked (offline or cloud off). Off the main thread. */
    fun twoStepEnabled(): Boolean? = runCatching { ensureSession()?.let { cloud.verifiedTotp(it) != null } }.getOrNull()

    fun startTwoStep(): Result<Cloud.TotpSetup> = runCatching {
        val s = ensureSession() ?: error("Turn on Ledgerly Cloud first.")
        cloud.enrollTotp(s)
    }

    /** Returns an error message, or null when two-step verification is now on. */
    fun confirmTwoStep(setup: Cloud.TotpSetup, code: String): String? = try {
        val s = ensureSession() ?: error("Turn on Ledgerly Cloud first.")
        setSession(cloud.verifyTotp(s, setup.factorId, code)); null
    } catch (e: Exception) { e.message ?: "That code isn't right." }

    fun disableTwoStep(code: String): String? = try {
        val s = ensureSession() ?: error("Turn on Ledgerly Cloud first.")
        val fid = cloud.verifiedTotp(s) ?: return null
        val s2 = cloud.verifyTotp(s, fid, code)
        setSession(s2)
        cloud.unenroll(s2, fid); null
    } catch (e: Exception) { e.message ?: "That code isn't right." }

    // ---------------- sync ----------------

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
            runCatching { syncShared(s, key) }
            setSyncing(false, "Synced " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
            runCatching { val (u, q) = cloud.usage(s); postUi(0L) { cloudUsed = u; cloudQuota = q; if (q != null && u >= q) cloudFull = true } }
        } catch (e: Exception) {
            setSyncing(false, "Offline — will sync later")
        }
    }

    /** Quietly fetches changes made on your other devices (never pushes). */
    fun pullIfNewer() {
        if (account()?.cloud != true || dk == null || syncing) return
        io.execute {
            val key = dk ?: return@execute
            runCatching {
                val s = ensureSession() ?: return@runCatching
                val remoteVer = cloud.remoteVersion(s)
                if (remoteVer != null && remoteVer > acct().optLong("version")) {
                    setSyncing(true, "Syncing…")
                    cloud.getVault(s)?.let { pullFrom(it, key) }
                    setSyncing(false, "Synced " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
                }
                if (store?.books?.any { it.shared } == true || System.currentTimeMillis() - lastSharedCheck > 120_000L) {
                    lastSharedCheck = System.currentTimeMillis()
                    syncShared(s, key)
                }
            }
        }
    }

    private fun pushNow() = io.execute { syncBlocking() }

    private fun schedulePush(immediate: Boolean = false) {
        if (account()?.cloud != true || applyingRemote) return
        if (pushScheduled) return
        pushScheduled = true
        postUi(if (immediate) 0L else 2500L) { pushScheduled = false; io.execute { syncBlocking() } }
    }

    private fun pushBlocking(s: Cloud.Session, key: ByteArray) {
        val o = acct()
        val st = store ?: return
        val ver = o.optLong("version") + 1
        // Attachments first, so the data never points at a file the cloud doesn't have.
        val uploaded = o.optJSONArray("uploaded").toSet().toMutableSet()
        val local = attachDir.listFiles()?.filter { it.isFile }?.map { it.name }?.toSet() ?: emptySet()
        var full = false
        (local - uploaded).forEach { n ->
            if (full) return@forEach
            val plain = st.attachmentBytes(n) ?: return@forEach
            try {
                cloud.uploadFile(s, n, Crypto.encrypt(Crypto.keyOf(key), plain))
                uploaded += n
            } catch (e: Cloud.CloudException) {
                // 400/403/413: the account's cloud space is full (or the file is too big) — keep it on this device.
                if (e.code in setOf(400, 403, 413)) full = true else throw e
            }
        }
        postUi(0L) { cloudFull = full }
        (uploaded - local).forEach { n -> runCatching { cloud.deleteFile(s, n) }; uploaded -= n }
        val data = b64(Crypto.encrypt(Crypto.keyOf(key), st.exportJson().toByteArray()))
        cloud.putVault(s, Cloud.RemoteVault(
            o.optString("name"), o.optString("salt"), o.optInt("iterations", Crypto.ITERATIONS),
            o.optString("wrapped"), data, ver, deviceName, "",
        ))
        if (!o.optBoolean("recoveryUploaded")) {
            val entries = recoveryEntries()
            if (entries.isEmpty()) runCatching { cloud.deleteRecovery(s) }
            else cloud.putRecovery(s, o.optString("email"), RecoveryKeys.toJsonArray(entries))
        }
        val o2 = acct(); o2.put("version", ver); o2.put("uploaded", JSONArray(uploaded.toList())); o2.put("recoveryUploaded", true); saveAcct(o2)
    }

    private fun pullFrom(remote: Cloud.RemoteVault, key: ByteArray, adoptWrap: Boolean = true) {
        val s = session ?: return
        val json = if (remote.data.isBlank()) null else String(Crypto.decrypt(Crypto.keyOf(key), unb64(remote.data)))
        val names = runCatching { cloud.listFiles(s) }.getOrDefault(emptyList())
        names.forEach { n ->
            val f = File(attachDir, File(n).name)
            if (!f.exists()) runCatching {
                val plain = Crypto.decrypt(Crypto.keyOf(key), cloud.downloadFile(s, n))
                store?.putAttachment(f.name, plain) ?: f.writeBytes(plain)
            }
        }
        val o = acct()
        o.put("version", remote.version); o.put("uploaded", JSONArray(names))
        if (remote.displayName.isNotBlank()) o.put("name", remote.displayName)
        // A password changed on another device: keep this phone in step.
        if (adoptWrap) { o.put("salt", remote.salt); o.put("wrapped", remote.wrappedKey); o.put("iterations", remote.iterations) }
        saveAcct(o)
        if (json != null) {
            applyingRemote = true
            runCatching { store?.replaceAll(json) }
            applyingRemote = false
        }
    }

    // ---------------- shared companies (Settings → Users) ----------------
    private var privKey: ByteArray? = null
    private var lastSharedCheck = 0L
    private val bookKeys = HashMap<String, ByteArray>()

    class ShareException(message: String) : Exception(message)

    private fun ensureKeys(s: Cloud.Session, key: ByteArray) {
        if (privKey != null) return
        val k = cloud.getKeys(s)
        if (k != null) { privKey = Crypto.decrypt(Crypto.keyOf(key), unb64(k.privateKeyEnc)); return }
        val (pub, priv) = Crypto.rsaKeyPair()
        cloud.putKeys(s, Cloud.UserKeys(b64(pub), b64(Crypto.encrypt(Crypto.keyOf(key), priv))))
        privKey = priv
    }

    private fun keyFor(m: Cloud.Member): ByteArray? = bookKeys[m.bookId] ?: m.wrappedKey?.let { w ->
        runCatching { Crypto.rsaUnwrap(privKey!!, unb64(w)) }.getOrNull()
    }?.also { bookKeys[m.bookId] = it }

    private fun sealBook(bk: ByteArray, json: String) = b64(Crypto.encrypt(Crypto.keyOf(bk), json.toByteArray()))
    private fun openBook(bk: ByteArray, data: String) = String(Crypto.decrypt(Crypto.keyOf(bk), unb64(data)))

    private fun sharedFilesDown(s: Cloud.Session, bookId: String, bk: ByteArray, json: String) {
        val st = store ?: return
        BookMerge.files(json).filter { !File(attachDir, it).exists() }.forEach { n ->
            runCatching { st.putAttachment(n, Crypto.decrypt(Crypto.keyOf(bk), cloud.downloadShared(s, bookId, n))) }
        }
    }

    private fun sharedFilesUp(s: Cloud.Session, bookId: String, bk: ByteArray, json: String) {
        val st = store ?: return
        val want = BookMerge.files(json)
        if (want.isEmpty()) return
        val there = runCatching { cloud.listShared(s, bookId).toSet() }.getOrDefault(emptySet())
        (want - there).forEach { n ->
            val plain = st.attachmentBytes(n) ?: return@forEach
            runCatching { cloud.uploadShared(s, bookId, n, Crypto.encrypt(Crypto.keyOf(bk), plain)) }
        }
    }

    /** Brings shared companies up to date both ways. Runs with every sync. */
    private fun syncShared(s: Cloud.Session, key: ByteArray) {
        val st = store ?: return
        ensureKeys(s, key)
        cloud.claimInvites(s)
        val mine = cloud.myMemberships(s)
        val byBook = mine.associateBy { it.bookId }
        // Removed from a company (or it was deleted).
        st.books.filter { it.shared && it.sharedId !in byBook }.forEach { st.dropShared(it.sharedId) }
        // People who accepted an invitation get the company key (only owners/admins can give it).
        mine.filter { Roles.canManageUsers(it.role) }.forEach { me ->
            val bk = keyFor(me) ?: return@forEach
            runCatching {
                cloud.members(s, me.bookId).filter { it.userId != null && it.wrappedKey == null }.forEach { m ->
                    val pk = cloud.publicKeyOf(s, m.userId!!) ?: return@forEach
                    cloud.updateMember(s, m.bookId, m.email, wrappedKey = b64(Crypto.rsaWrap(unb64(pk), bk)))
                }
            }
        }
        val versions = runCatching { cloud.sharedVersions(s, byBook.keys.toList()) }.getOrDefault(emptyMap())
        for (m in mine) {
            val bk = keyFor(m) ?: continue // invitation not completed yet
            val rv = versions[m.bookId] ?: continue
            val local = st.books.firstOrNull { it.sharedId == m.bookId }
            if (local == null) {
                val sb = cloud.sharedBook(s, m.bookId) ?: continue
                val json = runCatching { openBook(bk, sb.data) }.getOrNull() ?: continue
                sharedFilesDown(s, m.bookId, bk, json)
                st.addSharedBook(m.bookId, BookMerge.companyName(json), json, sb.version, m.role)
                continue
            }
            st.setSharedRole(m.bookId, m.role)
            if (rv > local.sharedVersion) {
                val sb = cloud.sharedBook(s, m.bookId) ?: continue
                val remoteJson = runCatching { openBook(bk, sb.data) }.getOrNull() ?: continue
                sharedFilesDown(s, m.bookId, bk, remoteJson)
                if (local.dirty && Roles.canEdit(m.role)) {
                    val merged = BookMerge.merge(remoteJson, st.bookData(local.id))
                    st.applyShared(m.bookId, BookMerge.companyName(merged), merged, sb.version, m.role)
                    st.markDirty(m.bookId)
                } else st.applyShared(m.bookId, BookMerge.companyName(remoteJson), remoteJson, sb.version, m.role)
            }
            val now = st.books.firstOrNull { it.sharedId == m.bookId } ?: continue
            if (now.dirty && Roles.canEdit(m.role)) {
                val json = st.bookData(now.id)
                sharedFilesUp(s, m.bookId, bk, json)
                val nv = maxOf(rv, now.sharedVersion) + 1
                cloud.putSharedBook(s, m.bookId, "", sealBook(bk, json), nv)
                st.markUploaded(m.bookId, nv)
            }
        }
    }

    private fun shareSession(): Pair<Cloud.Session, ByteArray> {
        if (account()?.cloud != true) throw ShareException("Turn on Ledgerly Cloud first (Settings → Account & cloud).")
        val key = dk ?: throw ShareException("Please sign in again.")
        val s = ensureSession() ?: throw ShareException("Cloud sign-in needed (Settings → Account)")
        ensureKeys(s, key)
        return s to key
    }

    /** Makes the active company shared (needed before inviting anyone). Blocking. */
    fun shareActiveCompany() {
        val st = store ?: return
        val info = st.activeBookInfo ?: return
        if (info.shared) return
        val (s, _) = shareSession()
        val bk = Crypto.random(32)
        val json = st.bookData(info.id)
        val id = cloud.createSharedBook(s, "", sealBook(bk, json))
        val k = cloud.getKeys(s) ?: throw ShareException("Couldn't set up sharing keys.")
        cloud.addMember(s, Cloud.Member(id, s.email, s.uid, "owner", b64(Crypto.rsaWrap(unb64(k.publicKey), bk))))
        bookKeys[id] = bk
        sharedFilesUp(s, id, bk, json)
        st.markShared(info.id, id, 1)
    }

    /** Invites someone by e-mail to the active (shared) company. Returns true if they already have an account. Blocking. */
    fun invite(email: String, role: String): Boolean {
        val st = store ?: return false
        if (st.activeBookInfo?.shared != true) shareActiveCompany()
        val sid = st.activeBookInfo?.sharedId ?: return false
        val (s, _) = shareSession()
        val e = email.trim().lowercase()
        if (e == s.email.lowercase()) throw ShareException("That's your own e-mail.")
        val me = cloud.myMemberships(s).firstOrNull { it.bookId == sid } ?: throw ShareException("You can't invite people to this company.")
        val bk = keyFor(me) ?: throw ShareException("Couldn't open the company key.")
        val found = cloud.findUser(s, e)
        val wrapped = found?.let { b64(Crypto.rsaWrap(unb64(it.second), bk)) }
        cloud.addMember(s, Cloud.Member(sid, e, found?.first, role, wrapped))
        return found != null
    }

    fun members(): List<Cloud.Member> {
        val sid = store?.activeBookInfo?.sharedId?.takeIf { it.isNotBlank() } ?: return emptyList()
        val (s, _) = shareSession()
        return cloud.members(s, sid)
    }

    fun changeRole(email: String, role: String) {
        val sid = store?.activeBookInfo?.sharedId ?: return
        val (s, _) = shareSession(); cloud.updateMember(s, sid, email, role = role)
    }

    fun removeMember(email: String) {
        val sid = store?.activeBookInfo?.sharedId ?: return
        val (s, _) = shareSession(); cloud.removeMember(s, sid, email)
    }

    /** Leave a company someone shared with you (it disappears from this account). */
    fun leaveShared(sharedId: String) {
        val (s, _) = shareSession()
        cloud.removeMember(s, sharedId, s.email.lowercase())
        store?.dropShared(sharedId)
    }

    /** Owner: stop sharing. Everyone else loses access; the company stays with you. */
    fun stopSharing(sharedId: String) {
        val (s, _) = shareSession()
        cloud.deleteSharedBook(s, sharedId)
        store?.unshare(sharedId)
    }

    val myEmail: String get() = runCatching { acct().optString("email") }.getOrDefault("")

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

    private fun setSyncing(on: Boolean, status: String) = postUi(0L) { syncing = on; syncStatus = status }

    // ---------------- internals ----------------

    private fun unwrap(password: CharArray): ByteArray? = runCatching {
        val o = acct()
        val key = Crypto.deriveKey(password, unb64(o.getString("salt")), o.optInt("iterations", Crypto.ITERATIONS))
        Crypto.decrypt(key, unb64(o.getString("wrapped")))
    }.getOrNull()

    private fun open(key: ByteArray): Store {
        dk = key
        runCatching { protector?.let { atomicWrite(sessionFile, it.protect(key)); touchSession() } }
        val k = Crypto.keyOf(key)
        val st = Store(
            dir = attachDir,
            read = { if (dataFile.exists()) String(Crypto.decrypt(k, dataFile.readBytes())) else null },
            write = { json -> atomicWrite(dataFile, Crypto.encrypt(k, json.toByteArray())); schedulePush() },
            seal = { Crypto.encrypt(k, it) },
            unseal = { Crypto.decrypt(k, it) },
        )
        runCatching { st.sealAttachments() }
        st.actor = runCatching { account()?.let { a -> a.name.ifBlank { a.email } } }.getOrNull() ?: ""
        store = st
        return st
    }

    private fun remember(key: ByteArray) = runCatching { protector?.let { atomicWrite(rememberFile, it.protect(key)) } }

    private fun forget() { rememberFile.delete() }

    private fun atomicWrite(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    private fun JSONArray?.toSet(): Set<String> =
        if (this == null) emptySet() else (0 until length()).map { optString(it) }.toSet()

    /** "Stay signed in" is possible on this device. */
    val canRemember: Boolean get() = protector != null

    companion object {
        const val NEEDS_CODE = "#needs-code"
        const val SESSION_MINUTES = 30
    }
}
