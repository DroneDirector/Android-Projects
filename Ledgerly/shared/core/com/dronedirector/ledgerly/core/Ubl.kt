package com.dronedirector.ledgerly.core

import java.time.LocalDate
import java.util.Locale

/**
 * E-invoice export in Peppol BIS Billing 3.0 (UBL 2.1, EN 16931) — the European standard that
 * NemHandel, Peppol access points and most accounting systems can read.
 */
object Ubl {
    private fun x(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun a(v: Double) = String.format(Locale.US, "%.2f", v)
    private fun q(v: Double) = String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')
    private fun date(d: Long) = LocalDate.ofEpochDay(d).toString()

    private fun unitCode(u: String): String = when (u.trim().lowercase()) {
        "pcs", "pc", "stk", "stk.", "piece", "pieces", "petti" -> "H87"
        "hour", "hours", "h", "t", "time", "timer", "tímar", "tími" -> "HUR"
        "day", "days", "dag", "dage", "dagar" -> "DAY"
        "km" -> "KMT"
        "kg" -> "KGM"
        "m" -> "MTR"
        "month", "måned", "mánaður" -> "MON"
        else -> "C62"
    }

    private fun taxCat(rate: Double) = if (rate > 0) "S" else "Z"

    private fun endpoint(id: String): String? {
        val t = id.trim(); if (t.isBlank()) return null
        val (scheme, value) = if (":" in t) t.substringBefore(":") to t.substringAfter(":")
        else (if (t.length == 13 && t.all { it.isDigit() }) "0088" else "0184") to t
        return """<cbc:EndpointID schemeID="${x(scheme)}">${x(value)}</cbc:EndpointID>"""
    }

    private fun address(addr: String, country: String): String {
        val lines = addr.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        val last = lines.lastOrNull() ?: ""
        val m = Regex("""^(\d{3,5})\s+(.+)$""").find(last)
        val street = lines.dropLast(if (m != null) 1 else 0).firstOrNull() ?: ""
        val extra = lines.dropLast(if (m != null) 1 else 0).drop(1).joinToString(", ")
        return buildString {
            append("<cac:PostalAddress>")
            if (street.isNotBlank()) append("<cbc:StreetName>${x(street)}</cbc:StreetName>")
            if (extra.isNotBlank()) append("<cbc:AdditionalStreetName>${x(extra)}</cbc:AdditionalStreetName>")
            if (m != null) append("<cbc:CityName>${x(m.groupValues[2])}</cbc:CityName><cbc:PostalZone>${x(m.groupValues[1])}</cbc:PostalZone>")
            append("<cac:Country><cbc:IdentificationCode>${x(country.ifBlank { "FO" }.uppercase())}</cbc:IdentificationCode></cac:Country>")
            append("</cac:PostalAddress>")
        }
    }

    private fun party(name: String, addr: String, country: String, taxId: String, email: String, phone: String, peppol: String, contact: String) = buildString {
        append("<cac:Party>")
        endpoint(peppol)?.let { append(it) }
        append("<cac:PartyName><cbc:Name>${x(name)}</cbc:Name></cac:PartyName>")
        append(address(addr, country))
        if (taxId.isNotBlank()) append("<cac:PartyTaxScheme><cbc:CompanyID>${x(taxId)}</cbc:CompanyID><cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:PartyTaxScheme>")
        append("<cac:PartyLegalEntity><cbc:RegistrationName>${x(name)}</cbc:RegistrationName></cac:PartyLegalEntity>")
        if (email.isNotBlank() || phone.isNotBlank() || contact.isNotBlank()) {
            append("<cac:Contact>")
            if (contact.isNotBlank()) append("<cbc:Name>${x(contact)}</cbc:Name>")
            if (phone.isNotBlank()) append("<cbc:Telephone>${x(phone)}</cbc:Telephone>")
            if (email.isNotBlank()) append("<cbc:ElectronicMail>${x(email)}</cbc:ElectronicMail>")
            append("</cac:Contact>")
        }
        append("</cac:Party>")
    }

    fun xml(st: Store, d: Doc): String {
        val co = st.company
        val cu = st.customer(d.customerId)
        val credit = d.type == DocType.CREDIT_NOTE
        val root = if (credit) "CreditNote" else "Invoice"
        val cur = d.currency
        val lineTotal = d.subtotal
        val rates = d.items.groupBy { it.taxRate }
        val discountByRate = rates.mapValues { (_, l) -> r2(l.sumOf { it.net } * d.discountPct / 100.0) }
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        sb.append("""<$root xmlns="urn:oasis:names:specification:ubl:schema:xsd:$root-2" """)
        sb.append("""xmlns:cac="urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2" """)
        sb.append("""xmlns:cbc="urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2">""")
        sb.append("<cbc:CustomizationID>urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0</cbc:CustomizationID>")
        sb.append("<cbc:ProfileID>urn:fdc:peppol.eu:2017:poacc:billing:01:1.0</cbc:ProfileID>")
        sb.append("<cbc:ID>${x(d.number)}</cbc:ID>")
        sb.append("<cbc:IssueDate>${date(d.issueDate)}</cbc:IssueDate>")
        if (!credit) sb.append("<cbc:DueDate>${date(d.dueDate)}</cbc:DueDate>")
        sb.append(if (credit) "<cbc:CreditNoteTypeCode>381</cbc:CreditNoteTypeCode>" else "<cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>")
        if (d.notes.isNotBlank()) sb.append("<cbc:Note>${x(d.notes)}</cbc:Note>")
        sb.append("<cbc:DocumentCurrencyCode>${x(cur)}</cbc:DocumentCurrencyCode>")
        if (cur != co.currency) sb.append("<cbc:TaxCurrencyCode>${x(co.currency)}</cbc:TaxCurrencyCode>")
        sb.append("<cbc:BuyerReference>${x(d.reference.ifBlank { cu?.contact?.ifBlank { null } ?: d.number })}</cbc:BuyerReference>")
        if (credit && d.reference.isNotBlank()) sb.append("<cac:BillingReference><cac:InvoiceDocumentReference><cbc:ID>${x(d.reference)}</cbc:ID></cac:InvoiceDocumentReference></cac:BillingReference>")
        sb.append("<cac:AccountingSupplierParty>")
        sb.append(party(co.name, co.address, co.countryCode, co.taxId, co.email, co.phone, co.peppolId, ""))
        sb.append("</cac:AccountingSupplierParty>")
        sb.append("<cac:AccountingCustomerParty>")
        sb.append(party(cu?.name ?: "", cu?.address ?: "", cu?.countryCode?.ifBlank { null } ?: co.countryCode, cu?.taxId ?: "",
            cu?.email ?: "", cu?.phone ?: "", cu?.peppolId ?: "", cu?.contact ?: ""))
        sb.append("</cac:AccountingCustomerParty>")
        d.deliveryDate?.let { sb.append("<cac:Delivery><cbc:ActualDeliveryDate>${date(it)}</cbc:ActualDeliveryDate></cac:Delivery>") }
        if (!credit && (co.iban.isNotBlank() || co.accountNo.isNotBlank())) {
            sb.append("<cac:PaymentMeans><cbc:PaymentMeansCode>${if (co.iban.isNotBlank()) "58" else "31"}</cbc:PaymentMeansCode>")
            sb.append("<cbc:PaymentID>${x(d.number)}</cbc:PaymentID>")
            sb.append("<cac:PayeeFinancialAccount><cbc:ID>${x(co.iban.ifBlank { co.accountNo }.replace(" ", ""))}</cbc:ID>")
            if (co.bankName.isNotBlank()) sb.append("<cbc:Name>${x(co.bankName)}</cbc:Name>")
            if (co.swift.isNotBlank()) sb.append("<cac:FinancialInstitutionBranch><cbc:ID>${x(co.swift)}</cbc:ID></cac:FinancialInstitutionBranch>")
            sb.append("</cac:PayeeFinancialAccount></cac:PaymentMeans>")
        }
        if (d.terms.isNotBlank()) sb.append("<cac:PaymentTerms><cbc:Note>${x(d.terms)}</cbc:Note></cac:PaymentTerms>")
        discountByRate.filter { it.value > 0 }.forEach { (rate, amt) ->
            sb.append("<cac:AllowanceCharge><cbc:ChargeIndicator>false</cbc:ChargeIndicator><cbc:AllowanceChargeReason>Discount</cbc:AllowanceChargeReason>")
            sb.append("""<cbc:Amount currencyID="$cur">${a(amt)}</cbc:Amount>""")
            sb.append("<cac:TaxCategory><cbc:ID>${taxCat(rate)}</cbc:ID><cbc:Percent>${q(rate)}</cbc:Percent><cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:TaxCategory>")
            sb.append("</cac:AllowanceCharge>")
        }
        // Tax
        sb.append("""<cac:TaxTotal><cbc:TaxAmount currencyID="$cur">${a(d.tax)}</cbc:TaxAmount>""")
        rates.forEach { (rate, l) ->
            val base = r2(l.sumOf { it.net } - (discountByRate[rate] ?: 0.0))
            sb.append("<cac:TaxSubtotal>")
            sb.append("""<cbc:TaxableAmount currencyID="$cur">${a(base)}</cbc:TaxableAmount>""")
            sb.append("""<cbc:TaxAmount currencyID="$cur">${a(r2(base * rate / 100.0))}</cbc:TaxAmount>""")
            sb.append("<cac:TaxCategory><cbc:ID>${taxCat(rate)}</cbc:ID><cbc:Percent>${q(rate)}</cbc:Percent>")
            if (rate == 0.0) sb.append("<cbc:TaxExemptionReason>Zero rated</cbc:TaxExemptionReason>")
            sb.append("<cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:TaxCategory></cac:TaxSubtotal>")
        }
        sb.append("</cac:TaxTotal>")
        if (cur != co.currency) sb.append("""<cac:TaxTotal><cbc:TaxAmount currencyID="${co.currency}">${a(d.toBase(d.tax))}</cbc:TaxAmount></cac:TaxTotal>""")
        val allowance = r2(discountByRate.values.sum())
        sb.append("<cac:LegalMonetaryTotal>")
        sb.append("""<cbc:LineExtensionAmount currencyID="$cur">${a(lineTotal)}</cbc:LineExtensionAmount>""")
        sb.append("""<cbc:TaxExclusiveAmount currencyID="$cur">${a(d.net)}</cbc:TaxExclusiveAmount>""")
        sb.append("""<cbc:TaxInclusiveAmount currencyID="$cur">${a(d.total)}</cbc:TaxInclusiveAmount>""")
        if (allowance > 0) sb.append("""<cbc:AllowanceTotalAmount currencyID="$cur">${a(allowance)}</cbc:AllowanceTotalAmount>""")
        if (!credit && d.paid > 0) sb.append("""<cbc:PrepaidAmount currencyID="$cur">${a(d.paid)}</cbc:PrepaidAmount>""")
        sb.append("""<cbc:PayableAmount currencyID="$cur">${a(if (credit) d.total else d.balance)}</cbc:PayableAmount>""")
        sb.append("</cac:LegalMonetaryTotal>")
        // Lines
        val lineTag = if (credit) "CreditNoteLine" else "InvoiceLine"
        val qtyTag = if (credit) "CreditedQuantity" else "InvoicedQuantity"
        d.items.forEachIndexed { i, li ->
            val price = if (li.qty != 0.0) li.net / li.qty else li.unitPrice
            sb.append("<cac:$lineTag><cbc:ID>${i + 1}</cbc:ID>")
            sb.append("""<cbc:$qtyTag unitCode="${unitCode(li.unit)}">${q(li.qty)}</cbc:$qtyTag>""")
            sb.append("""<cbc:LineExtensionAmount currencyID="$cur">${a(li.net)}</cbc:LineExtensionAmount>""")
            sb.append("<cac:Item>")
            if (li.details.isNotBlank()) sb.append("<cbc:Description>${x(li.details)}</cbc:Description>")
            sb.append("<cbc:Name>${x(li.description.ifBlank { "Item" }.take(120))}</cbc:Name>")
            st.products.firstOrNull { it.id == li.productId }?.sku?.takeIf { it.isNotBlank() }?.let {
                sb.append("<cac:SellersItemIdentification><cbc:ID>${x(it)}</cbc:ID></cac:SellersItemIdentification>")
            }
            sb.append("<cac:ClassifiedTaxCategory><cbc:ID>${taxCat(li.taxRate)}</cbc:ID><cbc:Percent>${q(li.taxRate)}</cbc:Percent><cac:TaxScheme><cbc:ID>VAT</cbc:ID></cac:TaxScheme></cac:ClassifiedTaxCategory>")
            sb.append("</cac:Item>")
            sb.append("""<cac:Price><cbc:PriceAmount currencyID="$cur">${q(r2x(price))}</cbc:PriceAmount></cac:Price>""")
            sb.append("</cac:$lineTag>")
        }
        sb.append("</$root>")
        return sb.toString()
    }

    private fun r2x(v: Double) = Math.round(v * 10000.0) / 10000.0
}
