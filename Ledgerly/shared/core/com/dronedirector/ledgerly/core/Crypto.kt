package com.dronedirector.ledgerly.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Plain-JVM encryption helpers (work the same on Android and on a PC). AES-256-GCM, PBKDF2 keys. */
object Crypto {
    private val rng = SecureRandom()
    const val ITERATIONS = 150_000

    fun random(n: Int): ByteArray = ByteArray(n).also { rng.nextBytes(it) }

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = ITERATIONS): SecretKey {
        val f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = f.generateSecret(PBEKeySpec(password, salt, iterations, 256)).encoded
        return SecretKeySpec(raw, "AES")
    }

    fun keyOf(raw: ByteArray): SecretKey = SecretKeySpec(raw, "AES")

    /** Returns iv(12) + ciphertext-with-tag. */
    fun encrypt(key: SecretKey, plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        return c.iv + c.doFinal(plain)
    }

    /** Throws if the key is wrong or the data was tampered with. */
    fun decrypt(key: SecretKey, data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        return c.doFinal(data, 12, data.size - 12)
    }

    // ---------- public-key encryption, for sharing a company's key with another user ----------
    private val oaep = javax.crypto.spec.OAEPParameterSpec("SHA-256", "MGF1",
        java.security.spec.MGF1ParameterSpec.SHA256, javax.crypto.spec.PSource.PSpecified.DEFAULT)

    /** New RSA-3072 key pair: (public X.509, private PKCS#8). */
    fun rsaKeyPair(): Pair<ByteArray, ByteArray> {
        val g = java.security.KeyPairGenerator.getInstance("RSA")
        g.initialize(3072, rng)
        val kp = g.generateKeyPair()
        return kp.public.encoded to kp.private.encoded
    }

    fun rsaWrap(publicKey: ByteArray, secret: ByteArray): ByteArray {
        val pub = java.security.KeyFactory.getInstance("RSA").generatePublic(java.security.spec.X509EncodedKeySpec(publicKey))
        val c = Cipher.getInstance("RSA/ECB/OAEPPadding")
        c.init(Cipher.ENCRYPT_MODE, pub, oaep)
        return c.doFinal(secret)
    }

    fun rsaUnwrap(privateKey: ByteArray, wrapped: ByteArray): ByteArray {
        val priv = java.security.KeyFactory.getInstance("RSA").generatePrivate(java.security.spec.PKCS8EncodedKeySpec(privateKey))
        val c = Cipher.getInstance("RSA/ECB/OAEPPadding")
        c.init(Cipher.DECRYPT_MODE, priv, oaep)
        return c.doFinal(wrapped)
    }
}

/**
 * The full-backup file (.ledgerly): everything the app holds — company, customers, all
 * documents, payments, expenses, the logo and receipt files — zipped and encrypted with
 * a password. The same file restores on a new phone, after a reinstall, or in the PC version.
 *
 * Layout: "LDGRBK01" | salt(16) | iv(12) | AES-GCM(zip)
 */
object Backup {
    private val MAGIC = "LDGRBK01".toByteArray()
    class Content(val json: String, val accountName: String, val accountEmail: String, val files: Map<String, ByteArray>)

    fun create(store: Store, accountName: String, accountEmail: String, password: CharArray): ByteArray {
        val zipBytes = ByteArrayOutputStream().use { bos ->
            ZipOutputStream(bos).use { z ->
                z.putNextEntry(ZipEntry("data.json")); z.write(store.exportJson().toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("account.txt")); z.write("$accountName\n$accountEmail".toByteArray()); z.closeEntry()
                store.dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.forEach { f ->
                    val b = store.attachmentBytes(f.name) ?: return@forEach
                    z.putNextEntry(ZipEntry("files/" + f.name)); z.write(b); z.closeEntry()
                }
            }
            bos.toByteArray()
        }
        val salt = Crypto.random(16)
        return MAGIC + salt + Crypto.encrypt(Crypto.deriveKey(password, salt), zipBytes)
    }

    fun isBackup(bytes: ByteArray): Boolean = bytes.size > 40 && bytes.copyOfRange(0, 8).contentEquals(MAGIC)

    /** Returns null when the password is wrong or the file is not a Ledgerly backup. */
    fun read(bytes: ByteArray, password: CharArray): Content? = runCatching {
        if (!isBackup(bytes)) return null
        val salt = bytes.copyOfRange(8, 24)
        val zip = Crypto.decrypt(Crypto.deriveKey(password, salt), bytes.copyOfRange(24, bytes.size))
        var json = ""; var acct = ""; val files = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val data = z.readBytes()
                when {
                    e.name == "data.json" -> json = String(data)
                    e.name == "account.txt" -> acct = String(data)
                    e.name.startsWith("files/") -> {
                        val n = File(e.name).name // never trust folder parts inside the zip
                        if (n.isNotBlank() && !n.startsWith(".")) files[n] = data
                    }
                }
            }
        }
        val lines = acct.split("\n")
        Content(json, lines.getOrElse(0) { "" }, lines.getOrElse(1) { "" }, files)
    }.getOrNull()

    fun restore(store: Store, c: Content) {
        store.dir.listFiles()?.forEach { it.delete() }
        c.files.forEach { (n, b) -> store.putAttachment(n, b) }
        store.replaceAll(c.json)
    }
}

/** Spreadsheet-friendly exports for an accountant (open in Excel / Google Sheets). */
object CsvExport {
    private fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun num(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

    fun documents(store: Store): String = buildString {
        appendLine("Type,Number,Customer,Issue date,Due date,Status,Net,Tax,Total,Paid,Balance,Currency")
        store.docs.sortedBy { it.issueDate }.forEach { d ->
            appendLine(listOf(esc(d.type.title), esc(d.number), esc(store.customer(d.customerId)?.name ?: ""),
                fmtDate(d.issueDate), fmtDate(d.dueDate), esc(d.displayStatus()), num(d.net), num(d.tax),
                num(d.total), num(d.paid), num(d.balance), d.currency).joinToString(","))
        }
    }

    fun customers(store: Store): String = buildString {
        appendLine("Name,Contact,Email,Phone,Address,Tax ID,Notes")
        store.customers.forEach { c ->
            appendLine(listOf(c.name, c.contact, c.email, c.phone, c.address, c.taxId, c.notes).joinToString(",") { esc(it) })
        }
    }

    fun payments(store: Store): String = buildString {
        appendLine("Date,Invoice,Customer,Amount,Method,Note")
        store.docs.flatMap { d -> d.payments.map { d to it } }.sortedBy { it.second.date }.forEach { (d, p) ->
            appendLine(listOf(fmtDate(p.date), esc(d.number), esc(store.customer(d.customerId)?.name ?: ""),
                num(p.amount), esc(p.method), esc(p.note)).joinToString(","))
        }
    }

    fun expenses(store: Store): String = buildString {
        appendLine("Date,Vendor,Category,Description,Amount,Tax,Method,Bill no.,Due date,Paid,Project")
        store.expenses.sortedBy { it.date }.forEach { e ->
            appendLine(listOf(fmtDate(e.date), esc(e.vendor), esc(e.category), esc(e.description),
                num(e.amount), num(e.taxAmount), esc(e.method), esc(e.billNumber),
                if (e.isBill) fmtDate(e.dueDate) else "", if (e.paid) "yes" else "no",
                esc(store.project(e.projectId)?.name ?: "")).joinToString(","))
        }
    }

    fun trips(store: Store): String = buildString {
        appendLine("Date,From,To,Purpose,km,Round trip,Rate,Amount,Project,Customer")
        store.trips.sortedBy { it.date }.forEach { t ->
            appendLine(listOf(fmtDate(t.date), esc(t.from), esc(t.to), esc(t.purpose), num(t.distance), if (t.roundTrip) "yes" else "no",
                num(t.rate), num(t.amount), esc(store.project(t.projectId)?.name ?: ""), esc(store.customer(t.customerId)?.name ?: "")).joinToString(","))
        }
    }

    /** One invoice's lines as a spreadsheet. */
    fun docLines(store: Store, d: Doc): String = buildString {
        appendLine("Number,Date,Customer,Description,Details,Quantity,Unit,Unit price,Discount %,Tax %,Net,Currency")
        d.items.forEach { i ->
            appendLine(listOf(esc(d.number), fmtDate(d.issueDate), esc(store.customer(d.customerId)?.name ?: ""), esc(i.description), esc(i.details),
                num(i.qty), esc(i.unit), num(i.unitPrice), num(i.discountPct), num(i.taxRate), num(i.net), d.currency).joinToString(","))
        }
        appendLine(",,,,,,,,,Total excl. tax,${num(d.net)},${d.currency}")
        appendLine(",,,,,,,,,Tax,${num(d.tax)},${d.currency}")
        appendLine(",,,,,,,,,Total,${num(d.total)},${d.currency}")
    }
}
