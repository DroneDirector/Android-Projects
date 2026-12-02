package com.dronedirector.ledgerly.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Customer
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.fmtMoney

@Composable
fun CustomersScreen(ctx: Ctx) {
    var q by rememberSaveable { mutableStateOf("") }
    val st = ctx.store
    val cur = st.company.currency
    val list = st.customers.filter {
        q.isBlank() || it.name.contains(q, true) || it.email.contains(q, true) || it.contact.contains(q, true) || it.phone.contains(q)
    }.sortedBy { it.name.lowercase() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            HeroHeader("Customers", "${st.customers.size} in total")
            OutlinedTextField(
                q, { q = it }, placeholder = { Text("Search name, e-mail or phone") },
                leadingIcon = { Icon(Icons.Filled.Search, null) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
            if (list.isEmpty()) {
                EmptyState(Icons.Filled.Person, "No customers yet", "Add customers once and pick them on any invoice, quote or proposal.")
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp)) {
                    items(list, key = { it.id }) { c ->
                        val open = st.docs.filter { it.customerId == c.id && it.type == DocType.INVOICE && it.status == DocStatus.SENT }.sumOf { it.balance }
                        Card(
                            Modifier.animateItem().fillMaxWidth().padding(vertical = 5.dp).clickable { ctx.nav.go(Route.CustomerView(c.id)) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(c.name)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(c.email.ifBlank { c.phone.ifBlank { c.address.substringBefore("\n") } },
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                if (open > 0.005) Text(if (ctx.prefs.hideAmounts) "•••" else fmtMoney(open, cur), fontWeight = FontWeight.Bold, color = Amber)
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { ctx.nav.go(Route.CustomerEdit(null)) },
            icon = { Icon(Icons.Filled.Add, null) }, text = { Text("New customer") },
            containerColor = Navy, contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        )
    }
}

@Composable
fun CustomerViewScreen(ctx: Ctx, id: String) {
    val st = ctx.store
    val c = st.customer(id) ?: run { Box(Modifier.fillMaxSize()); return }
    val docs = st.docs.filter { it.customerId == id }.sortedByDescending { it.issueDate }
    val invoices = docs.filter { it.type == DocType.INVOICE && it.status != DocStatus.CANCELLED && it.status != DocStatus.DRAFT }
    val cur = st.company.currency
    var confirmDelete by remember { mutableStateOf(false) }
    val context = ctx.activity

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(c.name, c.contact, onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { ctx.nav.go(Route.CustomerEdit(c.id)) }) { Icon(Icons.Filled.Edit, "Edit", tint = Color.White) }
        }) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (c.email.isNotBlank()) OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + c.email)))
                }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Icon(Icons.Filled.Email, null); Spacer(Modifier.width(6.dp)); Text("E-mail") }
                if (c.phone.isNotBlank()) OutlinedButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.phone)))
                }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Icon(Icons.Filled.Phone, null); Spacer(Modifier.width(6.dp)); Text("Call") }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Invoiced", invoices.sumOf { it.total }, cur, Icons.Filled.Check, Navy, Modifier.weight(1f), hidden = ctx.prefs.hideAmounts)
                StatCard("Outstanding", invoices.sumOf { it.balance }, cur, Icons.Filled.Person, Amber, Modifier.weight(1f), hidden = ctx.prefs.hideAmounts)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { ctx.nav.go(Route.DocEdit(null, DocType.INVOICE, c.id)) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("New invoice") }
                OutlinedButton(onClick = { ctx.nav.go(Route.DocEdit(null, DocType.QUOTE, c.id)) }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("New quote") }
            }
            SectionCard("Details") {
                listOf("Contact" to c.contact, "E-mail" to c.email, "Phone" to c.phone, "Address" to c.address,
                    "${st.company.taxIdLabel} / tax ID" to c.taxId, "Notes" to c.notes)
                    .filter { it.second.isNotBlank() }
                    .forEach { (k, v) ->
                        Column(Modifier.padding(vertical = 5.dp)) {
                            Text(k, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(v)
                        }
                    }
            }
            SectionCard("History") {
                if (docs.isEmpty()) Text("Nothing yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                docs.forEach { DocRow(ctx, it) }
            }
            TextButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                Text("Delete customer", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete ${c.name}?") },
        text = {
            Text(if (docs.isEmpty()) "This can't be undone."
            else "This customer has ${docs.size} documents. They stay in your records, but will show “No customer”. This can't be undone.")
        },
        confirmButton = { TextButton(onClick = { confirmDelete = false; st.deleteCustomer(c.id); ctx.nav.back() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
fun CustomerEditScreen(ctx: Ctx, id: String?) {
    val st = ctx.store
    val saver = remember { Saver<Customer, String>(save = { st.customerToJson(it) }, restore = { st.customerFromJson(it) }) }
    var c by rememberSaveable(stateSaver = saver) { mutableStateOf(id?.let { st.customer(it) } ?: Customer()) }
    var err by remember { mutableStateOf("") }
    fun save() {
        if (c.name.isBlank()) { err = "Please enter a name."; return }
        st.saveCustomer(c); ctx.nav.back()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(if (id == null) "New customer" else "Edit customer", c.name, onBack = { ctx.nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Icons.Filled.Check, "Save", tint = Color.White) }
        })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard("Customer") {
                Field("Company or full name", c.name, { c = c.copy(name = it) })
                Field("Contact person", c.contact, { c = c.copy(contact = it) })
                Field("${st.company.taxIdLabel} / tax ID", c.taxId, { c = c.copy(taxId = it) })
            }
            SectionCard("Contact") {
                Field("E-mail", c.email, { c = c.copy(email = it.trim()) }, keyboard = KeyboardType.Email)
                Field("Phone", c.phone, { c = c.copy(phone = it) }, keyboard = KeyboardType.Phone)
                Field("Address", c.address, { c = c.copy(address = it) }, singleLine = false, minLines = 3)
            }
            SectionCard("Notes") {
                Field("Private notes (not shown on documents)", c.notes, { c = c.copy(notes = it) }, singleLine = false, minLines = 2)
            }
            if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            Button(onClick = { save() }, Modifier.fillMaxWidth().height(52.dp).navigationBarsPadding(), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text("Save customer") }
            Spacer(Modifier.height(20.dp))
        }
    }
}
