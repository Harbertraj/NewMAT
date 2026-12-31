package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** The marked shops with what each one owes already filled in. For each shop: rent, coolie and the total
 *  received on top, the two less boxes and the earnings below. Every box can be changed. */
@Composable fun PayManyScreen(ui: Ui, list: List<Entry>, save: (List<Entry>, List<Entry>) -> Unit) {
  var byGpay by rememberSaveable { mutableStateOf(false) }
  // boxes changed by hand: "date|shopId:" then t, r, c, o, e, rl or cl
  val typed = remember { mutableStateMapOf<String, String>() }
  fun key(e: Entry, box: String) = "${e.date}|${e.shopId}:$box"
  val rows = list.map { e ->
    fun value(box: String) = typed[key(e, box)]?.let { it.toLongOrNull() ?: 0L }
    e to payPlan(e, PayInput(value("t"), value("r"), value("c"), value("o"), value("e"), value("rl") ?: 0L, value("cl") ?: 0L, value("f"), value("fl") ?: 0L), byGpay)
  }
  val toCollect = list.sumOf { pending(it.due, it.received) }
  val received = rows.sumOf { it.second.total }
  val earnings = rows.sumOf { it.second.earnings }
  val less = rows.sumOf { it.second.after.less - it.first.less }
  val balance = rows.sumOf { pending(it.second.after.due, it.second.after.received) }
  val c = MaterialTheme.colorScheme
  val small = MaterialTheme.typography.bodySmall

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceVariant) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text("Total ${rupees(received)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          val old = rows.sumOf { it.second.old }
          Text("Rent ${rupees(rows.sumOf { it.second.rent })}${freightNote(rows.sumOf { it.second.freight })} · Coolie ${rupees(rows.sumOf { it.second.coolie })}" +
            (if (old > 0) " · Old ${rupees(old)}" else "") + " · Earnings ${rupees(earnings)} · To collect ${rupees(toCollect)}",
            style = small, color = c.onSurfaceVariant)
        }
      }
      Segmented(listOf("Cash", "GPay"), if (byGpay) 1 else 0) { byGpay = it == 1 }
      rows.forEach { (e, plan) ->
        val name = ui.shop(e.shopId)?.name ?: ""
        val dueOld = e.old - e.paidOld
        val dueRent = e.netBaseRent - e.paidBaseRent
        val dueFreight = e.netFreight - e.paidFreight
        val dueCoolie = e.netCoolie - e.paidCoolie
        @Composable fun box(label: String, box: String, value: Long, modifier: Modifier, enabled: Boolean = true,
                            change: (String) -> Unit) =
          OutlinedTextField(typed[key(e, box)] ?: if (value == 0L) "" else "$value",
            { new -> change(new.filter { it.isDigit() }.take(9)) }, modifier, singleLine = true, enabled = enabled,
            shape = RoundedCornerShape(12.dp), label = { Text(label, maxLines = 1) }, placeholder = { Text("0") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        // a charge typed by hand replaces what its less box did
        fun charge(box: String, lessBox: String, text: String) { typed[key(e, box)] = text; typed.remove(key(e, lessBox)) }
        fun lessOf(box: String, lessBox: String, owed: Long, text: String) {
          typed.remove(key(e, box))
          if (text.isEmpty()) typed.remove(key(e, lessBox)) else typed[key(e, lessBox)] = "${minOf(text.toLong(), owed)}"
        }
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = c.surfaceContainer) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Badge(name, pending(plan.after.due, plan.after.received) == 0L && plan.total > 0)
              Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (list.any { it.date != e.date }) Text(ui.day(e.date), style = small, color = c.onSurfaceVariant)
              }
              Text(rupees(plan.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.secondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              box("Rent", "r", plan.rent, Modifier.weight(1f)) { charge("r", "rl", it) }
              box("Coolie", "c", plan.coolie, Modifier.weight(1f)) { charge("c", "cl", it) }
              box("Freight", "f", plan.freight, Modifier.weight(1f)) { charge("f", "fl", it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              box("Total", "t", plan.total, Modifier.weight(1f)) {
                if (it.isEmpty()) typed.remove(key(e, "t")) else typed[key(e, "t")] = it
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              box("Rent less", "rl", 0, Modifier.weight(1f), dueRent > 0) { lessOf("r", "rl", dueRent, it) }
              box("Coolie less", "cl", 0, Modifier.weight(1f), dueCoolie > 0) { lessOf("c", "cl", dueCoolie, it) }
              box("Freight less", "fl", 0, Modifier.weight(1f), dueFreight > 0) { lessOf("f", "fl", dueFreight, it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              box("Earnings", "e", plan.earnings, Modifier.weight(1f)) {
                // earnings typed by hand are added on top, so the total is worked out again
                if (typed.containsKey(key(e, "t"))) {
                  typed[key(e, "r")] = "${plan.rent}"; typed[key(e, "f")] = "${plan.freight}"; typed[key(e, "c")] = "${plan.coolie}"; typed.remove(key(e, "t"))
                }
                typed[key(e, "e")] = it
              }
            }
            if (dueOld > 0) box("Old of ${rupees(dueOld)}", "o", plan.old, Modifier.fillMaxWidth()) { typed[key(e, "o")] = it }
            if (e.note.isNotEmpty()) Text(e.note, style = small, color = c.onSurfaceVariant)
            val shopLess = plan.after.less - e.less
            val shopBalance = pending(plan.after.due, plan.after.received)
            val notes = listOfNotNull(
              if (shopLess > 0) "Less ${rupees(shopLess)}" else null,
              if (shopBalance > 0) "Balance ${rupees(shopBalance)}" else null)
            if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = small, color = c.tertiary)
          }
        }
      }
    }
    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Received ${rupees(received)} · Less ${rupees(less)} · Balance ${rupees(balance)}", fontWeight = FontWeight.Bold)
      val changed = rows.filter { it.second.after != it.first }
      BigButton("Save ${rupees(received)}", enabled = changed.isNotEmpty()) {
        save(changed.map { it.first }, changed.map { it.second.after })
      }
    }
  }
}
