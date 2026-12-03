package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Cloud
import com.dronedirector.ledgerly.core.Roles
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun roleHelp(r: String) = when (r) {
    "owner" -> "Everything, including users and deleting the company"
    "admin" -> "Everything, including inviting and removing users"
    "accountant" -> "All bookkeeping, reports and settings — not users"
    "staff" -> "Make quotes, invoices, expenses and time — no reports"
    else -> "Can look at everything, can't change anything"
}

/** Settings → Users: share the active company with other people, each with a role. */
@Composable
fun UsersScreen(ctx: Ctx) {
    val st = ctx.store
    val vault = ctx.vault
    val info = st.activeBookInfo
    val shared = info?.shared == true
    val myRole = st.role
    val cloudOn = vault.account()?.cloud == true
    val scope = rememberCoroutineScope()
    var members by remember { mutableStateOf<List<Cloud.Member>?>(null) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var inviting by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Cloud.Member?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    fun act(block: () -> Unit, after: () -> Unit = {}) {
        busy = true; err = ""
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(block) }
            busy = false
            r.onSuccess { after(); reload++ }.onFailure { err = tr(it.message ?: "Something went wrong.") }
        }
    }
    LaunchedEffect(shared, reload) {
        if (shared && cloudOn) members = withContext(Dispatchers.IO) { runCatching { vault.members() }.getOrNull() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Users"), st.company.name.ifBlank { tr("Unnamed company") }, onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!cloudOn) {
                SectionCard {
                    Text(tr("Working together needs Ledgerly Cloud"), style = MaterialTheme.typography.titleMedium)
                    Text(tr("Each person signs in with their own Ledgerly Pro account. The company's data is shared end-to-end encrypted — only the people you invite can open it."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { ctx.nav.go(Route.Account) }, colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) { Text(tr("Turn on Ledgerly Cloud")) }
                }
                return@Column
            }
            SectionCard(tr("People with access")) {
                if (!shared) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                        Avatar(vault.account()?.name ?: "?", 36.dp); Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(vault.account()?.name ?: "", fontWeight = FontWeight.SemiBold)
                            Text(vault.myEmail + " · " + tr("Owner"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(tr("Only you use this company. Invite your accountant, a colleague or an assistant — they sign in with their own account and see this company in their company list."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val list = members
                    if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                    else list.forEach { m ->
                        val pending = m.userId == null || m.wrappedKey == null
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Avatar(m.email, 36.dp); Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.email, fontWeight = FontWeight.SemiBold)
                                Text(tr(Roles.label(m.role)) + if (pending) " · " + (if (m.userId == null) tr("Invited — waiting for them to create an account") else tr("Invited — access is given at the next sync")) else "",
                                    style = MaterialTheme.typography.bodyMedium, color = if (pending) Amber else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (Roles.canManageUsers(myRole) && m.role != "owner") {
                                var menu by remember(m.email) { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { menu = true }) { Text(tr("Role")) }
                                    DropdownMenu(menu, { menu = false }) {
                                        Roles.all.filter { it != "owner" }.forEach { r ->
                                            DropdownMenuItem(text = { Text(tr(Roles.label(r))) }, onClick = { menu = false; act({ vault.changeRole(m.email, r) }) })
                                        }
                                    }
                                }
                                IconButton(onClick = { removing = m }) { Icon(Icons.Filled.Delete, tr("Remove")) }
                            }
                        }
                    }
                }
                if (Roles.canManageUsers(myRole)) Button(onClick = { inviting = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
                    shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = androidx.compose.ui.graphics.Color.White)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text(tr("Invite someone"))
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Teal)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
            SectionCard(tr("Roles")) {
                Roles.all.forEach { r ->
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(tr(Roles.label(r)), Modifier.width(110.dp), fontWeight = FontWeight.SemiBold)
                        Text(tr(roleHelp(r)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, null, tint = Teal); Spacer(Modifier.width(10.dp))
                    Text(tr("Shared companies stay end-to-end encrypted: the company has its own key, which is locked separately for each person you invite. Ledgerly Cloud can't read it."),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (shared) {
                if (myRole == "owner") OutlinedButton(onClick = { confirmStop = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Stop sharing this company")) }
                else OutlinedButton(onClick = { confirmLeave = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text(tr("Leave this company")) }
            }
        }
    }

    if (inviting) {
        var email by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("accountant") }
        AlertDialog(
            onDismissRequest = { inviting = false },
            icon = { Icon(Icons.Filled.Person, null) },
            title = { Text(tr("Invite someone")) },
            text = {
                Column {
                    Field(tr("Their e-mail"), email, { email = it.trim() }, keyboard = KeyboardType.Email)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Roles.all.filter { it != "owner" }.forEach { r -> FilterChip(role == r, { role = r }, label = { Text(tr(Roles.label(r))) }) }
                    }
                    Text(tr(roleHelp(role)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Text(tr("They install Ledgerly Pro and sign in (or create an account) with this e-mail and Ledgerly Cloud on. The company then appears in their company list."),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val e = email; val r = role; inviting = false
                    var found = false
                    act({ found = vault.invite(e, r) }) {
                        ctx.platform.toast(if (found) trf("{0} now has access", e) else trf("Invitation saved — {0} gets access after creating an account", e))
                    }
                }, enabled = email.contains("@") && email.contains(".")) { Text(tr("Invite")) }
            },
            dismissButton = { TextButton(onClick = { inviting = false }) { Text(tr("Cancel")) } },
        )
    }
    removing?.let { m ->
        ConfirmDeleteDialog(ctx, trf("Remove {0}?", m.email), tr("They lose access to this company on all their devices."), { removing = null }) {
            act({ vault.removeMember(m.email) })
        }
    }
    if (confirmStop) ConfirmDeleteDialog(ctx, tr("Stop sharing this company?"),
        tr("Everyone you invited loses access. The company and all its data stay with you."), { confirmStop = false }) {
        info?.sharedId?.let { sid -> act({ vault.stopSharing(sid) }) }
    }
    if (confirmLeave) ConfirmDeleteDialog(ctx, tr("Leave this company?"),
        tr("It disappears from your account. The owner keeps all the data."), { confirmLeave = false }) {
        info?.sharedId?.let { sid -> act({ vault.leaveShared(sid) }) { ctx.nav.tab(Route.Home) } }
    }
}
