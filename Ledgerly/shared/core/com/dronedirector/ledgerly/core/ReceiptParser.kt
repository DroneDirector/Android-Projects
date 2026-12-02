package com.dronedirector.ledgerly.core

import java.time.LocalDate

/**
 * Pulls the supplier, date, total and tax (MVG / moms / VAT) out of a receipt's text.
 * The text comes from the phone's on-device text recognition; the user checks the result.
 * Understands Faroese, Danish, Norwegian, Swedish, Icelandic, German and English receipts.
 */
object ReceiptParser {
    data class Guess(val vendor: String?, val date: Long?, val total: Double?, val tax: Double?)

    private val totalWords = listOf(
        "at gjalda", "samtals", "í alt", "i alt", "total", "totalt", "til betaling", "at betale", "beløb", "belob",
        "sum", "amount due", "grand total", "summa", "att betala", "samtals kr", "gesamt", "endbetrag", "upphæð",
    )
    private val taxWords = listOf("mvg", "moms", "vat", "mva", "mvsk", "mwst", "ust", "skattur", "tax", "virðisauk")
    private val skipWords = totalWords + taxWords + listOf("kvittering", "kvittan", "receipt", "faktura", "invoice", "kort", "card", "dato", "date", "tlf", "tel")

    // 1.234,56 · 1 234,56 · 1,234.56 · 1234.56 · 1234,56 · 12,-
    private val num = Regex("""(?<![\d.,])(\d{1,3}(?:[ .,']\d{3})+|\d+)(?:[.,](\d{2}))?(?:,-)?(?![\d])""")

    private fun amounts(line: String): List<Double> = num.findAll(line).mapNotNull { m ->
        val whole = m.groupValues[1].replace(Regex("[ .,']"), "")
        val dec = m.groupValues[2]
        (if (dec.isNotEmpty()) "$whole.$dec" else whole).toDoubleOrNull()
    }.filter { it in 0.01..10_000_000.0 }.toList()

    private fun hasDecimals(line: String) = Regex("""\d[.,]\d{2}(?!\d)""").containsMatchIn(line)

    fun parse(text: String): Guess {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val lower = lines.map { it.lowercase() }

        // Total: the last amount on a line that says total; otherwise the largest money amount.
        var total: Double? = null
        lower.forEachIndexed { i, l ->
            if (totalWords.any { l.contains(it) } && taxWords.none { l.contains(it) }) {
                val a = amounts(lines[i]).ifEmpty { lines.getOrNull(i + 1)?.let { amounts(it) } ?: emptyList() }
                a.maxOrNull()?.let { if (total == null || it > total!!) total = it }
            }
        }
        if (total == null) total = lines.filter { hasDecimals(it) }.flatMap { amounts(it) }.maxOrNull()

        // Tax: an amount on a tax line that is smaller than the total.
        var tax: Double? = null
        lower.forEachIndexed { i, l ->
            if (taxWords.any { Regex("\\b$it").containsMatchIn(l) }) {
                val a = amounts(lines[i]).filter { v -> total == null || v < total!! }
                    .filterNot { it == 25.0 || it == 12.5 || it == 20.0 } // the rate itself, not the amount
                a.maxOrNull()?.let { tax = it }
            }
        }

        return Guess(vendor(lines), date(text), total?.let { r2(it) }, tax?.let { r2(it) })
    }

    private fun vendor(lines: List<String>): String? = lines.take(6).firstOrNull { l ->
        val letters = l.count { it.isLetter() }
        letters >= 3 && letters >= l.length * 0.6 && skipWords.none { l.lowercase().contains(it) }
    }?.take(60)

    private fun date(text: String): Long? {
        val now = LocalDate.now()
        fun ok(y: Int, m: Int, d: Int): Long? = runCatching { LocalDate.of(y, m, d) }.getOrNull()
            ?.takeIf { !it.isAfter(now.plusDays(1)) && it.isAfter(now.minusYears(10)) }?.toEpochDay()
        Regex("""\b(20\d{2})[-./](\d{1,2})[-./](\d{1,2})\b""").find(text)?.let { m ->
            ok(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it }
        }
        Regex("""\b(\d{1,2})[-./](\d{1,2})[-./](\d{2,4})\b""").findAll(text).forEach { m ->
            var y = m.groupValues[3].toInt(); if (y < 100) y += 2000
            ok(y, m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { return it }
        }
        return null
    }
}
