package com.dronedirector.ledgerly.core

import java.io.File

/**
 * Sends documents and reminders by e-mail straight from Ledgerly (through your own mail
 * account) and keeps track of what was sent and whether the customer has opened it.
 */
object Mailer {
    fun newToken(): String = java.util.UUID.randomUUID().toString().replace("-", "") + java.util.UUID.randomUUID().toString().replace("-", "").take(8)

    /**
     * Sends [d] with [pdf] attached. [reminder] uses the reminder text. Returns the updated document.
     * Blocking — call from a background thread.
     */
    fun sendDoc(
        st: Store, d: Doc, pdf: File, to: String, subject: String, body: String,
        reminder: Boolean = false, auto: Boolean = false, extra: List<Smtp.Attachment> = emptyList(),
    ): Doc {
        val c = st.company
        val token = if (c.emailTracking) newToken() else ""
        val html = Smtp.html(body, if (token.isNotBlank()) Cloud().trackUrl(token) else null)
        Smtp.send(
            c.smtp, to.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }, subject, body, html,
            listOf(Smtp.Attachment(pdf.name, "application/pdf", pdf.readBytes())) + extra,
            bcc = if (c.smtp.bccSelf) listOf(c.smtp.fromEmail) else emptyList(),
        )
        return st.logSent(d, SentMail(to = to, kind = if (reminder) "reminder" else "document", token = token, auto = auto))
    }

    fun subject(st: Store, d: Doc, reminder: Boolean): String {
        val cu = st.customer(d.customerId)
        return fillTemplate(if (reminder) st.company.reminderSubject else st.company.emailSubject, d, st.company, cu)
    }

    fun body(st: Store, d: Doc, reminder: Boolean): String {
        val cu = st.customer(d.customerId)
        val pay = if (d.type == DocType.INVOICE && d.balance > 0.005) PayOptions.emailText(st.company, d.balance, d.currency, d.number) else ""
        return fillTemplate(if (reminder) st.company.reminderBody else st.company.emailBody, d, st.company, cu) + pay
    }

    /** Fetches "seen" status for recent e-mails. Returns how many became seen. */
    fun refreshSeen(st: Store): Int {
        val tokens = st.unseenTokens()
        if (tokens.isEmpty()) return 0
        val opens = runCatching { Cloud().opens(tokens) }.getOrNull() ?: return 0
        return st.markOpened(opens)
    }

    /**
     * Sends automatic reminders that are due (with fee / interest when switched on).
     * [pdfFor] makes the PDF for a document. Returns the numbers that were sent.
     */
    fun runAutoReminders(st: Store, pdfFor: (Doc) -> File): List<String> {
        val sent = mutableListOf<String>()
        for (d0 in st.dueForAutoReminder()) {
            runCatching {
                var d = d0
                if (st.company.autoAddFee) {
                    d = st.addReminderFee(d)
                    d = st.addLateInterest(d)
                }
                val cu = st.customer(d.customerId) ?: return@runCatching
                sendDoc(st, d, pdfFor(d), cu.email, subject(st, d, true), body(st, d, true), reminder = true, auto = true)
                sent += d.number
            }
        }
        return sent
    }

    /** Sends a short test e-mail to yourself. */
    fun test(cfg: SmtpSettings) {
        Smtp.send(cfg, listOf(cfg.fromEmail), "Ledgerly test e-mail",
            "It works! Ledgerly can now send invoices and reminders from ${cfg.fromEmail}.")
    }
}
