package com.dronedirector.ledgerly.core

import com.dronedirector.ledgerly.core.Cloud.Companion.b64
import com.dronedirector.ledgerly.core.Cloud.Companion.unb64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Password recovery with security questions. For each question the data key is wrapped with a
 * key derived from the answer, so any one correct answer can unlock the data and set a new
 * password. A second, separately salted derivation (the "verifier") lets Ledgerly Cloud check an
 * answer without ever seeing it; the cloud keeps only a SHA-256 hash of the verifier.
 */
object RecoveryKeys {
    const val ITERATIONS = 100_000

    val QUESTIONS = listOf(
        "What was the name of your first pet?",
        "In which town or village did you grow up?",
        "What was the name of your first school?",
        "What is your mother's maiden name?",
        "What was the make of your first car?",
        "What was your childhood nickname?",
        "What is the name of your favourite teacher?",
        "In which city did your parents meet?",
        "What was the first concert you went to?",
        "What is your oldest sibling's middle name?",
        "What was the name of the street you grew up on?",
        "What was your first job?",
    )

    data class Entry(
        val question: String, val saltWrap: String, val saltVerify: String,
        val verifierHash: String, val wrapped: String, val iterations: Int = ITERATIONS,
    ) {
        fun toJson(): JSONObject = JSONObject().put("question", question).put("saltWrap", saltWrap)
            .put("saltVerify", saltVerify).put("verifierHash", verifierHash).put("wrapped", wrapped).put("iterations", iterations)
    }

    fun fromJson(o: JSONObject) = Entry(
        o.optString("question"), o.optString("saltWrap"), o.optString("saltVerify"),
        o.optString("verifierHash"), o.optString("wrapped"), o.optInt("iterations", ITERATIONS),
    )

    fun toJsonArray(list: List<Entry>): JSONArray = JSONArray(list.map { it.toJson() })
    fun fromJsonArray(a: JSONArray?): List<Entry> =
        if (a == null) emptyList() else (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { fromJson(it) }

    /** Case, spacing and surrounding spaces don't matter ("Rex", " rex " and "REX" all match). */
    fun normalize(answer: String): CharArray = answer.trim().lowercase().replace(Regex("\\s+"), " ").toCharArray()

    fun make(question: String, answer: String, dataKey: ByteArray): Entry {
        val sw = Crypto.random(16); val sv = Crypto.random(16)
        val a = normalize(answer)
        val wrapped = Crypto.encrypt(Crypto.deriveKey(a, sw, ITERATIONS), dataKey)
        val verifier = Crypto.deriveKey(a, sv, ITERATIONS).encoded
        return Entry(question, b64(sw), b64(sv), sha256Hex(verifier), b64(wrapped))
    }

    /** What the app sends to the cloud to prove an answer (base64). */
    fun verifier(answer: String, saltVerify: String, iterations: Int): String =
        b64(Crypto.deriveKey(normalize(answer), unb64(saltVerify), iterations).encoded)

    /** The data key, or null when the answer is wrong. */
    fun unwrap(answer: String, saltWrap: String, iterations: Int, wrapped: String): ByteArray? = runCatching {
        Crypto.decrypt(Crypto.deriveKey(normalize(answer), unb64(saltWrap), iterations), unb64(wrapped))
    }.getOrNull()

    private fun sha256Hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
}
