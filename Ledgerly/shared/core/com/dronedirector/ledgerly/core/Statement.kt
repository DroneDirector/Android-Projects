package com.dronedirector.ledgerly.core

/**
 * A customer statement (account statement): every invoice, credit note and payment for one
 * customer in a period, with a running balance, plus the invoices still open and how late they are.
 */
object Statement {
    data class Entry(val date: Long, val text: String, val debit: Double, val credit: Double, var balance: Double = 0.0, val docId: String = "")
    data class Open(val doc: Doc, val balance: Double, val daysLate: Long)

    data class Result(
        val customer: Customer, val currency: String, val from: Long, val to: Long,
        val opening: Double, val entries: List<Entry>, val closing: Double,
        val open: List<Open>,
        /** Not yet due, 1–30, 31–60, 61–90, over 90 days late. */
        val aging: List<Double>,
        /** Documents in another currency that couldn't be included. */
        val skippedOtherCurrency: Int,
    )

    private fun counts(d: Doc) = d.status != DocStatus.DRAFT && d.status != DocStatus.CANCELLED

    fun build(st: Store, customer: Customer, from: Long, to: Long, asOf: Long = to): Result {
        val cur = customer.currency.ifBlank { st.company.currency }
        val mine = st.docs.filter { it.customerId == customer.id && counts(it) && (it.type == DocType.INVOICE || it.type == DocType.CREDIT_NOTE) }
        val docs = mine.filter { it.currency == cur }
        val skipped = mine.size - docs.size
        val all = mutableListOf<Entry>()
        docs.forEach { d ->
            if (d.type == DocType.INVOICE) {
                all += Entry(d.issueDate, "Invoice ${d.number}" + if (d.reference.isNotBlank()) " · ${d.reference}" else "", d.total, 0.0, docId = d.id)
                d.payments.filter { it.creditNoteId.isBlank() }.forEach { p ->
                    all += Entry(p.date, "Payment ${d.number}" + if (p.method.isNotBlank()) " · ${p.method}" else "", 0.0, p.amount, docId = d.id)
                }
            } else {
                all += Entry(d.issueDate, "Credit note ${d.number}", 0.0, d.total, docId = d.id)
            }
        }
        all.sortWith(compareBy<Entry> { it.date }.thenBy { if (it.debit > 0) 0 else 1 })
        val opening = r2(all.filter { it.date < from }.sumOf { it.debit - it.credit })
        var bal = opening
        val inPeriod = all.filter { it.date in from..to }.map { e -> bal = r2(bal + e.debit - e.credit); e.copy(balance = bal) }
        val open = docs.filter { it.type == DocType.INVOICE && it.issueDate <= to && it.balance > 0.005 }
            .sortedBy { it.dueDate }.map { Open(it, it.balance, maxOf(0L, asOf - it.dueDate)) }
        val aging = MutableList(5) { 0.0 }
        open.forEach { o ->
            val i = when { asOf <= o.doc.dueDate -> 0; o.daysLate <= 30 -> 1; o.daysLate <= 60 -> 2; o.daysLate <= 90 -> 3; else -> 4 }
            aging[i] = r2(aging[i] + o.balance)
        }
        return Result(customer, cur, from, to, opening, inPeriod, bal, open, aging, skipped)
    }

    /** Labels in the customer's document language. */
    fun labels(lang: String): Map<String, String> = when (lang) {
        "da" -> mapOf(
            "title" to "KONTOUDTOG", "period" to "Periode", "date" to "Dato", "text" to "Tekst", "debit" to "Debet", "credit" to "Kredit",
            "balance" to "Saldo", "opening" to "Primosaldo", "closing" to "Skyldigt beløb", "open" to "Åbne fakturaer", "due" to "Forfald",
            "late" to "Dage over", "aging" to "Aldersfordeling", "notdue" to "Ikke forfaldent", "over" to "Over 90 dage", "days" to "dage",
            "Invoice" to "Faktura", "Payment" to "Betaling", "Credit note" to "Kreditnota", "pay" to "Betal venligst til", "nothing" to "Intet udestående — tak!",
            "customer" to "Kunde", "page" to "Side",
        )
        "fo" -> mapOf(
            "title" to "KONTUYVIRLIT", "period" to "Tíðarskeið", "date" to "Dagfesting", "text" to "Tekstur", "debit" to "Debet", "credit" to "Kreditt",
            "balance" to "Saldo", "opening" to "Byrjanarsaldo", "closing" to "Skuldað upphædd", "open" to "Opnar fakturur", "due" to "Gjalddagi",
            "late" to "Dagar yvir", "aging" to "Aldursbýti", "notdue" to "Ikki fallið", "over" to "Yvir 90 dagar", "days" to "dagar",
            "Invoice" to "Faktura", "Payment" to "Gjald", "Credit note" to "Kredittnota", "pay" to "Vinarliga rinda til", "nothing" to "Einki útistandandi — takk!",
            "customer" to "Kundi", "page" to "Síða",
        )
        else -> mapOf(
            "title" to "STATEMENT OF ACCOUNT", "period" to "Period", "date" to "Date", "text" to "Description", "debit" to "Charges", "credit" to "Payments",
            "balance" to "Balance", "opening" to "Opening balance", "closing" to "Amount due", "open" to "Open invoices", "due" to "Due",
            "late" to "Days late", "aging" to "Aging", "notdue" to "Not yet due", "over" to "Over 90 days", "days" to "days",
            "Invoice" to "Invoice", "Payment" to "Payment", "Credit note" to "Credit note", "pay" to "Please pay to", "nothing" to "Nothing outstanding — thank you!",
            "customer" to "Customer", "page" to "Page",
        )
    }

    /** "Invoice 1023" → "Faktura 1023" in the document language. */
    fun localize(text: String, l: Map<String, String>): String =
        listOf("Credit note", "Invoice", "Payment").firstOrNull { text.startsWith(it) }?.let { k -> (l[k] ?: k) + text.removePrefix(k) } ?: text

    fun emailSubject(st: Store, r: Result): String = when (DocLabels.docLang(st.company, r.customer)) {
        "da" -> "Kontoudtog fra ${st.company.name}"
        "fo" -> "Kontuyvirlit frá ${st.company.name}"
        else -> "Statement of account from ${st.company.name}"
    }

    fun emailBody(st: Store, r: Result): String {
        val name = r.customer.contact.ifBlank { r.customer.name }
        val amt = fmtMoney(r.closing, r.currency)
        return when (DocLabels.docLang(st.company, r.customer)) {
            "da" -> "Hej $name,\n\nVedhæftet er dit kontoudtog ${fmtDate(r.from)} – ${fmtDate(r.to)}. Skyldigt beløb: $amt.\n\nVenlig hilsen\n${st.company.name}"
            "fo" -> "Hey $name,\n\nHjálagt er títt kontuyvirlit ${fmtDate(r.from)} – ${fmtDate(r.to)}. Skuldað upphædd: $amt.\n\nVinarliga heilsan\n${st.company.name}"
            else -> "Hello $name,\n\nPlease find attached your statement of account for ${fmtDate(r.from)} – ${fmtDate(r.to)}. Amount due: $amt.\n\nKind regards,\n${st.company.name}"
        } + if (r.closing > 0.005) PayOptions.emailText(st.company, r.closing, r.currency, r.customer.name) else ""
    }
}
