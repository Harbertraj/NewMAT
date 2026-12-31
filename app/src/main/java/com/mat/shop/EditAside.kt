package com.mat.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** All the amounts of one set list or worker entry, on the calculator. [done] closes the page. */
@Composable fun EditAsidePage(ui: Ui, e: Entry, done: () -> Unit) {
  BackHandler { done() }
  val c = MaterialTheme.colorScheme
  // the set list shows an amount filled from money as nothing
  fun own(expr: String, v: Long) = if (e.workerId == 0L && filled(expr)) 0L else v
  // in the order of AsideEdit: rent, freight, coolie, earnings, then the three less
  val start = listOf(own(e.rentExpr, e.baseRent), e.freight, own(e.coolieExpr, e.coolie), e.deposit,
    e.rentLess - e.freightLess, e.freightLess, e.coolieLess)
  val labels = listOf("Rent", "Freight", "Coolie", "Earnings", "Rent less", "Freight less", "Coolie less")
  val id = "${e.date}|${e.shopId}|${e.page}"
  var changed by rememberSaveable(id) { mutableStateOf("") } // "box:amount" of each box typed in
  var active by rememberSaveable(id) { mutableIntStateOf(0) }
  var typed by rememberSaveable(id) { mutableStateOf("") }
  var history by rememberSaveable(id) { mutableStateOf("") } // the sum that "=" answered
  val set = changed.split(',').filter { it.isNotEmpty() }.associate { it.substringBefore(':').toInt() to it.substringAfter(':').toLong() }
  fun value(i: Int) = set[i] ?: start[i]
  // a less can never be more than its charge
  val charge = mapOf(4 to 0, 5 to 1, 6 to 2)
  fun shown(i: Int) = charge[i]?.let { minOf(value(i), value(it)) } ?: value(i)
  val edit = AsideEdit(set[0], set[1], set[2], set[3], set[4], set[5], set[6])
  val after = editAsideEntry(e, edit)
  val valid = typed.isEmpty() || calc(Pad(typed).expr) != null

  fun pick(i: Int) { active = i; typed = ""; history = "" }
  fun put(v: Long) { changed = (set + (active to v)).entries.joinToString(",") { "${it.key}:${it.value}" } }
  fun tap(key: String) {
    // a digit replaces the amount in the box; a sign carries on from it
    val now = if (typed.isNotEmpty()) Pad(typed, history)
      else if (key.first().isDigit() || key == "⌫") Pad() else Pad(shown(active).toString())
    val next = press(now, key)
    typed = next.typed; history = next.history
    if (next.typed.isEmpty()) { if (key == "C" || key == "⌫") put(0) }
    else calc(next.expr)?.takeIf { it in 0..999_999_999 }?.let { put(it) }
  }

  @Composable fun box(i: Int, modifier: Modifier) {
    val on = active == i
    val usable = charge[i]?.let { value(it) > 0 } ?: true
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (on) c.primaryContainer else c.surfaceContainer,
      border = if (usable) BorderStroke(if (on) 2.dp else 1.dp, c.primary) else null) {
      Column(Modifier.clickable(enabled = usable) { pick(i) }.padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(labels[i], style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
        // a charge is shown after its less, except while it is being typed
        val less = if (i == 0) shown(4) else if (i == 1) shown(5) else if (i == 2) shown(6) else 0L
        Text(rupees(if (on) shown(i) else shown(i) - less), style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold, maxLines = 1)
      }
    }
  }

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(done) { Icon(Icons.Filled.Close, "Close without saving") }
      Text(ui.shop(e.shopId)?.name ?: "", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (i in listOf(0, 2, 1, 3)) box(i, Modifier.weight(1f)) }
      // the same amounts as the rent and freight boxes above show
      RentFreightTotal((if (active == 0) shown(0) else shown(0) - shown(4)) + (if (active == 1) shown(1) else shown(1) - shown(5)))
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (i in listOf(4, 6, 5)) box(i, Modifier.weight(1f))
        Spacer(Modifier.weight(1f))
      }
      if (e.old > 0) Text(oldNote(e.oldRent, e.oldCoolie).removePrefix(" · "), color = c.tertiary, fontWeight = FontWeight.Bold)
      if (e.received > 0) Text("Already received ${rupees(e.received)}", color = c.onSurfaceVariant)
      if (e.note.isNotEmpty()) Text(e.note, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
      Text("To collect ${rupees(pending(after.due, after.received))}", style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold)
    }
    CalcDisplay(Pad(typed, history), rupees(shown(active)), labels[active])
    CalcKeypad(44.dp) { tap(it) }
    Box(Modifier.padding(vertical = 10.dp)) {
      BigButton("Save", enabled = valid) {
        ui.scope.launch { ui.store.editAside(e, edit) }
        done()
      }
    }
  }
}
