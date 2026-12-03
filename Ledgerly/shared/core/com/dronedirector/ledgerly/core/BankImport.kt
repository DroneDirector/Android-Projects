package com.dronedirector.ledgerly.core

import java.nio.charset.Charset
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Reads a bank statement (CSV from any Faroese / Danish / Nordic net bank, or ISO 20022
 * CAMT.053 XML) and matches the lines to unpaid invoices, payment links and supplier bills.
 */
object BankImport {
    data class Tx(val date: Long, val amount: Double, val text: String) {
        val key: String get() = "$date|${"%.2f".format(java.util.Locale.US, amount)}|${text.take(40)}"
    }

    sealed class Match(val label: String, val score: Int) {
        class Invoice(val doc: Doc, label: String, score: Int) : Match(label, score)
        class Link(val link: PaymentLink, label: String, score: Int) : Match(label, score)
        class Bill(val expense: Expense, label: String, score: Int) : Match(label, score)
    }

    data class Row(val tx: Tx, val match: Match?, val alreadyDone: Boolean)

    // ---------------- reading ----------------

    fun parse(bytes: ByteArray): List<Tx> {
        val text = decode(bytes).removePrefix("﻿")
        return if (text.contains("<Ntry", true) || text.trimStart().startsWith("<?xml")) camt(text) else csv(text)
    }

    private fun decode(b: ByteArray): String {
        val utf = runCatching {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString()
        }.getOrNull()
        return utf ?: String(b, Charset.forName("windows-1252"))
    }

    private val dateFormats = listOf("dd-MM-yyyy", "dd.MM.yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "yyyy/MM/dd", "dd-MM-yy", "dd.MM.yy", "dd/MM/yy", "yyyyMMdd", "d.M.yyyy", "d-M-yyyy", "d/M/yyyy")
        .map { DateTimeFormatter.ofPattern(it) }

    fun date(s0: String): Long? {
        val s = s0.trim().trim('"').take(10).trim()
        if (s.length < 6) return null
        for (f in dateFormats) runCatching { return LocalDate.parse(s, f).toEpochDay() }
        return null
    }

    /** "1.234,56" · "-1 234,56" · "1,234.56" · "1234.56" · "−50,00" · "50,00-" */
    fun number(s0: String): Double? {
        var s = s0.trim().trim('"').replace('−', '-').replace(" ", "").replace(" ", "")
            .replace(Regex("(?i)(dkk|kr\\.?|eur|€|nok|sek|isk|usd|gbp)"), "")
        if (s.isBlank()) return null
        var neg = false
        if (s.endsWith("-")) { neg = true; s = s.dropLast(1) }
        if (s.startsWith("(") && s.endsWith(")")) { neg = true; s = s.drop(1).dropLast(1) }
        if (s.startsWith("-")) { neg = true; s = s.drop(1) } else if (s.startsWith("+")) s = s.drop(1)
        if (!Regex("^[0-9.,']+$").matches(s)) return null
        val lastComma = s.lastIndexOf(','); val lastDot = s.lastIndexOf('.')
        val norm = when {
            lastComma > lastDot -> s.replace(".", "").replace("'", "").replace(',', '.')
            lastDot > lastComma -> {
                // "1.234" with three decimals and no comma = Danish thousands
                if (lastComma < 0 && s.count { it == '.' } == 1 && s.length - lastDot - 1 == 3) s.replace(".", "")
                else s.replace(",", "").replace("'", "")
            }
            else -> s.replace("'", "")
        }
        val v = norm.toDoubleOrNull() ?: return null
        return if (neg) -v else v
    }

    private fun splitLine(line: String, sep: Char): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder(); var q = false; var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && q && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                ch == '"' -> q = !q
                ch == sep && !q -> { out += cur.toString().trim(); cur.clear() }
                else -> cur.append(ch)
            }
            i++
        }
        out += cur.toString().trim()
        return out
    }

    private val dateWords = listOf("dato", "date", "dagfesting", "bogført", "bogf", "rentedato", "valør", "valor", "booking", "posteret", "bokført", "datum")
    private val amountWords = listOf("beløb", "belob", "beløp", "upphædd", "upphaedd", "amount", "belopp", "betrag", "summa")
    private val inWords = listOf("indbetaling", "ind", "inn", "credit", "kredit", "indsat")
    private val outWords = listOf("udbetaling", "ud", "út", "debit", "debet", "hævet")
    private val textWords = listOf("tekst", "text", "tekstur", "beskrivelse", "description", "posteringstekst", "navn", "modtager", "afsender", "meddelelse", "reference", "besked", "frágreiðing", "skýring")
    private val skipWords = listOf("saldo", "balance", "rentedato", "valør")

    private fun csv(text: String): List<Tx> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sample = lines.take(10)
        val sep = listOf(';', '\t', ',', '|').maxByOrNull { c -> sample.sumOf { l -> l.count { it == c } } } ?: ';'
        val rows = lines.map { splitLine(it, sep) }
        // Header: a row containing a date word and an amount word, within the first 15 rows.
        val headIdx = rows.take(15).indexOfFirst { r -> r.any { c -> dateWords.any { c.lowercase().contains(it) } } && r.any { c -> amountWords.any { c.lowercase().contains(it) } || inWords.any { c.lowercase() == it } } }
        var dCol = -1; var aCol = -1; var inCol = -1; var outCol = -1; val tCols = mutableListOf<Int>()
        val body: List<List<String>>
        if (headIdx >= 0) {
            val h = rows[headIdx].map { it.lowercase().trim('"') }
            dCol = h.indexOfFirst { c -> dateWords.any { c.contains(it) } && !c.contains("rente") && !c.contains("valør") }.let { if (it < 0) h.indexOfFirst { c -> dateWords.any { c.contains(it) } } else it }
            aCol = h.indexOfFirst { c -> amountWords.any { c.contains(it) } && skipWords.none { c.contains(it) } }
            inCol = h.indexOfFirst { c -> inWords.any { c == it || c.startsWith("$it ") } }
            outCol = h.indexOfFirst { c -> outWords.any { c == it || c.startsWith("$it ") } }
            h.forEachIndexed { i, c -> if (textWords.any { c.contains(it) }) tCols += i }
            body = rows.drop(headIdx + 1)
        } else body = rows
        // Guess from the content when the header didn't tell us.
        val cols = body.maxOfOrNull { it.size } ?: 0
        fun share(col: Int, test: (String) -> Boolean) = body.count { r -> r.getOrNull(col)?.let(test) == true }.toDouble() / body.size.coerceAtLeast(1)
        if (dCol < 0) dCol = (0 until cols).firstOrNull { share(it) { s -> date(s) != null } > 0.6 } ?: -1
        if (aCol < 0 && inCol < 0) {
            val numeric = (0 until cols).filter { it != dCol && share(it) { s -> number(s) != null && s.any { ch -> ch == ',' || ch == '.' } } > 0.6 }
            // The amount column has negative values; the balance column usually comes after it.
            aCol = numeric.firstOrNull { c -> body.any { (number(it.getOrNull(c) ?: "") ?: 0.0) < 0 } } ?: numeric.firstOrNull() ?: -1
        }
        if (tCols.isEmpty()) {
            (0 until cols).filter { it != dCol && it != aCol }.maxByOrNull { c -> body.sumOf { r -> r.getOrNull(c)?.takeIf { number(it) == null && date(it) == null }?.length ?: 0 } }?.let { tCols += it }
        }
        if (dCol < 0 || (aCol < 0 && inCol < 0)) return emptyList()
        return body.mapNotNull { r ->
            val d = date(r.getOrNull(dCol) ?: "") ?: return@mapNotNull null
            val amt = if (aCol >= 0) number(r.getOrNull(aCol) ?: "")
            else (number(r.getOrNull(inCol) ?: "") ?: 0.0) - kotlin.math.abs(number(r.getOrNull(outCol) ?: "") ?: 0.0)
            if (amt == null || amt == 0.0) return@mapNotNull null
            val t = tCols.mapNotNull { r.getOrNull(it)?.trim('"')?.takeIf { s -> s.isNotBlank() } }.distinct().joinToString(" · ")
            Tx(d, r2(amt), t)
        }
    }

    private fun tag(block: String, name: String): String? =
        Regex("<(?:\\w+:)?$name(?:\\s[^>]*)?>([\\s\\S]*?)</(?:\\w+:)?$name>").find(block)?.groupValues?.get(1)?.trim()

    private fun camt(xml: String): List<Tx> =
        Regex("<(?:\\w+:)?Ntry>([\\s\\S]*?)</(?:\\w+:)?Ntry>").findAll(xml).mapNotNull { m ->
            val b = m.groupValues[1]
            val amt = tag(b, "Amt")?.replace(Regex("<[^>]+>"), "")?.toDoubleOrNull() ?: return@mapNotNull null
            val credit = tag(b, "CdtDbtInd")?.uppercase() != "DBIT"
            val dateStr = tag(b, "BookgDt")?.let { tag(it, "Dt") ?: tag(it, "DtTm") } ?: tag(b, "ValDt")?.let { tag(it, "Dt") } ?: return@mapNotNull null
            val d = date(dateStr.take(10)) ?: return@mapNotNull null
            val text = listOfNotNull(tag(b, "Nm"), tag(b, "Ustrd"), tag(b, "AddtlNtryInf"), tag(b, "Ref"))
                .map { it.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim() }.filter { it.isNotBlank() }.distinct().joinToString(" · ")
            Tx(d, r2(if (credit) amt else -amt), text)
        }.toList()

    // ---------------- matching ----------------

    private fun words(s: String) = s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }.toSet()
    private fun digits(s: String) = s.filter { it.isDigit() }

    fun match(st: Store, txs: List<Tx>): List<Row> {
        val usedDocs = mutableSetOf<String>(); val usedLinks = mutableSetOf<String>(); val usedBills = mutableSetOf<String>()
        val invoices = st.docs.filter { it.type == DocType.INVOICE && it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED }
        return txs.sortedBy { it.date }.map { tx ->
            val t = tx.text.lowercase(); val tw = words(tx.text); val tDigits = Regex("\\d{3,}").findAll(tx.text).map { it.value }.toSet()
            fun near(a: Double) = kotlin.math.abs(a - tx.amount) < 0.011
            if (tx.amount > 0) {
                // Already recorded? (same amount on the same date on an invoice)
                val done = invoices.any { d -> d.payments.any { p -> p.date == tx.date && kotlin.math.abs(d.toBase(p.amount) - tx.amount) < 0.011 } } ||
                    st.links.any { it.paid && it.paidDate == tx.date && near(it.amount) }
                if (done) return@map Row(tx, null, true)
                val cands = invoices.filter { it.balance > 0.005 && it.id !in usedDocs }.map { d ->
                    var s = 0
                    val num = digits(d.number)
                    if (num.length >= 3 && (num in tDigits || t.contains(d.number.lowercase()))) s += 6
                    if (near(d.toBase(d.balance))) s += 5 else if (near(d.toBase(d.total))) s += 3
                    st.customer(d.customerId)?.name?.let { n -> if (words(n).any { it in tw }) s += 2 }
                    if (tx.date >= d.issueDate) s += 1
                    d to s
                }.filter { it.second >= 5 }
                val best = cands.maxByOrNull { it.second }
                val tie = best != null && cands.count { it.second == best.second } > 1 && best.second < 8
                if (best != null && !tie) {
                    usedDocs += best.first.id
                    val d = best.first
                    return@map Row(tx, Match.Invoice(d, "${d.type.title} ${d.number} · ${st.customer(d.customerId)?.name ?: ""}", best.second), false)
                }
                st.links.filter { !it.paid && it.id !in usedLinks && near(it.amount) }.maxByOrNull { l ->
                    (if (digits(l.number).let { it.isNotBlank() && it in tDigits }) 3 else 0) + (st.customer(l.customerId)?.name?.let { n -> if (words(n).any { it in tw }) 2 else 0 } ?: 0)
                }?.let { l -> usedLinks += l.id; return@map Row(tx, Match.Link(l, "Payment link ${l.number}", 5), false) }
                Row(tx, null, false)
            } else {
                val out = -tx.amount
                val done = st.expenses.any { it.isBill && it.paid && it.paidDate == tx.date && kotlin.math.abs(it.amount - out) < 0.011 }
                if (done) return@map Row(tx, null, true)
                val cands = st.expenses.filter { it.unpaid && it.id !in usedBills && kotlin.math.abs(it.amount - out) < 0.011 }.map { e ->
                    var s = 5
                    if (words(e.vendor).any { it in tw }) s += 2
                    if (e.billNumber.isNotBlank() && digits(e.billNumber).let { it.length >= 3 && it in tDigits }) s += 4
                    e to s
                }
                val best = cands.maxByOrNull { it.second }
                if (best != null && cands.count { it.second == best.second } == 1) {
                    usedBills += best.first.id
                    Row(tx, Match.Bill(best.first, "Bill ${best.first.billNumber.ifBlank { best.first.vendor }} · ${best.first.vendor}", best.second), false)
                } else Row(tx, null, false)
            }
        }
    }

    /** Records the payments for the chosen rows. Returns how many were recorded. */
    fun apply(st: Store, rows: List<Row>): Int {
        var n = 0
        rows.forEach { r ->
            when (val m = r.match) {
                is Match.Invoice -> {
                    val d = st.doc(m.doc.id) ?: return@forEach
                    val amt = r2(r.tx.amount / d.exchangeRate)
                    val nd = d.copy(payments = d.payments + Payment(date = r.tx.date, amount = amt, method = "Bank transfer", note = "Bank import"))
                    st.saveDoc(nd.copy(status = if (nd.balance <= 0.005) DocStatus.PAID else if (nd.status == DocStatus.DRAFT) DocStatus.SENT else nd.status))
                    n++
                }
                is Match.Link -> {
                    st.links.firstOrNull { it.id == m.link.id }?.let { st.saveLink(it.copy(paid = true, paidDate = r.tx.date, method = "Bank transfer")); n++ }
                }
                is Match.Bill -> {
                    st.expenses.firstOrNull { it.id == m.expense.id }?.let { st.saveExpense(it.copy(paid = true, paidDate = r.tx.date, method = "Bank transfer")); n++ }
                }
                null -> {}
            }
        }
        if (n > 0) st.record("Bank import", "Bank", "$n payments matched")
        return n
    }
}
