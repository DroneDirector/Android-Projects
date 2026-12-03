package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.today
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(ctx: Ctx) {
    var confirmExit by remember { mutableStateOf(false) }
    if (confirmExit) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmExit = false },
        icon = { Icon(PowerIcon, null) },
        title = { Text(tr("Close Ledgerly Pro?")) },
        text = { Text(tr("Are you sure you want to close the program?")) },
        confirmButton = {
            androidx.compose.material3.Button(onClick = { confirmExit = false; ctx.platform.exitApp() },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Rose, contentColor = Color.White)) { Text(tr("Yes, close")) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmExit = false }) { Text(tr("Cancel")) } },
    )
    val st = ctx.store
    val co = st.company
    val cur = co.currency
    val now = today()
    val invoices = st.docs.filter { it.type == DocType.INVOICE && it.status != DocStatus.CANCELLED && it.status != DocStatus.DRAFT }
    val outstanding = invoices.filter { it.balance > 0.005 }.sumOf { it.balance }
    val overdue = invoices.filter { it.isOverdue(now) }
    val year = LocalDate.now().year
    val payments = st.docs.filter { it.type == DocType.INVOICE }.flatMap { it.payments }
    val receivedYear = payments.filter { LocalDate.ofEpochDay(it.date).year == year }.sumOf { it.amount }
    val openQuotes = st.docs.filter { (it.type == DocType.QUOTE || it.type == DocType.PROPOSAL) && it.status == DocStatus.SENT }
    val months = (5 downTo 0).map { LocalDate.now().withDayOfMonth(1).minusMonths(it.toLong()) }
    val spentYear = st.expenses.filter { LocalDate.ofEpochDay(it.date).year == year }.sumOf { it.amount }
    val spentPerMonth = months.map { m -> st.expenses.filter { val d = LocalDate.ofEpochDay(it.date); d.year == m.year && d.month == m.month }.sumOf { it.amount } }
    val invoicedPerMonth = months.map { m -> invoices.filter { val d = LocalDate.ofEpochDay(it.issueDate); d.year == m.year && d.month == m.month }.sumOf { it.total } }
    val receivedPerMonth = months.map { m -> payments.filter { val d = LocalDate.ofEpochDay(it.date); d.year == m.year && d.month == m.month }.sumOf { it.amount } }
    val firstName = ctx.vault.account()?.name?.substringBefore(" ")?.ifBlank { null } ?: "there"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(
            title = "Hi, $firstName",
            subtitle = co.name.ifBlank { tr("Let's set up your company") },
            actions = {
                CompanySwitcherButton(ctx)
                IconButton(onClick = { ctx.nav.go(Route.Reports) }) { Icon(Icons.Filled.DateRange, tr("Reports"), tint = Color.White) }
                if (ctx.vault.account()?.cloud == true) {
                    IconButton(onClick = { ctx.vault.syncNow() }) { Icon(Icons.Filled.Refresh, tr("Sync now"), tint = Color.White) }
                }
                IconButton(onClick = { confirmExit = true }) { Icon(PowerIcon, tr("Close Ledgerly Pro"), tint = Color.White) }
            },
        ) {
            Spacer(Modifier.height(18.dp))
            Text(tr("OUTSTANDING"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            else AnimatedMoney(outstanding, cur, MaterialTheme.typography.headlineLarge, Color.White)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroChip("${overdue.size} overdue", if (overdue.isEmpty()) Teal else Rose)
                HeroChip(trf("{0} open quotes", openQuotes.size), Sky)
                if (ctx.vault.syncStatus.isNotBlank()) HeroChip(trSync(ctx.vault.syncStatus), Color.White)
            }
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ctx.update?.let { u ->
                Reveal(0) {
                    Card(
                        Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.Updates) }, shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, null, tint = Teal)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tr("Update available"), fontWeight = FontWeight.Bold)
                                Text(trf("{0} — tap to install", u.name), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            // Getting started
            val steps = listOf(
                Triple(tr("Add your company details"), co.name.isNotBlank() && co.address.isNotBlank()) { ctx.nav.go(Route.Company) },
                Triple(tr("Upload your logo"), st.logoFile() != null) { ctx.nav.go(Route.Company) },
                Triple(tr("Add your first customer"), st.customers.isNotEmpty()) { ctx.nav.go(Route.CustomerEdit(null)) },
                Triple(tr("Create your first invoice"), st.docs.any { it.type == DocType.INVOICE }) { ctx.nav.go(Route.DocEdit(null, DocType.INVOICE)) },
            )
            if (steps.any { !it.second }) {
                Reveal(1) {
                    SectionCard(tr("Getting started")) {
                        val done = steps.count { it.second }
                        Text(trf("{0} of {1} done", done, steps.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(done / steps.size.toFloat()).height(8.dp).clip(CircleShape).background(AccentGradient))
                        }
                        Spacer(Modifier.height(8.dp))
                        steps.forEach { (label, ok, go) ->
                            Row(Modifier.fillMaxWidth().clickable { go() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Add, null, tint = if (ok) Green else MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(label, color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }

            // Quick actions
            Reveal(2) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickAction(tr("Expense"), Icons.Filled.ShoppingCart, listOf(Rose, Color(0xFFFB7185))) { ctx.nav.go(Route.ExpenseEdit(null, scan = true)) }
                    QuickAction(tr("Invoice"), Icons.AutoMirrored.Filled.Send, listOf(Navy, Teal)) { ctx.nav.go(Route.DocEdit(null, DocType.INVOICE)) }
                    QuickAction(tr("Quote"), Icons.Filled.Edit, listOf(Color(0xFF0369A1), Sky)) { ctx.nav.go(Route.DocEdit(null, DocType.QUOTE)) }
                    QuickAction(tr("Proposal"), Icons.Filled.ThumbUp, listOf(Violet, Color(0xFFC084FC))) { ctx.nav.go(Route.DocEdit(null, DocType.PROPOSAL)) }
                    QuickAction(tr("Customer"), Icons.Filled.Person, listOf(Color(0xFFB45309), Amber)) { ctx.nav.go(Route.CustomerEdit(null)) }
                    QuickAction(tr("Log time"), Icons.Filled.DateRange, listOf(Color(0xFFB45309), Color(0xFFF59E0B))) { ctx.nav.go(Route.TimeTracking) }
                    QuickAction(tr("Receipt"), Icons.Filled.CheckCircle, listOf(Green, Teal)) { ctx.nav.go(Route.DocEdit(null, DocType.SALES_RECEIPT)) }
                    QuickAction(tr("Payment link"), Icons.Filled.Share, listOf(Color(0xFF0369A1), Sky)) { ctx.nav.go(Route.PaymentLinks) }
                    QuickAction(tr("Projects"), Icons.Filled.Build, listOf(Color(0xFF0F766E), Teal)) { ctx.nav.go(Route.Projects) }
                    QuickAction(tr("Trip"), Icons.Filled.LocationOn, listOf(Color(0xFF475569), Color(0xFF94A3B8))) { ctx.nav.go(Route.TripEdit(null)) }
                    QuickAction(tr("Item"), Icons.Filled.Star, listOf(Color(0xFF4338CA), Color(0xFF818CF8))) { OpenNewItem.pending = true; ctx.nav.go(Route.Products) }
                }
            }

            // A running timer.
            st.runningTimer?.let { t ->
                var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
                LaunchedEffect(t.id) { while (true) { nowMs = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
                Card(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.TimeTracking) }, shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DateRange, null, tint = Teal); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.task.ifBlank { tr("Timer running") }, fontWeight = FontWeight.Bold)
                            val sec = ((nowMs - t.startedAt) / 1000).coerceAtLeast(0) + t.minutes * 60L
                            Text("%d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60), style = MaterialTheme.typography.titleLarge)
                        }
                        androidx.compose.material3.Button(onClick = { st.stopTimer(t.id) }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Rose, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Stop")) }
                    }
                }
            }

            // Needs attention: bills due soon and low stock.
            val now = com.dronedirector.ledgerly.core.today()
            val billsDue = st.expenses.filter { it.unpaid && it.dueDate <= now + 7 }.sortedBy { it.dueDate }
            val low = st.lowStock()
            if (billsDue.isNotEmpty() || low.isNotEmpty()) {
                Reveal(2) {
                    SectionCard(tr("Needs attention")) {
                        billsDue.take(4).forEach { e ->
                            Row(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.ExpenseEdit(e.id)) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, null, tint = if (e.dueDate < now) Rose else Amber); Spacer(Modifier.width(10.dp))
                                Text(trf("Bill from {0} due {1}", st.customer(e.supplierId)?.name ?: e.vendor, com.dronedirector.ledgerly.core.fmtDate(e.dueDate)), Modifier.weight(1f))
                                Text(if (ctx.prefs.hideAmounts) "•••" else com.dronedirector.ledgerly.core.fmtMoney(e.amount, e.currency), fontWeight = FontWeight.Bold)
                            }
                        }
                        low.take(4).forEach { p ->
                            Row(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.Products) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.ShoppingCart, null, tint = Rose); Spacer(Modifier.width(10.dp))
                                Text(trf("Low stock: {0}", p.name), Modifier.weight(1f))
                                Text(com.dronedirector.ledgerly.core.fmtQty(st.stockOf(p)), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Key numbers — wraps into 2 or 4 columns depending on screen width.
            Reveal(3) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 4) {
                    // Same height for every card in a row, so they line up neatly.
                    val m = Modifier.weight(1f).widthIn(min = 150.dp).fillMaxRowHeight()
                    val payCount = payments.count { LocalDate.ofEpochDay(it.date).year == year }
                    val expCount = st.expenses.count { LocalDate.ofEpochDay(it.date).year == year }
                    StatCard(trf("Received {0}", year), receivedYear, cur, Icons.Filled.CheckCircle, Green, m, sub = trf("{0} payments", payCount), hidden = ctx.prefs.hideAmounts) {
                        ctx.nav.go(Route.PaymentsReceived)
                    }
                    StatCard(tr("Overdue"), overdue.sumOf { it.balance }, cur, Icons.Filled.Warning, Rose, m, sub = trf("{0} invoices", overdue.size), hidden = ctx.prefs.hideAmounts) {
                        ctx.nav.tab(Route.Sales(DocType.INVOICE))
                    }
                    StatCard(tr("Open quotes"), openQuotes.sumOf { it.total }, cur, Icons.Filled.Edit, Sky, m, sub = trf("{0} waiting", openQuotes.size), hidden = ctx.prefs.hideAmounts) {
                        ctx.nav.tab(Route.Sales(DocType.QUOTE))
                    }
                    StatCard(trf("Spent {0}", year), spentYear, cur, Icons.Filled.ShoppingCart, Rose, m, sub = trf("{0} expenses", expCount), hidden = ctx.prefs.hideAmounts) {
                        ctx.nav.tab(Route.Expenses)
                    }
                    StatCard(trf("Result {0}", year), receivedYear - spentYear, cur, Icons.Filled.Star, Violet, m, sub = tr("received − spent"), hidden = ctx.prefs.hideAmounts)
                }
            }

            Reveal(4) {
                var period by remember { mutableStateOf(ChartPeriod.of(ctx.prefs.text("chartPeriod"))) }
                val buckets = chartBuckets(period)
                fun inB(day: Long, b: ChartBucket) = LocalDate.ofEpochDay(day).let { !it.isBefore(b.start) && it.isBefore(b.end) }
                val recv = buckets.map { b -> payments.filter { inB(it.date, b) }.sumOf { it.amount } }
                val spent = buckets.map { b -> st.expenses.filter { inB(it.date, b) }.sumOf { it.amount } }
                SectionCard(tr(period.title), trailing = {
                    ChartPeriodPicker(period) { period = it; ctx.prefs.putText("chartPeriod", it.key) }
                }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Legend(Teal, tr("Received")); Legend(Rose, tr("Spent"))
                    }
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.runtime.key(period) {
                        BarChart(buckets.map { it.label }, recv, spent, Teal, Rose, details = { i ->
                            fun m(v: Double) = if (ctx.prefs.hideAmounts) "•••" else com.dronedirector.ledgerly.core.fmtMoney(v, cur)
                            listOf(tr("Received") to m(recv[i]), tr("Spent") to m(spent[i]), tr("Result") to m(recv[i] - spent[i]))
                        })
                    }
                    if (!ctx.prefs.hideAmounts) Text(
                        "${tr("Received")} ${com.dronedirector.ledgerly.core.fmtMoney(recv.sum(), cur)} · ${tr("Spent")} ${com.dronedirector.ledgerly.core.fmtMoney(spent.sum(), cur)}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }

            Reveal(5) {
                Card(
                    Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.Reports) }, shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DateRange, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(trf("Reports & {0}", co.taxName), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(trf("{0} return, profit & loss, unpaid invoices — PDF or spreadsheet for your accountant", co.taxName),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
            }

            val days = if (ctx.prefs.lastBackup == 0L) Long.MAX_VALUE else (System.currentTimeMillis() - ctx.prefs.lastBackup) / 86_400_000L
            if (ctx.prefs.backupReminder && days > 30 && st.docs.isNotEmpty()) {
                Reveal(5) {
                    Card(
                        Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.Backup) }, shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Amber.copy(alpha = 0.15f)),
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.DateRange, null, tint = Color(0xFFB45309))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (days == Long.MAX_VALUE) tr("You haven't made a backup file yet. Tap to make one.") else trf("Your last backup file is {0} days old. Tap to make a new one.", days),
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            val recent = st.docs.sortedByDescending { it.created }.take(6)
            if (recent.isNotEmpty()) {
                Reveal(6) {
                    SectionCard(tr("Recent")) {
                        recent.forEach { d -> DocRow(ctx, d) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HeroChip(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, colors: List<Color>, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(6.dp)) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(colors)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
