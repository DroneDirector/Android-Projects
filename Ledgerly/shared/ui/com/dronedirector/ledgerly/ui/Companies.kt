package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Book
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

/** Makes [id] the active company and goes to its home screen. */
fun Ctx.switchCompany(id: String) {
    if (id == store.activeBook) return
    store.switchCompany(id)
    nav.tab(Route.Home)
    platform.toast(trf("Now working in {0}", store.company.name.ifBlank { tr("Unnamed company") }))
}

/** Header shortcut (next to Reports and Sync): pick the company to work in. Shown when several companies are on. */
@Composable
fun CompanySwitcherButton(ctx: Ctx) {
    val st = ctx.store
    if (!st.multiCompany) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Filled.AccountBox, tr("Switch company"), tint = Color.White) }
        DropdownMenu(open, { open = false }) {
            st.companies.forEach { b ->
                val active = b.id == st.activeBook
                DropdownMenuItem(
                    text = { Text(b.name.ifBlank { tr("Unnamed company") }, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal) },
                    leadingIcon = { Avatar(b.name.ifBlank { "?" }, 28.dp) },
                    trailingIcon = { if (active) Icon(Icons.Filled.CheckCircle, null, tint = Teal) },
                    onClick = { open = false; ctx.switchCompany(b.id) },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text(tr("Manage companies…")) }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                onClick = { open = false; ctx.nav.go(Route.Companies) })
        }
    }
}

@Composable
fun CompaniesScreen(ctx: Ctx) {
    val st = ctx.store
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Book?>(null) }
    var deleting by remember { mutableStateOf<Book?>(null) }
    val list = st.companies
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Companies"), trf("{0} of {1}", list.size, Store.MAX_COMPANIES), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Several companies"), style = MaterialTheme.typography.titleMedium)
                        Text(trf("Keep up to {0} companies in one account — each with its own customers, invoices, expenses, settings and logo.", Store.MAX_COMPANIES),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(st.multiCompany, { st.putMultiCompany(it) })
                }
            }
            if (st.multiCompany) {
                SectionCard(tr("Work in")) {
                    list.forEach { b ->
                        val active = b.id == st.activeBook
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (active) Teal.copy(alpha = 0.10f) else Color.Transparent)
                                .clickable { ctx.switchCompany(b.id) }.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(b.name.ifBlank { "?" })
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(b.name.ifBlank { tr("Unnamed company") }, style = MaterialTheme.typography.titleMedium)
                                Text((if (active) tr("Active — you're working in this one") else tr("Tap to switch")) +
                                    if (b.shared) " · " + trf("Shared · {0}", tr(com.dronedirector.ledgerly.core.Roles.label(b.role))) else "",
                                    style = MaterialTheme.typography.bodyMedium, color = if (active) Teal else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!b.shared || b.role == "owner" || b.role == "admin") IconButton(onClick = { renaming = b }) { Icon(Icons.Filled.Edit, tr("Rename")) }
                            if (!active && !b.shared) IconButton(onClick = { deleting = b }) { Icon(Icons.Filled.Delete, tr("Delete")) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { adding = true }, enabled = list.size < Store.MAX_COMPANIES,
                        modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White),
                    ) {
                        Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp))
                        Text(if (list.size < Store.MAX_COMPANIES) tr("Add company") else trf("Maximum {0} companies", Store.MAX_COMPANIES))
                    }
                }
                Text(tr("Tip: switch quickly with the company button at the top of the Home screen."),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (list.size > 1) {
                Text(trf("You have {0} companies. Switch this on again to see and use them — nothing has been deleted.", list.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (adding) {
        var name by remember { mutableStateOf("") }
        var copy by remember { mutableStateOf(true) }
        var switchNow by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(tr("New company")) },
            text = {
                Column {
                    Field(tr("Company name"), name, { name = it })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(copy, { copy = it }); Text(tr("Copy settings (tax, templates, e-mail texts) from the current company"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(switchNow, { switchNow = it }); Text(tr("Switch to it now"))
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val id = st.addCompany(name.trim(), copy)
                    adding = false
                    if (id != null && switchNow) { ctx.switchCompany(id); ctx.nav.go(Route.Company) }
                }, enabled = name.isNotBlank()) { Text(tr("Add")) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(tr("Cancel")) } },
        )
    }
    renaming?.let { b ->
        var name by remember(b.id) { mutableStateOf(b.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(tr("Rename company")) },
            text = { Field(tr("Company name"), name, { name = it }) },
            confirmButton = { Button(onClick = { st.renameCompany(b.id, name.trim()); renaming = null }, enabled = name.isNotBlank()) { Text(tr("Save")) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(tr("Cancel")) } },
        )
    }
    deleting?.let { b ->
        ConfirmDeleteDialog(ctx, trf("Delete {0}?", b.name.ifBlank { tr("Unnamed company") }),
            tr("All of this company's customers, invoices, expenses and settings are deleted. This can't be undone — make a backup first if you're unsure."),
            { deleting = null }) { st.deleteCompany(b.id) }
    }
}
