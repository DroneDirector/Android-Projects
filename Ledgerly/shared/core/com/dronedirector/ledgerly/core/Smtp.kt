package com.dronedirector.ledgerly.core

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * A small SMTP client (no extra libraries), so Ledgerly can send e-mails itself — from your own
 * mail account (Gmail app password, Outlook, your web host…). Works the same on phone and PC.
 */
object Smtp {
    class Attachment(val name: String, val mime: String, val bytes: ByteArray)
    class SmtpException(message: String) : Exception(message)

    private fun b64(s: String) = Base64.getEncoder().encodeToString(s.toByteArray(StandardCharsets.UTF_8))
    private fun header(s: String) = if (s.all { it.code in 32..126 }) s else "=?UTF-8?B?${b64(s)}?="
    private fun addr(name: String, email: String) = if (name.isBlank()) "<$email>" else "${header(name.replace("\"", ""))} <$email>"

    private class Conn(var socket: Socket) {
        var reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
        var out: OutputStream = socket.getOutputStream()
        fun reset(s: Socket) { socket = s; reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8)); out = s.getOutputStream() }
        fun read(): Pair<Int, String> {
            val sb = StringBuilder()
            while (true) {
                val line = reader.readLine() ?: throw SmtpException("The mail server closed the connection.")
                sb.append(line).append('\n')
                if (line.length < 4 || line[3] != '-') return (line.take(3).toIntOrNull() ?: 0) to sb.toString()
            }
        }
        fun cmd(c: String, vararg ok: Int, hide: Boolean = false): String {
            out.write((c + "\r\n").toByteArray(StandardCharsets.UTF_8)); out.flush()
            val (code, text) = read()
            if (ok.isNotEmpty() && code !in ok) throw SmtpException(explain(code, text, if (hide) "AUTH" else c.substringBefore(' ')))
            return text
        }
    }

    private fun explain(code: Int, text: String, step: String): String = when {
        code == 535 || code == 534 -> "The mail server didn't accept the user name or password. For Gmail and Outlook use an app password."
        code == 530 -> "The mail server wants a secure, signed-in connection. Check the security setting and your login."
        code == 550 || code == 553 -> "The mail server refused an address: ${text.trim().lines().last()}"
        else -> "Mail server error at $step ($code): ${text.trim().lines().last()}"
    }

    /** Sends one e-mail. Blocking — call from a background thread. */
    fun send(
        cfg: SmtpSettings, to: List<String>, subject: String, text: String,
        html: String? = null, attachments: List<Attachment> = emptyList(), bcc: List<String> = emptyList(),
    ) {
        if (!cfg.configured) throw SmtpException("E-mail sending is not set up yet.")
        val recipients = (to + bcc).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (recipients.isEmpty()) throw SmtpException("No e-mail address to send to.")
        val raw = try {
            Socket().apply { connect(InetSocketAddress(cfg.host.trim(), cfg.port), 20_000); soTimeout = 30_000 }
        } catch (e: Exception) { throw SmtpException("Couldn't reach ${cfg.host}:${cfg.port}. Check the server, port and your internet.") }
        val ssl = SSLSocketFactory.getDefault() as SSLSocketFactory
        val conn = Conn(if (cfg.security == "ssl") (ssl.createSocket(raw, cfg.host.trim(), cfg.port, true) as SSLSocket).apply { startHandshake() } else raw)
        try {
            conn.read().let { (c, t) -> if (c != 220) throw SmtpException(explain(c, t, "greeting")) }
            var ehlo = conn.cmd("EHLO ledgerly.app", 250)
            if (cfg.security == "starttls") {
                if (!ehlo.contains("STARTTLS", true)) throw SmtpException("This server doesn't offer STARTTLS on port ${cfg.port}. Try SSL on port 465.")
                conn.cmd("STARTTLS", 220)
                conn.reset((ssl.createSocket(conn.socket, cfg.host.trim(), cfg.port, true) as SSLSocket).apply { startHandshake() })
                ehlo = conn.cmd("EHLO ledgerly.app", 250)
            }
            if (cfg.user.isNotBlank()) {
                val authLine = ehlo.lines().firstOrNull { it.contains("AUTH", true) } ?: ""
                if (authLine.contains("PLAIN", true) || !authLine.contains("LOGIN", true)) {
                    val token = Base64.getEncoder().encodeToString("\u0000${cfg.user}\u0000${cfg.password}".toByteArray(StandardCharsets.UTF_8))
                    conn.cmd("AUTH PLAIN $token", 235, hide = true)
                } else {
                    conn.cmd("AUTH LOGIN", 334)
                    conn.cmd(b64(cfg.user), 334, hide = true)
                    conn.cmd(b64(cfg.password), 235, hide = true)
                }
            }
            val from = cfg.fromEmail.ifBlank { cfg.user }
            conn.cmd("MAIL FROM:<$from>", 250)
            recipients.forEach { conn.cmd("RCPT TO:<$it>", 250, 251) }
            conn.cmd("DATA", 354)
            val msg = message(cfg, from, to, subject, text, html, attachments)
            // Dot-stuffing.
            val body = msg.split("\r\n").joinToString("\r\n") { if (it.startsWith(".")) ".$it" else it }
            conn.out.write((body + "\r\n.\r\n").toByteArray(StandardCharsets.UTF_8)); conn.out.flush()
            conn.read().let { (c, t) -> if (c != 250) throw SmtpException(explain(c, t, "DATA")) }
            runCatching { conn.cmd("QUIT") }
        } catch (e: SmtpException) { throw e
        } catch (e: javax.net.ssl.SSLException) { throw SmtpException("Secure connection failed. Check the security setting (SSL for port 465, STARTTLS for 587).")
        } catch (e: java.net.SocketTimeoutException) { throw SmtpException("The mail server stopped answering. Check the port and security setting.")
        } catch (e: Exception) { throw SmtpException("Sending failed: ${e.message ?: e.javaClass.simpleName}")
        } finally { runCatching { conn.socket.close() }; runCatching { raw.close() } }
    }

    private fun wrap64(b: ByteArray) = Base64.getMimeEncoder(76, "\r\n".toByteArray()).encodeToString(b)

    private fun message(cfg: SmtpSettings, from: String, to: List<String>, subject: String, text: String, html: String?, att: List<Attachment>): String {
        val mixed = "mix_" + UUID.randomUUID().toString().replace("-", "")
        val alt = "alt_" + UUID.randomUUID().toString().replace("-", "")
        val domain = from.substringAfter('@', "ledgerly.app")
        val sb = StringBuilder()
        fun l(s: String = "") { sb.append(s).append("\r\n") }
        l("From: ${addr(cfg.fromName, from)}")
        l("To: ${to.joinToString(", ") { "<${it.trim()}>" }}")
        l("Subject: ${header(subject)}")
        l("Date: ${ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)}")
        l("Message-ID: <${UUID.randomUUID()}@$domain>")
        l("MIME-Version: 1.0")
        l("X-Mailer: Ledgerly")
        l("Content-Type: multipart/mixed; boundary=\"$mixed\"")
        l()
        l("--$mixed")
        l("Content-Type: multipart/alternative; boundary=\"$alt\"")
        l()
        l("--$alt")
        l("Content-Type: text/plain; charset=UTF-8")
        l("Content-Transfer-Encoding: base64")
        l()
        l(wrap64(text.replace("\r\n", "\n").replace("\n", "\r\n").toByteArray(StandardCharsets.UTF_8)))
        if (html != null) {
            l("--$alt")
            l("Content-Type: text/html; charset=UTF-8")
            l("Content-Transfer-Encoding: base64")
            l()
            l(wrap64(html.toByteArray(StandardCharsets.UTF_8)))
        }
        l("--$alt--")
        att.forEach { a ->
            l("--$mixed")
            l("Content-Type: ${a.mime}; name=\"${header(a.name)}\"")
            l("Content-Transfer-Encoding: base64")
            l("Content-Disposition: attachment; filename=\"${header(a.name)}\"")
            l()
            l(wrap64(a.bytes))
        }
        l("--$mixed--")
        return sb.toString()
    }

    /** Plain text → simple HTML, with an optional invisible "seen" picture. */
    fun html(text: String, trackUrl: String?): String {
        val esc = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
        val px = if (trackUrl != null) """<img src="$trackUrl" width="1" height="1" alt="" style="display:block;border:0;width:1px;height:1px">""" else ""
        return """<!DOCTYPE html><html><body style="font-family:Arial,Helvetica,sans-serif;font-size:14px;color:#1a1a1a;line-height:1.5">$esc$px</body></html>"""
    }

    /** Well-known settings, so most people only need to type e-mail + password. */
    fun guess(email: String): SmtpSettings? {
        val d = email.substringAfter('@', "").lowercase()
        val (host, port, sec) = when {
            d == "gmail.com" || d == "googlemail.com" -> Triple("smtp.gmail.com", 587, "starttls")
            d in setOf("outlook.com", "hotmail.com", "live.com", "msn.com") -> Triple("smtp-mail.outlook.com", 587, "starttls")
            d in setOf("yahoo.com", "yahoo.dk") -> Triple("smtp.mail.yahoo.com", 465, "ssl")
            d in setOf("icloud.com", "me.com", "mac.com") -> Triple("smtp.mail.me.com", 587, "starttls")
            d in setOf("olivant.fo", "post.olivant.fo") -> Triple("smtp.olivant.fo", 587, "starttls")
            d == "simnet.fo" || d == "kallnet.fo" -> Triple("smtp.$d", 587, "starttls")
            d.isBlank() -> return null
            else -> Triple("smtp.$d", 587, "starttls")
        }
        return SmtpSettings(host = host, port = port, security = sec, user = email, fromEmail = email)
    }
}
