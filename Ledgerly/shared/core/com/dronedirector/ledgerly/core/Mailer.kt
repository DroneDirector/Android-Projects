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
        reminder: Boolean = false, auto: Boolean = false, extra: List<Smtp.Attachment> = emptyList(), kind: String? = null,
    ): Doc {
        val c = st.company
        val token = if (c.emailTracking) newToken() else ""
        val html = Smtp.html(body, if (token.isNotBlank()) Cloud().trackUrl(token) else null)
        Smtp.send(
            c.smtp, to.split(',', ';').map { it.trim() }.filter { it.isNotBlank() }, subject, body, html,
            listOf(Smtp.Attachment(pdf.name, "application/pdf", pdf.readBytes())) + extra,
            bcc = if (c.smtp.bccSelf) listOf(c.smtp.fromEmail) else emptyList(),
        )
        return st.logSent(d, SentMail(to = to, kind = kind ?: if (reminder) "reminder" else "document", token = token, auto = auto))
    }

    /** 1 = first reminder, 2 = second, … ; final = the last one the automatic reminders will send. */
    private fun stage(st: Store, d: Doc): Pair<Int, Boolean> {
        val n = d.reminderCount + 1
        return n to (n >= 2 && n >= st.company.autoMaxCount)
    }

    fun subject(st: Store, d: Doc, reminder: Boolean): String {
        val cu = st.customer(d.customerId)
        val base = fillTemplate(if (reminder) st.company.reminderSubject else st.company.emailSubject, d, st.company, cu)
        if (!reminder || !st.company.autoEscalate) return base
        val (n, final) = stage(st, d)
        val lg = DocLabels.docLang(st.company, st.customer(d.customerId)); val dk = lg == "da"; val fo = lg == "fo"
        val tag = when {
            final -> if (fo) "Seinasta áminning" else if (dk) "Sidste påmindelse" else "Final notice"
            n == 2 -> if (fo) "2. áminning" else if (dk) "2. påmindelse" else "2nd reminder"
            n >= 3 -> if (fo) "$n. áminning" else if (dk) "$n. påmindelse" else "Reminder no. $n"
            else -> return base
        }
        return "$tag — " + base.substringAfter(": ", base)
    }

    private fun escalation(st: Store, d: Doc): String {
        if (!st.company.autoEscalate) return ""
        val (n, final) = stage(st, d)
        val lg = DocLabels.docLang(st.company, st.customer(d.customerId)); val dk = lg == "da"; val fo = lg == "fo"
        return when {
            final -> "\n\n" + if (fo) "Hetta er seinasta áminning. Um upphæddin ikki er goldin innan 8 dagar, verður málið latið víðari til inkasso."
                else if (dk) "Dette er sidste påmindelse. Er beløbet ikke betalt inden 8 dage, overgives sagen til inkasso."
                else "This is our final notice. If the amount is not paid within 8 days, the matter will be passed on for collection."
            n >= 2 -> "\n\n" + if (fo) "Vit hava enn ikki móttikið gjaldið og biðja teg rinda beinanvegin."
                else if (dk) "Vi har endnu ikke modtaget betalingen og beder dig betale hurtigst muligt."
                else "We have still not received payment and ask you to pay as soon as possible."
            else -> ""
        }
    }

    /** The friendly "payment due soon" note. */
    fun noticeSubject(st: Store, d: Doc): String {
        val l = DocLabels.docLang(st.company, st.customer(d.customerId))
        return if (l.startsWith("fo")) "Gjaldið nærkast: ${d.type.title.lowercase()} ${d.number} frá ${st.company.name}"
        else if (l.startsWith("da")) "Snart forfald: faktura ${d.number} fra ${st.company.name}"
        else "Payment due soon: ${d.type.title.lowercase()} ${d.number} from ${st.company.name}"
    }

    fun noticeBody(st: Store, d: Doc): String {
        val cu = st.customer(d.customerId)
        val name = cu?.contact?.ifBlank { null } ?: cu?.name ?: ""
        val l = DocLabels.docLang(st.company, st.customer(d.customerId))
        val txt = if (l.startsWith("fo")) "Hey $name,\n\nBert ein vinarlig áminning um, at faktura ${d.number} á ${fmtMoney(d.balance, d.currency)} fellur til gjaldingar ${fmtDate(d.dueDate)}.\n\nVinarliga heilsan\n${st.company.name}"
        else if (l.startsWith("da")) "Hej $name,\n\nBare en venlig påmindelse om, at faktura ${d.number} på ${fmtMoney(d.balance, d.currency)} forfalder ${fmtDate(d.dueDate)}.\n\nVenlig hilsen\n${st.company.name}"
        else "Hello $name,\n\nJust a friendly note that invoice ${d.number} of ${fmtMoney(d.balance, d.currency)} is due on ${fmtDate(d.dueDate)}.\n\nKind regards,\n${st.company.name}"
        return txt + PayOptions.emailText(st.company, d.balance, d.currency, d.number)
    }

    fun body(st: Store, d: Doc, reminder: Boolean): String {
        val cu = st.customer(d.customerId)
        val pay = if (d.type == DocType.INVOICE && d.balance > 0.005) PayOptions.emailText(st.company, d.balance, d.currency, d.number) else ""
        val esc = if (reminder) escalation(st, d) else ""
        val main = fillTemplate(if (reminder) st.company.reminderBody else st.company.emailBody, d, st.company, cu)
        val withEsc = if (esc.isBlank()) main else main.substringBeforeLast("\n\n", main).let { head -> if (head == main) main + esc else head + esc + "\n\n" + main.substringAfterLast("\n\n") }
        return withEsc + pay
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
        for (d in st.dueForNotice()) runCatching {
            val cu = st.customer(d.customerId) ?: return@runCatching
            sendDoc(st, d, pdfFor(d), cu.email, noticeSubject(st, d), noticeBody(st, d), auto = true, kind = "notice")
            sent += d.number
        }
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
