package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dronedirector.ledgerly.MainActivity
import com.dronedirector.ledgerly.android.Prefs
import com.dronedirector.ledgerly.android.Reminders
import com.dronedirector.ledgerly.android.Updater
import com.dronedirector.ledgerly.android.Vault
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface Route {
    data object Home : Route
    data class Sales(val type: DocType = DocType.INVOICE) : Route
    data object Customers : Route
    data object More : Route
    data class DocView(val id: String) : Route
    data class DocEdit(val id: String?, val type: DocType = DocType.INVOICE, val customerId: String = "") : Route
    data class CustomerView(val id: String) : Route
    data class CustomerEdit(val id: String?) : Route
    data object Company : Route
    data object InvoiceSettings : Route
    data object Templates : Route
    data object Backup : Route
    data object Account : Route
    data object Security : Route
    data object Updates : Route
    data object Recovery : Route
    data object TwoStep : Route
    data object Expenses : Route
    data class ExpenseEdit(val id: String?, val scan: Boolean = false) : Route
    data object Products : Route
    data object Reports : Route
    data class RecurringEdit(val id: String?) : Route

    companion object {
        fun encode(r: Route): String = when (r) {
            Home -> "home"; Customers -> "customers"; More -> "more"; Company -> "company"
            InvoiceSettings -> "invset"; Templates -> "templates"; Backup -> "backup"; Account -> "account"
            Security -> "security"; Updates -> "updates"; Recovery -> "recovery"; TwoStep -> "twostep"
            Expenses -> "expenses"; Products -> "products"; Reports -> "reports"
            is ExpenseEdit -> "expedit|${r.id ?: "-"}"
            is RecurringEdit -> "recedit|${r.id ?: "-"}"
            is Sales -> "sales|${r.type.name}"
            is DocView -> "docview|${r.id}"
            is DocEdit -> "docedit|${r.id ?: "-"}|${r.type.name}|${r.customerId.ifBlank { "-" }}"
            is CustomerView -> "custview|${r.id}"
            is CustomerEdit -> "custedit|${r.id ?: "-"}"
        }

        fun decode(s: String): Route? = runCatching {
            val p = s.split("|")
            fun opt(i: Int) = p.getOrNull(i)?.takeIf { it != "-" }
            when (p[0]) {
                "home" -> Home; "customers" -> Customers; "more" -> More; "company" -> Company
                "invset" -> InvoiceSettings; "templates" -> Templates; "backup" -> Backup; "account" -> Account
                "security" -> Security; "updates" -> Updates; "recovery" -> Recovery; "twostep" -> TwoStep
                "expenses" -> Expenses; "products" -> Products; "reports" -> Reports
                "expedit" -> ExpenseEdit(opt(1))
                "recedit" -> RecurringEdit(opt(1))
                "sales" -> Sales(DocType.valueOf(p[1]))
                "docview" -> DocView(p[1])
                "docedit" -> DocEdit(opt(1), DocType.valueOf(p[2]), opt(3) ?: "")
                "custview" -> CustomerView(p[1])
                "custedit" -> CustomerEdit(opt(1))
                else -> null
            }
        }.getOrNull()
    }
}

/**
 * The screen stack. Saved on every change, so the app reopens on exactly the same screen
 * after switching apps — even if Android closed it in the background.
 */
class Nav(initial: List<Route>, private val onChange: (List<Route>) -> Unit) {
    val stack = mutableStateListOf<Route>().apply { addAll(initial.ifEmpty { listOf(Route.Home) }) }
    val current: Route get() = stack.last()
    val depth: Int get() = stack.size
    fun go(r: Route) { stack.add(r); onChange(stack) }
    fun replace(r: Route) { stack.removeAt(stack.lastIndex); stack.add(r); onChange(stack) }
    fun back() { if (stack.size > 1) { stack.removeAt(stack.lastIndex); onChange(stack) } }
    fun tab(r: Route) { stack.clear(); stack.add(r); onChange(stack) }
    val tabRoot: Route get() = stack.first()
}

/** Everything the screens need, passed down as one object. */
class Ctx(
    val activity: MainActivity, val vault: Vault, val prefs: Prefs, val store: Store, val nav: Nav,
    val signOut: () -> Unit,
) {
    var update by mutableStateOf<Updater.Release?>(null)
}

private data class Tab(val route: Route, val label: String, val icon: ImageVector)

@Composable
fun LedgerlyApp(activity: MainActivity, vault: Vault, prefs: Prefs) {
    val app = activity.app
    // The session lives in the Application, so a recreated window just picks it up.
    var checked by remember { mutableStateOf(app.store != null) }
    LaunchedEffect(Unit) {
        if (app.store == null) app.store = withContext(Dispatchers.IO) { vault.resume() }
        checked = true
    }
    val s = app.store
    when {
        !checked -> Box(Modifier.fillMaxSize().background(HeroGradient))
        s == null -> AuthScreen(vault) { app.store = it; app.locked = false }
        app.locked -> LockScreen(activity)
        else -> {
            val ctx = remember(s) {
                val saved = prefs.navStack.split("\n").mapNotNull { Route.decode(it) }
                    .filter { r -> // drop screens whose item no longer exists
                        when (r) {
                            is Route.DocView -> s.doc(r.id) != null
                            is Route.CustomerView -> s.customer(r.id) != null
                            else -> true
                        }
                    }
                val nav = Nav(saved) { st -> prefs.putNavStack(st.joinToString("\n") { Route.encode(it) }) }
                Ctx(activity, vault, prefs, s, nav) { vault.signOut(); prefs.putNavStack(""); Reminders.clear(activity); app.store = null }
            }
            MainShell(ctx)
        }
    }
}

@Composable
private fun LockScreen(activity: MainActivity) {
    fun prompt() {
        val p = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { activity.locked = false }
        })
        p.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(tr("Unlock Ledgerly"))
                .setSubtitle(tr("Use your fingerprint, face or phone PIN"))
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build()
        )
    }
    LaunchedEffect(Unit) { prompt() }
    Box(Modifier.fillMaxSize().background(HeroGradient), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(64.dp))
            Text(tr("Ledgerly is locked"), style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Button(onClick = { prompt() }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)) {
                Text(tr("Unlock"))
            }
        }
    }
}

@Composable
private fun MainShell(ctx: Ctx) {
    val nav = ctx.nav
    BackHandler(enabled = nav.depth > 1) { nav.back() }
    val st = ctx.store
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) Reminders.check(ctx.activity)
    }
    LaunchedEffect(Unit) {
        // Recurring invoices that are due.
        val made = st.runRecurring()
        if (made.isNotEmpty()) Toast.makeText(ctx.activity,
            if (made.size == 1) trf("Recurring invoice {0} created", made[0].number) else trf("{0} recurring invoices created", made.size), Toast.LENGTH_LONG).show()
        // Daily payment reminders.
        Reminders.schedule(ctx.activity)
        val sp = ctx.activity.getSharedPreferences("ledgerly_prefs", android.content.Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(ctx.activity) && !sp.getBoolean("askedNotify", false)) {
            sp.edit().putBoolean("askedNotify", true).apply()
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(st.docs, st.recurring) {
        Reminders.saveSchedule(ctx.activity, st)
        Reminders.check(ctx.activity)
    }
    val pending = ctx.activity.app.pendingDoc
    LaunchedEffect(pending) {
        if (pending != null) {
            ctx.activity.app.pendingDoc = null
            if (st.doc(pending) != null) nav.go(Route.DocView(pending))
        }
    }
    LaunchedEffect(Unit) {
        if (ctx.prefs.autoUpdateCheck) {
            val r = withContext(Dispatchers.IO) { Updater.latest(Updater.currentVersionCode(ctx.activity)) }
            if (r != null && r.versionCode > Updater.currentVersionCode(ctx.activity)) ctx.update = r
        }
    }
    val tabs = listOf(
        Tab(Route.Home, tr("Home"), Icons.Filled.Home),
        Tab(Route.Sales(), tr("Sales"), Icons.AutoMirrored.Filled.List),
        Tab(Route.Expenses, tr("Expenses"), Icons.Filled.ShoppingCart),
        Tab(Route.Customers, tr("Customers"), Icons.Filled.Person),
        Tab(Route.More, tr("Settings"), Icons.Filled.Settings),
    )
    fun selected(t: Tab) = nav.tabRoot::class == t.route::class

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val wide = maxWidth >= 720.dp
        val content: @Composable () -> Unit = {
            var lastDepth by remember { mutableStateOf(nav.depth) }
            AnimatedContent(
                targetState = nav.current,
                transitionSpec = {
                    val forward = nav.depth >= lastDepth
                    lastDepth = nav.depth
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(320)) { it / 5 * dir } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(tween(260)) { -it / 8 * dir } + fadeOut(tween(200)))
                },
                label = "screens",
            ) { r ->
                // Wide screens (tablets, later the PC version) keep content at a readable width.
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 1000.dp)) { Screen(r, ctx) }
                }
            }
        }
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    Spacer(Modifier.height(24.dp))
                    tabs.forEach { t ->
                        NavigationRailItem(
                            selected = selected(t), onClick = { nav.tab(t.route) },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        )
                    }
                }
                Box(Modifier.weight(1f)) { content() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { content() }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = selected(t), onClick = { nav.tab(t.route) },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Screen(r: Route, ctx: Ctx) {
    when (r) {
        Route.Home -> HomeScreen(ctx)
        is Route.Sales -> SalesScreen(ctx, r.type)
        Route.Customers -> CustomersScreen(ctx)
        Route.More -> SettingsScreen(ctx)
        is Route.DocView -> DocViewScreen(ctx, r.id)
        is Route.DocEdit -> DocEditScreen(ctx, r)
        is Route.CustomerView -> CustomerViewScreen(ctx, r.id)
        is Route.CustomerEdit -> CustomerEditScreen(ctx, r.id)
        Route.Company -> CompanyScreen(ctx)
        Route.InvoiceSettings -> InvoiceSettingsScreen(ctx)
        Route.Templates -> TemplatesScreen(ctx)
        Route.Backup -> BackupScreen(ctx)
        Route.Account -> AccountScreen(ctx)
        Route.Security -> SecurityScreen(ctx)
        Route.Updates -> UpdatesScreen(ctx)
        Route.Recovery -> RecoveryScreen(ctx)
        Route.TwoStep -> TwoStepScreen(ctx)
        Route.Expenses -> ExpensesScreen(ctx)
        is Route.ExpenseEdit -> ExpenseEditScreen(ctx, r)
        Route.Products -> ProductsScreen(ctx)
        Route.Reports -> ReportsScreen(ctx)
        is Route.RecurringEdit -> RecurringEditScreen(ctx, r.id)
    }
}
