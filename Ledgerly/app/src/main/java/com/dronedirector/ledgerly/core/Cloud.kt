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
            ?: o?.optString("message")?.ifBlank { null } ?: "Cloud error ($code)"
        return when {
            msg.contains("Invalid login", true) -> "Wrong e-mail or password."
            msg.contains("Email not confirmed", true) -> "Please confirm your e-mail first — tap the link we sent you."
            msg.contains("already registered", true) -> "There is already an account with this e-mail. Sign in instead."
            msg.contains("rate limit", true) -> "Too many attempts. Please wait a minute and try again."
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
