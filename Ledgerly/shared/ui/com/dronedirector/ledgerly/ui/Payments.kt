package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.PayOptions
import com.dronedirector.ledgerly.core.PaymentLink
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import java.time.LocalDate

/** A QR code drawn on screen. */
@Composable
fun QrCode(content: String, modifier: Modifier = Modifier.size(160.dp)) {
    val m = remember(content) { runCatching { PayOptions.qr(content) }.getOrNull() } ?: return
    Canvas(modifier.background(Color.White).padding(8.dp)) {
        val cell = size.minDimension / m.size
        for (y in m.indices) for (x in m[y].indices) if (m[y][x])
            drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
    }
}

/** MobilePay / PayPal / bank QR for an amount, with share buttons. */
@Composable
fun PayOptionsCard(ctx: Ctx, amount: Double, currency: String, ref: String, text: String) {
    val co = ctx.store.company
    val opts = PayOptions.options(co, amount, currency, ref, text)
    if (opts.isEmpty()) {
        SectionCard(tr("Pay online")) {
            Text(tr("Add MobilePay, PayPal or your IBAN in Settings → Online payment, and customers can pay with one tap."), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { ctx.nav.go(Route.PaymentSettings) }) { Text(tr("Set up online payment")) }
        }
        return
    }
    SectionCard(tr("Pay online")) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            opts.forEach { o ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(170.dp)) {
                    o.qr?.let { QrCode(it, Modifier.size(150.dp).clip(RoundedCornerShape(8.dp))) }
                    Text(tr(o.title), fontWeight = FontWeight.Bold)
                    Text(o.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    o.link?.let { l -> TextButton(onClick = { ctx.platform.copyText(o.title, l); ctx.platform.toast(tr("Link copied")) }) { Text(tr("Copy link")) } }
                }
            }
        }
        val share = buildString {
            append(text).append(" — ").append(fmtMoney(amount, currency)).append("\n")
            opts.forEach { o -> append("\n").append(o.title).append(": ").append(o.link ?: o.detail) }
        }
        OutlinedButton(onClick = { ctx.platform.share(ctx.platform.workFile("payment-$ref.txt", share.toByteArray()), "text/plain", subject = text, text = share) },
            Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text(tr("Share payment request")) }
    }
}

// ======================= payment links =======================

@Composable
fun PaymentLinksScreen(ctx: Ctx) {
    val st = ctx.store
    var showPaid by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PaymentLink?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val list = st.links.filter { it.paid == showPaid }.sortedByDescending { it.created }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader(tr("Payment links"), trf("{0} open", st.links.count { !it.paid }), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
                Spacer(Modifier.height(10.dp))
                Text(tr("Ask for money without an invoice — a link and QR code for MobilePay, PayPal or bank transfer."), color = Color.White.copy(alpha = 0.8f))
                Spacer(Modifier.height(10.dp))
                HeaderChips(listOf(tr("Open") to false, tr("Paid") to true), showPaid) { showPaid = it }
            }
            if (list.isEmpty()) EmptyState(Icons.Filled.Share, if (showPaid) tr("No paid links") else tr("No payment links yet"),
                tr("Make one for a deposit, a quick job or anything you want paid now."))
            else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp)) {
                items(list, key = { it.id }) { l ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { viewing = l.id }, shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.description.ifBlank { l.number }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOfNotNull(l.number, st.customer(l.customerId)?.name, fmtDate(l.created)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(l.amount, l.currency), fontWeight = FontWeight.Bold)
                                StatusPill(if (l.paid) "Paid" else "Sent")
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { editing = PaymentLink(number = st.nextLinkNumber(), currency = st.company.currency) }, icon = { Icon(Icons.Filled.Add, null) },
            text = { Text(tr("New payment link")) }, containerColor = Navy, contentColor = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
    editing?.let { l0 ->
        var l by remember(l0.id) { mutableStateOf(l0) }
        var pick by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (st.links.any { it.id == l0.id }) tr("Edit payment link") else tr("New payment link")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Field(tr("What is it for?"), l.description, { l = l.copy(description = it) })
                    NumField(tr("Amount"), l.amount, { l = l.copy(amount = it) }, Modifier.fillMaxWidth(), suffix = l.currency)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf(st.company.currency) + Currencies.filter { it != st.company.currency }).take(6).forEach { c ->
                            FilterChip(l.currency == c, { l = l.copy(currency = c) }, label = { Text(c) })
                        }
                    }
                    OutlinedButton(onClick = { pick = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                        Text(st.customer(l.customerId)?.name ?: tr("Customer (optional)"))
                    }
                }
            },
            confirmButton = { Button(onClick = { st.saveLink(l); editing = null; viewing = l.id }, enabled = l.amount > 0) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(tr("Cancel")) } },
        )
        if (pick) CustomerPicker(ctx, { pick = false }) { c -> l = l.copy(customerId = c.id); pick = false }
    }
    viewing?.let { id ->
        val l = st.links.firstOrNull { it.id == id } ?: run { viewing = null; return }
        var del by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { viewing = null },
            title = { Text("${l.number} · ${fmtMoney(l.amount, l.currency)}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (l.paid) Text(trf("Paid {0}", fmtDate(l.paidDate)), color = Green, fontWeight = FontWeight.Bold)
                    PayOptionsCard(ctx, l.amount, l.currency, l.number, l.description.ifBlank { st.company.name })
                }
            },
            confirmButton = {
                if (!l.paid) Button(onClick = { st.saveLink(l.copy(paid = true, paidDate = today())); viewing = null }) { Icon(Icons.Filled.Done, null); Text(tr("Mark paid")) }
                else TextButton(onClick = { st.saveLink(l.copy(paid = false, paidDate = null)) }) { Text(tr("Mark as unpaid")) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { editing = l; viewing = null }) { Text(tr("Edit")) }
                    TextButton(onClick = { del = true }) { Text(tr("Delete"), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { viewing = null }) { Text(tr("Close")) }
                }
            },
        )
        if (del) ConfirmDeleteDialog(ctx, trf("Delete {0}?", l.number), tr("This can't be undone."), { del = false }) { st.deleteLink(l.id); viewing = null }
    }
}

// ======================= payments received =======================

private data class Received(val date: Long, val amount: Double, val currency: String, val method: String, val what: String, val who: String, val docId: String?)

@Composable
fun PaymentsReceivedScreen(ctx: Ctx) {
    val st = ctx.store
    var year by rememberSaveable { mutableStateOf(LocalDate.now().year) }
    val all = st.docs.filter { it.type.isSale }.flatMap { d ->
        d.payments.filter { it.creditNoteId.isBlank() }.map { p -> Received(p.date, p.amount, d.currency, p.method, "${d.type.label} ${d.number}", st.customer(d.customerId)?.name ?: "", d.id) }
    } + st.links.filter { it.paid }.map { l -> Received(l.paidDate ?: l.created, l.amount, l.currency, l.method.ifBlank { tr("Payment link") }, l.number, st.customer(l.customerId)?.name ?: l.description, null) }
    val list = all.filter { LocalDate.ofEpochDay(it.date).year == year }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize()) {
        HeroHeader(tr("Payments received"), "$year", onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
            Spacer(Modifier.height(10.dp))
            Text(tr("RECEIVED"), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            if (ctx.prefs.hideAmounts) Text("•••••", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            else AnimatedMoney(list.filter { it.currency == st.company.currency }.sumOf { it.amount }, st.company.currency, MaterialTheme.typography.headlineLarge, Color.White)
            Spacer(Modifier.height(10.dp))
            HeaderChips((LocalDate.now().year downTo LocalDate.now().year - 4).map { "$it" to it }, year) { year = it }
        }
        if (list.isEmpty()) EmptyState(Icons.Filled.Done, tr("No payments this year"), tr("Payments you record on invoices, sales receipts and payment links show up here."))
        else LazyColumn(contentPadding = PaddingValues(16.dp)) {
            items(list) { r ->
                Row(Modifier.fillMaxWidth().clickable(enabled = r.docId != null) { r.docId?.let { ctx.nav.go(Route.DocView(it)) } }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(r.who.ifBlank { "?" }, 38.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.who.ifBlank { r.what }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${fmtDate(r.date)} · ${r.what} · ${tr(r.method)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(r.amount, r.currency), fontWeight = FontWeight.Bold, color = Green)
                }
            }
        }
    }
}
