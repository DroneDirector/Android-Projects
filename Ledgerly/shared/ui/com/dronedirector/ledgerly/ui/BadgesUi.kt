package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.Badges
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.tr
import com.dronedirector.ledgerly.core.trf

/** Metal colours per tier: bronze, silver, gold, platinum, diamond, then deeper blues/violets. */
private val metal = listOf(
    Color(0xFFB07A4A), Color(0xFFA9B1BA), Color(0xFFD4A62A), Color(0xFF8FB8C9), Color(0xFF5FC6E8),
    Color(0xFF3B82F6), Color(0xFF6366F1), Color(0xFF8B5CF6), Color(0xFFA855F7), Color(0xFF1F2937),
)

/** A plain medal: ribbon, disc, tier number. Grey outline when not earned yet. */
@Composable
fun Medal(tier: Int, size: Dp = 44.dp) {
    val earned = tier > 0
    val c = if (earned) metal[(tier - 1).coerceIn(0, metal.lastIndex)] else MaterialTheme.colorScheme.outlineVariant
    val ribbonA = if (earned) Navy else MaterialTheme.colorScheme.outlineVariant
    val ribbonB = if (earned) Color(0xFF2F6FD6) else MaterialTheme.colorScheme.outlineVariant
    val txt = if (earned) Color.White else MaterialTheme.colorScheme.outline
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = txt)
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height
        // Ribbon (two straps)
        val l = Path().apply { moveTo(w * 0.28f, 0f); lineTo(w * 0.46f, 0f); lineTo(w * 0.56f, h * 0.42f); lineTo(w * 0.38f, h * 0.42f); close() }
        val r = Path().apply { moveTo(w * 0.54f, 0f); lineTo(w * 0.72f, 0f); lineTo(w * 0.62f, h * 0.42f); lineTo(w * 0.44f, h * 0.42f); close() }
        drawPath(l, ribbonA); drawPath(r, ribbonB)
        // Disc
        val cy = h * 0.64f; val rad = w * 0.34f
        if (earned) {
            drawCircle(Brush.linearGradient(listOf(c.copy(alpha = 1f), c.copy(red = c.red * 0.75f, green = c.green * 0.75f, blue = c.blue * 0.75f)),
                start = Offset(w * 0.3f, cy - rad), end = Offset(w * 0.7f, cy + rad)), rad, Offset(w / 2, cy))
            drawCircle(Color.White.copy(alpha = 0.35f), rad * 0.78f, Offset(w / 2, cy), style = Stroke(width = w * 0.025f))
        } else drawCircle(c, rad, Offset(w / 2, cy), style = Stroke(width = w * 0.04f))
        if (earned) {
            val t = measurer.measure(tier.toString(), style)
            drawText(t, topLeft = Offset(w / 2 - t.size.width / 2f, cy - t.size.height / 2f))
        }
    }
}

@Composable
fun BadgesScreen(ctx: Ctx) {
    val st = ctx.store
    val list = remember(st.docs, st.expenses, st.customers, st.times, st.activity, st.links, st.projects, st.products) { Badges.all(st) }
    val points = Badges.points(list)
    val lv = Badges.level(points)
    var filter by remember { mutableStateOf("all") }
    val earnedCount = list.count { it.earned }
    val tiersDone = list.sumOf { it.tier }; val tiersAll = list.sumOf { it.goals.size }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        HeroHeader(tr("Badges"), tr("Quiet milestones — nothing here ever pops up"), onBack = if (ctx.nav.depth > 1) ({ ctx.nav.back() }) else null) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(58.dp).background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Text("${lv.number}", style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(trf("Level {0} · {1}", lv.number, tr(lv.rank)), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (lv.to != null) trf("{0} of {1} points to {2}", points, lv.to, tr(Badges.level(lv.to).rank)) else trf("{0} points — the highest rank", points),
                        color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { lv.progress }, Modifier.fillMaxWidth().height(6.dp), color = Color.White, trackColor = Color.White.copy(alpha = 0.2f))
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(trf("{0} of {1} badges · {2} of {3} tiers", earnedCount, list.size, tiersDone, tiersAll), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            HeaderChips(listOf("all" to tr("All"), "earned" to tr("Earned"), "next" to tr("In progress"), "locked" to tr("Not started")), filter) { filter = it }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Badges.Group.entries.forEach { g ->
                val items = list.filter { it.group == g }.filter {
                    when (filter) { "earned" -> it.earned; "next" -> !it.maxed && it.value > 0; "locked" -> !it.earned; else -> true }
                }
                if (items.isNotEmpty()) SectionCard(tr(g.title)) {
                    items.forEachIndexed { i, b ->
                        if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        BadgeRow(ctx, b)
                    }
                }
            }
            Text(tr("Badges are worked out from your own books on this device. Turn them off in Settings → Preferences."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BadgeRow(ctx: Ctx, b: Badges.Badge) {
    val money = b.id in setOf("invoiced", "received", "big")
    fun v(x: Double) = when {
        money -> if (ctx.prefs.hideAmounts) "•••" else fmtMoney(x, ctx.store.company.currency)
        b.id == "years" || b.id == "hours" -> String.format("%.1f", x)
        else -> x.toLong().toString()
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Medal(b.tier)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr(if (b.earned) b.name else b.tierNames.first()), fontWeight = FontWeight.SemiBold,
                color = if (b.earned) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            val tierLine = if (b.earned) Badges.metals.getOrNull(b.tier - 1)?.let { tr(it) } ?: "" else ""
            Text(listOf(tierLine, tr(b.about)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            b.earnedOn.getOrNull(b.tier - 1)?.let { d -> Text(trf("Earned {0}", fmtDate(d)), style = MaterialTheme.typography.bodySmall, color = Teal) }
            if (!b.maxed) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(progress = { b.progress }, Modifier.fillMaxWidth().height(4.dp))
                Text(trf("Next: {0} — {1} / {2}", tr(b.nextName ?: ""), v(b.value), v(b.nextGoal ?: 0.0)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (b.goals.size > 1) Text(tr("All tiers earned"), style = MaterialTheme.typography.labelSmall, color = Teal)
        }
    }
}
