package com.dronedirector.ledgerly.ui

import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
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
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Prefs
import com.dronedirector.ledgerly.core.Updates
import com.dronedirector.ledgerly.core.Vault
import com.dronedirector.ledgerly.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip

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
    data class ExpenseEdit(val id: String?, val scan: Boolean = false, val bill: Boolean = false, val project: String = "") : Route
    data object Products : Route
    data object Reports : Route
    data class RecurringEdit(val id: String?) : Route
    data object Companies : Route
    data object Projects : Route
    data class ProjectView(val id: String) : Route
    data class ProjectEdit(val id: String?) : Route
    data class TripEdit(val id: String?, val project: String = "") : Route
    data object EmailSettings : Route
    data object CustomFields : Route
    data object UsageStats : Route
    data object Users : Route
    data object Preferences : Route
    data object Taxes : Route
    data object PaymentSettings : Route
    data object TimeTracking : Route
    data class TimeEdit(val id: String?) : Route
    data object PaymentLinks : Route
    data object PaymentsReceived : Route
    data object AdvancedBilling : Route
    data object RecurringList : Route
    data object Activation : Route
    data object BankImport : Route
    data object ActivityLog : Route
    data object Badges : Route

    companion object {
        fun encode(r: Route): String = when (r) {
            Home -> "home"; Customers -> "customers"; More -> "more"; Company -> "company"
            InvoiceSettings -> "invset"; Templates -> "templates"; Backup -> "backup"; Account -> "account"
            Security -> "security"; Updates -> "updates"; Recovery -> "recovery"; TwoStep -> "twostep"
            Expenses -> "expenses"; Products -> "products"; Reports -> "reports"; Companies -> "companies"
            Projects -> "projects"; EmailSettings -> "emailset"; CustomFields -> "customfields"
            UsageStats -> "usage"; Users -> "users"; Preferences -> "prefs"; Taxes -> "taxes"; PaymentSettings -> "payset"
            TimeTracking -> "time"; PaymentLinks -> "paylinks"; PaymentsReceived -> "payments"; AdvancedBilling -> "advbill"
            RecurringList -> "recurring"; Activation -> "activation"; BankImport -> "bankimport"; ActivityLog -> "activity"; Badges -> "badges"
            is TimeEdit -> "timeedit|${r.id ?: "-"}"
            is ProjectView -> "projview|${r.id}"
            is ProjectEdit -> "projedit|${r.id ?: "-"}"
            is TripEdit -> "tripedit|${r.id ?: "-"}|${r.project.ifBlank { "-" }}"
            is ExpenseEdit -> "expedit|${r.id ?: "-"}|${if (r.bill) "b" else "-"}|${r.project.ifBlank { "-" }}|${if (r.scan) "s" else "-"}"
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
                "expenses" -> Expenses; "products" -> Products; "reports" -> Reports; "companies" -> Companies
                "projects" -> Projects; "emailset" -> EmailSettings; "customfields" -> CustomFields
                "usage" -> UsageStats; "users" -> Users; "prefs" -> Preferences; "taxes" -> Taxes; "payset" -> PaymentSettings
                "time" -> TimeTracking; "paylinks" -> PaymentLinks; "payments" -> PaymentsReceived; "advbill" -> AdvancedBilling
                "recurring" -> RecurringList; "activation" -> Activation; "bankimport" -> BankImport; "activity" -> ActivityLog; "badges" -> Badges
                "timeedit" -> TimeEdit(opt(1))
                "projview" -> ProjectView(p[1])
                "projedit" -> ProjectEdit(opt(1))
                "tripedit" -> TripEdit(opt(1), opt(2) ?: "")
                "expedit" -> ExpenseEdit(opt(1), bill = opt(2) == "b", project = opt(3) ?: "", scan = opt(4) == "s")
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
    val platform: PlatformApi, val store: Store, val nav: Nav,
    val signOut: () -> Unit,
) {
    val vault: Vault get() = platform.vault
    val prefs: Prefs get() = platform.prefs
    var update by mutableStateOf<Updates.Release?>(null)
}

private data class Tab(val route: Route, val label: String, val icon: ImageVector)

@Composable
fun LedgerlyApp(platform: PlatformApi) {
    val app = platform.session
    val vault = platform.vault
    val prefs = platform.prefs
    // The session outlives windows, so a recreated window just picks it up.
    var checked by remember { mutableStateOf(app.store != null) }
    LaunchedEffect(Unit) {
        // PDFs and exports made for sharing are temporary: don't leave readable copies lying around.
        if (prefs.flag("cleanTemp")) withContext(Dispatchers.IO) { runCatching { platform.workDir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 60 * 60_000L) it.deleteRecursively() } } }
        if (app.store == null) app.store = withContext(Dispatchers.IO) { vault.resume() }
        checked = true
    }
    val s = app.store
    // Keep everything above the on-screen keyboard, so fields and Save buttons can always be reached.
    Box(Modifier.fillMaxSize().imePadding()) { when {
        !checked -> Box(Modifier.fillMaxSize().background(HeroGradient))
        s == null -> AuthScreen(platform) { app.store = it; app.locked = false }
        app.locked -> LockScreen(platform) {
            vault.signOut(); prefs.putNavStack(""); platform.reminders?.clear(); app.store = null; app.locked = false
        }
        else -> {
            val ctx = remember(s) {
                val saved = prefs.navStack.split("\n").mapNotNull { Route.decode(it) }
                    .filter { r -> // drop screens whose item no longer exists
                        when (r) {
                            is Route.DocView -> s.doc(r.id) != null
                            is Route.CustomerView -> s.customer(r.id) != null
                            is Route.ProjectView -> s.project(r.id) != null
                            else -> true
                        }
                    }
                val start = when (prefs.openingScreen) {
                    "sales" -> Route.Sales(); "expenses" -> Route.Expenses; "customers" -> Route.Customers; "time" -> Route.TimeTracking
                    else -> Route.Home
                }
                val nav = Nav(saved.ifEmpty { listOf(start) }) { st -> prefs.putNavStack(st.joinToString("\n") { Route.encode(it) }) }
                Ctx(platform, s, nav) {
                    vault.signOut(); prefs.putNavStack(""); platform.reminders?.clear(); app.store = null
                    if (prefs.flag("cleanTemp")) runCatching { platform.workDir.listFiles()?.forEach { it.deleteRecursively() } }
                }
            }
            MainShell(ctx)
        }
    }
    }
}

@Composable
private fun LockScreen(platform: PlatformApi, signOut: () -> Unit) {
    val prefs = platform.prefs
    val session = platform.session
    val bio = prefs.useBiometric && platform.canBiometric
    val device = prefs.useDeviceLock && platform.canAppLock
    val pinOn = prefs.hasPin
    val patternOn = prefs.hasPattern
    // Pattern, PIN or password — whichever is set up comes first; the others are one tap away.
    var mode by remember { mutableStateOf(if (patternOn) "pattern" else if (pinOn) "pin" else "password") }
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun unlocked() { prefs.resetPinFails(); session.stoppedAt = 0; session.locked = false }
    LaunchedEffect(Unit) {
        when {
            bio -> platform.promptBiometric { unlocked() }
            !pinOn && !patternOn && device -> platform.promptUnlock { unlocked() }
        }
    }
    fun wrong(what: String) {
        val left = 5 - prefs.pinFails
        if (left <= 0) { prefs.resetPinFails(); platform.toast(tr("Too many wrong tries — sign in with your password.")); signOut() }
        else err = trf(what, left)
    }
    fun tryPin(p: String) {
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { prefs.checkPin(p) }
            checking = false
            if (ok) unlocked() else { pin = ""; wrong("Wrong PIN — {0} tries left") }
        }
    }
    fun tryPattern(p: String) {
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { prefs.checkPattern(p) }
            checking = false
            if (ok) unlocked() else wrong("Wrong pattern — {0} tries left")
        }
    }
    Box(Modifier.fillMaxSize().background(HeroGradient), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
            // No scrolling while drawing a pattern, so the finger only draws.
            modifier = Modifier.padding(24.dp).then(if (mode == "pattern") Modifier else Modifier.verticalScroll(rememberScrollState()))) {
            Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(48.dp))
            Text(tr("Ledgerly Pro is locked"), style = MaterialTheme.typography.headlineMedium, color = Color.White)
            when (mode) {
                "pattern" -> {
                    Text(tr("Draw your unlock pattern"), color = Color.White.copy(alpha = 0.8f))
                    if (err.isNotBlank()) Text(err, color = Color(0xFFFECACA))
                    PatternPad(size = 250.dp, error = err.isNotBlank()) { s -> if (!checking) { err = ""; tryPattern(s) } }
                }
                "pin" -> {
                    Text(tr("Enter your app PIN"), color = Color.White.copy(alpha = 0.8f))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(maxOf(4, pin.length)) { i ->
                            Box(Modifier.size(14.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if (i < pin.length) Color.White else Color.White.copy(alpha = 0.25f)))
                        }
                    }
                    if (err.isNotBlank()) Text(err, color = Color(0xFFFECACA))
                    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "bio", "0", "del")
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        keys.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                row.forEach { k ->
                                    Box(
                                        Modifier.size(66.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                            .background(if (k == "bio" && !bio) Color.Transparent else Color.White.copy(alpha = 0.12f))
                                            .clickable(enabled = !checking && !(k == "bio" && !bio)) {
                                                when (k) {
                                                    "del" -> pin = pin.dropLast(1)
                                                    "bio" -> platform.promptBiometric { unlocked() }
                                                    else -> if (pin.length < 8) { pin += k; err = ""; if (pin.length >= 4) scope.launch {
                                                        // Try automatically once the PIN could be complete (4–8 digits).
                                                        kotlinx.coroutines.delay(350)
                                                        if (pin.length >= 4 && !checking && pin.length == prefsPinLength(prefs)) tryPin(pin)
                                                    } }
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (k) {
                                            "del" -> Text("⌫", color = Color.White, style = MaterialTheme.typography.titleLarge)
                                            "bio" -> if (bio) Text("☝", color = Color.White, style = MaterialTheme.typography.titleLarge)
                                            else -> Text(k, color = Color.White, style = MaterialTheme.typography.headlineSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Button(onClick = { tryPin(pin) }, enabled = pin.length >= 4 && !checking,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)) { Text(tr("Unlock")) }
                }
                else -> {
                    var pw by remember { mutableStateOf("") }
                    var pwErr by remember { mutableStateOf("") }
                    androidx.compose.material3.OutlinedTextField(
                        pw, { pw = it; pwErr = "" }, singleLine = true, label = { Text(tr("Your Ledgerly password"), color = Color.White.copy(alpha = 0.8f)) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.5f), cursorColor = Color.White),
                    )
                    if (pwErr.isNotBlank()) Text(pwErr, color = Color(0xFFFECACA))
                    Button(onClick = {
                        checking = true
                        scope.launch {
                            val ok = withContext(Dispatchers.Default) { platform.vault.checkPassword(pw.toCharArray()) }
                            checking = false
                            if (ok) unlocked() else { pwErr = tr("Wrong password."); pw = "" }
                        }
                    }, enabled = pw.isNotEmpty() && !checking, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy)) {
                        Text(tr("Unlock with password"))
                    }
                }
            }
            if (bio && mode != "pin") Button(onClick = { platform.promptBiometric { unlocked() } },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f), contentColor = Color.White)) { Text("☝  " + tr("Use fingerprint or face")) }
            // Switch between the other ways in.
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (patternOn && mode != "pattern") androidx.compose.material3.TextButton(onClick = { mode = "pattern"; err = "" }) { Text(tr("Pattern"), color = Color.White.copy(alpha = 0.85f)) }
                if (pinOn && mode != "pin") androidx.compose.material3.TextButton(onClick = { mode = "pin"; err = "" }) { Text(tr("PIN"), color = Color.White.copy(alpha = 0.85f)) }
                if (mode != "password") androidx.compose.material3.TextButton(onClick = { mode = "password"; err = "" }) { Text(tr("Password"), color = Color.White.copy(alpha = 0.85f)) }
            }
            if (device) androidx.compose.material3.TextButton(onClick = { platform.promptUnlock { unlocked() } }) {
                Text(tr("Use the device's screen lock"), color = Color.White)
            }
            androidx.compose.material3.TextButton(onClick = signOut) { Text(tr("Sign out"), color = Color.White.copy(alpha = 0.7f)) }
        }
    }
}

/** Length of the saved PIN, so it unlocks as soon as the last digit is typed. */
private fun prefsPinLength(p: Prefs): Int = p.pinLength

@Composable
private fun MainShell(ctx: Ctx) {
    val nav = ctx.nav
    val platform = ctx.platform
    platform.BackHandler(enabled = nav.depth > 1) { nav.back() }
    val st = ctx.store
    val rem = platform.reminders
    val askNotify = rem?.rememberAskPermission { ok -> if (ok) rem.check() }
    LaunchedEffect(st.activeBook) {
        // Recurring invoices that are due.
        val made = st.runRecurring()
        if (made.isNotEmpty()) platform.toast(
            if (made.size == 1) trf("Recurring invoice {0} created", made[0].number) else trf("{0} recurring invoices created", made.size))
        // Automatic payment reminders by e-mail (optional), and "seen" status of sent e-mails.
        if (st.company.autoReminders && st.company.smtp.configured) {
            val sent = withContext(Dispatchers.IO) {
                runCatching { com.dronedirector.ledgerly.core.Mailer.runAutoReminders(st) { platform.invoicePdf(it, st) } }.getOrDefault(emptyList())
            }
            if (sent.isNotEmpty()) platform.toast(trf("Payment reminders sent: {0}", sent.joinToString(", ")))
        }
        withContext(Dispatchers.IO) { runCatching { com.dronedirector.ledgerly.core.Mailer.refreshSeen(st) } }
        // Daily payment reminders (phone).
        if (rem != null) {
            rem.schedule()
            if (!rem.canNotify() && !ctx.prefs.flag("askedNotify")) {
                ctx.prefs.setFlag("askedNotify")
                askNotify?.invoke()
            }
        }
    }
    LaunchedEffect(st.docs, st.recurring) {
        rem?.saveSchedule(st)
        rem?.check()
    }
    // Ledgerly Cloud: pick up changes made on your other devices while the app is open.
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(45_000)
            if (!platform.session.locked) ctx.vault.pullIfNewer()
        }
    }
    val pendingRoute = platform.session.pendingRoute
    LaunchedEffect(pendingRoute) {
        if (pendingRoute != null) {
            platform.session.pendingRoute = null
            Route.decode(pendingRoute)?.let { nav.go(it) }
        }
    }
    LaunchedEffect(st.docs, st.expenses, st.company, st.activeBook, ctx.prefs.hideAmounts) {
        withContext(Dispatchers.IO) { runCatching { platform.publishSummary(st, ctx.prefs.hideAmounts) } }
    }
    val pending = platform.session.pendingDoc
    LaunchedEffect(pending) {
        if (pending != null) {
            platform.session.pendingDoc = null
            if (st.doc(pending) != null) nav.go(Route.DocView(pending))
        }
    }
    LaunchedEffect(Unit) {
        if (ctx.prefs.autoUpdateCheck) {
            val r = withContext(Dispatchers.IO) { platform.latestRelease() }
            if (r != null && r.versionCode > platform.versionCode) ctx.update = r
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

    MenuDrawer(ctx) { BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
                    Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        val openMenu = LocalRailMenu.current
                        if (openMenu != null) IconButton(onClick = openMenu) { Icon(Icons.Filled.Menu, tr("Menu")) }
                        Spacer(Modifier.height(8.dp))
                        val role = st.role
                        // Home, then everything about money together, then the rest — Settings at the very bottom.
                        val groups = listOf(
                            listOf(Tab(Route.Home, tr("Home"), Icons.Filled.Home)),
                            buildList {
                                add(Tab(Route.Sales(), tr("Sales"), Icons.AutoMirrored.Filled.List))
                                add(Tab(Route.Sales(DocType.INVOICE), tr("Invoices"), Icons.AutoMirrored.Filled.Send))
                                add(Tab(Route.PaymentLinks, tr("Pay links"), Icons.Filled.Share))
                                add(Tab(Route.PaymentsReceived, tr("Payments"), Icons.Filled.Done))
                                add(Tab(Route.BankImport, tr("Bank"), Icons.Filled.AccountBox))
                                add(Tab(Route.RecurringList, tr("Recurring"), Icons.Filled.Refresh))
                                add(Tab(Route.AdvancedBilling, tr("Billing"), Icons.Filled.CheckCircle))
                                add(Tab(Route.Expenses, tr("Expenses"), Icons.Filled.ShoppingCart))
                                if (com.dronedirector.ledgerly.core.Roles.canSeeReports(role)) add(Tab(Route.Reports, tr("Reports"), Icons.Filled.Info))
                            },
                            listOf(
                                Tab(Route.Customers, tr("Customers"), Icons.Filled.Person),
                                Tab(Route.Products, tr("Items"), Icons.Filled.Star),
                                Tab(Route.TimeTracking, tr("Time"), Icons.Filled.DateRange),
                                Tab(Route.Projects, tr("Projects"), Icons.Filled.Build),
                            ),
                        )
                        val tabRoots = setOf(Route.Home::class, Route.Expenses::class, Route.Customers::class, Route.More::class)
                        @Composable fun railItem(t: Tab) {
                            val r = t.route
                            val sel = when {
                                r is Route.Sales -> nav.current is Route.Sales && (nav.current as Route.Sales).type == r.type && nav.depth == 1
                                r::class in tabRoots -> nav.tabRoot::class == r::class && nav.depth == 1
                                else -> nav.current == r
                            }
                            NavigationRailItem(
                                selected = sel,
                                onClick = {
                                    if (r is Route.Sales || r::class in tabRoots) nav.tab(r)
                                    else if (nav.current != r) { nav.tab(Route.Home); nav.go(r) }
                                },
                                icon = { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1) },
                            )
                        }
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                            groups.forEachIndexed { gi, g ->
                                if (gi > 0) HorizontalDivider(Modifier.width(56.dp).padding(vertical = 6.dp))
                                g.forEach { railItem(it) }
                            }
                        }
                        HorizontalDivider(Modifier.width(56.dp).padding(vertical = 6.dp))
                        railItem(Tab(Route.More, tr("Settings"), Icons.Filled.Settings))
                        Spacer(Modifier.height(12.dp))
                    }
                }
                // On tablets/PC the menu opens from the side bar only, not from the page header.
                Box(Modifier.weight(1f)) { CompositionLocalProvider(LocalOpenMenu provides null) { content() } }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) { content() }
                val keyboardUp = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (!keyboardUp) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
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
        Route.Companies -> CompaniesScreen(ctx)
        Route.Projects -> ProjectsScreen(ctx)
        is Route.ProjectView -> ProjectViewScreen(ctx, r.id)
        is Route.ProjectEdit -> ProjectEditScreen(ctx, r.id)
        is Route.TripEdit -> TripEditScreen(ctx, r)
        Route.EmailSettings -> EmailSettingsScreen(ctx)
        Route.CustomFields -> CustomFieldsScreen(ctx)
        Route.UsageStats -> UsageStatsScreen(ctx)
        Route.Users -> UsersScreen(ctx)
        Route.Preferences -> PreferencesScreen(ctx)
        Route.Taxes -> TaxesScreen(ctx)
        Route.PaymentSettings -> PaymentSettingsScreen(ctx)
        Route.TimeTracking -> TimeTrackingScreen(ctx)
        is Route.TimeEdit -> TimeEditScreen(ctx, r.id)
        Route.PaymentLinks -> PaymentLinksScreen(ctx)
        Route.PaymentsReceived -> PaymentsReceivedScreen(ctx)
        Route.AdvancedBilling -> AdvancedBillingScreen(ctx)
        Route.RecurringList -> RecurringListScreen(ctx)
        Route.Activation -> ActivationScreen(ctx)
        Route.BankImport -> BankImportScreen(ctx)
        Route.ActivityLog -> ActivityLogScreen(ctx)
        Route.Badges -> BadgesScreen(ctx)
    }
}
