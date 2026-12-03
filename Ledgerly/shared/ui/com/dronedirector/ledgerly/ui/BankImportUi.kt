package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Activity
import com.dronedirector.ledgerly.core.BankImport
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Import a bank statement and mark invoices, payment links and bills as paid in one go. */
@Composable
fun BankImportScreen(ctx: Ctx) {
    val st = ctx.store
    val cur = st.company.currency
    var rows by remember { mutableStateOf<List<BankImport.Row>?>(null) }
    var chosen by remember { mutableStateOf(setOf<Int>()) }
    var error by remember { mutableStateOf("") }
    var pickFor by remember { mutableStateOf<Int?>(null) }
    var done by remember { mutableStateOf<Int?>(null) }
    val open = ctx.platform.rememberOpenFile { b ->
        if (b == null) return@rememberOpenFile
        val tx = runCatching { BankImport.parse(b) }.getOrDefault(emptyList())
        if (tx.isEmpty()) { error = tr("Couldn't find any transactions in that file. Export the statement from your net bank as CSV (or CAMT.053 XML) and try again."); rows = null; return@rememberOpenFile }
        error = ""; done = null
        val r = BankImport.match(st, tx)
        rows = r
        chosen = r.indices.filter { r[it].match != null && !r[it].alreadyDone }.toSet()
    }

    Column(Modifier.fillMaxSize()) {
        HeroHeader(tr("Bank import"), tr("Match your bank statement to invoices and bills"), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = open, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy), shape = RoundedCornerShape(14.dp)) {
                Text(if (rows == null) tr("Choose statement file") else tr("Choose another file"))
            }
        }
        val list = rows
        if (list == null) {
            Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                done?.let { Text(trf("{0} payments recorded ✓", it), color = Teal, fontWeight = FontWeight.Bold) }
                SectionCard(tr("How it works")) {
                    Text(tr("1. In your net bank, export the account statement as a CSV file (or CAMT.053 XML)."))
                    Text(tr("2. Choose the file here. Ledgerly Pro reads the date, amount and text of every line."))
                    Text(tr("3. Money in is matched to unpaid invoices and payment links — by invoice number, amount and customer name. Money out is matched to unpaid supplier bills."))
                    Text(tr("4. Check the matches, change any that are wrong, and record them all with one tap."))
                    Text(tr("The file is read on this device only and isn't stored."), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return@Column
        }
        val matched = list.count { it.match != null && !it.alreadyDone }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(trf("{0} lines · {1} matched · {2} already recorded", list.size, matched, list.count { it.alreadyDone }),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            itemsIndexed(list) { i, r ->
                val inc = r.tx.amount > 0
                Row(Modifier.fillMaxWidth().clickable(enabled = !r.alreadyDone) { pickFor = i }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = i in chosen, enabled = r.match != null && !r.alreadyDone,
                        onCheckedChange = { v -> chosen = if (v) chosen + i else chosen - i })
                    Column(Modifier.weight(1f)) {
                        Text(r.tx.text.ifBlank { tr("(no text)") }, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(fmtDate(r.tx.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when {
                            r.alreadyDone -> Text(tr("Already recorded"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            r.match != null -> Text("→ " + (r.match?.label ?: ""), style = MaterialTheme.typography.bodySmall, color = Teal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            else -> Text(tr("No match — tap to choose"), style = MaterialTheme.typography.bodySmall, color = Amber)
                        }
                    }
                    Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(r.tx.amount, cur), fontWeight = FontWeight.Bold, color = if (inc) Green else MaterialTheme.colorScheme.onSurface)
                }
                HorizontalDivider()
            }
        }
        Button(
            onClick = {
                val n = BankImport.apply(st, list.filterIndexed { i, _ -> i in chosen })
                ctx.platform.toast(trf("{0} payments recorded", n)); done = n; rows = null; chosen = emptySet()
            },
            enabled = chosen.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White),
        ) { Text(trf("Record {0} payments", chosen.size)) }
    }

    pickFor?.let { i ->
        val r = rows?.getOrNull(i) ?: run { pickFor = null; return@let }
        val inc = r.tx.amount > 0
        val options: List<BankImport.Match> = if (inc) {
            st.docs.filter { it.type == DocType.INVOICE && it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED && it.balance > 0.005 }
                .sortedBy { kotlin.math.abs(it.toBase(it.balance) - r.tx.amount) }
                .map { BankImport.Match.Invoice(it, "${it.type.title} ${it.number} · ${st.customer(it.customerId)?.name ?: ""} · ${fmtMoney(it.balance, it.currency)}", 0) } +
                st.links.filter { !it.paid }.map { BankImport.Match.Link(it, "Payment link ${it.number} · ${fmtMoney(it.amount, it.currency)}", 0) }
        } else {
            st.expenses.filter { it.unpaid }.sortedBy { kotlin.math.abs(it.amount + r.tx.amount) }
                .map { BankImport.Match.Bill(it, "Bill ${it.billNumber.ifBlank { "" }} · ${it.vendor} · ${fmtMoney(it.amount, it.currency)}", 0) }
        }
        AlertDialog(
            onDismissRequest = { pickFor = null },
            title = { Text(trf("{0} on {1}", fmtMoney(r.tx.amount, cur), fmtDate(r.tx.date))) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(r.tx.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    if (options.isEmpty()) Text(if (inc) tr("No unpaid invoices.") else tr("No unpaid bills."))
                    options.take(40).forEach { m ->
                        Text(m.label, Modifier.fillMaxWidth().clickable {
                            rows = rows?.mapIndexed { j, x -> if (j == i) x.copy(match = m) else x }; chosen = chosen + i; pickFor = null
                        }.padding(vertical = 10.dp))
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickFor = null }) { Text(tr("Cancel")) } },
            dismissButton = {
                if (r.match != null) TextButton(onClick = { rows = rows?.mapIndexed { j, x -> if (j == i) x.copy(match = null) else x }; chosen = chosen - i; pickFor = null }) { Text(tr("No match")) }
            },
        )
    }
}

/** Who created, changed, sent or deleted what — newest first. */
@Composable
fun ActivityLogScreen(ctx: Ctx) {
    val st = ctx.store
    var filter by remember { mutableStateOf("") }
    val kinds = listOf("" to tr("All"), "Invoice" to tr("Invoices"), "Quote" to tr("Quotes"), "Customer" to tr("Customers"), "Expense" to tr("Expenses"), "Company" to tr("Settings"))
    val list = st.activity.asReversed().filter { filter.isBlank() || it.kind == filter }
    Column(Modifier.fillMaxSize()) {
        HeroHeader(tr("Activity log"), trf("{0} events", st.activity.size), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
            Spacer(Modifier.height(10.dp))
            HeaderChips(kinds, filter) { filter = it }
        }
        if (list.isEmpty()) EmptyState(Icons.Filled.Notifications, tr("Nothing logged yet"), tr("From now on, every invoice, payment, e-mail, customer and setting change is logged here with who did it and when."))
        else LazyColumn(contentPadding = PaddingValues(16.dp)) {
            var lastDay = -1L
            list.take(1500).forEach { a ->
                val day = Instant.ofEpochMilli(a.at).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
                if (day != lastDay) {
                    lastDay = day
                    item(key = "d$day${a.id}") {
                        Text(if (day == LocalDate.now().toEpochDay()) tr("Today") else fmtDate(day), style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    }
                }
                item(key = a.id) { ActivityRow(ctx, a) }
            }
        }
    }
}

@Composable
private fun ActivityRow(ctx: Ctx, a: Activity) {
    val st = ctx.store
    val target = when {
        a.ref.isBlank() -> null
        st.doc(a.ref) != null -> Route.DocView(a.ref)
        st.customer(a.ref) != null -> Route.CustomerView(a.ref)
        st.expenses.any { it.id == a.ref } -> Route.ExpenseEdit(a.ref)
        else -> null
    }
    val color = when (a.action) {
        "Deleted" -> Rose; "Payment recorded", "Bank import" -> Green; "Created" -> Teal
        "Sent by e-mail", "Reminder sent", "Due-date note sent" -> Navy; else -> Amber
    }
    Row(Modifier.fillMaxWidth().clickable(enabled = target != null) { target?.let { ctx.nav.go(it) } }.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Surface(shape = RoundedCornerShape(50), color = color, modifier = Modifier.padding(top = 6.dp).size(9.dp)) {}
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${tr(a.action)} · ${tr(a.kind)}", fontWeight = FontWeight.SemiBold)
            if (a.label.isNotBlank()) Text(if (ctx.prefs.hideAmounts) a.label.replace(Regex("[0-9.,]+ [A-Z]{3}"), "•••") else a.label,
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(Instant.ofEpochMilli(a.at).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5), a.who).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
