package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Expense
import com.dronedirector.ledgerly.core.Trip
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

/** The Expenses tab: expenses, supplier bills, purchase orders and the mileage log. */
@Composable
fun ExpensesScreen(ctx: Ctx) {
    var seg by rememberSaveable { mutableStateOf(ctx.prefs.text("expensesTab").ifBlank { "expenses" }) }
    val tabs: @Composable () -> Unit = {
        HeaderChips(
            listOf(tr("Expenses") to "expenses", tr("Bills") to "bills", tr("Purchase orders") to "po", tr("Mileage") to "mileage"), seg,
        ) { seg = it; ctx.prefs.putText("expensesTab", it) }
    }
    when (seg) {
        "bills" -> BillsList(ctx, tabs)
        "po" -> PurchaseOrderList(ctx, tabs)
        "mileage" -> MileageList(ctx, tabs)
        else -> ExpenseListScreen(ctx, tabs)
    }
}

// ======================= bills =======================

@Composable
private fun BillsList(ctx: Ctx, tabs: @Composable () -> Unit) {
    val st = ctx.store
    val cur = st.company.currency
    var showPaid by rememberSaveable { mutableStateOf(false) }
    val bills = st.expenses.filter { it.isBill }
    val list = bills.filter { it.paid == showPaid }.sortedBy { if (showPaid) -(it.paidDate ?: it.date) else it.dueDate }
    val unpaid = bills.filter { it.unpaid }
    val now = today()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Bills"), trf("{0} unpaid", unpaid.size)) {
                Spacer(Modifier.height(12.dp)); tabs(); Spacer(Modifier.height(12.dp))
                Text(tr("TO PAY"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                else AnimatedMoney(unpaid.sumOf { it.amount }, cur, MaterialTheme.typography.headlineLarge, Color.White)
                val late = unpaid.count { it.dueDate < now }
                if (late > 0) Text(trf("{0} overdue", late), color = Color(0xFFFECACA))
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!showPaid, { showPaid = false }, label = { Text(tr("Unpaid")) })
                FilterChip(showPaid, { showPaid = true }, label = { Text(tr("Paid")) })
            }
            if (list.isEmpty()) EmptyState(Icons.Filled.ShoppingCart, if (showPaid) tr("No paid bills") else tr("No bills to pay"),
                tr("Add supplier bills you pay later — Ledgerly keeps the due dates and shows them in the cash-flow forecast."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                items(list, key = { it.id }) { e -> BillRow(ctx, e) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.ExpenseEdit(null, bill = true)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New bill")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

@Composable
private fun BillRow(ctx: Ctx, e: Expense) {
    val st = ctx.store
    val late = e.unpaid && e.dueDate < today()
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { ctx.nav.go(Route.ExpenseEdit(e.id)) }, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(st.customer(e.supplierId)?.name ?: e.vendor.ifBlank { "?" }, 40.dp); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(st.customer(e.supplierId)?.name ?: e.vendor.ifBlank { tr("Supplier") }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOf(e.billNumber, if (e.paid) trf("Paid {0}", fmtDate(e.paidDate ?: e.date)) else trf("Due {0}", fmtDate(e.dueDate))).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = if (late) Rose else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(e.amount, e.currency), fontWeight = FontWeight.Bold)
                if (e.unpaid) TextButton(onClick = { st.saveExpense(e.copy(paid = true, paidDate = today())) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text(tr("Mark paid"), color = Teal)
                }
            }
        }
    }
}

// ======================= purchase orders =======================

@Composable
private fun PurchaseOrderList(ctx: Ctx, tabs: @Composable () -> Unit) {
    val st = ctx.store
    val list = st.docs.filter { it.type == DocType.PURCHASE_ORDER }.sortedByDescending { it.issueDate }
    val open = list.filter { it.status == DocStatus.SENT || it.status == DocStatus.DRAFT }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Purchase orders"), trf("{0} open", open.size)) {
                Spacer(Modifier.height(12.dp)); tabs(); Spacer(Modifier.height(12.dp))
                Text(tr("ON ORDER"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                else AnimatedMoney(open.sumOf { it.toBase(it.total) }, st.company.currency, MaterialTheme.typography.headlineLarge, Color.White)
            }
            if (list.isEmpty()) EmptyState(Icons.AutoMirrored.Filled.Send, tr("No purchase orders yet"),
                tr("Send orders to your suppliers. When the goods arrive, turn the order into a bill and add the items to stock."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp)) {
                items(list, key = { it.id }) { d -> DocRow(ctx, d) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.DocEdit(null, DocType.PURCHASE_ORDER)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New purchase order")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

// ======================= mileage =======================

@Composable
private fun MileageList(ctx: Ctx, tabs: @Composable () -> Unit) {
    val st = ctx.store
    val cur = st.company.currency
    val year = java.time.LocalDate.now().year
    val list = st.trips.sortedByDescending { it.date }
    val thisYear = list.filter { java.time.LocalDate.ofEpochDay(it.date).year == year }
    var billing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Mileage"), trf("{0} km in {1}", fmtQty(thisYear.sumOf { it.distance }), year)) {
                Spacer(Modifier.height(12.dp)); tabs(); Spacer(Modifier.height(12.dp))
                Text(trf("ALLOWANCE {0}", year), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                else AnimatedMoney(thisYear.sumOf { it.amount }, cur, MaterialTheme.typography.headlineLarge, Color.White)
                if (st.company.mileageRate <= 0) Text(tr("Set your rate per km in Settings → Invoices & quotes."), color = Color.White.copy(alpha = 0.8f))
            }
            val unbilled = list.filter { it.billedOn.isBlank() && (it.customerId.isNotBlank() || st.project(it.projectId)?.customerId?.isNotBlank() == true) }
            if (unbilled.isNotEmpty()) TextButton(onClick = { billing = true }, Modifier.padding(horizontal = 8.dp)) {
                Text(trf("Bill {0} trips to customers…", unbilled.size), color = Teal)
            }
            if (list.isEmpty()) EmptyState(Icons.Filled.LocationOn, tr("No trips yet"),
                tr("Log business trips with distance and purpose. They count as a cost in your reports and can be billed to a customer."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                items(list, key = { it.id }) { t -> TripRow(ctx, t) }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.TripEdit(null)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New trip")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
    if (billing) BillTripsDialog(ctx) { billing = false }
}

@Composable
fun TripRow(ctx: Ctx, t: Trip) {
    val st = ctx.store
    Row(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.TripEdit(t.id)) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.LocationOn, null, tint = Teal); Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(listOf(t.from, t.to).filter { it.isNotBlank() }.joinToString(" → ").ifBlank { t.purpose.ifBlank { tr("Trip") } },
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(fmtDate(t.date), "${fmtQty(t.distance)} km", t.purpose.takeIf { it.isNotBlank() },
                st.project(t.projectId)?.name, if (t.billedOn.isNotBlank()) tr("billed") else null).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(t.amount, st.company.currency), fontWeight = FontWeight.Bold)
    }
}

/** Puts unbilled trips on a draft invoice per customer. */
@Composable
private fun BillTripsDialog(ctx: Ctx, dismiss: () -> Unit) {
    val st = ctx.store
    fun custOf(t: Trip) = t.customerId.ifBlank { st.project(t.projectId)?.customerId ?: "" }
    val trips = st.trips.filter { it.billedOn.isBlank() && custOf(it).isNotBlank() }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(trips.map { it.id }) } }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Bill trips")) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(tr("Each customer gets a draft invoice with the trips as lines (no tax)."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                trips.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t.id in chosen, { if (it) chosen.add(t.id) else chosen.remove(t.id) })
                        Text("${fmtDate(t.date)} · ${st.customer(custOf(t))?.name ?: ""} · ${fmtQty(t.distance)} km", Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                var last: String? = null
                trips.filter { it.id in chosen }.groupBy { custOf(it) }.forEach { (cid, ts) ->
                    val d = st.newDoc(DocType.INVOICE, cid).copy(projectId = ts.map { it.projectId }.distinct().singleOrNull() ?: "")
                    st.saveDoc(d)
                    last = st.billTrips(ts.map { it.id }, d).id
                }
                dismiss()
                last?.let { ctx.nav.go(Route.DocView(it)) }
            }, enabled = chosen.isNotEmpty()) { Text(tr("Create invoices")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
fun TripEditScreen(ctx: Ctx, r: Route.TripEdit) {
    val st = ctx.store
    val existing = r.id?.let { id -> st.trips.firstOrNull { it.id == id } }
    var json by rememberSaveable {
        mutableStateOf(st.tripToJson(existing ?: Trip(rate = st.company.mileageRate, projectId = r.project,
            from = st.trips.maxByOrNull { it.date }?.from ?: "")))
    }
    val t = remember(json) { st.tripFromJson(json) }
    fun set(nt: Trip) { json = st.tripToJson(nt) }
    var pickCustomer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    fun save() {
        if (t.km <= 0) { err = tr("Enter the distance."); return }
        st.saveTrip(t); ctx.nav.back()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (existing == null) tr("New trip") else tr("Edit trip"), "${fmtQty(t.distance)} km", onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        }) {
            Spacer(Modifier.height(8.dp))
            AnimatedMoney(t.amount, st.company.currency, MaterialTheme.typography.headlineMedium, Color.White)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Trip")) {
                DateField(tr("Date"), t.date, { v -> v?.let { set(t.copy(date = it)) } })
                Field(tr("From"), t.from, { set(t.copy(from = it)) })
                Field(tr("To"), t.to, { set(t.copy(to = it)) })
                Field(tr("Purpose"), t.purpose, { set(t.copy(purpose = it)) })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumField(tr("Distance"), t.km, { set(t.copy(km = it)) }, Modifier.weight(1f), suffix = "km")
                    NumField(tr("Rate per km"), t.rate, { set(t.copy(rate = it)) }, Modifier.weight(1f), suffix = st.company.currency)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(t.roundTrip, { set(t.copy(roundTrip = it)) }); Text(tr("Return trip (counts the distance twice)"))
                }
            }
            SectionCard(tr("Belongs to")) {
                ProjectPicker(ctx, t.projectId) { set(t.copy(projectId = it)) }
                val c = st.customer(t.customerId)
                OutlinedButton(onClick = { pickCustomer = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(c?.name ?: tr("Customer to bill (optional)"))
                }
                if (t.billedOn.isNotBlank()) st.doc(t.billedOn)?.let { d ->
                    TextButton(onClick = { ctx.nav.go(Route.DocView(d.id)) }) { Text(trf("Billed on {0}", d.number)) }
                }
            }
            if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save trip")) }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text(tr("Delete trip"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (pickCustomer) CustomerPicker(ctx, { pickCustomer = false }) { c -> set(t.copy(customerId = c.id)); pickCustomer = false }
    if (confirmDelete) ConfirmDeleteDialog(ctx, tr("Delete this trip?"), tr("This can't be undone."),
        { confirmDelete = false }) { existing?.let { st.deleteTrip(it.id) }; ctx.nav.back() }
}
