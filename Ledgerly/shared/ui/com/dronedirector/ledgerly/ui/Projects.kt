package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Project
import com.dronedirector.ledgerly.core.ProjectStatus
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

// ======================= list =======================

@Composable
fun ProjectsScreen(ctx: Ctx) {
    val st = ctx.store
    var showDone by rememberSaveable { mutableStateOf(false) }
    val list = st.projects.filter { (it.status == ProjectStatus.DONE) == showDone }.sortedByDescending { it.startDate }
    val cur = st.company.currency
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Projects"), trf("{0} active", st.projects.count { it.status == ProjectStatus.ACTIVE }), onBack = { ctx.nav.back() }) {
                Spacer(Modifier.height(12.dp))
                HeaderChips(listOf(tr("Active") to false, tr("Finished") to true), showDone) { showDone = it }
            }
            if (list.isEmpty()) {
                EmptyState(Icons.Filled.Build, if (showDone) tr("No finished projects") else tr("No projects yet"),
                    tr("A project groups quotes, invoices, expenses and trips for one job, so you can see what it earned."))
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp)) {
                    items(list, key = { it.id }) { p ->
                        val s = st.projectSummary(p.id)
                        Card(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable { ctx.nav.go(Route.ProjectView(p.id)) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Avatar(p.name, 40.dp); Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name.ifBlank { tr("Untitled project") }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(listOfNotNull(st.customer(p.customerId)?.name, fmtDate(p.startDate)).joinToString(" · "),
                                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(s.profit, cur), fontWeight = FontWeight.Bold, color = if (s.profit >= 0) Green else Rose)
                                        Text(tr("profit"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (p.budget > 0) {
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(progress = { (s.invoiced / p.budget).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = Teal)
                                    Text(trf("{0} of {1} budget invoiced", fmtMoney(s.invoiced, cur), fmtMoney(p.budget, cur)),
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.ProjectEdit(null)) }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New project")) },
            containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

/** White pill chips inside a gradient header. */
@Composable
fun <T> HeaderChips(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, v) ->
            val sel = v == selected
            Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.White.copy(alpha = 0.14f))
                .clickable { onSelect(v) }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(label, color = if (sel) Navy else Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ======================= view =======================

@Composable
fun ProjectViewScreen(ctx: Ctx, id: String) {
    val st = ctx.store
    val p = st.project(id) ?: run { Box(Modifier.fillMaxSize()); return }
    val s = st.projectSummary(p.id)
    val cur = st.company.currency
    val hide = ctx.prefs.hideAmounts
    fun m(v: Double) = if (hide) "•••" else fmtMoney(v, cur)
    val docs = st.docs.filter { it.projectId == p.id }.sortedByDescending { it.issueDate }
    val exps = st.expenses.filter { it.projectId == p.id }.sortedByDescending { it.date }
    val trips = st.trips.filter { it.projectId == p.id }.sortedByDescending { it.date }
    var addMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(p.name.ifBlank { tr("Untitled project") }, st.customer(p.customerId)?.name ?: "", onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { ctx.nav.go(Route.ProjectEdit(p.id)) }) { Icon(Icons.Filled.Edit, tr("Edit"), tint = Color.White) }
        }) {
            Spacer(Modifier.height(10.dp))
            Text(tr("PROFIT SO FAR"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            if (hide) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            else AnimatedMoney(s.profit, cur, MaterialTheme.typography.headlineLarge, Color.White)
            Text(tr(p.status.label), color = Color.White.copy(alpha = 0.8f))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Overview")) {
                SumLine(tr("Quoted"), m(s.quoted))
                SumLine(tr("Invoiced (excl. tax)"), m(s.invoiced))
                SumLine(tr("Received"), m(s.paid))
                SumLine(tr("Expenses (excl. tax)"), "−" + m(s.expenses))
                SumLine(tr("Mileage"), "−" + m(s.mileage))
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                SumLine(tr("Profit"), m(s.profit), bold = true)
                if (p.budget > 0) SumLine(tr("Budget left"), m(p.budget - s.invoiced))
            }
            Box {
                Button(onClick = { addMenu = true }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text(tr("Add to project")) }
                DropdownMenu(addMenu, { addMenu = false }) {
                    listOf(DocType.QUOTE, DocType.INVOICE, DocType.PROPOSAL).forEach { t ->
                        DropdownMenuItem(text = { Text(trf("New {0}", t.label.lowercase())) }, onClick = {
                            addMenu = false
                            val d = st.newDoc(t, p.customerId).copy(projectId = p.id)
                            st.saveDoc(d); ctx.nav.go(Route.DocEdit(d.id, t))
                        })
                    }
                    DropdownMenuItem(text = { Text(tr("New expense")) }, onClick = { addMenu = false; ctx.nav.go(Route.ExpenseEdit(null, project = p.id)) })
                    DropdownMenuItem(text = { Text(tr("New trip")) }, onClick = { addMenu = false; ctx.nav.go(Route.TripEdit(null, project = p.id)) })
                }
            }
            if (docs.isNotEmpty()) SectionCard(tr("Documents")) { docs.forEach { DocRow(ctx, it) } }
            if (exps.isNotEmpty()) SectionCard(tr("Expenses")) {
                exps.forEach { e ->
                    Row(Modifier.fillMaxWidth().clickable { ctx.nav.go(Route.ExpenseEdit(e.id)) }.padding(vertical = 8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(e.vendor.ifBlank { e.description.ifBlank { tr(e.category) } }, fontWeight = FontWeight.SemiBold)
                            Text("${tr(e.category)} · ${fmtDate(e.date)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(if (hide) "•••" else fmtMoney(e.amount, e.currency), color = Rose)
                    }
                }
            }
            if (trips.isNotEmpty()) SectionCard(tr("Trips")) { trips.forEach { TripRow(ctx, it) } }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SumLine(k: String, v: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, Modifier.weight(1f), color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(v, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

// ======================= edit =======================

@Composable
fun ProjectEditScreen(ctx: Ctx, id: String?) {
    val st = ctx.store
    val existing = id?.let { st.project(it) }
    var json by rememberSaveable { mutableStateOf(st.projectToJson(existing ?: Project())) }
    val p = remember(json) { st.projectFromJson(json) }
    fun set(np: Project) { json = st.projectToJson(np) }
    var pickCustomer by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    fun save() {
        if (p.name.isBlank()) { err = tr("Give the project a name."); return }
        st.saveProject(p.copy(name = p.name.trim()))
        if (existing == null) ctx.nav.replace(Route.ProjectView(p.id)) else ctx.nav.back()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (existing == null) tr("New project") else tr("Edit project"), p.name, onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Project")) {
                Field(tr("Name"), p.name, { set(p.copy(name = it)) })
                val c = st.customer(p.customerId)
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).clickable { pickCustomer = true }
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(c?.name ?: tr("Customer (optional)"), Modifier.weight(1f), color = if (c == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    if (c != null) TextButton(onClick = { set(p.copy(customerId = "")) }) { Text(tr("Clear")) } else Text(tr("Choose"), color = Teal)
                }
                DateField(tr("Start date"), p.startDate, { v -> v?.let { set(p.copy(startDate = it)) } })
                NumField(tr("Budget (optional, excl. tax)"), p.budget, { set(p.copy(budget = it)) }, Modifier.fillMaxWidth(), suffix = st.company.currency)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProjectStatus.entries.forEach { s -> FilterChip(selected = p.status == s, onClick = { set(p.copy(status = s)) }, label = { Text(tr(s.label)) }) }
                }
                Field(tr("Notes"), p.notes, { set(p.copy(notes = it)) }, singleLine = false, minLines = 2)
            }
            if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save project")) }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text(tr("Delete project"), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (pickCustomer) CustomerPicker(ctx, { pickCustomer = false }) { c -> set(p.copy(customerId = c.id)); pickCustomer = false }
    if (confirmDelete) ConfirmDeleteDialog(ctx, tr("Delete this project?"),
        tr("Its documents, expenses and trips are kept — they just won't belong to a project any more."),
        { confirmDelete = false }) { existing?.let { st.deleteProject(it.id) }; ctx.nav.tab(Route.Home); ctx.nav.go(Route.Projects) }
}

/** "Project" selector used in the document, expense and trip editors. */
@Composable
fun ProjectPicker(ctx: Ctx, projectId: String, onChange: (String) -> Unit) {
    val st = ctx.store
    var open by remember { mutableStateOf(false) }
    val p = st.project(projectId)
    Box {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).clickable { open = true }
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Build, null, tint = Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(10.dp))
            Text(p?.name ?: tr("No project"), Modifier.weight(1f), color = if (p == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            Text(tr("Change"), color = Teal)
        }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text(tr("No project")) }, onClick = { open = false; onChange("") })
            st.projects.filter { it.status == ProjectStatus.ACTIVE || it.id == projectId }.sortedBy { it.name.lowercase() }.forEach { pr ->
                DropdownMenuItem(text = { Text(pr.name) }, onClick = { open = false; onChange(pr.id) })
            }
            DropdownMenuItem(text = { Text(tr("New project…"), color = Teal) }, onClick = { open = false; ctx.nav.go(Route.ProjectEdit(null)) })
        }
    }
}

/** Currencies offered in pickers (any 3-letter code can also be typed). */
val Currencies = listOf("DKK", "EUR", "ISK", "NOK", "SEK", "GBP", "USD", "CHF", "PLN", "CAD", "AUD", "JPY")
