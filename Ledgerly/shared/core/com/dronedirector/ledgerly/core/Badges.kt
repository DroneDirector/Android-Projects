package com.dronedirector.ledgerly.core

/**
 * Silent badges. Nothing is stored and nothing ever pops up: every badge is worked out from the
 * books themselves whenever the Badges page is opened. Two kinds:
 *  - milestones (volume): first invoice, 10 / 100 / 1,000 invoices, …
 *  - good habits: paid on time in a row, days with no overdue invoices, statements, bank imports, …
 * Each badge has tiers (Bronze → Silver → Gold → Platinum → Diamond …); every tier earns points,
 * and the points give your level.
 */
object Badges {
    enum class Group(val title: String) { MILESTONES("Milestones"), HABITS("Good habits"), CUSTOMERS("Customers & sales"), WORK("Time & projects"), CRAFT("Craft") }

    data class Badge(
        val id: String,
        val group: Group,
        /** Name of the badge for each tier, e.g. "First invoice", "10 invoices", … */
        val tierNames: List<String>,
        val goals: List<Double>,
        val value: Double,
        /** Short line about what it's for. */
        val about: String,
        /** Date each reached tier was earned (epoch day), when it can be known. */
        val earnedOn: List<Long?> = emptyList(),
    ) {
        val tier: Int get() = goals.count { value >= it }
        val earned: Boolean get() = tier > 0
        val maxed: Boolean get() = tier >= goals.size
        val name: String get() = tierNames[(tier - 1).coerceAtLeast(0)]
        val nextName: String? get() = tierNames.getOrNull(tier)
        val nextGoal: Double? get() = goals.getOrNull(tier)
        /** 0..1 progress towards the next tier. */
        val progress: Float get() {
            val n = nextGoal ?: return 1f
            val from = goals.getOrNull(tier - 1) ?: 0.0
            return ((value - from) / (n - from)).toFloat().coerceIn(0f, 1f)
        }
        val points: Int get() = (1..tier).sumOf { it * 10 }
    }

    val metals = listOf("Bronze", "Silver", "Gold", "Platinum", "Diamond", "Master", "Grandmaster", "Legend", "Myth", "Eternal")

    val ranks = listOf(
        0 to "Newcomer", 30 to "Apprentice", 100 to "Bookkeeper", 250 to "Senior Bookkeeper", 500 to "Accountant",
        900 to "Senior Accountant", 1400 to "Controller", 2100 to "Finance Manager", 3000 to "Treasurer",
        4200 to "Finance Director", 5600 to "CFO", 7500 to "Tycoon",
    )

    data class Level(val number: Int, val rank: String, val points: Int, val from: Int, val to: Int?) {
        val progress: Float get() = if (to == null) 1f else ((points - from).toFloat() / (to - from)).coerceIn(0f, 1f)
    }

    fun level(points: Int): Level {
        val i = ranks.indexOfLast { points >= it.first }.coerceAtLeast(0)
        return Level(i + 1, ranks[i].second, points, ranks[i].first, ranks.getOrNull(i + 1)?.first)
    }

    /** The date the n-th item happened (for "earned on"). */
    private fun nth(dates: List<Long>, goals: List<Double>): List<Long?> {
        val s = dates.sorted()
        return goals.map { g -> s.getOrNull(g.toInt() - 1) }
    }

    private fun counted(id: String, group: Group, names: List<String>, goals: List<Int>, dates: List<Long>, about: String) =
        Badge(id, group, names, goals.map { it.toDouble() }, dates.size.toDouble(), about, nth(dates, goals.map { it.toDouble() }))

    private fun n(x: Int) = String.format(java.util.Locale("da", "DK"), "%,d", x)

    fun all(st: Store): List<Badge> {
        val base = st.company.currency
        val issued = st.docs.filter { it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED }
        val invoices = issued.filter { it.type == DocType.INVOICE }
        val quotes = issued.filter { it.type == DocType.QUOTE }
        val payments = invoices.flatMap { d -> d.payments.filter { it.creditNoteId.isBlank() }.map { d to it } }
        val today = today()
        val out = mutableListOf<Badge>()

        // ---------- Milestones ----------
        val invGoals = listOf(1, 10, 25, 50, 100, 250, 500, 1000, 2500, 5000)
        out += counted("invoices", Group.MILESTONES, invGoals.map { if (it == 1) "First invoice" else trf("{0} invoices", n(it)) }, invGoals,
            invoices.map { it.issueDate }, "Invoices sent to customers")
        val payGoals = listOf(1, 10, 50, 100, 250, 500, 1000, 2500)
        out += counted("payments", Group.MILESTONES, payGoals.map { if (it == 1) "First payment received" else trf("{0} payments received", n(it)) }, payGoals,
            payments.map { it.second.date }, "Payments recorded on your invoices")
        // Money invoiced and received, in the company currency.
        val moneyGoals = listOf(1_000.0, 10_000.0, 50_000.0, 100_000.0, 250_000.0, 500_000.0, 1_000_000.0, 2_500_000.0, 5_000_000.0, 10_000_000.0)
        fun moneyName(g: Double) = fmtMoney(g, base).replace(Regex("[.,]00(?=\\D*$)"), "")
        run {
            var acc = 0.0
            val hits = MutableList<Long?>(moneyGoals.size) { null }
            invoices.sortedBy { it.issueDate }.forEach { d -> acc += d.toBase(d.total); moneyGoals.forEachIndexed { i, g -> if (hits[i] == null && acc >= g) hits[i] = d.issueDate } }
            out += Badge("invoiced", Group.MILESTONES, moneyGoals.map { trf("{0} invoiced", moneyName(it)) }, moneyGoals, acc, "Total value of your invoices", hits)
        }
        run {
            var acc = 0.0
            val hits = MutableList<Long?>(moneyGoals.size) { null }
            payments.sortedBy { it.second.date }.forEach { (d, p) -> acc += d.toBase(p.amount); moneyGoals.forEachIndexed { i, g -> if (hits[i] == null && acc >= g) hits[i] = p.date } }
            out += Badge("received", Group.MILESTONES, moneyGoals.map { trf("{0} received", moneyName(it)) }, moneyGoals, acc, "Money actually paid to you", hits)
        }
        val bigGoals = listOf(5_000.0, 10_000.0, 25_000.0, 50_000.0, 100_000.0, 250_000.0, 500_000.0, 1_000_000.0)
        run {
            val best = invoices.maxOfOrNull { it.toBase(it.total) } ?: 0.0
            val hits = bigGoals.map { g -> invoices.filter { it.toBase(it.total) >= g }.minOfOrNull { it.issueDate } }
            out += Badge("big", Group.MILESTONES, bigGoals.map { trf("Single invoice of {0}", moneyName(it)) }, bigGoals, best, "Your largest single invoice", hits)
        }
        val firstDay = issued.minOfOrNull { it.issueDate }
        val yearGoals = listOf(1, 2, 3, 5, 10, 15, 20, 25)
        run {
            val years = if (firstDay == null) 0.0 else (today - firstDay) / 365.25
            out += Badge("years", Group.MILESTONES, yearGoals.map { if (it == 1) "1 year in business" else trf("{0} years in business", it) },
                yearGoals.map { it.toDouble() }, years, "Since your first document in Ledgerly Pro",
                yearGoals.map { y -> firstDay?.let { f -> (f + (y * 365.25).toLong()).takeIf { it <= today } } })
        }
        val monthGoals = listOf(3, 6, 12, 24, 36, 60, 120)
        run {
            val months = invoices.map { java.time.LocalDate.ofEpochDay(it.issueDate).withDayOfMonth(1).toEpochDay() }.distinct().sorted()
            out += Badge("activeMonths", Group.MILESTONES, monthGoals.map { trf("Invoiced in {0} different months", it) }, monthGoals.map { it.toDouble() },
                months.size.toDouble(), "Months with at least one invoice", nth(months, monthGoals.map { it.toDouble() }))
        }

        // ---------- Good habits ----------
        // Paid on time, in a row (invoices in due-date order; one late payment starts again from 0).
        run {
            val paidInv = invoices.filter { it.balance <= 0.005 && it.payments.isNotEmpty() }.sortedBy { it.dueDate }
            var cur = 0; var best = 0
            val g = listOf(1, 5, 10, 25, 50, 100, 250, 500)
            val hits = MutableList<Long?>(g.size) { null }
            paidInv.forEach { d ->
                val paidOn = d.payments.maxOf { it.date }
                if (paidOn <= d.dueDate) { cur++; if (cur > best) { best = cur; g.forEachIndexed { i, x -> if (hits[i] == null && best >= x) hits[i] = paidOn } } } else cur = 0
            }
            out += Badge("onTime", Group.HABITS, g.map { if (it == 1) "Paid on time" else trf("Paid on time {0} in a row", it) }, g.map { it.toDouble() },
                best.toDouble(), "Best run of invoices paid by their due date", hits)
        }
        // Days with no overdue invoice (best run so far).
        run {
            val g = listOf(7, 30, 60, 90, 180, 365, 730)
            val start = invoices.minOfOrNull { it.issueDate }
            var best = 0L
            val hits = MutableList<Long?>(g.size) { null }
            if (start != null) {
                // Every stretch of days in which some invoice was overdue.
                val bad = invoices.mapNotNull { d ->
                    val settled = if (d.balance <= 0.005) d.payments.maxOfOrNull { it.date } ?: d.dueDate else today
                    if (settled > d.dueDate) (d.dueDate + 1) to settled else null
                }.sortedBy { it.first }
                var clearFrom: Long = start
                fun stretch(to: Long) {
                    val len = to - clearFrom
                    if (len > best) best = len
                    g.forEachIndexed { i, x -> if (hits[i] == null && len >= x) hits[i] = clearFrom + x }
                }
                bad.forEach { (a, b) ->
                    if (a > clearFrom) stretch(a)
                    clearFrom = maxOf(clearFrom, b + 1)
                }
                if (today >= clearFrom) stretch(today + 1)
            }
            out += Badge("noOverdue", Group.HABITS, g.map { trf("{0} days with no overdue invoices", it) }, g.map { it.toDouble() }, best.toDouble(),
                "Longest stretch where no invoice was past its due date", hits)
        }
        val acts = st.activity
        fun actDates(pred: (Activity) -> Boolean) = acts.filter(pred).map { it.at / 86_400_000L }
        out += counted("statements", Group.HABITS, listOf(1, 10, 25, 50, 100).map { if (it == 1) "First customer statement sent" else trf("{0} customer statements sent", it) },
            listOf(1, 10, 25, 50, 100), actDates { it.kind == "Statement" && it.action == "Sent by e-mail" }, "Keeping customers up to date on their account")
        out += counted("bank", Group.HABITS, listOf(1, 4, 12, 26, 52, 104).map { if (it == 1) "First bank import" else trf("{0} bank imports", it) },
            listOf(1, 4, 12, 26, 52, 104), actDates { it.action == "Bank import" }, "Matching your bank statement to your books")
        out += counted("receipts", Group.HABITS, listOf(1, 10, 50, 100, 250, 500, 1000).map { if (it == 1) "First receipt kept" else trf("{0} receipts kept", it) },
            listOf(1, 10, 50, 100, 250, 500, 1000), st.expenses.filter { it.receiptPaths.isNotEmpty() }.map { it.date }, "Expenses with the receipt attached")
        out += counted("expenses", Group.HABITS, listOf(1, 10, 50, 100, 250, 500, 1000, 2500).map { if (it == 1) "First expense" else trf("{0} expenses recorded", it) },
            listOf(1, 10, 50, 100, 250, 500, 1000, 2500), st.expenses.map { it.date }, "Every cost written down")
        out += counted("billsPaid", Group.HABITS, listOf(1, 10, 50, 100, 250).map { if (it == 1) "First bill paid" else trf("{0} bills paid", it) },
            listOf(1, 10, 50, 100, 250), st.expenses.filter { it.isBill && it.paid }.map { it.paidDate ?: it.date }, "Supplier bills marked as paid")
        out += counted("reminders", Group.HABITS, listOf(1, 10, 50, 100).map { if (it == 1) "First payment reminder" else trf("{0} payment reminders", it) },
            listOf(1, 10, 50, 100), invoices.flatMap { d -> d.sent.filter { it.kind == "reminder" || it.kind == "notice" }.map { it.at / 86_400_000L } }, "Following up on money owed to you")
        out += counted("emails", Group.HABITS, listOf(1, 10, 50, 250, 1000, 2500).map { if (it == 1) "First document e-mailed" else trf("{0} documents e-mailed", it) },
            listOf(1, 10, 50, 250, 1000, 2500), st.docs.flatMap { d -> d.sent.filter { it.kind == "document" }.map { it.at / 86_400_000L } }, "Sent straight from Ledgerly Pro")
        run {
            // Quarters with both income and expenses recorded — tidy books, ready for VAT.
            val qOf = { day: Long -> java.time.LocalDate.ofEpochDay(day).let { it.year * 4 + (it.monthValue - 1) / 3 } }
            val qi = invoices.map { qOf(it.issueDate) }.toSet(); val qe = st.expenses.map { qOf(it.date) }.toSet()
            val both = (qi intersect qe).sorted()
            val g = listOf(1, 4, 8, 12, 20, 40)
            out += Badge("quarters", Group.HABITS, g.map { if (it == 1) "First complete quarter" else trf("{0} complete quarters", it) }, g.map { it.toDouble() },
                both.size.toDouble(), "Quarters with both sales and expenses recorded",
                g.map { x -> both.getOrNull(x - 1)?.let { q -> java.time.LocalDate.of(q / 4, (q % 4) * 3 + 3, 1).plusMonths(1).minusDays(1).toEpochDay() } })
        }

        // ---------- Customers & sales ----------
        out += counted("customers", Group.CUSTOMERS, listOf(1, 5, 10, 25, 50, 100, 250, 500, 1000).map { if (it == 1) "First customer" else trf("{0} customers", it) },
            listOf(1, 5, 10, 25, 50, 100, 250, 500, 1000), st.customers.mapNotNull { c -> st.docs.filter { it.customerId == c.id }.minOfOrNull { it.issueDate } }, "Customers you've done business with")
        run {
            val loyal = st.customers.map { c -> invoices.filter { it.customerId == c.id }.map { it.issueDate }.sorted() }
            val g = listOf(5, 10, 25, 50, 100)
            val best = loyal.maxOfOrNull { it.size } ?: 0
            out += Badge("loyal", Group.CUSTOMERS, g.map { trf("A customer with {0} invoices", it) }, g.map { it.toDouble() }, best.toDouble(),
                "Your most loyal customer", g.map { x -> loyal.mapNotNull { it.getOrNull(x - 1) }.minOrNull() })
        }
        out += counted("quotes", Group.CUSTOMERS, listOf(1, 10, 25, 50, 100, 250, 500).map { if (it == 1) "First quote" else trf("{0} quotes", it) },
            listOf(1, 10, 25, 50, 100, 250, 500), quotes.map { it.issueDate }, "Quotes sent to customers")
        out += counted("won", Group.CUSTOMERS, listOf(1, 5, 10, 25, 50, 100, 250).map { if (it == 1) "First quote accepted" else trf("{0} quotes accepted", it) },
            listOf(1, 5, 10, 25, 50, 100, 250),
            quotes.filter { q -> q.status == DocStatus.ACCEPTED || st.docs.any { it.sourceId == q.id && it.type == DocType.INVOICE } }.map { it.issueDate }, "Quotes your customers said yes to")
        out += counted("proposals", Group.CUSTOMERS, listOf(1, 5, 25, 100).map { if (it == 1) "First proposal" else trf("{0} proposals", it) },
            listOf(1, 5, 25, 100), issued.filter { it.type.name == "PROPOSAL" }.map { it.issueDate }, "Detailed proposals")
        out += counted("salesReceipts", Group.CUSTOMERS, listOf(1, 10, 50, 100, 500, 1000).map { if (it == 1) "First sales receipt" else trf("{0} sales receipts", it) },
            listOf(1, 10, 50, 100, 500, 1000), issued.filter { it.type == DocType.SALES_RECEIPT }.map { it.issueDate }, "Paid on the spot")
        out += counted("links", Group.CUSTOMERS, listOf(1, 10, 50, 100, 250).map { if (it == 1) "First payment link paid" else trf("{0} payment links paid", it) },
            listOf(1, 10, 50, 100, 250), st.links.filter { it.paid }.map { it.paidDate ?: today }, "Paid online through a link")
        out += counted("recurring", Group.CUSTOMERS, listOf(1, 3, 10, 25, 50).map { if (it == 1) "First recurring invoice" else trf("{0} recurring invoices", it) },
            listOf(1, 3, 10, 25, 50), st.recurring.map { today }, "Income that runs by itself")
        run {
            val auto = invoices.filter { it.recurringId.isNotBlank() }.map { it.issueDate }
            out += counted("autoInvoices", Group.CUSTOMERS, listOf(1, 12, 50, 100, 500).map { if (it == 1) "First automatic invoice" else trf("{0} automatic invoices", it) },
                listOf(1, 12, 50, 100, 500), auto, "Invoices made by your recurring schedules")
        }
        run {
            val curs = invoices.groupBy { it.currency }.mapValues { e -> e.value.minOf { it.issueDate } }.values.sorted()
            val g = listOf(2, 3, 5, 8)
            out += Badge("currencies", Group.CUSTOMERS, g.map { trf("Invoiced in {0} currencies", it) }, g.map { it.toDouble() }, curs.size.toDouble(),
                "Doing business across borders", nth(curs, g.map { it.toDouble() }))
        }
        out += counted("credit", Group.CUSTOMERS, listOf(1, 10, 50).map { if (it == 1) "First credit note" else trf("{0} credit notes", it) },
            listOf(1, 10, 50), issued.filter { it.type == DocType.CREDIT_NOTE }.map { it.issueDate }, "Putting things right with a customer")

        // ---------- Time & projects ----------
        run {
            val g = listOf(1, 10, 50, 100, 250, 500, 1000, 2500, 5000, 10000)
            var acc = 0.0
            val hits = MutableList<Long?>(g.size) { null }
            st.times.sortedBy { it.date }.forEach { t -> acc += t.minutes / 60.0; g.forEachIndexed { i, x -> if (hits[i] == null && acc >= x) hits[i] = t.date } }
            out += Badge("hours", Group.WORK, g.map { if (it == 1) "First hour tracked" else trf("{0} hours tracked", n(it)) }, g.map { it.toDouble() }, acc, "Time logged in Ledgerly Pro", hits)
        }
        out += counted("billedTime", Group.WORK, listOf(1, 25, 100, 500, 1000).map { if (it == 1) "First time entry billed" else trf("{0} time entries billed", it) },
            listOf(1, 25, 100, 500, 1000), st.times.filter { it.billedOn.isNotBlank() }.map { it.date }, "Tracked time that ended up on an invoice")
        out += counted("projects", Group.WORK, listOf(1, 5, 10, 25, 50).map { if (it == 1) "First project" else trf("{0} projects", it) },
            listOf(1, 5, 10, 25, 50), st.projects.map { p -> st.docs.filter { it.projectId == p.id }.minOfOrNull { it.issueDate } ?: today }, "Work organised in projects")
        out += counted("projectsDone", Group.WORK, listOf(1, 5, 10, 25, 50).map { if (it == 1) "First project finished" else trf("{0} projects finished", it) },
            listOf(1, 5, 10, 25, 50), st.projects.filter { it.status == ProjectStatus.DONE }.map { today }, "Projects taken all the way")
        out += counted("trips", Group.WORK, listOf(1, 10, 50, 100, 250).map { if (it == 1) "First trip logged" else trf("{0} trips logged", it) },
            listOf(1, 10, 50, 100, 250), st.trips.map { it.date }, "Business mileage written down")

        // ---------- Craft ----------
        out += counted("items", Group.CRAFT, listOf(1, 10, 25, 50, 100, 250).map { if (it == 1) "First item in your price list" else trf("{0} items in your price list", it) },
            listOf(1, 10, 25, 50, 100, 250), st.products.map { today }, "Products and services ready to invoice")
        run {
            val used = issued.map { it.template.ifBlank { st.company.template } }.distinct().size
            val g = listOf(2, 5, 10)
            out += Badge("designs", Group.CRAFT, g.map { trf("{0} invoice designs used", it) }, g.map { it.toDouble() }, used.toDouble(), "Trying out different looks")
        }
        run {
            val c = st.company
            val filled = listOf(c.name, c.address, c.email, c.phone, c.taxId, c.iban.ifBlank { c.accountNo }).count { it.isNotBlank() } +
                (if (st.logoBytes() != null) 1 else 0)
            out += Badge("profile", Group.CRAFT, listOf("Company details complete"), listOf(7.0), filled.toDouble(), "Name, address, e-mail, phone, tax number, bank account and logo")
        }
        out += Badge("reminderSetup", Group.CRAFT, listOf("Payment reminders on"), listOf(1.0), if (st.company.autoReminders) 1.0 else 0.0, "Let Ledgerly Pro chase late payments for you")
        return out
    }

    fun points(list: List<Badge>) = list.sumOf { it.points }
}
