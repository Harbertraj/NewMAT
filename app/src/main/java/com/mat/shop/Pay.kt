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

/** The marked shops with what each one owes already filled in. Every box can be changed. Rent and coolie
 *  each have a less box: typing there lowers the amount above it, and an amount typed short shows as less. */
@Composable fun PayManyScreen(ui: Ui, list: List<Entry>, save: (List<Entry>, List<Entry>) -> Unit) {
  var byGpay by rememberSaveable { mutableStateOf(false) }
  val typed = remember { mutableStateMapOf<String, String>() } // boxes changed by hand, "shopId:r" or "shopId:c"
  val typedLess = remember { mutableStateMapOf<String, String>() }
  val toCollect = list.sumOf { pending(it.due, it.received) }
  val filled = payMany(list, toCollect, byGpay)
  val rows = list.mapIndexed { i, e ->
    val auto = filled[i]
    val autoRent = auto.paidRent - e.paidRent
    val autoCoolie = auto.paidCoolie - e.paidCoolie
    val rentText = typed["${e.date}|${e.shopId}:r"]
    val coolieText = typed["${e.date}|${e.shopId}:c"]
    val autoOld = auto.paidOld - e.paidOld
    val old = typed["${e.date}|${e.shopId}:o"]?.let { it.toLongOrNull() ?: 0L } ?: autoOld
    val rent = rentText?.let { it.toLongOrNull() ?: 0L } ?: autoRent
    val coolie = coolieText?.let { it.toLongOrNull() ?: 0L } ?: autoCoolie
    val wallet = auto.received - e.received - autoOld - autoRent - autoCoolie
    var after = payShop(e, rent, coolie, wallet, true, true, byGpay, old)
    // a shop given up in full takes no money, but its less is still recorded
    if (old + rent + coolie + wallet == 0L) after = e.copy(
      rentLess = e.rentLess + (typedLess["${e.date}|${e.shopId}:r"]?.toLongOrNull() ?: 0L),
      coolieLess = e.coolieLess + (typedLess["${e.date}|${e.shopId}:c"]?.toLongOrNull() ?: 0L))
    PayRow(e, old, rent, coolie, after)
  }
  val received = rows.sumOf { it.after.received - it.before.received }
  val less = rows.sumOf { it.after.less - it.before.less }
  val balance = rows.sumOf { pending(it.after.due, it.after.received) }
  val c = MaterialTheme.colorScheme
  val small = MaterialTheme.typography.bodySmall

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceVariant) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text("Total ${rupees(received)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          val old = rows.sumOf { it.old }
          Text("Rent ${rupees(rows.sumOf { it.rent })} · Coolie ${rupees(rows.sumOf { it.coolie })}" +
            (if (old > 0) " · Old ${rupees(old)}" else "") + " · To collect ${rupees(toCollect)}", style = small, color = c.onSurfaceVariant)
        }
      }
      Segmented(listOf("Cash", "GPay"), if (byGpay) 1 else 0) { byGpay = it == 1 }
      rows.forEach { row ->
        val e = row.before
        val name = ui.shop(e.shopId)?.name ?: ""
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = c.surfaceContainer) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Badge(name, pending(row.after.due, row.after.received) == 0L && row.after.received > e.received)
              Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (list.any { it.date != e.date }) Text(ui.day(e.date), style = small, color = c.onSurfaceVariant)
              }
              Text(rupees(row.after.received - e.received), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = c.secondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              @Composable fun box(label: String, key: String, value: Long) =
                OutlinedTextField(typed[key] ?: if (value == 0L) "" else "$value",
                  { new -> typed[key] = new.filter { it.isDigit() }.take(9); typedLess.remove(key) }, Modifier.weight(1f), singleLine = true,
                  shape = RoundedCornerShape(12.dp), label = { Text(label) }, placeholder = { Text("0") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
              box("Rent of ${rupees(e.netRent - e.paidRent)}", "${e.date}|${e.shopId}:r", row.rent)
              box("Coolie of ${rupees(e.netCoolie - e.paidCoolie)}", "${e.date}|${e.shopId}:c", row.coolie)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              @Composable fun lessBox(label: String, key: String, owed: Long, paying: Long) =
                OutlinedTextField(typedLess[key] ?: "", { new ->
                  val digits = new.filter { it.isDigit() }.take(9)
                  val less = minOf(digits.toLongOrNull() ?: 0L, owed)
                  if (digits.isEmpty()) { typedLess.remove(key); typed.remove(key) }
                  else { typedLess[key] = "$less"; typed[key] = "${owed - less}" }
                }, Modifier.weight(1f), singleLine = true, enabled = owed > 0, shape = RoundedCornerShape(12.dp),
                  label = { Text(label) }, placeholder = { pending(owed, paying).let { if (it > 0) Text("$it") } },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
              lessBox("Rent less", "${e.date}|${e.shopId}:r", e.netRent - e.paidRent, row.rent)
              lessBox("Coolie less", "${e.date}|${e.shopId}:c", e.netCoolie - e.paidCoolie, row.coolie)
            }
            if (e.old - e.paidOld > 0) OutlinedTextField(typed["${e.date}|${e.shopId}:o"] ?: if (row.old == 0L) "" else "${row.old}",
              { new -> typed["${e.date}|${e.shopId}:o"] = new.filter { it.isDigit() }.take(9) }, Modifier.fillMaxWidth(), singleLine = true,
              shape = RoundedCornerShape(12.dp), label = { Text("Old of ${rupees(e.old - e.paidOld)}") }, placeholder = { Text("0") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            if (e.note.isNotEmpty()) Text(e.note, style = small, color = c.onSurfaceVariant)
            val shopLess = row.after.less - e.less
            val shopBalance = pending(row.after.due, row.after.received)
            val notes = listOfNotNull(
              if (shopLess > 0) "Less ${rupees(shopLess)}" else null,
              if (shopBalance > 0) "Balance ${rupees(shopBalance)}" else null,
              if (row.after.walletAmount > 0) "Earnings ${rupees(row.after.walletAmount)}" else null)
            if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = small, color = c.tertiary)
          }
        }
      }
    }
    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Received ${rupees(received)} · Less ${rupees(less)} · Balance ${rupees(balance)}", fontWeight = FontWeight.Bold)
      BigButton("Save ${rupees(received)}", enabled = received > 0 || less > 0) {
        val changed = rows.filter { it.after != it.before }
        save(changed.map { it.before }, changed.map { it.after })
      }
    }
  }
}

private class PayRow(val before: Entry, val old: Long, val rent: Long, val coolie: Long, val after: Entry)
