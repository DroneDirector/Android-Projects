package com.dronedirector.ledgerly.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * All of Ledgerly's data. Platform-neutral (no Android classes) so the same core can
 * drive a later Windows/PC version: the platform only supplies [dir] for attachments
 * and the [read]/[write] functions, which on Android encrypt the data with the
 * signed-in account's key (see Vault).
 */
class Store(
    val dir: File,
    private val read: () -> String?,
    private val write: (String) -> Unit,
) {

    var company by mutableStateOf(Company())
        private set
    var customers by mutableStateOf(listOf<Customer>())
        private set
    var docs by mutableStateOf(listOf<Doc>())
        private set
    var expenses by mutableStateOf(listOf<Expense>())
        private set

    init { load() }

    // ---------- company ----------
    fun saveCompany(c: Company) { company = c; persist() }

    // ---------- customers ----------
    fun customer(id: String): Customer? = customers.firstOrNull { it.id == id }

    fun saveCustomer(c: Customer) {
        customers = if (customers.any { it.id == c.id }) customers.map { if (it.id == c.id) c else it } else customers + c
        persist()
    }

    fun deleteCustomer(id: String) { customers = customers.filterNot { it.id == id }; persist() }

    // ---------- documents ----------
    fun doc(id: String): Doc? = docs.firstOrNull { it.id == id }

    fun nextNumber(type: DocType): String = when (type) {
        DocType.INVOICE -> company.invoicePrefix + company.nextInvoiceNo
        DocType.QUOTE -> company.quotePrefix + company.nextQuoteNo
        DocType.PROPOSAL -> company.proposalPrefix + company.nextProposalNo
        DocType.CREDIT_NOTE -> company.creditPrefix + company.nextCreditNo
    }

    private fun bumpNumber(type: DocType) {
        company = when (type) {
            DocType.INVOICE -> company.copy(nextInvoiceNo = company.nextInvoiceNo + 1)
            DocType.QUOTE -> company.copy(nextQuoteNo = company.nextQuoteNo + 1)
            DocType.PROPOSAL -> company.copy(nextProposalNo = company.nextProposalNo + 1)
            DocType.CREDIT_NOTE -> company.copy(nextCreditNo = company.nextCreditNo + 1)
        }
    }

    fun newDoc(type: DocType, customerId: String = ""): Doc {
        val c = company
        val due = when (type) {
            DocType.INVOICE, DocType.CREDIT_NOTE -> today() + c.paymentTermsDays
            else -> today() + c.quoteValidDays
        }
        return Doc(
            type = type, number = nextNumber(type), customerId = customerId, dueDate = due,
            notes = c.defaultNotes, terms = c.defaultTerms, template = c.template, currency = c.currency,
        )
    }

    /** Saves a document; a brand-new document takes its number and moves the counter on. */
    fun saveDoc(d: Doc) {
        val exists = docs.any { it.id == d.id }
        if (!exists && d.number == nextNumber(d.type)) bumpNumber(d.type)
        docs = if (exists) docs.map { if (it.id == d.id) d else it } else docs + d
        persist()
    }

    fun deleteDoc(id: String) { docs = docs.filterNot { it.id == id }; persist() }

    /** Turns an accepted quote or proposal into a new invoice with the same lines. */
    fun convertToInvoice(src: Doc): Doc {
        val inv = newDoc(DocType.INVOICE, src.customerId).copy(
            items = src.items.map { it.copy(id = newId()) }, discountPct = src.discountPct,
            reference = src.number, sourceId = src.id, template = src.template,
        )
        saveDoc(inv)
        saveDoc(src.copy(status = DocStatus.ACCEPTED))
        return inv
    }

    fun duplicate(src: Doc): Doc {
        val d = newDoc(src.type, src.customerId).copy(
            items = src.items.map { it.copy(id = newId()) }, discountPct = src.discountPct,
            intro = src.intro, notes = src.notes, terms = src.terms, template = src.template,
        )
        saveDoc(d)
        return d
    }

    // ---------- expenses ----------
    fun saveExpense(e: Expense) {
        expenses = if (expenses.any { it.id == e.id }) expenses.map { if (it.id == e.id) e else it } else expenses + e
        persist()
    }

    fun deleteExpense(id: String) { expenses = expenses.filterNot { it.id == id }; persist() }

    // ---------- files ----------
    fun logoFile(): File? = company.logoPath.takeIf { it.isNotBlank() }?.let { File(dir, File(it).name) }?.takeIf { it.exists() }

    fun importLogo(bytes: ByteArray) {
        val out = File(dir, "logo_${System.currentTimeMillis()}.img")
        out.writeBytes(bytes)
        logoFile()?.delete()
        saveCompany(company.copy(logoPath = out.name))
    }

    fun removeLogo() { logoFile()?.delete(); saveCompany(company.copy(logoPath = "")) }

    // ---------- unsaved edits (kept across app switches / process restarts) ----------
    fun docToJson(d: Doc): String = docJson(d).toString()
    fun docFromJson(s: String): Doc = parseDoc(JSONObject(s))
    fun customerToJson(c: Customer): String = customerJson(c).toString()
    fun customerFromJson(s: String): Customer = parseCustomer(JSONObject(s))
    fun companyToJson(c: Company): String = companyJson(c).toString()
    fun companyFromJson(s: String): Company = parseCompany(JSONObject(s))

    // ---------- JSON ----------
    fun exportJson(): String = JSONObject().apply {
        put("version", 1)
        put("company", companyJson(company))
        put("customers", JSONArray(customers.map { customerJson(it) }))
        put("docs", JSONArray(docs.map { docJson(it) }))
        put("expenses", JSONArray(expenses.map { expenseJson(it) }))
    }.toString(2)

    private fun persist() = write(exportJson())

    /** Replaces everything with the data from a backup (attachment paths are re-pointed to [dir]). */
    fun replaceAll(json: String) { loadFrom(json); persist() }

    private fun load() { read()?.let { runCatching { loadFrom(it) } } }

    private fun loadFrom(json: String) {
        run {
            val o = JSONObject(json)
            company = parseCompany(o.optJSONObject("company") ?: JSONObject())
            customers = o.optJSONArray("customers").objects().map { parseCustomer(it) }
            docs = o.optJSONArray("docs").objects().map { parseDoc(it) }
            expenses = o.optJSONArray("expenses").objects().map { parseExpense(it) }
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }

    private fun companyJson(c: Company) = JSONObject().apply {
        put("name", c.name); put("address", c.address); put("email", c.email); put("phone", c.phone)
        put("website", c.website); put("taxId", c.taxId); put("taxIdLabel", c.taxIdLabel); put("regNo", c.regNo); put("bankName", c.bankName)
        put("accountNo", c.accountNo); put("iban", c.iban); put("swift", c.swift); put("logoPath", c.logoPath)
        put("currency", c.currency); put("taxName", c.taxName); put("defaultTaxRate", c.defaultTaxRate)
        put("invoicePrefix", c.invoicePrefix); put("quotePrefix", c.quotePrefix)
        put("proposalPrefix", c.proposalPrefix); put("creditPrefix", c.creditPrefix)
        put("nextInvoiceNo", c.nextInvoiceNo); put("nextQuoteNo", c.nextQuoteNo)
        put("nextProposalNo", c.nextProposalNo); put("nextCreditNo", c.nextCreditNo)
        put("paymentTermsDays", c.paymentTermsDays); put("quoteValidDays", c.quoteValidDays)
        put("defaultNotes", c.defaultNotes); put("defaultTerms", c.defaultTerms)
        put("template", c.template); put("accent", c.accent)
        put("emailSubject", c.emailSubject); put("emailBody", c.emailBody); put("showDeliveryDate", c.showDeliveryDate)
    }

    private fun parseCompany(o: JSONObject): Company {
        val d = Company()
        return Company(
            name = o.optString("name"), address = o.optString("address"), email = o.optString("email"),
            phone = o.optString("phone"), website = o.optString("website"), taxId = o.optString("taxId"),
            taxIdLabel = o.optString("taxIdLabel", d.taxIdLabel), regNo = o.optString("regNo"), bankName = o.optString("bankName"), accountNo = o.optString("accountNo"),
            iban = o.optString("iban"), swift = o.optString("swift"), logoPath = o.optString("logoPath"),
            currency = o.optString("currency", d.currency), taxName = o.optString("taxName", d.taxName),
            defaultTaxRate = o.optDouble("defaultTaxRate", d.defaultTaxRate),
            invoicePrefix = o.optString("invoicePrefix", d.invoicePrefix),
            quotePrefix = o.optString("quotePrefix", d.quotePrefix),
            proposalPrefix = o.optString("proposalPrefix", d.proposalPrefix),
            creditPrefix = o.optString("creditPrefix", d.creditPrefix),
            nextInvoiceNo = o.optInt("nextInvoiceNo", d.nextInvoiceNo),
            nextQuoteNo = o.optInt("nextQuoteNo", d.nextQuoteNo),
            nextProposalNo = o.optInt("nextProposalNo", d.nextProposalNo),
            nextCreditNo = o.optInt("nextCreditNo", d.nextCreditNo),
            paymentTermsDays = o.optInt("paymentTermsDays", d.paymentTermsDays),
            quoteValidDays = o.optInt("quoteValidDays", d.quoteValidDays),
            defaultNotes = o.optString("defaultNotes", d.defaultNotes),
            defaultTerms = o.optString("defaultTerms", d.defaultTerms),
            template = o.optString("template", d.template),
            accent = o.optLong("accent", d.accent),
            emailSubject = o.optString("emailSubject", d.emailSubject),
            emailBody = o.optString("emailBody", d.emailBody),
            showDeliveryDate = o.optBoolean("showDeliveryDate", d.showDeliveryDate),
        )
    }

    private fun customerJson(c: Customer) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("contact", c.contact); put("email", c.email)
        put("phone", c.phone); put("address", c.address); put("taxId", c.taxId); put("notes", c.notes)
        put("created", c.created)
    }

    private fun parseCustomer(o: JSONObject) = Customer(
        id = o.optString("id", newId()), name = o.optString("name"), contact = o.optString("contact"),
        email = o.optString("email"), phone = o.optString("phone"), address = o.optString("address"),
        taxId = o.optString("taxId"), notes = o.optString("notes"), created = o.optLong("created", today()),
    )

    private fun docJson(d: Doc) = JSONObject().apply {
        put("id", d.id); put("type", d.type.name); put("number", d.number); put("customerId", d.customerId)
        put("issueDate", d.issueDate); put("dueDate", d.dueDate); d.deliveryDate?.let { put("deliveryDate", it) }
        put("reference", d.reference); put("status", d.status.name); put("discountPct", d.discountPct)
        put("intro", d.intro); put("notes", d.notes); put("terms", d.terms); put("template", d.template)
        put("currency", d.currency); put("sourceId", d.sourceId); put("created", d.created)
        put("items", JSONArray(d.items.map { i ->
            JSONObject().apply {
                put("id", i.id); put("description", i.description); put("details", i.details); put("qty", i.qty)
                put("unit", i.unit); put("unitPrice", i.unitPrice); put("taxRate", i.taxRate); put("discountPct", i.discountPct)
            }
        }))
        put("payments", JSONArray(d.payments.map { p ->
            JSONObject().apply { put("id", p.id); put("date", p.date); put("amount", p.amount); put("method", p.method); put("note", p.note) }
        }))
    }

    private fun parseDoc(o: JSONObject) = Doc(
        id = o.optString("id", newId()),
        type = runCatching { DocType.valueOf(o.optString("type")) }.getOrDefault(DocType.INVOICE),
        number = o.optString("number"), customerId = o.optString("customerId"),
        issueDate = o.optLong("issueDate", today()), dueDate = o.optLong("dueDate", today()),
        deliveryDate = if (o.has("deliveryDate")) o.optLong("deliveryDate") else null,
        reference = o.optString("reference"),
        status = runCatching { DocStatus.valueOf(o.optString("status")) }.getOrDefault(DocStatus.DRAFT),
        discountPct = o.optDouble("discountPct", 0.0), intro = o.optString("intro"), notes = o.optString("notes"),
        terms = o.optString("terms"), template = o.optString("template"), currency = o.optString("currency", "DKK"),
        sourceId = o.optString("sourceId"), created = o.optLong("created", System.currentTimeMillis()),
        items = o.optJSONArray("items").objects().map { i ->
            LineItem(
                id = i.optString("id", newId()), description = i.optString("description"), details = i.optString("details"),
                qty = i.optDouble("qty", 1.0), unit = i.optString("unit"), unitPrice = i.optDouble("unitPrice", 0.0),
                taxRate = i.optDouble("taxRate", 0.0), discountPct = i.optDouble("discountPct", 0.0),
            )
        },
        payments = o.optJSONArray("payments").objects().map { p ->
            Payment(
                id = p.optString("id", newId()), date = p.optLong("date", today()), amount = p.optDouble("amount", 0.0),
                method = p.optString("method"), note = p.optString("note"),
            )
        },
    )

    private fun expenseJson(e: Expense) = JSONObject().apply {
        put("id", e.id); put("date", e.date); put("vendor", e.vendor); put("category", e.category)
        put("description", e.description); put("amount", e.amount); put("taxAmount", e.taxAmount)
        put("method", e.method); put("receiptPaths", JSONArray(e.receiptPaths))
    }

    private fun parseExpense(o: JSONObject) = Expense(
        id = o.optString("id", newId()), date = o.optLong("date", today()), vendor = o.optString("vendor"),
        category = o.optString("category", "Other"), description = o.optString("description"),
        amount = o.optDouble("amount", 0.0), taxAmount = o.optDouble("taxAmount", 0.0),
        method = o.optString("method"), receiptPaths = o.optJSONArray("receiptPaths").strings(),
    )
}
