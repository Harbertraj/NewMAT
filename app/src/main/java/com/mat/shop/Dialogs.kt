package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

@Composable fun AmountField(label: String, v: String, m: Modifier, set: (String) -> Unit) =
  OutlinedTextField(v, set, m, label = { Text(label) }, placeholder = { Text("0") }, singleLine = true,
    isError = calc(v) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))

@Composable fun CalcDialog(title: String, initial: String, t: (String, String) -> String,
                           onClose: () -> Unit, onDone: (String) -> Unit) {
  var x by remember { mutableStateOf(if (initial == "0") "" else initial) }
  AlertDialog(onClose, title = { Text(title) },
    text = { Column {
      Text("${x.ifEmpty { "0" }} = ${calc(x) ?: "?"}", style = MaterialTheme.typography.headlineSmall)
      listOf("789÷", "456×", "123-", "C0⌫+").forEach { line ->
        Row { line.forEach { c ->
          TextButton({ x = when (c) { 'C' -> ""; '⌫' -> x.dropLast(1); else -> x + c } }, Modifier.weight(1f)) {
            Text("$c", style = MaterialTheme.typography.titleLarge)
          }
        } }
      }
    } },
    confirmButton = { TextButton({ onDone(x) }, enabled = calc(x) != null) { Text(t("Add", "சேர்")) } },
    dismissButton = { TextButton(onClose) { Text(t("Cancel", "ரத்து")) } })
}
