package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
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
import com.dronedirector.ledgerly.core.fmtDate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.AccountBox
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
import com.dronedirector.ledgerly.core.fmtMoney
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
        HeroHeader(tr("Settings"), acct?.email ?: "") {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(acct?.name ?: "?", 52.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(acct?.name ?: "", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (acct?.cloud == true) trf("Ledgerly Cloud · {0}", trSync(ctx.vault.syncStatus.ifBlank { "On" })) else tr("Stored on this phone only"),
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Business")) {
                NavRow(Icons.Filled.Home, tr("Company profile"), tr("Name, address, logo, bank details")) { ctx.nav.go(Route.Company) }
                if (ctx.store.multiCompany) NavRow(Icons.Filled.Refresh, tr("Switch company"), trf("Working in {0}", ctx.store.company.name.ifBlank { tr("Unnamed company") })) { ctx.nav.go(Route.Companies) }
                NavRow(Icons.Filled.Lock, tr("Activation"), if (ctx.prefs.licenseKey.isNotBlank()) tr("Ledgerly Pro is activated") else tr("Trial — enter your product key")) { ctx.nav.go(Route.Activation) }
                NavRow(Icons.Filled.Info, tr("Usage stats"), tr("How much you've made, stored and synced")) { ctx.nav.go(Route.UsageStats) }
                NavRow(Icons.Filled.Person, tr("Users"), if (ctx.store.activeBookInfo?.shared == true) tr("Shared with others") else tr("Invite your accountant or colleagues")) { ctx.nav.go(Route.Users) }
                NavRow(Icons.Filled.Settings, tr("Preferences"), tr("Date format, opening screen, image upload resolution")) { ctx.nav.go(Route.Preferences) }
                NavRow(Icons.Filled.AccountCircle, tr("Companies"),
                    if (ctx.store.multiCompany) trf("{0} companies · working in {1}", ctx.store.books.size, ctx.store.company.name.ifBlank { tr("Unnamed company") })
                    else trf("Off — switch on to keep up to {0} companies", com.dronedirector.ledgerly.core.Store.MAX_COMPANIES)) { ctx.nav.go(Route.Companies) }
                NavRow(Icons.AutoMirrored.Filled.List, tr("Invoices & quotes"), tr("Numbering, tax, payment terms, reminders, e-mail text")) { ctx.nav.go(Route.InvoiceSettings) }
                NavRow(Icons.Filled.Create, tr("Templates & branding"), tr("Invoice design and accent colour")) { ctx.nav.go(Route.Templates) }
                NavRow(Icons.Filled.Star, tr("Products & services"), trf("{0} saved — add to invoices with one tap", ctx.store.products.size)) { ctx.nav.go(Route.Products) }
                NavRow(Icons.Filled.Build, tr("Projects"), trf("{0} active — group quotes, invoices, expenses and trips", ctx.store.projects.count { it.status == com.dronedirector.ledgerly.core.ProjectStatus.ACTIVE })) { ctx.nav.go(Route.Projects) }
                NavRow(Icons.Filled.Email, tr("E-mail sending"), if (ctx.store.company.smtp.configured) trf("Sending from {0}", ctx.store.company.smtp.fromEmail) else tr("Send invoices and automatic reminders from the app")) { ctx.nav.go(Route.EmailSettings) }
                NavRow(Icons.Filled.Notifications, tr("Automatic payment reminders"), if (ctx.store.company.autoReminders) tr("On") else tr("Off — switch on to have overdue invoices chased for you")) { ctx.nav.go(Route.EmailSettings) }
                NavRow(Icons.Filled.Create, tr("Custom fields"), trf("{0} fields on customers and documents", ctx.store.company.customFields.size)) { ctx.nav.go(Route.CustomFields) }
            }
            SectionCard(tr("Bookkeeping")) {
                NavRow(Icons.Filled.Info, tr("Reports"), trf("{0} return, profit & loss, unpaid invoices", ctx.store.company.taxName)) { ctx.nav.go(Route.Reports) }
            }
            SectionCard(tr("Data")) {
                NavRow(Icons.Filled.AccountBox, tr("Bank import"), tr("Import your bank statement and mark invoices paid automatically")) { ctx.nav.go(Route.BankImport) }
                NavRow(Icons.Filled.Notifications, tr("Activity log"), tr("Who created, changed, sent or deleted what — and when")) { ctx.nav.go(Route.ActivityLog) }
                if (ctx.prefs.showBadges) NavRow(Icons.Filled.Star, tr("Badges"), tr("Your milestones and good habits, level by level — silent, never pops up")) { ctx.nav.go(Route.Badges) }
                NavRow(Icons.Filled.Share, tr("Backup, restore & export"), tr("Backup files to Google Drive, OneDrive, Dropbox…")) { ctx.nav.go(Route.Backup) }
            }
            SectionCard(tr("Account & security")) {
                NavRow(Icons.Filled.Star, tr("Taxes"), ctx.store.company.taxRates.joinToString(", ") { "${it.name} ${com.dronedirector.ledgerly.core.fmtQty(it.rate)}%" }) { ctx.nav.go(Route.Taxes) }
                NavRow(Icons.Filled.Share, tr("Online payment"), tr("MobilePay, PayPal and bank transfer QR on invoices")) { ctx.nav.go(Route.PaymentSettings) }
                NavRow(Icons.Filled.AccountCircle, tr("Account & cloud"), if (acct?.cloud == true) tr("Ledgerly Cloud is on") else tr("Ledgerly Cloud is off")) { ctx.nav.go(Route.Account) }
                NavRow(Icons.Filled.Lock, tr("Security & privacy"), tr("Two-step, password recovery, app lock, privacy")) { ctx.nav.go(Route.Security) }
            }
            SectionCard(tr("App")) {
                Text(tr("Appearance"), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to tr("Automatic"), "light" to tr("Light"), "dark" to tr("Dark")).forEach { (k, l) ->
                        FilterChip(selected = ctx.prefs.theme == k, onClick = { ctx.prefs.putTheme(k) }, label = { Text(l) })
                    }
                }
                Text(tr("App language"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.dronedirector.ledgerly.core.I18n.languages.forEach { (k, l) ->
                        FilterChip(selected = ctx.prefs.appLanguage == k, onClick = {
                            if (ctx.prefs.appLanguage != k) {
                                ctx.prefs.putAppLanguage(k)
                                com.dronedirector.ledgerly.core.I18n.setLanguage(k)
                                ctx.platform.restartUi() // redraws every screen in the new language; you stay where you are
                            }
                        }, label = { Text(if (k.isBlank()) tr(l) else l) })
                    }
                }
                HorizontalDivider()
                NavRow(Icons.Filled.Refresh, tr("Updates"), if (ctx.update != null) tr("New version available") else trf("Version {0}", ctx.platform.versionName)) { ctx.nav.go(Route.Updates) }
            }
            OutlinedButton(onClick = ctx.signOut, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, null); Spacer(Modifier.width(8.dp)); Text(tr("Sign out"))
            }
            Text(
                trf("© Ledgerly Pro {0} · by Pixel Norma", ctx.platform.versionName),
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
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, tr("Save"), tint = Color.White) }
        })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            body(c) { c = it }
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save")) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ======================= company =======================

@Composable
fun CompanyScreen(ctx: Ctx) {
    var logo by remember { mutableStateOf<ImageBitmap?>(null) }
    var logoVersion by remember { mutableStateOf(0) }
    LaunchedEffect(logoVersion, ctx.store.company.logoPath) {
        logo = withContext(Dispatchers.IO) { ctx.store.logoBytes()?.let { ctx.platform.decodeImage(it, 600) } }
    }
    val pick = ctx.platform.rememberPickImage { bytes -> if (bytes != null) { ctx.store.importLogo(bytes); logoVersion++ } }
    CompanyEditor(ctx, tr("Company profile")) { c, set ->
        SectionCard(tr("Logo")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(width = 140.dp, height = 70.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    logo?.let { Image(it, tr("Logo"), Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) }
                        ?: Text(tr("No logo"), color = Color.Gray)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Button(onClick = { pick() },
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White), shape = RoundedCornerShape(12.dp)) { Text(if (logo == null) tr("Upload logo") else tr("Change")) }
                    if (logo != null) TextButton(onClick = { ctx.store.removeLogo(); logoVersion++ }) { Text(tr("Remove")) }
                }
            }
            Text(tr("Tip: a PNG with a transparent or white background prints best."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(tr("Company")) {
            Field(tr("Company name"), c.name, { set(c.copy(name = it)) })
            Field(tr("Address"), c.address, { set(c.copy(address = it)) }, singleLine = false, minLines = 3)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Tax ID label"), c.taxIdLabel, { set(c.copy(taxIdLabel = it)) }, Modifier.weight(0.4f))
                Field(tr("Tax ID number"), c.taxId, { set(c.copy(taxId = it)) }, Modifier.weight(0.6f))
            }
            Field(tr("Company reg. no. (optional)"), c.regNo, { set(c.copy(regNo = it)) })
        }
        SectionCard(tr("Contact")) {
            Field("E-mail", c.email, { set(c.copy(email = it.trim())) }, keyboard = KeyboardType.Email)
            Field(tr("Phone"), c.phone, { set(c.copy(phone = it)) }, keyboard = KeyboardType.Phone)
            Field(tr("Website"), c.website, { set(c.copy(website = it.trim())) }, keyboard = KeyboardType.Uri)
        }
        SectionCard(tr("Bank details (printed on invoices)")) {
            Field(tr("Bank name"), c.bankName, { set(c.copy(bankName = it)) })
            Field(tr("Reg. & account no."), c.accountNo, { set(c.copy(accountNo = it)) })
            Field(tr("IBAN"), c.iban, { set(c.copy(iban = it.uppercase())) })
            Field(tr("SWIFT / BIC"), c.swift, { set(c.copy(swift = it.uppercase())) })
        }
    }
}

// ======================= invoice settings =======================

@Composable
fun InvoiceSettingsScreen(ctx: Ctx) {
    CompanyEditor(ctx, tr("Invoices & quotes")) { c, set ->
        SectionCard(tr("Currency & tax")) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Currency"), c.currency, { set(c.copy(currency = it.uppercase().take(4))) }, Modifier.weight(1f))
                Field(tr("Tax name"), c.taxName, { set(c.copy(taxName = it)) }, Modifier.weight(1f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(tr("DKK"), tr("EUR"), tr("ISK"), tr("NOK"), tr("SEK"), tr("GBP"), tr("USD")).forEach { k ->
                    FilterChip(selected = c.currency == k, onClick = { set(c.copy(currency = k)) }, label = { Text(k) })
                }
            }
            NumField(tr("Default tax rate"), c.defaultTaxRate, { set(c.copy(defaultTaxRate = it)) }, Modifier.fillMaxWidth(), suffix = "%")
            Text(trf("{0} reporting period", c.taxName), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to tr("Monthly"), 2 to tr("Every 2 months"), 3 to tr("Quarterly"), 6 to "Half-yearly", 12 to tr("Yearly")).forEach { (n, l) ->
                    FilterChip(selected = c.mvgPeriodMonths == n, onClick = { set(c.copy(mvgPeriodMonths = n)) }, label = { Text(l) })
                }
            }
        }
        SectionCard(tr("Document language")) {
            Text(tr("The language printed on invoices, quotes, proposals and credit notes. You can choose a different one for each customer."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                com.dronedirector.ledgerly.core.DocLabels.languages.forEach { (code, name) ->
                    FilterChip(selected = c.docLanguage == code, onClick = { set(c.copy(docLanguage = code)) }, label = { Text(name) })
                }
            }
        }
        SectionCard(tr("Numbering")) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Invoice prefix"), c.invoicePrefix, { set(c.copy(invoicePrefix = it)) }, Modifier.weight(1f))
                Field(tr("Next no."), c.nextInvoiceNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextInvoiceNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Quote prefix"), c.quotePrefix, { set(c.copy(quotePrefix = it)) }, Modifier.weight(1f))
                Field(tr("Next no."), c.nextQuoteNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextQuoteNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Proposal prefix"), c.proposalPrefix, { set(c.copy(proposalPrefix = it)) }, Modifier.weight(1f))
                Field(tr("Next no."), c.nextProposalNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextProposalNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Credit note prefix"), c.creditPrefix, { set(c.copy(creditPrefix = it)) }, Modifier.weight(1f))
                Field(tr("Next no."), c.nextCreditNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextCreditNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Purchase order prefix"), c.poPrefix, { set(c.copy(poPrefix = it)) }, Modifier.weight(1f))
                Field(tr("Next no."), c.nextPoNo.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(nextPoNo = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
            }
        }
        SectionCard(tr("Mileage")) {
            NumField(tr("Allowance per km"), c.mileageRate, { set(c.copy(mileageRate = it)) }, Modifier.fillMaxWidth(), suffix = c.currency)
            Text(tr("Used for new trips in the mileage log. In Denmark the tax-free rate is set every year."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(tr("E-invoicing (Peppol / EAN)")) {
            Field(tr("Your Peppol ID or EAN number (optional)"), c.peppolId, { set(c.copy(peppolId = it.trim())) },
                supporting = tr("E.g. 0088:5790000000000 or a 13-digit EAN"))
            Field(tr("Country code"), c.countryCode, { set(c.copy(countryCode = it.uppercase().take(2))) })
        }
        SectionCard(tr("Late payment")) {
            NumField(tr("Reminder fee"), c.reminderFee, { set(c.copy(reminderFee = it)) }, Modifier.fillMaxWidth(), suffix = c.currency)
            NumField(tr("Late interest per month"), c.lateInterestPct, { set(c.copy(lateInterestPct = it.coerceIn(0.0, 10.0))) }, Modifier.fillMaxWidth(), suffix = "%")
            Text(tr("Optional. You add them to an overdue invoice with one tap — or automatically with automatic reminders."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(tr("Terms")) {
            Field(tr("Payment terms (days)"), c.paymentTermsDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(paymentTermsDays = it)) } }, keyboard = KeyboardType.Number)
            Field(tr("Quotes valid for (days)"), c.quoteValidDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(quoteValidDays = it)) } }, keyboard = KeyboardType.Number)
            SwitchRow(tr("Show delivery date field"), tr("For invoices that need a date of supply"), c.showDeliveryDate) { set(c.copy(showDeliveryDate = it)) }
            Field(tr("Default notes"), c.defaultNotes, { set(c.copy(defaultNotes = it)) }, singleLine = false, minLines = 2)
            Field(tr("Default terms & conditions"), c.defaultTerms, { set(c.copy(defaultTerms = it)) }, singleLine = false, minLines = 3)
        }
        PaymentRemindersCard(ctx)
        SectionCard(tr("Reminder e-mail")) {
            Field(tr("Subject"), c.reminderSubject, { set(c.copy(reminderSubject = it)) })
            Field(tr("Message"), c.reminderBody, { set(c.copy(reminderBody = it)) }, singleLine = false, minLines = 5)
        }
        SectionCard(tr("E-mail text")) {
            Field(tr("Subject"), c.emailSubject, { set(c.copy(emailSubject = it)) })
            Field(tr("Message"), c.emailBody, { set(c.copy(emailBody = it)) }, singleLine = false, minLines = 5)
            Text(tr("Placeholders: {type} {number} {customer} {company} {total} {balance} {due} {date}"),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ======================= templates =======================

private fun sampleDoc(c: Company, t: TemplateId, type: com.dronedirector.ledgerly.core.DocType = com.dronedirector.ledgerly.core.DocType.INVOICE) = Doc(
    type = type,
    number = when (type) {
        com.dronedirector.ledgerly.core.DocType.QUOTE -> c.quotePrefix + c.nextQuoteNo
        com.dronedirector.ledgerly.core.DocType.CREDIT_NOTE -> c.creditPrefix + c.nextCreditNo
        com.dronedirector.ledgerly.core.DocType.SALES_RECEIPT -> c.srPrefix + c.nextSrNo
        com.dronedirector.ledgerly.core.DocType.PURCHASE_ORDER -> c.poPrefix + c.nextPoNo
        else -> c.invoicePrefix + c.nextInvoiceNo
    },
    reference = if (type == com.dronedirector.ledgerly.core.DocType.CREDIT_NOTE) c.invoicePrefix + (c.nextInvoiceNo - 1) else "",
    customerId = "sample", template = t.name, currency = c.currency,
    issueDate = today(), dueDate = today() + c.paymentTermsDays,
    status = if (type == com.dronedirector.ledgerly.core.DocType.SALES_RECEIPT) DocStatus.PAID else DocStatus.SENT,
    items = listOf(
        LineItem(description = tr("Aerial photography — full day"), details = tr("Drone shoot incl. editing"), qty = 1.0, unit = "day", unitPrice = 6500.0, taxRate = c.defaultTaxRate),
        LineItem(description = tr("3D scan & model"), qty = 2.0, unit = "pcs", unitPrice = 2400.0, taxRate = c.defaultTaxRate),
        LineItem(description = tr("Travel"), qty = 120.0, unit = "km", unitPrice = 3.5, taxRate = 0.0),
    ),
    notes = c.defaultNotes,
    payments = if (type == com.dronedirector.ledgerly.core.DocType.SALES_RECEIPT) listOf(Payment(amount = 1e9, method = "Card")) else listOf(Payment(amount = 0.0)),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatesScreen(ctx: Ctx) {
    val st = ctx.store
    val previews = remember { mutableStateOf<Map<TemplateId, ImageBitmap>>(emptyMap()) }
    var previewType by remember { mutableStateOf(com.dronedirector.ledgerly.core.DocType.INVOICE) }
    val sampleCustomer = Customer(id = "sample", name = tr("Sample Customer Ltd."), contact = tr("Anna Hansen"), address = tr("Harbour Street 1\n100 Tórshavn"), email = "anna@example.com")
    LaunchedEffect(st.company, previewType) {
        previews.value = emptyMap()
        // The chosen design first, then the rest.
        (listOfNotNull(TemplateId.entries.firstOrNull { it.name == st.company.template }) + TemplateId.entries).distinct().forEach { t ->
            val bmp = withContext(Dispatchers.IO) {
                val d0 = sampleDoc(st.company, t, previewType)
                val d = d0.copy(payments = if (previewType == com.dronedirector.ledgerly.core.DocType.SALES_RECEIPT) listOf(Payment(amount = d0.total, method = "Card")) else d0.payments)
                val f = com.dronedirector.ledgerly.core.pdf.InvoiceLayout.write(ctx.platform.pdf,
                    java.io.File(ctx.platform.workDir, "preview-${t.name}.pdf"), d, st.company, sampleCustomer, st.logoBytes())
                ctx.platform.pdfPage(f, 0, 700)
            }
            if (bmp != null) previews.value = previews.value + (t to bmp)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Templates & branding"), tr("All designs print on white to save ink"), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("PDF template customization")) {
                val c = st.company
                SwitchRow(tr("Show logo"), "", c.pdfShowLogo) { st.saveCompany(st.company.copy(pdfShowLogo = it)) }
                SwitchRow(tr("Show online payment (QR codes)"), tr("MobilePay, PayPal and bank QR on unpaid invoices"), c.pdfShowPayOptions) { st.saveCompany(st.company.copy(pdfShowPayOptions = it)) }
                SwitchRow(tr("Signature line on invoices"), "", c.pdfSignature) { st.saveCompany(st.company.copy(pdfSignature = it)) }
                Text(tr("Text size"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.9 to tr("Small"), 1.0 to tr("Normal"), 1.12 to tr("Large")).forEach { (v, l) ->
                        FilterChip(c.pdfFontScale == v, { st.saveCompany(st.company.copy(pdfFontScale = v)) }, label = { Text(l) })
                    }
                }
                Text(tr("Paper size"), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A4" to "A4", "LETTER" to "US Letter").forEach { (k, l) -> FilterChip(c.pdfPaper == k, { st.saveCompany(st.company.copy(pdfPaper = k)) }, label = { Text(l) }) }
                }
                var footer by remember { mutableStateOf(c.pdfFooter) }
                Field(tr("Footer text (optional)"), footer, { footer = it }, supporting = tr("E.g. “Thank you for flying with us” or your registration details"))
                if (footer != c.pdfFooter) TextButton(onClick = { st.saveCompany(st.company.copy(pdfFooter = footer)) }) { Text(tr("Save footer")) }
            }
            SectionCard(tr("Accent colour")) {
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
            Text(trf("{0} designs — preview as:", TemplateId.entries.size), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(com.dronedirector.ledgerly.core.DocType.INVOICE, com.dronedirector.ledgerly.core.DocType.QUOTE, com.dronedirector.ledgerly.core.DocType.CREDIT_NOTE,
                    com.dronedirector.ledgerly.core.DocType.SALES_RECEIPT, com.dronedirector.ledgerly.core.DocType.PURCHASE_ORDER).forEach { t ->
                    FilterChip(previewType == t, { previewType = t }, label = { Text(tr(t.label)) })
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
                            previews.value[t]?.let { Image(it, t.label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                ?: CircularProgressIndicator(color = Teal)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr(t.label), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (sel) Icon(Icons.Filled.Check, null, tint = Teal)
                        }
                        Text(tr(t.blurb), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    val st = ctx.store
    val scope = rememberCoroutineScope()
    var askPw by remember { mutableStateOf<String?>(null) } // "save" | "share"
    var pendingBytes by remember { mutableStateOf<ByteArray?>(null) }
    var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val stamp = LocalDate.now().toString()
    val acct = ctx.vault.account()

    val saveDoc = ctx.platform.rememberSaveFile("application/octet-stream") { ok ->
        msg = if (ok) { ctx.prefs.markBackup(); tr("Backup saved ✓") } else tr("Couldn't save the backup there.")
    }
    val saveZip = ctx.platform.rememberSaveFile("application/zip") { ok ->
        msg = if (ok) tr("Export saved ✓") else tr("Couldn't save there.")
    }
    val pickRestore = ctx.platform.rememberOpenFile { b ->
        if (b != null) { if (!Backup.isBackup(b)) msg = tr("That isn't a Ledgerly backup file.") else restoreBytes = b }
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
                val f = ctx.platform.invoicePdf(d, st)
                z.putNextEntry(ZipEntry("${d.type.plural}/${f.name}")); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        bos.toByteArray()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Backup & export"), if (ctx.prefs.lastBackup > 0) trf("Last backup file: {0}", java.text.DateFormat.getDateInstance().format(java.util.Date(ctx.prefs.lastBackup))) else tr("No backup file made yet"), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
            SectionCard(tr("Full backup")) {
                Text(tr("One encrypted file with everything: company, customers, all documents, payments, expenses, logo and receipts. Restore it on a new phone, after a reinstall, or in the PC version."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { askPw = "save" }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Save backup to… (Drive, OneDrive, Dropbox, phone)")) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { askPw = "share" }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Send backup with another app")) }
                SwitchRow(tr("Remind me every 30 days"), "", ctx.prefs.backupReminder) { ctx.prefs.putBackupReminder(it) }
            }
            SectionCard(tr("Restore")) {
                Text(tr("Replace everything in the app with the contents of a backup file."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { pickRestore() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Restore from backup file")) }
            }
            SectionCard(tr("Export")) {
                Text(tr("For your accountant or a spreadsheet: CSV files (open in Excel or Google Sheets), or every document as a PDF."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch { val b = withContext(Dispatchers.IO) { csvZip() }; busy = false; saveZip("Ledgerly-export-$stamp.zip", b) }
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Export spreadsheets (CSV)")) }
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch { val b = withContext(Dispatchers.IO) { pdfZip() }; busy = false; saveZip("Ledgerly-documents-$stamp.zip", b) }
                }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Export all documents (PDF)")) }
            }
        }
    }

    askPw?.let { mode ->
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { askPw = null },
            title = { Text(tr("Protect the backup")) },
            text = {
                Column {
                    Text(tr("The backup is encrypted with this password. Use your Ledgerly password to keep it simple — you'll need it to restore."))
                    Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                    if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (pw.length < 8) { err = tr("At least 8 characters."); return@Button }
                    askPw = null; busy = true
                    scope.launch {
                        val bytes = withContext(Dispatchers.IO) { Backup.create(st, acct?.name ?: "", acct?.email ?: "", pw.toCharArray()) }
                        busy = false
                        val name = "Ledgerly-backup-$stamp.ledgerly"
                        if (mode == "save") saveDoc(name, bytes)
                        else {
                            ctx.platform.share(ctx.platform.workFile(name, bytes), "application/octet-stream", subject = trf("Ledgerly backup {0}", stamp))
                            ctx.prefs.markBackup()
                        }
                    }
                }) { Text(tr("Create backup")) }
            },
            dismissButton = { TextButton(onClick = { askPw = null }) { Text(tr("Cancel")) } },
        )
    }

    restoreBytes?.let { bytes ->
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { restoreBytes = null },
            title = { Text(tr("Restore backup?")) },
            text = {
                Column {
                    Text(tr("Everything currently in Ledgerly will be replaced by the backup. This can't be undone."))
                    Field(tr("Backup password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                    if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    busy = true
                    scope.launch {
                        val c = withContext(Dispatchers.IO) { Backup.read(bytes, pw.toCharArray()) }
                        if (c == null) { err = tr("Wrong password."); busy = false; return@launch }
                        withContext(Dispatchers.IO) { Backup.restore(st, c) }
                        busy = false; restoreBytes = null; msg = tr("Backup restored ✓")
                    }
                }) { Text(tr("Replace everything"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { restoreBytes = null }) { Text(tr("Cancel")) } },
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
        HeroHeader(tr("Account & cloud"), acct?.email ?: "", onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            SectionCard(tr("Profile")) {
                Field(tr("Your name"), name, { name = it })
                OutlinedButton(onClick = { vault.updateName(name); acct = vault.account(); msg = tr("Saved ✓") }, shape = RoundedCornerShape(12.dp)) { Text(tr("Save name")) }
                Text("E-mail: ${acct?.email?.ifBlank { "—" }}", modifier = Modifier.padding(top = 8.dp))
            }
            SectionCard(tr("Ledgerly Cloud")) {
                Text(
                    tr("Keeps an end-to-end encrypted copy online, so you can sign in on a new phone or the PC version and everything is there. Only your password can open it."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                if (acct?.cloud == true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (vault.syncing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Teal)
                        else Icon(Icons.Filled.Check, null, tint = Teal)
                        Spacer(Modifier.width(8.dp))
                        Text(trSync(vault.syncStatus.ifBlank { "On" }))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { vault.syncNow() }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Sync now")) }
                        OutlinedButton(onClick = { vault.disconnectCloud(); acct = vault.account() }, shape = RoundedCornerShape(12.dp)) { Text(tr("Turn off")) }
                    }
                    if (vault.syncStatus.contains("sign-in")) TextButton(onClick = { dialog = "connect" }) { Text(tr("Sign in to the cloud again")) }
                    LaunchedEffect(Unit) { vault.refreshUsage() }
                    Spacer(Modifier.height(12.dp))
                    Text(tr("Cloud space"), style = MaterialTheme.typography.titleMedium)
                    val used = vault.cloudUsed
                    val quota = vault.cloudQuota
                    fun mb(b: Long) = if (b >= 1_000_000_000L) String.format(java.util.Locale.US, "%.1f GB", b / 1e9) else String.format(java.util.Locale.US, "%.1f MB", b / 1e6)
                    when {
                        used < 0 -> Text(tr("Checking…"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        quota == null -> Text(trf("{0} used · no limit", mb(used)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> {
                            val share = (used.toDouble() / quota).toFloat().coerceIn(0f, 1f)
                            LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = if (share > 0.9f) Rose else Teal)
                            Text(trf("{0} of {1} used", mb(used), mb(quota)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (vault.cloudFull) Text(tr("Your cloud space is full. Invoices and other data still sync, but new receipt photos stay on this device only."), color = Rose)
                            else if (share > 0.8f) Text(tr("Your cloud space is almost full."), color = Amber)
                        }
                    }
                } else {
                    Button(onClick = { dialog = "connect" }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Turn on Ledgerly Cloud")) }
                }
            }
            SectionCard(tr("Password")) {
                OutlinedButton(onClick = { dialog = "password" }, shape = RoundedCornerShape(12.dp)) { Text(tr("Change password")) }
            }
            SectionCard(tr("Danger zone")) {
                Text(tr("Delete your account and all data on this phone (and optionally in Ledgerly Cloud)."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { dialog = "delete" }) { Text(tr("Delete account…"), color = MaterialTheme.colorScheme.error) }
            }
        }
    }

    when (dialog) {
        "connect" -> PasswordDialog(tr("Ledgerly Cloud"), tr("Enter your Ledgerly password to connect."), { dialog = "" }, withCode = true) { pw, code, done ->
            scope.launch {
                val e = withContext(Dispatchers.IO) { vault.connectCloud(pw.toCharArray(), code.ifBlank { null }) }
                acct = vault.account()
                done(e)
                if (e == null) { dialog = ""; msg = tr("Ledgerly Cloud is on ✓") }
            }
        }
        "password" -> ChangePasswordDialog({ dialog = "" }) { old, new, done ->
            scope.launch {
                val e = withContext(Dispatchers.IO) { vault.changePassword(old.toCharArray(), new.toCharArray()) }
                done(e)
                if (e == null) { dialog = ""; msg = tr("Password changed ✓ — use it for new backups too.") }
            }
        }
        "delete" -> {
            var cloudToo by remember { mutableStateOf(false) }
            var pw by remember { mutableStateOf("") }
            var err by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text(tr("Delete account?")) },
                text = {
                    Column {
                        Text(tr("Everything on this phone will be erased. Make a backup first if you might need it. This can't be undone."))
                        if (acct?.cloud == true) SwitchRow(tr("Also delete from Ledgerly Cloud"), "", cloudToo) { cloudToo = it }
                        Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                        if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { vault.checkPassword(pw.toCharArray()) }
                            if (!ok) { err = tr("Wrong password."); return@launch }
                            withContext(Dispatchers.IO) { vault.deleteEverything(cloudToo) }
                            dialog = ""; ctx.signOut()
                        }
                    }) { Text(tr("Delete everything"), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text(tr("Cancel")) } },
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
                Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
                if (withCode && needCode) { Text(tr("Two-step verification is on."), fontWeight = FontWeight.SemiBold); CodeField(code) { code = it } }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                busy = true; err = ""
                submit(pw, code) { e ->
                    busy = false
                    if (e == com.dronedirector.ledgerly.core.Vault.NEEDS_CODE) { needCode = true; err = "" } else err = e ?: ""
                }
            }, enabled = !busy) { Text(tr("Continue")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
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
        onDismissRequest = dismiss, title = { Text(tr("Change password")) },
        text = {
            Column {
                Field(tr("Current password"), old, { old = it }, isPassword = true, keyboard = KeyboardType.Password)
                Field(tr("New password"), new, { new = it }, isPassword = true, keyboard = KeyboardType.Password)
                Field(tr("Repeat new password"), new2, { new2 = it }, isPassword = true, keyboard = KeyboardType.Password)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                err = when { new.length < 8 -> tr("At least 8 characters."); new != new2 -> tr("The new passwords don't match."); else -> "" }
                if (err.isBlank()) { busy = true; submit(old, new) { e -> busy = false; err = e ?: "" } }
            }, enabled = !busy) { Text(tr("Change")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}

// ======================= security =======================

@Composable
fun SecurityScreen(ctx: Ctx) {
    val p = ctx.prefs
    val canLock = remember {
        ctx.platform.canAppLock
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Security & privacy"), tr("Your data is always encrypted on this phone"), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Sign-in protection")) {
                NavRow(Icons.Filled.Lock, tr("Two-step verification"), tr("Authenticator-app code when signing in to Ledgerly Cloud")) { ctx.nav.go(Route.TwoStep) }
                NavRow(Icons.Filled.Refresh, tr("Password recovery"), if (ctx.vault.recoveryQuestionsShown().isEmpty()) tr("Off") else tr("On — 3 security questions")) { ctx.nav.go(Route.Recovery) }
            }
            SectionCard(tr("App lock")) {
                val canBio = remember { ctx.platform.canBiometric }
                var pinDialog by remember { mutableStateOf(false) }
                var removePin by remember { mutableStateOf(false) }
                var patternDialog by remember { mutableStateOf(false) }
                var removePattern by remember { mutableStateOf(false) }
                Text(tr("When Ledgerly Pro has been fully closed, it always asks you to unlock when you open it again. Just minimizing it doesn't — unless you switch that on below."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SwitchRow(tr("Also lock when minimized"), tr("Ask to unlock every time you come back to Ledgerly Pro from another app or the taskbar"), p.appLock) {
                    p.putAppLock(it)
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(tr("Unlock with"), style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("App PIN"), style = MaterialTheme.typography.titleMedium)
                        Text(if (p.hasPin) tr("On — 4 to 8 digits, only for Ledgerly Pro") else tr("Works on every device, also without fingerprint"),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { pinDialog = true }) { Text(if (p.hasPin) tr("Change") else tr("Set PIN")) }
                    if (p.hasPin) TextButton(onClick = { removePin = true }) { Text(tr("Remove")) }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Unlock pattern"), style = MaterialTheme.typography.titleMedium)
                        Text(if (p.hasPattern) tr("On — draw it to unlock") else tr("Connect dots in your own order — quick and works on every device"),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { patternDialog = true }) { Text(if (p.hasPattern) tr("Change") else tr("Set pattern")) }
                    if (p.hasPattern) TextButton(onClick = { removePattern = true }) { Text(tr("Remove")) }
                }
                if (patternDialog) PatternSetupDialog({ patternDialog = false }) { seq -> p.setPattern(seq); patternDialog = false; ctx.platform.toast(tr("Unlock pattern saved ✓")) }
                if (removePattern) ConfirmDeleteDialog(ctx, tr("Remove the unlock pattern?"),
                    tr("The app lock keeps using the other unlock methods — your password always works."),
                    { removePattern = false }) { p.setPattern(null) }
                if (canBio) SwitchRow(tr("Fingerprint or face"), tr("Found on this device"), p.useBiometric) { p.putUseBiometric(it) }
                else Text(tr("Fingerprint / face: not available on this device — it won't be used here."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                if (canLock) SwitchRow(tr("Device screen lock"), tr("The PIN, pattern or password you use to unlock the device"), p.useDeviceLock) { p.putUseDeviceLock(it) }
                else if (!ctx.platform.isDesktop) Text(tr("Device screen lock: none is set up on this device."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                Text(tr("Your Ledgerly password always unlocks too. 5 wrong PINs or patterns in a row sign you out — then only your password opens the data."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (pinDialog) PinSetupDialog({ pinDialog = false }) { pin -> p.setPin(pin); pinDialog = false; ctx.platform.toast(tr("App PIN saved ✓")) }
                if (removePin) ConfirmDeleteDialog(ctx, tr("Remove the app PIN?"),
                    tr("The app lock keeps using the other unlock methods — your password always works."),
                    { removePin = false }) {
                    p.setPin(null)
                }
                if (p.appLock) {
                    Text(tr("Lock after it has been minimized for"), style = MaterialTheme.typography.bodyMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to (if (ctx.platform.isDesktop) tr("When minimized") else tr("Immediately")), 1 to tr("1 min"), 5 to tr("5 min"), 15 to tr("15 min"), 60 to tr("1 hour")).forEach { (m, l) ->
                            FilterChip(selected = p.lockAfterMin == m, onClick = { p.putLockAfter(m) }, label = { Text(l) })
                        }
                    }
                }
            }
            SectionCard(tr("Privacy")) {
                SwitchRow(tr("Hide amounts on overview screens"), tr("Shows ••• instead of totals — handy in public"), p.hideAmounts) { p.putHideAmounts(it) }
                var cleanTemp by remember { mutableStateOf(p.flag("cleanTemp")) }
                SwitchRow(tr("Delete temporary PDFs and exports"), tr("Copies made for sharing are deleted after an hour and when you sign out"), cleanTemp) {
                    cleanTemp = it; p.putFlag("cleanTemp", it)
                }
                if (ctx.platform.canBlockScreenshots) SwitchRow(tr("Block screenshots"), if (ctx.platform.isDesktop) tr("Also keeps the window out of screen recordings and screen sharing") else tr("Also hides Ledgerly in the recent-apps view"), p.blockScreenshots) { p.putBlockScreenshots(it) }
            }
            SectionCard(tr("How your data is protected")) {
                listOf(
                    tr("All business data is encrypted with AES-256 using a key that only your password can unlock."),
                    tr("Ledgerly Cloud only ever receives encrypted data — not even the server can read your invoices."),
                    tr("Backup files are encrypted with the password you choose when making them."),
                ).forEach { Row(Modifier.padding(vertical = 4.dp)) { Icon(Icons.Filled.Lock, null, tint = Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(it) } }
            }
        }
    }
}

// ======================= updates =======================

@Composable
fun UpdatesScreen(ctx: Ctx) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var msg by remember { mutableStateOf("") }
    val current = ctx.platform.versionCode

    fun check() {
        checking = true; msg = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { ctx.platform.latestRelease() }
            checking = false
            when {
                r == null -> msg = tr("Couldn't check right now. Try again when you're online.")
                r.versionCode > current -> ctx.update = r
                else -> { ctx.update = null; msg = tr("You have the latest version ✓") }
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Updates"), trf("Installed: {0}", ctx.platform.versionName), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val u = ctx.update
            if (u != null) {
                SectionCard(tr("New version")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Star, null, tint = Teal); Spacer(Modifier.width(8.dp))
                        Text(u.name, style = MaterialTheme.typography.titleLarge)
                    }
                    val mb = { b: Long -> String.format(java.util.Locale.US, "%.1f MB", b / 1_048_576.0) }
                    Text(
                        if (u.hasDelta) trf("Download: {0} — delta update (only what changed; full app {1})", mb(u.downloadSize), mb(u.sizeBytes))
                        else trf("Download: {0}", mb(u.sizeBytes)),
                        color = Teal, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (u.notes.isNotBlank()) Text(u.notes.replace("**", "").replace("## ", ""), modifier = Modifier.padding(vertical = 8.dp))
                    progress?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Teal); Text(trf("Downloading… {0}%", (it * 100).toInt())) }
                    Button(onClick = {
                        progress = 0f
                        scope.launch {
                            val f = runCatching { withContext(Dispatchers.IO) { ctx.platform.downloadUpdate(u) { p -> scope.launch { progress = p } } } }.getOrNull()
                            progress = null
                            if (f == null) msg = tr("Download failed. Check your connection and try again.") else ctx.platform.installUpdate(f)?.let { msg = tr(it) }
                        }
                    }, enabled = progress == null, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Download & install")) }
                    Text(tr("Your data stays safe — updates install over the current version."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            SectionCard(tr("Check for updates")) {
                if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = { check() }, enabled = !checking, shape = RoundedCornerShape(12.dp)) {
                    if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Refresh, null)
                    Spacer(Modifier.width(8.dp)); Text(tr("Check now"))
                }
                SwitchRow(tr("Check automatically"), tr("Looks for a new version each time the app opens"), ctx.prefs.autoUpdateCheck) { ctx.prefs.putAutoUpdateCheck(it) }
            }
            SectionCard(tr("About")) {
                Row { Icon(Icons.Filled.Info, null, tint = Teal); Spacer(Modifier.width(8.dp)); Text(tr("© Ledgerly Pro by Pixel Norma")) }
                Row(Modifier.padding(top = 6.dp)) { Icon(Icons.Filled.Build, null, tint = Teal); Spacer(Modifier.width(8.dp)); Text(trf("Version {0} (build {1})", ctx.platform.versionName, current)) }
            }
        }
    }
}

@Composable
private fun PaymentRemindersCard(ctx: Ctx) {
    val rem = ctx.platform.reminders ?: return
    var on by remember { mutableStateOf(rem.isOn()) }
    var before by remember { mutableStateOf(rem.daysBefore()) }
    var every by remember { mutableStateOf(rem.overdueEvery()) }
    val canNotify = rem.canNotify()
    val ask = rem.rememberAskPermission {}
    SectionCard(tr("Payment reminders")) {
        SwitchRow(tr("Remind me about unpaid invoices"), tr("A notification on this phone when an invoice is due or overdue"), on) {
            on = it; rem.setOn(it)
            if (it && !canNotify) ask()
        }
        if (on) {
            if (!canNotify) Text(tr("Notifications are blocked for Ledgerly — allow them in your phone's settings."), color = MaterialTheme.colorScheme.error)
            Text(tr("Before the due date"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to tr("Only on the day"), 1 to tr("1 day"), 2 to tr("2 days"), 3 to tr("3 days"), 7 to tr("1 week")).forEach { (d, l) ->
                    FilterChip(selected = before == d, onClick = { before = d; rem.setDaysBefore(d) }, label = { Text(l) })
                }
            }
            Text(tr("When overdue, remind me every"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to tr("Day"), 3 to tr("3 days"), 7 to tr("Week"), 14 to tr("2 weeks")).forEach { (d, l) ->
                    FilterChip(selected = every == d, onClick = { every = d; rem.setOverdueEvery(d) }, label = { Text(l) })
                }
            }
            Text(tr("Tap a notification to open the invoice and send the reminder e-mail below."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ======================= e-mail sending =======================

@Composable
fun EmailSettingsScreen(ctx: Ctx) {
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf("") }
    CompanyEditor(ctx, tr("E-mail sending")) { c, set ->
        val m = c.smtp
        fun sm(n: com.dronedirector.ledgerly.core.SmtpSettings) = set(c.copy(smtp = n))
        SectionCard(tr("Your mail account")) {
            Text(tr("Ledgerly sends invoices and reminders from your own e-mail address. For Gmail, Outlook and iCloud use an app password (made in your account's security settings)."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Field(tr("Your e-mail address"), m.fromEmail, { v ->
                val g = com.dronedirector.ledgerly.core.Smtp.guess(v.trim())
                sm(if (m.host.isBlank() || m.host == com.dronedirector.ledgerly.core.Smtp.guess(m.fromEmail)?.host) (g ?: m).copy(fromEmail = v.trim(), user = v.trim(), password = m.password, fromName = m.fromName, bccSelf = m.bccSelf)
                else m.copy(fromEmail = v.trim()))
            }, keyboard = KeyboardType.Email)
            Field(tr("Name shown to customers"), m.fromName, { sm(m.copy(fromName = it)) }, supporting = c.name)
            Field(tr("Password / app password"), m.password, { sm(m.copy(password = it)) }, isPassword = true)
        }
        SectionCard(tr("Server")) {
            Field(tr("SMTP server"), m.host, { sm(m.copy(host = it.trim())) })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(tr("Port"), m.port.toString(), { v -> v.toIntOrNull()?.let { sm(m.copy(port = it)) } }, Modifier.weight(1f), keyboard = KeyboardType.Number)
                Field(tr("User name"), m.user, { sm(m.copy(user = it.trim())) }, Modifier.weight(2f))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("starttls" to "STARTTLS (587)", "ssl" to "SSL (465)", "none" to tr("None")).forEach { (k, l) ->
                    FilterChip(selected = m.security == k, onClick = {
                        sm(m.copy(security = k, port = when (k) { "ssl" -> 465; "starttls" -> 587; else -> m.port }))
                    }, label = { Text(l) })
                }
            }
            SwitchRow(tr("Send me a copy"), tr("A blind copy of every e-mail goes to your own address"), m.bccSelf) { sm(m.copy(bccSelf = it)) }
            OutlinedButton(onClick = {
                testing = true; testMsg = ""
                scope.launch {
                    testMsg = withContext(Dispatchers.IO) {
                        runCatching { com.dronedirector.ledgerly.core.Mailer.test(m); trf("Test e-mail sent to {0} ✓", m.fromEmail) }
                            .getOrElse { tr(it.message ?: "Sending failed.") }
                    }
                    testing = false
                }
            }, enabled = m.configured && !testing, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text(if (testing) tr("Sending…") else tr("Send a test e-mail"))
            }
            if (testMsg.isNotBlank()) Text(testMsg, color = if (testMsg.endsWith("✓")) Teal else MaterialTheme.colorScheme.error)
        }
        SectionCard(tr("Seen by customer")) {
            SwitchRow(tr("Show when an e-mail is opened"), tr("Adds an invisible picture to e-mails, so Ledgerly can show “Seen” on the invoice. Some mail programs block pictures, so “not seen” isn't certain."),
                c.emailTracking) { set(c.copy(emailTracking = it)) }
        }
        SectionCard(tr("Automatic reminders")) {
            SwitchRow(tr("Send payment reminders automatically"), tr("Sent when you open Ledgerly Pro — your data is encrypted, so nothing can read it while the app is closed."), c.autoReminders) {
                set(c.copy(autoReminders = it))
            }
            if (c.autoReminders) {
                if (!m.configured) Text(tr("Set up your mail account above first."), color = MaterialTheme.colorScheme.error)
                Field(tr("First reminder, days after due date"), c.autoFirstAfterDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(autoFirstAfterDays = it.coerceIn(0, 120))) } }, keyboard = KeyboardType.Number)
                Field(tr("Then every (days)"), c.autoEveryDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(autoEveryDays = it.coerceIn(1, 120))) } }, keyboard = KeyboardType.Number)
                SwitchRow(tr("Friendly note before the due date"), tr("A polite “payment due soon” e-mail a few days before an invoice is due"), c.autoBeforeDue) { set(c.copy(autoBeforeDue = it)) }
                if (c.autoBeforeDue) Field(tr("Days before due date"), c.autoBeforeDays.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(autoBeforeDays = it.coerceIn(1, 30))) } }, keyboard = KeyboardType.Number)
                SwitchRow(tr("Firmer wording each time"), tr("“Reminder”, then “2nd reminder”, and the last one as “Final notice”"), c.autoEscalate) { set(c.copy(autoEscalate = it)) }
                Field(tr("At most this many reminders"), c.autoMaxCount.toString(), { v -> v.toIntOrNull()?.let { set(c.copy(autoMaxCount = it.coerceIn(1, 10))) } }, keyboard = KeyboardType.Number)
                SwitchRow(tr("Add reminder fee and late interest"), trf("Fee {0}, interest {1}% per month — set in Invoices & quotes → Late payment", fmtMoney(c.reminderFee, c.currency), com.dronedirector.ledgerly.core.fmtQty(c.lateInterestPct)),
                    c.autoAddFee) { set(c.copy(autoAddFee = it)) }
            }
        }
    }
}

// ======================= custom fields =======================

@Composable
fun CustomFieldsScreen(ctx: Ctx) {
    CompanyEditor(ctx, tr("Custom fields")) { c, set ->
        Text(tr("Add your own fields — e.g. “Flight permit no.” on documents or “Account manager” on customers. Fill them in when editing; they can be printed on the PDF."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf("document" to tr("On documents"), "customer" to tr("On customers")).forEach { (kind, title) ->
            SectionCard(title) {
                c.customFields.filter { it.appliesTo == kind }.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Field(tr("Label"), f.label, { v -> set(c.copy(customFields = c.customFields.map { if (it.id == f.id) it.copy(label = v) else it })) }, Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(f.onPdf, { v -> set(c.copy(customFields = c.customFields.map { if (it.id == f.id) it.copy(onPdf = v) else it })) })
                            Text(tr("On PDF"), style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { set(c.copy(customFields = c.customFields.filterNot { it.id == f.id })) }) { Icon(Icons.Filled.Close, tr("Remove")) }
                    }
                }
                TextButton(onClick = { set(c.copy(customFields = c.customFields + com.dronedirector.ledgerly.core.CustomField(appliesTo = kind))) }) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add field"))
                }
            }
        }
    }
}

/** Inputs for the custom fields of one kind ("customer" or "document"). */
@Composable
fun CustomFieldInputs(ctx: Ctx, kind: String, values: Map<String, String>, onChange: (Map<String, String>) -> Unit) {
    val fields = ctx.store.company.customFields.filter { it.appliesTo == kind && it.label.isNotBlank() }
    if (fields.isEmpty()) return
    SectionCard(tr("Custom fields")) {
        fields.forEach { f -> Field(f.label, values[f.id] ?: "", { onChange(values + (f.id to it)) }) }
    }
}

@Composable
private fun PinSetupDialog(dismiss: () -> Unit, save: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = dismiss,
        icon = { Icon(Icons.Filled.Lock, null) },
        title = { Text(tr("Choose an app PIN")) },
        text = {
            Column {
                Text(tr("4 to 8 digits. Use a different one than your phone's PIN."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Field(tr("PIN"), a, { v -> a = v.filter { it.isDigit() }.take(8); err = "" }, keyboard = KeyboardType.NumberPassword, isPassword = true)
                Field(tr("Repeat PIN"), b, { v -> b = v.filter { it.isDigit() }.take(8); err = "" }, keyboard = KeyboardType.NumberPassword, isPassword = true)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    a.length < 4 -> err = tr("The PIN needs at least 4 digits.")
                    a.toSet().size == 1 || "0123456789".contains(a) || "9876543210".contains(a) -> err = tr("Too easy to guess — avoid 1111 or 1234.")
                    a != b -> err = tr("The two PINs are not the same.")
                    else -> save(a)
                }
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}

// ======================= usage stats =======================

@Composable
fun UsageStatsScreen(ctx: Ctx) {
    val st = ctx.store
    val vault = ctx.vault
    var localBytes by remember { mutableStateOf(-1L) }
    LaunchedEffect(Unit) {
        localBytes = withContext(Dispatchers.IO) { st.dir.listFiles()?.sumOf { it.length() } ?: 0L }
        vault.refreshUsage()
    }
    fun mb(b: Long) = if (b >= 1_000_000_000L) String.format(java.util.Locale.US, "%.2f GB", b / 1e9) else String.format(java.util.Locale.US, "%.1f MB", b / 1e6)
    val year = LocalDate.now().year
    val inYear = { d: Long -> LocalDate.ofEpochDay(d).year == year }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Usage stats"), st.company.name, onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(trf("This year ({0})", year)) {
                com.dronedirector.ledgerly.core.DocType.entries.forEach { t ->
                    val n = st.docs.count { it.type == t && inYear(it.issueDate) }
                    if (n > 0) SumLine(t.pluralLabel, "$n")
                }
                SumLine(tr("Expenses and bills"), "${st.expenses.count { inYear(it.date) }}")
                SumLine(tr("Trips"), "${st.trips.count { inYear(it.date) }}")
                SumLine(tr("Hours logged"), fmtMinutes(st.times.filter { inYear(it.date) }.sumOf { it.minutes }))
                SumLine(tr("Payment links"), "${st.links.count { inYear(it.created) }}")
                SumLine(tr("E-mails sent"), "${st.docs.sumOf { d -> d.sent.count { java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).year == year } }}")
            }
            SectionCard(tr("All time")) {
                SumLine(tr("Customers and suppliers"), "${st.customers.size}")
                SumLine(tr("Documents"), "${st.docs.size}")
                SumLine(tr("Expenses and bills"), "${st.expenses.size}")
                SumLine(tr("Receipt photos"), "${st.expenses.sumOf { it.receiptPaths.size }}")
                SumLine(tr("Products & services"), "${st.products.size}")
                SumLine(tr("Projects"), "${st.projects.size}")
                SumLine(tr("Companies"), "${st.books.size}")
            }
            SectionCard(tr("Storage")) {
                SumLine(tr("On this device (photos and logo, encrypted)"), if (localBytes < 0) "…" else mb(localBytes))
                if (vault.account()?.cloud == true) SumLine(tr("Ledgerly Cloud"), when {
                    vault.cloudUsed < 0 -> "…"
                    vault.cloudQuota == null -> trf("{0} used · no limit", mb(vault.cloudUsed))
                    else -> trf("{0} of {1} used", mb(vault.cloudUsed), mb(vault.cloudQuota!!))
                }) else SumLine(tr("Ledgerly Cloud"), tr("Off"))
            }
        }
    }
}

// ======================= preferences =======================

@Composable
fun PreferencesScreen(ctx: Ctx) {
    val p = ctx.prefs
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Preferences"), tr("For this device"), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard(tr("Date format")) {
                val sample = LocalDate.now()
                com.dronedirector.ledgerly.core.Formats.datePatterns.forEach { f ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { p.putDatePattern(f); ctx.platform.restartUi() }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(p.datePattern == f, { p.putDatePattern(f); ctx.platform.restartUi() })
                        Text(sample.format(java.time.format.DateTimeFormatter.ofPattern(f)), Modifier.weight(1f))
                        Text(f, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(tr("Used in the app and on PDFs."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard(tr("Opening screen")) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("home" to tr("Home"), "sales" to tr("Sales"), "expenses" to tr("Expenses"), "customers" to tr("Customers"), "time" to tr("Time tracking")).forEach { (k, l) ->
                        FilterChip(p.openingScreen == k, { p.putOpeningScreen(k) }, label = { Text(l) })
                    }
                }
                Text(tr("Where Ledgerly Pro starts when you open it fresh."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard(tr("Image upload resolution")) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1200 to tr("Small"), 2000 to tr("Normal"), 3000 to tr("High"), 0 to tr("Original")).forEach { (v, l) ->
                        FilterChip(p.imageMaxSide == v, { p.putImageMaxSide(v) }, label = { Text(if (v > 0) "$l · ${v}px" else l) })
                    }
                }
                Text(tr("Receipt photos and pictures are resized to this before they're saved. Smaller saves cloud space; higher keeps fine print readable."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard(tr("Badges")) {
                SwitchRow(tr("Show badges"), tr("A quiet page of milestones and good habits under Settings. Nothing ever pops up. Switch off to hide it completely."), p.showBadges) { p.putShowBadges(it) }
            }
            if (!ctx.platform.isDesktop) SectionCard(tr("Full screen")) {
                SwitchRow(tr("Hide the Android bars"), tr("Swipe down from the top (or up from the bottom) to see them; tap the app and they hide again"), p.fullScreen) { p.putFullScreen(it) }
            }
            SectionCard(tr("Overview screens")) {
                SwitchRow(tr("Hide amounts on overview screens"), tr("Shows ••• instead of totals — handy in public"), p.hideAmounts) { p.putHideAmounts(it) }
            }
        }
    }
}

// ======================= taxes =======================

@Composable
fun TaxesScreen(ctx: Ctx) {
    CompanyEditor(ctx, tr("Taxes")) { c, set ->
        Text(tr("Your tax rates. The default is used on new lines; the others are one tap away on every line."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard(tr("Tax rates")) {
            c.taxRates.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Field(tr("Name"), t.name, { v -> set(c.copy(taxRates = c.taxRates.map { if (it.id == t.id) it.copy(name = v) else it })) }, Modifier.weight(1.4f))
                    Spacer(Modifier.width(8.dp))
                    NumField(tr("Rate"), t.rate, { v -> set(c.copy(taxRates = c.taxRates.map { if (it.id == t.id) it.copy(rate = v.coerceIn(0.0, 100.0)) else it })) }, Modifier.weight(1f), suffix = "%")
                    androidx.compose.material3.RadioButton(t.isDefault, {
                        set(c.copy(taxRates = c.taxRates.map { it.copy(isDefault = it.id == t.id) }, defaultTaxRate = t.rate))
                    })
                    IconButton(onClick = { if (c.taxRates.size > 1) set(c.copy(taxRates = c.taxRates.filterNot { it.id == t.id })) }) { Icon(Icons.Filled.Close, tr("Remove")) }
                }
            }
            Text(tr("● = default"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { set(c.copy(taxRates = c.taxRates + com.dronedirector.ledgerly.core.TaxRate(name = c.taxName, rate = 0.0))) }) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(tr("Add tax rate"))
            }
        }
        SectionCard(tr("Tax name & number")) {
            Field(tr("Tax name"), c.taxName, { set(c.copy(taxName = it)) })
            Field(tr("Tax ID label"), c.taxIdLabel, { set(c.copy(taxIdLabel = it)) })
            Field(trf("Your {0}", c.taxIdLabel), c.taxId, { set(c.copy(taxId = it)) })
        }
    }
}

// ======================= online payment =======================

@Composable
fun PaymentSettingsScreen(ctx: Ctx) {
    CompanyEditor(ctx, tr("Online payment")) { c, set ->
        Text(tr("Customers can pay straight from the invoice: the PDF shows QR codes and the e-mail has links. You mark the invoice paid when the money arrives."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard("MobilePay") {
            Field(tr("MobilePay number"), c.mobilePay, { set(c.copy(mobilePay = it)) }, keyboard = KeyboardType.Phone,
                supporting = tr("Your MobilePay phone number or MobilePay Box/Erhverv number"))
        }
        SectionCard("PayPal") {
            Field(tr("PayPal.me name"), c.payPalMe, { set(c.copy(payPalMe = it.trim())) }, supporting = tr("E.g. “dronedirector” for paypal.me/dronedirector"))
        }
        SectionCard(tr("Bank transfer QR")) {
            SwitchRow(tr("Show a bank-transfer QR code"), tr("Banking apps fill in account, amount and reference by scanning it"), c.bankQr) { set(c.copy(bankQr = it)) }
            if (c.iban.isBlank() || c.swift.isBlank()) Text(tr("Needs your IBAN and SWIFT/BIC in Company profile."), color = Amber)
            Text(tr("The QR standard (EPC / SEPA) only works for invoices in EUR. For DKK the bank details are printed as text."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(tr("On the PDF")) {
            SwitchRow(tr("Show online payment (QR codes)"), tr("MobilePay, PayPal and bank QR on unpaid invoices"), c.pdfShowPayOptions) { set(c.copy(pdfShowPayOptions = it)) }
        }
    }
}

// ======================= activation (placeholder) =======================

private fun formatKey(raw: String): String {
    val c = raw.uppercase().filter { it.isLetterOrDigit() }.take(20)
    return c.chunked(5).joinToString("-")
}

/** App activation. Any well-formed key is accepted for now; the licence server comes later. */
@Composable
fun ActivationScreen(ctx: Ctx) {
    val p = ctx.prefs
    val active = p.licenseKey.isNotBlank()
    var key by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val trialDays = 30
    val daysLeft = (trialDays - ((System.currentTimeMillis() - p.firstRun) / 86_400_000L)).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Activation"), "Ledgerly Pro", onBack = { ctx.nav.back() }) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (active) Icons.Filled.CheckCircle else Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(if (active) tr("Activated") else tr("Trial version"), style = MaterialTheme.typography.headlineSmall, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(if (active) trf("Since {0}", fmtDate(java.time.Instant.ofEpochMilli(p.activatedAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()))
                        else trf("{0} days left of the free trial", daysLeft), color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (active) {
                SectionCard(tr("Licence")) {
                    SumLine(tr("Product"), "Ledgerly Pro")
                    SumLine(tr("Product key"), p.licenseKey.take(5) + "-•••••-•••••-" + p.licenseKey.takeLast(5))
                    SumLine(tr("Licensed to"), ctx.vault.account()?.name ?: "")
                    SumLine(tr("This device"), p.deviceId)
                    OutlinedButton(onClick = { confirmOff = true }, Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp)) {
                        Text(tr("Deactivate on this device"))
                    }
                    Text(tr("Deactivate before moving Ledgerly Pro to another device."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                SectionCard(tr("Activate Ledgerly Pro")) {
                    Text(tr("Enter the product key from your purchase e-mail."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Field(tr("Product key"), key, { key = formatKey(it); err = "" }, supporting = "XXXXX-XXXXX-XXXXX-XXXXX")
                    if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        if (key.replace("-", "").length != 20) { err = tr("A product key has 20 letters and numbers."); return@Button }
                        busy = true
                        scope.launch {
                            kotlinx.coroutines.delay(900) // stands in for the licence server check
                            p.putLicense(key); busy = false; key = ""
                            ctx.platform.toast(tr("Ledgerly Pro is activated ✓"))
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White)) {
                        if (busy) { CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                        Text(if (busy) tr("Activating…") else tr("Activate"))
                    }
                }
                SectionCard(tr("What you get")) {
                    listOf(tr("All features, on phone, tablet and PC"), tr("Ledgerly Cloud sync and backups"), tr("Free updates"), tr("Support by e-mail")).forEach {
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Check, null, tint = Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(it)
                        }
                    }
                }
            }
            Text(trf("Device ID: {0}", p.deviceId), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirmOff) AlertDialog(
        onDismissRequest = { confirmOff = false },
        title = { Text(tr("Deactivate Ledgerly Pro on this device?")) },
        text = { Text(tr("Your data stays. You can activate again with your product key.")) },
        confirmButton = { TextButton(onClick = { p.putLicense(""); confirmOff = false }) { Text(tr("Deactivate"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(tr("Cancel")) } },
    )
}
