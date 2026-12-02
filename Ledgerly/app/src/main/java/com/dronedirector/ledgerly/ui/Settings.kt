package com.dronedirector.ledgerly.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.android.InvoicePdf
import com.dronedirector.ledgerly.android.Platform
import com.dronedirector.ledgerly.android.Updater
import com.dronedirector.ledgerly.core.Accents
import com.dronedirector.ledgerly.core.Backup
import com.dronedirector.ledgerly.core.Company
import com.dronedirector.ledgerly.core.CsvExport
import com.dronedirector.ledgerly.core.Customer
import com.dronedirector.ledgerly.core.Doc
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.LineItem
import com.dronedirector.ledgerly.core.Payment
import com.dronedirector.ledgerly.core.TemplateId
import com.dronedirector.ledgerly.core.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

// ======================= main settings list =======================

@Composable
fun SettingsScreen(ctx: Ctx) {
    val acct = ctx.vault.account()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Settings", acct?.email ?: "") {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(acct?.name ?: "?", 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(acct?.name ?: "", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (acct?.cloud == true) "Ledgerly Cloud · ${ctx.vault.syncStatus.ifBlank { "on" }}" else "Stored on this phone only",
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard("Business") {
                NavRow(Icons.Filled.Home, "Company profile", "Name, address, logo, bank details") { ctx.nav.go(Route.Company) }
                NavRow(Icons.AutoMirrored.Filled.List, "Invoices & quotes", "Numbering, tax, payment terms, reminders, e-mail text") { ctx.nav.go(Route.InvoiceSettings) }
                NavRow(Icons.Filled.Create, "Templates & branding", "Invoice design and accent colour") { ctx.nav.go(Route.Templates) }
                NavRow(Icons.Filled.Star, "Products & services", "${ctx.store.products.size} saved — add to invoices with one tap") { ctx.nav.go(Route.Products) }
            }
            SectionCard("Data") {
                NavRow(Icons.Filled.Share, "Backup, restore & export", "Backup files to Google Drive, OneDrive, Dropbox…") { ctx.nav.go(Route.Backup) }
            }
            SectionCard("Account & security") {
                NavRow(Icons.Filled.AccountCircle, "Account & cloud", if (acct?.cloud == true) "Ledgerly Cloud is on" else "Ledgerly Cloud is off") { ctx.nav.go(Route.Account) }
                NavRow(Icons.Filled.Lock, "Security & privacy", "Two-step, password recovery, app lock, privacy") { ctx.nav.go(Route.Security) }
            }
            SectionCard("App") {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Automatic", "light" to "Light", "dark" to "Dark").forEach { (k, l) ->
                        FilterChip(selected = ctx.prefs.theme == k, onClick = { ctx.prefs.putTheme(k) }, label = { Text(l) })
                    }
                }
                HorizontalDivider()
                NavRow(Icons.Filled.Refresh, "Updates", if (ctx.update != null) "New version available" else "Version ${Updater.currentVersionName(ctx.activity)}") { ctx.nav.go(Route.Updates) }
            }
            OutlinedButton(onClick = ctx.signOut, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, null); Spacer(Modifier.width(8.dp)); Text("Sign out")
            }
            Text(
                "Ledgerly ${Updater.currentVersionName(ctx.activity)} · by Azurafiles",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Teal.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Teal, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

/** Shared "edit a copy, then save" pattern for the Company object. */
@Composable
private fun CompanyEditor(ctx: Ctx, title: String, body: @Composable (Company, (Company) -> Unit) -> Unit) {
    val saver = remember { Saver<Company, String>(save = { ctx.store.companyToJson(it) }, restore = { ctx.store.companyFromJson(it) }) }
    var c by rememberSaveable(stateSaver = saver) { mutableStateOf(ctx.store.company) }
    fun save() { ctx.store.saveCompany(c.copy(logoPath = ctx.store.company.logoPath)); ctx.nav.back() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(title, "", onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, "Save", tint = Color.White) }
        })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            body(c) { c = it }
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ======================= company =======================

@Composable
fun CompanyScreen(ctx: Ctx) {
    val context = ctx.activity
    var logo by remember { mutableStateOf<Bitmap?>(null) }
    var logoVersion by remember { mutableStateOf(0) }
    LaunchedEffect(logoVersion, ctx.store.company.logoPath) {
        logo = withContext(Dispatchers.IO) { ctx.store.logoFile()?.let { BitmapFactory.decodeFile(it.absolutePath) } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Platform.readBytes(context, uri)?.let { ctx.store.importLogo(it); logoVersion++ }
    }
    CompanyEditor(ctx, "Company profile") { c, set ->
        SectionCard("Logo") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(width = 140.dp, height = 70.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    logo?.let { Image(it.asImageBitmap(), "Logo", Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) }
                        ?: Text("No logo", color = Color.Gray)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Button(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        colors = ButtonDefaults.buttonColors(containerColor = Navy), shape = RoundedCornerShape(12.dp)) { Text(if (logo == null) "Upload logo" else "Change") }
                    if (logo != null) TextButton(onClick = { ctx.store.removeLogo(); logoVersion++ }) { Text("Remove") }
                }
            }
            Text("Tip: a PNG with a transparent or white background prints best.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard("Company") {
            Field("Company name", c.name, { set(c.copy(name = it)) })
            Field("Address", c.address, { set(c.copy(address = it)) }, singleLine = false, minLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Tax ID label", c.taxIdLabel, { set(c.copy(taxIdLabel = it)) }, Modifier.weight(0.4f))
                Field("Tax ID number", c.taxId, { set(c.copy(taxId = it)) }, Modifier.weight(0.6f))
            }
            Field("Company reg. no. (optional)", c.regNo, { set(c.copy(regNo = it)) })
        }
        SectionCard("Contact") {
            Field("E-mail", c.email, { set(c.copy(email = it.trim())) }, keyboard = KeyboardType.Email)
            Field("Phone", c.phone, { set(c.copy(phone = it)) }, keyboard = KeyboardType.Phone)
            Field("Website", c.website, { set(c.copy(website = it.trim())) }, keyboard = KeyboardType.Uri)
        }
        SectionCard("Bank details (printed on invoices)") {
            Field("Bank name", c.bankName, { set(c.copy(bankName = it)) })
            Field("Reg. & account no.", c.accountNo, { set(c.copy(accountNo = it)) })
            Field("IBAN", c.iban, { set(c.copy(iban = it.uppercase())) })
            Field("SWIFT / BIC", c.swift, { set(c.copy(swift = it.uppercase())) })
        }
    }
}

// ======================= invoice settings =======================

@Composable
fun InvoiceSettingsScreen(ctx: Ctx) {
    CompanyEditor(ctx, "Invoices & quotes") { c, set ->
        SectionCard("Currency & tax") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Currency", c.currency, { set(c.copy(currency = it.uppercase().take(4))) }, Modifier.weight(1f))
                Field("Tax name", c.taxName, { set(c.copy(taxName = it)) }, Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("DKK", "EUR", "ISK", "NOK", "SEK", "GBP", "USD").forEach { k ->
                    FilterChip(selected = c.currency == k, onClick = { set(c.copy(currency = k)) }, label = { Text(k) })
                }
            }
            NumField("Default tax rate", c.defaultTaxRate, { set(c.copy(defaultTaxRate = it)) }, Modifier.fillMaxWidth(), suffix = "%")
        }
        SectionCard("Numbering") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Invoice prefix", c.invoicePrefix, { set(c.copy(invoicePrefix = it)) }, Modifier.weight(1f))
                Field("Next no.", c.nextInvoiceNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextInvoiceNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Quote prefix", c.quotePrefix, { set(c.copy(quotePrefix = it)) }, Modifier.weight(1f))
                Field("Next no.", c.nextQuoteNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextQuoteNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Proposal prefix", c.proposalPrefix, { set(c.copy(proposalPrefix = it)) }, Modifier.weight(1f))
                Field("Next no.", c.nextProposalNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextProposalNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Credit note prefix", c.creditPrefix, { set(c.copy(creditPrefix = it)) }, Modifier.weight(1f))
                Field("Next no.", c.nextCreditNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextCreditNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
        }
        SectionCard("Terms") {
            Field("Payment terms (days)", c.paymentTermsDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(paymentTermsDays = it)) } }, keyboard = KeyboardType.Number)
            Field("Quotes valid for (days)", c.quoteValidDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(quoteValidDays = it)) } }, keyboard = KeyboardType.Number)
            SwitchRow("Show delivery date field", "For invoices that need a date of supply", c.showDeliveryDate) { set(c.copy(showDeliveryDate = it)) }
            Field("Default notes", c.defaultNotes, { set(c.copy(defaultNotes = it)) }, singleLine = false, minLines = 2)
            Field("Default terms & conditions", c.defaultTerms, { set(c.copy(defaultTerms = it)) }, singleLine = false, minLines = 3)
        }
        PaymentRemindersCard(ctx)
        SectionCard("Reminder e-mail") {
            Field("Subject", c.reminderSubject, { set(c.copy(reminderSubject = it)) })
            Field("Message", c.reminderBody, { set(c.copy(reminderBody = it)) }, singleLine = false, minLines = 5)
        }
        SectionCard("E-mail text") {
            Field("Subject", c.emailSubject, { set(c.copy(emailSubject = it)) })
            Field("Message", c.emailBody, { set(c.copy(emailBody = it)) }, singleLine = false, minLines = 5)
            Text("Placeholders: {type} {number} {customer} {company} {total} {balance} {due} {date}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ======================= templates =======================

private fun sampleDoc(c: Company, t: TemplateId) = Doc(
    number = c.invoicePrefix + c.nextInvoiceNo, customerId = "sample", template = t.name, currency = c.currency,
    issueDate = today(), dueDate = today() + c.paymentTermsDays, status = DocStatus.SENT,
    items = listOf(
        LineItem(description = "Aerial photography — full day", details = "Drone shoot incl. editing", qty = 1.0, unit = "day", unitPrice = 6500.0, taxRate = c.defaultTaxRate),
        LineItem(description = "3D scan & model", qty = 2.0, unit = "pcs", unitPrice = 2400.0, taxRate = c.defaultTaxRate),
        LineItem(description = "Travel", qty = 120.0, unit = "km", unitPrice = 3.5, taxRate = 0.0),
    ),
    notes = c.defaultNotes, payments = listOf(Payment(amount = 0.0)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(ctx: Ctx) {
    val st = ctx.store
    val context = ctx.activity
    val previews = remember { mutableStateOf<Map<TemplateId, Bitmap>>(emptyMap()) }
    val sampleCustomer = Customer(id = "sample", name = "Sample Customer Ltd.", contact = "Anna Hansen", address = "Harbour Street 1\n100 Tórshavn", email = "anna@example.com")
    LaunchedEffect(st.company) {
        TemplateId.entries.forEach { t ->
            val bmp = withContext(Dispatchers.IO) {
                val f = InvoicePdf.write(context, sampleDoc(st.company, t).copy(number = "preview-${t.name}"), st.company, sampleCustomer, st.logoFile())
                InvoicePdf.preview(f, 700)
            }
            if (bmp != null) previews.value = previews.value + (t to bmp)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Templates & branding", "All designs print on white to save ink", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard("Accent colour") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Accents.forEach { a ->
                        val sel = st.company.accent == a.argb
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color(a.argb))
                                    .border(if (sel) 3.dp else 0.dp, Teal, CircleShape).clickable { st.saveCompany(st.company.copy(accent = a.argb)) },
                                contentAlignment = Alignment.Center,
                            ) { if (sel) Icon(Icons.Filled.Check, null, tint = Color.White) }
                            Text(a.name, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 4) {
                TemplateId.entries.forEach { t ->
                    val sel = st.company.template == t.name
                    Column(Modifier.weight(1f).widthIn(min = 150.dp).clip(RoundedCornerShape(16.dp))
                        .clickable { st.saveCompany(st.company.copy(template = t.name)) }.padding(4.dp)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(595f / 842f).shadow(if (sel) 12.dp else 4.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp)).background(Color.White)
                                .border(if (sel) 3.dp else 0.dp, Teal, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            previews.value[t]?.let { Image(it.asImageBitmap(), t.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                ?: CircularProgressIndicator(color = Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (sel) Icon(Icons.Filled.Check, null, tint = Teal)
                        }
                        Text(t.blurb, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ======================= backup =======================

@Composable
fun BackupScreen(ctx: Ctx) {
    val context = ctx.activity
    val st = ctx.store
    val scope = rememberCoroutineScope()
    var askPw by remember { mutableStateOf<String?>(null) } // "save" | "share"
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val stamp = LocalDate.now().toString()
    val acct = ctx.vault.account()

    val saveDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val b = pendingBytes
        if (uri != null && b != null) {
            msg = if (Platform.writeBytes(context, uri, b)) { ctx.prefs.markBackup(); "Backup saved ✓" } else "Couldn't save the backup there."
        }
        pendingBytes = null
    }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val b = pendingBytes
        if (uri != null && b != null) msg = if (Platform.writeBytes(context, uri, b)) "Export saved ✓" else "Couldn't save there."
        pendingBytes = null
    }
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val b = Platform.readBytes(context, uri)
            if (b == null || !Backup.isBackup(b)) msg = "That isn't a Ledgerly backup file." else restoreBytes = b
        }
    }

    fun csvZip(): ByteArray = ByteArrayOutputStream().use { bos ->
        ZipOutputStream(bos).use { z ->
            listOf("documents.csv" to CsvExport.documents(st), "payments.csv" to CsvExport.payments(st),
                "customers.csv" to CsvExport.customers(st), "expenses.csv" to CsvExport.expenses(st)).forEach { (n, t) ->
                z.putNextEntry(ZipEntry(n)); z.write(("﻿" + t).toByteArray()); z.closeEntry()
            }
        }
        bos.toByteArray()
    }

    fun pdfZip(): ByteArray = ByteArrayOutputStream().use { bos ->
        ZipOutputStream(bos).use { z ->
            st.docs.sortedBy { it.issueDate }.forEach { d ->
                val f = InvoicePdf.write(context, d, st.company, st.customer(d.customerId), st.logoFile())
                z.putNextEntry(ZipEntry("${d.type.plural}/${f.name}")); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        bos.toByteArray()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Backup & export", if (ctx.prefs.lastBackup > 0) "Last backup file: ${java.text.DateFormat.getDateInstance().format(java.util.Date(ctx.prefs.lastBackup))}" else "No backup file made yet", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
            SectionCard("Full backup") {
                Text("One encrypted file with everything: company, customers, all documents, payments, expenses, logo and receipts. Restore it on a new phone, after a reinstall, or in the PC version.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { askPw = "save" }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save backup to… (Drive, OneDrive, Dropbox, phone)") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { askPw = "share" }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Send backup with another app") }
                SwitchRow("Remind me every 30 days", "", ctx.prefs.backupReminder) { ctx.prefs.putBackupReminder(it) }
            }
            SectionCard("Restore") {
                Text("Replace everything in the app with the contents of a backup file.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { pickRestore.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Restore from backup file") }
            }
            SectionCard("Export") {
                Text("For your accountant or a spreadsheet: CSV files (open in Excel or Google Sheets), or every document as a PDF.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch { pendingBytes = withContext(Dispatchers.IO) { csvZip() }; busy = false; saveZip.launch("Ledgerly-export-$stamp.zip") }
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Export spreadsheets (CSV)") }
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch { pendingBytes = withContext(Dispatchers.IO) { pdfZip() }; busy = false; saveZip.launch("Ledgerly-documents-$stamp.zip") }
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Export all documents (PDF)") }
            }
        }
    }

    askPw?.let { mode ->
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPw = null },
            title = { Text("Protect the backup") },
            text = {
                Column {
                    Text("The backup is encrypted with this password. Use your Ledgerly password to keep it simple — you'll need it to restore.")
                    Field("Password", pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                    if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pw.length < 8) { err = "At least 8 characters."; return@Button }
                    askPw = null; busy = true
                    scope.launch {
                        val bytes = withContext(Dispatchers.IO) { Backup.create(st, acct?.name ?: "", acct?.email ?: "", pw.toCharArray()) }
                        busy = false
                        val name = "Ledgerly-backup-$stamp.ledgerly"
                        if (mode == "save") { pendingBytes = bytes; saveDoc.launch(name) }
                        else {
                            Platform.share(context, Platform.cacheFile(context, name, bytes), "application/octet-stream", subject = "Ledgerly backup $stamp")
                            ctx.prefs.markBackup()
                        }
                    }
                }) { Text("Create backup") }
            },
            dismissButton = { TextButton(onClick = { askPw = null }) { Text("Cancel") } },
        )
    }

    restoreBytes?.let { bytes ->
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { restoreBytes = null },
            title = { Text("Restore backup?") },
            text = {
                Column {
                    Text("Everything currently in Ledgerly will be replaced by the backup. This can't be undone.")
                    Field("Backup password", pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                    if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    scope.launch {
                        val c = withContext(Dispatchers.IO) { Backup.read(bytes, pw.toCharArray()) }
                        if (c == null) { err = "Wrong password."; busy = false; return@launch }
                        withContext(Dispatchers.IO) { Backup.restore(st, c) }
                        busy = false; restoreBytes = null; msg = "Backup restored ✓"
                    }
                }) { Text("Replace everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { restoreBytes = null }) { Text("Cancel") } },
        )
    }
}

// ======================= account =======================

@Composable
fun AccountScreen(ctx: Ctx) {
    val vault = ctx.vault
    var acct by remember { mutableStateOf(vault.account()) }
    var name by remember { mutableStateOf(acct?.name ?: "") }
    var dialog by remember { mutableStateOf("") } // connect | password | delete
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Account & cloud", acct?.email ?: "", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            SectionCard("Profile") {
                Field("Your name", name, { name = it })
                OutlinedButton(onClick = { vault.updateName(name); acct = vault.account(); msg = "Saved ✓" }, shape = RoundedCornerShape(12.dp)) { Text("Save name") }
                Text("E-mail: ${acct?.email?.ifBlank { "—" }}", modifier = Modifier.padding(top = 8.dp))
            }
            SectionCard("Ledgerly Cloud") {
                Text(
                    "Keeps an end-to-end encrypted copy online, so you can sign in on a new phone or the PC version and everything is there. Only your password can open it.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (acct?.cloud == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (vault.syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Teal)
                        else Icon(Icons.Filled.Check, null, tint = Teal)
                        Spacer(Modifier.width(8.dp))
                        Text(vault.syncStatus.ifBlank { "On" })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { vault.syncNow() }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Sync now") }
                        OutlinedButton(onClick = { vault.disconnectCloud(); acct = vault.account() }, shape = RoundedCornerShape(12.dp)) { Text("Turn off") }
                    }
                    if (vault.syncStatus.contains("sign-in")) TextButton(onClick = { dialog = "connect" }) { Text("Sign in to the cloud again") }
                } else {
                    Button(onClick = { dialog = "connect" }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Turn on Ledgerly Cloud") }
                }
            }
            SectionCard("Password") {
                OutlinedButton(onClick = { dialog = "password" }, shape = RoundedCornerShape(12.dp)) { Text("Change password") }
            }
            SectionCard("Danger zone") {
                Text("Delete your account and all data on this phone (and optionally in Ledgerly Cloud).", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { dialog = "delete" }) { Text("Delete account…", color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    when (dialog) {
        "connect" -> PasswordDialog("Ledgerly Cloud", "Enter your Ledgerly password to connect.", { dialog = "" }, withCode = true) { pw, code, done ->
            scope.launch {
                val e = withContext(Dispatchers.IO) { vault.connectCloud(pw.toCharArray(), code.ifBlank { null }) }
                acct = vault.account()
                done(e)
                if (e == null) { dialog = ""; msg = "Ledgerly Cloud is on ✓" }
            }
        }
        "password" -> ChangePasswordDialog({ dialog = "" }) { old, new, done ->
            scope.launch {
                val e = withContext(Dispatchers.IO) { vault.changePassword(old.toCharArray(), new.toCharArray()) }
                done(e)
                if (e == null) { dialog = ""; msg = "Password changed ✓ — use it for new backups too." }
            }
        }
        "delete" -> {
            var cloudToo by remember { mutableStateOf(false) }
            var pw by remember { mutableStateOf("") }
            var err by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Delete account?") },
                text = {
                    Column {
                        Text("Everything on this phone will be erased. Make a backup first if you might need it. This can't be undone.")
                        if (acct?.cloud == true) SwitchRow("Also delete from Ledgerly Cloud", "", cloudToo) { cloudToo = it }
                        Field("Password", pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                        if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { vault.checkPassword(pw.toCharArray()) }
                            if (!ok) { err = "Wrong password."; return@launch }
                            withContext(Dispatchers.IO) { vault.deleteEverything(cloudToo) }
                            dialog = ""; ctx.signOut()
                        }
                    }) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun PasswordDialog(
    title: String, text: String, dismiss: () -> Unit, withCode: Boolean = false,
    submit: (String, String, (String?) -> Unit) -> Unit,
) {
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var needCode by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) },
        text = {
            Column {
                Text(text)
                Field("Password", pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                if (withCode && needCode) { Text("Two-step verification is on.", fontWeight = FontWeight.SemiBold); CodeField(code) { code = it } }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                busy = true; err = ""
                submit(pw, code) { e ->
                    busy = false
                    if (e == com.dronedirector.ledgerly.android.Vault.NEEDS_CODE) { needCode = true; err = "" } else err = e ?: ""
                }
            }, enabled = !busy) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ChangePasswordDialog(dismiss: () -> Unit, submit: (String, String, (String?) -> Unit) -> Unit) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text("Change password") },
        text = {
            Column {
                Field("Current password", old, { old = it }, isPassword = true, keyboard = KeyboardType.Password)
                Field("New password", new, { new = it }, isPassword = true, keyboard = KeyboardType.Password)
                Field("Repeat new password", new2, { new2 = it }, isPassword = true, keyboard = KeyboardType.Password)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                err = when { new.length < 8 -> "At least 8 characters."; new != new2 -> "The new passwords don't match."; else -> "" }
                if (err.isBlank()) { busy = true; submit(old, new) { e -> busy = false; err = e ?: "" } }
            }, enabled = !busy) { Text("Change") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
    )
}

// ======================= security =======================

@Composable
fun SecurityScreen(ctx: Ctx) {
    val p = ctx.prefs
    val canLock = remember {
        BiometricManager.from(ctx.activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Security & privacy", "Your data is always encrypted on this phone", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard("Sign-in protection") {
                NavRow(Icons.Filled.Lock, "Two-step verification", "Authenticator-app code when signing in to Ledgerly Cloud") { ctx.nav.go(Route.TwoStep) }
                NavRow(Icons.Filled.Refresh, "Password recovery", if (ctx.vault.recoveryQuestionsShown().isEmpty()) "Off" else "On — 3 security questions") { ctx.nav.go(Route.Recovery) }
            }
            SectionCard("App lock") {
                SwitchRow("Lock with fingerprint, face or PIN", if (canLock) "Uses your phone's own screen lock" else "Set up a screen lock on your phone first", p.appLock && canLock) {
                    if (canLock) p.putAppLock(it)
                }
                if (p.appLock) {
                    Text("Lock when the app has been in the background for", style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Immediately", 1 to "1 min", 5 to "5 min", 15 to "15 min", 60 to "1 hour").forEach { (m, l) ->
                            FilterChip(selected = p.lockAfterMin == m, onClick = { p.putLockAfter(m) }, label = { Text(l) })
                        }
                    }
                }
            }
            SectionCard("Privacy") {
                SwitchRow("Hide amounts on overview screens", "Shows ••• instead of totals — handy in public", p.hideAmounts) { p.putHideAmounts(it) }
                SwitchRow("Block screenshots", "Also hides Ledgerly in the recent-apps view", p.blockScreenshots) { p.putBlockScreenshots(it) }
            }
            SectionCard("How your data is protected") {
                listOf(
                    "All business data is encrypted with AES-256 using a key that only your password can unlock.",
                    "Ledgerly Cloud only ever receives encrypted data — not even the server can read your invoices.",
                    "Backup files are encrypted with the password you choose when making them.",
                ).forEach { Row(Modifier.padding(vertical = 4.dp)) { Icon(Icons.Filled.Lock, null, tint = Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(it) } }
            }
        }
    }
}

// ======================= updates =======================

@Composable
fun UpdatesScreen(ctx: Ctx) {
    val context = ctx.activity
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf("") }
    val current = Updater.currentVersionCode(context)

    fun check() {
        checking = true; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { Updater.latest(current) }
            checking = false
            when {
                r == null -> msg = "Couldn't check right now. Try again when you're online."
                r.versionCode > current -> ctx.update = r
                else -> { ctx.update = null; msg = "You have the latest version ✓" }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader("Updates", "Installed: ${Updater.currentVersionName(context)}", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val u = ctx.update
            if (u != null) {
                SectionCard("New version") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Star, null, tint = Teal); Spacer(Modifier.width(8.dp))
                        Text(u.name, style = MaterialTheme.typography.titleLarge)
                    }
                    val mb = { b: Long -> String.format(java.util.Locale.US, "%.1f MB", b / 1_048_576.0) }
                    Text(
                        if (u.hasDelta) "Download: ${mb(u.downloadSize)} — delta update (only what changed; full app ${mb(u.sizeBytes)})"
                        else "Download: ${mb(u.sizeBytes)}",
                        color = Teal, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (u.notes.isNotBlank()) Text(u.notes.replace("**", "").replace("## ", ""), modifier = Modifier.padding(vertical = 8.dp))
                    progress?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Teal); Text("Downloading… ${(it * 100).toInt()}%") }
                    Button(onClick = {
                        if (!Updater.canInstall(context)) { Updater.openInstallPermission(context); msg = "Allow Ledgerly to install updates, then tap Install again."; return@Button }
                        progress = 0f
                        scope.launch {
                            val f = runCatching { withContext(Dispatchers.IO) { Updater.download(context, u) { p -> scope.launch { progress = p } } } }.getOrNull()
                            progress = null
                            if (f == null) msg = "Download failed. Check your connection and try again." else Updater.install(context, f)
                        }
                    }, enabled = progress == null, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Download & install") }
                    Text("Your data stays safe — updates install over the current version.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SectionCard("Check for updates") {
                if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { check() }, enabled = !checking, shape = RoundedCornerShape(12.dp)) {
                    if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Refresh, null)
                    Spacer(Modifier.width(8.dp)); Text("Check now")
                }
                SwitchRow("Check automatically", "Looks for a new version each time the app opens", ctx.prefs.autoUpdateCheck) { ctx.prefs.putAutoUpdateCheck(it) }
            }
            SectionCard("About") {
                Row { Icon(Icons.Filled.Info, null, tint = Teal); Spacer(Modifier.width(8.dp)); Text("Ledgerly by Azurafiles") }
                Row(Modifier.padding(top = 6.dp)) { Icon(Icons.Filled.Build, null, tint = Teal); Spacer(Modifier.width(8.dp)); Text("Version ${Updater.currentVersionName(context)} (build $current)") }
            }
        }
    }
}

@Composable
private fun PaymentRemindersCard(ctx: Ctx) {
    val c = ctx.activity
    var on by remember { mutableStateOf(com.dronedirector.ledgerly.android.Reminders.isOn(c)) }
    var before by remember { mutableStateOf(com.dronedirector.ledgerly.android.Reminders.daysBefore(c)) }
    var every by remember { mutableStateOf(com.dronedirector.ledgerly.android.Reminders.overdueEvery(c)) }
    val canNotify = com.dronedirector.ledgerly.android.Reminders.canNotify(c)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    SectionCard("Payment reminders") {
        SwitchRow("Remind me about unpaid invoices", "A notification on this phone when an invoice is due or overdue", on) {
            on = it; com.dronedirector.ledgerly.android.Reminders.setOn(c, it)
            if (it && !canNotify && android.os.Build.VERSION.SDK_INT >= 33) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (on) {
            if (!canNotify) Text("Notifications are blocked for Ledgerly — allow them in your phone's settings.", color = MaterialTheme.colorScheme.error)
            Text("Before the due date", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Only on the day", 1 to "1 day", 2 to "2 days", 3 to "3 days", 7 to "1 week").forEach { (d, l) ->
                    FilterChip(selected = before == d, onClick = { before = d; com.dronedirector.ledgerly.android.Reminders.setDaysBefore(c, d) }, label = { Text(l) })
                }
            }
            Text("When overdue, remind me every", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "Day", 3 to "3 days", 7 to "Week", 14 to "2 weeks").forEach { (d, l) ->
                    FilterChip(selected = every == d, onClick = { every = d; com.dronedirector.ledgerly.android.Reminders.setOverdueEvery(c, d) }, label = { Text(l) })
                }
            }
            Text("Tap a notification to open the invoice and send the reminder e-mail below.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
