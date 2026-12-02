package com.dronedirector.ledgerly.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Base64

/**
 * Ledgerly Cloud (Supabase). Plain JVM, so the PC version can use the same code.
 *
 * End-to-end encrypted: the real password never leaves the device. Supabase only gets an
 * "auth password" derived from it, and only ever stores ciphertext:
 *  - vaults.wrapped_key  = the data key, encrypted with a key derived from the real password
 *  - vaults.data         = all business data, encrypted with the data key
 *  - storage attachments = logo / receipts, encrypted with the data key
 */
class Cloud(private val baseUrl: String = URL_DEFAULT, private val apiKey: String = KEY_DEFAULT) {

    data class Session(val access: String, val refresh: String, val uid: String, val email: String, val expiresAt: Long)

    data class RemoteVault(
        val displayName: String, val salt: String, val iterations: Int, val wrappedKey: String,
        val data: String, val version: Long, val device: String, val updatedAt: String,
    )

    class CloudException(message: String, val code: Int = 0) : Exception(message)

    /** What Supabase receives instead of the real password. */
    fun authPassword(email: String, password: CharArray): String {
        val salt = ("ledgerly-auth|" + email.trim().lowercase()).toByteArray()
        return Crypto.deriveKey(password, salt, 100_000).encoded.joinToString("") { "%02x".format(it) }
    }

    /** Returns null when Supabase wants the e-mail address confirmed first. */
    fun signUp(email: String, authPw: String, name: String): Session? {
        val body = JSONObject().put("email", email.trim()).put("password", authPw)
            .put("data", JSONObject().put("name", name))
        val o = JSONObject(call("POST", "/auth/v1/signup", body.toString()))
        return if (o.has("access_token")) session(o) else null
    }

    /** Creates a ready-to-use (confirmed) cloud user through the Ledgerly account function. */
    fun createUser(email: String, authPw: String, name: String) {
        fn(JSONObject().put("action", "signup").put("email", email.trim()).put("password", authPw).put("name", name))
    }

    // ---------- password recovery (security questions) ----------

    data class RecoveryQuestion(val question: String, val saltWrap: String, val saltVerify: String, val iterations: Int)
    data class Recovered(val wrapped: String, val saltWrap: String, val iterations: Int)

    fun recoveryQuestions(email: String): List<RecoveryQuestion> {
        val arr = JSONObject(fn(JSONObject().put("action", "questions").put("email", email.trim()))).getJSONArray("questions")
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            RecoveryQuestion(it.optString("question"), it.optString("saltWrap"), it.optString("saltVerify"), it.optInt("iterations", Crypto.ITERATIONS))
        }
    }

    /** Checks one answer (as a derived verifier) and sets [newAuthPw] on success. */
    fun recover(email: String, index: Int, verifierB64: String, newAuthPw: String): Recovered {
        val o = JSONObject(fn(JSONObject().put("action", "recover").put("email", email.trim()).put("index", index)
            .put("verifier", verifierB64).put("password", newAuthPw)))
        return Recovered(o.getString("wrapped"), o.getString("saltWrap"), o.optInt("iterations", Crypto.ITERATIONS))
    }

    fun putRecovery(s: Session, email: String, questions: JSONArray) {
        val body = JSONObject().put("user_id", s.uid).put("email", email.trim().lowercase()).put("questions", questions)
            .put("updated_at", "now()")
        call("POST", "/rest/v1/recovery", JSONArray().put(body).toString(), s.access,
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    /** This account's own recovery entries (readable only by the signed-in owner). */
    fun getRecovery(s: Session): JSONArray? {
        val arr = JSONArray(call("GET", "/rest/v1/recovery?user_id=eq.${s.uid}&select=questions", null, s.access))
        return if (arr.length() == 0) null else arr.getJSONObject(0).optJSONArray("questions")
    }

    fun deleteRecovery(s: Session) { call("DELETE", "/rest/v1/recovery?user_id=eq.${s.uid}", null, s.access) }

    // ---------- two-step verification (authenticator app, TOTP) ----------

    data class TotpSetup(val factorId: String, val secret: String, val uri: String)

    /** The verified authenticator factor's id, or null when two-step verification is off. */
    fun verifiedTotp(s: Session): String? {
        val f = JSONObject(call("GET", "/auth/v1/user", null, s.access)).optJSONArray("factors") ?: return null
        return (0 until f.length()).map { f.getJSONObject(it) }
            .firstOrNull { it.optString("factor_type") == "totp" && it.optString("status") == "verified" }?.optString("id")
    }

    fun enrollTotp(s: Session): TotpSetup {
        // Remove half-finished setups first.
        runCatching {
            val f = JSONObject(call("GET", "/auth/v1/user", null, s.access)).optJSONArray("factors")
            if (f != null) (0 until f.length()).map { f.getJSONObject(it) }
                .filter { it.optString("status") != "verified" }
                .forEach { call("DELETE", "/auth/v1/factors/${it.optString("id")}", null, s.access) }
        }
        val o = JSONObject(call("POST", "/auth/v1/factors", JSONObject().put("factor_type", "totp")
            .put("friendly_name", "Ledgerly ${System.currentTimeMillis() / 1000}").put("issuer", "Ledgerly Pro").toString(), s.access))
        val t = o.getJSONObject("totp")
        return TotpSetup(o.getString("id"), t.optString("secret"), t.optString("uri"))
    }

    /** Checks a 6-digit code; returns the upgraded (two-step) session. */
    fun verifyTotp(s: Session, factorId: String, code: String): Session {
        val ch = JSONObject(call("POST", "/auth/v1/factors/$factorId/challenge", "{}", s.access)).getString("id")
        val o = JSONObject(call("POST", "/auth/v1/factors/$factorId/verify",
            JSONObject().put("challenge_id", ch).put("code", code.trim()).toString(), s.access))
        return session(o)
    }

    fun unenroll(s: Session, factorId: String) { call("DELETE", "/auth/v1/factors/$factorId", null, s.access) }

    private fun fn(body: JSONObject): String = call("POST", "/functions/v1/ledgerly-account", body.toString())

    fun signIn(email: String, authPw: String): Session {
        val body = JSONObject().put("email", email.trim()).put("password", authPw)
        return session(JSONObject(call("POST", "/auth/v1/token?grant_type=password", body.toString())))
    }

    fun refresh(refreshToken: String): Session =
        session(JSONObject(call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refreshToken).toString())))

    fun resendConfirmation(email: String) {
        call("POST", "/auth/v1/resend", JSONObject().put("type", "signup").put("email", email.trim()).toString())
    }

    fun updatePassword(s: Session, newAuthPw: String) {
        call("PUT", "/auth/v1/user", JSONObject().put("password", newAuthPw).toString(), s.access)
    }

    fun signOut(s: Session) = runCatching { call("POST", "/auth/v1/logout", "{}", s.access) }

    fun getVault(s: Session): RemoteVault? {
        val arr = JSONArray(call("GET", "/rest/v1/vaults?user_id=eq.${s.uid}&select=*", null, s.access))
        if (arr.length() == 0) return null
        val o = arr.getJSONObject(0)
        return RemoteVault(
            o.optString("display_name"), o.optString("salt"), o.optInt("iterations", Crypto.ITERATIONS),
            o.optString("wrapped_key"), o.optString("data"), o.optLong("version"), o.optString("device"), o.optString("updated_at"),
        )
    }

    /** Version only (cheap check before pulling the full data). */
    fun remoteVersion(s: Session): Long? {
        val arr = JSONArray(call("GET", "/rest/v1/vaults?user_id=eq.${s.uid}&select=version", null, s.access))
        return if (arr.length() == 0) null else arr.getJSONObject(0).optLong("version")
    }

    fun putVault(s: Session, v: RemoteVault) {
        val body = JSONObject().put("user_id", s.uid).put("display_name", v.displayName).put("salt", v.salt)
            .put("iterations", v.iterations).put("wrapped_key", v.wrappedKey).put("data", v.data)
            .put("version", v.version).put("device", v.device).put("updated_at", "now()")
        call("POST", "/rest/v1/vaults", JSONArray().put(body).toString(), s.access,
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    fun deleteVault(s: Session) {
        call("DELETE", "/rest/v1/vaults?user_id=eq.${s.uid}", null, s.access)
        listFiles(s).forEach { runCatching { deleteFile(s, it) } }
    }

    fun uploadFile(s: Session, name: String, bytes: ByteArray) =
        raw("POST", "/storage/v1/object/attachments/${s.uid}/${enc(name)}", bytes, s.access,
            mapOf("x-upsert" to "true", "Content-Type" to "application/octet-stream"))

    fun downloadFile(s: Session, name: String): ByteArray =
        raw("GET", "/storage/v1/object/attachments/${s.uid}/${enc(name)}", null, s.access)

    fun deleteFile(s: Session, name: String) {
        raw("DELETE", "/storage/v1/object/attachments/${s.uid}/${enc(name)}", null, s.access)
    }

    fun listFiles(s: Session): List<String> {
        val body = JSONObject().put("prefix", s.uid).put("limit", 1000)
        val arr = JSONArray(call("POST", "/storage/v1/object/list/attachments", body.toString(), s.access))
        return (0 until arr.length()).map { arr.getJSONObject(it).optString("name") }.filter { it.isNotBlank() }
    }

    // ---------- HTTP ----------
    // ---------- sharing companies with other users ----------
    data class UserKeys(val publicKey: String, val privateKeyEnc: String)
    data class Member(val bookId: String, val email: String, val userId: String?, val role: String, val wrappedKey: String?)
    data class SharedBook(val id: String, val name: String, val data: String, val version: Long, val owner: String)

    fun getKeys(s: Session): UserKeys? {
        val arr = JSONArray(call("GET", "/rest/v1/user_keys?user_id=eq.${s.uid}&select=public_key,private_key_enc", null, s.access))
        val o = arr.optJSONObject(0) ?: return null
        return UserKeys(o.optString("public_key"), o.optString("private_key_enc"))
    }
    fun putKeys(s: Session, k: UserKeys) {
        call("POST", "/rest/v1/user_keys", JSONObject().put("user_id", s.uid).put("public_key", k.publicKey).put("private_key_enc", k.privateKeyEnc).toString(),
            s.access, mapOf("Prefer" to "resolution=merge-duplicates"))
    }
    /** (user id, public key) of the account with this e-mail, if it exists and has keys. */
    fun findUser(s: Session, email: String): Pair<String, String>? {
        val arr = JSONArray(call("POST", "/rest/v1/rpc/ledgerly_find_user", JSONObject().put("p_email", email).toString(), s.access))
        val o = arr.optJSONObject(0) ?: return null
        return o.optString("user_id") to o.optString("public_key")
    }
    fun publicKeyOf(s: Session, uid: String): String? {
        val r = call("POST", "/rest/v1/rpc/ledgerly_public_key_of", JSONObject().put("uid", uid).toString(), s.access).trim()
        return if (r == "null" || r.isBlank()) null else r.trim('"')
    }
    fun claimInvites(s: Session) = runCatching { call("POST", "/rest/v1/rpc/ledgerly_claim_invites", "{}", s.access) }

    fun createSharedBook(s: Session, name: String, data: String): String {
        val arr = JSONArray(call("POST", "/rest/v1/shared_books", JSONObject().put("owner", s.uid).put("name", name).put("data", data).put("version", 1).toString(),
            s.access, mapOf("Prefer" to "return=representation")))
        return arr.getJSONObject(0).getString("id")
    }
    fun sharedBook(s: Session, id: String): SharedBook? {
        val arr = JSONArray(call("GET", "/rest/v1/shared_books?id=eq.$id&select=id,name,data,version,owner", null, s.access))
        val o = arr.optJSONObject(0) ?: return null
        return SharedBook(o.getString("id"), o.optString("name"), o.optString("data"), o.optLong("version"), o.optString("owner"))
    }
    fun sharedVersions(s: Session, ids: List<String>): Map<String, Long> {
        if (ids.isEmpty()) return emptyMap()
        val arr = JSONArray(call("GET", "/rest/v1/shared_books?id=in.(${ids.joinToString(",")})&select=id,version", null, s.access))
        return (0 until arr.length()).associate { arr.getJSONObject(it).getString("id") to arr.getJSONObject(it).optLong("version") }
    }
    fun putSharedBook(s: Session, id: String, name: String, data: String, version: Long) {
        call("POST", "/rest/v1/rpc/ledgerly_put_book", JSONObject().put("p_id", id).put("p_name", name).put("p_data", data)
            .put("p_version", version).toString(), s.access)
    }
    fun deleteSharedBook(s: Session, id: String) { call("DELETE", "/rest/v1/shared_books?id=eq.$id", null, s.access) }

    private fun member(o: JSONObject) = Member(o.optString("book_id"), o.optString("email"),
        if (o.isNull("user_id")) null else o.optString("user_id"), o.optString("role"), if (o.isNull("wrapped_key")) null else o.optString("wrapped_key"))
    /** My memberships (books shared with me, and books I share). */
    fun myMemberships(s: Session): List<Member> {
        val arr = JSONArray(call("GET", "/rest/v1/book_members?user_id=eq.${s.uid}&select=book_id,email,user_id,role,wrapped_key", null, s.access))
        return (0 until arr.length()).map { member(arr.getJSONObject(it)) }
    }
    fun members(s: Session, bookId: String): List<Member> {
        val arr = JSONArray(call("GET", "/rest/v1/book_members?book_id=eq.$bookId&select=book_id,email,user_id,role,wrapped_key&order=created_at", null, s.access))
        return (0 until arr.length()).map { member(arr.getJSONObject(it)) }
    }
    fun addMember(s: Session, m: Member) {
        call("POST", "/rest/v1/book_members", JSONObject().put("book_id", m.bookId).put("email", m.email.lowercase().trim())
            .put("user_id", m.userId ?: JSONObject.NULL).put("role", m.role).put("wrapped_key", m.wrappedKey ?: JSONObject.NULL).toString(),
            s.access, mapOf("Prefer" to "resolution=merge-duplicates"))
    }
    fun updateMember(s: Session, bookId: String, email: String, role: String? = null, wrappedKey: String? = null) {
        call("POST", "/rest/v1/rpc/ledgerly_set_member", JSONObject().put("p_book", bookId).put("p_email", email)
            .put("p_role", role ?: JSONObject.NULL).put("p_wrapped", wrappedKey ?: JSONObject.NULL).toString(), s.access)
    }
    fun removeMember(s: Session, bookId: String, email: String) {
        call("DELETE", "/rest/v1/book_members?book_id=eq.$bookId&email=eq.${enc(email)}", null, s.access)
    }
    fun uploadShared(s: Session, bookId: String, name: String, bytes: ByteArray) =
        raw("POST", "/storage/v1/object/attachments/shared/$bookId/${enc(name)}", bytes, s.access,
            mapOf("x-upsert" to "true", "Content-Type" to "application/octet-stream"))
    fun downloadShared(s: Session, bookId: String, name: String): ByteArray =
        raw("GET", "/storage/v1/object/attachments/shared/$bookId/${enc(name)}", null, s.access)
    fun listShared(s: Session, bookId: String): List<String> {
        val body = JSONObject().put("prefix", "shared/$bookId").put("limit", 1000)
        val arr = JSONArray(call("POST", "/storage/v1/object/list/attachments", body.toString(), s.access))
        return (0 until arr.length()).map { arr.getJSONObject(it).optString("name") }.filter { it.isNotBlank() }
    }

    /** Cloud space used by this account and its limit in bytes (limit null = unlimited). */
    fun usage(s: Session): Pair<Long, Long?> {
        val arr = JSONArray(call("POST", "/rest/v1/rpc/ledgerly_usage", "{}", s.access))
        val o = arr.optJSONObject(0) ?: return 0L to null
        return o.optLong("used") to (if (o.isNull("quota")) null else o.optLong("quota"))
    }

    // ---------- e-mail "seen" tracking (works without an account) ----------
    /** Address of the 1×1 picture that tells Ledgerly when an e-mail was opened. */
    fun trackUrl(token: String) = "$baseUrl/functions/v1/ledgerly-track?t=$token"

    /** token → time first opened (epoch ms) for the tokens that have been opened. */
    fun opens(tokens: List<String>): Map<String, Long> {
        if (tokens.isEmpty()) return emptyMap()
        val body = JSONObject().put("tokens", JSONArray(tokens)).toString()
        val arr = JSONArray(call("POST", "/rest/v1/rpc/ledgerly_opens", body))
        val out = HashMap<String, Long>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val t = runCatching { java.time.OffsetDateTime.parse(o.getString("opened_at")).toInstant().toEpochMilli() }.getOrNull() ?: continue
            out[o.getString("token")] = t
        }
        return out
    }

    private fun session(o: JSONObject): Session {
        val u = o.optJSONObject("user") ?: JSONObject()
        return Session(
            o.getString("access_token"), o.getString("refresh_token"), u.optString("id"), u.optString("email"),
            System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000,
        )
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun call(method: String, path: String, body: String?, token: String? = null, extra: Map<String, String> = emptyMap()): String =
        String(raw(method, path, body?.toByteArray(), token, mapOf("Content-Type" to "application/json") + extra))

    private fun raw(method: String, path: String, body: ByteArray?, token: String? = null, headers: Map<String, String> = emptyMap()): ByteArray {
        val c = URL(baseUrl + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            c.setRequestProperty("apikey", apiKey)
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body) } }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299) throw CloudException(errorText(String(bytes), code), code)
            return bytes
        } catch (e: CloudException) {
            throw e
        } catch (e: Exception) {
            throw CloudException("No connection to Ledgerly Cloud. Check your internet and try again.")
        } finally {
            c.disconnect()
        }
    }

    private fun errorText(body: String, code: Int): String {
        val o = runCatching { JSONObject(body) }.getOrNull()
        val msg = o?.optString("msg")?.ifBlank { null } ?: o?.optString("error_description")?.ifBlank { null }
            ?: o?.optString("message")?.ifBlank { null } ?: o?.optString("error")?.ifBlank { null } ?: "Cloud error ($code)"
        return when {
            msg.contains("Invalid login", true) -> "Wrong e-mail or password."
            msg.contains("Email not confirmed", true) -> "Please confirm your e-mail first — tap the link we sent you."
            msg.contains("already registered", true) -> "There is already an account with this e-mail. Sign in instead."
            msg.contains("rate limit", true) -> "Too many attempts. Please wait a minute and try again."
            msg.contains("Invalid TOTP", true) || msg.contains("invalid_code", true) -> "That code isn't right. Check the time on your phone and try again."
            else -> msg
        }
    }

    companion object {
        const val URL_DEFAULT = "https://gizolpvotbczrrtawbkj.supabase.co"
        const val KEY_DEFAULT = "sb_publishable_GwrsEIZjFI98oMy1En2f9Q_WaECqqiy"
        fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
        fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)
    }
}
