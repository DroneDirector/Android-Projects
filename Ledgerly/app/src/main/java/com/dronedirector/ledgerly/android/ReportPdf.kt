package com.dronedirector.ledgerly.android

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.dronedirector.ledgerly.core.Reports
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.today
import java.io.File

/** A4 bookkeeping report (MVG return, profit & loss, unpaid invoices, sales by customer) — white, ink-friendly. */
object ReportPdf {
    private const val W = 595f
    private const val H = 842f
    private const val M = 42f

    fun write(context: Context, st: Store, p: Reports.Period): File {
        val co = st.company
        val cur = co.currency
        val accent = co.accent.toInt()
        val ink = Color.rgb(28, 30, 34)
        val muted = Color.rgb(110, 116, 125)
        val rule = Color.rgb(214, 219, 225)
        val pdf = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        fun paint(size: Float, color: Int = ink, bold: Boolean = false, right: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
        }
        fun c() = page!!.canvas
        fun line(yy: Float, color: Int = rule, w: Float = 0.6f) = c().drawLine(M, yy, W - M, yy, Paint().apply { this.color = color; strokeWidth = w })

        fun finishPage() {
            page?.let { pg ->
                pg.canvas.drawText("${co.name} · ${p.label}", M, H - 30f, paint(7.5f, muted))
                pg.canvas.drawText("Page $pageNo", W - M, H - 30f, paint(7.5f, muted, right = true))
                pdf.finishPage(pg)
            }
            page = null
        }
        fun newPage() {
            finishPage()
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
            c().drawColor(Color.WHITE)
            y = M + 10f
        }
        fun ensure(h: Float) { if (y + h > H - 60f) newPage() }

        fun section(title: String) {
            ensure(50f)
            y += 14f
            c().drawText(title.uppercase(), M, y, paint(9f, accent, true).apply { letterSpacing = 0.12f })
            y += 6f
            line(y, accent, 0.9f)
            y += 16f
        }
        fun row(label: String, value: String, bold: Boolean = false, indent: Float = 0f) {
            ensure(16f)
            c().drawText(label, M + indent, y, paint(if (bold) 10.5f else 9.5f, if (bold) ink else ink, bold))
            c().drawText(value, W - M, y, paint(if (bold) 10.5f else 9.5f, ink, bold, right = true))
            y += 15f
        }
        fun money(v: Double) = "${fmtNum(v)} $cur"

        newPage()
        // Header
        val logo = st.logoFile()?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        var top = y
        if (logo != null) {
            val s = minOf(130f / logo.width, 50f / logo.height)
            c().drawBitmap(logo, null, RectF(M, top, M + logo.width * s, top + logo.height * s), Paint(Paint.FILTER_BITMAP_FLAG))
            top += logo.height * s + 8f
        } else {
            c().drawText(co.name, M, top + 16f, paint(15f, ink, true)); top += 26f
        }
        c().drawText("BOOKKEEPING REPORT", W - M, y + 16f, paint(18f, accent, true, right = true))
        c().drawText(p.label, W - M, y + 34f, paint(10f, muted, right = true))
        c().drawText("${fmtDate(p.from)} – ${fmtDate(p.to)}", W - M, y + 48f, paint(9f, muted, right = true))
        y = maxOf(top, y + 56f) + 4f
        if (co.taxId.isNotBlank()) { c().drawText("${co.taxIdLabel} ${co.taxId}", M, y, paint(9f, muted)); y += 12f }
        c().drawText("Made with Ledgerly on ${fmtDate(today())} · amounts in $cur", M, y, paint(8f, muted))
        y += 10f
        line(y)

        // MVG
        val v = Reports.vat(st, p)
        section("${co.taxName} return")
        v.sales.forEach { row("Sales at ${fmtQty(it.rate)}% — ${money(it.base)}", money(it.tax), indent = 8f) }
        row("Output ${co.taxName} (on sales)", money(v.outputTax), bold = true)
        row("Purchases excl. ${co.taxName} — ${money(v.purchasesBase)}", "", indent = 8f)
        row("Input ${co.taxName} (on expenses)", money(v.inputTax), bold = true)
        y += 4f; line(y - 10f, ink, 0.8f)
        row(if (v.payable >= 0) "${co.taxName} to pay" else "${co.taxName} to get back", money(kotlin.math.abs(v.payable)), bold = true)

        // P&L
        val r = Reports.pnl(st, p)
        section("Profit and loss (excl. ${co.taxName})")
        row("Sales", money(r.sales))
        if (r.credits > 0) row("Credit notes", "−" + money(r.credits))
        row("Revenue", money(r.revenue), bold = true)
        r.expensesByCategory.forEach { (cat, amt) -> row(cat, "−" + money(amt), indent = 8f) }
        row("Expenses", "−" + money(r.expenses), bold = true)
        y += 4f; line(y - 10f, ink, 0.8f)
        row("Result", money(r.result), bold = true)
        row("Cash received from customers (incl. ${co.taxName})", money(r.received), indent = 8f)
        row("Cash paid for expenses (incl. ${co.taxName})", money(r.paidOut), indent = 8f)

        // Aging
        val ag = Reports.aging(st)
        section("Unpaid invoices today")
        if (ag.isEmpty()) row("No unpaid invoices", "")
        else {
            ensure(20f)
            val cols = listOf("Not due", "1–30", "31–60", "61–90", "90+", "Total")
            val x0 = M + 150f; val cw = (W - M - x0) / cols.size
            cols.forEachIndexed { i, h -> c().drawText(h, x0 + cw * (i + 1), y, paint(8f, muted, true, right = true)) }
            y += 13f
            ag.forEach { a ->
                ensure(15f)
                c().drawText(a.customer.take(28), M, y, paint(9f))
                (a.buckets.toList() + a.total).forEachIndexed { i, b ->
                    c().drawText(if (b == 0.0) "–" else fmtNum(b), x0 + cw * (i + 1), y, paint(9f, if (i == cols.lastIndex) ink else ink, i == cols.lastIndex, right = true))
                }
                y += 14f
            }
        }

        // Customers
        val bc = Reports.byCustomer(st, p)
        if (bc.isNotEmpty()) {
            section("Sales by customer (excl. ${co.taxName})")
            bc.take(25).forEach { (n, amt) -> row(n, money(amt)) }
        }

        finishPage()
        val out = File(context.cacheDir, "pdf/Ledgerly-report-${fmtDate(p.from)}-${fmtDate(p.to)}.pdf".replace(".pdf", "").replace(".", "-") + ".pdf")
        out.parentFile?.mkdirs()
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return out
    }
}
