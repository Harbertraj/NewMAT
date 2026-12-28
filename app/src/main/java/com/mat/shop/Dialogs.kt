package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType

@Composable fun AmountField(label: String, v: String, m: Modifier, set: (String) -> Unit) =
  OutlinedTextField(v, set, m, label = { Text(label) }, placeholder = { Text("0") }, singleLine = true,
    isError = calc(v) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))

@Composable fun CalcDialog(title: String, initial: String,
                           onClose: () -> Unit, onDone: (String) -> Unit) {
  var x by remember { mutableStateOf(if (initial == "0") "" else initial) }
  var history by remember { mutableStateOf("") }
  AlertDialog(onClose, title = { Text(title) },
    text = { Column {
      CalcDisplay(Pad(x, history))
      CalcKeypad { key -> val next = press(Pad(x, history), key); x = next.typed; history = next.history }
    } },
    confirmButton = { TextButton({ onDone(Pad(x, history).stored) }, enabled = calc(x) != null) { Text("Add") } },
    dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

/** One low row, so the page above keeps its room: the name and the sum on the left, the amount on the right. */
@Composable fun CalcDisplay(p: Pad, empty: String = "0", label: String = "") {
  val c = MaterialTheme.colorScheme
  val answered = p.history.isNotEmpty()
  Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Column {
      if (label.isNotEmpty()) Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
      if (answered) Text(p.history, style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
      else if (p.typed.any { !it.isDigit() }) Text("= ${calc(p.expr) ?: "?"}", style = MaterialTheme.typography.labelLarge, color = c.primary)
    }
    Text(p.typed.ifEmpty { empty }, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
      color = if (p.typed.isEmpty()) c.outline else c.onSurface, textAlign = TextAlign.End)
  }
}

/** The ordinary calculator layout: clear and delete on top, "=" at the bottom right. */
@Composable fun CalcKeypad(keyHeight: Dp = 48.dp, press: (String) -> Unit) {
  val c = MaterialTheme.colorScheme
  val lines = listOf(listOf("C", "⌫", "÷"), listOf("7", "8", "9", "×"), listOf("4", "5", "6", "-"),
    listOf("1", "2", "3", "+"), listOf("00", "0", "="))
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    lines.forEach { line ->
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        line.forEach { k ->
          val colors = when (k) {
            "=" -> c.primary to c.onPrimary
            "C", "⌫" -> c.tertiaryContainer to c.onTertiaryContainer
            "÷", "×", "-", "+" -> c.primaryContainer to c.onPrimaryContainer
            else -> c.surfaceVariant to c.onSurface
          }
          // C and = take two places, so the columns stay in line
          Surface(onClick = { press(k) },
            modifier = Modifier.weight(if (k == "C" || k == "=") 2f else 1f).height(keyHeight)
              .semantics { if (k == "⌫") contentDescription = "Delete" },
            shape = RoundedCornerShape(14.dp), color = colors.first, contentColor = colors.second) {
            Box(contentAlignment = Alignment.Center) {
              Text(if (k == "-") "−" else k, style = MaterialTheme.typography.headlineSmall)
            }
          }
        }
      }
    }
  }
}
