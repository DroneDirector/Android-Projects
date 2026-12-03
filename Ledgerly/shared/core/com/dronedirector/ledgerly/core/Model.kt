package com.dronedirector.ledgerly.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.round

fun newId(): String = UUID.randomUUID().toString()
fun today(): Long = LocalDate.now().toEpochDay()
fun r2(v: Double): Double = round(v * 100.0) / 100.0

/** Display formats chosen in Settings → Preferences (device setting). */
object Formats {
    val datePatterns = listOf("dd.MM.yyyy", "dd-MM-yyyy", "dd/MM/yyyy", "yyyy-MM-dd", "MM/dd/yyyy", "d. MMM yyyy")
    var datePattern: String = "dd.MM.yyyy"
        set(v) { field = v; fmt = runCatching { DateTimeFormatter.ofPattern(v) }.getOrDefault(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
    internal var fmt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
}
fun fmtDate(epochDay: Long?): String = if (epochDay == null) "" else LocalDate.ofEpochDay(epochDay).format(Formats.fmt)

private val moneyLocale = Locale("da", "DK")
fun fmtNum(v: Double): String = String.format(moneyLocale, "%,.2f", v)
fun fmtMoney(v: Double, currency: String): String = "${fmtNum(v)} $currency"
fun fmtQty(v: Double): String = if (v == Math.floor(v)) v.toLong().toString() else String.format(moneyLocale, "%.2f", v)

/** Reads a number typed with either a comma or a point as the decimal mark. */
fun parseNum(s: String): Double? {
    val t = s.trim().replace(" ", "")
    if (t.isEmpty()) return null
    val norm = if (t.contains(',') && t.contains('.')) {
        if (t.lastIndexOf(',') > t.lastIndexOf('.')) t.replace(".", "").replace(',', '.') else t.replace(",", "")
    } else t.replace(',', '.')
    return norm.toDoubleOrNull()
}

data class Company(
    val name: String = "",
    val address: String = "",
    val email: String = "",
    val phone: String = "",
    val website: String = "",
    val taxId: String = "",
    val taxIdLabel: String = "V-tal",
    val regNo: String = "",
    val bankName: String = "",
    val accountNo: String = "",
    val iban: String = "",
    val swift: String = "",
    val logoPath: String = "",
    val currency: String = "DKK",
    val taxName: String = "MVG",
    val defaultTaxRate: Double = 25.0,
    val invoicePrefix: String = "INV-",
    val quotePrefix: String = "QUO-",
    val proposalPrefix: String = "PRO-",
    val creditPrefix: String = "CN-",
    val poPrefix: String = "PO-",
    val nextPoNo: Int = 1001,
    val nextInvoiceNo: Int = 1001,
    val nextQuoteNo: Int = 1001,
    val nextProposalNo: Int = 1001,
    val nextCreditNo: Int = 1001,
    val paymentTermsDays: Int = 14,
    val quoteValidDays: Int = 30,
    val defaultNotes: String = "Thank you for your business.",
    val defaultTerms: String = "",
    val emailSubject: String = "{type} {number} from {company}",
    val emailBody: String = "Hello {customer},\n\nPlease find attached {type_lower} {number} for {total}, due {due}.\n\nKind regards,\n{company}",
    val showDeliveryDate: Boolean = false,
    val reminderSubject: String = "Reminder: {type} {number} from {company}",
    val reminderBody: String = "Hello {customer},\n\nThis is a friendly reminder that {type_lower} {number} of {balance} was due on {due}. If you have already paid, please disregard this message.\n\nKind regards,\n{company}",
    val expenseCategories: List<String> = DefaultExpenseCategories,
    /** Length of one MVG reporting period in months (2 in the Faroe Islands). */
    val mvgPeriodMonths: Int = 2,
    /** Language of invoices, quotes etc.: "en", "da" or "fo" (customers can override). */
    val docLanguage: String = "en",
    /** Your own extra fields on customers and documents. */
    val customFields: List<CustomField> = emptyList(),
    /** Mileage allowance per km (in [currency]). */
    val mileageRate: Double = 0.0,
    /** Sending e-mail from the app through your own mail account. */
    val smtp: SmtpSettings = SmtpSettings(),
    /** Show when a customer has opened an e-mailed invoice (needs Ledgerly Cloud). */
    val emailTracking: Boolean = true,
    val autoReminders: Boolean = false,
    val autoFirstAfterDays: Int = 3,
    val autoEveryDays: Int = 14,
    val autoMaxCount: Int = 3,
    /** A friendly "payment due soon" note a few days before the due date. */
    val autoBeforeDue: Boolean = false,
    val autoBeforeDays: Int = 3,
    /** Reminders get firmer: "Reminder", "2nd reminder", "Final notice". */
    val autoEscalate: Boolean = true,
    /** Reminder fee added to an overdue invoice (0 = none), optionally with each automatic reminder. */
    val reminderFee: Double = 0.0,
    val autoAddFee: Boolean = false,
    /** Late interest in % per month on overdue balances (0 = none). */
    val lateInterestPct: Double = 0.0,
    /** Bank balance you entered for the cash-flow forecast, and when. */
    val bankBalance: Double = 0.0,
    val bankBalanceDate: Long = 0L,
    /** Your company's Peppol / EAN endpoint for e-invoices (optional). */
    val peppolId: String = "",
    /** Two-letter country code (FO = Faroe Islands), used in e-invoices. */
    val countryCode: String = "FO",
    val srPrefix: String = "SR-",
    val nextSrNo: Int = 1001,
    /** Your tax rates (the default is pre-selected on new lines). */
    val taxRates: List<TaxRate> = DefaultTaxRates,
    // ---- PDF template options ----
    val pdfShowLogo: Boolean = true,
    val pdfFooter: String = "",
    /** 0.9 = small, 1.0 = normal, 1.12 = large text. */
    val pdfFontScale: Double = 1.0,
    val pdfShowPayOptions: Boolean = true,
    val pdfSignature: Boolean = false,
    val pdfShowSku: Boolean = false,
    /** "A4" or "LETTER". */
    val pdfPaper: String = "A4",
    // ---- online payment ----
    /** MobilePay number (phone or MobilePay Box/Erhverv number). */
    val mobilePay: String = "",
    /** PayPal.me name, e.g. "dronedirector". */
    val payPalMe: String = "",
    /** Show a bank-transfer QR code (EPC / SEPA) on invoices — needs IBAN + BIC. */
    val bankQr: Boolean = true,
    /** Subscription plans (Advanced billing). */
    val plans: List<Plan> = emptyList(),
    val template: String = TemplateId.CLASSIC.name,
    val accent: Long = Accents.first().argb,
)

data class Customer(
    val id: String = newId(),
    val name: String = "",
    val contact: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val taxId: String = "",
    val notes: String = "",
    val created: Long = today(),
    /** Document language for this customer; blank = the company default. */
    val language: String = "",
    /** "customer", "supplier" or "both". */
    val kind: String = "customer",
    /** Default currency for this customer's documents; blank = the company currency. */
    val currency: String = "",
    /** EAN / GLN or Peppol ID for e-invoices (public customers). */
    val peppolId: String = "",
    /** Two-letter country code; blank = same as your company. */
    val countryCode: String = "",
    val custom: Map<String, String> = emptyMap(),
) {
    val isSupplier: Boolean get() = kind == "supplier" || kind == "both"
    val isCustomer: Boolean get() = kind != "supplier"
}

enum class DocType(val title: String, val plural: String) {
    INVOICE("Invoice", "Invoices"),
    QUOTE("Quote", "Quotes"),
    PROPOSAL("Proposal", "Proposals"),
    CREDIT_NOTE("Credit note", "Credit notes"),
    PURCHASE_ORDER("Purchase order", "Purchase orders"),
    SALES_RECEIPT("Sales receipt", "Sales receipts");

    /** Sales documents (purchase orders go to suppliers). */
    val isSales: Boolean get() = this != PURCHASE_ORDER
    /** Counts as a sale (revenue): invoices and sales receipts. */
    val isSale: Boolean get() = this == INVOICE || this == SALES_RECEIPT

    /** In the app's language ([title] stays English for internal use). */
    val label: String get() = tr(title)
    val pluralLabel: String get() = tr(plural)
}

enum class DocStatus(val label: String) {
    DRAFT("Draft"), SENT("Sent"), ACCEPTED("Accepted"), DECLINED("Declined"), PAID("Paid"), CANCELLED("Cancelled")
}

data class LineItem(
    val id: String = newId(),
    val description: String = "",
    val details: String = "",
    val qty: Double = 1.0,
    val unit: String = "",
    val unitPrice: Double = 0.0,
    val taxRate: Double = 25.0,
    val discountPct: Double = 0.0,
    /** The product this line came from (for stock). */
    val productId: String = "",
) {
    val net: Double get() = r2(qty * unitPrice * (1 - discountPct / 100.0))
}

data class Payment(
    val id: String = newId(),
    val date: Long = today(),
    val amount: Double = 0.0,
    val method: String = "Bank transfer",
    val note: String = "",
    /** Set when this "payment" is credit from a credit note (not cash). */
    val creditNoteId: String = "",
)

data class Doc(
    val id: String = newId(),
    val type: DocType = DocType.INVOICE,
    val number: String = "",
    val customerId: String = "",
    val issueDate: Long = today(),
    val dueDate: Long = today() + 14,
    val deliveryDate: Long? = null,
    val reference: String = "",
    val status: DocStatus = DocStatus.DRAFT,
    val items: List<LineItem> = emptyList(),
    val discountPct: Double = 0.0,
    val intro: String = "",
    val notes: String = "",
    val terms: String = "",
    val template: String = "",
    val currency: String = "DKK",
    val payments: List<Payment> = emptyList(),
    val sourceId: String = "",
    /** For deposit invoices: the quote/proposal the deposit is for, and the percentage. */
    val depositOf: String = "",
    val depositPct: Double = 0.0,
    /** Set when the invoice was made by a recurring profile. */
    val recurringId: String = "",
    val projectId: String = "",
    /** Company-currency units per 1 unit of [currency] (1.0 when it's the company currency). */
    val exchangeRate: Double = 1.0,
    val custom: Map<String, String> = emptyMap(),
    /** E-mails sent from the app for this document (invoice and reminders). */
    val sent: List<SentMail> = emptyList(),
    val created: Long = System.currentTimeMillis(),
) {
    val isDeposit: Boolean get() = depositOf.isNotBlank()
    val reminderCount: Int get() = sent.count { it.kind == "reminder" }
    /** Converts an amount in this document's currency to the company currency. */
    fun toBase(v: Double): Double = r2(v * exchangeRate)

    val subtotal: Double get() = r2(items.sumOf { it.net })
    val discountAmount: Double get() = r2(subtotal * discountPct / 100.0)
    val net: Double get() = r2(subtotal - discountAmount)

    /** Tax per rate, after the document-level discount. */
    val taxByRate: List<Pair<Double, Double>>
        get() = items.groupBy { it.taxRate }.filterKeys { it != 0.0 }.map { (rate, list) ->
            val base = list.sumOf { it.net } * (1 - discountPct / 100.0)
            rate to r2(base * rate / 100.0)
        }.sortedBy { it.first }

    val tax: Double get() = r2(taxByRate.sumOf { it.second })
    val total: Double get() = r2(net + tax)
    val paid: Double get() = r2(payments.sumOf { it.amount })
    val balance: Double get() = r2(total - paid)

    fun isOverdue(now: Long = today()): Boolean =
        type == DocType.INVOICE && status == DocStatus.SENT && balance > 0.005 && dueDate < now

    fun displayStatus(now: Long = today()): String = when {
        type == DocType.INVOICE && status == DocStatus.SENT && paid > 0.005 && balance > 0.005 ->
            if (isOverdue(now)) "Overdue" else "Partly paid"
        isOverdue(now) -> "Overdue"
        else -> status.label
    }
}

enum class TemplateId(val label: String, val blurb: String) {
    CLASSIC("Classic", "Timeless layout with clean rules and a boxed total"),
    MODERN("Modern", "Thin accent bar, airy sans-serif, tinted table header"),
    MINIMAL("Minimal", "Black and grey only, generous white space"),
    EXECUTIVE("Executive", "Serif headings, side rule and a framed amount due"),
    CORPORATE("Corporate", "Light header band with your logo, ruled table, boxed total"),
    ELEGANT("Elegant", "Centred serif heading between fine double rules"),
    SWISS("Swiss", "Grid-based with a big title and a strong accent rule"),
    BOLD("Bold", "Large heading, banded rows and a tinted total"),
    STUDIO("Studio", "Accent corner, soft row bands and clean type"),
    LEDGER("Ledger", "Full grid like an accountant's ledger"),
    NORDIC("Nordic", "Calm and airy with a centred logo and a soft total"),
    HERITAGE("Heritage", "Traditional serif with a side rule and boxed total"),
    FRESH("Fresh", "Light tints throughout — friendly and clear"),
    CONSULTANT("Consultant", "Title first, your logo on the right, crisp lines"),
    ARCHITECT("Architect", "Thin page frame and a precise boxed table"),
    MONOCHROME("Monochrome", "Black only — the most ink-friendly design"),
    BANNER("Banner", "Header band with a matching footer line"),
    PREMIUM("Premium", "Serif, framed amount due and fine double rules"),
    TECH("Tech", "Crisp look with an accent corner and banded rows"),
    BOUTIQUE("Boutique", "Centred serif with soft tinted accents"),
    SLATE("Slate", "Neutral greys, title first, footer line"),
    FOLIO("Folio", "Editorial serif with a big title column"),
    HORIZON("Horizon", "Wide header band and a calm tinted total"),
    SIGNATURE("Signature", "Framed page and ledger table for formal documents"),
}

data class Accent(val name: String, val argb: Long)

val Accents = listOf(
    Accent("Navy", 0xFF0F2A44),
    Accent("Teal", 0xFF0F766E),
    Accent("Slate", 0xFF334155),
    Accent("Burgundy", 0xFF7F1D1D),
    Accent("Forest", 0xFF166534),
    Accent("Royal", 0xFF1D4ED8),
    Accent("Charcoal", 0xFF111111),
)

val DefaultExpenseCategories = listOf(
    "Materials", "Equipment", "Software & subscriptions", "Travel", "Fuel & vehicle", "Meals & entertainment",
    "Rent & premises", "Phone & internet", "Marketing", "Insurance", "Office supplies", "Professional services",
    "Bank fees", "Training", "Other",
)

/** Money going out. [amount] is the total paid incl. tax; [taxAmount] is the tax (MVG) included in it. */
data class Expense(
    val id: String = newId(),
    val date: Long = today(),
    val vendor: String = "",
    val category: String = "Other",
    val description: String = "",
    val amount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val method: String = "Card",
    val currency: String = "DKK",
    val notes: String = "",
    val receiptPaths: List<String> = emptyList(),
    val created: Long = System.currentTimeMillis(),
    val projectId: String = "",
    /** A supplier bill to pay later (otherwise an expense that's already paid). */
    val isBill: Boolean = false,
    val billNumber: String = "",
    val supplierId: String = "",
    val dueDate: Long = today() + 14,
    val paid: Boolean = true,
    val paidDate: Long? = null,
    /** The purchase order this bill came from. */
    val purchaseOrderId: String = "",
) {
    val net: Double get() = r2(amount - taxAmount)
    val unpaid: Boolean get() = isBill && !paid
}

/** Something you sell, ready to add to any document. */
data class Product(
    val id: String = newId(),
    val name: String = "",
    val details: String = "",
    val unit: String = "",
    val price: Double = 0.0,
    val taxRate: Double = 25.0,
    val sku: String = "",
    val trackStock: Boolean = false,
    val openingStock: Double = 0.0,
    val lowStockAt: Double = 0.0,
    val adjustments: List<StockAdjustment> = emptyList(),
) {
    fun toLine(): LineItem = LineItem(description = name, details = details, unit = unit, unitPrice = price, taxRate = taxRate, productId = id)
}

data class StockAdjustment(val id: String = newId(), val date: Long = today(), val qty: Double = 0.0, val note: String = "")

enum class Frequency(val label: String, val months: Int, val days: Int) {
    WEEKLY("Every week", 0, 7),
    MONTHLY("Every month", 1, 0),
    QUARTERLY("Every 3 months", 3, 0),
    HALF_YEARLY("Every 6 months", 6, 0),
    YEARLY("Every year", 12, 0);

    fun next(epochDay: Long): Long {
        val d = java.time.LocalDate.ofEpochDay(epochDay)
        return (if (days > 0) d.plusDays(days.toLong()) else d.plusMonths(months.toLong())).toEpochDay()
    }
}

/** A template that creates an invoice automatically on a schedule. */
data class Recurring(
    val id: String = newId(),
    val name: String = "",
    val customerId: String = "",
    val items: List<LineItem> = emptyList(),
    val discountPct: Double = 0.0,
    val notes: String = "",
    val terms: String = "",
    val template: String = "",
    val frequency: Frequency = Frequency.MONTHLY,
    val nextDate: Long = today(),
    val endDate: Long? = null,
    val paymentTermsDays: Int = 14,
    /** true = created invoices are marked as sent (ready to e-mail); false = created as drafts. */
    val markSent: Boolean = false,
    val active: Boolean = true,
    val generatedCount: Int = 0,
) {
    val net: Double get() = r2(items.sumOf { it.net } * (1 - discountPct / 100.0))
}

/** Fills the e-mail template placeholders for a document. */
fun fillTemplate(t: String, d: Doc, c: Company, customer: Customer?): String = t
    .replace("{type}", d.type.title).replace("{type_lower}", d.type.title.lowercase())
    .replace("{number}", d.number).replace("{company}", c.name)
    .replace("{customer}", customer?.contact?.ifBlank { null } ?: customer?.name ?: "")
    .replace("{total}", fmtMoney(d.total, d.currency)).replace("{balance}", fmtMoney(d.balance, d.currency))
    .replace("{due}", fmtDate(d.dueDate)).replace("{date}", fmtDate(d.issueDate))

/** Your own extra field, e.g. "Project location" or "Flight permit no.". */
data class CustomField(
    val id: String = newId(),
    val label: String = "",
    /** "customer" or "document". */
    val appliesTo: String = "document",
    val onPdf: Boolean = true,
)

data class SmtpSettings(
    val host: String = "",
    val port: Int = 587,
    /** "starttls" (port 587), "ssl" (port 465) or "none". */
    val security: String = "starttls",
    val user: String = "",
    val password: String = "",
    val fromName: String = "",
    val fromEmail: String = "",
    /** Send yourself a copy of every e-mail. */
    val bccSelf: Boolean = false,
) {
    val configured: Boolean get() = host.isNotBlank() && fromEmail.contains("@")
}

data class SentMail(
    val id: String = newId(),
    val at: Long = System.currentTimeMillis(),
    val to: String = "",
    /** "document", "reminder" or "notice" (payment due soon). */
    val kind: String = "document",
    /** Tracking token (blank when tracking was off). */
    val token: String = "",
    val auto: Boolean = false,
    /** When the customer first opened it (0 = not seen yet / unknown). */
    val openedAt: Long = 0,
)

enum class ProjectStatus(val label: String) { ACTIVE("Active"), DONE("Finished") }

/** A job — e.g. one drone shoot — that quotes, invoices, expenses and trips can belong to. */
data class Project(
    val id: String = newId(),
    val name: String = "",
    val customerId: String = "",
    val status: ProjectStatus = ProjectStatus.ACTIVE,
    val budget: Double = 0.0,
    val startDate: Long = today(),
    val notes: String = "",
)

/** A business trip for the mileage log. */
data class Trip(
    val id: String = newId(),
    val date: Long = today(),
    val from: String = "",
    val to: String = "",
    val purpose: String = "",
    val km: Double = 0.0,
    /** Rate per km used for this trip (company currency). */
    val rate: Double = 0.0,
    val roundTrip: Boolean = false,
    val projectId: String = "",
    val customerId: String = "",
    /** The invoice the trip was billed on, if any. */
    val billedOn: String = "",
) {
    val distance: Double get() = if (roundTrip) km * 2 else km
    val amount: Double get() = r2(distance * rate)
}

/** One of up to 10 companies in the account. [data] holds a non-active company's data (JSON). */
data class Book(
    val id: String, val name: String, val data: String? = null,
    /** Set when the company is shared with other users through Ledgerly Cloud. */
    val sharedId: String = "",
    /** Your role in a shared company: owner, admin, accountant, staff or viewer. */
    val role: String = "owner",
    val sharedVersion: Long = 0,
    /** Changed here since the last upload. */
    val dirty: Boolean = false,
) {
    val shared: Boolean get() = sharedId.isNotBlank()
}

/** What each role may do in a shared company. */
object Roles {
    val all = listOf("owner", "admin", "accountant", "staff", "viewer")
    fun label(r: String) = when (r) { "owner" -> "Owner"; "admin" -> "Admin"; "accountant" -> "Accountant"; "staff" -> "Staff"; else -> "View only" }
    fun canEdit(r: String) = r != "viewer"
    fun canManageUsers(r: String) = r == "owner" || r == "admin"
    fun canSeeReports(r: String) = r != "staff"
    fun canDelete(r: String) = r == "owner" || r == "admin" || r == "accountant"
    fun canChangeSettings(r: String) = r == "owner" || r == "admin"
}

data class TaxRate(val id: String = newId(), val name: String = "", val rate: Double = 0.0, val isDefault: Boolean = false)

val DefaultTaxRates = listOf(
    TaxRate("mvg25", "MVG", 25.0, true),
    TaxRate("zero", "0 %", 0.0),
    TaxRate("exempt", "Exempt", 0.0),
)

/** Time spent on work — billable to a customer or project. [startedAt] > 0 = timer running. */
data class TimeEntry(
    val id: String = newId(),
    val date: Long = today(),
    val task: String = "",
    val notes: String = "",
    val minutes: Int = 0,
    val rate: Double = 0.0,
    val billable: Boolean = true,
    val projectId: String = "",
    val customerId: String = "",
    val billedOn: String = "",
    val startedAt: Long = 0L,
) {
    val running: Boolean get() = startedAt > 0
    /** Minutes including a running timer. */
    fun totalMinutes(now: Long = System.currentTimeMillis()): Int = minutes + if (running) ((now - startedAt) / 60_000L).toInt() else 0
    val hours: Double get() = minutes / 60.0
    val amount: Double get() = r2(hours * rate)
}

/** A request for money without an invoice — shared as a link / QR code. */
data class PaymentLink(
    val id: String = newId(),
    val number: String = "",
    val created: Long = today(),
    val customerId: String = "",
    val amount: Double = 0.0,
    val currency: String = "DKK",
    val description: String = "",
    val paid: Boolean = false,
    val paidDate: Long? = null,
    val method: String = "",
    val expires: Long? = null,
)

/** A subscription plan — assigning it to a customer makes a recurring invoice. */
data class Plan(
    val id: String = newId(),
    val name: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val taxRate: Double = 25.0,
    val frequency: Frequency = Frequency.MONTHLY,
)


/** One line in the activity log: who did what, and when (kept per company, synced with it). */
data class Activity(
    val id: String = newId(),
    val at: Long = System.currentTimeMillis(),
    /** Name / e-mail of the person signed in. */
    val who: String = "",
    /** "Created", "Edited", "Deleted", "Payment recorded", "Sent by e-mail", "Reminder sent", "Status changed", "Settings changed", "Bank import". */
    val action: String = "",
    /** "Invoice", "Customer", "Expense", … */
    val kind: String = "",
    /** Readable description, e.g. "1023 · Jens Hansen · 1.250,00 kr". */
    val label: String = "",
    /** Id of the item (to open it), blank when deleted / none. */
    val ref: String = "",
)
