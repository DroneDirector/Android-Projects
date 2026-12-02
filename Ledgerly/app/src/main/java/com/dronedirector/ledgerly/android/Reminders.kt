package com.dronedirector.ledgerly.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.dronedirector.ledgerly.MainActivity
import com.dronedirector.ledgerly.R
import com.dronedirector.ledgerly.core.DocStatus
import com.dronedirector.ledgerly.core.DocType
import com.dronedirector.ledgerly.core.Store
import com.dronedirector.ledgerly.core.today
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Payment reminders. The business data is encrypted, so the background check can't read it;
 * instead, every time the app is open it saves a small list of open invoices (number and dates
 * only — no amounts or customers) that a daily background job turns into notifications.
 */
object Reminders {
    private const val CHANNEL = "payments"
    private const val PREFS = "ledgerly_reminders"
    const val EXTRA_DOC = "ledgerly.doc"

    fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isOn(c: Context): Boolean = prefs(c).getBoolean("on", true)
    fun setOn(c: Context, v: Boolean) { prefs(c).edit().putBoolean("on", v).apply() }
    fun daysBefore(c: Context): Int = prefs(c).getInt("before", 2)
    fun setDaysBefore(c: Context, v: Int) { prefs(c).edit().putInt("before", v).apply() }
    fun overdueEvery(c: Context): Int = prefs(c).getInt("every", 7)
    fun setOverdueEvery(c: Context, v: Int) { prefs(c).edit().putInt("every", v).apply() }

    /** Saves the list the background job works from. */
    fun saveSchedule(c: Context, st: Store) {
        val arr = JSONArray()
        st.docs.filter { it.type == DocType.INVOICE && it.status == DocStatus.SENT && it.balance > 0.005 }.forEach {
            arr.put(JSONObject().put("id", it.id).put("n", it.number).put("due", it.dueDate))
        }
        val rec = JSONArray()
        st.recurring.filter { it.active }.forEach { rec.put(JSONObject().put("id", it.id).put("next", it.nextDate)) }
        prefs(c).edit().putString("open", arr.toString()).putString("recurring", rec.toString()).apply()
    }

    fun clear(c: Context) { prefs(c).edit().remove("open").remove("recurring").apply() }

    fun schedule(c: Context) {
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            "ledgerly-reminders", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    fun canNotify(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Runs the check now (also used by the daily job). */
    fun check(c: Context) {
        if (!isOn(c) || !canNotify(c)) return
        val p = prefs(c)
        val now = today()
        val sent = JSONObject(p.getString("notified", "{}") ?: "{}")
        val open = runCatching { JSONArray(p.getString("open", "[]")) }.getOrDefault(JSONArray())
        val before = daysBefore(c)
        val every = overdueEvery(c).coerceAtLeast(1)
        ensureChannel(c)
        for (i in 0 until open.length()) {
            val o = open.getJSONObject(i)
            val id = o.getString("id"); val n = o.getString("n"); val due = o.getLong("due")
            val key = "$id@$now"
            if (sent.has(key)) continue
            val text = when {
                before > 0 && due - now == before.toLong() -> trf("Invoice {0} is due in {1} days", n, before)
                due == now -> trf("Invoice {0} is due today", n)
                now > due && (now - due) % every == 0L -> trf("Invoice {0} is {1} days overdue — tap to send a reminder", n, now - due)
                else -> null
            } ?: continue
            notify(c, id.hashCode(), tr("Payment reminder"), text, id)
            sent.put(key, true)
        }
        val rec = runCatching { JSONArray(p.getString("recurring", "[]")) }.getOrDefault(JSONArray())
        for (i in 0 until rec.length()) {
            val o = rec.getJSONObject(i)
            val key = "rec-${o.getString("id")}@$now"
            if (o.getLong("next") == now && !sent.has(key)) {
                notify(c, key.hashCode(), tr("Recurring invoice"), tr("A recurring invoice is due today — open Ledgerly to create it"), null)
                sent.put(key, true)
            }
        }
        // Keep only today's marks.
        val keep = JSONObject()
        sent.keys().forEach { k -> if (k.endsWith("@$now")) keep.put(k, true) }
        p.edit().putString("notified", keep.toString()).apply()
    }

    private fun ensureChannel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("Payment reminders"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Invoices that are due or overdue, and recurring invoices"
                })
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notify(c: Context, id: Int, title: String, text: String, docId: String?) {
        val intent = Intent(c, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (docId != null) putExtra(EXTRA_DOC, docId)
        }
        val pi = PendingIntent.getActivity(c, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_ledgerly)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true)
            .setColor(0xFF0F2A44.toInt())
            .build()
        runCatching { NotificationManagerCompat.from(c).notify(id, n) }
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        runCatching { Reminders.check(applicationContext) }
        return Result.success()
    }
}
