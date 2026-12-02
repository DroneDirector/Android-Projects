package com.dronedirector.ledgerly.core

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLEncoder
import java.util.Locale

/**
 * Online payment: MobilePay, PayPal and bank transfer — as links (for e-mails and sharing) and
 * QR codes (printed on invoices and shown on screen).
 */
object PayOptions {
    data class Option(val key: String, val title: String, val detail: String, val link: String?, val qr: String?)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    private fun amt(v: Double) = String.format(Locale.US, "%.2f", v)

    /** Payment options for [amount] in [currency] with reference [ref]. */
    fun options(co: Company, amount: Double, currency: String, ref: String, text: String = ref): List<Option> = buildList {
        val mp = co.mobilePay.filter { it.isDigit() }
        if (mp.isNotBlank()) {
            val link = "https://mobilepay.dk/send?phone=$mp&amount=${amt(amount)}&comment=${enc(text.take(25))}"
            add(Option("mobilepay", "MobilePay", "$mp · $ref", link, "mobilepay://send?phone=$mp&amount=${amt(amount)}&comment=${enc(text.take(25))}&lock=1"))
        }
        val pp = co.payPalMe.trim().removePrefix("https://").removePrefix("paypal.me/").removePrefix("www.paypal.me/").trim('/')
        if (pp.isNotBlank()) {
            val link = "https://paypal.me/$pp/${amt(amount)}${currency.uppercase()}"
            add(Option("paypal", "PayPal", "paypal.me/$pp", link, link))
        }
        val iban = co.iban.replace(" ", "").uppercase()
        if (co.bankQr && iban.length >= 15) {
            // EPC QR ("SEPA credit transfer") — banking apps fill in everything. The standard only supports EUR.
            val epc = if (currency.equals("EUR", true) && co.swift.isNotBlank())
                listOf("BCD", "002", "1", "SCT", co.swift.replace(" ", "").uppercase(), co.name.take(70), iban,
                    "EUR" + amt(amount), "", "", ref.take(140)).joinToString("\n") else null
            add(Option("bank", "Bank transfer", "IBAN $iban · ${ref}", null, epc))
        }
    }

    /** QR code as a square boolean matrix (true = dark). */
    fun qr(content: String, size: Int = 0): Array<BooleanArray> {
        val m = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8"))
        return Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y) } }
    }

    /** Text block for e-mails: "Pay online: …" lines. */
    fun emailText(co: Company, amount: Double, currency: String, ref: String): String {
        val o = options(co, amount, currency, ref).filter { it.link != null }
        if (o.isEmpty()) return ""
        return "\n\n" + o.joinToString("\n") { "${it.title}: ${it.link}" }
    }
}
