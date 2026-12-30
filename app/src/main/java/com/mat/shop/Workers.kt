package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** One box: what this worker took on [date]. Blank or zero removes it. */
@Composable fun AdvanceDialog(ui: Ui, w: Worker, date: String, close: () -> Unit) {
  val old = ui.advances.firstOrNull { it.date == date && it.workerId == w.id && it.page == 0 }?.amount ?: 0L
  var text by remember { mutableStateOf(if (old == 0L) "" else "$old") }
  val value = calc(text)
  AlertDialog(close, title = { Text(w.name) },
    text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(ui.day(date))
      AmountField("Amount taken", text, Modifier.fillMaxWidth()) { text = it }
    } },
    confirmButton = { TextButton({
      close()
      ui.scope.launch { ui.store.setAdvance(date, w.id, value!!) }
    }, enabled = value != null) { Text("Save") } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** Adds a worker, or renames [old]. */
@Composable private fun NameDialog(ui: Ui, old: Worker?, close: () -> Unit) {
  var name by remember { mutableStateOf(old?.name ?: "") }
  val duplicate = ui.workers.any { it.id != old?.id && it.name.equals(name.trim(), true) }
  AlertDialog(close, title = { Text(if (old == null) "New employee" else "Rename") },
    text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") },
      keyboardOptions = WordCaps, isError = duplicate,
      supportingText = if (duplicate) ({ Text("Name already exists") }) else null) },
    confirmButton = { TextButton({
      close()
      ui.scope.launch {
        if (old == null) ui.store.addWorker(Worker(name = name.trim())) else ui.store.editWorker(old.copy(name = name.trim()))
      }
    }, enabled = name.isNotBlank() && !duplicate) { Text("Save") } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

@Composable fun WorkersScreen(ui: Ui) {
  var adding by remember { mutableStateOf(false) }
  if (adding) NameDialog(ui, null) { adding = false }
  fun sumsOf(list: List<Advance>) = list.groupBy { it.workerId }.mapValues { l -> l.value.sumOf { it.amount } }
  val sums = sumsOf(ui.advances)
  val daySums = sumsOf(ui.advances.filter { it.date == ui.date })
  val (active, inactive) = ui.workers.partition { it.active }
  @Composable fun row(w: Worker) = LinkRow(w.name, sums[w.id]?.let { "All days ${rupees(it)}" } ?: "",
    amount = daySums[w.id]?.let(::rupees) ?: "",
    leading = { Badge(w.name) }) { ui.go("worker:${w.id}") }
  Page(bottom = { BigButton("Add employee") { adding = true } }, swipe = Modifier.daySwipe(ui)) {
    item { DateBar(ui) }
    if (ui.workers.isNotEmpty()) item { Text("Taken on this day ${rupees(ui.taken(ui.date))}", style = MaterialTheme.typography.titleMedium) }
    if (ui.workers.isEmpty()) item { Text("No employees yet. Tap Add employee.") }
    items(active, key = { it.id }) { row(it) }
    if (inactive.isNotEmpty()) {
      item { Heading("Removed") }
      items(inactive, key = { it.id }) { row(it) }
    }
  }
}

/** One worker: every day money was taken. */
@Composable fun WorkerScreen(ui: Ui, id: Long) {
  val w = ui.workers.firstOrNull { it.id == id } ?: return
  val past = ui.advances.filter { it.workerId == id }.sortedByDescending { it.date }
  var renaming by remember { mutableStateOf(false) }
  var entering by remember { mutableStateOf<String?>(null) } // the date being changed
  var removing by remember { mutableStateOf(false) }
  if (renaming) NameDialog(ui, w) { renaming = false }
  entering?.let { date -> AdvanceDialog(ui, w, date) { entering = null } }
  val holds = ui.everything.any { it.workerId == id }
  if (removing) AlertDialog({ removing = false }, title = { Text("Remove ${w.name}?") },
    text = { Text(if (past.isEmpty() && !holds) "The name is deleted." else "The name leaves the search. Money already taken stays in the accounts.") },
    confirmButton = { TextButton({
      removing = false
      ui.scope.launch { if (past.isEmpty() && !holds) ui.store.removeWorker(w) else ui.store.editWorker(w.copy(active = false)) }
      ui.back()
    }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton({ removing = false }) { Text("Cancel") } })
  Page(bottom = {
    if (w.active) BigButton("Enter amount for ${ui.day(ui.date)}") { entering = ui.date }
    else BigButton("Bring back") { ui.scope.launch { ui.store.editWorker(w.copy(active = true)) } }
  }) {
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ renaming = true }, Modifier.weight(1f)) { Text("Rename") }
        if (w.active) OutlinedButton({ removing = true }, Modifier.weight(1f)) { Text("Remove") }
      }
    }
    item { Text("Total taken ${rupees(past.sumOf { it.amount })}", style = MaterialTheme.typography.titleLarge) }
    items(past, key = { "${it.date}|${it.page}" }) { a ->
      LinkRow(ui.day(a.date) + if (a.page > 0) " · Settlement ${a.page}" else "", amount = rupees(a.amount)) {
        if (a.page > 0) { ui.openDay(a.date, "settled") } else entering = a.date
      }
    }
  }
}
