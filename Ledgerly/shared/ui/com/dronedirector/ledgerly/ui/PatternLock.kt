package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.tr

/**
 * 3 × 3 unlock pattern. Dots are numbered 1–9; the drawn pattern is reported as e.g. "14789".
 * Passing over a dot between two chosen dots picks it too (like Android's own pattern lock).
 */
@Composable
fun PatternPad(
    size: Dp = 260.dp,
    dot: Color = Color.White,
    line: Color = Color.White,
    error: Boolean = false,
    onDone: (String) -> Unit,
) {
    var seq by remember { mutableStateOf(listOf<Int>()) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    var cell by remember { mutableStateOf(0f) }
    fun center(i: Int) = Offset((i % 3) * cell + cell / 2, (i / 3) * cell + cell / 2)
    fun hit(p: Offset): Int? {
        if (cell <= 0f) return null
        val c = (p.x / cell).toInt(); val r = (p.y / cell).toInt()
        if (c !in 0..2 || r !in 0..2) return null
        val i = r * 3 + c
        return if ((p - center(i)).getDistance() < cell * 0.34f) i else null
    }
    fun add(i: Int) {
        if (i in seq) return
        seq.lastOrNull()?.let { last ->
            // Jumping straight over a middle dot (e.g. 1 → 3) takes the middle one too.
            val mid = (last + i) / 2
            if ((last + i) % 2 == 0 && mid != last && (last % 3 + i % 3) % 2 == 0 && (last / 3 + i / 3) % 2 == 0 && mid !in seq) seq = seq + mid
        }
        seq = seq + i
    }
    Canvas(
        Modifier.size(size).pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { p -> seq = emptyList(); finger = p; hit(p)?.let { add(it) } },
                onDrag = { ch, _ -> val p = ch.position; finger = p; hit(p)?.let { add(it) } },
                onDragEnd = { val s = seq.joinToString("") { (it + 1).toString() }; finger = null; seq = emptyList(); if (s.isNotEmpty()) onDone(s) },
                onDragCancel = { finger = null; seq = emptyList() },
            )
        },
    ) {
        cell = this.size.width / 3f
        val lc = if (error) Color(0xFFF87171) else line
        for (k in 0 until seq.size - 1) drawLine(lc.copy(alpha = 0.8f), center(seq[k]), center(seq[k + 1]), strokeWidth = cell * 0.07f, cap = StrokeCap.Round)
        val f = finger
        if (f != null && seq.isNotEmpty()) drawLine(lc.copy(alpha = 0.5f), center(seq.last()), f, strokeWidth = cell * 0.07f, cap = StrokeCap.Round)
        for (i in 0 until 9) {
            val on = i in seq
            drawCircle(if (on) lc.copy(alpha = 0.25f) else Color.Transparent, radius = cell * 0.22f, center = center(i))
            drawCircle(if (on) lc else dot.copy(alpha = 0.55f), radius = if (on) cell * 0.09f else cell * 0.065f, center = center(i))
        }
    }
}

/** Draw a new pattern twice to set it. */
@Composable
fun PatternSetupDialog(dismiss: () -> Unit, save: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.primary
    AlertDialog(
        onDismissRequest = dismiss,
        icon = { Icon(Icons.Filled.Lock, null) },
        title = { Text(if (first == null) tr("Draw an unlock pattern") else tr("Draw the pattern again")) },
        text = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(if (msg.isNotBlank()) msg else tr("Connect at least 4 dots."),
                    color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                PatternPad(size = 230.dp, dot = MaterialTheme.colorScheme.onSurface, line = ink, error = bad) { s ->
                    when {
                        s.length < 4 -> { bad = true; msg = tr("Connect at least 4 dots.") }
                        first == null -> { first = s; bad = false; msg = "" }
                        s == first -> save(s)
                        else -> { bad = true; first = null; msg = tr("The two patterns are not the same — start again.") }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel")) } },
    )
}
