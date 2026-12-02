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
    var products by mutableStateOf(listOf<Product>())
        private set
    var recurring by mutableStateOf(listOf<Recurring>())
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

    /** Deposit invoices already made for a quote or proposal (not cancelled). */
    fun depositsFor(src: Doc): List<Doc> =
        docs.filter { it.depositOf == src.id && it.status != DocStatus.CANCELLED }

    /** A deposit invoice for [pct]% of a quote or proposal — one line per tax rate. */
    fun createDeposit(src: Doc, pct: Double): Doc {
        val factor = (1 - src.discountPct / 100.0) * pct / 100.0
        val lines = src.items.groupBy { it.taxRate }.map { (rate, list) ->
            LineItem(
                description = "Deposit ${fmtQty(pct)}% for ${src.type.title.lowercase()} ${src.number}",
                details = if (src.items.map { it.taxRate }.distinct().size > 1) "Items at ${fmtQty(rate)}% tax" else "",
                qty = 1.0, unitPrice = r2(list.sumOf { it.net } * factor), taxRate = rate,
            )
        }
        val inv = newDoc(DocType.INVOICE, src.customerId).copy(
            items = lines, reference = src.number, depositOf = src.id, depositPct = pct, template = src.template,
        )
        saveDoc(inv)
        if (src.status == DocStatus.DRAFT || src.status == DocStatus.SENT) saveDoc(src.copy(status = DocStatus.ACCEPTED))
        return inv
    }

    /** Turns an accepted quote or proposal into a new invoice with the same lines, minus any deposits invoiced. */
    fun convertToInvoice(src: Doc): Doc {
        val less = depositsFor(src).flatMap { dep ->
            dep.items.map { it.copy(id = newId(), description = "Less deposit — invoice ${dep.number}", details = "", unitPrice = -it.unitPrice, qty = 1.0) }
        }
        val inv = newDoc(DocType.INVOICE, src.customerId).copy(
            items = src.items.map { it.copy(id = newId()) } + less, discountPct = if (less.isEmpty()) src.discountPct else 0.0,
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

    // ---------- products ----------
    fun saveProduct(p: Product) {
        products = if (products.any { it.id == p.id }) products.map { if (it.id == p.id) p else it } else products + p
        persist()
    }

    fun deleteProduct(id: String) { products = products.filterNot { it.id == id }; persist() }

    // ---------- recurring ----------
    fun saveRecurring(r: Recurring) {
        recurring = if (recurring.any { it.id == r.id }) recurring.map { if (it.id == r.id) r else it } else recurring + r
        persist()
    }

    fun deleteRecurring(id: String) { recurring = recurring.filterNot { it.id == id }; persist() }

    /** A recurring profile based on an existing invoice. */
    fun recurringFrom(d: Doc): Recurring = Recurring(
        name = d.items.firstOrNull()?.description ?: "", customerId = d.customerId,
        items = d.items.map { it.copy(id = newId()) }, discountPct = d.discountPct, notes = d.notes, terms = d.terms,
        template = d.template, nextDate = Frequency.MONTHLY.next(d.issueDate),
        paymentTermsDays = (d.dueDate - d.issueDate).toInt().coerceAtLeast(0),
    )

    /**
     * Creates every invoice that is due from the recurring profiles (catching up if the app
     * wasn't opened for a while). Returns the new invoices.
     */
    fun runRecurring(now: Long = today()): List<Doc> {
        val made = mutableListOf<Doc>()
        recurring.filter { it.active }.forEach { r0 ->
            var r = r0
            var guard = 0
            while (r.active && r.nextDate <= now && guard++ < 60) {
                if (r.endDate != null && r.nextDate > r.endDate!!) { r = r.copy(active = false); break }
                val d = newDoc(DocType.INVOICE, r.customerId).copy(
                    issueDate = r.nextDate, dueDate = r.nextDate + r.paymentTermsDays,
                    items = r.items.map { it.copy(id = newId()) }, discountPct = r.discountPct,
                    notes = r.notes, terms = r.terms, template = r.template.ifBlank { company.template },
                    status = if (r.markSent) DocStatus.SENT else DocStatus.DRAFT, recurringId = r.id,
                )
                saveDocQuiet(d)
                made += d
                r = r.copy(nextDate = r.frequency.next(r.nextDate), generatedCount = r.generatedCount + 1)
            }
            if (r != r0) recurring = recurring.map { if (it.id == r.id) r else it }
        }
        if (made.isNotEmpty()) persist()
        return made
    }

    private fun saveDocQuiet(d: Doc) {
        if (d.number == nextNumber(d.type)) bumpNumber(d.type)
        docs = docs + d
    }

    // ---------- expenses ----------
    fun saveExpense(e: Expense) {
        expenses = if (expenses.any { it.id == e.id }) expenses.map { if (it.id == e.id) e else it } else expenses + e
        persist()
    }

    fun deleteExpense(id: String) { expenses = expenses.filterNot { it.id == id }; cleanReceipts(); persist() }

    // ---------- files ----------
    fun logoFile(): File? = company.logoPath.takeIf { it.isNotBlank() }?.let { File(dir, File(it).name) }?.takeIf { it.exists() }

    fun importLogo(bytes: ByteArray) {
        val out = File(dir, "logo_${System.currentTimeMillis()}.img")
        out.writeBytes(bytes)
        logoFile()?.delete()
        saveCompany(company.copy(logoPath = out.name))
    }

    /** Stores a receipt image; returns the file name to keep on the expense. */
    fun importReceipt(bytes: ByteArray, ext: String = "jpg"): String {
        val name = "rcpt_${newId().take(12)}.$ext"
        File(dir, name).writeBytes(bytes)
        return name
    }

    fun receiptFile(name: String): File? = File(dir, File(name).name).takeIf { it.exists() }

    /** Deletes receipt files no expense refers to any more. */
    fun cleanReceipts() {
        val used = expenses.flatMap { it.receiptPaths }.map { File(it).name }.toSet()
        dir.listFiles()?.filter { it.name.startsWith("rcpt_") && it.name !in used }?.forEach { it.delete() }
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
        put("products", JSONArray(products.map { productJson(it) }))
        put("recurring", JSONArray(recurring.map { recurringJson(it) }))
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
            products = o.optJSONArray("products").objects().map { parseProduct(it) }
            recurring = o.optJSONArray("recurring").objects().map { parseRecurring(it) }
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
        put("reminderSubject", c.reminderSubject); put("reminderBody", c.reminderBody)
        put("expenseCategories", JSONArray(c.expenseCategories))
        put("mvgPeriodMonths", c.mvgPeriodMonths); put("docLanguage", c.docLanguage)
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
            reminderSubject = o.optString("reminderSubject", d.reminderSubject),
            reminderBody = o.optString("reminderBody", d.reminderBody),
            expenseCategories = o.optJSONArray("expenseCategories").strings().ifEmpty { d.expenseCategories },
            mvgPeriodMonths = o.optInt("mvgPeriodMonths", d.mvgPeriodMonths), docLanguage = o.optString("docLanguage", d.docLanguage),
        )
    }

    private fun customerJson(c: Customer) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("contact", c.contact); put("email", c.email)
        put("phone", c.phone); put("address", c.address); put("taxId", c.taxId); put("notes", c.notes)
        put("created", c.created); put("language", c.language)
    }

    private fun parseCustomer(o: JSONObject) = Customer(
        id = o.optString("id", newId()), name = o.optString("name"), contact = o.optString("contact"),
        email = o.optString("email"), phone = o.optString("phone"), address = o.optString("address"),
        taxId = o.optString("taxId"), notes = o.optString("notes"), created = o.optLong("created", today()),
        language = o.optString("language"),
    )

    private fun docJson(d: Doc) = JSONObject().apply {
        put("id", d.id); put("type", d.type.name); put("number", d.number); put("customerId", d.customerId)
        put("issueDate", d.issueDate); put("dueDate", d.dueDate); d.deliveryDate?.let { put("deliveryDate", it) }
        put("reference", d.reference); put("status", d.status.name); put("discountPct", d.discountPct)
        put("intro", d.intro); put("notes", d.notes); put("terms", d.terms); put("template", d.template)
        put("currency", d.currency); put("sourceId", d.sourceId); put("created", d.created)
        put("depositOf", d.depositOf); put("depositPct", d.depositPct); put("recurringId", d.recurringId)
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
        depositOf = o.optString("depositOf"), depositPct = o.optDouble("depositPct", 0.0), recurringId = o.optString("recurringId"),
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
        put("currency", e.currency); put("notes", e.notes); put("created", e.created)
    }

    private fun parseExpense(o: JSONObject) = Expense(
        id = o.optString("id", newId()), date = o.optLong("date", today()), vendor = o.optString("vendor"),
        category = o.optString("category", "Other"), description = o.optString("description"),
        amount = o.optDouble("amount", 0.0), taxAmount = o.optDouble("taxAmount", 0.0),
        method = o.optString("method"), receiptPaths = o.optJSONArray("receiptPaths").strings(),
        currency = o.optString("currency", company.currency), notes = o.optString("notes"),
        created = o.optLong("created", System.currentTimeMillis()),
    )

    private fun itemJson(i: LineItem) = JSONObject().apply {
        put("id", i.id); put("description", i.description); put("details", i.details); put("qty", i.qty)
        put("unit", i.unit); put("unitPrice", i.unitPrice); put("taxRate", i.taxRate); put("discountPct", i.discountPct)
    }

    private fun parseItem(i: JSONObject) = LineItem(
        id = i.optString("id", newId()), description = i.optString("description"), details = i.optString("details"),
        qty = i.optDouble("qty", 1.0), unit = i.optString("unit"), unitPrice = i.optDouble("unitPrice", 0.0),
        taxRate = i.optDouble("taxRate", 0.0), discountPct = i.optDouble("discountPct", 0.0),
    )

    private fun productJson(p: Product) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("details", p.details); put("unit", p.unit)
        put("price", p.price); put("taxRate", p.taxRate); put("sku", p.sku)
    }

    private fun parseProduct(o: JSONObject) = Product(
        id = o.optString("id", newId()), name = o.optString("name"), details = o.optString("details"),
        unit = o.optString("unit"), price = o.optDouble("price", 0.0), taxRate = o.optDouble("taxRate", 25.0), sku = o.optString("sku"),
    )

    private fun recurringJson(r: Recurring) = JSONObject().apply {
        put("id", r.id); put("name", r.name); put("customerId", r.customerId); put("items", JSONArray(r.items.map { itemJson(it) }))
        put("discountPct", r.discountPct); put("notes", r.notes); put("terms", r.terms); put("template", r.template)
        put("frequency", r.frequency.name); put("nextDate", r.nextDate); r.endDate?.let { put("endDate", it) }
        put("paymentTermsDays", r.paymentTermsDays); put("markSent", r.markSent); put("active", r.active)
        put("generatedCount", r.generatedCount)
    }

    private fun parseRecurring(o: JSONObject) = Recurring(
        id = o.optString("id", newId()), name = o.optString("name"), customerId = o.optString("customerId"),
        items = o.optJSONArray("items").objects().map { parseItem(it) }, discountPct = o.optDouble("discountPct", 0.0),
        notes = o.optString("notes"), terms = o.optString("terms"), template = o.optString("template"),
        frequency = runCatching { Frequency.valueOf(o.optString("frequency")) }.getOrDefault(Frequency.MONTHLY),
        nextDate = o.optLong("nextDate", today()), endDate = if (o.has("endDate")) o.optLong("endDate") else null,
        paymentTermsDays = o.optInt("paymentTermsDays", 14), markSent = o.optBoolean("markSent"),
        active = o.optBoolean("active", true), generatedCount = o.optInt("generatedCount", 0),
    )

    // Drafts of the new kinds of records (kept across app switches).
    fun expenseToJson(e: Expense): String = expenseJson(e).toString()
    fun expenseFromJson(s: String): Expense = parseExpense(JSONObject(s))
    fun recurringToJson(r: Recurring): String = recurringJson(r).toString()
    fun recurringFromJson(s: String): Recurring = parseRecurring(JSONObject(s))
}
