package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Frequency
import com.dronedirector.ledgerly.core.LineItem
import com.dronedirector.ledgerly.core.Product
import com.dronedirector.ledgerly.core.Recurring
import com.dronedirector.ledgerly.core.TemplateId
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.fmtQty
import com.dronedirector.ledgerly.core.today

// ======================= recurring list (inside Sales) =======================

@Composable
fun RecurringList(ctx: Ctx) {
    val st = ctx.store
    val list = st.recurring.sortedWith(compareByDescending<Recurring> { it.active }.thenBy { it.nextDate })
    if (list.isEmpty()) {
        EmptyState(Icons.Filled.DateRange, tr("No recurring invoices"), tr("Bill regular customers automatically — every week, month, quarter or year. You can also open any invoice and choose “Make recurring”."))
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp)) {
        items(list, key = { it.id }) { r ->
            val c = st.customer(r.customerId)
            Card(
                Modifier.animateItem().fillMaxWidth().padding(vertical = 5.dp).clickable { ctx.nav.go(Route.RecurringEdit(r.id)) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(c?.name ?: "?")
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c?.name ?: tr("No customer"), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (r.active) trf("{0} · next {1}", tr(r.frequency.label), fmtDate(r.nextDate)) else tr("Paused"),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(r.net, st.company.currency), fontWeight = FontWeight.Bold)
                        Text("excl. ${st.company.taxName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ======================= recurring editor =======================

@Composable
fun RecurringEditScreen(ctx: Ctx, id: String?) {
    val st = ctx.store
    val co = st.company
    val existing = id?.let { i -> st.recurring.firstOrNull { it.id == i } }
    val saver = remember { Saver<Recurring, String>(save = { st.recurringToJson(it) }, restore = { st.recurringFromJson(it) }) }
    var r by rememberSaveable(stateSaver = saver) {
        mutableStateOf(existing ?: Recurring(paymentTermsDays = co.paymentTermsDays, template = co.template, notes = co.defaultNotes, terms = co.defaultTerms))
    }
    var pickCustomer by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<LineItem?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val customer = st.customer(r.customerId)

    fun save(back: Boolean = true): Boolean {
        if (r.customerId.isBlank()) { err = tr("Choose a customer."); return false }
        if (r.items.isEmpty()) { err = tr("Add at least one item."); return false }
        st.saveRecurring(r)
        if (back) ctx.nav.back()
        return true
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (existing == null) tr("New recurring invoice") else tr("Recurring invoice"), tr(r.frequency.label), onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        }) {
            Spacer(Modifier.height(8.dp))
            AnimatedMoney(r.net, co.currency, MaterialTheme.typography.headlineMedium, Color.White)
            Text(trf("each time, excl. {0}", co.taxName), color = Color.White.copy(alpha = 0.75f))
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            SectionCard(tr("Customer")) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { pickCustomer = true }
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (customer != null) {
                        Avatar(customer.name); Spacer(Modifier.width(12.dp))
                        Text(customer.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(tr("Change"), color = Teal)
                    } else {
                        Icon(Icons.Filled.Person, null, tint = Teal); Spacer(Modifier.width(12.dp))
                        Text(tr("Choose customer"), color = Teal, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            SectionCard(tr("Schedule")) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Frequency.entries.forEach { f -> FilterChip(selected = r.frequency == f, onClick = { r = r.copy(frequency = f) }, label = { Text(tr(f.label)) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DateField(tr("Next invoice"), r.nextDate, { v -> v?.let { r = r.copy(nextDate = it) } }, Modifier.weight(1f))
                    DateField(tr("End (optional)"), r.endDate, { r = r.copy(endDate = it) }, Modifier.weight(1f), clearable = true)
                }
                Text(tr("Payment terms"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 7, 14, 30, 60).forEach { n ->
                        FilterChip(selected = r.paymentTermsDays == n, onClick = { r = r.copy(paymentTermsDays = n) }, label = { Text(if (n == 0) tr("On receipt") else "$n days") })
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Mark new invoices as sent"), style = MaterialTheme.typography.titleMedium)
                        Text(if (r.markSent) tr("Ready to e-mail — you'll get a notification") else tr("Created as drafts for you to check first"),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(r.markSent, { r = r.copy(markSent = it) })
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Active"), style = MaterialTheme.typography.titleMedium)
                        Text(if (r.active) tr("Invoices are created on schedule") else tr("Paused — nothing is created"),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(r.active, { r = r.copy(active = it) })
                }
                Text(tr("Invoices are created when Ledgerly opens on or after the date (it catches up if it wasn't opened)."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                if (r.generatedCount > 0) Text(trf("{0} invoices created so far.", r.generatedCount), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionCard(tr("Items"), trailing = { Text("${r.items.size}", color = MaterialTheme.colorScheme.onSurfaceVariant) }) {
                r.items.forEach { li ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { editItem = li }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(li.description, fontWeight = FontWeight.SemiBold)
                            Text("${fmtQty(li.qty)}${if (li.unit.isNotBlank()) " ${li.unit}" else ""} × ${fmtNum(li.unitPrice)} · ${co.taxName} ${fmtQty(li.taxRate)}%",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(fmtNum(li.net), fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(onClick = { editItem = LineItem(taxRate = co.defaultTaxRate) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add item"))
                }
                key(r.id) {
                    NumField(tr("Discount on everything"), r.discountPct, { r = r.copy(discountPct = it.coerceIn(0.0, 100.0)) }, Modifier.fillMaxWidth(), suffix = "%")
                }
            }

            SectionCard(tr("Notes & template")) {
                Field(tr("Notes"), r.notes, { r = r.copy(notes = it) }, singleLine = false)
                Field(tr("Terms & conditions"), r.terms, { r = r.copy(terms = it) }, singleLine = false)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TemplateId.entries.forEach { t ->
                        FilterChip(selected = r.template.ifBlank { co.template } == t.name, onClick = { r = r.copy(template = t.name) }, label = { Text(tr(t.label)) })
                    }
                }
            }

            if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
            Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    r = r.copy(nextDate = today(), active = true)
                    if (save(back = false)) {
                        val made = st.runRecurring()
                        r = st.recurring.firstOrNull { it.id == r.id } ?: r
                        msg = if (made.isNotEmpty()) trf("Invoice {0} created ✓", made.last().number) else tr("Nothing to create")
                    }
                }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(tr("Create one now")) }
                Button(onClick = { save() }, Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save")) }
            }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text(tr("Delete schedule"), color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (pickCustomer) CustomerPicker(ctx, { pickCustomer = false }) { c -> r = r.copy(customerId = c.id); pickCustomer = false; err = "" }
    editItem?.let { item ->
        ItemDialog(item, co.taxName, { editItem = null },
            onDelete = { r = r.copy(items = r.items.filterNot { it.id == item.id }); editItem = null },
            products = st.products, onSaveProduct = { st.saveProduct(it) },
        ) { saved ->
            r = r.copy(items = if (r.items.any { it.id == saved.id }) r.items.map { if (it.id == saved.id) saved else it } else r.items + saved)
            if (r.name.isBlank()) r = r.copy(name = saved.description)
            editItem = null; err = ""
        }
    }
    if (confirmDelete) ConfirmDeleteDialog(ctx, tr("Delete this schedule?"),
        tr("No more invoices will be created. Invoices it already made are kept."),
        { confirmDelete = false }) { existing?.let { st.deleteRecurring(it.id) }; ctx.nav.back() }
}

// ======================= products & services =======================

@Composable
fun ProductsScreen(ctx: Ctx) {
    val st = ctx.store
    var q by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<Product?>(null) }
    var deletingProduct by remember { mutableStateOf<Product?>(null) }
    LaunchedEffect(Unit) {
        // Opened from the "Item" shortcut on Home: start a new item straight away.
        if (OpenNewItem.pending) { OpenNewItem.pending = false; editing = Product(taxRate = st.company.defaultTaxRate) }
    }
    val list = st.products.filter { q.isBlank() || it.name.contains(q, true) || it.sku.contains(q, true) || it.details.contains(q, true) }
        .sortedBy { it.name.lowercase() }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Products & services"), "${st.products.size} saved", onBack = { ctx.nav.back() })
            OutlinedTextField(
                q, { q = it }, placeholder = { Text(tr("Search")) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            if (list.isEmpty()) EmptyState(Icons.Filled.ShoppingCart, tr("Nothing saved yet"),
                tr("Save the things you sell with their price and tax, then add them to any invoice or quote with one tap."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                items(list, key = { it.id }) { p ->
                    Card(
                        Modifier.animateItem().fillMaxWidth().padding(vertical = 4.dp).clickable { editing = p }, shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Teal.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.ShoppingCart, null, tint = Teal)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(p.sku, p.details).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "${st.company.taxName} ${fmtQty(p.taxRate)}%" },
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(fmtNum(p.price) + if (p.unit.isNotBlank()) " / ${p.unit}" else "", fontWeight = FontWeight.Bold)
                                if (p.trackStock) {
                                    val n = st.stockOf(p)
                                    Text(trf("{0} in stock", fmtQty(n)), style = MaterialTheme.typography.labelSmall,
                                        color = if (n <= p.lowStockAt) Rose else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = Product(taxRate = st.company.defaultTaxRate) },
            icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New product or service")) },
            containerColor = Navy, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
    editing?.let { p0 ->
        var p by remember(p0.id) { mutableStateOf(p0) }
        var v by remember(p0.id) { mutableIntStateOf(0) }
        val isNew = st.products.none { it.id == p0.id }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) tr("New product or service") else tr("Edit")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Field(tr("Name"), p.name, { p = p.copy(name = it) })
                    Field(tr("Details (optional)"), p.details, { p = p.copy(details = it) }, singleLine = false)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField(tr("Price (excl. tax)"), p.price, { p = p.copy(price = it) }, Modifier.weight(1f))
                        Field(tr("Unit"), p.unit, { p = p.copy(unit = it) }, Modifier.weight(0.6f))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.0, 12.5, 25.0).forEach { rate ->
                            FilterChip(selected = p.taxRate == rate, onClick = { p = p.copy(taxRate = rate); v++ }, label = { Text("${st.company.taxName} ${fmtQty(rate)}%") })
                        }
                    }
                    key(v) { NumField(tr("Tax rate"), p.taxRate, { p = p.copy(taxRate = it) }, Modifier.fillMaxWidth(), suffix = "%") }
                    Field(tr("Item no. / SKU (optional)"), p.sku, { p = p.copy(sku = it) })
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text(tr("Keep track of stock"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        androidx.compose.material3.Switch(p.trackStock, { p = p.copy(trackStock = it) })
                    }
                    if (p.trackStock) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumField(tr("Opening stock"), p.openingStock, { p = p.copy(openingStock = it) }, Modifier.weight(1f))
                            NumField(tr("Warn at"), p.lowStockAt, { p = p.copy(lowStockAt = it) }, Modifier.weight(1f))
                        }
                        if (!isNew) {
                            Text(trf("In stock now: {0}", fmtQty(st.stockOf(p))), fontWeight = FontWeight.SemiBold)
                            var adj by remember(p0.id) { mutableStateOf(0.0) }
                            var note by remember(p0.id) { mutableStateOf("") }
                            var av by remember(p0.id) { mutableIntStateOf(0) }
                            key(av) { NumField(tr("Adjust stock (+ received, − used/broken)"), adj, { adj = it }, Modifier.fillMaxWidth()) }
                            Field(tr("Note (optional)"), note, { note = it })
                            TextButton(onClick = {
                                if (adj != 0.0) {
                                    p = p.copy(adjustments = p.adjustments + com.dronedirector.ledgerly.core.StockAdjustment(qty = adj, note = note))
                                    adj = 0.0; note = ""; av++
                                }
                            }) { Text(tr("Add adjustment")) }
                            p.adjustments.takeLast(5).reversed().forEach { a ->
                                Text("${com.dronedirector.ledgerly.core.fmtDate(a.date)} · ${if (a.qty > 0) "+" else ""}${fmtQty(a.qty)}${if (a.note.isNotBlank()) " · ${a.note}" else ""}",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { if (p.name.isNotBlank()) { st.saveProduct(p); editing = null } }) { Text(tr("Save")) } },
            dismissButton = {
                Row {
                    if (!isNew) TextButton(onClick = { deletingProduct = p }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { editing = null }) { Text(tr("Cancel")) }
                }
            },
        )
    }
    deletingProduct?.let { p ->
        ConfirmDeleteDialog(ctx, trf("Delete {0}?", p.name), tr("It's removed from your saved products. Documents that already use it keep their lines."),
            { deletingProduct = null }) { st.deleteProduct(p.id); editing = null }
    }
}

/** Set by the Home "Item" shortcut so the Items screen opens with a new item. */
object OpenNewItem { var pending = false }
