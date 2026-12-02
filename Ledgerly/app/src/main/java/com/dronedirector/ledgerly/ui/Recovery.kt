package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.android.Vault
import com.dronedirector.ledgerly.core.Cloud
import com.dronedirector.ledgerly.core.RecoveryKeys
import com.dronedirector.ledgerly.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ======================= choosing the 3 questions =======================

/** Pick 3 different questions and answer them. Calls [onSave] with (question, answer) pairs. */
@Composable
fun QuestionsEditor(busy: Boolean, saveLabel: String, onSave: (List<Pair<String, String>>) -> Unit, secondary: @Composable () -> Unit = {}) {
    val questions = remember { mutableStateListOf("", "", "") }
    val answers = remember { mutableStateListOf("", "", "") }
    var picking by remember { mutableStateOf(-1) }
    var custom by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    Column {
        (0..2).forEach { i ->
            Text(trf("Question {0}", i + 1), style = MaterialTheme.typography.labelLarge, color = Teal, modifier = Modifier.padding(top = 10.dp))
            OutlinedButton(onClick = { picking = i }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text(questions[i].ifBlank { tr("Choose a question…") }, Modifier.fillMaxWidth())
            }
            Field(tr("Your answer"), answers[i], { answers[i] = it })
        }
        Text(tr("Answers ignore upper/lower case and extra spaces. Choose answers only you know."),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                err = when {
                    questions.any { it.isBlank() } -> tr("Choose all 3 questions.")
                    questions.toSet().size < 3 -> tr("Choose 3 different questions.")
                    answers.any { it.trim().length < 2 } -> tr("Answer all 3 questions.")
                    else -> ""
                }
                if (err.isBlank()) onSave(questions.indices.map { questions[it] to answers[it] })
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text(saveLabel)
        }
        secondary()
    }

    if (picking >= 0) AlertDialog(
        onDismissRequest = { picking = -1 },
        title = { Text(tr("Choose a question")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                RecoveryKeys.QUESTIONS.map { tr(it) }.filter { it !in questions || it == questions[picking] }.forEach { q ->
                    Text(q, Modifier.fillMaxWidth().clickable { questions[picking] = q; picking = -1 }.padding(vertical = 12.dp))
                    HorizontalDivider()
                }
                Text(tr("Or write your own:"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                Field(tr("Your own question"), custom, { custom = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { if (custom.isNotBlank()) { questions[picking] = custom.trim().let { if (it.endsWith("?")) it else "$it?" }; custom = "" }; picking = -1 }) {
                Text(if (custom.isNotBlank()) tr("Use my question") else tr("Close"))
            }
        },
    )
}

/** The 6-digit authenticator code field. */
@Composable
fun CodeField(code: String, onChange: (String) -> Unit) {
    Field(tr("6-digit code from your authenticator app"), code, { onChange(it.filter(Char::isDigit).take(6)) }, keyboard = KeyboardType.NumberPassword)
}

// ======================= forgot password (signed out) =======================

@Composable
fun ForgotPassword(vault: Vault, onReady: (Store) -> Unit, back: () -> Unit) {
    val acct = remember { vault.account() }
    val localOnly = acct != null && !acct.cloud
    var email by remember { mutableStateOf(acct?.email ?: "") }
    var questions by remember { mutableStateOf<List<Cloud.RecoveryQuestion>?>(null) }
    var chosen by remember { mutableStateOf(0) }
    var answer by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var stay by remember { mutableStateOf(true) }
    var needCode by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // Local-only accounts: the questions are on this phone.
    LaunchedEffect(Unit) {
        if (localOnly) questions = vault.recoveryQuestionsShown().map { Cloud.RecoveryQuestion(it, "", "", 0) }
    }

    GlassCard {
        Text(tr("Forgot password"), style = MaterialTheme.typography.titleLarge)
        Text(tr("Answer one of your security questions and choose a new password."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        val qs = questions
        when {
            needCode -> {
                Text(tr("Two-step verification is on for this account."), fontWeight = FontWeight.SemiBold)
                CodeField(code) { code = it }
            }
            localOnly && qs.isNullOrEmpty() -> {
                Text(tr("Password recovery wasn't set up for this account, so the data can only be opened with the password — or restored from a backup file."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            qs == null -> {
                Field("E-mail", email, { email = it.trim() }, keyboard = KeyboardType.Email)
            }
            else -> {
                qs.forEachIndexed { i, q ->
                    Row(Modifier.fillMaxWidth().clickable { chosen = i }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = chosen == i, onClick = { chosen = i })
                        Text(q.question)
                    }
                }
                Field(tr("Your answer"), answer, { answer = it })
                Field(tr("New password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password, supporting = tr("At least 8 characters"))
                Field(tr("Repeat new password"), pw2, { pw2 = it }, isPassword = true, keyboard = KeyboardType.Password)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(stay, { stay = it }); Spacer(Modifier.width(8.dp)); Text(tr("Stay signed in"))
                }
            }
        }
        if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp))
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 6.dp), color = Teal)

        if (!(localOnly && qs.isNullOrEmpty())) Button(
            onClick = {
                err = ""
                if (qs == null) {
                    if (!email.contains("@")) { err = "Enter your account's e-mail."; return@Button }
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) { vault.cloudRecoveryQuestions(email) }
                            .onSuccess { questions = it }.onFailure { err = it.message ?: tr("Couldn't load the questions.") }
                        busy = false
                    }
                    return@Button
                }
                if (!needCode) {
                    if (answer.isBlank()) { err = tr("Type your answer."); return@Button }
                    if (pw.length < 8) { err = tr("The new password must be at least 8 characters."); return@Button }
                    if (pw != pw2) { err = tr("The passwords don't match."); return@Button }
                } else if (code.length != 6) { err = tr("Enter the 6-digit code."); return@Button }
                busy = true
                scope.launch {
                    if (localOnly) {
                        val st = withContext(Dispatchers.IO) { vault.resetLocal(chosen, answer, pw.toCharArray(), stay) }
                        busy = false
                        if (st == null) err = tr("That answer isn't right.") else onReady(st)
                    } else {
                        val r = withContext(Dispatchers.IO) {
                            if (needCode) vault.finishCloudRecovery(code)
                            else vault.recoverCloud(email, chosen, qs[chosen], answer, pw.toCharArray(), stay)
                        }
                        busy = false
                        when (r) {
                            is Vault.CloudResult.Ready -> onReady(r.store)
                            Vault.CloudResult.NeedsCode -> needCode = true
                            is Vault.CloudResult.Failed -> err = r.message
                        }
                    }
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 6.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy),
        ) { Text(if (qs == null) tr("Continue") else if (needCode) tr("Verify") else tr("Set new password")) }
        TextButton(onClick = back, Modifier.fillMaxWidth()) { Text(tr("Back")) }
    }
}

// ======================= settings: recovery =======================

@Composable
fun RecoveryScreen(ctx: Ctx) {
    val vault = ctx.vault
    var questions by remember { mutableStateOf(vault.recoveryQuestionsShown()) }
    var editing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Password recovery"), if (questions.isEmpty()) tr("Off") else tr("On — 3 security questions"), onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            SectionCard(tr("How it works")) {
                Text(
                    tr("If you forget your password, answering any one of your 3 security questions lets you choose a new one — on this phone, or on a new phone through Ledgerly Cloud.\n\n") +
                        tr("Your answers are never stored or sent; only keys made from them are. For the strongest privacy you can turn recovery off — then a forgotten password can't be reset."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (editing || questions.isEmpty()) {
                SectionCard(if (questions.isEmpty()) tr("Set up recovery") else tr("Change questions")) {
                    QuestionsEditor(busy, tr("Save questions"), onSave = { qa ->
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) { vault.setRecovery(qa) }
                            questions = vault.recoveryQuestionsShown(); busy = false; editing = false; msg = tr("Recovery questions saved ✓")
                        }
                    }) {
                        if (editing) TextButton(onClick = { editing = false }, Modifier.fillMaxWidth()) { Text(tr("Cancel")) }
                    }
                }
            } else {
                SectionCard(tr("Your questions")) {
                    questions.forEach { q ->
                        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Check, null, tint = Teal, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(q)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { editing = true }, shape = RoundedCornerShape(12.dp)) { Text(tr("Change questions")) }
                    TextButton(onClick = { confirmOff = true }) { Text(tr("Turn off recovery"), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    if (confirmOff) AlertDialog(
        onDismissRequest = { confirmOff = false },
        title = { Text(tr("Turn off password recovery?")) },
        text = { Text(tr("If you then forget your password, your data can only be opened from a backup file made with a password you remember.")) },
        confirmButton = {
            TextButton(onClick = {
                confirmOff = false
                scope.launch { withContext(Dispatchers.IO) { vault.setRecovery(emptyList()) }; questions = emptyList(); msg = tr("Recovery turned off") }
            }) { Text(tr("Turn off"), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(tr("Cancel")) } },
    )
}

// ======================= settings: two-step verification =======================

@Composable
fun TwoStepScreen(ctx: Ctx) {
    val vault = ctx.vault
    val context = LocalContext.current
    val cloudOn = vault.account()?.cloud == true
    var enabled by remember { mutableStateOf<Boolean?>(null) }
    var loading by remember { mutableStateOf(cloudOn) }
    var setup by remember { mutableStateOf<Cloud.TotpSetup?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { if (cloudOn) enabled = withContext(Dispatchers.IO) { vault.twoStepEnabled() }; loading = false }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Two-step verification"), when (enabled) { true -> tr("On"); false -> tr("Off"); null -> if (cloudOn) tr("Checking…") else tr("Needs Ledgerly Cloud") }, onBack = { ctx.nav.back() })
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (msg.isNotBlank()) Text(msg, color = Teal, fontWeight = FontWeight.SemiBold)
            SectionCard(tr("How it works")) {
                Text(
                    tr("When you sign in to Ledgerly Cloud — for example on a new phone — you'll also need a 6-digit code from an authenticator app ") +
                        tr("(Google Authenticator, Microsoft Authenticator, Authy…). Your cloud data can't be opened with the password alone."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!cloudOn) {
                SectionCard {
                    Text(tr("Turn on Ledgerly Cloud first (Settings → Account & cloud)."))
                    Button(onClick = { ctx.nav.go(Route.Account) }, Modifier.padding(top = 8.dp), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(tr("Account & cloud")) }
                }
            } else when {
                enabled == null -> if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
                    else SectionCard { Text(tr("Couldn't reach Ledgerly Cloud. Check your connection and open this page again.")) }
                enabled == false && setup == null -> SectionCard {
                    Button(onClick = {
                        busy = true; err = ""
                        scope.launch {
                            withContext(Dispatchers.IO) { vault.startTwoStep() }.onSuccess { setup = it }.onFailure { err = it.message ?: tr("Error") }
                            busy = false
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(tr("Turn on two-step verification")) }
                }
                setup != null -> SectionCard(tr("Add Ledgerly to your authenticator app")) {
                    val s = setup!!
                    Text(tr("1. Tap the button to add Ledgerly to your authenticator app on this phone — or type the key below into it."))
                    Button(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.uri))) }
                            .onFailure { err = tr("No authenticator app found. Install one (e.g. Google Authenticator) or type the key in by hand.") }
                    }, Modifier.fillMaxWidth().padding(vertical = 8.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Teal)) { Text(tr("Open authenticator app")) }
                    Text(tr("Key:"), style = MaterialTheme.typography.labelLarge)
                    Text(s.secret.chunked(4).joinToString(" "), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    TextButton(onClick = {
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(tr("Ledgerly key"), s.secret))
                        msg = tr("Key copied")
                    }) { Text(tr("Copy key")) }
                    Text(tr("2. Enter the 6-digit code the app shows:"), modifier = Modifier.padding(top = 8.dp))
                    CodeField(code) { code = it }
                    Button(onClick = {
                        busy = true; err = ""
                        scope.launch {
                            val e = withContext(Dispatchers.IO) { vault.confirmTwoStep(s, code) }
                            busy = false
                            if (e == null) { enabled = true; setup = null; code = ""; msg = tr("Two-step verification is on ✓") } else err = e
                        }
                    }, enabled = !busy && code.length == 6, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy)) { Text(tr("Confirm")) }
                }
                enabled == true -> SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Lock, null, tint = Teal); Spacer(Modifier.width(8.dp)); Text(tr("Two-step verification is on."), fontWeight = FontWeight.SemiBold)
                    }
                    Text(tr("To turn it off, enter a current code:"), modifier = Modifier.padding(top = 10.dp))
                    CodeField(code) { code = it }
                    OutlinedButton(onClick = {
                        busy = true; err = ""
                        scope.launch {
                            val e = withContext(Dispatchers.IO) { vault.disableTwoStep(code) }
                            busy = false
                            if (e == null) { enabled = false; code = ""; msg = tr("Two-step verification is off") } else err = e
                        }
                    }, enabled = !busy && code.length == 6, shape = RoundedCornerShape(12.dp)) { Text(tr("Turn off")) }
                }
            }
            if (busy && enabled != null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Teal)
            if (err.isNotBlank()) Text(tr(err), color = MaterialTheme.colorScheme.error)
        }
    }
}
