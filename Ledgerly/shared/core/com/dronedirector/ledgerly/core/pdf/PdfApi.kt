package com.dronedirector.ledgerly.core.pdf

import java.io.OutputStream

/**
 * A tiny drawing API for A4 PDF pages (points, origin top-left, y = text baseline).
 * Android draws it with android.graphics.pdf; the PC version with Apache PDFBox — so invoices
 * and reports look the same on both.
 */
enum class Align { LEFT, RIGHT, CENTER }

class Pnt(
    var size: Float = 10f,
    var color: Int = 0xFF000000.toInt(),
    var bold: Boolean = false,
    var serif: Boolean = false,
    var align: Align = Align.LEFT,
    var letterSpacing: Float = 0f, // in em, like Android's Paint.letterSpacing
    var stroke: Boolean = false,
    var strokeWidth: Float = 1f,
)

data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** A decoded image ready to draw (platform handle inside). */
class PdfImage(val width: Int, val height: Int, val handle: Any)

interface Cnv {
    fun drawText(text: String, x: Float, y: Float, p: Pnt)
    fun measureText(text: String, p: Pnt): Float
    fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Pnt)
    fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Pnt)
    fun drawRoundRect(r: Rect, radius: Float, p: Pnt)
    fun drawImage(img: PdfImage, r: Rect)
    fun save()
    fun rotate(degrees: Float, px: Float, py: Float)
    fun restore()
}

interface PdfDoc {
    fun startPage(width: Float, height: Float): Cnv
    fun finishPage()
    fun writeTo(out: OutputStream)
    fun close()
}

interface PdfFactory {
    fun create(): PdfDoc
    fun image(bytes: ByteArray): PdfImage?
}

fun rgb(r: Int, g: Int, b: Int): Int = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

/** [color] mixed with white — light tints without transparency (prints the same everywhere). */
fun tint(color: Int, amount: Float): Int {
    fun ch(shift: Int) = (((color shr shift) and 0xFF) * amount + 255 * (1 - amount)).toInt().coerceIn(0, 255)
    return rgb(ch(16), ch(8), ch(0))
}

const val WHITE: Int = -1
