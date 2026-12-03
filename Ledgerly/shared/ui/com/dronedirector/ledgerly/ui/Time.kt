package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.TimeEntry
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import kotlinx.coroutines.delay

fun fmtMinutes(m: Int): String = "%d:%02d".format(m / 60, m % 60)

/** Time tracking: a timer and a log of hours, billable to customers and projects. */
@Composable
fun TimeTrackingScreen(ctx: Ctx) {
    val st = ctx.store
    val cur = st.company.currency
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val running = st.runningTimer
    LaunchedEffect(running?.id) { while (running != null) { now = System.currentTimeMillis(); delay(1000) } }
    var task by rememberSaveable { mutableStateOf("") }
    var project by rememberSaveable { mutableStateOf("") }
    var showBilled by rememberSaveable { mutableStateOf(false) }
    var billing by remember { mutableStateOf(false) }
    val list = st.times.filter { !it.running && (showBilled || it.billedOn.isBlank()) }.sortedWith(compareByDescending<TimeEntry> { it.date })
    val week = today() - (java.time.LocalDate.now().dayOfWeek.value - 1)
    val weekMin = st.times.filter { it.date >= week }.sumOf { it.totalMinutes(now) }
    val unbilled = st.times.filter { it.billable && it.billedOn.isBlank() && !it.running }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Time tracking"), trf("{0} hours this week", fmtMinutes(weekMin)), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
                Spacer(Modifier.height(12.dp))
                if (running != null) {
                    val sec = ((now - running.startedAt) / 1000).coerceAtLeast(0) + running.minutes * 60L
                    Text("%d:%02d:%02d".format(sec / 3600, (sec / 60) % 60, sec % 60), style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(listOfNotNull(running.task.ifBlank { null }, st.project(running.projectId)?.name).joinToString(" · ").ifBlank { tr("Timer running") },
                        color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = { st.stopTimer(running.id) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Rose)) {
                        Icon(Icons.Filled.Check, null); Spacer(Modifier.width(6.dp)); Text(tr("Stop timer"))
                    }
                } else {
                    OutlinedTextField(task, { task = it }, singleLine = true, placeholder = { Text(tr("What are you working on?"), color = Color.White.copy(alpha = 0.7f)) },
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.5f), cursorColor = Color.White),
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { ProjectPicker(ctx, project) { project = it } }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = { st.startTimer(task.trim(), project, st.project(project)?.customerId ?: ""); task = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)) {
                            Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text(tr("Start"))
                        }
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(!showBilled, { showBilled = false }, label = { Text(tr("Unbilled")) })
                Spacer(Modifier.width(8.dp))
                FilterChip(showBilled, { showBilled = true }, label = { Text(tr("All")) })
                Spacer(Modifier.weight(1f))
                if (unbilled.isNotEmpty()) TextButton(onClick = { billing = true }) {
                    Text(trf("Bill {0} h…", fmtMinutes(unbilled.sumOf { it.minutes })), color = Teal)
                }
            }
            if (list.isEmpty()) EmptyState(Icons.Filled.DateRange, tr("No time logged yet"),
                tr("Start the timer while you work, or add hours afterwards. Bill them to a customer with one tap."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                list.groupBy { it.date }.forEach { (day, rows) ->
                    item(key = "d$day") {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
                            Text(fmtDate(day).uppercase(), style = MaterialTheme.typography.labelSmall, color = Teal, modifier = Modifier.weight(1f))
                            Text(fmtMinutes(rows.sumOf { it.minutes }), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(rows, key = { it.id }) { t ->
                        Row(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.TimeEdit(t.id)) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.task.ifBlank { tr("Work") }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(st.project(t.projectId)?.name, st.customer(t.customerId)?.name,
                                    if (!t.billable) tr("not billable") else if (t.billedOn.isNotBlank()) tr("billed") else null).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(fmtMinutes(t.minutes), fontWeight = FontWeight.Bold)
                                if (t.rate > 0 && !ctx.prefs.hideAmounts) Text(fmtMoney(t.amount, cur), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.TimeEdit(null)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("Add time")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
    if (billing) BillTimeDialog(ctx) { billing = false }
}

@Composable
private fun BillTimeDialog(ctx: Ctx, dismiss: () -> Unit) {
    val st = ctx.store
    fun custOf(t: TimeEntry) = t.customerId.ifBlank { st.project(t.projectId)?.customerId ?: "" }
    val entries = st.times.filter { it.billable && it.billedOn.isBlank() && !it.running }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(entries.filter { custOf(it).isNotBlank() }.map { it.id }) } }
    var pickFor by remember { mutableStateOf(false) }
    var customer by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Bill time")) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text(tr("Each customer gets a draft invoice with the hours as lines, grouped by task and rate."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (entries.any { custOf(it).isBlank() }) TextButton(onClick = { pickFor = true }) {
                    Text(st.customer(customer)?.let { trf("Time without a customer goes to {0}", it.name) } ?: tr("Choose a customer for time without one…"))
                }
                entries.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(t.id in chosen, { if (it) chosen.add(t.id) else chosen.remove(t.id) })
                        Text("${fmtDate(t.date)} · ${t.task.ifBlank { tr("Work") }} · ${fmtMinutes(t.minutes)}" +
                            (st.customer(custOf(t))?.let { " · ${it.name}" } ?: ""), Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                var last: String? = null
                entries.filter { it.id in chosen }.groupBy { custOf(it).ifBlank { customer } }.filterKeys { it.isNotBlank() }.forEach { (cid, ts) ->
                    val d = st.newDoc(DocType.INVOICE, cid).copy(projectId = ts.map { it.projectId }.distinct().singleOrNull() ?: "")
                    st.saveDoc(d)
                    last = st.billTime(ts.map { it.id }, d).id
                }
                dismiss()
                last?.let { ctx.nav.go(Route.DocView(it)) }
            }, enabled = chosen.isNotEmpty()) { Text(tr("Create invoices")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
    if (pickFor) CustomerPicker(ctx, { pickFor = false }) { c -> customer = c.id; pickFor = false }
}

@Composable
fun TimeEditScreen(ctx: Ctx, id: String?) {
    val st = ctx.store
    val existing = id?.let { i -> st.times.firstOrNull { it.id == i } }
    var json by rememberSaveable { mutableStateOf(st.timeToJson(existing ?: TimeEntry(rate = st.defaultHourRate(), minutes = 60))) }
    val t = remember(json) { st.timeFromJson(json) }
    fun set(n: TimeEntry) { json = st.timeToJson(n) }
    var pickCustomer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var v by remember { mutableIntStateOf(0) }
    fun save() { st.saveTime(t); ctx.nav.back() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (existing == null) tr("Add time") else tr("Edit time"), fmtMinutes(t.minutes), onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        }) {
            Spacer(Modifier.height(8.dp))
            if (t.rate > 0) AnimatedMoney(t.amount, st.company.currency, MaterialTheme.typography.headlineMedium, Color.White)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Time")) {
                Field(tr("Task"), t.task, { set(t.copy(task = it)) })
                DateField(tr("Date"), t.date, { d -> d?.let { set(t.copy(date = it)) } })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    key(v) {
                        NumField(tr("Hours"), (t.minutes / 60).toDouble(), { set(t.copy(minutes = it.toInt() * 60 + t.minutes % 60)) }, Modifier.weight(1f))
                        NumField(tr("Minutes"), (t.minutes % 60).toDouble(), { set(t.copy(minutes = (t.minutes / 60) * 60 + it.toInt().coerceIn(0, 59))) }, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60, 120, 240, 480).forEach { m -> FilterChip(t.minutes == m, { set(t.copy(minutes = m)); v++ }, label = { Text(fmtMinutes(m)) }) }
                }
                NumField(tr("Hourly rate"), t.rate, { set(t.copy(rate = it)) }, Modifier.fillMaxWidth(), suffix = st.company.currency)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Billable"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(t.billable, { set(t.copy(billable = it)) })
                }
                Field(tr("Notes"), t.notes, { set(t.copy(notes = it)) }, singleLine = false)
            }
            SectionCard(tr("Belongs to")) {
                ProjectPicker(ctx, t.projectId) { set(t.copy(projectId = it, customerId = st.project(it)?.customerId?.ifBlank { null } ?: t.customerId)) }
                OutlinedButton(onClick = { pickCustomer = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Text(st.customer(t.customerId)?.name ?: tr("Customer (optional)"))
                }
                if (t.billedOn.isNotBlank()) st.doc(t.billedOn)?.let { d -> TextButton(onClick = { ctx.nav.go(Route.DocView(d.id)) }) { Text(trf("Billed on {0}", d.number)) } }
            }
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save")) }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text(tr("Delete"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (pickCustomer) CustomerPicker(ctx, { pickCustomer = false }) { c -> set(t.copy(customerId = c.id)); pickCustomer = false }
    if (confirmDelete) ConfirmDeleteDialog(ctx, tr("Delete this time entry?"), tr("This can't be undone."), { confirmDelete = false }) {
        existing?.let { st.deleteTime(it.id) }; ctx.nav.back()
    }
}
