package com.dronedirector.ledgerly.core

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Bookkeeping reports, calculated from the documents and expenses (plain Kotlin — shared with the PC version).
 *
 * Basis: invoices count on their invoice date (accrual basis, the usual basis for MVG returns);
 * credit notes reduce sales; drafts and cancelled invoices are left out. Expenses count on
 * their date with the MVG entered on them as input tax.
 */
object Reports {
    data class Period(val from: Long, val to: Long, val label: String) {
        fun contains(day: Long) = day in from..to
    }

    enum class PeriodKind(val label: String) {
        MONTH("This month"), LAST_MONTH("Last month"), MVG("MVG period"), LAST_MVG("Last MVG period"),
        QUARTER("This quarter"), YEAR("This year"), LAST_YEAR("Last year"), CUSTOM("Custom"),
    }

    private fun monthName(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

    /** [months] = length of one MVG period (2 in the Faroe Islands by default). */
    fun period(kind: PeriodKind, today: LocalDate = LocalDate.now(), months: Int = 2, from: Long = 0, to: Long = 0): Period {
        fun span(start: LocalDate, len: Int, label: String) = Period(start.toEpochDay(), start.plusMonths(len.toLong()).minusDays(1).toEpochDay(), label)
        fun mvgStart(d: LocalDate) = d.withMonth(((d.monthValue - 1) / months) * months + 1).withDayOfMonth(1)
        fun rangeLabel(s: LocalDate, len: Int): String {
            val e = s.plusMonths(len.toLong() - 1)
            return if (len == 1) "${monthName(s)} ${s.year}" else "${monthName(s)}–${monthName(e)} ${e.year}"
        }
        return when (kind) {
            PeriodKind.MONTH -> today.withDayOfMonth(1).let { span(it, 1, rangeLabel(it, 1)) }
            PeriodKind.LAST_MONTH -> today.withDayOfMonth(1).minusMonths(1).let { span(it, 1, rangeLabel(it, 1)) }
            PeriodKind.MVG -> mvgStart(today).let { span(it, months, rangeLabel(it, months)) }
            PeriodKind.LAST_MVG -> mvgStart(today).minusMonths(months.toLong()).let { span(it, months, rangeLabel(it, months)) }
            PeriodKind.QUARTER -> today.withMonth(((today.monthValue - 1) / 3) * 3 + 1).withDayOfMonth(1)
                .let { span(it, 3, "Q${(it.monthValue - 1) / 3 + 1} ${it.year}") }
            PeriodKind.YEAR -> LocalDate.of(today.year, 1, 1).let { span(it, 12, "${it.year}") }
            PeriodKind.LAST_YEAR -> LocalDate.of(today.year - 1, 1, 1).let { span(it, 12, "${it.year}") }
            PeriodKind.CUSTOM -> Period(from, maxOf(from, to), "${fmtDate(from)} – ${fmtDate(to)}")
        }
    }

    private fun counted(d: Doc) = d.status != DocStatus.DRAFT && d.status != DocStatus.CANCELLED &&
        (d.type.isSale || d.type == DocType.CREDIT_NOTE)
    private fun sign(d: Doc) = if (d.type == DocType.CREDIT_NOTE) -1.0 else 1.0

    // ---------------- MVG / VAT ----------------

    data class VatLine(val rate: Double, val base: Double, val tax: Double)

    data class Vat(
        val sales: List<VatLine>, val salesBase: Double, val outputTax: Double,
        val purchasesBase: Double, val inputTax: Double, val expenseCount: Int, val invoiceCount: Int,
    ) {
        /** Positive = to pay; negative = to get back. */
        val payable: Double get() = r2(outputTax - inputTax)
    }

    fun vat(st: Store, p: Period): Vat {
        val docs = st.docs.filter { counted(it) && p.contains(it.issueDate) }
        val byRate = mutableMapOf<Double, Pair<Double, Double>>()
        docs.forEach { d ->
            val f = (1 - d.discountPct / 100.0) * sign(d) * d.exchangeRate
            d.items.groupBy { it.taxRate }.forEach { (rate, list) ->
                val base = list.sumOf { it.net } * f
                val cur = byRate[rate] ?: (0.0 to 0.0)
                byRate[rate] = (cur.first + base) to (cur.second + base * rate / 100.0)
            }
        }
        val lines = byRate.map { (rate, v) -> VatLine(rate, r2(v.first), r2(v.second)) }.sortedByDescending { it.rate }
        val exp = st.expenses.filter { p.contains(it.date) }
        return Vat(
            lines, r2(lines.sumOf { it.base }), r2(lines.sumOf { it.tax }),
            r2(exp.sumOf { it.net }), r2(exp.sumOf { it.taxAmount }), exp.size, docs.size,
        )
    }

    // ---------------- profit & loss ----------------

    data class Pnl(
        val sales: Double, val credits: Double, val expensesByCategory: List<Pair<String, Double>>,
        val received: Double, val paidOut: Double,
    ) {
        val revenue: Double get() = r2(sales - credits)
        val expenses: Double get() = r2(expensesByCategory.sumOf { it.second })
        val result: Double get() = r2(revenue - expenses)
        val margin: Double get() = if (revenue > 0) result / revenue * 100 else 0.0
    }

    /** All amounts excl. MVG, except [received] / [paidOut] (cash actually in and out, incl. MVG). */
    fun pnl(st: Store, p: Period): Pnl {
        val docs = st.docs.filter { counted(it) && p.contains(it.issueDate) }
        val sales = docs.filter { it.type.isSale }.sumOf { it.toBase(it.net) }
        val credits = docs.filter { it.type == DocType.CREDIT_NOTE }.sumOf { it.toBase(it.net) }
        val exp = st.expenses.filter { p.contains(it.date) }
        val km = st.trips.filter { p.contains(it.date) }.sumOf { it.amount }
        val byCat = (exp.groupBy { it.category }.map { (c, l) -> c to r2(l.sumOf { it.net }) } +
            (if (km > 0) listOf("Mileage" to r2(km)) else emptyList())).sortedByDescending { it.second }
        val received = st.docs.filter { it.type.isSale }
            .flatMap { d -> d.payments.filter { it.creditNoteId.isBlank() }.map { it.date to d.toBase(it.amount) } }.filter { p.contains(it.first) }.sumOf { it.second }
        val paidOut = st.expenses.filter { e -> if (e.isBill) e.paid && p.contains(e.paidDate ?: e.date) else p.contains(e.date) }.sumOf { it.amount }
        return Pnl(r2(sales), r2(credits), byCat, r2(received), r2(paidOut))
    }

    /** Result per month inside the period (for the chart). */
    fun monthly(st: Store, p: Period): List<Triple<String, Double, Double>> {
        val out = mutableListOf<Triple<String, Double, Double>>()
        var m = LocalDate.ofEpochDay(p.from).withDayOfMonth(1)
        val end = LocalDate.ofEpochDay(p.to)
        while (!m.isAfter(end) && out.size < 24) {
            val mp = Period(maxOf(m.toEpochDay(), p.from), minOf(m.plusMonths(1).minusDays(1).toEpochDay(), p.to), "")
            val r = pnl(st, mp)
            out += Triple(m.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), r.revenue, r.expenses)
            m = m.plusMonths(1)
        }
        return out
    }

    // ---------------- unpaid invoices (aging) ----------------

    data class AgingRow(val customer: String, val buckets: DoubleArray, val count: Int) {
        val total: Double get() = r2(buckets.sum())
    }

    val agingLabels = listOf("Not due yet", "1–30 days", "31–60 days", "61–90 days", "Over 90 days")

    fun aging(st: Store, now: Long = today()): List<AgingRow> {
        val open = st.docs.filter { it.type == DocType.INVOICE && it.status == DocStatus.SENT && it.balance > 0.005 }
        return open.groupBy { it.customerId }.map { (cid, list) ->
            val b = DoubleArray(5)
            list.forEach { d ->
                val late = now - d.dueDate
                val i = when { late <= 0 -> 0; late <= 30 -> 1; late <= 60 -> 2; late <= 90 -> 3; else -> 4 }
                b[i] += d.toBase(d.balance)
            }
            AgingRow(st.customer(cid)?.name ?: "No customer", b, list.size)
        }.sortedByDescending { it.total }
    }

    // ---------------- sales by customer ----------------

    fun byCustomer(st: Store, p: Period): List<Pair<String, Double>> =
        st.docs.filter { counted(it) && p.contains(it.issueDate) }
            .groupBy { it.customerId }
            .map { (cid, l) -> (st.customer(cid)?.name ?: "No customer") to r2(l.sumOf { it.toBase(it.net) * sign(it) }) }
            .sortedByDescending { it.second }

    // ---------------- cash-flow forecast ----------------

    data class Week(val start: Long, val inflow: Double, val outflow: Double, val balance: Double, val items: List<Pair<String, Double>>)

    /**
     * Expected money in and out per week for the next [weeks] weeks: open invoices by due date,
     * recurring invoices on their schedule, and unpaid supplier bills by due date. Anything
     * already overdue is placed in the first week. Starts from the bank balance you entered.
     */
    fun cashFlow(st: Store, weeks: Int = 13, now: Long = today()): List<Week> {
        val end = now + weeks * 7L
        val events = mutableListOf<Triple<Long, Double, String>>() // day, amount (+in / −out), label
        st.docs.filter { it.type == DocType.INVOICE && it.status == DocStatus.SENT && it.balance > 0.005 }
            .forEach { events += Triple(maxOf(now, it.dueDate), it.toBase(it.balance), "${it.number} · ${st.customer(it.customerId)?.name ?: ""}") }
        st.recurring.filter { it.active }.forEach { r ->
            var d = r.nextDate
            val total = r.items.groupBy { it.taxRate }.entries.sumOf { (rate, l) -> l.sumOf { it.net } * (1 - r.discountPct / 100.0) * (1 + rate / 100.0) }
            var guard = 0
            while (d <= end && guard++ < 60) {
                if (r.endDate != null && d > r.endDate) break
                if (d >= now) events += Triple(d + r.paymentTermsDays, r2(total), "Recurring · ${st.customer(r.customerId)?.name ?: r.name}")
                d = r.frequency.next(d)
            }
        }
        st.expenses.filter { it.unpaid }.forEach { events += Triple(maxOf(now, it.dueDate), -it.amount, "Bill · ${it.vendor} ${it.billNumber}".trim()) }
        var bal = st.company.bankBalance
        return (0 until weeks).map { w ->
            val s0 = now + w * 7L
            val inWeek = events.filter { it.first >= s0 && it.first < s0 + 7 }
            val inn = inWeek.filter { it.second > 0 }.sumOf { it.second }
            val out = -inWeek.filter { it.second < 0 }.sumOf { it.second }
            bal += inn - out
            Week(s0, r2(inn), r2(out), r2(bal), inWeek.map { it.third to it.second })
        }
    }

    // ---------------- CSV ----------------

    fun csv(st: Store, p: Period): String = buildString {
        val cur = st.company.currency
        fun n(v: Double) = String.format(Locale.US, "%.2f", v)
        val v = vat(st, p); val r = pnl(st, p)
        appendLine("Ledgerly report;${st.company.name};${p.label};${fmtDate(p.from)};${fmtDate(p.to)};$cur")
        appendLine()
        appendLine("${st.company.taxName} return")
        appendLine("Rate;Sales excl. tax;Output tax")
        v.sales.forEach { appendLine("${n(it.rate)}%;${n(it.base)};${n(it.tax)}") }
        appendLine("Total;${n(v.salesBase)};${n(v.outputTax)}")
        appendLine("Purchases excl. tax;${n(v.purchasesBase)}")
        appendLine("Input tax;${n(v.inputTax)}")
        appendLine("To pay (negative = refund);${n(v.payable)}")
        appendLine()
        appendLine("Profit and loss (excl. tax)")
        appendLine("Sales;${n(r.sales)}")
        appendLine("Credit notes;${n(-r.credits)}")
        appendLine("Revenue;${n(r.revenue)}")
        r.expensesByCategory.forEach { appendLine("${it.first};${n(-it.second)}") }
        appendLine("Expenses total;${n(-r.expenses)}")
        appendLine("Result;${n(r.result)}")
        appendLine()
        appendLine("Unpaid invoices;" + agingLabels.joinToString(";") + ";Total")
        aging(st).forEach { a -> appendLine(a.customer.replace(";", ",") + ";" + a.buckets.joinToString(";") { n(it) } + ";" + n(a.total)) }
        appendLine()
        appendLine("Mileage;Date;From;To;Purpose;km;Rate;Amount")
        st.trips.filter { p.contains(it.date) }.sortedBy { it.date }.forEach { t ->
            appendLine(";${fmtDate(t.date)};${t.from.replace(";", ",")};${t.to.replace(";", ",")};${t.purpose.replace(";", ",")};${n(t.distance)};${n(t.rate)};${n(t.amount)}")
        }
    }
}
