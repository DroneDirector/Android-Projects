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
    /** Encrypts / decrypts attachment files (receipts, logo) with the account's data key. */
    private val seal: (ByteArray) -> ByteArray = { it },
    private val unseal: (ByteArray) -> ByteArray = { it },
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
    var projects by mutableStateOf(listOf<Project>())
        private set
    var trips by mutableStateOf(listOf<Trip>())
        private set
    var times by mutableStateOf(listOf<TimeEntry>())
        private set
    var links by mutableStateOf(listOf<PaymentLink>())
        private set
    var activity by mutableStateOf(listOf<Activity>())
        private set

    /** Who is signed in — set by the app, written into the activity log. */
    var actor: String = ""

    // ---------- activity log ----------
    fun log(action: String, kind: String, label: String, ref: String = "") {
        val last = activity.lastOrNull()
        val now = System.currentTimeMillis()
        // Many small edits in a row on the same thing count as one.
        if (last != null && last.action == action && last.ref == ref && last.who == actor && ref.isNotBlank() &&
            action in setOf("Edited", "Settings changed") && now - last.at < 10 * 60_000L) {
            activity = activity.dropLast(1) + last.copy(at = now, label = label)
            return
        }
        activity = (activity + Activity(at = now, who = actor, action = action, kind = kind, label = label, ref = ref)).takeLast(5000)
    }

    /** Adds a line to the activity log and saves it straight away. */
    fun record(action: String, kind: String, label: String, ref: String = "") { log(action, kind, label, ref); persist() }

    private fun docLabel(d: Doc): String = listOf(d.number, customer(d.customerId)?.name ?: "", fmtMoney(d.total, d.currency)).filter { it.isNotBlank() }.joinToString(" · ")

    // ---------- several companies ----------
    /** All companies kept in this account; the active one's data lives in the fields above. */
    var books by mutableStateOf(listOf(Book(MAIN_BOOK, "")))
        private set
    var activeBook by mutableStateOf(MAIN_BOOK)
        private set
    /** Switched on in Settings → Companies. */
    var multiCompany by mutableStateOf(false)
        private set

    init { load() }

    /** Book entries with fresh names (the active company's name comes from [company]). */
    val companies: List<Book> get() = books.map { if (it.id == activeBook) it.copy(name = company.name) else it }

    fun putMultiCompany(on: Boolean) { multiCompany = on; persist() }

    /** Adds a new, empty company (max [MAX_COMPANIES]). Returns its id, or null when full. */
    fun addCompany(name: String, copySettingsFrom: Boolean = true): String? {
        if (books.size >= MAX_COMPANIES) return null
        val base = if (copySettingsFrom) company.copy(
            name = name, address = "", email = "", phone = "", website = "", taxId = "", regNo = "",
            bankName = "", accountNo = "", iban = "", swift = "", logoPath = "", peppolId = "",
            nextInvoiceNo = 1001, nextQuoteNo = 1001, nextProposalNo = 1001, nextCreditNo = 1001, nextPoNo = 1001,
            smtp = SmtpSettings(), bankBalance = 0.0, bankBalanceDate = 0, customFields = emptyList(),
        ) else Company(name = name)
        val data = JSONObject().put("version", 1).put("company", companyJson(base)).toString()
        val b = Book(newId(), name, data)
        books = books + b
        persist()
        return b.id
    }

    /** Makes another company the one you work with. Everything else keeps its data. */
    fun switchCompany(id: String) {
        if (id == activeBook) return
        val target = books.firstOrNull { it.id == id } ?: return
        val mine = singleJson()
        books = books.map {
            when (it.id) {
                activeBook -> it.copy(name = company.name, data = mine)
                id -> it.copy(data = null)
                else -> it
            }
        }
        loadSingle(target.data ?: "{}")
        activeBook = id
        write(exportJson())
    }

    fun renameCompany(id: String, name: String) {
        if (id == activeBook) { saveCompany(company.copy(name = name)); return }
        books = books.map { b ->
            if (b.id != id) b else {
                val o = runCatching { JSONObject(b.data ?: "{}") }.getOrDefault(JSONObject())
                val c = o.optJSONObject("company") ?: JSONObject()
                c.put("name", name); o.put("company", c)
                b.copy(name = name, data = o.toString())
            }
        }
        persist()
    }

    /** Deletes a company that isn't the active one, with all its data. */
    fun deleteCompany(id: String) {
        if (id == activeBook || books.size <= 1) return
        books = books.filterNot { it.id == id }
        persist()
    }

    // ---------- company ----------
    fun saveCompany(c: Company) { if (c != company) log("Settings changed", "Company", c.name, "company"); company = c; persist() }

    // ---------- customers ----------
    fun customer(id: String): Customer? = customers.firstOrNull { it.id == id }

    fun saveCustomer(c: Customer) {
        log(if (customers.any { it.id == c.id }) "Edited" else "Created", "Customer", c.name, c.id)
        customers = if (customers.any { it.id == c.id }) customers.map { if (it.id == c.id) c else it } else customers + c
        persist()
    }

    fun deleteCustomer(id: String) { customer(id)?.let { log("Deleted", "Customer", it.name) }; customers = customers.filterNot { it.id == id }; persist() }

    // ---------- documents ----------
    fun doc(id: String): Doc? = docs.firstOrNull { it.id == id }

    fun nextNumber(type: DocType): String = when (type) {
        DocType.INVOICE -> company.invoicePrefix + company.nextInvoiceNo
        DocType.QUOTE -> company.quotePrefix + company.nextQuoteNo
        DocType.PROPOSAL -> company.proposalPrefix + company.nextProposalNo
        DocType.CREDIT_NOTE -> company.creditPrefix + company.nextCreditNo
        DocType.PURCHASE_ORDER -> company.poPrefix + company.nextPoNo
        DocType.SALES_RECEIPT -> company.srPrefix + company.nextSrNo
    }

    private fun bumpNumber(type: DocType) {
        company = when (type) {
            DocType.INVOICE -> company.copy(nextInvoiceNo = company.nextInvoiceNo + 1)
            DocType.QUOTE -> company.copy(nextQuoteNo = company.nextQuoteNo + 1)
            DocType.PROPOSAL -> company.copy(nextProposalNo = company.nextProposalNo + 1)
            DocType.CREDIT_NOTE -> company.copy(nextCreditNo = company.nextCreditNo + 1)
            DocType.PURCHASE_ORDER -> company.copy(nextPoNo = company.nextPoNo + 1)
            DocType.SALES_RECEIPT -> company.copy(nextSrNo = company.nextSrNo + 1)
        }
    }

    fun newDoc(type: DocType, customerId: String = ""): Doc {
        val c = company
        val due = when (type) {
            DocType.INVOICE, DocType.CREDIT_NOTE -> today() + c.paymentTermsDays
            DocType.PURCHASE_ORDER -> today() + 14
            DocType.SALES_RECEIPT -> today()
            else -> today() + c.quoteValidDays
        }
        val cur = customer(customerId)?.currency?.ifBlank { null } ?: c.currency
        return Doc(
            type = type, number = nextNumber(type), customerId = customerId, dueDate = due,
            notes = if (type == DocType.PURCHASE_ORDER) "" else c.defaultNotes,
            terms = if (type == DocType.PURCHASE_ORDER) "" else c.defaultTerms,
            template = c.template, currency = cur,
        )
    }

    /** Saves a document; a brand-new document takes its number and moves the counter on. */
    fun saveDoc(d0: Doc) {
        // A sales receipt is paid on the spot: one payment that always matches the total.
        val d = if (d0.type == DocType.SALES_RECEIPT) {
            val p = d0.payments.firstOrNull()
            d0.copy(payments = listOf(Payment(id = p?.id ?: newId(), date = d0.issueDate, amount = d0.total, method = p?.method ?: "Card")),
                status = if (d0.status == DocStatus.CANCELLED) DocStatus.CANCELLED else DocStatus.PAID, dueDate = d0.issueDate)
        } else d0
        val old = docs.firstOrNull { it.id == d.id }
        val exists = old != null
        when {
            old == null -> log("Created", d.type.title, docLabel(d), d.id)
            d.sent.size > old.sent.size -> d.sent.last().let { m ->
                log(when (m.kind) { "reminder" -> "Reminder sent"; "notice" -> "Due-date note sent"; else -> "Sent by e-mail" }, d.type.title, docLabel(d) + " → " + m.to, d.id) }
            d.payments.size > old.payments.size -> d.payments.last().let { p ->
                log("Payment recorded", d.type.title, "${d.number} · ${fmtMoney(p.amount, d.currency)} · ${p.method}", d.id) }
            d.payments.size < old.payments.size -> log("Payment removed", d.type.title, docLabel(d), d.id)
            d.status != old.status -> log("Status changed", d.type.title, "${d.number}: ${old.status.label} → ${d.status.label}", d.id)
            d.sent.size == old.sent.size && d.sent.zip(old.sent).all { (a, b) -> a.openedAt == b.openedAt } -> log("Edited", d.type.title, docLabel(d), d.id)
        }
        if (!exists && d.number == nextNumber(d.type)) bumpNumber(d.type)
        docs = if (exists) docs.map { if (it.id == d.id) d else it } else docs + d
        persist()
    }

    fun deleteDoc(id: String) {
        doc(id)?.let { log("Deleted", it.type.title, docLabel(it)) }
        docs = docs.filterNot { it.id == id }; persist()
    }

    /** Deposit invoices already made for a quote or proposal (not cancelled). */
    fun depositsFor(src: Doc): List<Doc> =
        docs.filter { it.depositOf == src.id && it.status != DocStatus.CANCELLED }

    /** A deposit invoice for [pct]% of a quote or proposal — one line per tax rate. */
    fun createDeposit(src: Doc, pct: Double, label: String = "Deposit"): Doc {
        val factor = (1 - src.discountPct / 100.0) * pct / 100.0
        val lines = src.items.groupBy { it.taxRate }.map { (rate, list) ->
            LineItem(
                description = "$label ${fmtQty(pct)}% for ${src.type.title.lowercase()} ${src.number}",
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
            projectId = src.projectId, currency = src.currency, exchangeRate = src.exchangeRate, custom = src.custom,
        )
        saveDoc(inv)
        saveDoc(src.copy(status = DocStatus.ACCEPTED))
        return inv
    }

    fun duplicate(src: Doc): Doc {
        val d = newDoc(src.type, src.customerId).copy(
            items = src.items.map { it.copy(id = newId()) }, discountPct = src.discountPct,
            intro = src.intro, notes = src.notes, terms = src.terms, template = src.template,
            projectId = src.projectId, currency = src.currency, exchangeRate = src.exchangeRate, custom = src.custom,
        )
        saveDoc(d)
        return d
    }

    // ---------- products ----------
    fun saveProduct(p: Product) {
        log(if (products.any { it.id == p.id }) "Edited" else "Created", "Item", p.name, p.id)
        products = if (products.any { it.id == p.id }) products.map { if (it.id == p.id) p else it } else products + p
        persist()
    }

    fun deleteProduct(id: String) { products.firstOrNull { it.id == id }?.let { log("Deleted", "Item", it.name) }; products = products.filterNot { it.id == id }; persist() }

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

    // ---------- projects ----------
    fun project(id: String): Project? = projects.firstOrNull { it.id == id }

    fun saveProject(p: Project) {
        projects = if (projects.any { it.id == p.id }) projects.map { if (it.id == p.id) p else it } else projects + p
        persist()
    }

    /** Removes the project; its documents, expenses and trips are kept but no longer linked. */
    fun deleteProject(id: String) {
        projects = projects.filterNot { it.id == id }
        docs = docs.map { if (it.projectId == id) it.copy(projectId = "") else it }
        expenses = expenses.map { if (it.projectId == id) it.copy(projectId = "") else it }
        trips = trips.map { if (it.projectId == id) it.copy(projectId = "") else it }
        persist()
    }

    data class ProjectSummary(val invoiced: Double, val paid: Double, val quoted: Double, val expenses: Double, val mileage: Double) {
        val costs: Double get() = r2(expenses + mileage)
        val profit: Double get() = r2(invoiced - costs)
    }

    /** Amounts excl. tax, in the company currency. */
    fun projectSummary(id: String): ProjectSummary {
        val d = docs.filter { it.projectId == id && it.status != DocStatus.CANCELLED }
        val inv = d.filter { it.type == DocType.INVOICE && it.status != DocStatus.DRAFT }.sumOf { it.toBase(it.net) } -
            d.filter { it.type == DocType.CREDIT_NOTE && it.status != DocStatus.DRAFT }.sumOf { it.toBase(it.net) }
        val paid = d.filter { it.type == DocType.INVOICE }.sumOf { it.toBase(it.paid) }
        val quoted = d.filter { it.type == DocType.QUOTE || it.type == DocType.PROPOSAL }.sumOf { it.toBase(it.net) }
        val exp = expenses.filter { it.projectId == id }.sumOf { it.net }
        val km = trips.filter { it.projectId == id }.sumOf { it.amount }
        return ProjectSummary(r2(inv), r2(paid), r2(quoted), r2(exp), r2(km))
    }

    // ---------- mileage ----------
    fun saveTrip(t: Trip) {
        trips = if (trips.any { it.id == t.id }) trips.map { if (it.id == t.id) t else it } else trips + t
        persist()
    }

    fun deleteTrip(id: String) { trips = trips.filterNot { it.id == id }; persist() }

    /** Adds unbilled trips as lines on an invoice (0 % tax) and marks them billed. */
    fun billTrips(tripIds: List<String>, d: Doc): Doc {
        val list = trips.filter { it.id in tripIds && it.billedOn.isBlank() }
        val lines = list.map {
            LineItem(description = "Mileage ${fmtDate(it.date)}: ${listOf(it.from, it.to).filter { s -> s.isNotBlank() }.joinToString(" – ")}".trim(),
                details = it.purpose, qty = it.distance, unit = "km", unitPrice = it.rate, taxRate = 0.0)
        }
        val nd = d.copy(items = d.items + lines)
        trips = trips.map { if (it.id in tripIds && it.billedOn.isBlank()) it.copy(billedOn = d.id) else it }
        saveDoc(nd)
        return nd
    }

    // ---------- stock ----------
    /** Current stock: opening stock + adjustments − sold on invoices + returned on credit notes. */
    fun stockOf(p: Product): Double {
        val sold = docs.filter { (it.type.isSale || it.type == DocType.CREDIT_NOTE) && it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED }
            .sumOf { d -> d.items.filter { it.productId == p.id }.sumOf { it.qty } * if (d.type == DocType.CREDIT_NOTE) -1 else 1 }
        return r2(p.openingStock + p.adjustments.sumOf { it.qty } - sold)
    }

    fun lowStock(): List<Product> = products.filter { it.trackStock && stockOf(it) <= it.lowStockAt }

    fun adjustStock(productId: String, qty: Double, note: String) {
        val p = products.firstOrNull { it.id == productId } ?: return
        saveProduct(p.copy(adjustments = p.adjustments + StockAdjustment(qty = qty, note = note)))
    }

    // ---------- purchase orders → bills ----------
    /** Turns a purchase order into an unpaid supplier bill; optionally receives the goods into stock. */
    fun billFromPurchaseOrder(po: Doc, receiveStock: Boolean): Expense {
        val sup = customer(po.customerId)
        val e = Expense(
            date = today(), vendor = sup?.name ?: "", supplierId = po.customerId, category = "Materials",
            description = "${po.type.title} ${po.number}", amount = po.toBase(po.total), taxAmount = po.toBase(po.tax),
            isBill = true, paid = false, dueDate = today() + 14, purchaseOrderId = po.id, projectId = po.projectId,
            currency = company.currency, method = "Bank transfer",
        )
        saveExpense(e)
        if (receiveStock) po.items.filter { it.productId.isNotBlank() }.forEach { adjustStock(it.productId, it.qty, "${po.number}") }
        saveDoc(po.copy(status = DocStatus.ACCEPTED))
        return e
    }

    // ---------- reminders, fees, interest ----------
    /** Invoices due for an automatic reminder today. */
    fun dueForAutoReminder(now: Long = today()): List<Doc> {
        val c = company
        if (!c.autoReminders || !c.smtp.configured) return emptyList()
        return docs.filter { d ->
            d.type == DocType.INVOICE && d.status == DocStatus.SENT && d.balance > 0.005 &&
                customer(d.customerId)?.email?.contains("@") == true &&
                d.reminderCount < c.autoMaxCount && now - d.dueDate >= c.autoFirstAfterDays &&
                (d.sent.filter { it.kind == "reminder" }.maxOfOrNull { it.at }?.let { last ->
                    now - last / 86_400_000L >= c.autoEveryDays
                } ?: true)
        }
    }

    /** Invoices that should get a friendly "payment due soon" note today. */
    fun dueForNotice(now: Long = today()): List<Doc> {
        val c = company
        if (!c.autoReminders || !c.autoBeforeDue || !c.smtp.configured) return emptyList()
        return docs.filter { d ->
            d.type == DocType.INVOICE && d.status == DocStatus.SENT && d.balance > 0.005 &&
                customer(d.customerId)?.email?.contains("@") == true &&
                d.dueDate - now in 0..c.autoBeforeDays.toLong() && d.sent.none { it.kind == "notice" }
        }
    }

    fun addReminderFee(d: Doc): Doc {
        if (company.reminderFee <= 0) return d
        val nd = d.copy(items = d.items + LineItem(description = "Reminder fee", qty = 1.0, unitPrice = r2(company.reminderFee / d.exchangeRate), taxRate = 0.0))
        saveDoc(nd); return nd
    }

    /** Late interest on the overdue balance since the due date (or since interest was last added). */
    fun lateInterest(d: Doc, now: Long = today()): Double {
        val days = now - d.dueDate
        if (company.lateInterestPct <= 0 || days <= 0) return 0.0
        val charged = d.items.filter { it.description.startsWith("Late interest") }.sumOf { it.net }
        return r2(maxOf(0.0, d.balance * company.lateInterestPct / 100.0 * days / 30.0 - charged))
    }

    fun addLateInterest(d: Doc): Doc {
        val v = lateInterest(d)
        if (v <= 0) return d
        val nd = d.copy(items = d.items + LineItem(description = "Late interest ${fmtNum(company.lateInterestPct)}% per month until ${fmtDate(today())}", qty = 1.0, unitPrice = v, taxRate = 0.0))
        saveDoc(nd); return nd
    }

    fun logSent(d: Doc, m: SentMail): Doc {
        val cur = doc(d.id) ?: d
        val nd = cur.copy(sent = cur.sent + m, status = if (cur.status == DocStatus.DRAFT) DocStatus.SENT else cur.status)
        saveDoc(nd); return nd
    }

    /** Stores "seen" times fetched from the cloud. Returns how many e-mails became seen. */
    fun markOpened(opens: Map<String, Long>): Int {
        var n = 0
        val changed = docs.mapNotNull { d ->
            if (d.sent.none { it.token in opens && it.openedAt == 0L }) null
            else d.copy(sent = d.sent.map { m -> opens[m.token]?.takeIf { m.openedAt == 0L }?.let { n++; m.copy(openedAt = it) } ?: m })
        }
        if (changed.isNotEmpty()) {
            val byId = changed.associateBy { it.id }
            docs = docs.map { byId[it.id] ?: it }
            persist()
        }
        return n
    }

    /** Tracking tokens of the last 90 days that haven't been seen yet. */
    fun unseenTokens(): List<String> {
        val since = System.currentTimeMillis() - 90L * 86_400_000L
        return docs.flatMap { d -> d.sent.filter { it.token.isNotBlank() && it.openedAt == 0L && it.at > since }.map { it.token } }
    }

    // ---------- time tracking ----------
    val runningTimer: TimeEntry? get() = times.firstOrNull { it.running }

    fun saveTime(t: TimeEntry) {
        times = if (times.any { it.id == t.id }) times.map { if (it.id == t.id) t else it } else times + t
        persist()
    }
    fun deleteTime(id: String) { times = times.filterNot { it.id == id }; persist() }

    /** Starts a timer (stops any other running one first). */
    fun startTimer(task: String, projectId: String = "", customerId: String = ""): TimeEntry {
        runningTimer?.let { stopTimer(it.id) }
        val rate = defaultHourRate()
        val t = TimeEntry(task = task, projectId = projectId, customerId = customerId, rate = rate, startedAt = System.currentTimeMillis())
        saveTime(t); return t
    }
    fun stopTimer(id: String) {
        val t = times.firstOrNull { it.id == id } ?: return
        saveTime(t.copy(minutes = t.totalMinutes(), startedAt = 0L))
    }
    /** Hourly rate from the last entry (or 0). */
    fun defaultHourRate(): Double = times.lastOrNull { it.rate > 0 }?.rate ?: 0.0

    /** Adds unbilled time as lines on an invoice and marks it billed. */
    fun billTime(ids: List<String>, d: Doc): Doc {
        val list = times.filter { it.id in ids && it.billedOn.isBlank() && !it.running }
        val rateTax = company.taxRates.firstOrNull { it.isDefault }?.rate ?: company.defaultTaxRate
        val lines = list.groupBy { it.task.ifBlank { "Work" } to it.rate }.map { (k, l) ->
            LineItem(description = k.first, details = l.map { fmtDate(it.date) }.distinct().joinToString(", "),
                qty = r2(l.sumOf { it.minutes } / 60.0), unit = "hours", unitPrice = k.second, taxRate = rateTax)
        }
        val nd = d.copy(items = d.items + lines)
        times = times.map { if (it.id in ids && it.billedOn.isBlank() && !it.running) it.copy(billedOn = d.id) else it }
        saveDoc(nd); return nd
    }

    // ---------- payment links ----------
    fun saveLink(l: PaymentLink) {
        val isNew = links.none { it.id == l.id }
        val was = links.firstOrNull { it.id == l.id }
        log(when { isNew -> "Created"; l.paid && was?.paid == false -> "Payment recorded"; else -> "Edited" }, "Payment link", "${l.number} · ${fmtMoney(l.amount, l.currency)}", l.id)
        links = if (!isNew) links.map { if (it.id == l.id) l else it } else links + l
        persist()
    }
    fun deleteLink(id: String) { links.firstOrNull { it.id == id }?.let { log("Deleted", "Payment link", it.number) }; links = links.filterNot { it.id == id }; persist() }
    fun nextLinkNumber(): String = "PL-" + (1001 + links.size)

    // ---------- credit notes as credit ----------
    /** What's left of a credit note to use as credit on invoices. */
    fun creditLeft(cn: Doc): Double = r2(cn.total - docs.flatMap { it.payments }.filter { it.creditNoteId == cn.id }.sumOf { it.amount })
    fun customerCredit(customerId: String): Double = r2(docs.filter { it.type == DocType.CREDIT_NOTE && it.customerId == customerId &&
        it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED }.sumOf { creditLeft(it) })

    /** Uses credit from [cn] to pay part (or all) of [inv]. */
    fun applyCredit(cn: Doc, inv: Doc, amount: Double): Doc {
        val a = r2(minOf(amount, creditLeft(cn), inv.balance))
        if (a <= 0) return inv
        val nd = inv.copy(payments = inv.payments + Payment(amount = a, method = "Credit note", note = cn.number, creditNoteId = cn.id))
        val done = nd.copy(status = if (nd.balance <= 0.005) DocStatus.PAID else nd.status)
        saveDoc(done); return done
    }

    // ---------- plans (advanced billing) ----------
    /** Subscribes a customer to a plan: makes a recurring invoice. */
    fun subscribe(plan: Plan, customerId: String, start: Long = today()): Recurring {
        val r = Recurring(
            name = plan.name, customerId = customerId, frequency = plan.frequency, nextDate = start, markSent = true,
            items = listOf(LineItem(description = plan.name, details = plan.description, qty = 1.0, unitPrice = plan.price, taxRate = plan.taxRate)),
            notes = company.defaultNotes, terms = company.defaultTerms, template = company.template, paymentTermsDays = company.paymentTermsDays,
        )
        saveRecurring(r); return r
    }

    /** Progress invoice: [pct] % of a quote/proposal, subtracted later like a deposit. */
    fun progressInvoice(src: Doc, pct: Double): Doc = createDeposit(src, pct, "Progress invoice")
    /** Share of a quote/proposal already invoiced as deposits / progress invoices (%). */
    fun invoicedPct(src: Doc): Double = depositsFor(src).sumOf { it.depositPct }

    // ---------- expenses ----------
    fun saveExpense(e: Expense) {
        val was = expenses.firstOrNull { it.id == e.id }
        log(when { was == null -> "Created"; e.paid && !was.paid -> "Payment recorded"; else -> "Edited" }, if (e.isBill) "Bill" else "Expense", expLabel(e), e.id)
        expenses = if (expenses.any { it.id == e.id }) expenses.map { if (it.id == e.id) e else it } else expenses + e
        persist()
    }

    private fun expLabel(e: Expense) = listOf(e.vendor, e.category, fmtMoney(e.amount, company.currency)).filter { it.isNotBlank() }.joinToString(" · ")
    fun deleteExpense(id: String) { expenses.firstOrNull { it.id == id }?.let { log("Deleted", if (it.isBill) "Bill" else "Expense", expLabel(it)) }; expenses = expenses.filterNot { it.id == id }; cleanReceipts(); persist() }

    // ---------- files ----------
    // Attachments are stored encrypted ("LGE1" + AES-256-GCM), so receipts and the logo can't be
    // opened outside Ledgerly — only the signed-in app can read them.
    private val sealMagic = "LGE1".toByteArray()
    private fun isSealed(b: ByteArray) = b.size > 4 && b[0] == sealMagic[0] && b[1] == sealMagic[1] && b[2] == sealMagic[2] && b[3] == sealMagic[3]

    /** The decrypted content of an attachment, or null. */
    fun attachmentBytes(name: String): ByteArray? {
        val f = File(dir, File(name).name)
        if (!f.exists()) return null
        val b = f.readBytes()
        return if (isSealed(b)) runCatching { unseal(b.copyOfRange(4, b.size)) }.getOrNull() else b
    }

    /** Writes an attachment encrypted. */
    fun putAttachment(name: String, bytes: ByteArray) {
        val f = File(dir, File(name).name)
        val tmp = File(dir, f.name + ".tmp")
        tmp.writeBytes(sealMagic + seal(bytes))
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    /** Encrypts attachments saved by older versions (plain files). */
    fun sealAttachments() {
        dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }?.forEach { f ->
            val b = runCatching { f.readBytes() }.getOrNull() ?: return@forEach
            if (!isSealed(b)) runCatching { putAttachment(f.name, b) }
        }
    }

    fun logoFile(): File? = company.logoPath.takeIf { it.isNotBlank() }?.let { File(dir, File(it).name) }?.takeIf { it.exists() }
    fun logoBytes(): ByteArray? = company.logoPath.takeIf { it.isNotBlank() }?.let { attachmentBytes(it) }

    fun importLogo(bytes: ByteArray) {
        val name = "logo_${System.currentTimeMillis()}.img"
        putAttachment(name, bytes)
        logoFile()?.delete()
        saveCompany(company.copy(logoPath = name))
    }

    /** Stores a receipt image (encrypted); returns the file name to keep on the expense. */
    fun importReceipt(bytes: ByteArray, ext: String = "jpg"): String {
        val name = "rcpt_${newId().take(12)}.$ext"
        putAttachment(name, bytes)
        return name
    }

    fun receiptFile(name: String): File? = File(dir, File(name).name).takeIf { it.exists() }
    fun receiptBytes(name: String): ByteArray? = attachmentBytes(name)

    /** Deletes receipt files no expense refers to any more. */
    fun cleanReceipts() {
        val others = books.filter { it.id != activeBook }.mapNotNull { it.data }.joinToString("\n")
        val used = expenses.flatMap { it.receiptPaths }.map { File(it).name }.toSet() +
            Regex("rcpt_[A-Za-z0-9-]+\\.[a-z]+").findAll(others).map { it.value }.toSet()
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
    /** Everything — all companies. The active one is at the top level, so older versions still read it. */
    fun exportJson(): String = JSONObject(singleJson()).apply {
        put("activeBook", activeBook)
        put("multiCompany", multiCompany)
        put("books", JSONArray(books.map { b ->
            JSONObject().put("id", b.id).put("name", if (b.id == activeBook) company.name else b.name).apply {
                if (b.id != activeBook && b.data != null) put("data", b.data)
                if (b.shared) { put("sharedId", b.sharedId); put("role", b.role); put("sharedVersion", b.sharedVersion); put("dirty", b.dirty) }
            }
        }))
    }.toString(2)

    /** Only the active company's data. */
    fun singleJson(): String = JSONObject().apply {
        put("version", 1)
        put("company", companyJson(company))
        put("customers", JSONArray(customers.map { customerJson(it) }))
        put("docs", JSONArray(docs.map { docJson(it) }))
        put("expenses", JSONArray(expenses.map { expenseJson(it) }))
        put("products", JSONArray(products.map { productJson(it) }))
        put("recurring", JSONArray(recurring.map { recurringJson(it) }))
        put("projects", JSONArray(projects.map { projectJson(it) }))
        put("trips", JSONArray(trips.map { tripJson(it) }))
        put("times", JSONArray(times.map { timeJson(it) }))
        put("links", JSONArray(links.map { linkJson(it) }))
        put("activity", JSONArray(activity.map { a ->
            JSONObject().put("id", a.id).put("at", a.at).put("who", a.who).put("action", a.action).put("kind", a.kind).put("label", a.label).put("ref", a.ref)
        }))
    }.toString(2)

    private var applyingShared = false
    private fun persist() {
        val b = books.firstOrNull { it.id == activeBook }
        if (b != null && b.shared && !applyingShared && !b.dirty && Roles.canEdit(b.role)) books = books.map { if (it.id == activeBook) it.copy(dirty = true) else it }
        write(exportJson())
    }

    // ---------- shared companies (Users) ----------
    val activeBookInfo: Book? get() = books.firstOrNull { it.id == activeBook }
    /** Your role in the active company ("owner" for your own companies). */
    val role: String get() = activeBookInfo?.role ?: "owner"

    /** The data of any company (the active one from memory). */
    fun bookData(id: String): String = if (id == activeBook) singleJson() else books.firstOrNull { it.id == id }?.data ?: "{}"
    fun bookName(id: String): String = if (id == activeBook) company.name else books.firstOrNull { it.id == id }?.name ?: ""

    fun markShared(id: String, sharedId: String, version: Long) {
        books = books.map { if (it.id == id) it.copy(sharedId = sharedId, role = "owner", sharedVersion = version, dirty = false) else it }
        multiCompany = true
        write(exportJson())
    }

    /** A company someone shared with you appears in your company list. */
    fun addSharedBook(sharedId: String, name: String, json: String, version: Long, role: String) {
        if (books.any { it.sharedId == sharedId }) return
        books = books + Book(newId(), name, json, sharedId = sharedId, role = role, sharedVersion = version)
        multiCompany = true
        write(exportJson())
    }

    /** Newer data from another user / device. */
    fun applyShared(sharedId: String, name: String, json: String, version: Long, role: String) {
        val b = books.firstOrNull { it.sharedId == sharedId } ?: return
        applyingShared = true
        try {
            if (b.id == activeBook) loadSingle(json)
            books = books.map { if (it.id == b.id) it.copy(name = name, data = if (b.id == activeBook) null else json, sharedVersion = version, role = role, dirty = false) else it }
            write(exportJson())
        } finally { applyingShared = false }
    }

    fun markDirty(sharedId: String) {
        books = books.map { if (it.sharedId == sharedId) it.copy(dirty = true) else it }
        write(exportJson())
    }

    fun markUploaded(sharedId: String, version: Long) {
        books = books.map { if (it.sharedId == sharedId) it.copy(sharedVersion = version, dirty = false) else it }
        write(exportJson())
    }

    fun setSharedRole(sharedId: String, role: String) {
        if (books.none { it.sharedId == sharedId && it.role != role }) return
        books = books.map { if (it.sharedId == sharedId) it.copy(role = role) else it }
        write(exportJson())
    }

    /** You were removed from a shared company (or it was deleted): it disappears here. */
    fun dropShared(sharedId: String) {
        val b = books.firstOrNull { it.sharedId == sharedId } ?: return
        if (b.id == activeBook) {
            val other = books.firstOrNull { it.id != b.id } ?: run { books = books.map { if (it.id == b.id) it.copy(sharedId = "", role = "owner") else it }; write(exportJson()); return }
            switchCompany(other.id)
        }
        books = books.filterNot { it.id == b.id }
        write(exportJson())
    }

    /** Stops sharing your own company: it stays here as a normal company. */
    fun unshare(sharedId: String) {
        books = books.map { if (it.sharedId == sharedId) it.copy(sharedId = "", role = "owner", sharedVersion = 0, dirty = false) else it }
        write(exportJson())
    }

    /** Replaces everything with the data from a backup (attachment paths are re-pointed to [dir]). */
    fun replaceAll(json: String) { loadFrom(json); persist() }

    private fun load() { read()?.let { runCatching { loadFrom(it) } } }

    private fun loadFrom(json: String) {
        val o = JSONObject(json)
        loadSingle(json)
        activeBook = o.optString("activeBook", MAIN_BOOK)
        multiCompany = o.optBoolean("multiCompany", false)
        val arr = o.optJSONArray("books").objects()
        books = if (arr.isEmpty()) listOf(Book(activeBook, company.name))
        else arr.map { b -> Book(b.optString("id"), b.optString("name"), if (b.has("data")) b.optString("data") else null,
            b.optString("sharedId"), b.optString("role", "owner"), b.optLong("sharedVersion"), b.optBoolean("dirty")) }
            .let { l -> if (l.none { it.id == activeBook }) l + Book(activeBook, company.name) else l }
    }

    private fun loadSingle(json: String) {
        run {
            val o = JSONObject(json)
            company = parseCompany(o.optJSONObject("company") ?: JSONObject())
            customers = o.optJSONArray("customers").objects().map { parseCustomer(it) }
            docs = o.optJSONArray("docs").objects().map { parseDoc(it) }
            expenses = o.optJSONArray("expenses").objects().map { parseExpense(it) }
            products = o.optJSONArray("products").objects().map { parseProduct(it) }
            recurring = o.optJSONArray("recurring").objects().map { parseRecurring(it) }
            projects = o.optJSONArray("projects").objects().map { parseProject(it) }
            trips = o.optJSONArray("trips").objects().map { parseTrip(it) }
            times = o.optJSONArray("times").objects().map { parseTime(it) }
            links = o.optJSONArray("links").objects().map { parseLink(it) }
            activity = o.optJSONArray("activity").objects().map { a ->
                Activity(a.optString("id", newId()), a.optLong("at"), a.optString("who"), a.optString("action"), a.optString("kind"), a.optString("label"), a.optString("ref"))
            }.sortedBy { it.at }
        }
    }

    companion object {
        const val MAIN_BOOK = "main"
        const val MAX_COMPANIES = 10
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
        put("poPrefix", c.poPrefix); put("nextPoNo", c.nextPoNo)
        put("customFields", JSONArray(c.customFields.map { f ->
            JSONObject().put("id", f.id).put("label", f.label).put("appliesTo", f.appliesTo).put("onPdf", f.onPdf)
        }))
        put("mileageRate", c.mileageRate)
        put("smtp", JSONObject().put("host", c.smtp.host).put("port", c.smtp.port).put("security", c.smtp.security)
            .put("user", c.smtp.user).put("password", c.smtp.password).put("fromName", c.smtp.fromName)
            .put("fromEmail", c.smtp.fromEmail).put("bccSelf", c.smtp.bccSelf))
        put("emailTracking", c.emailTracking); put("autoReminders", c.autoReminders)
        put("autoFirstAfterDays", c.autoFirstAfterDays); put("autoEveryDays", c.autoEveryDays); put("autoMaxCount", c.autoMaxCount)
        put("autoBeforeDue", c.autoBeforeDue); put("autoBeforeDays", c.autoBeforeDays); put("autoEscalate", c.autoEscalate)
        put("reminderFee", c.reminderFee); put("autoAddFee", c.autoAddFee); put("lateInterestPct", c.lateInterestPct)
        put("bankBalance", c.bankBalance); put("bankBalanceDate", c.bankBalanceDate); put("peppolId", c.peppolId); put("countryCode", c.countryCode)
        put("srPrefix", c.srPrefix); put("nextSrNo", c.nextSrNo)
        put("taxRates", JSONArray(c.taxRates.map { JSONObject().put("id", it.id).put("name", it.name).put("rate", it.rate).put("isDefault", it.isDefault) }))
        put("pdfShowLogo", c.pdfShowLogo); put("pdfFooter", c.pdfFooter); put("pdfFontScale", c.pdfFontScale)
        put("pdfShowPayOptions", c.pdfShowPayOptions); put("pdfSignature", c.pdfSignature); put("pdfShowSku", c.pdfShowSku); put("pdfPaper", c.pdfPaper)
        put("mobilePay", c.mobilePay); put("payPalMe", c.payPalMe); put("bankQr", c.bankQr)
        put("plans", JSONArray(c.plans.map { JSONObject().put("id", it.id).put("name", it.name).put("description", it.description)
            .put("price", it.price).put("taxRate", it.taxRate).put("frequency", it.frequency.name) }))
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
            poPrefix = o.optString("poPrefix", d.poPrefix), nextPoNo = o.optInt("nextPoNo", d.nextPoNo),
            customFields = o.optJSONArray("customFields").objects().map {
                CustomField(it.optString("id", newId()), it.optString("label"), it.optString("appliesTo", "document"), it.optBoolean("onPdf", true))
            },
            mileageRate = o.optDouble("mileageRate", 0.0),
            smtp = o.optJSONObject("smtp")?.let {
                SmtpSettings(it.optString("host"), it.optInt("port", 587), it.optString("security", "starttls"), it.optString("user"),
                    it.optString("password"), it.optString("fromName"), it.optString("fromEmail"), it.optBoolean("bccSelf"))
            } ?: SmtpSettings(),
            emailTracking = o.optBoolean("emailTracking", true), autoReminders = o.optBoolean("autoReminders", false),
            autoFirstAfterDays = o.optInt("autoFirstAfterDays", 3), autoEveryDays = o.optInt("autoEveryDays", 14),
            autoMaxCount = o.optInt("autoMaxCount", 3),
            autoBeforeDue = o.optBoolean("autoBeforeDue", false), autoBeforeDays = o.optInt("autoBeforeDays", 3), autoEscalate = o.optBoolean("autoEscalate", true), reminderFee = o.optDouble("reminderFee", 0.0),
            autoAddFee = o.optBoolean("autoAddFee", false), lateInterestPct = o.optDouble("lateInterestPct", 0.0),
            bankBalance = o.optDouble("bankBalance", 0.0), bankBalanceDate = o.optLong("bankBalanceDate", 0L),
            peppolId = o.optString("peppolId"), countryCode = o.optString("countryCode", "FO"),
            srPrefix = o.optString("srPrefix", d.srPrefix), nextSrNo = o.optInt("nextSrNo", d.nextSrNo),
            taxRates = o.optJSONArray("taxRates")?.objects()?.map { TaxRate(it.optString("id", newId()), it.optString("name"), it.optDouble("rate", 0.0), it.optBoolean("isDefault")) }
                ?.ifEmpty { null } ?: DefaultTaxRates.map { if (it.id == "mvg25") it.copy(rate = o.optDouble("defaultTaxRate", 25.0), name = o.optString("taxName", "MVG")) else it },
            pdfShowLogo = o.optBoolean("pdfShowLogo", true), pdfFooter = o.optString("pdfFooter"), pdfFontScale = o.optDouble("pdfFontScale", 1.0),
            pdfShowPayOptions = o.optBoolean("pdfShowPayOptions", true), pdfSignature = o.optBoolean("pdfSignature"), pdfShowSku = o.optBoolean("pdfShowSku"),
            pdfPaper = o.optString("pdfPaper", "A4"), mobilePay = o.optString("mobilePay"), payPalMe = o.optString("payPalMe"), bankQr = o.optBoolean("bankQr", true),
            plans = o.optJSONArray("plans").objects().map {
                Plan(it.optString("id", newId()), it.optString("name"), it.optString("description"), it.optDouble("price", 0.0), it.optDouble("taxRate", 25.0),
                    runCatching { Frequency.valueOf(it.optString("frequency")) }.getOrDefault(Frequency.MONTHLY))
            },
        )
    }

    private fun customerJson(c: Customer) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("contact", c.contact); put("email", c.email)
        put("phone", c.phone); put("address", c.address); put("taxId", c.taxId); put("notes", c.notes)
        put("created", c.created); put("language", c.language)
        put("kind", c.kind); put("currency", c.currency); put("peppolId", c.peppolId); put("countryCode", c.countryCode); put("custom", JSONObject(c.custom))
    }

    private fun parseCustomer(o: JSONObject) = Customer(
        id = o.optString("id", newId()), name = o.optString("name"), contact = o.optString("contact"),
        email = o.optString("email"), phone = o.optString("phone"), address = o.optString("address"),
        taxId = o.optString("taxId"), notes = o.optString("notes"), created = o.optLong("created", today()),
        language = o.optString("language"), kind = o.optString("kind", "customer"), currency = o.optString("currency"),
        peppolId = o.optString("peppolId"), countryCode = o.optString("countryCode"), custom = o.optJSONObject("custom").toStringMap(),
    )

    private fun docJson(d: Doc) = JSONObject().apply {
        put("id", d.id); put("type", d.type.name); put("number", d.number); put("customerId", d.customerId)
        put("issueDate", d.issueDate); put("dueDate", d.dueDate); d.deliveryDate?.let { put("deliveryDate", it) }
        put("reference", d.reference); put("status", d.status.name); put("discountPct", d.discountPct)
        put("intro", d.intro); put("notes", d.notes); put("terms", d.terms); put("template", d.template)
        put("currency", d.currency); put("sourceId", d.sourceId); put("created", d.created)
        put("depositOf", d.depositOf); put("depositPct", d.depositPct); put("recurringId", d.recurringId)
        put("projectId", d.projectId); put("exchangeRate", d.exchangeRate); put("custom", JSONObject(d.custom))
        put("sent", JSONArray(d.sent.map { m ->
            JSONObject().put("id", m.id).put("at", m.at).put("to", m.to).put("kind", m.kind).put("token", m.token).put("auto", m.auto).put("openedAt", m.openedAt)
        }))
        put("items", JSONArray(d.items.map { itemJson(it) }))
        put("payments", JSONArray(d.payments.map { p ->
            JSONObject().apply { put("id", p.id); put("date", p.date); put("amount", p.amount); put("method", p.method); put("note", p.note); put("creditNoteId", p.creditNoteId) }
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
        projectId = o.optString("projectId"), exchangeRate = o.optDouble("exchangeRate", 1.0),
        custom = o.optJSONObject("custom").toStringMap(),
        sent = o.optJSONArray("sent").objects().map { m ->
            SentMail(m.optString("id", newId()), m.optLong("at"), m.optString("to"), m.optString("kind", "document"), m.optString("token"), m.optBoolean("auto"), m.optLong("openedAt"))
        },
        items = o.optJSONArray("items").objects().map { parseItem(it) },
        payments = o.optJSONArray("payments").objects().map { p ->
            Payment(
                id = p.optString("id", newId()), date = p.optLong("date", today()), amount = p.optDouble("amount", 0.0),
                method = p.optString("method"), note = p.optString("note"), creditNoteId = p.optString("creditNoteId"),
            )
        },
    )

    private fun expenseJson(e: Expense) = JSONObject().apply {
        put("id", e.id); put("date", e.date); put("vendor", e.vendor); put("category", e.category)
        put("description", e.description); put("amount", e.amount); put("taxAmount", e.taxAmount)
        put("method", e.method); put("receiptPaths", JSONArray(e.receiptPaths))
        put("currency", e.currency); put("notes", e.notes); put("created", e.created)
        put("projectId", e.projectId); put("isBill", e.isBill); put("billNumber", e.billNumber); put("supplierId", e.supplierId)
        put("dueDate", e.dueDate); put("paid", e.paid); e.paidDate?.let { put("paidDate", it) }; put("purchaseOrderId", e.purchaseOrderId)
    }

    private fun parseExpense(o: JSONObject) = Expense(
        id = o.optString("id", newId()), date = o.optLong("date", today()), vendor = o.optString("vendor"),
        category = o.optString("category", "Other"), description = o.optString("description"),
        amount = o.optDouble("amount", 0.0), taxAmount = o.optDouble("taxAmount", 0.0),
        method = o.optString("method"), receiptPaths = o.optJSONArray("receiptPaths").strings(),
        currency = o.optString("currency", company.currency), notes = o.optString("notes"),
        created = o.optLong("created", System.currentTimeMillis()),
        projectId = o.optString("projectId"), isBill = o.optBoolean("isBill"), billNumber = o.optString("billNumber"),
        supplierId = o.optString("supplierId"), dueDate = o.optLong("dueDate", o.optLong("date", today())),
        paid = o.optBoolean("paid", true), paidDate = if (o.has("paidDate")) o.optLong("paidDate") else null,
        purchaseOrderId = o.optString("purchaseOrderId"),
    )

    private fun itemJson(i: LineItem) = JSONObject().apply {
        put("id", i.id); put("description", i.description); put("details", i.details); put("qty", i.qty)
        put("unit", i.unit); put("unitPrice", i.unitPrice); put("taxRate", i.taxRate); put("discountPct", i.discountPct)
        put("productId", i.productId)
    }

    private fun parseItem(i: JSONObject) = LineItem(
        id = i.optString("id", newId()), description = i.optString("description"), details = i.optString("details"),
        qty = i.optDouble("qty", 1.0), unit = i.optString("unit"), unitPrice = i.optDouble("unitPrice", 0.0),
        taxRate = i.optDouble("taxRate", 0.0), discountPct = i.optDouble("discountPct", 0.0), productId = i.optString("productId"),
    )

    private fun productJson(p: Product) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("details", p.details); put("unit", p.unit)
        put("price", p.price); put("taxRate", p.taxRate); put("sku", p.sku)
        put("trackStock", p.trackStock); put("openingStock", p.openingStock); put("lowStockAt", p.lowStockAt)
        put("adjustments", JSONArray(p.adjustments.map { a -> JSONObject().put("id", a.id).put("date", a.date).put("qty", a.qty).put("note", a.note) }))
    }

    private fun parseProduct(o: JSONObject) = Product(
        id = o.optString("id", newId()), name = o.optString("name"), details = o.optString("details"),
        unit = o.optString("unit"), price = o.optDouble("price", 0.0), taxRate = o.optDouble("taxRate", 25.0), sku = o.optString("sku"),
        trackStock = o.optBoolean("trackStock"), openingStock = o.optDouble("openingStock", 0.0), lowStockAt = o.optDouble("lowStockAt", 0.0),
        adjustments = o.optJSONArray("adjustments").objects().map { StockAdjustment(it.optString("id", newId()), it.optLong("date"), it.optDouble("qty"), it.optString("note")) },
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

    private fun projectJson(p: Project) = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("customerId", p.customerId); put("status", p.status.name)
        put("budget", p.budget); put("startDate", p.startDate); put("notes", p.notes)
    }

    private fun parseProject(o: JSONObject) = Project(
        id = o.optString("id", newId()), name = o.optString("name"), customerId = o.optString("customerId"),
        status = runCatching { ProjectStatus.valueOf(o.optString("status")) }.getOrDefault(ProjectStatus.ACTIVE),
        budget = o.optDouble("budget", 0.0), startDate = o.optLong("startDate", today()), notes = o.optString("notes"),
    )

    private fun tripJson(t: Trip) = JSONObject().apply {
        put("id", t.id); put("date", t.date); put("from", t.from); put("to", t.to); put("purpose", t.purpose)
        put("km", t.km); put("rate", t.rate); put("roundTrip", t.roundTrip); put("projectId", t.projectId)
        put("customerId", t.customerId); put("billedOn", t.billedOn)
    }

    private fun parseTrip(o: JSONObject) = Trip(
        id = o.optString("id", newId()), date = o.optLong("date", today()), from = o.optString("from"), to = o.optString("to"),
        purpose = o.optString("purpose"), km = o.optDouble("km", 0.0), rate = o.optDouble("rate", 0.0),
        roundTrip = o.optBoolean("roundTrip"), projectId = o.optString("projectId"), customerId = o.optString("customerId"),
        billedOn = o.optString("billedOn"),
    )

    private fun timeJson(t: TimeEntry) = JSONObject().apply {
        put("id", t.id); put("date", t.date); put("task", t.task); put("notes", t.notes); put("minutes", t.minutes); put("rate", t.rate)
        put("billable", t.billable); put("projectId", t.projectId); put("customerId", t.customerId); put("billedOn", t.billedOn); put("startedAt", t.startedAt)
    }
    private fun parseTime(o: JSONObject) = TimeEntry(
        id = o.optString("id", newId()), date = o.optLong("date", today()), task = o.optString("task"), notes = o.optString("notes"),
        minutes = o.optInt("minutes"), rate = o.optDouble("rate", 0.0), billable = o.optBoolean("billable", true),
        projectId = o.optString("projectId"), customerId = o.optString("customerId"), billedOn = o.optString("billedOn"), startedAt = o.optLong("startedAt"),
    )
    private fun linkJson(l: PaymentLink) = JSONObject().apply {
        put("id", l.id); put("number", l.number); put("created", l.created); put("customerId", l.customerId); put("amount", l.amount)
        put("currency", l.currency); put("description", l.description); put("paid", l.paid); l.paidDate?.let { put("paidDate", it) }
        put("method", l.method); l.expires?.let { put("expires", it) }
    }
    private fun parseLink(o: JSONObject) = PaymentLink(
        id = o.optString("id", newId()), number = o.optString("number"), created = o.optLong("created", today()), customerId = o.optString("customerId"),
        amount = o.optDouble("amount", 0.0), currency = o.optString("currency", "DKK"), description = o.optString("description"),
        paid = o.optBoolean("paid"), paidDate = if (o.has("paidDate")) o.optLong("paidDate") else null, method = o.optString("method"),
        expires = if (o.has("expires")) o.optLong("expires") else null,
    )
    fun timeToJson(t: TimeEntry): String = timeJson(t).toString()
    fun timeFromJson(s: String): TimeEntry = parseTime(JSONObject(s))
    fun linkToJson(l: PaymentLink): String = linkJson(l).toString()
    fun linkFromJson(s: String): PaymentLink = parseLink(JSONObject(s))

    private fun JSONObject?.toStringMap(): Map<String, String> =
        if (this == null) emptyMap() else keys().asSequence().associateWith { optString(it) }

    fun projectToJson(p: Project): String = projectJson(p).toString()
    fun projectFromJson(s: String): Project = parseProject(JSONObject(s))
    fun tripToJson(t: Trip): String = tripJson(t).toString()
    fun tripFromJson(s: String): Trip = parseTrip(JSONObject(s))
    fun productToJson(p: Product): String = productJson(p).toString()

    // Drafts of the new kinds of records (kept across app switches).
    fun expenseToJson(e: Expense): String = expenseJson(e).toString()
    fun expenseFromJson(s: String): Expense = parseExpense(JSONObject(s))
    fun recurringToJson(r: Recurring): String = recurringJson(r).toString()
    fun recurringFromJson(s: String): Recurring = parseRecurring(JSONObject(s))
}
