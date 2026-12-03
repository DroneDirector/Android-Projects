package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.I18n
import com.dronedirector.ledgerly.core.tr
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** How the Home chart groups the numbers: per day, week, 1–5 months or year. */
enum class ChartPeriod(val key: String, val label: String, val title: String) {
    DAY("day", "Daily", "Last 7 days"),
    WEEK("week", "Weekly", "Last 8 weeks"),
    MONTH("month", "Monthly", "Last 6 months"),
    MONTH2("month2", "Every 2 months", "Last 12 months"),
    MONTH3("month3", "Every 3 months", "Last 18 months"),
    MONTH4("month4", "Every 4 months", "Last 2 years"),
    MONTH5("month5", "Every 5 months", "Last 30 months"),
    YEAR("year", "Yearly", "Last 6 years");

    companion object { fun of(k: String) = entries.firstOrNull { it.key == k } ?: MONTH }
}

/** One bar: [start] inclusive to [end] exclusive. */
data class ChartBucket(val start: LocalDate, val end: LocalDate, val label: String)

private fun loc(): Locale = when (I18n.lang) { "da" -> Locale("da"); "fo" -> Locale("fo"); else -> Locale.ENGLISH }
private fun mon(d: LocalDate) = d.month.getDisplayName(TextStyle.SHORT, loc()).trimEnd('.').replaceFirstChar { it.uppercase() }

fun chartBuckets(p: ChartPeriod, today: LocalDate = LocalDate.now()): List<ChartBucket> = when (p) {
    ChartPeriod.DAY -> (6 downTo 0).map { i ->
        val d = today.minusDays(i.toLong())
        ChartBucket(d, d.plusDays(1), d.dayOfWeek.getDisplayName(TextStyle.SHORT, loc()).take(3).replaceFirstChar { it.uppercase() } + " " + d.dayOfMonth)
    }
    ChartPeriod.WEEK -> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        (7 downTo 0).map { i ->
            val s = monday.minusWeeks(i.toLong())
            ChartBucket(s, s.plusWeeks(1), "W" + s.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        }
    }
    ChartPeriod.YEAR -> (5 downTo 0).map { i ->
        val s = LocalDate.of(today.year - i, 1, 1)
        ChartBucket(s, s.plusYears(1), "${s.year}")
    }
    else -> {
        val n = when (p) { ChartPeriod.MONTH2 -> 2; ChartPeriod.MONTH3 -> 3; ChartPeriod.MONTH4 -> 4; ChartPeriod.MONTH5 -> 5; else -> 1 }
        val first = today.withDayOfMonth(1)
        (5 downTo 0).map { i ->
            // The last bar ends with the current month.
            val end = first.plusMonths(1).minusMonths((i * n).toLong())
            val s = end.minusMonths(n.toLong())
            val last = end.minusMonths(1)
            val label = if (n == 1) mon(s) else if (s.year == last.year) "${mon(s)}–${mon(last)}" else "${mon(s)} ${s.year % 100}–${mon(last)}"
            ChartBucket(s, end, label)
        }
    }
}

/** Small "Monthly ▾" button that picks the chart grouping. */
@Composable
fun ChartPeriodPicker(current: ChartPeriod, onPick: (ChartPeriod) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.clickable { open = true }) {
            Row(Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(current.label), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer)
                Icon(Icons.Filled.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        DropdownMenu(open, { open = false }) {
            ChartPeriod.entries.forEach { p ->
                DropdownMenuItem(
                    text = { Text(tr(p.label)) },
                    trailingIcon = { if (p == current) Icon(Icons.Filled.Check, null, tint = Teal) },
                    onClick = { open = false; onPick(p) },
                )
            }
        }
    }
}
