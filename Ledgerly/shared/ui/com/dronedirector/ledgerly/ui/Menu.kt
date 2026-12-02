package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Roles
import com.dronedirector.ledgerly.core.tr
import kotlinx.coroutines.launch

/** Opens the side menu (null where there is none). */
val LocalOpenMenu = compositionLocalOf<(() -> Unit)?> { null }

private data class MenuItem(val label: String, val icon: ImageVector, val route: Route)

/** The side menu with every part of Ledgerly Pro (like the menu in most invoicing apps). */
@Composable
fun MenuDrawer(ctx: Ctx, content: @Composable () -> Unit) {
    val state = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val role = ctx.store.role
    val items = buildList {
        add(MenuItem(tr("Home"), Icons.Filled.Home, Route.Home))
        add(MenuItem(tr("Customers"), Icons.Filled.Person, Route.Customers))
        add(MenuItem(tr("Items"), Icons.Filled.ShoppingCart, Route.Products))
        add(MenuItem(tr("Quotes"), Icons.Filled.Edit, Route.Sales(DocType.QUOTE)))
        add(MenuItem(tr("Invoices"), Icons.AutoMirrored.Filled.Send, Route.Sales(DocType.INVOICE)))
        add(MenuItem(tr("Sales receipts"), Icons.Filled.CheckCircle, Route.Sales(DocType.SALES_RECEIPT)))
        add(MenuItem(tr("Payment links"), Icons.Filled.Share, Route.PaymentLinks))
        add(MenuItem(tr("Payments received"), Icons.Filled.Done, Route.PaymentsReceived))
        add(MenuItem(tr("Recurring invoices"), Icons.Filled.Refresh, Route.RecurringList))
        add(MenuItem(tr("Credit notes"), Icons.AutoMirrored.Filled.List, Route.Sales(DocType.CREDIT_NOTE)))
        add(MenuItem(tr("Expenses"), Icons.Filled.ShoppingCart, Route.Expenses))
        add(MenuItem(tr("Time tracking"), Icons.Filled.DateRange, Route.TimeTracking))
        add(MenuItem(tr("Projects"), Icons.Filled.Build, Route.Projects))
        if (Roles.canSeeReports(role)) add(MenuItem(tr("Reports"), Icons.Filled.Info, Route.Reports))
        add(MenuItem(tr("Advanced billing"), Icons.Filled.Star, Route.AdvancedBilling))
        add(MenuItem(tr("Settings"), Icons.Filled.Settings, Route.More))
    }
    fun open(r: Route) {
        scope.launch { state.close() }
        val tabs = listOf(Route.Home::class, Route.Sales::class, Route.Expenses::class, Route.Customers::class, Route.More::class)
        if (r::class in tabs) ctx.nav.tab(r) else { ctx.nav.tab(Route.Home); ctx.nav.go(r) }
    }
    ModalNavigationDrawer(
        drawerState = state,
        gesturesEnabled = state.isOpen,
        drawerContent = {
            ModalDrawerSheet(Modifier.widthIn(max = 320.dp)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
                    Text("Ledgerly Pro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                    Text(ctx.store.company.name.ifBlank { tr("Unnamed company") } +
                        if (ctx.store.activeBookInfo?.shared == true) " · " + tr(Roles.label(role)) else "",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 10.dp))
                    items.forEach { m ->
                        val cur = ctx.nav.current
                        val sel = cur == m.route || (cur is Route.Sales && m.route is Route.Sales && cur.type == m.route.type)
                        NavigationDrawerItem(
                            label = { Text(m.label) }, icon = { Icon(m.icon, null) }, selected = sel,
                            onClick = { open(m.route) }, modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        },
    ) {
        CompositionLocalProvider(LocalOpenMenu provides { scope.launch { state.open() } }) { content() }
    }
}
