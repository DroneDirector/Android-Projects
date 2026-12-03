package com.dronedirector.ledgerly.desktop

import com.dronedirector.ledgerly.core.pdf.Align
import com.dronedirector.ledgerly.core.pdf.Cnv
import com.dronedirector.ledgerly.core.pdf.PdfDoc
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import com.dronedirector.ledgerly.core.pdf.PdfImage
import com.dronedirector.ledgerly.core.pdf.Pnt
import com.dronedirector.ledgerly.core.pdf.Rect
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.util.Matrix
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.io.OutputStream
import javax.imageio.ImageIO

/** The shared PDF layouts drawn with Apache PDFBox (Windows fonts embedded, so Faroese letters print correctly). */
object PdfBoxPdf : PdfFactory {
    override fun create(): PdfDoc = Doc()

    override fun image(bytes: ByteArray): PdfImage? =
        runCatching { ImageIO.read(ByteArrayInputStream(bytes)) }.getOrNull()?.let { PdfImage(it.width, it.height, it) }

    private val fontDir = File(System.getenv("WINDIR") ?: "C:\\Windows", "Fonts")

    private class Doc : PdfDoc {
        val doc = PDDocument()
        var stream: PDPageContentStream? = null
        var h = 842f
        private val fonts = HashMap<String, PDFont>()
        private val images = HashMap<Any, PDImageXObject>()

        fun font(p: Pnt): PDFont {
            val key = (if (p.serif) "s" else "n") + (if (p.bold) "b" else "")
            return fonts.getOrPut(key) {
                val file = when (key) {
                    "n" -> "arial.ttf"; "nb" -> "arialbd.ttf"; "s" -> "times.ttf"; else -> "timesbd.ttf"
                }
                runCatching { PDType0Font.load(doc, File(fontDir, file)) as PDFont }.getOrElse {
                    PDType1Font(
                        when (key) {
                            "n" -> Standard14Fonts.FontName.HELVETICA; "nb" -> Standard14Fonts.FontName.HELVETICA_BOLD
                            "s" -> Standard14Fonts.FontName.TIMES_ROMAN; else -> Standard14Fonts.FontName.TIMES_BOLD
                        }
                    )
                }
            }
        }

        /** Characters the font can't draw are swapped for close ones instead of failing. */
        fun safe(f: PDFont, s: String): String = buildString {
            s.forEach { ch ->
                val ok = runCatching { f.encode(ch.toString()); true }.getOrDefault(false)
                append(if (ok) ch else when (ch) { '−' -> '-'; '‹' -> '<'; '›' -> '>'; else -> '?' })
            }
        }

        fun width(p: Pnt, text: String): Float {
            val f = font(p)
            val w = runCatching { f.getStringWidth(safe(f, text)) / 1000f * p.size }.getOrDefault(text.length * p.size * 0.5f)
            return w + p.letterSpacing * p.size * text.length
        }

        override fun startPage(width: Float, height: Float): Cnv {
            val page = PDPage(PDRectangle(width, height))
            doc.addPage(page)
            h = height
            val cs = PDPageContentStream(doc, page)
            stream = cs
            return C(this, cs)
        }

        override fun finishPage() { stream?.close(); stream = null }
        override fun writeTo(out: OutputStream) = doc.save(out)
        override fun close() = doc.close()

        fun xobject(img: PdfImage): PDImageXObject =
            images.getOrPut(img.handle) { LosslessFactory.createFromImage(doc, img.handle as BufferedImage) }
    }

    private class C(val d: Doc, val cs: PDPageContentStream) : Cnv {
        private fun y(v: Float) = d.h - v
        private fun color(c: Int, stroke: Boolean) {
            val r = ((c shr 16) and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val b = (c and 0xFF) / 255f
            if (stroke) cs.setStrokingColor(r, g, b) else cs.setNonStrokingColor(r, g, b)
        }

        override fun drawText(text: String, x: Float, y: Float, p: Pnt) {
            if (text.isEmpty()) return
            val f = d.font(p)
            val t = d.safe(f, text)
            val w = d.width(p, text)
            cs.beginText()
            cs.setFont(f, p.size)
            color(p.color, false)
            cs.setCharacterSpacing(p.letterSpacing * p.size)
            cs.newLineAtOffset(when (p.align) { Align.RIGHT -> x - w; Align.CENTER -> x - w / 2f; else -> x }, y(y))
            cs.showText(t)
            cs.endText()
            cs.setCharacterSpacing(0f)
        }

        override fun measureText(text: String, p: Pnt): Float = d.width(p, text)

        override fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Pnt) {
            color(p.color, true); cs.setLineWidth(p.strokeWidth)
            cs.moveTo(x1, y(y1)); cs.lineTo(x2, y(y2)); cs.stroke()
        }

        override fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Pnt) {
            cs.addRect(l, y(b), r - l, b - t)
            if (p.stroke) { color(p.color, true); cs.setLineWidth(p.strokeWidth); cs.stroke() } else { color(p.color, false); cs.fill() }
        }

        override fun drawRoundRect(r: Rect, radius: Float, p: Pnt) {
            val k = 0.5523f * radius
            val l = r.left; val rt = r.right; val top = y(r.top); val bot = y(r.bottom)
            cs.moveTo(l + radius, bot)
            cs.lineTo(rt - radius, bot); cs.curveTo(rt - radius + k, bot, rt, bot + radius - k, rt, bot + radius)
            cs.lineTo(rt, top - radius); cs.curveTo(rt, top - radius + k, rt - radius + k, top, rt - radius, top)
            cs.lineTo(l + radius, top); cs.curveTo(l + radius - k, top, l, top - radius + k, l, top - radius)
            cs.lineTo(l, bot + radius); cs.curveTo(l, bot + radius - k, l + radius - k, bot, l + radius, bot)
            cs.closePath()
            if (p.stroke) { color(p.color, true); cs.setLineWidth(p.strokeWidth); cs.stroke() } else { color(p.color, false); cs.fill() }
        }

        override fun drawImage(img: PdfImage, r: Rect) {
            cs.drawImage(d.xobject(img), r.left, y(r.bottom), r.right - r.left, r.bottom - r.top)
        }

        override fun save() = cs.saveGraphicsState()
        override fun rotate(degrees: Float, px: Float, py: Float) {
            // The page's y axis points up, so a clockwise turn on screen is negative here.
            val rad = Math.toRadians(-degrees.toDouble())
            cs.transform(Matrix.getTranslateInstance(px, y(py)))
            cs.transform(Matrix.getRotateInstance(rad, 0f, 0f))
            cs.transform(Matrix.getTranslateInstance(-px, -y(py)))
        }
        override fun restore() = cs.restoreGraphicsState()
    }
}
