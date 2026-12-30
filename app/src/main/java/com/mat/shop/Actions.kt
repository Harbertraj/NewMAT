package com.mat.shop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** One day a balance can be moved to: [title] in the sheet, [short] in the bar, [day] shown at the side. */
class MoveChoice(val title: String, val short: String, val day: String, val run: () -> Unit)

/** The options of a long-pressed shop, in a sheet within reach of the thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ShopActions(name: String, day: String, amount: String, paid: Boolean, close: () -> Unit,
                            moves: List<MoveChoice>, setList: () -> Unit, deleteNote: String, delete: () -> Unit,
                            back: (() -> Unit)? = null, backTitle: String = "", backNote: String = "", select: (() -> Unit)? = null, call: (() -> Unit)? = null, worker: (() -> Unit)? = null) {
  val c = MaterialTheme.colorScheme
  ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = c.surfaceContainerHigh) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Badge(name, paid)
        Column(Modifier.weight(1f)) {
          Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Text(day, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(amount, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = if (paid) c.secondary else c.tertiary)
          Text(if (paid) "Paid" else "Pending", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
      }
      HorizontalDivider(Modifier.padding(bottom = 4.dp), color = c.outlineVariant)
      if (call != null) Action(Icons.Filled.Call, "Call", "Opens the dialler", c.primary, onClick = call)
      if (select != null) Action(Icons.Filled.Check, "Select", "Mark several shops to pay or move", c.primary, onClick = select)
      if (back != null) Action(Icons.AutoMirrored.Filled.ArrowBack, backTitle, backNote, c.primary, onClick = back)
      moves.forEach { Action(Icons.AutoMirrored.Filled.ArrowForward, it.title, "Carries on every day until paid",
        c.primary, side = it.day, onClick = it.run) }
      Action(Icons.AutoMirrored.Filled.List, "Move to set list", "Kept on record, left out of totals", c.primary, onClick = setList)
      if (worker != null) Action(Icons.Filled.Person, "Move to worker", "Listed under the worker, left out of totals", c.primary, onClick = worker)
      HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.outlineVariant)
      Action(Icons.Filled.Delete, "Delete", deleteNote, c.error, c.error, onClick = delete)
    }
  }
}

/** One choice: what it is, and in small type what it will do. */
@Composable private fun Action(icon: ImageVector, title: String, detail: String, tint: Color,
                               titleColor: Color = Color.Unspecified, side: String = "", onClick: () -> Unit) =
  Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.Transparent) {
    Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Surface(Modifier.size(42.dp), shape = RoundedCornerShape(14.dp), color = tint.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
      }
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (side.isNotEmpty()) Text(side, style = MaterialTheme.typography.titleSmall, color = tint)
    }
  }

/** Replaces the title bar while shops are marked. */
@Composable fun SelectionHeader(count: Int, allLabel: String, all: () -> Unit, close: () -> Unit) =
  Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(close) { Icon(Icons.Filled.Close, "Stop marking") }
    Text("$count selected", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
    TextButton(all) { Text(allLabel) }
  }

/** Rent and coolie of one marked shop. [save] gets null for an amount that was not changed. */
@Composable fun EditCharges(name: String, rent: Long, coolie: Long, close: () -> Unit, save: (Long?, Long?) -> Unit) {
  var r by remember { mutableStateOf(if (rent == 0L) "" else "$rent") }
  var k by remember { mutableStateOf(if (coolie == 0L) "" else "$coolie") }
  val newRent = calc(r); val newCoolie = calc(k)
  AlertDialog(close, title = { Text(name) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AmountField("Rent", r, Modifier.fillMaxWidth()) { r = it }
        AmountField("Coolie", k, Modifier.fillMaxWidth()) { k = it }
      }
    },
    confirmButton = { TextButton({ save(newRent.takeIf { it != rent }, newCoolie.takeIf { it != coolie }) },
      enabled = newRent != null && newRent >= 0 && newCoolie != null && newCoolie >= 0) { Text("Save") } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** A list whose rows are marked by holding one: while [count] is above zero the header with Select all
 *  replaces the title bar, and Back stops marking. */
@Composable fun Markable(ui: Ui, count: Int, all: () -> Unit, close: () -> Unit, content: @Composable () -> Unit) {
  val on = count > 0
  BackHandler(on) { close() }
  SideEffect { ui.marking.value = on }
  DisposableEffect(Unit) { onDispose { ui.marking.value = false } }
  Column(Modifier.fillMaxSize()) {
    if (on) SelectionHeader(count, "Select all", all, close)
    Box(Modifier.weight(1f)) { content() }
  }
}

/** A tap marks or unmarks only once marking has started; holding starts it. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.markRow(marking: Boolean, toggle: () -> Unit) =
  combinedClickable(onClick = { if (marking) toggle() }, onLongClick = toggle, onLongClickLabel = "Select")

/** What is marked and what can be done with it, in one card under the list. */
@Composable fun SelectionBar(x: Totals, paid: Boolean, any: Boolean, toPay: Long, pay: () -> Unit, moves: List<MoveChoice>,
                             canMoveOn: Boolean, setList: () -> Unit, delete: () -> Unit, worker: (() -> Unit)? = null) {
  val c = MaterialTheme.colorScheme
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = c.surfaceVariant) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(if (paid) "Total" else "To collect", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
          Text(rupees(if (paid) x.due else x.due + x.wallet), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        if (!paid && toPay > 0) Button(pay, Modifier.heightIn(min = 48.dp)) { Text("Pay ${rupees(toPay)}", style = MaterialTheme.typography.titleMedium) }
      }
      val parts = listOfNotNull("Rent ${rupees(x.rent - x.freight)}", if (x.freight > 0) "Freight ${rupees(x.freight)}" else null, "Coolie ${rupees(x.coolie)}", if (x.old > 0) "Old ${rupees(x.old)}" else null)
      val money = if (paid) "\nCash ${rupees(x.cash)} · GPay ${rupees(x.gpayCollected)} · Earnings ${rupees(x.wallet)}" else ""
      Text(parts.joinToString(" · ") + money, Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
      HorizontalDivider(color = c.outline.copy(alpha = 0.3f))
      Row {
        moves.forEach { BarAction(Icons.AutoMirrored.Filled.ArrowForward, it.short, canMoveOn, c.primary, Modifier.weight(1f), it.run) }
        BarAction(Icons.AutoMirrored.Filled.List, "Set list", any, c.primary, Modifier.weight(1f), setList)
        if (worker != null) BarAction(Icons.Filled.Person, "Worker", toPay > 0, c.primary, Modifier.weight(1f), worker)
        BarAction(Icons.Filled.Delete, "Delete", any, c.error, Modifier.weight(1f), delete)
      }
    }
  }
}

class PickAction(val icon: ImageVector, val label: String, val enabled: Boolean = true, val run: () -> Unit)

/** The set list and worker pages' version of [SelectionBar]: what is marked, then one row of actions. */
@Composable fun PickedBar(total: Long, parts: String, actions: List<PickAction>) {
  val c = MaterialTheme.colorScheme
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = c.surfaceVariant) {
    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Column(Modifier.padding(horizontal = 4.dp)) {
        Text("Selected", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        Text(rupees(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(parts, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
      }
      HorizontalDivider(color = c.outline.copy(alpha = 0.3f))
      Row {
        actions.forEach { BarAction(it.icon, it.label, it.enabled, c.primary, Modifier.weight(1f), it.run) }
      }
    }
  }
}

@Composable private fun BarAction(icon: ImageVector, label: String, enabled: Boolean, tint: Color, modifier: Modifier, onClick: () -> Unit) {
  val color = if (enabled) tint else MaterialTheme.colorScheme.outline
  Surface(onClick, modifier, enabled = enabled, shape = RoundedCornerShape(14.dp), color = Color.Transparent) {
    Column(Modifier.heightIn(min = 56.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center) {
      Icon(icon, null, tint = color)
      Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
  }
}
