package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Doc
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Frequency
import com.dronedirector.ledgerly.core.Plan
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

@Composable
fun RecurringListScreen(ctx: Ctx) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Recurring invoices"), trf("{0} active", ctx.store.recurring.count { it.active }), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null)
            RecurringList(ctx)
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.RecurringEdit(null)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New recurring invoice")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

/** Advanced billing: subscription plans, progress invoices and customer credit. */
@Composable
fun AdvancedBillingScreen(ctx: Ctx) {
    val st = ctx.store
    val cur = st.company.currency
    var editing by remember { mutableStateOf<Plan?>(null) }
    var subscribing by remember { mutableStateOf<Plan?>(null) }
    var progressFor by remember { mutableStateOf<Doc?>(null) }
    var creditFrom by remember { mutableStateOf<Doc?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Advanced billing"), tr("Plans, progress invoices and credit"), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Subscription plans")) {
                Text(tr("Fixed packages you sell again and again — e.g. a monthly drone-photo package. Subscribe a customer and the invoices are made automatically."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                st.company.plans.forEach { p ->
                    val subs = st.recurring.count { r -> r.active && r.items.firstOrNull()?.description == p.name }
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.SemiBold)
                            Text("${fmtMoney(p.price, cur)} · ${tr(p.frequency.label).lowercase()} · ${trf("{0} customers", subs)}",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { subscribing = p }) { Text(tr("Subscribe…")) }
                        TextButton(onClick = { editing = p }) { Text(tr("Edit")) }
                    }
                }
                OutlinedButton(onClick = { editing = Plan(taxRate = st.company.defaultTaxRate) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("New plan"))
                }
            }
            SectionCard(tr("Progress invoices")) {
                Text(tr("Invoice a big job in parts — e.g. 30 % at start, 40 % halfway. The final invoice subtracts what's already been invoiced."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val quotes = st.docs.filter { (it.type == DocType.QUOTE || it.type == DocType.PROPOSAL) && (it.status == DocStatus.SENT || it.status == DocStatus.ACCEPTED) }
                    .sortedByDescending { it.issueDate }
                if (quotes.isEmpty()) Text(tr("No open quotes or proposals."), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                quotes.forEach { q ->
                    val pct = st.invoicedPct(q)
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${q.number} · ${st.customer(q.customerId)?.name ?: ""}", fontWeight = FontWeight.SemiBold)
                                Text(trf("{0}% invoiced of {1}", fmtQty(pct), fmtMoney(q.total, q.currency)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (pct < 100) TextButton(onClick = { progressFor = q }) { Text(tr("Invoice part…")) }
                            TextButton(onClick = { val inv = st.convertToInvoice(q); ctx.nav.go(Route.DocView(inv.id)) }) { Text(tr("Final invoice")) }
                        }
                        LinearProgressIndicator(progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), color = Teal)
                    }
                }
            }
            SectionCard(tr("Customer credit")) {
                Text(tr("Credit notes you haven't paid back can be used as payment on the customer's next invoice."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                val credits = st.docs.filter { it.type == DocType.CREDIT_NOTE && it.status != DocStatus.DRAFT && it.status != DocStatus.CANCELLED && st.creditLeft(it) > 0.005 }
                if (credits.isEmpty()) Text(tr("No unused credit."), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                credits.forEach { cn ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${cn.number} · ${st.customer(cn.customerId)?.name ?: ""}", fontWeight = FontWeight.SemiBold)
                            Text(trf("{0} left to use", fmtMoney(st.creditLeft(cn), cn.currency)), style = MaterialTheme.typography.bodyMedium, color = Green)
                        }
                        TextButton(onClick = { creditFrom = cn }) { Text(tr("Use on invoice…")) }
                    }
                }
            }
        }
    }

    editing?.let { p0 ->
        var p by remember(p0.id) { mutableStateOf(p0) }
        val exists = st.company.plans.any { it.id == p0.id }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (exists) tr("Edit plan") else tr("New plan")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Field(tr("Name"), p.name, { p = p.copy(name = it) })
                    Field(tr("Description (optional)"), p.description, { p = p.copy(description = it) }, singleLine = false)
                    NumField(tr("Price (excl. tax)"), p.price, { p = p.copy(price = it) }, Modifier.fillMaxWidth(), suffix = cur)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        st.company.taxRates.forEach { t -> FilterChip(p.taxRate == t.rate, { p = p.copy(taxRate = t.rate) }, label = { Text("${t.name} ${fmtQty(t.rate)}%") }) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Frequency.entries.forEach { f -> FilterChip(p.frequency == f, { p = p.copy(frequency = f) }, label = { Text(tr(f.label)) }) }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    st.saveCompany(st.company.copy(plans = if (exists) st.company.plans.map { if (it.id == p.id) p else it } else st.company.plans + p))
                    editing = null
                }, enabled = p.name.isNotBlank()) { Text(tr("Save")) }
            },
            dismissButton = {
                Row {
                    if (exists) TextButton(onClick = { st.saveCompany(st.company.copy(plans = st.company.plans.filterNot { it.id == p.id })); editing = null }) {
                        Text(tr("Remove"), color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { editing = null }) { Text(tr("Cancel")) }
                }
            },
        )
    }
    subscribing?.let { p ->
        CustomerPicker(ctx, { subscribing = null }) { c ->
            val r = st.subscribe(p, c.id)
            subscribing = null
            ctx.platform.toast(trf("{0} subscribed to {1}", c.name, p.name))
            ctx.nav.go(Route.RecurringEdit(r.id))
        }
    }
    progressFor?.let { q ->
        var pct by remember(q.id) { mutableStateOf(30.0) }
        val left = 100 - st.invoicedPct(q)
        AlertDialog(
            onDismissRequest = { progressFor = null },
            title = { Text(trf("Invoice part of {0}", q.number)) },
            text = {
                Column {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10.0, 20.0, 25.0, 30.0, 40.0, 50.0).filter { it <= left }.forEach { v -> FilterChip(pct == v, { pct = v }, label = { Text("${fmtQty(v)}%") }) }
                    }
                    key(pct) { NumField(tr("Share"), pct, { pct = it.coerceIn(0.0, left) }, Modifier.fillMaxWidth(), suffix = "%") }
                    Text(trf("Invoice: {0} incl. tax", fmtMoney(q.total * pct / 100.0, q.currency)), fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = { Button(onClick = { val inv = st.progressInvoice(q, pct); progressFor = null; ctx.nav.go(Route.DocEdit(inv.id, DocType.INVOICE)) }, enabled = pct > 0) { Text(tr("Create invoice")) } },
            dismissButton = { TextButton(onClick = { progressFor = null }) { Text(tr("Cancel")) } },
        )
    }
    creditFrom?.let { cn -> ApplyCreditDialog(ctx, cn) { creditFrom = null } }
}

/** Uses a credit note's credit as payment on one of the customer's open invoices. */
@Composable
fun ApplyCreditDialog(ctx: Ctx, cn: Doc, dismiss: () -> Unit) {
    val st = ctx.store
    val open = st.docs.filter { it.type == DocType.INVOICE && it.customerId == cn.customerId && it.status == DocStatus.SENT && it.balance > 0.005 && it.currency == cn.currency }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(trf("Use credit from {0}", cn.number)) },
        text = {
            Column {
                Text(trf("{0} left to use", fmtMoney(st.creditLeft(cn), cn.currency)), color = Green, fontWeight = FontWeight.Bold)
                if (open.isEmpty()) Text(tr("This customer has no open invoices in the same currency."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                open.forEach { inv ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${inv.number} · ${fmtMoney(inv.balance, inv.currency)}", Modifier.weight(1f))
                        TextButton(onClick = {
                            st.applyCredit(cn, inv, st.creditLeft(cn))
                            ctx.platform.toast(trf("Credit used on {0}", inv.number)); dismiss()
                        }) { Text(tr("Use")) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(tr("Close")) } },
    )
}
