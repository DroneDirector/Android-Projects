package com.dronedirector.ledgerly.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.dronedirector.ledgerly.core.pdf.Align
import com.dronedirector.ledgerly.core.pdf.Cnv
import com.dronedirector.ledgerly.core.pdf.PdfDoc
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import com.dronedirector.ledgerly.core.pdf.PdfImage
import com.dronedirector.ledgerly.core.pdf.Pnt
import com.dronedirector.ledgerly.core.pdf.Rect
import java.io.OutputStream

/** The shared PDF layouts drawn with Android's own PDF engine. */
object AndroidPdf : PdfFactory {
    override fun create(): PdfDoc = Doc()

    override fun image(bytes: ByteArray): PdfImage? =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { PdfImage(it.width, it.height, it) }

    private fun paint(p: Pnt) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = p.color
        textSize = p.size
        letterSpacing = p.letterSpacing
        val face = if (p.serif) Typeface.SERIF else Typeface.SANS_SERIF
        typeface = Typeface.create(face, if (p.bold) Typeface.BOLD else Typeface.NORMAL)
        textAlign = when (p.align) { Align.RIGHT -> Paint.Align.RIGHT; Align.CENTER -> Paint.Align.CENTER; else -> Paint.Align.LEFT }
        style = if (p.stroke) Paint.Style.STROKE else Paint.Style.FILL
        strokeWidth = p.strokeWidth
    }

    private class C(val c: Canvas) : Cnv {
        override fun drawText(text: String, x: Float, y: Float, p: Pnt) = c.drawText(text, x, y, paint(p).apply { style = Paint.Style.FILL })
        override fun measureText(text: String, p: Pnt): Float = paint(p).measureText(text)
        override fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Pnt) = c.drawLine(x1, y1, x2, y2, paint(p))
        override fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Pnt) = c.drawRect(l, t, r, b, paint(p))
        override fun drawRoundRect(r: Rect, radius: Float, p: Pnt) = c.drawRoundRect(RectF(r.left, r.top, r.right, r.bottom), radius, radius, paint(p))
        override fun drawImage(img: PdfImage, r: Rect) =
            c.drawBitmap(img.handle as Bitmap, null, RectF(r.left, r.top, r.right, r.bottom), Paint(Paint.FILTER_BITMAP_FLAG))
        override fun save() { c.save() }
        override fun rotate(degrees: Float, px: Float, py: Float) = c.rotate(degrees, px, py)
        override fun restore() = c.restore()
    }

    private class Doc : PdfDoc {
        val pdf = PdfDocument()
        var page: PdfDocument.Page? = null
        var n = 0
        override fun startPage(width: Float, height: Float): Cnv {
            n++
            val p = pdf.startPage(PdfDocument.PageInfo.Builder(width.toInt(), height.toInt(), n).create())
            page = p
            p.canvas.drawColor(android.graphics.Color.WHITE)
            return C(p.canvas)
        }
        override fun finishPage() { page?.let { pdf.finishPage(it) }; page = null }
        override fun writeTo(out: OutputStream) = pdf.writeTo(out)
        override fun close() = pdf.close()
    }
}
