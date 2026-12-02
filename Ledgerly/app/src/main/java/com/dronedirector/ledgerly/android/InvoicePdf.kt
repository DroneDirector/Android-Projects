package com.dronedirector.ledgerly.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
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
 * Draws invoices, quotes, proposals and credit notes as A4 PDFs.
 * Every template is on a white background and uses colour only for thin lines and text,
 * so printing costs very little ink.
 */
object InvoicePdf {
    private const val W = 595f
    private const val H = 842f
    private const val M = 42f

    fun write(context: Context, doc: Doc, company: Company, customer: Customer?, logo: File?): File {
        val dir = File(context.cacheDir, "pdf").apply { mkdirs() }
        val safe = doc.number.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val out = File(dir, "${doc.type.title.replace(" ", "")}-$safe.pdf")
        val logoBmp = logo?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
        val pages = Renderer(doc, company, customer, logoBmp, 0).render(PdfDocument()).also { it.second.close() }.first
        val (_, pdf) = Renderer(doc, company, customer, logoBmp, pages).render(PdfDocument())
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        return out
    }

    /** First page as a bitmap, for the in-app preview (exactly what will print). */
    fun preview(file: File, widthPx: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(0).use { p ->
                    val h = (widthPx * p.height.toFloat() / p.width).toInt()
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    fun pageCount(file: File): Int = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> PdfRenderer(fd).use { it.pageCount } }
    }.getOrDefault(1)

    fun previewPage(file: File, index: Int, widthPx: Int): Bitmap? = runCatching {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                r.openPage(index.coerceIn(0, r.pageCount - 1)).use { p ->
                    val h = (widthPx * p.height.toFloat() / p.width).toInt()
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    }.getOrNull()

    private class Renderer(
        val doc: Doc, val co: Company, val cu: Customer?, val logo: Bitmap?, val totalPages: Int,
    ) {
        val tpl = runCatching { TemplateId.valueOf(doc.template.ifBlank { co.template }) }.getOrDefault(TemplateId.CLASSIC)
        val accent = if (tpl == TemplateId.MINIMAL) Color.rgb(34, 34, 34) else co.accent.toInt()
        val ink = Color.rgb(28, 30, 34)
        val muted = Color.rgb(110, 116, 125)
        val rule = Color.rgb(214, 219, 225)
        val face: Typeface = if (tpl == TemplateId.EXECUTIVE) Typeface.SERIF else Typeface.SANS_SERIF
        val bold: Typeface = Typeface.create(face, Typeface.BOLD)
        val left = if (tpl == TemplateId.EXECUTIVE) M + 10f else M
        val right = W - M
        val cur = doc.currency
        val lang = DocLabels.docLang(co, cu)
        fun L(s: String) = DocLabels.tr(lang, s)

        lateinit var pdf: PdfDocument
        var page: PdfDocument.Page? = null
        lateinit var c: Canvas
        var pageNo = 0
        var y = 0f
        val bottomLimit = H - 70f

        fun paint(size: Float, color: Int = ink, b: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size; this.color = color; typeface = if (b) bold else face; textAlign = align
            }

        fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Int = rule, w: Float = 0.6f) =
            c.drawLine(x1, y1, x2, y2, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = w })

        fun wrap(text: String, p: Paint, width: Float): List<String> {
            val out = mutableListOf<String>()
            text.split("\n").forEach { para ->
                var lineStr = ""
                para.split(" ").forEach { w ->
                    val t = if (lineStr.isEmpty()) w else "$lineStr $w"
                    if (p.measureText(t) <= width || lineStr.isEmpty()) lineStr = t else { out += lineStr; lineStr = w }
                }
                out += lineStr
            }
            return out
        }

        fun title(): String = L(when (doc.type) {
            DocType.INVOICE -> "INVOICE"; DocType.QUOTE -> "QUOTE"
            DocType.PROPOSAL -> "PROPOSAL"; DocType.CREDIT_NOTE -> "CREDIT NOTE"
        })

        fun render(p: PdfDocument): Pair<Int, PdfDocument> {
            pdf = p
            newPage(first = true)
            parties()
            intro()
            table()
            totals()
            notesAndPayment()
            finishPage()
            return pageNo to pdf
        }

        fun newPage(first: Boolean = false) {
            if (!first) finishPage()
            pageNo++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
            c = page!!.canvas
            c.drawColor(Color.WHITE)
            if (tpl == TemplateId.MODERN) c.drawRect(0f, 0f, W, 5f, Paint().apply { color = accent })
            if (tpl == TemplateId.EXECUTIVE) line(M - 4f, M, M - 4f, H - M, accent, 1.6f)
            y = if (first) header() else continuationHeader()
        }

        fun finishPage() {
            footer()
            page?.let { pdf.finishPage(it) }
            page = null
        }

        fun drawLogo(x: Float, top: Float, maxW: Float, maxH: Float, alignRight: Boolean = false): Float {
            val b = logo ?: return 0f
            val s = minOf(maxW / b.width, maxH / b.height)
            val w = b.width * s; val h = b.height * s
            val lx = if (alignRight) x - w else x
            c.drawBitmap(b, null, RectF(lx, top, lx + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
            return h
        }

        /** Returns the y where content continues. */
        fun header(): Float {
            val top = M
            return when (tpl) {
                TemplateId.CLASSIC -> {
                    val lh = drawLogo(left, top, 160f, 62f)
                    var ty = top + if (lh > 0) lh + 14f else 4f
                    if (lh == 0f) { c.drawText(co.name.ifBlank { "Your company" }, left, top + 20f, paint(18f, ink, true)); ty = top + 34f }
                    c.drawText(title(), right, top + 26f, paint(26f, accent, true, Paint.Align.RIGHT))
                    c.drawText(doc.number, right, top + 44f, paint(10.5f, muted, align = Paint.Align.RIGHT))
                    val y0 = maxOf(ty, top + 62f)
                    line(left, y0, right, y0, accent, 1f)
                    return y0 + 22f
                }
                TemplateId.MODERN -> {
                    val lh = drawLogo(left, top, 150f, 56f)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, left, top + 22f, paint(18f, accent, true))
                    val tp = paint(11f, accent, true, Paint.Align.RIGHT).apply { letterSpacing = 0.35f }
                    c.drawText(title(), right, top + 14f, tp)
                    c.drawText(doc.number, right, top + 36f, paint(20f, ink, true, Paint.Align.RIGHT))
                    return top + maxOf(lh, 48f) + 26f
                }
                TemplateId.MINIMAL -> {
                    c.drawText(title().lowercase().replaceFirstChar { it.uppercase() }, left, top + 30f, paint(30f, ink))
                    c.drawText(doc.number, left, top + 48f, paint(10.5f, muted))
                    val lh = drawLogo(right, top, 130f, 54f, alignRight = true)
                    if (lh == 0f) c.drawText(co.name, right, top + 20f, paint(13f, ink, true, Paint.Align.RIGHT))
                    return top + maxOf(lh, 54f) + 30f
                }
                TemplateId.EXECUTIVE -> {
                    val lh = drawLogo(left, top, 150f, 60f)
                    if (lh == 0f) c.drawText(co.name.ifBlank { "Your company" }, left, top + 22f, paint(20f, ink, true))
                    c.drawText(title(), right, top + 22f, paint(22f, accent, true, Paint.Align.RIGHT).apply { letterSpacing = 0.12f })
                    // Framed amount due — outline only, no fill.
                    val boxTop = top + 32f
                    val bw = 170f
                    val r = RectF(right - bw, boxTop, right, boxTop + 40f)
                    c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = accent; strokeWidth = 1f })
                    val lbl = L(if (doc.type == DocType.INVOICE) "Amount due" else "Total")
                    c.drawText(lbl, r.left + 10f, r.top + 14f, paint(8.5f, muted))
                    c.drawText(fmtMoney(if (doc.type == DocType.INVOICE) doc.balance else doc.total, cur), r.right - 10f, r.top + 32f, paint(14f, ink, true, Paint.Align.RIGHT))
                    return maxOf(top + lh, boxTop + 40f) + 24f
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
            val pg = if (totalPages > 0) "${L("Page")} $pageNo ${L("of")} $totalPages" else "${L("Page")} $pageNo"
            c.drawText(pg, right, fy, paint(7.5f, muted, align = Paint.Align.RIGHT))
        }

        fun block(label: String, lines: List<String>, x: Float, top: Float, width: Float, alignRight: Boolean = false): Float {
            val al = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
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
                    cu.taxId.takeIf { it.isNotBlank() }?.let { "${co.taxIdLabel}: $it" })
            val y1 = block(L("From"), from, left, y, colW - 12f)
            val y2 = block(L(if (doc.type == DocType.QUOTE || doc.type == DocType.PROPOSAL) "Prepared for" else "Bill to"), to, left + colW, y, colW - 12f)
            // Details column
            val meta = mutableListOf<Pair<String, String>>()
            meta += L("${doc.type.title} no.") to doc.number
            meta += L("Date") to fmtDate(doc.issueDate)
            when (doc.type) {
                DocType.INVOICE -> meta += L("Due date") to fmtDate(doc.dueDate)
                DocType.QUOTE, DocType.PROPOSAL -> meta += L("Valid until") to fmtDate(doc.dueDate)
                DocType.CREDIT_NOTE -> {}
            }
            doc.deliveryDate?.let { meta += L("Delivery date") to fmtDate(it) }
            if (doc.reference.isNotBlank()) meta += L("Reference") to doc.reference
            c.drawText(L("Details").uppercase(), right, y, paint(7.5f, accent, true, Paint.Align.RIGHT).apply { letterSpacing = 0.15f })
            var yy = y + 15f
            meta.forEach { (k, v) ->
                c.drawText(k, right - 92f, yy, paint(9f, muted, align = Paint.Align.RIGHT))
                c.drawText(v, right, yy, paint(9f, ink, true, Paint.Align.RIGHT))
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
            val hp = paint(8f, if (tpl == TemplateId.MINIMAL) muted else accent, true)
            val hpR = paint(8f, hp.color, true, Paint.Align.RIGHT)
            when (tpl) {
                TemplateId.MODERN -> c.drawRect(left, y - 12f, right, y + 7f, Paint().apply { color = (accent and 0x00FFFFFF) or 0x12000000 })
                TemplateId.CLASSIC, TemplateId.EXECUTIVE -> { line(left, y - 12f, right, y - 12f, accent, 0.9f); line(left, y + 7f, right, y + 7f, accent, 0.9f) }
                TemplateId.MINIMAL -> line(left, y + 7f, right, y + 7f, ink, 0.6f)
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

        fun table() {
            ensure(60f)
            tableHeader()
            val dp = paint(9.5f, ink, true)
            val sp = paint(8.5f, muted)
            val np = paint(9.5f, ink, align = Paint.Align.RIGHT)
            val descW = xQty - left - 50f
            doc.items.forEach { item ->
                val dl = wrap(item.description.ifBlank { "—" }, dp, descW)
                val sl = if (item.details.isBlank()) emptyList() else wrap(item.details, sp, descW)
                val disc = if (item.discountPct > 0) listOf("${L("Discount")} ${fmtNum(item.discountPct)}%") else emptyList()
                val h = dl.size * 13f + (sl.size + disc.size) * 11.5f + 12f
                ensure(h, repeatHeader = true)
                val top = y
                dl.forEach { l -> c.drawText(l, left + 4f, y, dp); y += 13f }
                (sl + disc).forEach { l -> c.drawText(l, left + 4f, y, sp); y += 11.5f }
                c.drawText(fmtQty(item.qty) + if (item.unit.isNotBlank()) " ${item.unit}" else "", xQty, top, np)
                c.drawText(fmtNum(item.unitPrice), xPrice, top, np)
                c.drawText(if (item.taxRate == 0.0) "0%" else "${fmtQty(item.taxRate)}%", xTax, top, np)
                c.drawText(fmtNum(item.net), right - 4f, top, paint(9.5f, ink, true, Paint.Align.RIGHT))
                y += 2f
                line(left, y, right, y)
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
            ensure(rows.size * 15f + 70f)
            val lx = right - 220f
            rows.forEach { (k, v, _) ->
                c.drawText(k, lx, y, paint(9.5f, muted))
                c.drawText(v, right - 4f, y, paint(9.5f, ink, align = Paint.Align.RIGHT))
                y += 15f
            }
            y += 4f
            // Grand total
            val totalLabel = L(if (doc.type == DocType.CREDIT_NOTE) "Total credit" else "Total")
            when (tpl) {
                TemplateId.CLASSIC -> {
                    val r = RectF(lx - 8f, y - 6f, right, y + 22f)
                    c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = accent; strokeWidth = 1.1f })
                    c.drawText(totalLabel, lx, y + 13f, paint(11f, accent, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 6f, y + 13f, paint(12.5f, ink, true, Paint.Align.RIGHT))
                    y += 36f
                }
                TemplateId.MODERN -> {
                    line(lx, y - 4f, right, y - 4f, accent, 1.2f)
                    c.drawText(totalLabel, lx, y + 14f, paint(11f, ink, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 4f, y + 16f, paint(16f, accent, true, Paint.Align.RIGHT))
                    y += 34f
                }
                TemplateId.MINIMAL, TemplateId.EXECUTIVE -> {
                    line(lx, y - 4f, right, y - 4f, ink, 0.8f)
                    c.drawText(totalLabel, lx, y + 13f, paint(11f, ink, true))
                    c.drawText(fmtMoney(doc.total, cur), right - 4f, y + 14f, paint(13.5f, ink, true, Paint.Align.RIGHT))
                    line(lx, y + 22f, right, y + 22f, ink, 0.8f)
                    y += 36f
                }
            }
            if (doc.type == DocType.INVOICE && doc.paid > 0.005) {
                c.drawText(L("Paid"), lx, y, paint(9.5f, muted))
                c.drawText("−" + fmtMoney(doc.paid, cur), right - 4f, y, paint(9.5f, ink, align = Paint.Align.RIGHT))
                y += 15f
                c.drawText(L("Amount due"), lx, y, paint(10.5f, ink, true))
                c.drawText(fmtMoney(doc.balance, cur), right - 4f, y, paint(11f, ink, true, Paint.Align.RIGHT))
                y += 18f
            }
            if (doc.type == DocType.INVOICE && doc.total > 0 && doc.balance <= 0.005) stamp(L("PAID"), Color.rgb(22, 128, 61))
        }

        /** Outline-only stamp, rotated slightly — no ink-heavy fill. */
        fun stamp(text: String, color: Int) {
            val p = paint(26f, color, true).apply { letterSpacing = 0.2f }
            val w = p.measureText(text) + 24f
            c.save()
            c.rotate(-12f, left + 90f, y - 40f)
            val r = RectF(left + 20f, y - 70f, left + 20f + w, y - 30f)
            c.drawRoundRect(r, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; this.color = color; strokeWidth = 2f })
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
            listOf(L("Notes") to doc.notes, L("Terms & conditions") to doc.terms).forEach { (label, txt) ->
                if (txt.isBlank()) return@forEach
                ensure(34f)
                c.drawText(label.uppercase(), left, y, paint(7.5f, accent, true).apply { letterSpacing = 0.15f })
                y += 14f
                val p = paint(9f, ink)
                wrap(txt, p, right - left).forEach { l -> ensure(13f); c.drawText(l, left, y, p); y += 12.5f }
                y += 10f
            }
            if (doc.type == DocType.QUOTE || doc.type == DocType.PROPOSAL) {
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
