package com.dronedirector.ledgerly.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.round

fun newId(): String = UUID.randomUUID().toString()
fun today(): Long = LocalDate.now().toEpochDay()
fun r2(v: Double): Double = round(v * 100.0) / 100.0

private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")
fun fmtDate(epochDay: Long?): String = if (epochDay == null) "" else LocalDate.ofEpochDay(epochDay).format(dateFmt)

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
)

enum class DocType(val title: String, val plural: String) {
    INVOICE("Invoice", "Invoices"),
    QUOTE("Quote", "Quotes"),
    PROPOSAL("Proposal", "Proposals"),
    CREDIT_NOTE("Credit note", "Credit notes");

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
) {
    val net: Double get() = r2(qty * unitPrice * (1 - discountPct / 100.0))
}

data class Payment(
    val id: String = newId(),
    val date: Long = today(),
    val amount: Double = 0.0,
    val method: String = "Bank transfer",
    val note: String = "",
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
    val created: Long = System.currentTimeMillis(),
) {
    val isDeposit: Boolean get() = depositOf.isNotBlank()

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
) {
    val net: Double get() = r2(amount - taxAmount)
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
) {
    fun toLine(): LineItem = LineItem(description = name, details = details, unit = unit, unitPrice = price, taxRate = taxRate)
}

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
