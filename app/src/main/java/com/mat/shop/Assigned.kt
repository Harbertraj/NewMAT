package com.mat.shop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.launch

/** Which worker takes what is pending on [list]. */
@Composable fun WorkerPicker(ui: Ui, list: List<Entry>, close: () -> Unit, skip: Long = 0, pick: (Worker) -> Unit) {
  val active = ui.workers.filter { it.active && it.id != skip }
  AlertDialog(close, title = { Text("Move ${rupees(list.sumOf { pending(it.due, it.received) })} to worker") },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (active.isEmpty()) Text(if (skip == 0L) "No employees yet. Add one first." else "No other employee. Add one first.")
        active.forEach { w -> LinkRow(w.name, leading = { Badge(w.name) }) { pick(w) } }
      }
    },
    confirmButton = { if (active.isEmpty()) TextButton({ close(); ui.go("workers") }) { Text("Add employee") } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** Every worker who was given shops, with the amount. */
@Composable fun WorkerListScreen(ui: Ui) {
  val given = ui.everything.filter { it.workerId > 0 }.groupBy { it.workerId }
  val workers = ui.workers.filter { it.active || it.id in given }
  fun sum(list: List<Entry>) = list.sumOf { pending(it.due, it.received) }
  Page(swipe = Modifier.daySwipe(ui)) {
    item { DateBar(ui) }
    if (workers.isEmpty()) item { Text("No employees yet. Add them in Accounts, Employees.") }
    else item {
      Text("Given on this day ${rupees(sum(given.values.flatten().filter { setDay(it) == ui.date }))}",
        style = MaterialTheme.typography.titleMedium)
    }
    items(workers, key = { it.id }) { w ->
      val all = given[w.id].orEmpty()
      val day = all.filter { setDay(it) == ui.date }
      LinkRow(w.name, if (all.isEmpty()) "Nothing given" else "All days ${rupees(sum(all))}",
        amount = if (day.isEmpty()) "" else rupees(sum(day)), leading = { Badge(w.name) }) { ui.go("assigned:${w.id}") }
    }
  }
}

/** One worker: the shops given, day by day, with their rent and coolie. */
@Composable fun AssignedScreen(ui: Ui, id: Long) {
  var selected by remember(id) { mutableStateOf(setOf<String>()) }
  val rows = ui.everything.filter { it.workerId == id }
    .sortedWith(compareByDescending<Entry> { setDay(it) }.thenBy { ui.shop(it.shopId)?.name?.lowercase() })
  fun key(e: Entry) = "${e.date}|${e.shopId}|${e.page}"
  val picked = rows.filter { key(it) in selected }
  var editing by remember(id) { mutableStateOf<Entry?>(null) }
  var toAssign by remember(id) { mutableStateOf<List<Entry>?>(null) } // waiting for another worker
  toAssign?.let { list ->
    WorkerPicker(ui, list, close = { toAssign = null }, skip = id) { w ->
      toAssign = null
      ui.scope.launch {
        val change = ui.store.workerToWorker(list, w)
        ui.message("${list.size} moved to ${w.name}", "Undo") { ui.store.undo(change) }
      }
      selected = emptySet()
    }
  }
  Markable(ui, picked.size, all = { selected = rows.map(::key).toSet() }, close = { selected = emptySet() },
    over = editing?.let { e -> { EditAsidePage(ui, e) { editing = null; selected = emptySet() } } }) {
  Page(bottom = if (rows.isEmpty()) null else ({
    if (picked.isEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ColumnTotals(rows.map { it.netBaseRent }, rows.map { it.netCoolie }, freightNote(rows.sumOf { it.netFreight }) +
        oldNote(rows.sumOf { it.oldRent }, rows.sumOf { it.oldCoolie }) + walletNote(rows.sumOf { it.deposit }))
      Text("Total ${rupees(rows.sumOf { pending(it.due, it.received) })}", style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold)
    } else PickedBar(picked.sumOf { pending(it.due, it.received) },
      "Rent ${rupees(picked.sumOf { it.netBaseRent })} · Coolie ${rupees(picked.sumOf { it.netCoolie })}" +
        freightNote(picked.sumOf { it.netFreight }) + oldNote(picked.sumOf { it.oldRent }, picked.sumOf { it.oldCoolie }) +
        walletNote(picked.sumOf { it.deposit }),
      listOf(
        PickAction(Icons.Filled.Edit, "Edit", picked.size == 1) { editing = picked[0] },
        PickAction(Icons.Filled.Person, "Worker") { toAssign = picked },
        PickAction(Icons.AutoMirrored.Filled.List, "Set list") {
          val list = picked
          ui.scope.launch {
            val change = ui.store.workerToSet(list)
            ui.message("${list.size} moved to set list", "Undo") { ui.store.undo(change) }
          }
          selected = emptySet()
        },
        PickAction(Icons.AutoMirrored.Filled.ArrowForward, "To collect") {
          val list = picked
          ui.scope.launch {
            val change = ui.store.unsetTo(list, LocalDate.now().toString())
            ui.message("${list.size} moved back", "Undo") { ui.store.undo(change) }
          }
          selected = emptySet()
        }))
  })) {
    if (rows.isEmpty()) item { Text("Nothing given to this worker.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
    rows.groupBy { setDay(it) }.forEach { (day, list) ->
      item(key = "day|$day") { Heading("${ui.day(day)} · ${rupees(list.sumOf { pending(it.due, it.received) })}") }
      item(key = "head|$day") { AmountRow("Shop", "Rent", "Coolie", strong = true) }
      items(list, key = { key(it) }) { e ->
        val on = key(e) in selected
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
          color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
          AmountRow((ui.shop(e.shopId)?.name ?: "") + (if (e.date == day) "" else " · ${ui.day(e.date)}") +
            freightNote(e.netFreight) + oldNote(e.oldRent, e.oldCoolie) + walletNote(e.deposit) + lessNote(e.less),
            rupees(e.netBaseRent), rupees(e.netCoolie),
            Modifier.markRow(picked.isNotEmpty()) { selected = if (on) selected - key(e) else selected + key(e) }
              .heightIn(min = 52.dp).padding(vertical = 8.dp))
        }
      }
    }
    if (rows.isNotEmpty()) item { Text("Hold a shop to select, edit or move it.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
      style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
  }
  }
}
