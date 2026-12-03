package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.CsvExport
import com.dronedirector.ledgerly.core.Doc
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Mailer
import com.dronedirector.ledgerly.core.Ubl
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import com.dronedirector.ledgerly.core.pdf.InvoiceLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private val timeFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
fun fmtTime(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(timeFmt)

/** Sends a document (or a reminder) straight from Ledgerly with the user's own mail account. */
@Composable
fun SendEmailDialog(ctx: Ctx, d: Doc, reminder: Boolean, dismiss: () -> Unit) {
    val st = ctx.store
    val cu = st.customer(d.customerId)
    var to by remember { mutableStateOf(cu?.email ?: "") }
    var subject by remember { mutableStateOf(Mailer.subject(st, d, reminder)) }
    var body by remember { mutableStateOf(Mailer.body(st, d, reminder)) }
    var addFee by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val co = st.company
    val canFee = reminder && (co.reminderFee > 0 || st.lateInterest(d) > 0)
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        icon = { Icon(Icons.Filled.Email, null) },
        title = { Text(if (reminder) tr("Send payment reminder") else trf("Send {0} {1}", d.type.label.lowercase(), d.number)) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Field(tr("To"), to, { to = it }, supporting = tr("Separate several addresses with a comma"))
                Field(tr("Subject"), subject, { subject = it })
                Field(tr("Message"), body, { body = it }, singleLine = false, minLines = 5)
                if (canFee) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(addFee, { addFee = it })
                    Text(tr("Add reminder fee and late interest to the invoice first"))
                }
                Text(trf("From {0} · the PDF is attached", co.smtp.fromEmail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (co.emailTracking) Text(tr("You'll see “Seen” when the customer opens it."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (!to.contains("@")) { err = tr("Enter an e-mail address."); return@Button }
                busy = true; err = ""
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            var doc = st.doc(d.id) ?: d
                            if (addFee) { doc = st.addReminderFee(doc); doc = st.addLateInterest(doc) }
                            val pdf = ctx.platform.invoicePdf(doc, st)
                            Mailer.sendDoc(st, doc, pdf, to.trim(), subject, body, reminder = reminder)
                        }
                    }
                    busy = false
                    res.onSuccess { ctx.platform.toast(trf("Sent to {0} ✓", to.trim())); dismiss() }
                        .onFailure { err = tr(it.message ?: "Sending failed.") }
                }
            }, enabled = !busy) {
                if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                Text(if (busy) tr("Sending…") else tr("Send"))
            }
        },
        dismissButton = {
            Row {
                if (!busy) TextButton(onClick = {
                    dismiss()
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ctx.platform.invoicePdf(d, st) }
                        ctx.platform.share(f, "application/pdf", subject = subject, text = body, email = to)
                    }
                }) { Text(tr("Other app…")) }
                TextButton(onClick = dismiss, enabled = !busy) { Text(tr("Cancel")) }
            }
        },
    )
}

/** E-mails sent for a document, with "Seen" status. */
@Composable
fun SentMailsCard(ctx: Ctx, d: Doc) {
    if (d.sent.isEmpty()) return
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(d.id) {
        if (d.sent.any { it.token.isNotBlank() && it.openedAt == 0L }) withContext(Dispatchers.IO) { Mailer.refreshSeen(ctx.store) }
    }
    SectionCard(tr("E-mails"), trailing = {
        if (d.sent.any { it.token.isNotBlank() && it.openedAt == 0L }) TextButton(onClick = {
            checking = true
            scope.launch { val n = withContext(Dispatchers.IO) { Mailer.refreshSeen(ctx.store) }; checking = false; if (n == 0) ctx.platform.toast(tr("Not opened yet")) }
        }, enabled = !checking) { Text(if (checking) tr("Checking…") else tr("Check seen")) }
    }) {
        d.sent.sortedByDescending { it.at }.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (m.openedAt > 0) Icons.Filled.CheckCircle else Icons.Filled.Email, null, tint = if (m.openedAt > 0) Green else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("${when (m.kind) { "reminder" -> tr("Reminder"); "notice" -> tr("Due-date note"); else -> tr("Sent") }}${if (m.auto) " (" + tr("automatic") + ")" else ""} · ${fmtTime(m.at)}", fontWeight = FontWeight.SemiBold)
                    Text(m.to, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    m.openedAt > 0 -> StatusPillText(trf("Seen {0}", fmtTime(m.openedAt)), Green)
                    m.token.isNotBlank() -> StatusPillText(tr("Not seen yet"), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun StatusPillText(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(50)) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Export a document as PDF, PNG, JPEG, e-invoice (Peppol UBL XML) or CSV lines. */
@Composable
fun ExportDialog(ctx: Ctx, d: Doc, dismiss: () -> Unit) {
    val st = ctx.store
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val base = InvoiceLayout.fileName(d).removeSuffix(".pdf")
    val save = ctx.platform.rememberSaveFile("application/octet-stream") { ok -> if (ok) ctx.platform.toast(tr("Saved ✓")) }
    val einvoice = d.type == DocType.INVOICE || d.type == DocType.CREDIT_NOTE

    fun make(kind: String, then: (String, String, ByteArray) -> Unit) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    when (kind) {
                        "pdf" -> Triple("$base.pdf", "application/pdf", ctx.platform.invoicePdf(d, st).readBytes())
                        "png", "jpg" -> {
                            val pdf = ctx.platform.invoicePdf(d, st)
                            val n = ctx.platform.pdfPageCount(pdf)
                            val jpeg = kind == "jpg"
                            val pages = (0 until n).map { ctx.platform.pdfPageImage(pdf, it, 2480, jpeg) ?: error("Couldn't make the picture.") }
                            if (n == 1) Triple("$base.$kind", if (jpeg) "image/jpeg" else "image/png", pages[0])
                            else {
                                val bo = ByteArrayOutputStream()
                                ZipOutputStream(bo).use { z -> pages.forEachIndexed { i, b -> z.putNextEntry(ZipEntry("$base-page${i + 1}.$kind")); z.write(b); z.closeEntry() } }
                                Triple("$base-$kind.zip", "application/zip", bo.toByteArray())
                            }
                        }
                        "xml" -> Triple("$base.xml", "application/xml", Ubl.xml(st, d).toByteArray())
                        else -> Triple("$base.csv", "text/csv", CsvExport.docLines(st, d).toByteArray())
                    }
                }
            }
            busy = false
            r.onSuccess { (name, mime, bytes) -> then(name, mime, bytes) }.onFailure { ctx.platform.toast(tr(it.message ?: "Export failed.")) }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        icon = { Icon(Icons.Filled.Share, null) },
        title = { Text(trf("Export {0}", d.number)) },
        text = {
            Column {
                val formats = buildList {
                    add(Triple("pdf", "PDF", tr("For e-mail and printing")))
                    add(Triple("png", "PNG", tr("Sharp picture — one per page")))
                    add(Triple("jpg", "JPEG", tr("Smaller picture — one per page")))
                    if (einvoice) add(Triple("xml", tr("E-invoice (XML)"), tr("Peppol BIS 3.0 / OIOUBL-ready UBL for NemHandel and accounting systems")))
                    add(Triple("csv", "CSV", tr("The lines as a spreadsheet")))
                }
                formats.forEach { (k, title, sub) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.SemiBold)
                            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { make(k) { name, _, bytes -> save(name, bytes) } }, enabled = !busy) { Text(tr("Save")) }
                        TextButton(onClick = { make(k) { name, mime, bytes -> ctx.platform.share(ctx.platform.workFile(name, bytes), mime, subject = "${d.type.label} ${d.number}") } }, enabled = !busy) { Text(tr("Share")) }
                    }
                }
                OutlinedButton(onClick = {
                    busy = true
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ctx.platform.invoicePdf(d, st) }
                        busy = false
                        ctx.platform.printPdf(f, "${d.type.label} ${d.number}")
                    }
                }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp)) {
                    Icon(PrintIcon, null); Spacer(Modifier.width(8.dp)); Text(tr("Print"))
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Teal)
            }
        },
        confirmButton = { TextButton(onClick = dismiss, enabled = !busy) { Text(tr("Close")) } },
    )
}

/** Turns a purchase order into a supplier bill; optionally adds the goods to stock. */
@Composable
fun ConvertPoDialog(ctx: Ctx, po: Doc, dismiss: () -> Unit) {
    val st = ctx.store
    val hasStock = po.items.any { li -> st.products.any { it.id == li.productId && it.trackStock } }
    var receive by remember { mutableStateOf(hasStock) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Goods received — make a bill")) },
        text = {
            Column {
                Text(trf("Creates an unpaid supplier bill for {0} with the same amount and due date.", po.number))
                if (hasStock) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(receive, { receive = it }); Text(tr("Add the items to stock"))
                }
            }
        },
        confirmButton = {
            Button(onClick = { val e = st.billFromPurchaseOrder(po, receive); dismiss(); ctx.nav.go(Route.ExpenseEdit(e.id)) }) { Text(tr("Make bill")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}
