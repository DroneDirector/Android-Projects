package com.dronedirector.ledgerly.core.pdf

import com.dronedirector.ledgerly.core.Company
import com.dronedirector.ledgerly.core.Customer
import com.dronedirector.ledgerly.core.DocLabels
import com.dronedirector.ledgerly.core.Doc
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.TemplateId
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.fmtQty
import java.io.File

/**
 * Draws invoices, quotes, proposals and credit notes as A4 PDFs (shared by the phone and PC apps).
 * Every template is on a white background and uses colour only for thin lines and text,
 * so printing costs very little ink.
 */
object InvoiceLayout {
    private var W = 595f
    private var H = 842f
    private const val M = 42f

    fun fileName(doc: Doc): String =
        "${doc.type.title.replace(" ", "")}-${doc.number.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf"

    fun write(f: PdfFactory, out: File, doc: Doc, company: Company, customer: Customer?, logoBytes: ByteArray?): File {
        if (company.pdfPaper == "LETTER") { W = 612f; H = 792f } else { W = 595f; H = 842f }
        val logo = if (!company.pdfShowLogo) null else logoBytes?.let { runCatching { f.image(it) }.getOrNull() }
        val first = f.create()
        val pages = Renderer(doc, company, customer, logo, 0).render(first)
        first.close()
        val pdf = f.create()
        Renderer(doc, company, customer, logo, pages).render(pdf)
        out.parentFile?.mkdirs()
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return out
    }

    private class Renderer(
        val doc: Doc, val co: Company, val cu: Customer?, val logo: PdfImage?, val totalPages: Int,
    ) {
        val tpl = runCatching { TemplateId.valueOf(doc.template.ifBlank { co.template }) }.getOrDefault(TemplateId.CLASSIC)
        val style = Styles.of(tpl)
        val accent = if (style.mono) rgb(34, 34, 34) else co.accent.toInt()
        val ink = rgb(28, 30, 34)
        val muted = rgb(110, 116, 125)
        val rule = rgb(214, 219, 225)
        val serif = style.serif
        val left = if (Deco.SIDE_RULE in style.deco) M + 10f else M
        val right = W - M
        val cur = doc.currency
        val lang = DocLabels.docLang(co, cu)
        fun L(s: String) = DocLabels.tr(lang, s)

        lateinit var pdf: PdfDoc
        var open = false
        lateinit var c: Cnv
        var pageNo = 0
        var y = 0f
        val bottomLimit = H - 70f

        fun paint(size: Float, color: Int = ink, b: Boolean = false, align: Align = Align.LEFT) =
            Pnt(size = size * co.pdfFontScale.toFloat().coerceIn(0.8f, 1.3f), color = color, bold = b, serif = serif, align = align)

        fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = rule, w: Float = 0.6f) =
            c.drawLine(x1, y1, x2, y2, Pnt(color = color, stroke = true, strokeWidth = w))

        fun wrap(text: String, p: Pnt, width: Float): List<String> {
            val out = mutableListOf<String>()
            text.split("\n").forEach { para ->
                var lineStr = ""
                para.split(" ").forEach { w ->
                    val t = if (lineStr.isEmpty()) w else "$lineStr $w"
                    if (c.measureText(t, p) <= width || lineStr.isEmpty()) lineStr = t else { out += lineStr; lineStr = w }
                }
                out += lineStr
            }
            return out
        }

        /** The headline amount for this kind of document (used in framed boxes). */
        fun amountLabel(): String = L(when (doc.type) {
            DocType.INVOICE -> "Amount due"; DocType.CREDIT_NOTE -> "Credit amount"
            DocType.PURCHASE_ORDER -> "Order total"; DocType.SALES_RECEIPT -> "Amount paid"
            else -> "Total"
        })
        fun amountValue(): Double = if (doc.type == DocType.INVOICE) doc.balance else doc.total
        fun totalLabel(): String = L(when (doc.type) {
            DocType.CREDIT_NOTE -> "Total credit"; DocType.PURCHASE_ORDER -> "Order total"
            DocType.SALES_RECEIPT -> "Total paid"; else -> "Total"
        })

        fun title(): String = L(when (doc.type) {
            DocType.INVOICE -> "INVOICE"; DocType.QUOTE -> "QUOTE"
            DocType.PROPOSAL -> "PROPOSAL"; DocType.CREDIT_NOTE -> "CREDIT NOTE"
            DocType.PURCHASE_ORDER -> "PURCHASE ORDER"; DocType.SALES_RECEIPT -> "SALES RECEIPT"
        })

        fun render(p: PdfDoc): Int {
            pdf = p
            newPage(first = true)
            parties()
            intro()
            table()
            totals()
            notesAndPayment()
            finishPage()
            return pageNo
        }

        fun newPage(first: Boolean = false) {
            if (!first) finishPage()
            pageNo++
            c = pdf.startPage(W, H)
            open = true
            val d = style.deco
            if (Deco.TOP_BAR in d && style.head != Head.BANNER) c.drawRect(0f, 0f, W, 5f, Pnt(color = accent))
            if (Deco.SIDE_RULE in d) line(M - 4f, M, M - 4f, H - M, accent, 1.6f)
            if (Deco.DOUBLE_TOP in d) { line(M, 20f, W - M, 20f, accent, 0.7f); line(M, 23.5f, W - M, 23.5f, accent, 0.7f) }
            if (Deco.CORNER in d) c.drawRect(0f, 0f, W * 0.24f, 6f, Pnt(color = accent))
            if (Deco.BOTTOM_BAR in d) c.drawRect(0f, H - 5f, W, H, Pnt(color = accent))
            if (Deco.FRAME in d) c.drawRect(16f, 16f, W - 16f, H - 16f, Pnt(color = accent, stroke = true, strokeWidth = 0.8f))
            y = if (first) header() else continuationHeader()
        }

        fun finishPage() {
            if (!open) return
            footer()
            pdf.finishPage()
            open = false
        }

        fun drawLogo(x: Float, top: Float, maxW: Float, maxH: Float, alignRight: Boolean = false): Float {
            val b = logo ?: return 0f
            val s = minOf(maxW / b.width, maxH / b.height)
            val w = b.width * s; val h = b.height * s
            val lx = if (alignRight) x - w else x
            c.drawImage(b, Rect(lx, top, lx + w, top + h))
            return h
        }

        /** Returns the y where content continues. */
        fun header(): Float {
            val top = M
            return when (style.head) {
                Head.CLASSIC -> {
                    val lh = drawLogo(left, top, 160f, 62f)
                    var ty = top + if (lh > 0) lh + 14f else 4f
                    if (lh == 0f) { c.drawText(co.name.ifBlank { "Your company" }, left, top + 20f, paint(18f, ink, true)); ty = top + 34f }
                    c.drawText(title(), right, top + 26f, paint(26f, accent, true, Align.RIGHT))
                    c.drawText(doc.number, right, top + 44f, paint(10.5f, muted, align = Align.RIGHT))
                    val y0 = maxOf(ty, top + 62f)
                    line(left, y0, right, y0, accent, 1f)
                    return y0 + 22f
                }
                Head.MODERN -> {
                    val lh = drawLogo(left, top, 150f, 56f)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, left, top + 22f, paint(18f, accent, true))
                    val tp = paint(11f, accent, true, Align.RIGHT).apply { letterSpacing = 0.35f }
                    c.drawText(title(), right, top + 14f, tp)
                    c.drawText(doc.number, right, top + 36f, paint(20f, ink, true, Align.RIGHT))
                    return top + maxOf(lh, 48f) + 26f
                }
                Head.MINIMAL -> {
                    c.drawText(title().lowercase().replaceFirstChar { it.uppercase() }, left, top + 30f, paint(30f, ink))
                    c.drawText(doc.number, left, top + 48f, paint(10.5f, muted))
                    val lh = drawLogo(right, top, 130f, 54f, alignRight = true)
                    if (lh == 0f) c.drawText(co.name, right, top + 20f, paint(13f, ink, true, Align.RIGHT))
                    return top + maxOf(lh, 54f) + 30f
                }
                Head.EXECUTIVE -> {
                    val lh = drawLogo(left, top, 150f, 60f)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, left, top + 22f, paint(20f, ink, true))
                    c.drawText(title(), right, top + 22f, paint(22f, accent, true, Align.RIGHT).apply { letterSpacing = 0.12f })
                    // Framed amount due — outline only, no fill.
                    val boxTop = top + 32f
                    val bw = 170f
                    val r = Rect(right - bw, boxTop, right, boxTop + 40f)
                    c.drawRect(r.left, r.top, r.right, r.bottom, Pnt(color = accent, stroke = true, strokeWidth = 1f))
                    c.drawText(amountLabel(), r.left + 10f, r.top + 14f, paint(8.5f, muted))
                    c.drawText(fmtMoney(amountValue(), cur), r.right - 10f, r.top + 32f, paint(14f, ink, true, Align.RIGHT))
                    return maxOf(top + lh, boxTop + 40f) + 24f
                }
                Head.CENTERED -> {
                    val cx = W / 2f
                    var yy = top + if (Deco.DOUBLE_TOP in style.deco) 4f else 0f
                    val b = logo
                    if (b != null) {
                        val s = minOf(140f / b.width, 54f / b.height)
                        val w = b.width * s; val h = b.height * s
                        c.drawImage(b, Rect(cx - w / 2f, yy, cx + w / 2f, yy + h)); yy += h + 16f
                    } else { c.drawText(co.name.ifBlank { "Your company" }, cx, yy + 20f, paint(18f, ink, true, Align.CENTER)); yy += 34f }
                    c.drawText(title(), cx, yy + 14f, paint(15f, accent, true, Align.CENTER).apply { letterSpacing = 0.35f })
                    c.drawText(doc.number, cx, yy + 30f, paint(10f, muted, align = Align.CENTER))
                    yy += 42f
                    line(left, yy, right, yy, accent, 0.7f); line(left, yy + 3f, right, yy + 3f, accent, 0.7f)
                    return yy + 26f
                }
                Head.BANNER -> {
                    val bandH = 112f
                    c.drawRect(0f, 0f, W, bandH, Pnt(color = tint(accent, 0.07f)))
                    c.drawRect(0f, bandH - 2f, W, bandH, Pnt(color = accent))
                    val lh = drawLogo(left, 30f, 170f, 58f)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, left, 62f, paint(19f, ink, true))
                    c.drawText(title(), right, 58f, paint(24f, accent, true, Align.RIGHT).apply { letterSpacing = 0.08f })
                    c.drawText(doc.number, right, 78f, paint(10.5f, muted, align = Align.RIGHT))
                    return bandH + 30f
                }
                Head.STACKED -> {
                    val lh = drawLogo(right, top, 140f, 56f, alignRight = true)
                    c.drawText(co.name.ifBlank { "Your company" }.uppercase(), left, top + 10f, paint(8f, accent, true).apply { letterSpacing = 0.25f })
                    c.drawText(title(), left, top + 44f, paint(28f, ink, true))
                    c.drawText(doc.number, left, top + 62f, paint(10.5f, muted))
                    val y0 = maxOf(top + 76f, top + lh + 12f)
                    line(left, y0, right, y0, ink, 0.9f)
                    return y0 + 24f
                }
                Head.SPLIT -> {
                    val mid = left + (right - left) * 0.5f
                    c.drawText(title(), left, top + 34f, paint(32f, accent, true))
                    c.drawText(doc.number, left, top + 54f, paint(11f, muted))
                    line(mid, top, mid, top + 66f, rule, 0.8f)
                    val lh = drawLogo(right, top, 150f, 34f, alignRight = true)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, right, top + 16f, paint(13f, ink, true, Align.RIGHT))
                    c.drawText(amountLabel(), right, top + 50f, paint(8.5f, muted, align = Align.RIGHT))
                    c.drawText(fmtMoney(amountValue(), cur), right, top + 66f, paint(15f, ink, true, Align.RIGHT))
                    val y0 = top + 80f
                    line(left, y0, right, y0, accent, 1.2f)
                    return y0 + 24f
                }
            }
        }

        fun continuationHeader(): Float {
            c.drawText("${title()} ${doc.number} (${L("continued")})", left, M + 12f, paint(10f, muted))
            line(left, M + 20f, right, M + 20f)
            return M + 40f
        }

        fun footer() {
            val fy = H - 34f
            line(left, fy - 14f, right, fy - 14f)
            val parts = listOfNotNull(
                co.name.takeIf { it.isNotBlank() },
                co.taxId.takeIf { it.isNotBlank() }?.let { "${co.taxIdLabel} $it" },
                co.email.takeIf { it.isNotBlank() },
                co.website.takeIf { it.isNotBlank() },
            )
            c.drawText(parts.joinToString("  ·  "), left, fy, paint(7.5f, muted))
            if (co.pdfFooter.isNotBlank()) c.drawText(co.pdfFooter.lines().first().take(140), left, fy - 22f, paint(7.5f, muted))
            val pg = if (totalPages > 0) "${L("Page")} $pageNo ${L("of")} $totalPages" else "${L("Page")} $pageNo"
            c.drawText(pg, right, fy, paint(7.5f, muted, align = Align.RIGHT))
        }

        fun block(label: String, lines: List<String>, x: Float, top: Float, width: Float, alignRight: Boolean = false): Float {
            val al = if (alignRight) Align.RIGHT else Align.LEFT
            val lp = paint(7.5f, accent, true, al).apply { letterSpacing = 0.15f }
            c.drawText(label.uppercase(), x, top, lp)
            var yy = top + 15f
            lines.filter { it.isNotBlank() }.forEachIndexed { i, l ->
                val p = if (i == 0) paint(10.5f, ink, true, al) else paint(9f, ink, align = al)
                wrap(l, p, width).forEach { w -> c.drawText(w, x, yy, p); yy += if (i == 0) 14f else 12f }
            }
            return yy
        }

        fun parties() {
            val colW = (right - left) / 3f
            val from = listOf(co.name) + co.address.split("\n") +
                listOfNotNull(co.phone.takeIf { it.isNotBlank() }, co.email.takeIf { it.isNotBlank() },
                    co.taxId.takeIf { it.isNotBlank() }?.let { "${co.taxIdLabel}: $it" },
                    co.regNo.takeIf { it.isNotBlank() }?.let { "${L("Reg. no.:")} $it" })
            val to = if (cu == null) listOf("—") else listOf(cu.name) +
                listOfNotNull(cu.contact.takeIf { it.isNotBlank() }?.let { "${L("Att.:")} $it" }) +
                cu.address.split("\n") + listOfNotNull(cu.email.takeIf { it.isNotBlank() },
                    cu.taxId.takeIf { it.isNotBlank() }?.let { "${co.taxIdLabel}: $it" },
                    cu.peppolId.takeIf { it.isNotBlank() }?.let { "EAN/Peppol: $it" }) +
                co.customFields.filter { it.appliesTo == "customer" && it.onPdf }
                    .mapNotNull { f -> cu.custom[f.id]?.takeIf { it.isNotBlank() }?.let { "${f.label}: $it" } }
            val y1 = block(L("From"), from, left, y, colW - 12f)
            val y2 = block(L(when (doc.type) {
                DocType.QUOTE, DocType.PROPOSAL -> "Prepared for"
                DocType.PURCHASE_ORDER -> "Supplier"
                else -> "Bill to"
            }), to, left + colW, y, colW - 12f)
            // Details column
            val meta = mutableListOf<Pair<String, String>>()
            meta += L("${doc.type.title} no.") to doc.number
            meta += L("Date") to fmtDate(doc.issueDate)
            when (doc.type) {
                DocType.INVOICE -> meta += L("Due date") to fmtDate(doc.dueDate)
                DocType.QUOTE, DocType.PROPOSAL -> meta += L("Valid until") to fmtDate(doc.dueDate)
                DocType.CREDIT_NOTE -> {}
                DocType.PURCHASE_ORDER -> meta += L("Delivery by") to fmtDate(doc.dueDate)
                DocType.SALES_RECEIPT -> doc.payments.firstOrNull()?.let { meta += L("Paid with") to L(it.method) }
            }
            doc.deliveryDate?.let { meta += L("Delivery date") to fmtDate(it) }
            if (doc.reference.isNotBlank()) meta += L(if (doc.type == DocType.CREDIT_NOTE) "Original invoice" else "Reference") to doc.reference
            co.customFields.filter { it.appliesTo == "document" && it.onPdf }.forEach { f ->
                doc.custom[f.id]?.takeIf { it.isNotBlank() }?.let { meta += f.label to it }
            }
            c.drawText(L("Details").uppercase(), right, y, paint(7.5f, accent, true, Align.RIGHT).apply { letterSpacing = 0.15f })
            var yy = y + 15f
            meta.forEach { (k, v) ->
                c.drawText(k, right - 92f, yy, paint(9f, muted, align = Align.RIGHT))
                c.drawText(v, right, yy, paint(9f, ink, true, Align.RIGHT))
                yy += 13f
            }
            y = maxOf(y1, y2, yy) + 18f
        }

        fun intro() {
            if (doc.intro.isBlank()) return
            val p = paint(9.5f, ink)
            wrap(doc.intro, p, right - left).forEach { l -> ensure(14f); c.drawText(l, left, y, p); y += 13.5f }
            y += 10f
        }

        // Column x positions (right edges for numbers).
        val xQty get() = right - 230f
        val xPrice get() = right - 150f
        val xTax get() = right - 90f

        fun tableHeader() {
            val hp = paint(8f, if (style.table == TableHead.UNDERLINE && style.mono) muted else accent, true)
            val hpR = paint(8f, hp.color, true, Align.RIGHT)
            when (style.table) {
                TableHead.TINT -> c.drawRect(left, y - 12f, right, y + 7f, Pnt(color = tint(accent, 0.08f)))
                TableHead.RULES -> { line(left, y - 12f, right, y - 12f, accent, 0.9f); line(left, y + 7f, right, y + 7f, accent, 0.9f) }
                TableHead.UNDERLINE -> line(left, y + 7f, right, y + 7f, ink, 0.6f)
                TableHead.ACCENT_BAR -> c.drawRect(left, y + 5f, right, y + 7.5f, Pnt(color = accent))
                TableHead.BOXED -> {
                    c.drawRect(left, y - 12f, right, y + 7f, Pnt(color = tint(accent, 0.05f)))
                    c.drawRect(left, y - 12f, right, y + 7f, Pnt(color = accent, stroke = true, strokeWidth = 0.8f))
                    if (style.rows == Rows.GRID) gridLines(y - 12f, y + 7f, accent)
                }
            }
            c.drawText(L("DESCRIPTION"), left + 4f, y, hp)
            c.drawText(L("QTY"), xQty, y, hpR)
            c.drawText(L("UNIT PRICE"), xPrice, y, hpR)
            c.drawText(co.taxName.uppercase(), xTax, y, hpR)
            c.drawText(L("AMOUNT"), right - 4f, y, hpR)
            y += 24f
        }

        fun ensure(h: Float, repeatHeader: Boolean = false) {
            if (y + h > bottomLimit) { newPage(); if (repeatHeader) tableHeader() }
        }

        /** Column dividers for the ledger-style grid. */
        fun gridLines(top: Float, bottom: Float, color: Int = rule) {
            listOf(xQty - 52f, xQty + 8f, xPrice + 8f, xTax + 8f).forEach { x -> line(x, top, x, bottom, color, 0.6f) }
        }

        fun table() {
            ensure(60f)
            tableHeader()
            val dp = paint(9.5f, ink, true)
            val sp = paint(8.5f, muted)
            val np = paint(9.5f, ink, align = Align.RIGHT)
            val descW = xQty - left - 50f
            if (style.rows == Rows.GRID) y += 2f
            doc.items.forEachIndexed { index, item ->
                val dl = wrap(item.description.ifBlank { "—" }, dp, descW)
                val sl = if (item.details.isBlank()) emptyList() else wrap(item.details, sp, descW)
                val disc = if (item.discountPct > 0) listOf("${L("Discount")} ${fmtNum(item.discountPct)}%") else emptyList()
                val h = dl.size * 13f + (sl.size + disc.size) * 11.5f + 12f
                ensure(h, repeatHeader = true)
                val top = y
                if (style.rows == Rows.ZEBRA && index % 2 == 1)
                    c.drawRect(left, top - 12f, right, top - 12f + h - 1f, Pnt(color = tint(if (style.mono) ink else accent, 0.045f)))
                dl.forEach { l -> c.drawText(l, left + 4f, y, dp); y += 13f }
                (sl + disc).forEach { l -> c.drawText(l, left + 4f, y, sp); y += 11.5f }
                c.drawText(fmtQty(item.qty) + if (item.unit.isNotBlank()) " ${item.unit}" else "", xQty, top, np)
                c.drawText(fmtNum(item.unitPrice), xPrice, top, np)
                c.drawText(if (item.taxRate == 0.0) "0%" else "${fmtQty(item.taxRate)}%", xTax, top, np)
                c.drawText(fmtNum(item.net), right - 4f, top, paint(9.5f, ink, true, Align.RIGHT))
                y += 2f
                when (style.rows) {
                    Rows.LINES -> line(left, y, right, y)
                    Rows.GRID -> {
                        line(left, y, right, y)
                        line(left, top - 12f, left, y); line(right, top - 12f, right, y)
                        gridLines(top - 12f, y)
                    }
                    Rows.ZEBRA, Rows.NONE -> {}
                }
                y += 14f
            }
            y += 4f
        }

        fun totals() {
            val rows = mutableListOf<Triple<String, String, Boolean>>()
            rows += Triple(L("Subtotal"), fmtMoney(doc.subtotal, cur), false)
            if (doc.discountPct > 0) rows += Triple("${L("Discount")} ${fmtNum(doc.discountPct)}%", "−" + fmtMoney(doc.discountAmount, cur), false)
            if (doc.discountPct > 0) rows += Triple(L("Net"), fmtMoney(doc.net, cur), false)
            doc.taxByRate.forEach { (rate, amt) -> rows += Triple("${co.taxName} ${fmtQty(rate)}%", fmtMoney(amt, cur), false) }
            if (doc.taxByRate.isEmpty()) rows += Triple(co.taxName, fmtMoney(0.0, cur), false)
            // Foreign currency: the tax also in the company currency, with the rate used.
            if (doc.currency != co.currency && doc.tax > 0)
                rows += Triple("${co.taxName} ${L("in")} ${co.currency} (${fmtQty(doc.exchangeRate)})", fmtMoney(doc.toBase(doc.tax), co.currency), false)
            ensure(rows.size * 15f + 70f)
            val lx = right - 220f
            rows.forEach { (k, v, _) ->
                c.drawText(k, lx, y, paint(9.5f, muted))
                c.drawText(v, right - 4f, y, paint(9.5f, ink, align = Align.RIGHT))
                y += 15f
            }
            y += 4f
            // Grand total
            val totalLabel = totalLabel()
            when (style.total) {
                TotalStyle.BOXED -> {
                    val r = Rect(lx - 8f, y - 6f, right, y + 22f)
                    c.drawRect(r.left, r.top, r.right, r.bottom, Pnt(color = accent, stroke = true, strokeWidth = 1.1f))
                    c.drawText(totalLabel, lx, y + 13f, paint(11f, accent, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 6f, y + 13f, paint(12.5f, ink, true, Align.RIGHT))
                    y += 36f
                }
                TotalStyle.MODERN -> {
                    line(lx, y - 4f, right, y - 4f, accent, 1.2f)
                    c.drawText(totalLabel, lx, y + 14f, paint(11f, ink, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 4f, y + 16f, paint(16f, accent, true, Align.RIGHT))
                    y += 34f
                }
                TotalStyle.DOUBLE -> {
                    line(lx, y - 4f, right, y - 4f, ink, 0.8f)
                    c.drawText(totalLabel, lx, y + 13f, paint(11f, ink, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 4f, y + 14f, paint(13.5f, ink, true, Align.RIGHT))
                    line(lx, y + 22f, right, y + 22f, ink, 0.8f)
                    line(lx, y + 25f, right, y + 25f, ink, 0.8f)
                    y += 38f
                }
                TotalStyle.TINT -> {
                    c.drawRect(lx - 8f, y - 7f, right, y + 24f, Pnt(color = tint(accent, 0.09f)))
                    c.drawText(totalLabel, lx, y + 13f, paint(11f, accent, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 6f, y + 14f, paint(14f, ink, true, Align.RIGHT))
                    y += 38f
                }
                TotalStyle.SIDEBAR -> {
                    c.drawRect(lx - 10f, y - 6f, lx - 7f, y + 24f, Pnt(color = accent))
                    c.drawText(totalLabel.uppercase(), lx, y + 4f, paint(8f, muted, true).apply { letterSpacing = 0.15f })
                    c.drawText(fmtMoney(doc.total, cur), right - 4f, y + 20f, paint(17f, accent, true, Align.RIGHT))
                    y += 38f
                }
            }
            if (doc.type == DocType.INVOICE && doc.paid > 0.005) {
                c.drawText(L("Paid"), lx, y, paint(9.5f, muted))
                c.drawText("−" + fmtMoney(doc.paid, cur), right - 4f, y, paint(9.5f, ink, align = Align.RIGHT))
                y += 15f
                c.drawText(L("Amount due"), lx, y, paint(10.5f, ink, true))
                c.drawText(fmtMoney(doc.balance, cur), right - 4f, y, paint(11f, ink, true, Align.RIGHT))
                y += 18f
            }
            if (doc.type.isSale && doc.total > 0 && doc.balance <= 0.005) stamp(L("PAID"), rgb(22, 128, 61))
        }

        /** Outline-only stamp, rotated slightly — no ink-heavy fill. */
        fun stamp(text: String, color: Int) {
            val p = paint(26f, color, true).apply { letterSpacing = 0.2f }
            val w = c.measureText(text, p) + 24f
            c.save()
            c.rotate(-12f, left + 90f, y - 40f)
            val r = Rect(left + 20f, y - 70f, left + 20f + w, y - 30f)
            c.drawRoundRect(r, 6f, Pnt(color = color, stroke = true, strokeWidth = 2f))
            c.drawText(text, r.left + 12f, r.bottom - 11f, p)
            c.restore()
        }

        fun notesAndPayment() {
            y += 6f
            val showPay = doc.type == DocType.INVOICE && (co.iban.isNotBlank() || co.accountNo.isNotBlank() || co.bankName.isNotBlank())
            if (showPay) {
                val lines = listOfNotNull(
                    co.bankName.takeIf { it.isNotBlank() }?.let { L("Bank") to it },
                    co.accountNo.takeIf { it.isNotBlank() }?.let { L("Account") to it },
                    co.iban.takeIf { it.isNotBlank() }?.let { "IBAN" to it },
                    co.swift.takeIf { it.isNotBlank() }?.let { "SWIFT/BIC" to it },
                    L("Payment reference") to doc.number,
                    L("Due date") to fmtDate(doc.dueDate),
                )
                ensure(lines.size * 13f + 34f)
                c.drawText(L("PAYMENT DETAILS"), left, y, paint(7.5f, accent, true).apply { letterSpacing = 0.15f })
                y += 15f
                lines.forEach { (k, v) ->
                    c.drawText(k, left, y, paint(9f, muted))
                    c.drawText(v, left + 105f, y, paint(9f, ink, true))
                    y += 13f
                }
                y += 12f
            }
            // Pay online: MobilePay / PayPal / bank QR codes.
            if (doc.type == DocType.INVOICE && co.pdfShowPayOptions && doc.balance > 0.005) {
                val opts = com.dronedirector.ledgerly.core.PayOptions.options(co, doc.balance, cur, doc.number).filter { it.qr != null }
                if (opts.isNotEmpty()) {
                    val q = 74f
                    ensure(q + 44f)
                    c.drawText(L("PAY ONLINE"), left, y, paint(7.5f, accent, true).apply { letterSpacing = 0.15f })
                    y += 10f
                    var x = left
                    opts.take(3).forEach { o ->
                        runCatching {
                            val m = com.dronedirector.ledgerly.core.PayOptions.qr(o.qr!!)
                            val cell = q / m.size
                            val dark = Pnt(color = ink)
                            for (yy in m.indices) for (xx in m[yy].indices) if (m[yy][xx])
                                c.drawRect(x + xx * cell, y + yy * cell, x + (xx + 1) * cell + 0.15f, y + (yy + 1) * cell + 0.15f, dark)
                            c.drawText(L(o.title), x, y + q + 12f, paint(8.5f, ink, true))
                            c.drawText(o.detail.take(30), x, y + q + 23f, paint(7f, muted))
                        }
                        x += q + 60f
                    }
                    y += q + 36f
                }
            }
            listOf(L("Notes") to doc.notes, L("Terms & conditions") to doc.terms).forEach { (label, txt) ->
                if (txt.isBlank()) return@forEach
                ensure(34f)
                c.drawText(label.uppercase(), left, y, paint(7.5f, accent, true).apply { letterSpacing = 0.15f })
                y += 14f
                val p = paint(9f, ink)
                wrap(txt, p, right - left).forEach { l -> ensure(13f); c.drawText(l, left, y, p); y += 12.5f }
                y += 10f
            }
            if (doc.type == DocType.QUOTE || doc.type == DocType.PROPOSAL || (co.pdfSignature && doc.type != DocType.SALES_RECEIPT)) {
                ensure(70f)
                y += 18f
                val half = (right - left) / 2f
                line(left, y + 24f, left + half - 30f, y + 24f, ink, 0.6f)
                line(left + half, y + 24f, right, y + 24f, ink, 0.6f)
                c.drawText(L("Accepted by (name & signature)"), left, y + 36f, paint(8f, muted))
                c.drawText(L("Date"), left + half, y + 36f, paint(8f, muted))
                y += 46f
            }
        }
    }
}
