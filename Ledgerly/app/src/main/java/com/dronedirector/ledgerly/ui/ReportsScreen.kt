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
import com.dronedirector.ledgerly.android.Platform
import com.dronedirector.ledgerly.android.ReportPdf
import com.dronedirector.ledgerly.core.Reports
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class ReportTab(val label: String) { MVG("MVG"), PNL("Profit & loss"), AGING("Unpaid"), CUSTOMERS("Customers") }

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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    busy = true
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ReportPdf.write(ctx.activity, st, p) }
                        busy = false
                        Platform.share(ctx.activity, f, "application/pdf", subject = trf("{0} — report {1}", co.name, p.label))
                    }
                }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)) {
                    Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(tr("PDF report"))
                }
                OutlinedButton(onClick = {
                    val f = Platform.cacheFile(ctx.activity, "Ledgerly-report-${p.from}-${p.to}.csv", ("﻿" + Reports.csv(st, p)).toByteArray())
                    Platform.share(ctx.activity, f, "text/csv", subject = trf("{0} — report {1}", co.name, p.label))
                }, Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) { Text(tr("Spreadsheet (CSV)")) }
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
