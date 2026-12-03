package com.dronedirector.ledgerly.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dronedirector.ledgerly.core.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Are you sure you want to delete?" — every delete in Ledgerly asks this, and only goes ahead
 * after you type your Ledgerly password.
 */
@Composable
fun ConfirmDeleteDialog(ctx: Ctx, title: String, text: String, dismiss: () -> Unit, onConfirm: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun go() {
        if (pw.isEmpty()) { err = tr("Enter your password to delete."); return }
        busy = true; err = ""
        scope.launch {
            val ok = withContext(Dispatchers.Default) { ctx.vault.checkPassword(pw.toCharArray()) }
            busy = false
            if (ok) { dismiss(); onConfirm() } else { err = tr("Wrong password."); pw = "" }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) dismiss() },
        icon = { Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text(title) },
        text = {
            Column {
                Text(tr("Are you sure you want to delete?"), fontWeight = FontWeight.SemiBold)
                if (text.isNotBlank()) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Field(tr("Your Ledgerly password"), pw, { pw = it; err = "" }, isPassword = true)
                if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(onClick = { go() }, enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = androidx.compose.ui.graphics.Color.White)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                    Text(tr("Delete"))
                }
            }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !busy) { Text(tr("Cancel")) } },
    )
}
