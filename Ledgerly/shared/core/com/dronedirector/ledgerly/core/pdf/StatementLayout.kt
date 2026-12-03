package com.dronedirector.ledgerly.core.pdf

import com.dronedirector.ledgerly.core.DocLabels
import com.dronedirector.ledgerly.core.Statement
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.today
import java.io.File

/** A4 customer statement — company letterhead, running balance, open invoices and aging. */
object StatementLayout {
    private const val W = 595f
    private const val H = 842f
    private const val M = 42f

    fun write(f: PdfFactory, dir: File, st: Store, r: Statement.Result): File {
        val co = st.company
        val l = Statement.labels(DocLabels.docLang(co, r.customer))
        val accent = co.accent.toInt()
        val ink = rgb(28, 30, 34)
        val muted = rgb(110, 116, 125)
        val rule = rgb(214, 219, 225)
        val pdf = f.create()
        var pageNo = 0
        var page: Cnv? = null
        var y = 0f
        fun paint(size: Float, color: Int = ink, bold: Boolean = false, align: Align = Align.LEFT) = Pnt(size = size, color = color, bold = bold, align = align)
        fun c() = page!!
        fun line(yy: Float, color: Int = rule, w: Float = 0.6f) = c().drawLine(M, yy, W - M, yy, Pnt(color = color, stroke = true, strokeWidth = w))
        fun money(v: Double) = fmtNum(v)

        // Columns: date | text | debit | credit | balance
        val xDate = M; val xText = M + 68f; val xDebit = W - M - 170f; val xCredit = W - M - 85f; val xBal = W - M

        fun tableHead() {
            c().drawRect(M, y - 12f, W - M, y + 6f, Pnt(color = tint(accent, 0.12f)))
            c().drawText(l["date"]!!, xDate + 4f, y, paint(8.5f, accent, true))
            c().drawText(l["text"]!!, xText, y, paint(8.5f, accent, true))
            c().drawText(l["debit"]!!, xDebit, y, paint(8.5f, accent, true, Align.RIGHT))
            c().drawText(l["credit"]!!, xCredit, y, paint(8.5f, accent, true, Align.RIGHT))
            c().drawText(l["balance"]!!, xBal - 4f, y, paint(8.5f, accent, true, Align.RIGHT))
            y += 18f
        }
        fun finishPage() {
            page?.let { pg ->
                pg.drawText("${co.name} · ${l["title"]!!.lowercase().replaceFirstChar { it.uppercase() }} · ${r.customer.name}", M, H - 30f, paint(7.5f, muted))
                pg.drawText("${l["page"]} $pageNo", W - M, H - 30f, paint(7.5f, muted, align = Align.RIGHT))
                pdf.finishPage()
            }
            page = null
        }
        fun newPage(withHead: Boolean) {
            finishPage(); pageNo++
            page = pdf.startPage(W, H); y = M + 10f
            if (withHead) { y += 8f; tableHead() }
        }
        fun ensure(h: Float, head: Boolean = false) { if (y + h > H - 60f) newPage(head) }

        newPage(false)
        // Letterhead
        val logo = if (co.pdfShowLogo) st.logoBytes()?.let { runCatching { f.image(it) }.getOrNull() } else null
        var top = y
        if (logo != null) {
            val s = minOf(130f / logo.width, 50f / logo.height)
            c().drawImage(logo, Rect(M, top, M + logo.width * s, top + logo.height * s))
            top += logo.height * s + 8f
        } else { c().drawText(co.name, M, top + 16f, paint(15f, ink, true)); top += 26f }
        (listOf(co.address) + listOf(co.email, co.phone).filter { it.isNotBlank() } + (if (co.taxId.isNotBlank()) listOf("${co.taxIdLabel} ${co.taxId}") else emptyList()))
            .flatMap { it.lines() }.filter { it.isNotBlank() }.forEach { t -> c().drawText(t, M, top + 4f, paint(8.5f, muted)); top += 11f }
        c().drawText(l["title"]!!, W - M, y + 16f, paint(18f, accent, true, Align.RIGHT).apply { letterSpacing = 0.06f })
        c().drawText("${l["period"]}: ${fmtDate(r.from)} – ${fmtDate(r.to)}", W - M, y + 34f, paint(9.5f, muted, align = Align.RIGHT))
        c().drawText("${l["date"]}: ${fmtDate(today())}", W - M, y + 47f, paint(9.5f, muted, align = Align.RIGHT))
        y = maxOf(top, y + 60f) + 12f

        // Customer box + amount due box
        val boxTop = y
        c().drawText(l["customer"]!!.uppercase(), M, y, paint(7.5f, muted, true).apply { letterSpacing = 0.12f }); y += 14f
        c().drawText(r.customer.name, M, y, paint(11f, ink, true)); y += 13f
        (listOf(r.customer.contact) + r.customer.address.lines() + listOf(r.customer.email)).filter { it.isNotBlank() }
            .forEach { t -> c().drawText(t, M, y, paint(9f, muted)); y += 11.5f }
        val bx = W - M - 190f
        c().drawRoundRect(Rect(bx, boxTop - 10f, W - M, boxTop + 46f), 6f, Pnt(color = accent))
        c().drawText(l["closing"]!!.uppercase(), bx + 12f, boxTop + 6f, paint(7.5f, WHITE, true).apply { letterSpacing = 0.12f })
        c().drawText("${money(r.closing)} ${r.currency}", W - M - 12f, boxTop + 32f, paint(16f, WHITE, true, Align.RIGHT))
        y = maxOf(y, boxTop + 56f) + 16f

        // Transactions
        tableHead()
        c().drawText(fmtDate(r.from), xDate + 4f, y, paint(9f, muted))
        c().drawText(l["opening"]!!, xText, y, paint(9f, ink, true))
        c().drawText(money(r.opening), xBal - 4f, y, paint(9f, ink, true, Align.RIGHT))
        y += 6f; line(y); y += 12f
        r.entries.forEachIndexed { i, e ->
            ensure(16f, head = true)
            if (i % 2 == 1) c().drawRect(M, y - 11f, W - M, y + 4f, Pnt(color = rgb(247, 248, 250)))
            c().drawText(fmtDate(e.date), xDate + 4f, y, paint(9f, muted))
            c().drawText(Statement.localize(e.text, l).take(52), xText, y, paint(9f))
            if (e.debit != 0.0) c().drawText(money(e.debit), xDebit, y, paint(9f, align = Align.RIGHT))
            if (e.credit != 0.0) c().drawText(money(e.credit), xCredit, y, paint(9f, align = Align.RIGHT))
            c().drawText(money(e.balance), xBal - 4f, y, paint(9f, ink, false, Align.RIGHT))
            y += 15f
        }
        ensure(30f)
        line(y - 8f, ink, 0.9f); y += 6f
        c().drawText(l["closing"]!!, xText, y, paint(10.5f, ink, true))
        c().drawText("${money(r.closing)} ${r.currency}", xBal - 4f, y, paint(10.5f, ink, true, Align.RIGHT))
        y += 24f

        // Open invoices
        ensure(60f)
        c().drawText(l["open"]!!.uppercase(), M, y, paint(9f, accent, true).apply { letterSpacing = 0.12f }); y += 6f
        line(y, accent, 0.9f); y += 16f
        if (r.open.isEmpty()) { c().drawText(l["nothing"]!!, M, y, paint(9.5f, ink)); y += 16f }
        else r.open.forEach { o ->
            ensure(15f)
            c().drawText("${l["Invoice"]} ${o.doc.number}", M, y, paint(9f, ink, true))
            c().drawText("${l["due"]} ${fmtDate(o.doc.dueDate)}", M + 150f, y, paint(9f, muted))
            if (o.daysLate > 0) c().drawText("${o.daysLate} ${l["days"]}", M + 270f, y, paint(9f, rgb(200, 60, 60), true))
            c().drawText(money(o.balance), xBal - 4f, y, paint(9f, ink, true, Align.RIGHT))
            y += 14f
        }
        y += 10f

        // Aging boxes
        if (r.open.isNotEmpty()) {
            ensure(56f)
            val heads = listOf(l["notdue"]!!, "1–30 ${l["days"]}", "31–60 ${l["days"]}", "61–90 ${l["days"]}", l["over"]!!)
            val gap = 6f; val bw = (W - 2 * M - gap * 4) / 5
            heads.forEachIndexed { i, h ->
                val x = M + i * (bw + gap)
                val late = i > 0 && r.aging[i] > 0.005
                c().drawRoundRect(Rect(x, y, x + bw, y + 40f), 5f, Pnt(color = if (late) tint(rgb(200, 60, 60), 0.1f) else rgb(244, 246, 248)))
                c().drawText(h, x + bw / 2, y + 14f, paint(7.5f, muted, true, Align.CENTER))
                c().drawText(if (r.aging[i] == 0.0) "–" else money(r.aging[i]), x + bw / 2, y + 30f, paint(10f, if (late) rgb(200, 60, 60) else ink, true, Align.CENTER))
            }
            y += 56f
        }

        // How to pay
        if (r.closing > 0.005 && (co.iban.isNotBlank() || co.accountNo.isNotBlank())) {
            ensure(40f)
            c().drawText(l["pay"]!!, M, y, paint(8.5f, muted, true)); y += 12f
            listOf(co.bankName, if (co.accountNo.isNotBlank()) "Konto ${co.accountNo}" else "", if (co.iban.isNotBlank()) "IBAN ${co.iban}" else "", if (co.swift.isNotBlank()) "BIC ${co.swift}" else "")
                .filter { it.isNotBlank() }.joinToString("  ·  ").let { c().drawText(it, M, y, paint(9f, ink)) }
        }

        finishPage()
        val out = File(dir, "Statement-${r.customer.name.replace(Regex("[^A-Za-z0-9æøåÆØÅðÐ]+"), "-")}-${fmtDate(r.to).replace(Regex("[^0-9]"), "-")}.pdf")
        out.parentFile?.mkdirs()
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return out
    }
}
