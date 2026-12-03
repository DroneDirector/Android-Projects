package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.pdf.ReportLayout
import com.dronedirector.ledgerly.core.Reports
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class ReportTab(val label: String) { MVG("MVG"), PNL("Profit & loss"), AGING("Unpaid"), CUSTOMERS("Customers"), CASH("Cash flow"), YEAR("Year-end pack") }

@Composable
fun ReportsScreen(ctx: Ctx) {
    val st = ctx.store
    val co = st.company
    val cur = co.currency
    var kind by rememberSaveable { mutableStateOf(Reports.PeriodKind.MVG) }
    var tab by rememberSaveable { mutableStateOf(ReportTab.MVG) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toEpochDay()) }
    var to by rememberSaveable { mutableStateOf(today()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val p = Reports.period(kind, months = co.mvgPeriodMonths, from = from, to = to)
    val hide = ctx.prefs.hideAmounts
    fun m(v: Double) = if (hide) "•••" else fmtMoney(v, cur)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Reports"), p.label, onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Reports.PeriodKind.entries.forEach { k ->
                    val sel = k == kind
                    val label = when (k) {
                        Reports.PeriodKind.MVG -> "${co.taxName} period"
                        Reports.PeriodKind.LAST_MVG -> trf("Last {0} period", co.taxName)
                        else -> tr(k.label)
                    }
                    Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.White.copy(alpha = 0.14f))
                        .clickable { kind = k }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(label, color = if (sel) Navy else Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (kind == Reports.PeriodKind.CUSTOM) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DateField(tr("From"), from, { v -> v?.let { from = it } }, Modifier.weight(1f))
                DateField(tr("To"), to, { v -> v?.let { to = it } }, Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportTab.entries.forEach { t ->
                    androidx.compose.material3.FilterChip(selected = tab == t, onClick = { tab = t },
                        label = { Text(if (t == ReportTab.MVG) co.taxName else tr(t.label)) })
                }
            }

            when (tab) {
                ReportTab.MVG -> {
                    val v = Reports.vat(st, p)
                    SectionCard("${co.taxName} return") {
                        Text(if (v.payable >= 0) tr("To pay") else tr("To get back"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (hide) Text("•••", style = MaterialTheme.typography.headlineMedium)
                        else AnimatedMoney(kotlin.math.abs(v.payable), cur, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                            if (v.payable >= 0) Rose else Green)
                        Spacer(Modifier.height(10.dp))
                        Line(trf("Output {0} on sales", co.taxName), m(v.outputTax), bold = true)
                        v.sales.forEach { Line("   ${fmtQty(it.rate)}% of ${m(it.base)}", m(it.tax)) }
                        Line(trf("Input {0} on expenses", co.taxName), "−" + m(v.inputTax), bold = true)
                        Line(trf("   {0} expenses, {1} excl. {2}", v.expenseCount, m(v.purchasesBase), co.taxName), "")
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Line(if (v.payable >= 0) trf("{0} to pay", co.taxName) else trf("{0} to get back", co.taxName), m(kotlin.math.abs(v.payable)), bold = true)
                    }
                    Text(trf("Based on {0} invoices and credit notes dated in the period (drafts and cancelled invoices are left out) and the {1} entered on your expenses. Check the figures before filing with TAKS.", v.invoiceCount, co.taxName),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ReportTab.PNL -> {
                    val r = Reports.pnl(st, p)
                    SectionCard(trf("Result (excl. {0})", co.taxName)) {
                        if (hide) Text("•••", style = MaterialTheme.typography.headlineMedium)
                        else AnimatedMoney(r.result, cur, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), if (r.result >= 0) Green else Rose)
                        if (r.revenue > 0) Text(trf("Margin {0}%", fmtQty(Math.round(r.margin * 10) / 10.0)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Line(tr("Sales"), m(r.sales))
                        if (r.credits > 0) Line(tr("Credit notes"), "−" + m(r.credits))
                        Line(tr("Revenue"), m(r.revenue), bold = true)
                        Spacer(Modifier.height(6.dp))
                        r.expensesByCategory.forEach { (c, v) -> CategoryBar(tr(c), v, r.expenses, m(v)) }
                        Line(tr("Expenses"), "−" + m(r.expenses), bold = true)
                        HorizontalDivider(Modifier.padding(vertical = 8.dp))
                        Line(tr("Result"), m(r.result), bold = true)
                    }
                    val monthly = Reports.monthly(st, p)
                    if (monthly.size > 1) SectionCard(tr("Month by month")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Legend(Teal, tr("Revenue")); Legend(Rose, tr("Expenses")) }
                        Spacer(Modifier.height(10.dp))
                        BarChart(monthly.map { it.first }, monthly.map { it.second }, monthly.map { it.third }, Teal, Rose)
                    }
                    SectionCard(tr("Cash")) {
                        Line(tr("Received from customers"), m(r.received))
                        Line(tr("Paid for expenses"), "−" + m(r.paidOut))
                        Line(tr("Cash result"), m(r.received - r.paidOut), bold = true)
                        Text(trf("Cash amounts include {0}.", co.taxName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ReportTab.AGING -> {
                    val ag = Reports.aging(st)
                    val totals = DoubleArray(5).also { t -> ag.forEach { a -> a.buckets.forEachIndexed { i, b -> t[i] += b } } }
                    SectionCard(tr("Unpaid invoices today")) {
                        if (hide) Text("•••", style = MaterialTheme.typography.headlineMedium)
                        else AnimatedMoney(totals.sum(), cur, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
                        Spacer(Modifier.height(10.dp))
                        Reports.agingLabels.forEachIndexed { i, l ->
                            CategoryBar(tr(l), totals[i], totals.sum(), m(totals[i]), color = listOf(Teal, Amber, Color(0xFFF97316), Rose, Color(0xFF9F1239))[i])
                        }
                    }
                    if (ag.isNotEmpty()) SectionCard(tr("By customer")) {
                        ag.forEach { a ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(a.customer, 34.dp); Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(a.customer, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val late = a.buckets.drop(1).sum()
                                    Text("${a.count} invoices${if (late > 0) " · ${m(late)} overdue" else ""}",
                                        style = MaterialTheme.typography.bodyMedium, color = if (late > 0) Rose else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(m(a.total), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                ReportTab.CASH -> CashFlowTab(ctx)
                ReportTab.YEAR -> YearEndTab(ctx)
                ReportTab.CUSTOMERS -> {
                    val bc = Reports.byCustomer(st, p)
                    val total = bc.sumOf { it.second }
                    SectionCard(trf("Sales by customer (excl. {0})", co.taxName)) {
                        if (bc.isEmpty()) Text(tr("No sales in this period."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        bc.forEach { (n, v) -> CategoryBar(n, v, total, m(v)) }
                    }
                }
            }

            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
            if (tab != ReportTab.CASH && tab != ReportTab.YEAR) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    busy = true
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ReportLayout.write(ctx.platform.pdf, ctx.platform.workDir, st, p) }
                        busy = false
                        ctx.platform.share(f, "application/pdf", subject = trf("{0} — report {1}", co.name, p.label))
                    }
                }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) {
                    Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(tr("PDF report"))
                }
                OutlinedButton(onClick = {
                    val f = ctx.platform.workFile("Ledgerly-report-${p.from}-${p.to}.csv", ("﻿" + Reports.csv(st, p)).toByteArray())
                    ctx.platform.share(f, "text/csv", subject = trf("{0} — report {1}", co.name, p.label))
                }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text(tr("Spreadsheet (CSV)")) }
            }
            if (tab != ReportTab.CASH && tab != ReportTab.YEAR) OutlinedButton(onClick = {
                busy = true
                scope.launch {
                    val f = withContext(Dispatchers.IO) { ReportLayout.write(ctx.platform.pdf, ctx.platform.workDir, st, p) }
                    busy = false
                    ctx.platform.printPdf(f, trf("{0} — report {1}", co.name, p.label))
                }
            }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(PrintIcon, null); Spacer(Modifier.width(8.dp)); Text(tr("Print"))
            }
            Text(tr("Send the report straight to your accountant, or save it to Drive, OneDrive or Dropbox."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Line(k: String, v: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, Modifier.weight(1f), fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

/** A label with an animated bar showing its share of [total]. */
@Composable
private fun CategoryBar(label: String, value: Double, total: Double, valueText: String, color: Color = Teal) {
    val share = if (total > 0) (value / total).toFloat().coerceIn(0f, 1f) else 0f
    val anim by androidx.compose.animation.core.animateFloatAsState(share, androidx.compose.animation.core.tween(800), label = "bar")
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row { Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text(valueText, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(anim).height(6.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
private fun CashFlowTab(ctx: Ctx) {
    val st = ctx.store
    val co = st.company
    val cur = co.currency
    val hide = ctx.prefs.hideAmounts
    fun m(v: Double) = if (hide) "•••" else fmtMoney(v, cur)
    var bal by remember { mutableStateOf(co.bankBalance) }
    val weeks = Reports.cashFlow(st)
    SectionCard(tr("Bank balance today")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumField(tr("Money in the bank now"), co.bankBalance, { bal = it }, Modifier.weight(1f), suffix = cur)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { st.saveCompany(co.copy(bankBalance = bal, bankBalanceDate = today())) },
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Update")) }
        }
        if (co.bankBalanceDate > 0) Text(trf("Last updated {0}", com.dronedirector.ledgerly.core.fmtDate(co.bankBalanceDate)),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val low = weeks.minByOrNull { it.balance }
    SectionCard(tr("Next 13 weeks")) {
        if (low != null) {
            Text(tr("Lowest expected balance"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(m(low.balance), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = if (low.balance < 0) Rose else Green)
            Text(trf("Week of {0}", com.dronedirector.ledgerly.core.fmtDate(low.start)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
        }
        val maxAbs = weeks.maxOfOrNull { kotlin.math.abs(it.balance) }?.takeIf { it > 0 } ?: 1.0
        weeks.forEach { w ->
            var open by remember(w.start) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(com.dronedirector.ledgerly.core.fmtDate(w.start), Modifier.width(92.dp), style = MaterialTheme.typography.bodyMedium)
                    Column(Modifier.weight(1f)) {
                        if (w.inflow > 0) Text("+" + m(w.inflow), color = Green, style = MaterialTheme.typography.labelSmall)
                        if (w.outflow > 0) Text("−" + m(w.outflow), color = Rose, style = MaterialTheme.typography.labelSmall)
                    }
                    Text(m(w.balance), fontWeight = FontWeight.Bold, color = if (w.balance < 0) Rose else MaterialTheme.colorScheme.onSurface)
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    Box(Modifier.fillMaxWidth((kotlin.math.abs(w.balance) / maxAbs).toFloat().coerceIn(0f, 1f)).height(5.dp).clip(CircleShape)
                        .background(if (w.balance < 0) Rose else Teal))
                }
                if (open) w.items.forEach { (label, v) ->
                    Row(Modifier.padding(start = 92.dp, top = 2.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((if (v >= 0) "+" else "−") + m(kotlin.math.abs(v)), style = MaterialTheme.typography.bodyMedium, color = if (v >= 0) Green else Rose)
                    }
                }
            }
        }
    }
    Text(tr("Expected from open invoices (by due date), recurring invoices and unpaid supplier bills. Overdue amounts are placed in this week. Tap a week to see what's in it."),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun YearEndTab(ctx: Ctx) {
    val st = ctx.store
    val now = LocalDate.now()
    var year by rememberSaveable { mutableStateOf(if (now.monthValue <= 4) now.year - 1 else now.year) }
    var progress by remember { mutableStateOf(-1f) }
    val scope = rememberCoroutineScope()
    val save = ctx.platform.rememberSaveFile("application/zip") { ok -> if (ok) ctx.platform.toast(tr("Saved ✓")) }
    val from = LocalDate.of(year, 1, 1).toEpochDay(); val to = LocalDate.of(year, 12, 31).toEpochDay()
    val docCount = st.docs.count { it.issueDate in from..to && it.status != com.dronedirector.ledgerly.core.DocStatus.DRAFT }
    val exps = st.expenses.filter { it.date in from..to }
    fun build(then: (String, ByteArray) -> Unit) {
        progress = 0f
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { com.dronedirector.ledgerly.core.YearEnd.build(ctx.platform.pdf, ctx.platform.workDir, st, year) { progress = it } }.getOrNull()
            }
            progress = -1f
            if (bytes == null) ctx.platform.toast(tr("Couldn't make the year-end pack.")) else then("${st.company.name.ifBlank { "Ledgerly" }.replace(Regex("[^A-Za-z0-9æøåÆØÅ_-]"), "_")}-year-end-$year.zip", bytes)
        }
    }
    SectionCard(tr("Year-end pack")) {
        Text(tr("One zip file with everything your accountant needs for the year: the report, every document as PDF, spreadsheets and all receipt photos."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (now.year downTo now.year - 5).forEach { y ->
                androidx.compose.material3.FilterChip(selected = year == y, onClick = { year = y }, label = { Text("$y") })
            }
        }
        Line(tr("Documents"), "$docCount")
        Line(tr("Expenses and bills"), "${exps.size}")
        Line(tr("Receipt photos"), "${exps.sumOf { it.receiptPaths.size }}")
        Line(tr("Trips"), "${st.trips.count { it.date in from..to }}")
        Spacer(Modifier.height(10.dp))
        if (progress >= 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = Teal)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { build { n, b -> ctx.platform.share(ctx.platform.workFile(n, b), "application/zip", subject = trf("{0} — year-end {1}", st.company.name, year)) } },
                enabled = progress < 0f, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(tr("Share")) }
            OutlinedButton(onClick = { build { n, b -> save(n, b) } }, enabled = progress < 0f,
                modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text(tr("Save")) }
        }
    }
}
