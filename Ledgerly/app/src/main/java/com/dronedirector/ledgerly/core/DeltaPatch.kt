package com.dronedirector.ledgerly.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Inflater

/**
 * Delta updates: rebuilds a new app version from the installed one plus a small patch.
 *
 * The patch is a bsdiff (BSDIFF40) patch whose three blocks are stored zlib-compressed
 * instead of bzip2, so no extra library is needed (plain JVM — works for the PC version too).
 * The release build makes the patches (.github/scripts/make_delta.py).
 *
 * Layout: "LDGRDF01" | newSize i64 | ctrlLen i64 | diffLen i64 | zlib(ctrl) | zlib(diff) | zlib(extra)
 */
object DeltaPatch {
    private const val MAGIC = "LDGRDF01"

    fun apply(old: ByteArray, patch: ByteArray): ByteArray {
        require(patch.size >= 32 && String(patch, 0, 8, Charsets.US_ASCII) == MAGIC) { "Not a Ledgerly delta patch" }
        val h = ByteBuffer.wrap(patch, 8, 24).order(ByteOrder.LITTLE_ENDIAN)
        val newSize = h.long.toInt()
        val ctrlLen = h.long.toInt()
        val diffLen = h.long.toInt()
        val ctrl = inflate(patch, 32, ctrlLen)
        val diff = inflate(patch, 32 + ctrlLen, diffLen)
        val extra = inflate(patch, 32 + ctrlLen + diffLen, patch.size - 32 - ctrlLen - diffLen)

        val out = ByteArray(newSize)
        var oldPos = 0; var newPos = 0; var cp = 0; var dp = 0; var ep = 0
        while (newPos < newSize) {
            require(cp + 24 <= ctrl.size) { "Corrupt patch (control)" }
            val x = offtin(ctrl, cp); val y = offtin(ctrl, cp + 8); val z = offtin(ctrl, cp + 16)
            cp += 24
            require(x >= 0 && y >= 0 && newPos + x <= newSize && dp + x <= diff.size) { "Corrupt patch (diff)" }
            for (i in 0 until x) {
                val o = oldPos + i
                out[newPos + i] = (diff[dp + i] + (if (o >= 0 && o < old.size) old[o] else 0)).toByte()
            }
            dp += x; newPos += x; oldPos += x
            require(newPos + y <= newSize && ep + y <= extra.size) { "Corrupt patch (extra)" }
            System.arraycopy(extra, ep, out, newPos, y)
            ep += y; newPos += y
            oldPos += z
        }
        return out
    }

    fun sha256(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    /** bsdiff's signed 64-bit encoding: little-endian magnitude, sign in the top bit. */
    private fun offtin(b: ByteArray, off: Int): Int {
        var y = (b[off + 7].toLong() and 0x7F)
        for (i in 6 downTo 0) y = y * 256 + (b[off + i].toLong() and 0xFF)
        if (b[off + 7].toInt() and 0x80 != 0) y = -y
        return y.toInt()
    }

    private fun inflate(src: ByteArray, off: Int, len: Int): ByteArray {
        val inf = Inflater()
        inf.setInput(src, off, len)
        val bos = ByteArrayOutputStream(maxOf(len * 4, 1024))
        val buf = ByteArray(64 * 1024)
        while (!inf.finished()) {
            val n = inf.inflate(buf)
            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
            bos.write(buf, 0, n)
        }
        inf.end()
        return bos.toByteArray()
    }
}
