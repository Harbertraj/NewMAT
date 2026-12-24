package com.mat.shop

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private fun copyFrom(ui: Ui, from: String) {
  ui.scope.launch {
    val have = ui.everything.filter { it.date == ui.date }.map { it.shopId }.toSet()
    val n = ui.store.day(from).count { it.shopId !in have }
    ui.store.copyDay(from, ui.date)
    ui.message("Copied $n shops")
  }
}

/** The strip under the Paid list. */
@Composable fun PaidTotals(x: Totals) =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    Column(Modifier.padding(vertical = 10.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Row {
        listOf("Rent" to x.rent, "Coolie" to x.coolie, "Total" to x.due).forEach { (label, amount) ->
          Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(rupees(amount), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          }
        }
      }
      // extra money sits in the wallet, so what came in can be more than the total
      if (x.wallet > 0) Text("Received ${rupees(x.received)} · Wallet ${rupees(x.wallet)}",
        style = MaterialTheme.typography.bodySmall)
    }
  }

/** Deletes only the payment, so the shop goes back to To collect. */
@Composable fun DeletePaymentDialog(ui: Ui, e: Entry, close: () -> Unit) {
  val name = ui.shop(e.shopId)?.name ?: ""
  AlertDialog(close, title = { Text("Delete payment from $name?") },
    text = { Text("${rupees(e.received)} received is deleted and the shop goes back to To collect.") },
    confirmButton = { TextButton({
      close()
      val after = unpaid(e)
      ui.scope.launch { ui.store.save(after) }
      ui.message("Payment deleted", "Undo") { if (ui.store.day(e.date).any { it == after }) ui.store.save(e) }
    }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** The home screen: one day's money, then the shops still to visit. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun TodayScreen(ui: Ui) {
  val context = LocalContext.current
  var query by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableIntStateOf(0) }
  fun done(e: Entry) = status(total(e.rent, e.coolie), e.received) == 2
  val doneCount = ui.entries.count(::done)
  val name = { e: Entry -> ui.shop(e.shopId)?.name ?: "" }
  val rows = ui.entries.filter { done(it) == (filter == 1) && name(it).contains(query, true) }.sortedBy { name(it).lowercase() }
  var chosen by remember { mutableStateOf<Entry?>(null) } // long-pressed, showing its two options
  var removing by remember { mutableStateOf<Entry?>(null) }
  removing?.let { e ->
    // a paid shop loses only its payment and goes back to To collect
    if (done(e) && e.received > 0) DeletePaymentDialog(ui, e) { removing = null }
    else AlertDialog({ removing = null }, title = { Text("Remove ${name(e)}?") },
      text = { Text("It is removed from this day only." + if (e.received > 0) " ${rupees(e.received)} received will be removed too." else "") },
      confirmButton = { TextButton({
        removing = null
        ui.scope.launch { ui.store.delete(e) }
        ui.message("Entry removed", "Undo") { if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.save(e) }
      }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
      dismissButton = { TextButton({ removing = null }) { Text("Cancel") } })
  }
  // the latest earlier day that has shops, so a holiday in between does not matter
  val last = ui.everything.filter { it.date < ui.date }.maxOfOrNull { it.date }
  val setCount = ui.everything.count { it.date == ui.date && it.inSet }
  var selecting by remember(ui.date) { mutableStateOf(false) }
  var selected by remember(ui.date) { mutableStateOf(setOf<Long>()) }
  var toMove by remember(ui.date) { mutableStateOf<List<Entry>?>(null) } // waiting for a yes
  var confirmDelete by remember(ui.date) { mutableStateOf(false) }
  val picked = ui.entries.filter { it.shopId in selected }
  fun stopSelecting() { selecting = false; selected = emptySet() }
  fun move(list: List<Entry>) {
    ui.scope.launch { ui.store.move(list, true) }
    ui.message("${list.size} moved to set list", "Undo") { ui.store.move(list, false) }
    stopSelecting()
  }
  BackHandler(selecting) { stopSelecting() }
  fun openShop(e: Entry) = ui.go("${entryPage(e)}:${e.shopId}@${e.date}")
  // money already received leaves the totals too, so ask first
  fun askMove(list: List<Entry>) { if (list.any { it.received > 0 }) toMove = list else move(list) }
  fun deleteAll() {
    val list = picked
    ui.scope.launch { list.forEach { ui.store.delete(it) } }
    ui.message("${list.size} deleted", "Undo") {
      val have = ui.store.day(ui.date).map { it.shopId }.toSet()
      list.filter { it.shopId !in have }.forEach { ui.store.save(it) }
    }
    stopSelecting()
  }
  toMove?.let { list ->
    AlertDialog({ toMove = null }, title = { Text("Move to set list?") },
      text = { Text("${rupees(list.sumOf { it.received })} received will also leave the totals.") },
      confirmButton = { TextButton({ toMove = null; move(list) }) { Text("Move") } },
      dismissButton = { TextButton({ toMove = null }) { Text("Cancel") } })
  }
  if (confirmDelete) AlertDialog({ confirmDelete = false }, title = { Text("Delete ${picked.size} shops?") },
    text = { Text("They are removed from this day only." +
      picked.sumOf { it.received }.let { if (it > 0) " ${rupees(it)} received will be removed too." else "" }) },
    confirmButton = { TextButton({ confirmDelete = false; deleteAll() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } })
  chosen?.let { e ->
    AlertDialog({ chosen = null }, title = { Text(name(e)) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          BigButton("Delete") { chosen = null; removing = e }
          BigButton("Move to set list") { chosen = null; askMove(listOf(e)) }
        }
      },
      confirmButton = { TextButton({ chosen = null }) { Text("Cancel") } })
  }

  Column(Modifier.fillMaxSize()) {
  if (selecting) Column(Modifier.padding(horizontal = 16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("${picked.size} marked", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
      TextButton({ selected = selected + rows.map { it.shopId } }) { Text("Select all") }
      TextButton({ stopSelecting() }) { Text("Cancel") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton({ confirmDelete = true }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = picked.isNotEmpty()) {
        Text("Delete", color = if (picked.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline)
      }
      Button({ askMove(picked) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = picked.isNotEmpty()) { Text("Move to set list") }
    }
  }
  // swipe left for Paid, right for To collect; the bottom tabs still change only by touch
  Box(Modifier.weight(1f).pointerInput(ui.date) {
    var dragged = 0f
    detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = {
      val next = if (dragged < -60.dp.toPx()) 1 else if (dragged > 60.dp.toPx()) 0 else filter
      if (next != filter) { filter = next; stopSelecting() }
    }) { _, amount -> dragged += amount }
  }) {
  val paidRows = ui.entries.filter(::done)
  // list items above the first shop: update card, set list link, tabs, search
  val above = (if (Updater.release != null) 1 else 0) + (if (setCount > 0) 1 else 0) + 1 +
    (if (ui.entries.size > 6 || query.isNotEmpty()) 1 else 0)
  Page(bottom = if (filter != 1 || paidRows.isEmpty()) null else ({ PaidTotals(totals(paidRows)) }),
    index = rows.mapIndexed { i, e -> indexLetter(name(e)) to above + i }) {
    if (Updater.release != null) item { UpdateCard(context, ui.scope) }
    if (setCount > 0) item { LinkRow("Set list", "$setCount shops, not counted in totals") { ui.go("set") } }
    if (ui.entries.isEmpty() && setCount > 0) {
      item { Text("Every shop for this day is in the set list.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
      item { TextButton({ ui.go("add") }, Modifier.fillMaxWidth()) { Text("+ Add shop to this day") } }
    } else if (ui.entries.isEmpty()) {
      item {
        Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Text("No shops on this day", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
          Text(if (ui.shops.isEmpty()) "Add your first shop to begin."
            else "Make today's list, then collect shop by shop.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
      }
      if (ui.shops.isEmpty()) item { BigButton("Add first shop") { ui.go("editadd:0") } }
      else {
        if (last != null) item {
          val count = ui.everything.count { it.date == last }
          val on = LocalDate.parse(last).format(DateTimeFormatter.ofPattern("d MMM", ui.locale))
          BigButton("Same as $on ($count shops)") { copyFrom(ui, last) }
        }
        item { OutlinedButton({ ui.go("add") }, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp)) {
          Text("Choose shops")
        } }
      }
    } else {
      item {
        Segmented(listOf("To collect (${ui.entries.size - doneCount})", "Paid ($doneCount)"),
          filter) { filter = it; stopSelecting() }
      }
      if (ui.entries.size > 6 || query.isNotEmpty()) item { SearchField("Search shop", query) { query = it } }
      if (rows.isEmpty()) item {
        Text(when {
          query.isNotBlank() -> "No shop matches."
          filter == 0 -> "All collected for this day."
          else -> "Nothing paid yet."
        }, Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
      }
      items(rows, key = { it.shopId }) { e ->
        val due = total(e.rent, e.coolie)
        val paid = done(e)
        LinkRow(name(e),
          if (!paid && e.received > 0) "Got ${rupees(e.received)} of ${rupees(due)}"
          else "Rent ${rupees(e.rent)} · Coolie ${rupees(e.coolie)}",
          amount = rupees(if (paid) e.received else pending(due, e.received)),
          amountColor = if (paid) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
          leading = {
            if (selecting) Checkbox(e.shopId in selected, null)
            // holding the circle starts marking; a tap still opens the shop
            else Box(Modifier.size(48.dp).combinedClickable(onClick = { openShop(e) }, onLongClickLabel = "Mark",
              onLongClick = { selecting = true; selected = setOf(e.shopId) }), Alignment.Center) { Badge(name(e), paid) }
          },
          onLongClick = if (selecting) null else ({ chosen = e })) {
          if (selecting) selected = if (e.shopId in selected) selected - e.shopId else selected + e.shopId
          else openShop(e)
        }
      }
      if (filter == 0) item { TextButton({ ui.go("add") }, Modifier.fillMaxWidth()) { Text("+ Add shop to this day") } }
      item { Text("Hold a name for options. Hold the circle to mark many.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
  }
  }
  }
}

/** One shop, one job: type what was handed over and see where it goes. */
@Composable fun CollectScreen(ui: Ui, shopId: Long, date: String) {
  val e = ui.all.firstOrNull { it.date == date && it.shopId == shopId } ?: return
  val due = total(e.rent, e.coolie)
  val left = pending(due, e.received)
  val open = openSide(e.rent, e.coolie, e.rentExpr, e.coolieExpr)
  val oldWallet = extra(due, e.received)
  var typed by rememberSaveable { mutableStateOf(if (left > 0) left.toString() else "") }
  var suggested by rememberSaveable { mutableStateOf(true) } // the first key replaces the suggested amount
  var walletText by rememberSaveable { mutableStateOf<String?>(null) } // null = not touched
  var onWallet by rememberSaveable { mutableStateOf(false) } // which box the keypad is filling
  var walletFresh by rememberSaveable { mutableStateOf(true) } // the first key replaces the old wallet amount
  val now = calc(typed)
  val add = now ?: 0L
  val wallet = walletText?.let { calc(it) ?: 0L } ?: oldWallet
  val x = split(e.rent, e.coolie, e.received + add, open, wallet)
  val remaining = pending(total(x.rent, x.coolie), e.received + add)
  val canSave = now != null && (add > 0 || x != Split(e.rent, e.coolie, oldWallet))
  val c = MaterialTheme.colorScheme

  fun press(key: String) {
    if (onWallet) {
      if (key == "+") return
      val old = if (walletFresh) "" else walletText ?: ""
      val next = if (key == "⌫") old.dropLast(1) else if (old == "0") key else old + key
      // the wallet cannot take more than what is left after the set charge
      val most = split(e.rent, e.coolie, e.received + add, open, Long.MAX_VALUE).wallet
      val value = calc(next)
      if (value != null && value <= most) { walletText = next; walletFresh = false }
      return
    }
    var base = if (suggested && key != "+") "" else typed
    if (key != "+" && key != "⌫" && (base == "0" || base.endsWith("+0"))) base = base.dropLast(1) // no leading zero
    val next = when {
      key == "⌫" -> if (suggested) "" else typed.dropLast(1)
      key == "+" -> if (base.isEmpty() || base.endsWith("+")) base else "$base+"
      else -> base + key
    }
    if (calc(next.removeSuffix("+")) != null) { typed = next; suggested = false }
  }

  @Composable fun box(label: String, value: Long, modifier: Modifier, active: Boolean = false, onClick: (() -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (active) c.primaryContainer else c.surfaceContainer,
      border = if (onClick != null) BorderStroke(if (active) 2.dp else 1.dp, c.primary) else null) {
      Column((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        Text(rupees(value), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      }
    }

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        box("Rent", x.rent, Modifier.weight(1f))
        box("Coolie", x.coolie, Modifier.weight(1f))
        box("Wallet", x.wallet, Modifier.weight(1f), onWallet, if (open == -1) null else ({ onWallet = true; walletFresh = true }))
      }
      if (e.received > 0) Text("Already received ${rupees(e.received)}", color = c.onSurfaceVariant)
      Column(Modifier.fillMaxWidth().clickable { onWallet = false }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Received now", Modifier.padding(top = 8.dp), color = c.onSurfaceVariant)
        Text("₹${typed.ifEmpty { "0" }}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
          color = if (onWallet) c.outline else if (suggested) c.primary else c.onSurface, textAlign = TextAlign.Center)
        if (typed.contains('+') && now != null) Text("= ${rupees(now)}")
      }
      Text(if (remaining > 0) "Balance ${rupees(remaining)}" else "Fully paid",
        color = if (remaining > 0) c.tertiary else c.secondary, fontWeight = FontWeight.Bold)
      if (onWallet) Text("Typing the wallet amount. Tap 'Received now' to go back.", style = MaterialTheme.typography.bodySmall,
        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ ui.go("pay:$shopId@$date") }) { Text("Edit amounts") }
        TextButton({ ui.go("shop:$shopId") }) { Text("Shop details") }
      }
    }
    listOf("123", "456", "789", "+0⌫").forEach { line ->
      Row { line.forEach { k ->
        Box(Modifier.weight(1f).height(54.dp).clickable { press(k.toString()) }
          .semantics { if (k == '⌫') contentDescription = "Delete" }, Alignment.Center) {
          Text("$k", style = MaterialTheme.typography.headlineSmall)
        }
      } }
    }
    Box(Modifier.padding(vertical = 10.dp)) {
      BigButton(if (add > 0) "Received ${rupees(add)} · Save" else if (canSave) "Save" else "Enter the amount", enabled = canSave) {
        val saved = e.copy(
          rent = x.rent, coolie = x.coolie,
          rentExpr = if (open == 0) filledExpr(x.rent) else e.rentExpr,
          coolieExpr = if (open == 1) filledExpr(x.coolie) else e.coolieExpr,
          received = e.received + add,
          receivedExpr = if (add == 0L) e.receivedExpr else if (e.received == 0L) typed
            else "${e.receivedExpr.ifEmpty { e.received.toString() }}+$typed")
        ui.scope.launch { ui.store.save(saved) }
        ui.message("${ui.shop(shopId)?.name}: saved", "Undo") { if (ui.store.day(date).any { it == saved }) ui.store.save(e) }
        ui.back()
      }
    }
  }
}

/** Calculator for a shop's rent and coolie. Enter saves the box and moves to the other one. */
@Composable fun ChargeScreen(ui: Ui, shopId: Long, date: String) {
  val e = ui.all.firstOrNull { it.date == date && it.shopId == shopId } ?: Entry(date, shopId)
  var onCoolie by rememberSaveable { mutableStateOf(false) }
  var typed by rememberSaveable { mutableStateOf("") }
  val expr = typed.trimEnd('+', '-', '×', '÷')
  val value = calc(expr)
  val rent = if (!onCoolie && typed.isNotEmpty()) value ?: e.rent else e.rent
  val coolie = if (onCoolie && typed.isNotEmpty()) value ?: e.coolie else e.coolie
  val c = MaterialTheme.colorScheme

  fun press(key: Char) {
    typed = when (key) {
      'C' -> ""
      '⌫' -> typed.dropLast(1)
      '+', '-', '×', '÷' -> if (expr.isEmpty()) typed else expr + key
      else -> (typed + key).takeIf { it.matches(Regex("(\\d{1,9}[-+×÷])*\\d{1,9}")) } ?: typed
    }
  }
  // nothing typed means nothing to save, so an untouched shop is never added to the day
  fun commit() {
    if (expr.isEmpty()) return
    val v = value ?: return
    val isRent = !onCoolie
    val kept = if (filled(expr)) v.toString() else expr // "0+" marks an automatic amount
    ui.scope.launch { ui.store.setCharge(date, shopId, isRent, v, kept) }
    typed = ""
  }

  @Composable fun box(label: String, amount: Long, modifier: Modifier, active: Boolean = false, onClick: (() -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (active) c.primaryContainer else c.surfaceContainer,
      border = if (active) BorderStroke(2.dp, c.primary) else null) {
      Column((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        Text(rupees(amount), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      }
    }
  fun pick(toCoolie: Boolean) { if (toCoolie != onCoolie) { commit(); typed = ""; onCoolie = toCoolie } }

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        box("Rent", rent, Modifier.weight(1f), !onCoolie) { pick(false) }
        box("Coolie", coolie, Modifier.weight(1f), onCoolie) { pick(true) }
        box("Wallet", extra(total(rent, coolie), e.received), Modifier.weight(1f))
      }
      if (e.received > 0) Text("Already received ${rupees(e.received)}", color = c.onSurfaceVariant)
      if (e.inSet) Text("This shop is in the set list", color = c.tertiary)
      Text(if (onCoolie) "Coolie" else "Rent", Modifier.padding(top = 8.dp), color = c.onSurfaceVariant)
      Text(typed.ifEmpty { "₹0" }, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
        color = if (typed.isEmpty()) c.outline else c.onSurface, textAlign = TextAlign.Center)
      if (typed.isNotEmpty() && typed.any { !it.isDigit() }) Text("= ${value?.let(::rupees) ?: "?"}")
      TextButton({ ui.go("shop:$shopId") }) { Text("Shop details") }
    }
    listOf("789÷", "456×", "123-", "C0⌫+").forEach { line ->
      Row { line.forEach { k ->
        Box(Modifier.weight(1f).height(52.dp).clickable { press(k) }
          .semantics { if (k == '⌫') contentDescription = "Delete" }, Alignment.Center) {
          Text("$k", style = MaterialTheme.typography.headlineSmall)
        }
      } }
    }
    val valid = typed.isEmpty() || value != null
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton({ commit(); ui.back() }, Modifier.weight(1f).heightIn(min = 54.dp), enabled = valid,
        shape = RoundedCornerShape(16.dp)) { Text("Finish", style = MaterialTheme.typography.titleMedium) }
      Box(Modifier.weight(1f)) {
        BigButton("Enter", enabled = valid) { commit(); typed = ""; onCoolie = !onCoolie }
      }
    }
  }
}

/** Corrections: rent, coolie and the total received. */
@Composable fun PayScreen(ui: Ui, shopId: Long, date: String) {
  val saved = ui.all.firstOrNull { it.date == date && it.shopId == shopId }
  val e = saved ?: Entry(date, shopId)
  fun start(expr: String, v: Long) = if (expr.isEmpty() || filled(expr)) { if (v == 0L) "" else v.toString() } else expr
  fun keep(text: String, old: String, v: Long) = if (filled(old) && text == start(old, v)) old else text
  var rentText by rememberSaveable { mutableStateOf(start(e.rentExpr, e.rent)) }
  var coolieText by rememberSaveable { mutableStateOf(start(e.coolieExpr, e.coolie)) }
  var gotText by rememberSaveable { mutableStateOf(start(e.receivedExpr, e.received)) }
  var finalText by rememberSaveable { mutableStateOf<String?>(null) }
  var calcFor by remember { mutableStateOf<Int?>(null) }
  var confirm by remember { mutableStateOf(false) }
  val texts = listOf(rentText, coolieText, gotText)
  fun set(i: Int, x: String) { when (i) { 0 -> rentText = x; 1 -> coolieText = x; else -> gotText = x }; finalText = null }
  val rent = calc(rentText); val coolie = calc(coolieText); val got = calc(gotText)
  val finalOk = finalText.let { it == null || (rent != null && (it.toLongOrNull() ?: -1) >= rent) }
  val labels = listOf("Rent", "Coolie", "Total received")
  val sum = if (rent != null && coolie != null) rent + coolie else null

  Page(bottom = {
    BigButton("Save changes", enabled = rent != null && coolie != null && got != null && finalOk) {
      ui.scope.launch { ui.store.save(e.copy(rent = rent!!, coolie = coolie!!, received = got!!,
        rentExpr = keep(rentText, e.rentExpr, e.rent), coolieExpr = keep(coolieText, e.coolieExpr, e.coolie), receivedExpr = gotText)) }
      ui.back()
    }
  }) {
    item { Text(ui.day(date), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    items(listOf(0, 1, 2)) { i ->
      Row(verticalAlignment = Alignment.CenterVertically) {
        AmountField(labels[i], texts[i], Modifier.weight(1f)) { set(i, it) }
        TextButton({ calcFor = i }) { Text("= ${calc(texts[i])?.let(::rupees) ?: "?"}") }
      }
    }
    item {
      // Changing the final total puts the remainder into coolie
      OutlinedTextField(finalText ?: sum?.toString() ?: "", { new ->
        val digits = new.filter { it.isDigit() }.take(9)
        finalText = digits
        val n = digits.toLongOrNull()
        if (n != null && rent != null && n >= rent) coolieText = "${n - rent}"
      }, Modifier.fillMaxWidth(), isError = !finalOk, label = { Text("Rent + coolie (changes coolie)") })
    }
    if (saved != null) item { TextButton({ confirm = true }) {
      Text("Remove from this day", color = MaterialTheme.colorScheme.error)
    } }
  }

  calcFor?.let { i ->
    CalcDialog(labels[i], texts[i], { calcFor = null }) { set(i, it); calcFor = null }
  }
  if (confirm) AlertDialog({ confirm = false }, title = { Text("Remove this entry?") },
    confirmButton = { TextButton({
      confirm = false
      ui.scope.launch { ui.store.delete(e) }
      ui.message("Entry removed", "Undo") { if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.save(e) }
      ui.home() // the collect screen underneath has nothing left to show
    }) { Text("Remove") } },
    dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable fun AddToDayScreen(ui: Ui) {
  val chosen = remember { mutableStateMapOf<Long, Pair<String, String>>() }
  var find by rememberSaveable { mutableStateOf("") }
  val open = ui.shops.filter { s -> s.active && ui.everything.none { it.date == ui.date && it.shopId == s.id } }
  val shown = open.filter { it.name.contains(find, true) }
  // start from the amounts this shop had on its latest earlier day
  fun usual(id: Long): Pair<String, String> {
    val last = ui.everything.filter { it.shopId == id && it.date < ui.date }.maxByOrNull { it.date }
    if (last == null) return "" to ""
    return (if (filled(last.rentExpr)) "" else last.rent.toString()) to (if (filled(last.coolieExpr)) "" else last.coolie.toString())
  }
  // above the shops: date, search, select-all row
  Page(index = shown.mapIndexed { i, s -> indexLetter(s.name) to 3 + i }, bottom = {
    BigButton("Add ${chosen.size} shops",
      enabled = chosen.isNotEmpty() && chosen.values.all { calc(it.first) != null && calc(it.second) != null }) {
      val picked = chosen.toMap()
      ui.scope.launch { picked.forEach { (id, a) ->
        ui.store.save(Entry(ui.date, id, rent = calc(a.first)!!, coolie = calc(a.second)!!, rentExpr = a.first, coolieExpr = a.second))
      } }
      ui.back()
    }
  }) {
    item { Text(ui.day(ui.date), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    item { SearchField("Search shop", find) { find = it } }
    item {
      Row {
        TextButton({ shown.forEach { if (it.id !in chosen) chosen[it.id] = usual(it.id) } }) { Text("Select all") }
        Spacer(Modifier.weight(1f))
        TextButton({ ui.go("editadd:0") }) { Text("+ New shop") }
      }
    }
    if (open.isEmpty()) item { Text("All active shops are already on this day.") }
    items(shown, key = { it.id }) { s ->
      Panel {
        Row(Modifier.fillMaxWidth().clickable { if (s.id in chosen) chosen.remove(s.id) else chosen[s.id] = usual(s.id) }
          .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
          Checkbox(s.id in chosen, null, Modifier.padding(end = 12.dp))
          Text(s.name, style = MaterialTheme.typography.titleMedium)
        }
        chosen[s.id]?.let { (r, k) ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AmountField("Rent", r, Modifier.weight(1f)) { chosen[s.id] = it to k }
            AmountField("Coolie", k, Modifier.weight(1f)) { chosen[s.id] = r to it }
          }
        }
      }
    }
  }
}

/** One line of the name, rent, coolie table. */
@Composable fun AmountRow(name: String, rent: String, coolie: String, modifier: Modifier = Modifier, strong: Boolean = false) {
  val style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
  val weight = if (strong) FontWeight.Bold else FontWeight.Normal
  Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = style, fontWeight = weight)
    Text(rent, Modifier.width(88.dp), textAlign = TextAlign.End, style = style, fontWeight = weight)
    Text(coolie, Modifier.width(88.dp), textAlign = TextAlign.End, style = style, fontWeight = weight)
  }
}

/** Stays under the table: each column's total and how many shops are in it. */
@Composable fun ColumnTotals(rents: List<Long>, coolies: List<Long>, note: String = "") =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      AmountRow("Total", rupees(rents.sum()), rupees(coolies.sum()), strong = true)
      AmountRow("Shops", "${rents.count { it > 0 }}", "${coolies.count { it > 0 }}")
      Text("Rent + coolie ${rupees(rents.sum() + coolies.sum())}$note", Modifier.padding(horizontal = 16.dp),
        style = MaterialTheme.typography.bodySmall)
    }
  }

/** The chosen day's shops that have paid something. */
@Composable fun CollectionScreen(ui: Ui) {
  val rows = ui.entries.filter { it.received > 0 }.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
  Page(index = rows.mapIndexed { i, e -> indexLetter(ui.shop(e.shopId)?.name ?: "") to 2 + i },
    bottom = if (rows.isEmpty()) null else ({
    ColumnTotals(rows.map { it.rent }, rows.map { it.coolie }, " · Received ${rupees(rows.sumOf { it.received })}")
  })) {
    item { Text(ui.day(ui.date), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    if (rows.isEmpty()) item { Text("Nothing collected on this day.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
    else {
      item { AmountRow("Shop", "Rent", "Coolie", strong = true) }
      items(rows, key = { it.shopId }) { e ->
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
          AmountRow(ui.shop(e.shopId)?.name ?: "", rupees(e.rent), rupees(e.coolie), Modifier.padding(vertical = 14.dp))
        }
      }
    }
  }
}

/** The day's shops that were set aside: names and charges, with column totals. */
@Composable fun SetScreen(ui: Ui) {
  var selected by remember(ui.date) { mutableStateOf(setOf<Long>()) }
  val rows = ui.everything.filter { it.date == ui.date && it.inSet }.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
  val picked = rows.filter { it.shopId in selected }
  // a filled amount was never this shop's charge, so it reads as 0
  fun rentOf(e: Entry) = if (filled(e.rentExpr)) 0L else e.rent
  fun coolieOf(e: Entry) = if (filled(e.coolieExpr)) 0L else e.coolie
  Page(index = rows.mapIndexed { i, e -> indexLetter(ui.shop(e.shopId)?.name ?: "") to 2 + i },
    bottom = if (rows.isEmpty()) null else ({
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ColumnTotals(rows.map(::rentOf), rows.map(::coolieOf))
      if (picked.isNotEmpty()) BigButton("Move ${picked.size} back to Today") {
        val list = picked
        ui.scope.launch { ui.store.move(list, false) }
        ui.message("${list.size} moved back", "Undo") { ui.store.move(list, true) }
        selected = emptySet()
      }
    }
  })) {
    item { DateBar(ui) }
    if (rows.isEmpty()) item { Text("Nothing in the set list for this day.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
    else {
      item { AmountRow("Shop", "Rent", "Coolie", strong = true) }
      items(rows, key = { it.shopId }) { e ->
        val on = e.shopId in selected
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
          color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
          AmountRow(ui.shop(e.shopId)?.name ?: "", rupees(rentOf(e)), rupees(coolieOf(e)),
            Modifier.clickable { selected = if (on) selected - e.shopId else selected + e.shopId }
              .heightIn(min = 52.dp).padding(vertical = 8.dp))
        }
      }
      item { Text("Tap shops to move them back.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
  }
}
