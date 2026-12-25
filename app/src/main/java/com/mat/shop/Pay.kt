package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One amount for all the marked shops. It fills each shop's rent and coolie, and every box can be changed. */
@Composable fun PayManyDialog(ui: Ui, list: List<Entry>, close: () -> Unit, save: (List<Entry>, List<Entry>) -> Unit) {
  var total by remember { mutableStateOf("") }
  var byGpay by remember { mutableStateOf(false) }
  var shortIsLess by remember { mutableStateOf(false) } // for money that ran out while filling by itself
  val typed = remember { mutableStateMapOf<String, String>() } // boxes changed by hand, "shopId:r" or "shopId:c"
  val amount = calc(total)
  val filled = payMany(list, amount ?: 0L, byGpay)
  val rows = list.mapIndexed { i, e ->
    val auto = filled[i]
    val autoRent = auto.paidRent - e.paidRent
    val autoCoolie = auto.paidCoolie - e.paidCoolie
    val rentText = typed["${e.shopId}:r"]
    val coolieText = typed["${e.shopId}:c"]
    val rent = rentText?.let { it.toLongOrNull() ?: 0L } ?: autoRent
    val coolie = coolieText?.let { it.toLongOrNull() ?: 0L } ?: autoCoolie
    val wallet = auto.received - e.received - autoRent - autoCoolie
    // a box typed short is given up; so is what the amount could not cover, when asked
    val lessRent = rentText != null && rent > 0 || shortIsLess && amount != null && amount > 0
    val lessCoolie = coolieText != null && coolie > 0 || shortIsLess && amount != null && amount > 0
    PayRow(e, rent, coolie, payShop(e, rent, coolie, wallet, lessRent, lessCoolie, byGpay))
  }
  val received = rows.sumOf { it.after.received - it.before.received }
  val less = rows.sumOf { it.after.less - it.before.less }
  val balance = rows.sumOf { pending(it.after.due, it.after.received) }
  val toCollect = list.sumOf { pending(it.due, it.received) }
  val c = MaterialTheme.colorScheme
  val small = MaterialTheme.typography.bodySmall

  Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(top = 24.dp), Alignment.BottomCenter) {
      Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = c.surface) {
        Column(Modifier.padding(horizontal = 16.dp)) {
          Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
              Text("Pay ${list.size} shops", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
              Text("To collect ${rupees(toCollect)}", style = small, color = c.onSurfaceVariant)
            }
            TextButton(close) { Text("Cancel") }
          }
          Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(total, { total = it; typed.clear() }, Modifier.fillMaxWidth(), singleLine = true,
              shape = RoundedCornerShape(16.dp), label = { Text("Amount received") }, isError = amount == null,
              textStyle = MaterialTheme.typography.headlineSmall, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            Segmented(listOf("Cash", "GPay"), if (byGpay) 1 else 0) { byGpay = it == 1 }
            rows.forEach { row ->
              val e = row.before
              val name = ui.shop(e.shopId)?.name ?: ""
              Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = c.surfaceContainer) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Badge(name, pending(row.after.due, row.after.received) == 0L && row.after.received > e.received)
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(rupees(row.after.received - e.received), style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold, color = c.secondary)
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable fun box(label: String, key: String, value: Long) =
                      OutlinedTextField(typed[key] ?: if (value == 0L) "" else "$value",
                        { new -> typed[key] = new.filter { it.isDigit() }.take(9) }, Modifier.weight(1f), singleLine = true,
                        shape = RoundedCornerShape(12.dp), label = { Text(label) }, placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    box("Rent of ${rupees(e.netRent - e.paidRent)}", "${e.shopId}:r", row.rent)
                    box("Coolie of ${rupees(e.netCoolie - e.paidCoolie)}", "${e.shopId}:c", row.coolie)
                  }
                  val shopLess = row.after.less - e.less
                  val shopBalance = pending(row.after.due, row.after.received)
                  val notes = listOfNotNull(
                    if (shopLess > 0) "Less ${rupees(shopLess)}" else null,
                    if (shopBalance > 0) "Balance ${rupees(shopBalance)}" else null,
                    if (row.after.walletAmount > 0) "Wallet ${rupees(row.after.walletAmount)}" else null)
                  if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = small, color = c.tertiary)
                }
              }
            }
          }
          Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (amount != null && amount > 0 && (balance > 0 || shortIsLess)) Row(verticalAlignment = Alignment.CenterVertically) {
              Text("Add the short amount to Less", Modifier.weight(1f))
              Switch(shortIsLess, { shortIsLess = it })
            }
            Text("Received ${rupees(received)} · Less ${rupees(less)} · Balance ${rupees(balance)}", fontWeight = FontWeight.Bold)
            if (amount != null && amount > 0 && amount != received)
              Text("Amount typed ${rupees(amount)}, shops add up to ${rupees(received)}", style = small, color = c.error)
            BigButton("Save ${rupees(received)}", enabled = received > 0) {
              val changed = rows.filter { it.after != it.before }
              save(changed.map { it.before }, changed.map { it.after })
            }
          }
        }
      }
    }
  }
}

private class PayRow(val before: Entry, val rent: Long, val coolie: Long, val after: Entry)
