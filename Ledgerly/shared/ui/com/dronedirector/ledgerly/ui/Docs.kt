package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Customer
import com.dronedirector.ledgerly.core.Doc
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.LineItem
import com.dronedirector.ledgerly.core.Payment
import com.dronedirector.ledgerly.core.TemplateId
import com.dronedirector.ledgerly.core.fillTemplate
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.newId
import com.dronedirector.ledgerly.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ======================= list =======================

@Composable
fun SalesScreen(ctx: Ctx, initial: DocType) {
    var type by rememberSaveable { mutableStateOf(initial) }
    var showRecurring by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable(type) { mutableStateOf("All") }
    var query by rememberSaveable { mutableStateOf("") }
    val st = ctx.store
    val now = today()
    val filters = if (type == DocType.SALES_RECEIPT) listOf("All") else if (type == DocType.INVOICE) listOf("All", "Draft", "Unpaid", "Overdue", "Paid")
    else listOf("All", "Draft", "Sent", "Accepted", "Declined")
    val list = st.docs.filter { it.type == type }
        .filter { d ->
            when (filter) {
                "Draft" -> d.status == DocStatus.DRAFT
                "Unpaid" -> d.status == DocStatus.SENT && d.balance > 0.005
                "Overdue" -> d.isOverdue(now)
                "Paid" -> d.status == DocStatus.PAID
                "Sent" -> d.status == DocStatus.SENT
                "Accepted" -> d.status == DocStatus.ACCEPTED
                "Declined" -> d.status == DocStatus.DECLINED
                else -> true
            }
        }
        .filter { d ->
            query.isBlank() || d.number.contains(query, true) ||
                (st.customer(d.customerId)?.name?.contains(query, true) == true) ||
                d.items.any { it.description.contains(query, true) }
        }
        .sortedWith(compareByDescending<Doc> { it.issueDate }.thenByDescending { it.created })
    val total = list.sumOf { if (type == DocType.INVOICE) it.balance else it.total }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Sales"), "${list.size} ${type.pluralLabel.lowercase()} · ${if (ctx.prefs.hideAmounts) "•••" else fmtMoney(total, st.company.currency)}${if (type == DocType.INVOICE) " " + tr("open") else ""}") {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DocType.entries.filter { it.isSales }.forEach { t ->
                        val sel = t == type && !showRecurring
                        Box(
                            Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.White.copy(alpha = 0.14f))
                                .clickable { type = t; showRecurring = false }.padding(horizontal = 16.dp, vertical = 9.dp)
                        ) { Text(t.pluralLabel, color = if (sel) Navy else Color.White, fontWeight = FontWeight.SemiBold) }
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(if (showRecurring) Color.White else Color.White.copy(alpha = 0.14f))
                            .clickable { showRecurring = true }.padding(horizontal = 16.dp, vertical = 9.dp)
                    ) { Text(tr("Recurring"), color = if (showRecurring) Navy else Color.White, fontWeight = FontWeight.SemiBold) }
                }
            }
            if (showRecurring) RecurringList(ctx) else {
            OutlinedTextField(
                query, { query = it }, placeholder = { Text(tr("Search number, customer or item")) },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                filters.forEach { f ->
                    FilterChip(
                        selected = filter == f, onClick = { filter = f }, label = { Text(tr(f)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal.copy(alpha = 0.18f)),
                    )
                }
            }
            if (list.isEmpty()) {
                EmptyState(Icons.AutoMirrored.Filled.Send, trf("No {0} yet", type.pluralLabel.lowercase()), trf("Tap “New {0}” to make your first one.", type.label.lowercase()))
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                    items(list, key = { it.id }) { d ->
                        Box(Modifier.animateItem()) { DocCard(ctx, d) }
                    }
                }
            }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (showRecurring) ctx.nav.go(Route.RecurringEdit(null)) else ctx.nav.go(Route.DocEdit(null, type)) },
            icon = { Icon(Icons.Filled.Add, null) }, text = { Text(if (showRecurring) tr("New recurring invoice") else trf("New {0}", type.label.lowercase())) },
            containerColor = Navy, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

@Composable
private fun DocCard(ctx: Ctx, d: Doc) {
    androidx.compose.material3.Card(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { ctx.nav.go(Route.DocView(d.id)) },
        shape = RoundedCornerShape(18.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) { Box(Modifier.padding(horizontal = 12.dp)) { DocRow(ctx, d, clickable = false) } }
}

@Composable
fun DocRow(ctx: Ctx, d: Doc, clickable: Boolean = true) {
    val c = ctx.store.customer(d.customerId)
    Row(
        Modifier.fillMaxWidth().then(if (clickable) Modifier.clickable { ctx.nav.go(Route.DocView(d.id)) } else Modifier).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(c?.name ?: "?")
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(c?.name ?: tr("No customer"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${d.number} · ${fmtDate(d.issueDate)}${if (d.isDeposit) " · Deposit" else ""}${if (d.recurringId.isNotBlank()) " · Recurring" else ""}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(d.total, d.currency), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            StatusPill(d.displayStatus())
        }
    }
}

// ======================= view =======================

@Composable
fun DocViewScreen(ctx: Ctx, id: String) {
    val st = ctx.store
    // Gone (deleted) while the screen animates out: draw nothing.
    val d = st.doc(id) ?: run { Box(Modifier.fillMaxSize()); return }
    val customer = st.customer(d.customerId)
    val scope = rememberCoroutineScope()
    var pdf by remember { mutableStateOf<File?>(null) }
    var pages by remember { mutableIntStateOf(1) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var bmp by remember { mutableStateOf<ImageBitmap?>(null) }
    var menu by remember { mutableStateOf(false) }
    var payDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var depositDialog by remember { mutableStateOf(false) }
    var mailDialog by remember { mutableStateOf<Boolean?>(null) } // false = document, true = reminder
    var exportDialog by remember { mutableStateOf(false) }
    var poDialog by remember { mutableStateOf(false) }
    var creditDialog by remember { mutableStateOf<Doc?>(null) }
    val smtpOn = st.company.smtp.configured

    // Re-render whenever the document, company or customer changes.
    LaunchedEffect(d, st.company, customer, page) {
        val f = withContext(Dispatchers.IO) { ctx.platform.invoicePdf(d, st) }
        pdf = f
        pages = withContext(Dispatchers.IO) { ctx.platform.pdfPageCount(f) }
        bmp = withContext(Dispatchers.IO) { ctx.platform.pdfPage(f, page, 1240) }
    }

    fun send() {
        if (smtpOn) { mailDialog = false; return }
        scope.launch {
            val f = withContext(Dispatchers.IO) { ctx.platform.invoicePdf(d, st) }
            if (d.status == DocStatus.DRAFT) st.saveDoc(d.copy(status = DocStatus.SENT))
            ctx.platform.share(
                f, "application/pdf",
                subject = fillTemplate(st.company.emailSubject, d, st.company, customer),
                text = fillTemplate(st.company.emailBody, d, st.company, customer),
                email = customer?.email ?: "",
            )
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(
            "${d.type.label} ${d.number}", customer?.name ?: tr("No customer"), onBack = { ctx.nav.back() },
            actions = {
                IconButton(onClick = { ctx.nav.go(Route.DocEdit(d.id, d.type)) }) { Icon(Icons.Filled.Edit, tr("Edit"), tint = Color.White) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, tr("More"), tint = Color.White) }
                    val actions = mutableListOf<Pair<String, () -> Unit>>()
                    fun item(t: String, a: () -> Unit) { actions += t to a }
                    run {
                        if (d.status == DocStatus.DRAFT) item(tr("Mark as sent")) { st.saveDoc(d.copy(status = DocStatus.SENT)) }
                        if (d.type == DocType.QUOTE || d.type == DocType.PROPOSAL) {
                            item(tr("Convert to invoice")) { val inv = st.convertToInvoice(d); ctx.nav.replace(Route.DocView(inv.id)) }
                            item(tr("Request deposit…")) { depositDialog = true }
                            item(tr("Mark as accepted")) { st.saveDoc(d.copy(status = DocStatus.ACCEPTED)) }
                            item(tr("Mark as declined")) { st.saveDoc(d.copy(status = DocStatus.DECLINED)) }
                        }
                        if (d.type == DocType.PURCHASE_ORDER && d.status != DocStatus.CANCELLED) {
                            item(tr("Goods received — make bill…")) { poDialog = true }
                            if (d.status != DocStatus.ACCEPTED) item(tr("Cancel order")) { st.saveDoc(d.copy(status = DocStatus.CANCELLED)) }
                        }
                        if (d.type == DocType.INVOICE && d.isOverdue()) {
                            if (st.company.reminderFee > 0) item(trf("Add reminder fee ({0})", fmtMoney(st.company.reminderFee, st.company.currency))) { st.addReminderFee(d) }
                            val li = st.lateInterest(d)
                            if (li > 0) item(trf("Add late interest ({0})", fmtMoney(li, d.currency))) { st.addLateInterest(d) }
                        }
                        item(tr("Export…")) { exportDialog = true }
                        if ((d.type == DocType.QUOTE || d.type == DocType.PROPOSAL) && st.invoicedPct(d) < 100) item(tr("Invoice part (progress)…")) { ctx.nav.go(Route.AdvancedBilling) }
                        if (d.type == DocType.CREDIT_NOTE && d.status != DocStatus.DRAFT && st.creditLeft(d) > 0.005) item(tr("Use as credit on an invoice…")) { creditDialog = d }
                        if (d.type == DocType.INVOICE && d.balance > 0.005) {
                            val cr = st.customerCredit(d.customerId)
                            if (cr > 0.005) item(trf("Use customer credit ({0})", fmtMoney(cr, d.currency))) {
                                st.docs.filter { it.type == DocType.CREDIT_NOTE && it.customerId == d.customerId && it.status != DocStatus.DRAFT && st.creditLeft(it) > 0.005 }
                                    .forEach { cn -> st.doc(d.id)?.let { cur -> if (cur.balance > 0.005) st.applyCredit(cn, cur, st.creditLeft(cn)) } }
                            }
                        }
                        if (d.type == DocType.INVOICE) {
                            item(tr("Create credit note")) {
                                val cn = st.newDoc(DocType.CREDIT_NOTE, d.customerId).copy(
                                    items = d.items.map { it.copy(id = newId()) }, reference = d.number, sourceId = d.id, template = d.template,
                                )
                                st.saveDoc(cn); ctx.nav.replace(Route.DocEdit(cn.id, DocType.CREDIT_NOTE))
                            }
                            if (!d.isDeposit) item(tr("Make recurring…")) { val r = st.recurringFrom(d); st.saveRecurring(r); ctx.nav.go(Route.RecurringEdit(r.id)) }
                            if (d.status != DocStatus.CANCELLED) item(tr("Cancel invoice")) { st.saveDoc(d.copy(status = DocStatus.CANCELLED)) }
                            if (d.status == DocStatus.PAID) item(tr("Mark as unpaid")) { st.saveDoc(d.copy(status = DocStatus.SENT)) }
                        }
                        item(tr("Duplicate")) { val c = st.duplicate(d); ctx.nav.replace(Route.DocEdit(c.id, c.type)) }
                        item(tr("Delete")) { confirmDelete = true }
                    }
                    DropdownMenu(menu, { menu = false }) {
                        actions.forEach { (t, a) -> DropdownMenuItem(text = { Text(t) }, onClick = { menu = false; a() }) }
                    }
                }
            },
        ) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(d.displayStatus())
                Spacer(Modifier.width(10.dp))
                Text(fmtMoney(d.total, d.currency), color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Actions
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { send() }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) {
                    Icon(Icons.AutoMirrored.Filled.Send, null); Spacer(Modifier.width(8.dp)); Text(tr("Send"))
                }
                if (d.type == DocType.INVOICE && d.status != DocStatus.CANCELLED && d.balance > 0.005) {
                    Button(onClick = { payDialog = true }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Teal, contentColor = androidx.compose.ui.graphics.Color.White)) {
                        Icon(Icons.Filled.Check, null); Spacer(Modifier.width(8.dp)); Text(tr("Payment"))
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pdf?.let { ctx.platform.print(it, "${d.type.label} ${d.number}") } }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(tr("Print")) }
                OutlinedButton(onClick = { exportDialog = true }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Export"))
                }
            }

            // Live preview of the real PDF
            Box(
                Modifier.fillMaxWidth().aspectRatio(595f / 842f).shadow(10.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp)).background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                bmp?.let { Image(it, tr("Preview"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    ?: androidx.compose.material3.CircularProgressIndicator(color = Teal)
            }
            if (pages > 1) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (page > 0) page-- }, enabled = page > 0) { Text(tr("‹ Previous")) }
                    Text(trf("Page {0} of {1}", page + 1, pages))
                    TextButton(onClick = { if (page < pages - 1) page++ }, enabled = page < pages - 1) { Text(tr("Next ›")) }
                }
            }

            if (d.type == DocType.INVOICE) {
                SectionCard(tr("Payments")) {
                    Row { Text(tr("Total"), Modifier.weight(1f)); Text(fmtMoney(d.total, d.currency)) }
                    Row { Text(tr("Paid"), Modifier.weight(1f)); Text(fmtMoney(d.paid, d.currency), color = Green) }
                    Row { Text(tr("Balance"), Modifier.weight(1f), fontWeight = FontWeight.Bold); Text(fmtMoney(d.balance, d.currency), fontWeight = FontWeight.Bold) }
                    if (d.payments.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    d.payments.sortedBy { it.date }.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(fmtMoney(p.amount, d.currency), fontWeight = FontWeight.SemiBold)
                                Text("${fmtDate(p.date)} · ${p.method}${if (p.note.isNotBlank()) " · ${p.note}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                val left = d.payments.filterNot { it.id == p.id }
                                st.saveDoc(d.copy(payments = left, status = if (d.status == DocStatus.PAID) DocStatus.SENT else d.status))
                            }) { Icon(Icons.Filled.Delete, tr("Remove payment")) }
                        }
                    }
                }
            }
            if (d.type == DocType.QUOTE || d.type == DocType.PROPOSAL) {
                val deps = st.depositsFor(d)
                if (deps.isNotEmpty()) SectionCard(tr("Deposits")) {
                    deps.forEach { DocRow(ctx, it) }
                    Text(trf("These are subtracted automatically when you convert this {0} to an invoice.", d.type.label.lowercase()),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (d.isDeposit) st.doc(d.depositOf)?.let { src ->
                SectionCard(tr("Deposit")) {
                    Text(trf("{0}% deposit for {1} {2}", fmtQty(d.depositPct), src.type.label.lowercase(), src.number))
                    TextButton(onClick = { ctx.nav.go(Route.DocView(src.id)) }) { Text(trf("Open {0}", src.number)) }
                }
            }
            if (d.recurringId.isNotBlank()) st.recurring.firstOrNull { it.id == d.recurringId }?.let { r ->
                SectionCard(tr("Recurring")) {
                    Text(trf("Made automatically — {0}.", r.frequency.label.lowercase()))
                    TextButton(onClick = { ctx.nav.go(Route.RecurringEdit(r.id)) }) { Text(tr("Edit schedule")) }
                }
            }
            if (d.type == DocType.INVOICE && d.status != DocStatus.CANCELLED && d.balance > 0.005 &&
                (st.company.mobilePay.isNotBlank() || st.company.payPalMe.isNotBlank() || (st.company.bankQr && st.company.iban.isNotBlank())))
                PayOptionsCard(ctx, d.balance, d.currency, d.number, "${d.type.label} ${d.number}")
            SentMailsCard(ctx, d)
            st.project(d.projectId)?.let { p ->
                SectionCard(tr("Project")) {
                    TextButton(onClick = { ctx.nav.go(Route.ProjectView(p.id)) }) { Text(p.name) }
                }
            }
            if (d.type == DocType.INVOICE && d.status == DocStatus.SENT && d.balance > 0.005) {
                OutlinedButton(onClick = {
                    if (smtpOn) { mailDialog = true; return@OutlinedButton }
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ctx.platform.invoicePdf(d, st) }
                        ctx.platform.share(f, "application/pdf",
                            subject = fillTemplate(st.company.reminderSubject, d, st.company, customer),
                            text = fillTemplate(st.company.reminderBody, d, st.company, customer),
                            email = customer?.email ?: "")
                    }
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(if (d.isOverdue()) tr("Send payment reminder (overdue)") else tr("Send payment reminder"))
                }
            }
            if (d.reference.isNotBlank()) Text(trf("Reference: {0}", d.reference), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }

    mailDialog?.let { rem -> SendEmailDialog(ctx, d, rem) { mailDialog = null } }
    if (exportDialog) ExportDialog(ctx, d) { exportDialog = false }
    if (poDialog) ConvertPoDialog(ctx, d) { poDialog = false }
    creditDialog?.let { cn -> ApplyCreditDialog(ctx, cn) { creditDialog = null } }
    if (payDialog) PaymentDialog(d.balance, d.currency, { payDialog = false }) { p ->
        val nd = d.copy(payments = d.payments + p)
        st.saveDoc(nd.copy(status = if (nd.balance <= 0.005) DocStatus.PAID else DocStatus.SENT))
        payDialog = false
    }
    if (depositDialog) {
        var pct by remember { mutableStateOf(30.0) }
        AlertDialog(
            onDismissRequest = { depositDialog = false },
            title = { Text(tr("Request a deposit")) },
            text = {
                Column {
                    Text(trf("Creates a deposit invoice. It's subtracted automatically when you later convert this {0} to the final invoice.", d.type.label.lowercase()))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10.0, 20.0, 25.0, 30.0, 40.0, 50.0).forEach { v ->
                            FilterChip(selected = pct == v, onClick = { pct = v }, label = { Text("${fmtQty(v)}%") })
                        }
                    }
                    androidx.compose.runtime.key(pct) {
                        NumField(tr("Deposit"), pct, { pct = it.coerceIn(0.0, 100.0) }, Modifier.fillMaxWidth(), suffix = "%")
                    }
                    Text(trf("Deposit: {0} incl. tax", fmtMoney(d.total * pct / 100.0, d.currency)), fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pct > 0) { depositDialog = false; val inv = st.createDeposit(d, pct); ctx.nav.go(Route.DocView(inv.id)) }
                }) { Text(tr("Create deposit invoice")) }
            },
            dismissButton = { TextButton(onClick = { depositDialog = false }) { Text(tr("Cancel")) } },
        )
    }
    if (confirmDelete) ConfirmDeleteDialog(ctx, trf("Delete {0} {1}?", d.type.label.lowercase(), d.number),
        tr("This can't be undone. For invoices that were already sent, it's usually better to cancel them or issue a credit note, so your bookkeeping stays complete."),
        { confirmDelete = false }) { st.deleteDoc(d.id); ctx.nav.back() }
}

@Composable
private fun PaymentDialog(balance: Double, currency: String, dismiss: () -> Unit, save: (Payment) -> Unit) {
    var amount by remember { mutableStateOf(balance) }
    var date by remember { mutableStateOf(today()) }
    var method by remember { mutableStateOf(tr("Bank transfer")) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Record payment")) },
        text = {
            Column {
                NumField(tr("Amount"), amount, { amount = it }, Modifier.fillMaxWidth(), suffix = currency)
                DateField(tr("Date received"), date, { date = it ?: today() })
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(tr("Bank transfer"), tr("Card"), tr("Cash"), "MobilePay", "PayPal", tr("Other")).forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                Field(tr("Note (optional)"), note, { note = it })
            }
        },
        confirmButton = { Button(onClick = { if (amount > 0) save(Payment(date = date, amount = amount, method = method, note = note)) }) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}

// ======================= edit =======================

@Composable
fun DocEditScreen(ctx: Ctx, r: Route.DocEdit) {
    val st = ctx.store
    val existing = r.id?.let { st.doc(it) }
    // Unsaved changes survive app switches, rotation, split screen and process restarts.
    val saver = remember { Saver<Doc, String>(save = { st.docToJson(it) }, restore = { st.docFromJson(it) }) }
    var d by rememberSaveable(stateSaver = saver) { mutableStateOf(existing ?: st.newDoc(r.type, r.customerId)) }
    var pickCustomer by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<LineItem?>(null) }
    var err by remember { mutableStateOf("") }
    val customer = st.customer(d.customerId)
    val co = st.company
    val isNew = existing == null

    fun save(view: Boolean) {
        if (d.customerId.isBlank()) { err = if (d.type == DocType.PURCHASE_ORDER) tr("Choose a supplier first.") else tr("Choose a customer first."); return }
        if (d.items.isEmpty()) { err = tr("Add at least one line item."); return }
        st.saveDoc(d)
        if (view) ctx.nav.replace(Route.DocView(d.id)) else ctx.nav.back()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            HeroHeader(
                if (isNew) trf("New {0}", d.type.label.lowercase()) else trf("Edit {0}", d.number),
                d.number, onBack = { ctx.nav.back() },
                actions = { IconButton(onClick = { save(false) }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) } },
            ) {
                Spacer(Modifier.height(8.dp))
                AnimatedMoney(d.total, d.currency, MaterialTheme.typography.headlineMedium, Color.White)
            }
            Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Customer
                SectionCard(if (d.type == DocType.PURCHASE_ORDER) tr("Supplier") else if (d.type == DocType.INVOICE || d.type == DocType.CREDIT_NOTE) tr("Bill to") else tr("Prepared for")) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { pickCustomer = true }
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (customer != null) {
                            Avatar(customer.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(customer.name, style = MaterialTheme.typography.titleMedium)
                                Text(listOf(customer.email, customer.address.replace("\n", ", ")).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            Text(tr("Change"), color = Teal)
                        } else {
                            Icon(Icons.Filled.Person, null, tint = Teal)
                            Spacer(Modifier.width(12.dp))
                            Text(if (d.type == DocType.PURCHASE_ORDER) tr("Choose supplier") else tr("Choose customer"), color = Teal, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                SectionCard(tr("Details")) {
                    Field(tr("Number"), d.number, { d = d.copy(number = it) })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DateField(tr("Date"), d.issueDate, { v -> v?.let { d = d.copy(issueDate = it) } }, Modifier.weight(1f))
                        if (d.type != DocType.CREDIT_NOTE && d.type != DocType.SALES_RECEIPT) DateField(
                            when (d.type) { DocType.INVOICE -> tr("Due date"); DocType.PURCHASE_ORDER -> tr("Delivery by"); else -> tr("Valid until") }, d.dueDate,
                            { v -> v?.let { d = d.copy(dueDate = it) } }, Modifier.weight(1f),
                        )
                    }
                    if (d.type == DocType.INVOICE) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0, 7, 14, 30, 60).forEach { n ->
                                FilterChip(selected = d.dueDate - d.issueDate == n.toLong(), onClick = { d = d.copy(dueDate = d.issueDate + n) },
                                    label = { Text(if (n == 0) tr("On receipt") else "$n days") })
                            }
                        }
                    }
                    if (co.showDeliveryDate || d.deliveryDate != null || d.type == DocType.INVOICE)
                        DateField(tr("Delivery date (optional)"), d.deliveryDate, { d = d.copy(deliveryDate = it) }, clearable = true)
                    Field(tr("Reference / PO number (optional)"), d.reference, { d = d.copy(reference = it) })
                    ProjectPicker(ctx, d.projectId) { d = d.copy(projectId = it) }
                    if (d.type == DocType.SALES_RECEIPT) {
                        Text(tr("Paid with"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                        val method = d.payments.firstOrNull()?.method ?: "Card"
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Card", "Cash", "MobilePay", "Bank transfer", "PayPal", "Other").forEach { m ->
                                FilterChip(selected = method == m, onClick = {
                                    d = d.copy(payments = listOf(Payment(id = d.payments.firstOrNull()?.id ?: newId(), date = d.issueDate, amount = d.total, method = m)))
                                }, label = { Text(tr(m)) })
                            }
                        }
                    }
                }

                SectionCard(tr("Currency")) {
                    var fetching by remember { mutableStateOf(false) }
                    var rateVersion by remember { mutableIntStateOf(0) }
                    val scope = rememberCoroutineScope()
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf(co.currency) + Currencies.filter { it != co.currency }).forEach { k ->
                            FilterChip(selected = d.currency == k, onClick = {
                                d = d.copy(currency = k, exchangeRate = if (k == co.currency) 1.0 else d.exchangeRate.takeIf { d.currency == k } ?: 1.0)
                                if (k != co.currency) {
                                    fetching = true
                                    scope.launch {
                                        val r = withContext(Dispatchers.IO) { com.dronedirector.ledgerly.core.Rates.fetch(k, co.currency) }
                                        if (r != null && d.currency == k) { d = d.copy(exchangeRate = r); rateVersion++ }
                                        fetching = false
                                    }
                                }
                            }, label = { Text(k) })
                        }
                    }
                    if (d.currency != co.currency) {
                        androidx.compose.runtime.key(rateVersion) {
                            NumField(trf("1 {0} = … {1}", d.currency, co.currency), d.exchangeRate, { d = d.copy(exchangeRate = if (it > 0) it else 1.0) }, Modifier.fillMaxWidth())
                        }
                        Text(if (fetching) tr("Getting today's rate…") else trf("Total in {0}: {1}. Reports and tax use this rate.", co.currency, fmtMoney(d.toBase(d.total), co.currency)),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                CustomFieldInputs(ctx, "document", d.custom) { d = d.copy(custom = it) }

                if (d.type == DocType.PROPOSAL || d.type == DocType.QUOTE) {
                    SectionCard(if (d.type == DocType.PROPOSAL) tr("Proposal introduction") else tr("Introduction (optional)")) {
                        Field(tr("Text shown above the items"), d.intro, { d = d.copy(intro = it) }, singleLine = false, minLines = 3)
                    }
                }

                SectionCard(tr("Items"), trailing = { Text("${d.items.size}", color = MaterialTheme.colorScheme.onSurfaceVariant) }) {
                    d.items.forEachIndexed { i, it ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { editItem = it }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(Teal.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = Teal, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(it.description.ifBlank { tr("Untitled item") }, fontWeight = FontWeight.SemiBold)
                                Text("${fmtQty(it.qty)}${if (it.unit.isNotBlank()) " ${it.unit}" else ""} × ${fmtNum(it.unitPrice)} · ${co.taxName} ${fmtQty(it.taxRate)}%",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(fmtNum(it.net), fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = { editItem = LineItem(taxRate = co.defaultTaxRate) },
                        Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(14.dp),
                    ) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add item")) }
                }

                SectionCard(tr("Totals")) {
                    NumField(tr("Discount on everything"), d.discountPct, { d = d.copy(discountPct = it.coerceIn(0.0, 100.0)) }, Modifier.fillMaxWidth(), suffix = "%")
                    TotalLine(tr("Subtotal"), fmtMoney(d.subtotal, d.currency))
                    if (d.discountPct > 0) TotalLine(tr("Discount"), "−" + fmtMoney(d.discountAmount, d.currency))
                    d.taxByRate.forEach { (rate, amt) -> TotalLine("${co.taxName} ${fmtQty(rate)}%", fmtMoney(amt, d.currency)) }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Total"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        AnimatedMoney(d.total, d.currency, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), Teal)
                    }
                }

                SectionCard(tr("Notes & terms")) {
                    Field(tr("Notes (shown on the document)"), d.notes, { d = d.copy(notes = it) }, singleLine = false, minLines = 2)
                    Field(tr("Terms & conditions"), d.terms, { d = d.copy(terms = it) }, singleLine = false, minLines = 2)
                }

                SectionCard(tr("Template")) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TemplateId.entries.forEach { t ->
                            FilterChip(selected = (d.template.ifBlank { co.template }) == t.name, onClick = { d = d.copy(template = t.name) }, label = { Text(tr(t.label)) })
                        }
                    }
                }

                AnimatedVisibility(err.isNotBlank()) { Text(tr(err), color = MaterialTheme.colorScheme.error) }
                Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { save(false) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(tr("Save")) }
                    Button(onClick = { save(true) }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save & preview")) }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (pickCustomer) CustomerPicker(ctx, { pickCustomer = false }, suppliers = d.type == DocType.PURCHASE_ORDER) { c ->
        d = d.copy(customerId = c.id, currency = if (d.items.isEmpty() && c.currency.isNotBlank()) c.currency else d.currency)
        pickCustomer = false; err = ""
    }
    editItem?.let { item ->
        ItemDialog(item, co.taxName, { editItem = null },
            onDelete = { d = d.copy(items = d.items.filterNot { it.id == item.id }); editItem = null },
            products = st.products, onSaveProduct = { st.saveProduct(it) }, rates = co.taxRates.map { it.rate },
        ) { saved ->
            d = d.copy(items = if (d.items.any { it.id == saved.id }) d.items.map { if (it.id == saved.id) saved else it } else d.items + saved)
            editItem = null; err = ""
        }
    }
}

@Composable
private fun TotalLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v)
    }
}

@Composable
fun ItemDialog(
    item: LineItem, taxName: String, dismiss: () -> Unit, onDelete: () -> Unit,
    products: List<com.dronedirector.ledgerly.core.Product> = emptyList(),
    onSaveProduct: ((com.dronedirector.ledgerly.core.Product) -> Unit)? = null,
    rates: List<Double> = listOf(0.0, 12.5, 25.0),
    save: (LineItem) -> Unit,
) {
    var li by remember { mutableStateOf(item) }
    var version by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var asProduct by remember { mutableStateOf(false) }
    val isNew = item.description.isBlank()
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (isNew) tr("Add item") else tr("Edit item")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (products.isNotEmpty()) OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Filled.Search, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Choose from products & services"))
                }
                androidx.compose.runtime.key(version) {
                    Field(tr("Description"), li.description, { v -> li = li.copy(description = v) })
                    Field(tr("Details (optional)"), li.details, { v -> li = li.copy(details = v) }, singleLine = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField(tr("Quantity"), li.qty, { v -> li = li.copy(qty = v) }, Modifier.weight(1f))
                        Field(tr("Unit"), li.unit, { v -> li = li.copy(unit = v) }, Modifier.weight(1f))
                    }
                    NumField(trf("Unit price (excl. {0})", taxName), li.unitPrice, { v -> li = li.copy(unitPrice = v) }, Modifier.fillMaxWidth())
                    Text("$taxName rate", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rates.distinct().forEach { r ->
                            FilterChip(selected = li.taxRate == r, onClick = { li = li.copy(taxRate = r); version++ }, label = { Text("${fmtQty(r)}%") })
                        }
                    }
                    NumField(tr("Custom rate"), li.taxRate, { v -> li = li.copy(taxRate = v) }, Modifier.fillMaxWidth(), suffix = "%")
                    NumField(tr("Line discount"), li.discountPct, { v -> li = li.copy(discountPct = v.coerceIn(0.0, 100.0)) }, Modifier.fillMaxWidth(), suffix = "%")
                }
                Text(trf("Line total: {0}", fmtNum(li.net)), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                if (onSaveProduct != null && isNew) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    androidx.compose.material3.Checkbox(asProduct, { asProduct = it })
                    Text(tr("Also save to products & services"))
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (li.description.isNotBlank()) {
                    if (asProduct) onSaveProduct?.invoke(com.dronedirector.ledgerly.core.Product(
                        name = li.description, details = li.details, unit = li.unit, price = li.unitPrice, taxRate = li.taxRate))
                    save(li)
                }
            }) { Text(tr("Save")) }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text(tr("Remove"), color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = dismiss) { Text(tr("Cancel")) }
            }
        },
    )
    if (picking) ProductPicker(products, { picking = false }) { p ->
        li = p.toLine().copy(id = li.id, qty = li.qty); version++; picking = false
    }
}

@Composable
fun ProductPicker(products: List<com.dronedirector.ledgerly.core.Product>, dismiss: () -> Unit, pick: (com.dronedirector.ledgerly.core.Product) -> Unit) {
    var q by remember { mutableStateOf("") }
    val list = products.filter { q.isBlank() || it.name.contains(q, true) || it.sku.contains(q, true) }.sortedBy { it.name.lowercase() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Products & services")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(q, { q = it }, placeholder = { Text(tr("Search")) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                list.forEach { p ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pick(p) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold)
                            if (p.details.isNotBlank()) Text(p.details, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        Text(fmtNum(p.price) + if (p.unit.isNotBlank()) " / ${p.unit}" else "")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(tr("Close")) } },
    )
}

@Composable
fun CustomerPicker(ctx: Ctx, dismiss: () -> Unit, suppliers: Boolean = false, pick: (Customer) -> Unit) {
    var q by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var nc by remember { mutableStateOf(Customer(kind = if (suppliers) "supplier" else "customer")) }
    val list = ctx.store.customers.filter { if (suppliers) it.isSupplier else it.isCustomer }
        .filter { q.isBlank() || it.name.contains(q, true) || it.email.contains(q, true) }.sortedBy { it.name.lowercase() }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(if (suppliers) (if (adding) tr("New supplier") else tr("Choose supplier")) else if (adding) tr("New customer") else tr("Choose customer")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                if (adding) {
                    Field(tr("Company or name"), nc.name, { nc = nc.copy(name = it) })
                    Field(tr("Contact person"), nc.contact, { nc = nc.copy(contact = it) })
                    Field("E-mail", nc.email, { nc = nc.copy(email = it.trim()) })
                    Field(tr("Address"), nc.address, { nc = nc.copy(address = it) }, singleLine = false, minLines = 2)
                    Field(tr("V-tal / tax ID"), nc.taxId, { nc = nc.copy(taxId = it) })
                } else {
                    OutlinedTextField(q, { q = it }, placeholder = { Text(tr("Search")) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                        singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    list.forEach { c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { pick(c) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(c.name, 36.dp); Spacer(Modifier.width(10.dp))
                            Column { Text(c.name, fontWeight = FontWeight.SemiBold); if (c.email.isNotBlank()) Text(c.email, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                    if (list.isEmpty()) Text(if (suppliers) tr("No suppliers yet.") else tr("No customers yet."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (adding) Button(onClick = { if (nc.name.isNotBlank()) { ctx.store.saveCustomer(nc); pick(nc) } }) { Text(tr("Add")) }
            else Button(onClick = { adding = true }) { Icon(Icons.Filled.Add, null); Text(if (suppliers) tr("New supplier") else tr("New customer")) }
        },
        dismissButton = { TextButton(onClick = { if (adding) adding = false else dismiss() }) { Text(if (adding) tr("Back") else tr("Close")) } },
    )
}
