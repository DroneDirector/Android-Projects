package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dronedirector.ledgerly.android.Images
import com.dronedirector.ledgerly.android.Platform
import com.dronedirector.ledgerly.core.Expense
import com.dronedirector.ledgerly.core.ReceiptParser
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.r2
import com.dronedirector.ledgerly.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// ======================= list =======================

private enum class Period(val label: String) { MONTH("This month"), LAST("Last month"), YEAR("This year"), ALL("All") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpensesScreen(ctx: Ctx) {
    val st = ctx.store
    val cur = st.company.currency
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var category by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var editCats by remember { mutableStateOf(false) }
    val now = LocalDate.now()

    fun inPeriod(day: Long): Boolean {
        val d = LocalDate.ofEpochDay(day)
        return when (period) {
            Period.MONTH -> d.year == now.year && d.month == now.month
            Period.LAST -> now.minusMonths(1).let { d.year == it.year && d.month == it.month }
            Period.YEAR -> d.year == now.year
            Period.ALL -> true
        }
    }

    val list = st.expenses.filter { inPeriod(it.date) }
        .filter { category.isBlank() || it.category == category }
        .filter { query.isBlank() || it.vendor.contains(query, true) || it.description.contains(query, true) || it.category.contains(query, true) }
        .sortedWith(compareByDescending<Expense> { it.date }.thenByDescending { it.created })
    val total = list.sumOf { it.amount }
    val tax = list.sumOf { it.taxAmount }
    val groups = list.groupBy { LocalDate.ofEpochDay(it.date).withDayOfMonth(1) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Expenses"), trf("{0} in {1}", list.size, tr(period.label).lowercase()), actions = {
                IconButton(onClick = { editCats = true }) { Icon(Icons.Filled.Settings, tr("Categories"), tint = Color.White) }
            }) {
                Spacer(Modifier.height(12.dp))
                Text(tr("SPENT"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
                else AnimatedMoney(total, cur, MaterialTheme.typography.headlineLarge, Color.White)
                Text(trf("incl. {0} {1} you can usually deduct", st.company.taxName, if (ctx.prefs.hideAmounts) "•••" else fmtMoney(tax, cur)),
                    color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Period.entries.forEach { p ->
                        val sel = p == period
                        Box(Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Color.White.copy(alpha = 0.14f))
                            .clickable { period = p }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            Text(tr(p.label), color = if (sel) Navy else Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            OutlinedTextField(
                query, { query = it }, placeholder = { Text(tr("Search supplier or description")) },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = category.isBlank(), onClick = { category = "" }, label = { Text(tr("All")) })
                st.expenses.map { it.category }.distinct().sorted().forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = if (category == c) "" else c }, label = { Text(tr(c)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal.copy(alpha = 0.18f)))
                }
            }
            if (list.isEmpty()) {
                EmptyState(Icons.Filled.ShoppingCart, tr("No expenses here"), tr("Add an expense or scan a receipt — the app reads the supplier, date and amounts for you."))
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 160.dp)) {
                    groups.forEach { (month, rows) ->
                        item(key = "h$month") {
                            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
                                Text("${month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${month.year}".uppercase(),
                                    style = MaterialTheme.typography.labelSmall, color = Teal, modifier = Modifier.weight(1f))
                                Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(rows.sumOf { it.amount }, cur),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        items(rows, key = { it.id }) { e -> Box(Modifier.animateItem()) { ExpenseRow(ctx, e) } }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(20.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FloatingActionButton(onClick = { ctx.nav.go(Route.ExpenseEdit(null, scan = true)) }, containerColor = Teal, contentColor = Color.White) {
                Icon(Icons.Filled.Star, tr("Scan receipt"))
            }
            ExtendedFloatingActionButton(
                onClick = { ctx.nav.go(Route.ExpenseEdit(null)) },
                icon = { Icon(Icons.Filled.Add, null) }, text = { Text(tr("New expense")) },
                containerColor = Navy, contentColor = Color.White,
            )
        }
    }
    if (editCats) CategoriesDialog(ctx) { editCats = false }
}

@Composable
private fun ExpenseRow(ctx: Ctx, e: Expense) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { ctx.nav.go(Route.ExpenseEdit(e.id)) },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(e.category, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e.vendor.ifBlank { e.description.ifBlank { e.category } }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${tr(e.category)} · ${fmtDate(e.date)}${if (e.receiptPaths.isNotEmpty()) " · 🧾" else ""}",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Text(if (ctx.prefs.hideAmounts) "•••" else "−" + fmtMoney(e.amount, e.currency), fontWeight = FontWeight.Bold, color = Rose)
        }
    }
}

@Composable
private fun CategoriesDialog(ctx: Ctx, dismiss: () -> Unit) {
    val st = ctx.store
    var cats by remember { mutableStateOf(st.company.expenseCategories) }
    var add by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Expense categories")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                cats.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(c, Modifier.weight(1f))
                        IconButton(onClick = { cats = cats - c }) { Icon(Icons.Filled.Close, tr("Remove")) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(tr("New category"), add, { add = it }, Modifier.weight(1f))
                    IconButton(onClick = { if (add.isNotBlank() && add.trim() !in cats) { cats = cats + add.trim(); add = "" } }) { Icon(Icons.Filled.Add, tr("Add")) }
                }
            }
        },
        confirmButton = { Button(onClick = { st.saveCompany(st.company.copy(expenseCategories = cats.ifEmpty { listOf(tr("Other")) })); dismiss() }) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}

// ======================= edit =======================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditScreen(ctx: Ctx, r: Route.ExpenseEdit) {
    val st = ctx.store
    val context = ctx.activity
    val existing = r.id?.let { id -> st.expenses.firstOrNull { it.id == id } }
    val saver = remember { Saver<Expense, String>(save = { st.expenseToJson(it) }, restore = { st.expenseFromJson(it) }) }
    var e by rememberSaveable(stateSaver = saver) {
        mutableStateOf(existing ?: Expense(currency = st.company.currency, category = st.company.expenseCategories.firstOrNull() ?: tr("Other")))
    }
    val thumbs = remember { mutableStateMapOf<String, Bitmap>() }
    var viewing by remember { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var autoScanDone by rememberSaveable { mutableStateOf(false) }
    // Bumped when the app fills the amount fields itself (receipt reading, tax buttons).
    var formVersion by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val capture = remember { File(context.cacheDir, "pdf/capture.jpg").apply { parentFile?.mkdirs() } }

    fun scan(name: String) {
        val f = st.receiptFile(name) ?: return
        reading = true; note = ""
        scope.launch {
            val text = withContext(Dispatchers.Default) { Images.readText(f.readBytes()) }
            val g = ReceiptParser.parse(text)
            var got = 0
            if (e.vendor.isBlank() && g.vendor != null) { e = e.copy(vendor = g.vendor); got++ }
            g.date?.let { e = e.copy(date = it); got++ }
            g.total?.let { t ->
                e = e.copy(amount = t, taxAmount = g.tax ?: r2(t * st.company.defaultTaxRate / (100 + st.company.defaultTaxRate))); got++
            }
            reading = false
            formVersion++
            note = if (got == 0) tr("Couldn't read this receipt — please fill in the details.") else tr("Read from the receipt — please check the values.")
        }
    }

    fun addPhoto(bytes: ByteArray, scanIt: Boolean) {
        scope.launch {
            val name = withContext(Dispatchers.IO) { st.importReceipt(Images.prepare(bytes)) }
            e = e.copy(receiptPaths = e.receiptPaths + name)
            if (scanIt || e.amount == 0.0) scan(name)
        }
    }

    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && capture.exists()) addPhoto(capture.readBytes(), true)
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) Platform.readBytes(context, uri)?.let { addPhoto(it, false) }
    }
    fun openCamera() = runCatching { takePhoto.launch(Platform.uriFor(context, capture)) }

    LaunchedEffect(Unit) { if (r.scan && !autoScanDone) { autoScanDone = true; openCamera() } }
    LaunchedEffect(e.receiptPaths) {
        e.receiptPaths.filter { it !in thumbs }.forEach { n ->
            withContext(Dispatchers.IO) { st.receiptFile(n)?.readBytes()?.let { Images.thumbnail(it) } }?.let { thumbs[n] = it }
        }
    }

    fun save() {
        if (e.amount <= 0.0) { err = tr("Enter the amount."); return }
        st.saveExpense(e.copy(vendor = e.vendor.trim()))
        st.cleanReceipts()
        ctx.nav.back()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (existing == null) tr("New expense") else tr("Edit expense"), e.vendor, onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        }) {
            Spacer(Modifier.height(8.dp))
            AnimatedMoney(e.amount, e.currency, MaterialTheme.typography.headlineMedium, Color.White)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Receipt")) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    e.receiptPaths.forEach { n ->
                        Box(Modifier.size(width = 96.dp, height = 128.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).clickable { viewing = n }) {
                            thumbs[n]?.let { Image(it.asImageBitmap(), tr("Receipt"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                                .clickable { e = e.copy(receiptPaths = e.receiptPaths - n) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, tr("Remove"), tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                if (e.receiptPaths.isNotEmpty()) Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { openCamera() }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(tr("Take photo")) }
                    OutlinedButton(onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text(tr("From gallery")) }
                }
                if (e.receiptPaths.isNotEmpty()) {
                    TextButton(onClick = { scan(e.receiptPaths.last()) }, enabled = !reading) {
                        if (reading) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Teal); Spacer(Modifier.width(8.dp)) }
                        Text(if (reading) tr("Reading receipt…") else tr("Read details from receipt"))
                    }
                }
                if (note.isNotBlank()) Text(note, color = Teal, fontWeight = FontWeight.SemiBold)
                Text(tr("Receipts are read on your phone — nothing is sent anywhere to do it."), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionCard(tr("Details")) {
                Field(tr("Supplier / shop"), e.vendor, { e = e.copy(vendor = it) })
                DateField(tr("Date"), e.date, { v -> v?.let { e = e.copy(date = it) } })
                Field(tr("What was it for? (optional)"), e.description, { e = e.copy(description = it) })
            }

            SectionCard(tr("Amount")) {
                key(formVersion) {
                    NumField(trf("Total paid (incl. {0})", st.company.taxName), e.amount, { e = e.copy(amount = it) }, Modifier.fillMaxWidth(), suffix = e.currency)
                }
                Text("${st.company.taxName} included", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                val rate = st.company.defaultTaxRate
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = e.taxAmount > 0 && e.taxAmount == r2(e.amount * rate / (100 + rate)),
                        onClick = { e = e.copy(taxAmount = r2(e.amount * rate / (100 + rate))); formVersion++ }, label = { Text("${com.dronedirector.ledgerly.core.fmtQty(rate)}%") })
                    FilterChip(selected = e.taxAmount > 0 && e.taxAmount == r2(e.amount * 12.5 / 112.5),
                        onClick = { e = e.copy(taxAmount = r2(e.amount * 12.5 / 112.5)); formVersion++ }, label = { Text("12.5%") })
                    FilterChip(selected = e.taxAmount == 0.0, onClick = { e = e.copy(taxAmount = 0.0); formVersion++ }, label = { Text(trf("No {0}", st.company.taxName)) })
                }
                key(formVersion) {
                    NumField("${st.company.taxName} amount", e.taxAmount, { e = e.copy(taxAmount = it.coerceAtMost(e.amount)) }, Modifier.fillMaxWidth(), suffix = e.currency)
                }
                Text(trf("Net: {0}", fmtMoney(e.net, e.currency)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            SectionCard(tr("Category")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (st.company.expenseCategories + listOf(e.category)).distinct().forEach { c ->
                        FilterChip(selected = e.category == c, onClick = { e = e.copy(category = c) }, label = { Text(tr(c)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Teal.copy(alpha = 0.18f)))
                    }
                }
            }

            SectionCard(tr("Paid with")) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(tr("Card"), tr("Bank transfer"), tr("Cash"), "MobilePay", "PayPal", tr("Invoice"), tr("Other")).forEach { m ->
                        FilterChip(selected = e.method == m, onClick = { e = e.copy(method = m) }, label = { Text(m) })
                    }
                }
                Field(tr("Notes (optional)"), e.notes, { e = e.copy(notes = it) }, singleLine = false)
            }

            if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp).navigationBarsPadding(), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(tr("Save expense")) }
            if (existing != null) TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text(tr("Delete expense"), color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    viewing?.let { n ->
        var big by remember(n) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(n) { big = withContext(Dispatchers.IO) { st.receiptFile(n)?.readBytes()?.let { Images.thumbnail(it, 1600) } } }
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { viewing = null }, contentAlignment = Alignment.Center) {
                big?.let { Image(it.asImageBitmap(), tr("Receipt"), Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    ?: CircularProgressIndicator(color = Teal)
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("Delete this expense?")) },
        text = { Text(tr("The expense and its receipt photos will be removed. This can't be undone.")) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; existing?.let { st.deleteExpense(it.id) }; ctx.nav.back() }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(tr("Cancel")) } },
    )
}
