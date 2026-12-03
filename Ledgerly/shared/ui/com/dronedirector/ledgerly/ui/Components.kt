package com.dronedirector.ledgerly.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.dronedirector.ledgerly.core.trf
import com.dronedirector.ledgerly.core.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.fmtDate
import com.dronedirector.ledgerly.core.fmtMoney
import com.dronedirector.ledgerly.core.fmtNum
import com.dronedirector.ledgerly.core.parseNum

/** Big gradient header used at the top of the main screens. */
@Composable
fun HeroHeader(
    title: String, subtitle: String = "", onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit = {},
) {
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(HeroGradient)
    ) {
        // Soft decorative circles for depth.
        Canvas(Modifier.matchParentSize()) {
            drawCircle(Color.White.copy(alpha = 0.06f), radius = size.width * 0.45f, center = Offset(size.width * 0.95f, 0f))
            drawCircle(Color.White.copy(alpha = 0.05f), radius = size.width * 0.25f, center = Offset(size.width * 0.1f, size.height))
        }
        Column(Modifier.windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout).only(androidx.compose.foundation.layout.WindowInsetsSides.Top)).padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), tint = Color.White) }
                } else LocalOpenMenu.current?.let { open ->
                    IconButton(onClick = open) { Icon(Icons.Filled.Menu, tr("Menu"), tint = Color.White) }
                }
                Column(Modifier.weight(1f).padding(top = 8.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
                }
                actions()
            }
            content()
        }
    }
}

/** Number that counts up smoothly when it appears or changes. */
@Composable
fun AnimatedMoney(value: Double, currency: String, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(value) { anim.animateTo(value.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    Text(fmtMoney(anim.value.toDouble(), currency), style = style, color = color, maxLines = 1)
}

@Composable
fun StatCard(
    label: String, value: Double, currency: String, icon: ImageVector, tint: Color,
    modifier: Modifier = Modifier, sub: String = "", hidden: Boolean = false, plainNumber: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            when {
                hidden -> Text("•••••", style = style)
                plainNumber -> Text(value.toLong().toString(), style = style)
                else -> AnimatedMoney(value, currency, style)
            }
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionCard(title: String = "", modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                    trailing()
                }
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

/** Fades and lifts content in, staggered by [index] — used on list and dashboard items. */
@Composable
fun Reveal(index: Int = 0, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(40L * index.coerceAtMost(10)); shown = true }
    AnimatedVisibility(shown, enter = fadeIn(tween(350)) + slideInVertically(tween(400)) { it / 4 }) { content() }
}

@Composable
fun StatusPill(text: String) {
    val (bg, fg) = statusColors(text)
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(tr(text), color = fg, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

fun statusColors(s: String): Pair<Color, Color> = when (s) {
    "Paid", "Accepted" -> Green.copy(alpha = 0.14f) to Green
    "Overdue", "Declined" -> Rose.copy(alpha = 0.14f) to Rose
    "Partly paid" -> Amber.copy(alpha = 0.16f) to Color(0xFFB45309)
    "Sent" -> Sky.copy(alpha = 0.16f) to Color(0xFF0369A1)
    "Cancelled" -> Color.Gray.copy(alpha = 0.16f) to Color.Gray
    else -> Violet.copy(alpha = 0.12f) to Violet
}

@Composable
fun Avatar(name: String, size: Dp = 42.dp) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
    val hue = (name.hashCode() and 0x7FFFFFFF) % 360
    val c1 = Color.hsv(hue.toFloat(), 0.55f, 0.75f)
    val c2 = Color.hsv(((hue + 40) % 360).toFloat(), 0.6f, 0.6f)
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(c1, c2))), contentAlignment = Alignment.Center) {
        Text(initials, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Field(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    singleLine: Boolean = true, minLines: Int = 1, keyboard: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false, supporting: String = "",
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        singleLine = singleLine, minLines = minLines, shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (isPassword) androidx.compose.ui.text.input.PasswordVisualTransformation()
        else androidx.compose.ui.text.input.VisualTransformation.None,
        supportingText = if (supporting.isNotBlank()) ({ Text(supporting) }) else null,
    )
}

/** Number field that keeps what the user types and reports parsed values. */
@Composable
fun NumField(label: String, value: Double, onChange: (Double) -> Unit, modifier: Modifier = Modifier, suffix: String = "") {
    var text by remember { mutableStateOf(if (value == 0.0) "" else fmtNum(value).replace(".", "").let { if (it.endsWith(",00")) it.dropLast(3) else it }) }
    OutlinedTextField(
        value = text, onValueChange = { t -> text = t; val v = parseNum(t); if (v != null) onChange(v) else if (t.isBlank()) onChange(0.0) },
        label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp),
        modifier = modifier.padding(vertical = 4.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        suffix = if (suffix.isNotBlank()) ({ Text(suffix) }) else null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, epochDay: Long?, onChange: (Long?) -> Unit, modifier: Modifier = Modifier, clearable: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(modifier.padding(vertical = 4.dp)) {
        OutlinedTextField(
            value = fmtDate(epochDay), onValueChange = {}, readOnly = true, label = { Text(label) },
            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (epochDay ?: com.dronedirector.ledgerly.core.today()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onChange(st.selectedDateMillis?.div(86_400_000L)); open = false }) { Text(tr("OK")) } },
            dismissButton = {
                Row {
                    if (clearable) TextButton(onClick = { onChange(null); open = false }) { Text(tr("Clear")) }
                    TextButton(onClick = { open = false }) { Text(tr("Cancel")) }
                }
            },
        ) { DatePicker(state = st) }
    }
}

/** Animated bar chart (income vs expenses per month). */
@Composable
fun BarChart(
    labels: List<String>, a: List<Double>, b: List<Double>, colorA: Color, colorB: Color, modifier: Modifier = Modifier,
    /** When set, tapping a bar shows its numbers: (label, a, b) → text lines. */
    details: ((Int) -> List<Pair<String, String>>)? = null,
) {
    var picked by remember(labels) { mutableStateOf(-1) }
    val grow by animateFloatAsState(1f, tween(900, easing = FastOutSlowInEasing), label = "grow")
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val p by animateFloatAsState(if (started) 1f else 0f, tween(1000, easing = FastOutSlowInEasing), label = "bars")
    val max = (a + b).maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val highlight = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    Column(modifier) {
        // Tapped bar: its numbers in a small panel above the chart.
        if (details != null && picked in labels.indices) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { picked = -1 }) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(labels[picked], style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    details(picked).forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = labelColor)
                            Text(v, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxWidth().height(150.dp).then(
            if (details != null) Modifier.pointerInput(labels) {
                detectTapGestures { pos ->
                    val n = labels.size.coerceAtLeast(1)
                    val i = (pos.x / (size.width.toFloat() / n)).toInt().coerceIn(0, n - 1)
                    picked = if (picked == i) -1 else i
                }
            } else Modifier,
        )) {
            val n = labels.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = (slot * 0.28f).coerceAtMost(26f)
            if (picked in 0 until n) drawRoundRect(highlight, Offset(slot * picked + 2f, 0f), Size(slot - 4f, size.height), CornerRadius(12f, 12f))
            for (i in 0 until n) {
                val x = slot * i + slot / 2
                val ha = (a.getOrElse(i) { 0.0 } / max).toFloat() * size.height * p * grow
                val hb = (b.getOrElse(i) { 0.0 } / max).toFloat() * size.height * p * grow
                drawRoundRect(colorA, Offset(x - bw - 2f, size.height - ha), Size(bw, ha), CornerRadius(8f, 8f))
                drawRoundRect(colorB, Offset(x + 2f, size.height - hb), Size(bw, hb), CornerRadius(8f, 8f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEachIndexed { i, l ->
                Text(l, Modifier.weight(1f).then(if (details != null) Modifier.clickable { picked = if (picked == i) -1 else i } else Modifier),
                    style = MaterialTheme.typography.labelSmall, color = if (i == picked) MaterialTheme.colorScheme.onSurface else labelColor,
                    fontWeight = if (i == picked) FontWeight.Bold else null,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            }
        }
    }
}

@Composable
fun Legend(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, action: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(AccentGradient), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

/** The sync status line in the app's language. */
fun trSync(s: String): String = if (s.startsWith("Synced ")) trf("Synced {0}", s.removePrefix("Synced ")) else tr(s)
