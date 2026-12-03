package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Backup
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

private enum class AuthMode { WELCOME, CREATE, CLOUD, RESTORE, SIGNIN, FORGOT }

@Composable
fun AuthScreen(platform: PlatformApi, onReady: (Store) -> Unit) {
    val vault = platform.vault
    var mode by remember { mutableStateOf(if (vault.hasAccount()) AuthMode.SIGNIN else AuthMode.WELCOME) }
    Box(Modifier.fillMaxSize().background(HeroGradient)) {
        FloatingOrbs()
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout).only(androidx.compose.foundation.layout.WindowInsetsSides.Top)).navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            LogoMark()
            Spacer(Modifier.height(14.dp))
            Text("Ledgerly Pro", style = MaterialTheme.typography.headlineLarge, color = Color.White)
            Text(tr("Invoices · Quotes · Bookkeeping"), color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(28.dp))
            Box(Modifier.widthIn(max = 480.dp)) {
                AnimatedContent(mode, transitionSpec = {
                    (fadeIn(tween(300)) + slideInVertically(tween(350)) { it / 6 }) togetherWith fadeOut(tween(150))
                }, label = "auth") { m ->
                    when (m) {
                        AuthMode.WELCOME -> Welcome { mode = it }
                        AuthMode.CREATE -> CreateAccount(vault, onReady) { mode = AuthMode.WELCOME }
                        AuthMode.CLOUD -> CloudSignIn(vault, onReady) { mode = AuthMode.WELCOME }
                        AuthMode.RESTORE -> RestoreBackup(platform, onReady) { mode = AuthMode.WELCOME }
                        AuthMode.SIGNIN -> SignIn(vault, onReady, forgot = { mode = AuthMode.FORGOT }) { mode = AuthMode.WELCOME }
                        AuthMode.FORGOT -> ForgotPassword(vault, onReady) {
                            mode = if (vault.hasAccount()) AuthMode.SIGNIN else AuthMode.WELCOME
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogoMark() {
    Box(Modifier.size(76.dp).background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(44.dp)) {
            val w = size.width
            drawRoundRect(Color.White, size = size.copy(width = w * 0.78f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f))
            for (i in 0..2) drawRect(Navy, Offset(w * 0.12f, w * (0.22f + i * 0.17f)), androidx.compose.ui.geometry.Size(w * (0.5f - i * 0.08f), w * 0.07f))
            drawCircle(Teal, w * 0.22f, Offset(w * 0.74f, w * 0.76f))
        }
    }
}

@Composable
private fun FloatingOrbs() {
    val t = rememberInfiniteTransition(label = "orbs")
    val a by t.animateFloat(0f, 6.283f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart), label = "a")
    Canvas(Modifier.fillMaxSize()) {
        drawCircle(Teal.copy(alpha = 0.18f), size.width * 0.5f, Offset(size.width * (0.8f + 0.08f * cos(a)), size.height * (0.15f + 0.04f * sin(a))))
        drawCircle(Sky.copy(alpha = 0.10f), size.width * 0.4f, Offset(size.width * (0.1f + 0.06f * sin(a)), size.height * (0.75f + 0.05f * cos(a))))
        drawCircle(Color.White.copy(alpha = 0.04f), size.width * 0.3f, Offset(size.width * 0.5f, size.height * (0.45f + 0.03f * sin(a * 2))))
    }
}

@Composable
fun GlassCard(content: @Composable () -> Unit) {
    Card(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
    ) { Column(Modifier.padding(22.dp)) { content() } }
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Navy, contentColor = Color.White),
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Welcome(go: (AuthMode) -> Unit) {
    GlassCard {
        Text(tr("Welcome"), style = MaterialTheme.typography.headlineMedium)
        Text(
            tr("Professional invoices, quotes and bookkeeping for your company — encrypted on your phone, with optional cloud sync."),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        PrimaryButton(tr("Create account")) { go(AuthMode.CREATE) }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = { go(AuthMode.CLOUD) }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
            Text(tr("Sign in with Ledgerly Cloud"))
        }
        TextButton(onClick = { go(AuthMode.RESTORE) }, Modifier.fillMaxWidth()) { Text(tr("Restore from a backup file")) }
        TextButton(onClick = { go(AuthMode.FORGOT) }, Modifier.fillMaxWidth()) { Text(tr("Forgot your cloud password?")) }
    }
}

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
}

@Composable
private fun ErrorText(msg: String) {
    if (msg.isNotBlank()) Text(tr(msg), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 6.dp))
}

@Composable
private fun CreateAccount(vault: Vault, onReady: (Store) -> Unit, back: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var cloud by remember { mutableStateOf(true) }
    var stay by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var created by remember { mutableStateOf<Store?>(null) }
    val scope = rememberCoroutineScope()

    // Step 2: optional password recovery with 3 security questions.
    created?.let { st ->
        var saving by remember { mutableStateOf(false) }
        GlassCard {
            Text(tr("Password recovery"), style = MaterialTheme.typography.titleLarge)
            Text(tr("Choose 3 security questions. If you ever forget your password, answering one of them lets you set a new one."),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            QuestionsEditor(saving, tr("Save and continue"), onSave = { qa ->
                saving = true
                scope.launch { withContext(Dispatchers.IO) { vault.setRecovery(qa) }; onReady(st) }
            }) {
                TextButton(onClick = { onReady(st) }, Modifier.fillMaxWidth()) { Text(tr("Skip — no password recovery (maximum privacy)")) }
            }
        }
        return
    }

    GlassCard {
        Text(tr("Create your account"), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Field(tr("Your name"), name, { name = it })
        Field("E-mail", email, { email = it.trim() }, keyboard = KeyboardType.Email)
        Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password, supporting = tr("At least 8 characters"))
        Field(tr("Repeat password"), pw2, { pw2 = it }, isPassword = true, keyboard = KeyboardType.Password)
        ToggleRow(tr("Save in Ledgerly Cloud"), tr("Sign in and sync on other phones and the PC version. End-to-end encrypted."), cloud) { cloud = it }
        ToggleRow(tr("Stay signed in"), tr("Open without typing the password on this phone"), stay) { stay = it }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            Icon(Icons.Filled.Lock, null, tint = Teal, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                tr("Your password encrypts all your data. It can't be reset by anyone — keep it safe and make backups."),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ErrorText(err)
        PrimaryButton(tr("Create account"), busy) {
            err = when {
                name.isBlank() -> tr("Please enter your name.")
                cloud && !email.contains("@") -> "Please enter a valid e-mail address."
                pw.length < 8 -> tr("The password must be at least 8 characters.")
                pw != pw2 -> tr("The passwords don't match.")
                else -> ""
            }
            if (err.isNotBlank()) return@PrimaryButton
            busy = true
            scope.launch {
                if (cloud) {
                    when (val r = withContext(Dispatchers.IO) { vault.createCloudAccount(name, email, pw.toCharArray(), stay) }) {
                        is Vault.CloudResult.Ready -> created = r.store
                        Vault.CloudResult.NeedsCode -> {}
                        is Vault.CloudResult.Failed -> err = r.message
                    }
                } else {
                    created = withContext(Dispatchers.IO) { vault.createAccount(name, email, pw.toCharArray(), stay) }
                }
                busy = false
            }
        }
        TextButton(onClick = back, Modifier.fillMaxWidth()) { Text(tr("Back")) }
    }

}

@Composable
private fun CloudSignIn(vault: Vault, onReady: (Store) -> Unit, back: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var stay by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var needCode by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    GlassCard {
        Text(tr("Sign in with Ledgerly Cloud"), style = MaterialTheme.typography.titleLarge)
        Text(tr("Brings back all your customers, invoices and settings on this phone."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Field("E-mail", email, { email = it.trim() }, keyboard = KeyboardType.Email)
        Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
        ToggleRow(tr("Stay signed in"), "", stay) { stay = it }
        if (needCode) {
            Text(tr("Two-step verification is on."), fontWeight = FontWeight.SemiBold)
            CodeField(code) { code = it }
        }
        ErrorText(err)
        PrimaryButton(if (needCode) tr("Verify") else tr("Sign in"), busy) {
            if (!email.contains("@") || pw.isBlank()) { err = "Enter your e-mail and password."; return@PrimaryButton }
            if (needCode && code.length != 6) { err = tr("Enter the 6-digit code."); return@PrimaryButton }
            busy = true; err = ""
            scope.launch {
                when (val r = withContext(Dispatchers.IO) { vault.signInFromCloud(email, pw.toCharArray(), stay, code.takeIf { needCode }) }) {
                    is Vault.CloudResult.Ready -> onReady(r.store)
                    Vault.CloudResult.NeedsCode -> needCode = true
                    is Vault.CloudResult.Failed -> err = r.message
                }
                busy = false
            }
        }
        TextButton(onClick = back, Modifier.fillMaxWidth()) { Text(tr("Back")) }
    }
}

@Composable
private fun RestoreBackup(platform: PlatformApi, onReady: (Store) -> Unit, back: () -> Unit) {
    val vault = platform.vault
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var pw by remember { mutableStateOf("") }
    var stay by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val pick = platform.rememberOpenFile { b ->
        if (b != null) {
            if (!Backup.isBackup(b)) { err = tr("That isn't a Ledgerly backup file."); bytes = null } else { bytes = b; err = "" }
        }
    }
    GlassCard {
        Text(tr("Restore from backup"), style = MaterialTheme.typography.titleLarge)
        Text(tr("Pick a .ledgerly backup from this phone, Google Drive, OneDrive, Dropbox or any other storage."), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = { pick() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
            Text(if (bytes == null) tr("Choose backup file") else tr("Backup file selected ✓"))
        }
        if (bytes != null) {
            Field(tr("Backup password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password,
                supporting = tr("The password the backup was made with. It becomes your password on this phone."))
            ToggleRow(tr("Stay signed in"), "", stay) { stay = it }
        }
        ErrorText(err)
        PrimaryButton(tr("Restore"), busy) {
            val b = bytes ?: run { err = tr("Choose a backup file first."); return@PrimaryButton }
            busy = true; err = ""
            scope.launch {
                val st = withContext(Dispatchers.IO) {
                    val c = Backup.read(b, pw.toCharArray()) ?: return@withContext null
                    val s = vault.createAccount(c.accountName.ifBlank { tr("Me") }, c.accountEmail, pw.toCharArray(), stay)
                    Backup.restore(s, c); s
                }
                busy = false
                if (st == null) err = tr("Wrong password for this backup.") else onReady(st)
            }
        }
        TextButton(onClick = back, Modifier.fillMaxWidth()) { Text(tr("Back")) }
    }
}

@Composable
private fun SignIn(vault: Vault, onReady: (Store) -> Unit, forgot: () -> Unit, startOver: () -> Unit) {
    val acct = remember { vault.account() }
    var pw by remember { mutableStateOf("") }
    var stay by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var wipe by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(acct?.name ?: "?", 48.dp)
            Spacer(Modifier.size(12.dp))
            Column {
                Text(tr("Welcome back"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(acct?.name ?: "", style = MaterialTheme.typography.titleLarge)
                if (acct?.email?.isNotBlank() == true) Text(acct.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        Field(tr("Password"), pw, { pw = it }, isPassword = true, keyboard = KeyboardType.Password)
        ToggleRow(tr("Stay signed in"), "", stay) { stay = it }
        ErrorText(err)
        PrimaryButton(tr("Sign in"), busy) {
            busy = true; err = ""
            scope.launch {
                val st = withContext(Dispatchers.IO) { vault.signIn(pw.toCharArray(), stay) }
                busy = false
                if (st == null) err = tr("Wrong password.") else onReady(st)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = forgot) { Text(tr("Forgot password?")) }
            TextButton(onClick = { wipe = true }) { Text(tr("Other account")) }
        }
    }
    if (wipe) AlertDialog(
        onDismissRequest = { wipe = false },
        title = { Text(tr("Use another account?")) },
        text = { Text(tr("This removes the current account and its data from this phone. Your cloud data and backup files are not touched. This can't be undone.")) },
        confirmButton = {
            TextButton(onClick = {
                wipe = false
                scope.launch { withContext(Dispatchers.IO) { vault.deleteEverything(cloudToo = false) }; startOver() }
            }) { Text(tr("Remove from this phone"), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { wipe = false }) { Text(tr("Cancel")) } },
    )
}
