package com.dronedirector.ledgerly.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dronedirector.ledgerly.MainActivity
import com.dronedirector.ledgerly.R
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

/**
 * Home-screen widget: what's outstanding, what's overdue, and two shortcuts (scan a receipt,
 * new invoice). The business data is encrypted, so the app saves a tiny summary each time it's
 * open; with "Hide amounts" on, no amounts are saved at all.
 */
class LedgerlyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        const val EXTRA_ROUTE = "ledgerly.route"
        private const val PREFS = "ledgerly_widget"

        fun publish(c: Context, st: Store, hide: Boolean) {
            val now = today()
            val open = st.docs.filter { it.type == DocType.INVOICE && it.status == DocStatus.SENT && it.balance > 0.005 }
            val overdue = open.filter { it.dueDate < now }
            val bills = st.expenses.filter { it.unpaid }
            val cur = st.company.currency
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("company", st.company.name)
                .putString("outstanding", if (hide) "•••" else fmtMoney(open.sumOf { it.toBase(it.balance) }, cur))
                .putString("overdue", if (overdue.isEmpty()) tr("Nothing overdue") else trf("{0} overdue", overdue.size) +
                    if (hide) "" else " · " + fmtMoney(overdue.sumOf { it.toBase(it.balance) }, cur))
                .putString("bills", if (bills.isEmpty()) "" else trf("{0} bills to pay", bills.size) + if (hide) "" else " · " + fmtMoney(bills.sumOf { it.amount }, cur))
                .putBoolean("late", overdue.isNotEmpty())
                .apply()
            refresh(c)
        }

        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            val ids = m.getAppWidgetIds(ComponentName(c, LedgerlyWidget::class.java))
            if (ids.isNotEmpty()) ids.forEach { m.updateAppWidget(it, views(c)) }
        }

        private fun open(c: Context, code: Int, route: String?): PendingIntent {
            val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (route != null) i.putExtra(EXTRA_ROUTE, route)
            return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        private fun views(c: Context): RemoteViews {
            val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return RemoteViews(c.packageName, R.layout.widget_ledgerly).apply {
                setTextViewText(R.id.w_title, p.getString("company", "")?.ifBlank { null } ?: "Ledgerly Pro")
                setTextViewText(R.id.w_label, tr("Outstanding"))
                setTextViewText(R.id.w_amount, p.getString("outstanding", null) ?: tr("Open the app once"))
                setTextViewText(R.id.w_overdue, p.getString("overdue", "") ?: "")
                setTextColor(R.id.w_overdue, if (p.getBoolean("late", false)) 0xFFFECACA.toInt() else 0xCCFFFFFF.toInt())
                setTextViewText(R.id.w_bills, p.getString("bills", "") ?: "")
                setTextViewText(R.id.w_scan, tr("Scan receipt"))
                setTextViewText(R.id.w_invoice, tr("New invoice"))
                setOnClickPendingIntent(R.id.w_root, open(c, 1, null))
                setOnClickPendingIntent(R.id.w_scan, open(c, 2, "expedit|-|-|-|s"))
                setOnClickPendingIntent(R.id.w_invoice, open(c, 3, "docedit|-|INVOICE|-"))
            }
        }
    }
}
