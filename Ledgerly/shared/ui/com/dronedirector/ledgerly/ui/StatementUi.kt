package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Customer
import com.dronedirector.ledgerly.core.Smtp
import com.dronedirector.ledgerly.core.Statement
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.pdf.StatementLayout
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Customer statement: pick a period, then share, print or e-mail the PDF. */
@Composable
fun StatementDialog(ctx: Ctx, c: Customer, dismiss: () -> Unit) {
    val st = ctx.store
    val now = LocalDate.now()
    val periods = listOf(
        tr("This year") to (LocalDate.of(now.year, 1, 1).toEpochDay() to today()),
        tr("Last 12 months") to (now.minusMonths(12).toEpochDay() to today()),
        tr("Last month") to (now.minusMonths(1).withDayOfMonth(1).toEpochDay() to now.withDayOfMonth(1).toEpochDay() - 1),
        tr("Last year") to (LocalDate.of(now.year - 1, 1, 1).toEpochDay() to LocalDate.of(now.year - 1, 12, 31).toEpochDay()),
        tr("Everything") to (0L to today()),
    )
    var sel by remember { mutableStateOf(0) }
    val (from, to) = periods[sel].second
    val r = remember(sel, st.docs) { Statement.build(st, c, from, to) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val canMail = st.company.smtp.configured && c.email.contains("@")

    fun pdf(then: (java.io.File) -> Unit) {
        busy = true
        scope.launch {
            val f = runCatching { withContext(Dispatchers.IO) { StatementLayout.write(ctx.platform.pdf, ctx.platform.workDir, st, r) } }.getOrNull()
            busy = false
            if (f == null) msg = tr("Couldn't make the PDF.") else then(f)
        }
    }

    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(tr("Customer statement")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Every invoice, credit note and payment for this customer, with a running balance and the invoices still open."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    periods.forEachIndexed { i, p -> FilterChip(selected = sel == i, onClick = { sel = i }, label = { Text(p.first) }) }
                }
                Row { Text(tr("Transactions"), Modifier.weight(1f)); Text("${r.entries.size}") }
                Row { Text(tr("Open invoices"), Modifier.weight(1f)); Text("${r.open.size}") }
                Row {
                    Text(tr("Amount due"), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(r.closing, r.currency), fontWeight = FontWeight.Bold)
                }
                if (r.skippedOtherCurrency > 0) Text(trf("{0} documents in other currencies are not included.", r.skippedOtherCurrency),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (msg.isNotBlank()) Text(msg, color = if (msg.endsWith("✓")) Teal else MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = { pdf { f -> ctx.platform.share(f, "application/pdf", subject = Statement.emailSubject(st, r), email = c.email) } }, modifier = Modifier.weight(1f)) { Text(tr("Share PDF")) }
                    OutlinedButton(enabled = !busy, onClick = { pdf { f -> ctx.platform.printPdf(f, Statement.emailSubject(st, r)) } }, modifier = Modifier.weight(1f)) { Text(tr("Print")) }
                }
                if (canMail) Button(enabled = !busy, onClick = {
                    pdf { f ->
                        busy = true
                        scope.launch {
                            val ok = runCatching {
                                withContext(Dispatchers.IO) {
                                    val co = st.company
                                    Smtp.send(co.smtp, listOf(c.email), Statement.emailSubject(st, r), Statement.emailBody(st, r),
                                        Smtp.html(Statement.emailBody(st, r), null), listOf(Smtp.Attachment(f.name, "application/pdf", f.readBytes())),
                                        bcc = if (co.smtp.bccSelf) listOf(co.smtp.fromEmail) else emptyList())
                                }
                            }
                            busy = false
                            if (ok.isSuccess) { st.record("Sent by e-mail", "Statement", "${c.name} · ${fmtMoney(r.closing, r.currency)} → ${c.email}", c.id); msg = trf("Sent to {0} ✓", c.email) }
                            else msg = ok.exceptionOrNull()?.message ?: tr("Couldn't send the e-mail.")
                        }
                    }
                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(contentColor = Color.White)) { Text(trf("E-mail to {0}", c.email)) }
            }
        },
        confirmButton = { TextButton(onClick = dismiss) { Text(tr("Close")) } },
    )
}
