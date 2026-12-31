package com.mat.shop

import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf

/** Lightly blurs the screen behind an open popup, on Android 12 and later; older phones only dim it. */
@Composable fun BlurBehind() {
  val view = LocalView.current
  DisposableEffect(view) {
    if (Build.VERSION.SDK_INT >= 31) view.setRenderEffect(RenderEffect.createBlurEffect(12f, 12f, Shader.TileMode.CLAMP))
    onDispose { if (Build.VERSION.SDK_INT >= 31) view.setRenderEffect(null) }
  }
}

/** The cash there really is, shown large above the box where the handed amount is typed. */
@Composable private fun CashHint(cash: Long) =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Text("Actual cash", style = MaterialTheme.typography.labelLarge)
      Text(rupees(maxOf(0L, cash)), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
  }

/** The small print under a totals bar, on as few lines as it fits. */
@Composable private fun SumNotes(vararg notes: String?) {
  val text = notes.filterNotNull().joinToString(" · ")
  if (text.isNotEmpty()) Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The strip under a list, kept low so the list keeps the screen: the total, its parts in one row, then
 *  the small print. Paid ([money]) shows how it was paid; still to collect, the earnings are part of the total. */
@Composable fun PaidTotals(x: Totals, todayCoolie: Long, settled: Long? = null, edit: (() -> Unit)? = null) =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      // labels share the line with their amounts
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Total", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        Text(rupees(x.due), Modifier.weight(1f).padding(start = 8.dp),
          style = MaterialTheme.typography.titleLarge, color = c.onSurface, maxLines = 1)
        Text("Earnings", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        Text(rupees(x.wallet), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = c.secondary)
      }
      SplitTotals(x.due - todayCoolie, todayCoolie)
      if (settled != null) Row(Modifier.fillMaxWidth().then(if (edit != null) Modifier.clickable(onClick = edit).heightIn(min = 48.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically) {
        Text("Settlement amount", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        Text(rupees(settled), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.primary)
        if (edit != null) Icon(Icons.Default.Edit, "Edit settlement amount", Modifier.padding(start = 8.dp).size(18.dp), tint = c.primary)
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("Cash", x.cash, c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f))
        Pill("GPay", x.gpayCollected, c.primaryContainer, c.onPrimaryContainer, Modifier.weight(1f))
      }
      SumNotes(if (x.freight > 0) "Freight ${rupees(x.freight)}" else null, if (x.less > 0) "Less ${rupees(x.less)}" else null,
        if (x.advance > 0) "Workers −${rupees(x.advance)}" else null)
    }
  }

/** What was collected, in two lines: rent with the old money, then the day's own coolie. */
@Composable private fun SplitTotals(rentAndOld: Long, todayCoolie: Long) =
  Column {
    @Composable fun line(label: String, value: Long) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(rupees(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
    line("Rent + old rent + old coolie", rentAndOld)
    line("Today coolie", todayCoolie)
  }

/** A figure in its own tint, name and amount on one low line. */
@Composable private fun Pill(label: String, value: Long, fill: Color, ink: Color, modifier: Modifier) =
  Surface(modifier, shape = RoundedCornerShape(10.dp), color = fill, contentColor = ink) {
    Row(Modifier.padding(horizontal = 10.dp, vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically) {
      Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
      Text(rupees(value), style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
  }

/** Clears the paid/settled state but keeps the shop entry and its carried history pending. */
@Composable fun DeletePaymentDialog(ui: Ui, e: Entry, close: () -> Unit) {
  val name = ui.shop(e.shopId)?.name ?: ""
  AlertDialog(close, title = { Text("Return $name to To collect?") },
    text = { Text("The paid status and payment details will be cleared. The original rent, coolie and old records are kept, and the pending entry is brought forward to today.") },
    confirmButton = { TextButton({
      close()
      // Bring an older paid row forward to today's Pending list; keep its original date and amounts.
      val after = reopenPaid(e, ui.date)
      // Persist the reopened row before offering Undo, so a fast tap cannot race the save.
      ui.scope.launch {
        val moves = ui.store.reopen(after, ui.date)
        ui.message("Payment deleted", "Undo") {
          ui.store.uncarry(moves)
          if (ui.store.day(e.date).any { it == after }) ui.store.restore(listOf(e))
        }
      }
    }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(close) { Text("Cancel") } })
}

/** The home screen: one day's money, then the shops still to visit. */
@Composable fun TodayScreen(ui: Ui) {
  val context = LocalContext.current
  val (backupOn, askBackup) = storageAccess()
  var query by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableIntStateOf(0) }
  fun done(e: Entry) = e.settled
  // money shows on the day it came in; what is still pending shows on the day it was carried to
  fun paidHere(e: Entry) = e.inPaid && e.bookDay == ui.date
  val earlier = ui.all.filter { it.date < ui.date && it.page == 0 && (paidHere(it) || (!done(it) && it.carried == ui.date)) }
  // a shop moved to a later day is no longer asked for on this one
  fun moved(e: Entry) = !done(e) && e.carried > ui.date
  fun toGo(e: Entry) = !done(e) && !moved(e)
  fun listed(e: Entry) = if (filter == 1) paidHere(e) else toGo(e)
  val name = { e: Entry -> ui.shop(e.shopId)?.name ?: "" }
  // each of To collect and Paid keeps its own order
  val (dueByTime, setDueByTime) = rememberByTime("due")
  val (paidByTime, setPaidByTime) = rememberByTime("paid")
  val byTime = if (filter == 1) paidByTime else dueByTime
  val logs by remember(byTime) { if (byTime) ui.store.saveLogs() else flowOf(emptyList()) }.collectAsState(emptyList())
  val times = if (filter == 0) savedTimes(logs) else {
    val money = ui.all.filter { it.page == 0 }.associate { (it.date to it.shopId) to it.received }
    paidTimes(logs) { money[it] }
  }
  fun sorted(list: List<Entry>) = inOrder(list, byTime, name) { times[it.date to it.shopId] }
  val rows = sorted(ui.entries.filter { listed(it) && name(it).contains(query, true) })
  val oldCandidates = earlier.filter { listed(it) && name(it).contains(query, true) }
  // On To collect, show a carried shop only once. Its dated entries remain available
  // inside that shop's Old rent & coolie tab.
  val oldRows = sorted(if (filter == 0) oldCandidates
    .filter { old -> rows.none { it.shopId == old.shopId } }
    .groupBy { it.shopId }.values.map { entries -> entries.maxBy { it.date } }
  else oldCandidates)
  // one shop can be in both sections, so a mark names the day too
  fun key(e: Entry) = "${e.date}|${e.shopId}"
  var chosen by remember { mutableStateOf<Entry?>(null) } // long-pressed, showing its two options
  var removing by remember { mutableStateOf<Entry?>(null) }
  removing?.let { e ->
    // Anything removed from Paid is reopened as pending; never delete the underlying entry.
    if (filter == 1 || done(e)) DeletePaymentDialog(ui, e) { removing = null }
    else AlertDialog({ removing = null }, title = { Text("Remove ${name(e)}?") },
      text = { Text("It is removed from ${if (e.date == ui.date) "this day" else ui.day(e.date)} only." + if (e.money > 0) " ${rupees(e.money)} received will be removed too." else "") },
      confirmButton = { TextButton({
        removing = null
        ui.scope.launch { ui.store.delete(e) }
        ui.message("Entry removed", "Undo") { if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.restore(listOf(e)) }
      }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
      dismissButton = { TextButton({ removing = null }) { Text("Cancel") } })
  }
  val setCount = ui.everything.count { it.date == ui.date && it.inSet && it.workerId == 0L }
  var selecting by rememberSaveable(ui.date) { mutableStateOf(false) }
  var selected by rememberSaveable(ui.date) { mutableStateOf(setOf<String>()) }
  var toMove by remember(ui.date) { mutableStateOf<List<Entry>?>(null) } // waiting for a yes
  var confirmDelete by remember(ui.date) { mutableStateOf(false) }
  var toAssign by remember(ui.date) { mutableStateOf<List<Entry>?>(null) } // waiting for a worker
  var confirmSettle by remember(ui.date) { mutableStateOf(false) }
  val pages = ui.all.filter { it.bookDay == ui.date }.map { it.page }.filter { it > 0 }.distinct().size
  val finished = (ui.entries + earlier).filter { it.inPaid && it.page == 0 && it.bookDay == ui.date }
  val owing = finished.sumOf { pending(it.due, it.received) }
  val picked = (ui.entries + earlier.filter { it.page == 0 }).filter { key(it) in selected }
  fun stopSelecting() { selecting = false; selected = emptySet() }
  // the marks stay after Back, and clear once that payment is saved
  var paidSeen by rememberSaveable { mutableIntStateOf(ui.paidMany) }
  if (paidSeen != ui.paidMany) { paidSeen = ui.paidMany; stopSelecting() }
  fun move(list: List<Entry>, on: String = "") {
    ui.scope.launch {
      val change = ui.store.setAside(list, on)
      ui.message("${list.size} moved to set list", "Undo") { ui.store.undo(change) }
    }
    stopSelecting()
  }
  BackHandler(selecting) { stopSelecting() }
  fun moveOn(list: List<Entry>, to: String) {
    val before = list.filter { pending(it.due, it.received) > 0 }.sortedBy { it.date }
    ui.scope.launch {
      val moves = ui.store.carry(before, to)
      ui.message("${moves.size} moved to ${ui.day(to)}", "Undo") { ui.store.uncarry(moves) }
    }
    stopSelecting()
  }
  fun moveChoices(list: List<Entry>, close: () -> Unit = {}): List<MoveChoice> {
    val today = LocalDate.now().toString()
    return moveDays(ui.date, today, list.any { it.date < today }).map { m ->
      val short = LocalDate.parse(m.date).format(java.time.format.DateTimeFormatter.ofPattern("d MMM", ui.locale))
      val word = when (m.kind) { MoveKind.TODAY -> "Today"; MoveKind.TOMORROW -> "Tomorrow"; MoveKind.NEXT_DAY -> short }
      val title = when (m.kind) { MoveKind.TODAY -> "Move to today"; MoveKind.TOMORROW -> "Move to tomorrow"; MoveKind.NEXT_DAY -> "Move to next day" }
      MoveChoice(title, word, short) { close(); moveOn(list, m.date) }
    }
  }
  if (confirmSettle) {
    var handed by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    BlurBehind()
    AlertDialog({ confirmSettle = false }, title = { Text("Settlement") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CashHint(cashToSettle(closingEntries(ui.everything, ui.date), ui.taken(ui.date, 0)))
          Text("How much cash are you handing over?")
          OutlinedTextField(handed, { new -> handed = new.filter { it.isDigit() }.take(9); wrong = false }, Modifier.fillMaxWidth(),
            label = { Text("Settlement amount") }, prefix = { Text("₹") }, singleLine = true, isError = wrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
          if (wrong) Text("This does not match the cash. It must be within ₹$SETTLE_MARGIN.", color = MaterialTheme.colorScheme.error)
        }
      },
      confirmButton = { TextButton({
        val amount = handed.toLongOrNull() ?: return@TextButton
        val date = ui.date
        if (!matchesCash(amount, cashToSettle(closingEntries(ui.everything, date), ui.taken(date, 0)))) { wrong = true; return@TextButton }
        confirmSettle = false
        ui.scope.launch {
          val page = ui.store.settle(date, amount = amount)
          ui.message("Settlement $page done", "Undo") { ui.store.unsettle(date, page) }
        }
        filter = 0
      }, enabled = handed.isNotEmpty()) { Text("OK") } },
      dismissButton = { TextButton({ confirmSettle = false }) { Text("Cancel") } })
  }
  fun openShop(e: Entry) {
    if (e.page > 0) { ui.openDay(e.bookDay, "settled") }
    else ui.go("${entryPage(e)}:${e.shopId}@${e.date}")
  }
  // money already received leaves the totals too, so ask first
  // an earlier day's shop can go to either set list, so that is asked too
  // a shop paid in part keeps its money where it is, so only a fully paid one asks
  fun leaving(e: Entry) = if (pending(e.due, e.received) == 0L) e.money else 0L
  fun askMove(list: List<Entry>) { if (list.any { leaving(it) > 0 || it.date < ui.date }) toMove = list else move(list) }
  fun deleteAll() {
    val list = picked
    ui.scope.launch { list.forEach { ui.store.delete(it) } }
    ui.message("${list.size} deleted", "Undo") {
      list.forEach { e -> if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.restore(listOf(e)) }
    }
    stopSelecting()
  }
  toMove?.let { list ->
    val old = list.filter { it.date < ui.date }
    val money = list.sumOf { leaving(it) }
    val warning = if (money > 0) "${rupees(money)} received will also leave the totals." else ""
    if (old.isEmpty()) AlertDialog({ toMove = null }, title = { Text("Move to set list?") },
      text = { Text(warning) },
      confirmButton = { TextButton({ toMove = null; move(list) }) { Text("Move") } },
      dismissButton = { TextButton({ toMove = null }) { Text("Cancel") } })
    else AlertDialog({ toMove = null }, title = { Text("Which set list?") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val days = old.map { it.date }.distinct()
          BigButton(if (days.size == 1) "Previous day · ${ui.day(days[0])}" else "Their own earlier days") { toMove = null; move(list) }
          BigButton("${dayName(ui)} · ${ui.day(ui.date)}") { toMove = null; move(list, ui.date) }
          if (warning.isNotEmpty()) Text(warning)
        }
      },
      confirmButton = { TextButton({ toMove = null }) { Text("Cancel") } })
  }
  toAssign?.let { list ->
    WorkerPicker(ui, list, close = { toAssign = null }) { w ->
      toAssign = null
      val on = ui.date
      ui.scope.launch {
        val change = ui.store.assign(list, w, on)
        val count = list.count { pending(it.due, it.received) > 0 }
        ui.message("$count moved to ${w.name}", "Undo") { ui.store.undo(change) }
      }
      stopSelecting()
    }
  }
  if (confirmDelete) AlertDialog({ confirmDelete = false }, title = { Text("Delete ${picked.size} shops?") },
    text = { Text((if (picked.all { it.date == ui.date }) "They are removed from this day only." else "Each one is removed from the day it was entered.") +
      picked.sumOf { it.money }.let { if (it > 0) " ${rupees(it)} received will be removed too." else "" }) },
    confirmButton = { TextButton({ confirmDelete = false; deleteAll() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton({ confirmDelete = false }) { Text("Cancel") } })
  chosen?.let { e ->
    val left = pending(e.due, e.received)
    val today = LocalDate.now().toString()
    val prior = LocalDate.parse(ui.date).minusDays(1).toString()
    val carriedHere = e.date == ui.date && oldDays(e).isNotEmpty()
    // a shop continued to this day without being rolled into it
    val continued = e.date == prior && e.carried == ui.date
    val back: (() -> Unit)? = if (filter != 0 || e.page != 0 || !(carriedHere || continued)) null else ({
      chosen = null
      ui.scope.launch {
        if (continued) {
          ui.store.restore(listOf(e.copy(carried = "", heldOn = today)))
          ui.message("Moved to ${ui.day(prior)}", "Undo") { ui.store.restore(listOf(e)) }
        } else {
          val move = ui.store.carryBack(e, today)
          if (move != null) ui.message("Old balance moved to ${ui.day(prior)}", "Undo") { ui.store.uncarry(listOf(move)) }
        }
      }
    })
    // an old row on To collect stands for every earlier day of that shop, so all of them move
    val group = if (filter == 0 && e.date < ui.date) earlier.filter { it.shopId == e.shopId && !done(it) && it.page == 0 } else listOf(e)
    val owed = group.sumOf { pending(it.due, it.received) }
    val phone = ui.shop(e.shopId)?.phone.orEmpty()
    ShopActions(name(e), ui.day(e.date), rupees(if (filter == 0 && owed > 0) owed else e.chargeMoney), left == 0L, close = { chosen = null },
      moves = if (left > 0 && e.page == 0) moveChoices(group) { chosen = null } else emptyList(),
      setList = { chosen = null; askMove(listOf(e)) },
      worker = if (left > 0 && e.page == 0 && filter == 0) ({ chosen = null; toAssign = group }) else null,
      deleteNote = if (filter == 1 || done(e)) "Returns it to To collect; keeps the entry" else "Removes it from ${ui.day(e.date)}",
      delete = { chosen = null; removing = e },
      back = back, backTitle = if (ui.date == today) "Move to yesterday" else "Move to previous day",
      backNote = if (carriedHere) "Old ${rupees(oldDays(e).sumOf { it.rent + it.coolie })} goes back to ${ui.day(prior)}" else "Goes back to ${ui.day(prior)}",
      call = if (phone.isBlank()) null else ({ chosen = null; open(context, android.content.Intent.ACTION_DIAL, "tel:$phone") }),
      select = if (e.page != 0) null else ({ chosen = null; selecting = true; selected = group.map(::key).toSet() }))
  }

  SideEffect { ui.marking.value = selecting }
  DisposableEffect(Unit) { onDispose { ui.marking.value = false } }
  Column(Modifier.fillMaxSize()) {
  if (selecting) SelectionHeader(picked.size, if (oldRows.isEmpty()) "Select all" else "Select ${dayName(ui).lowercase()}",
    all = { selected = selected + rows.map(::key) }, close = { stopSelecting() })
  // swipe left for Paid, right for To collect; the bottom tabs still change only by touch
  Box(Modifier.weight(1f).pointerInput(ui.date) {
    var dragged = 0f
    detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = {
      val next = if (dragged < -60.dp.toPx()) 1 else if (dragged > 60.dp.toPx()) 0 else filter
      if (next != filter) { filter = next; stopSelecting() }
    }) { _, amount -> dragged += amount }
  }) {
  val paidRows = (ui.entries + earlier).filter(::paidHere)
  val taken = ui.taken(ui.date, 0)
  val anyShop = ui.entries.isNotEmpty() || earlier.isNotEmpty()
  val searchable = ui.entries.size + earlier.size > 6 || query.isNotEmpty()
  // list items above the first shop: cards, tabs, settlement line, search, Today heading
  val above = (if (backupOn) 0 else 1) + (if (Updater.release != null) 1 else 0) +
    (if (anyShop && !selecting) 1 else 0) + (if (filter == 1 && !selecting && finished.isNotEmpty()) 1 else 0) +
    (if (searchable) 1 else 0) + (if (oldRows.isNotEmpty()) 1 else 0)
  // while marking, the strip counts only the marked shops; To collect shows what is still to come
  Page(bottom = if (selecting) ({
    val x = totals(picked)
    val toPay = picked.sumOf { pending(it.due, it.received) }
    SelectionBar(
      if (filter == 1) x.copy(old = picked.sumOf { it.paidOld }, rent = picked.sumOf { it.paidRent }, coolie = picked.sumOf { it.paidCoolie },
        wallet = picked.sumOf { it.paidWallet }, freight = picked.sumOf { it.paidFreight })
      else x.copy(old = picked.sumOf { it.old - it.paidOld }, rent = picked.sumOf { it.netRent - it.paidRent },
        coolie = picked.sumOf { it.netCoolie - it.paidCoolie }, wallet = picked.sumOf { it.walletAmount - it.paidWallet },
        freight = picked.sumOf { it.netFreight - it.paidFreight }),
      paid = filter == 1, any = picked.isNotEmpty(), toPay = toPay,
      pay = { ui.go("paymany:${picked.sortedWith(compareByDescending<Entry> { it.date }.thenBy { name(it).lowercase() }).joinToString(",") { "${it.shopId}~${it.date}" }}@${ui.date}") },
      moves = if (filter == 0) moveChoices(picked) else emptyList(), canMoveOn = toPay > 0,
      setList = { askMove(picked) }, delete = { confirmDelete = true },
      worker = if (filter == 0) ({ toAssign = picked }) else null)
  }) else if (filter != 1 || (paidRows.isEmpty() && taken == 0L)) null else ({
    // what has actually come in, rent first
    PaidTotals(totals(paidRows).copy(old = paidRows.sumOf { it.paidOld }, rent = paidRows.sumOf { it.paidRent }, coolie = paidRows.sumOf { it.paidCoolie },
        wallet = paidRows.sumOf { it.paidWallet }, advance = taken, freight = paidRows.sumOf { it.paidFreight }), paidRows.sumOf { it.todayCoolie })
  }),
    // the A to Z bar only makes sense in name order
    index = if (byTime) emptyList() else rows.mapIndexed { i, e -> indexLetter(name(e)) to above + i }) {
    if (!backupOn) item { LinkRow("Turn on auto backup", "Allow file access, so data survives an uninstall", onClick = askBackup) }
    if (Updater.release != null) item { UpdateCard(context, ui.scope) }
    // the tabs stay out of the way while marking
    if (anyShop && !selecting) item {
      val toCollectShops = (ui.entries.filter(::toGo) + earlier.filter(::toGo)).map { it.shopId }.distinct().size
      // the sort order sits with the tabs, so it takes no line of its own
      Segmented(listOf("To collect ($toCollectShops)", "Paid (${(ui.entries + earlier).count(::paidHere)})"),
        filter, trailing = {
          SortButton(byTime, if (filter == 1) setPaidByTime else setDueByTime, Modifier.fillMaxHeight().heightIn(min = 40.dp),
            MaterialTheme.colorScheme.surfaceContainerHighest)
        }) { filter = it; stopSelecting() }
    }
    // one slim line, so the paid shops keep the screen
    if (filter == 1 && !selecting && finished.isNotEmpty()) item {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("${finished.size} paid", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton({
          val date = ui.date
          val remembered = ui.settlements.firstOrNull { it.date == date && it.page == 0 }
          // after an undo the amount is known, so it is not asked again
          if (remembered == null) confirmSettle = true else {
            val amount = settleAmount(cashToSettle(closingEntries(ui.everything, date), ui.taken(date, 0)), remembered.amount)
            ui.scope.launch {
              val page = ui.store.settle(date)
              ui.message("Settlement $page done · ${rupees(amount)}", "Undo") { ui.store.unsettle(date, page) }
            }
            filter = 0
          }
        }, shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 16.dp)) { Text("Settlement") }
      }
    }
    if (searchable) item { SearchField("Search shop", query) { query = it } }
    // one row of either section
    @Composable fun shopRow(e: Entry) {
      val group = if (filter == 0 && e.date < ui.date) earlier.filter {
        it.shopId == e.shopId && listed(it) && name(it).contains(query, true)
      } else listOf(e)
      val due = e.due
      val paid = done(e)
      val groupKeys = group.map(::key).toSet()
      val marked = groupKeys.any { it in selected }
      val markable = e.page == 0
      val oldBalance = group.sumOf { pending(it.due, it.received) }
      val oldSummary = if (filter == 0 && e.date < ui.date)
        (if (group.size == 1) ui.day(e.date) else "${group.size} days") +
          " · Rent ${rupees(group.sumOf { it.netBaseRent - it.paidBaseRent })}${freightNote(group.sumOf { it.netFreight - it.paidFreight })} · Coolie ${rupees(group.sumOf { it.netCoolie - it.paidCoolie })}" +
          group.sumOf { it.old - it.paidOld }.let { if (it > 0) " · Old ${rupees(it)}" else "" } +
          walletNote(group.sumOf { it.walletAmount - it.paidWallet })
      else null
      ShopCard(name(e),
        oldSummary ?: ((if (e.date == ui.date) "" else "${ui.day(e.date)} · ") +
        if (filter == 1) "Rent ${rupees(e.paidBaseRent)}${freightNote(e.paidFreight)} · Coolie ${rupees(e.paidCoolie)}" + pendingNote(e.paidOld) +
          (if (paid) lessNote(e.less) else "") + gpayNote(e.chargeGpay)
        else if (e.received > 0) "Got ${rupees(e.received)} of ${rupees(due)}${walletNote(e.walletAmount)}${gpayNote(e.gpay)}" + oldLine(e)
        else "Rent ${rupees(e.netBaseRent)}${freightNote(e.netFreight)} · Coolie ${rupees(e.netCoolie)}${walletNote(e.walletAmount)}${lessNote(e.less)}" + oldLine(e)),
        amount = rupees(if (oldSummary != null) oldBalance else if (filter == 1) e.chargeMoney else pending(due, e.received)),
        amountColor = if (filter == 1) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
        marked = if (selecting && markable) marked else null,
        onPay = if (filter == 0) ({ openShop(e) }) else null,
        onMore = if (markable) ({ chosen = e }) else null,
        onLongClick = if (selecting || !markable) null else ({ chosen = e })) {
        if (!selecting) openShop(e)
        else if (markable) selected = if (marked) selected - groupKeys else selected + groupKeys
      }
    }
    if (ui.entries.isEmpty() && earlier.isEmpty()) {
      if (setCount > 0) item { Text("Every shop for this day is in the set list.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
      else {
        item {
          Column(Modifier.fillMaxWidth().padding(vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (pages > 0) "Ready for the next account" else "No shops on this day", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text(if (ui.shops.isEmpty()) "Add your first shop to begin." else "Enter rent and coolie from the Shops tab.",
              color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
          }
        }
        if (ui.shops.isEmpty()) item { BigButton("Add first shop") { ui.go("editadd:0") } }
      }
    } else {
      // the chosen day on top, what was moved here from earlier days below it
      if (oldRows.isNotEmpty()) item { Heading("${dayName(ui)} · ${rows.size}") }
      if (rows.isEmpty()) item {
        Text(when {
          query.isNotBlank() -> "No shop matches."
          ui.entries.isEmpty() -> "No shops added on this day."
          filter == 0 -> "All collected for this day."
          else -> "Nothing paid yet."
        }, Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
      }
      items(rows, key = { it.shopId }) { shopRow(it) }
      val later = ui.entries.filter { filter == 0 && moved(it) && name(it).contains(query, true) }
      if (later.isNotEmpty() && !selecting) {
        item { Heading("Moved to a later day") }
        items(later, key = { "later|${it.shopId}" }) { e ->
          LinkRow(name(e), "Moved to ${ui.day(e.carried)}", amount = rupees(pending(e.due, e.received)),
            leading = { Badge(name(e)) }, phone = ui.shop(e.shopId)?.phone.orEmpty()) { openShop(e) }
        }
      }
      if (oldRows.isNotEmpty()) {
        item {
          val yesterday = LocalDate.parse(ui.date).minusDays(1).toString()
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val sum = oldRows.sumOf { if (filter == 1) it.chargeMoney else pending(it.due, it.received) }
            Box(Modifier.weight(1f)) { Heading("${if (oldRows.all { it.date == yesterday }) "Yesterday" else "Old"} · ${oldRows.size} · ${rupees(sum)}") }
            if (selecting) TextButton({ selected = selected + oldRows.filter { it.page == 0 }.map(::key) }) { Text("Select these") }
          }
        }
        items(oldRows, key = { "old|${it.date}|${it.shopId}|${it.page}" }) { shopRow(it) }
      }
      item { Text("Tap ⋮ to select, call or move.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
  }
  }
  }
}

/** One shop, one job: type what was handed over and see where it goes. */
@Composable fun CollectScreen(ui: Ui, shopId: Long, date: String) {
  val e = ui.all.firstOrNull { it.date == date && it.shopId == shopId && it.page == 0 } ?: return
  val old = e.old
  val due = e.due
  val left = pending(due, e.received)
  val oldWallet = e.walletAmount
  var entered by rememberSaveable { mutableStateOf("") }
  var suggested by rememberSaveable { mutableStateOf(true) } // the first key replaces the suggested amount
  var gpayEntered by rememberSaveable { mutableStateOf("") }
  var gpaySuggested by rememberSaveable { mutableStateOf(true) }
  var byGpay by rememberSaveable { mutableStateOf(false) } // which of Cash and GPay is being typed
  var history by rememberSaveable { mutableStateOf("") } // the sum that "=" answered
  var walletText by rememberSaveable { mutableStateOf<String?>(null) } // null = not touched
  var onWallet by rememberSaveable { mutableStateOf(false) } // which box the keypad is filling
  var walletFresh by rememberSaveable { mutableStateOf(true) } // the first key replaces the old wallet amount
  var rentLess by rememberSaveable { mutableStateOf((e.rentLess - e.freightLess).toString()) }
  var freightLess by rememberSaveable { mutableStateOf(e.freightLess.toString()) }
  var freightSet by rememberSaveable { mutableStateOf<String?>(null) }
  var coolieLess by rememberSaveable { mutableStateOf(e.coolieLess.toString()) }
  var lessFor by rememberSaveable { mutableIntStateOf(-1) } // 0 rent, 1 coolie, 2 freight
  var rentSet by rememberSaveable { mutableStateOf<String?>(null) } // null = charge not changed
  var coolieSet by rememberSaveable { mutableStateOf<String?>(null) }
  var chargeFor by rememberSaveable { mutableIntStateOf(-1) } // 0 rent, 1 coolie, 2 freight
  var chargeFresh by rememberSaveable { mutableStateOf(true) } // the first key replaces the old charge
  // the amount an automatic charge had when its less box was tapped
  var heldRent by rememberSaveable { mutableStateOf<Long?>(null) }
  var heldCoolie by rememberSaveable { mutableStateOf<Long?>(null) }
  val freight = freightSet?.toLong() ?: e.freight
  // a freight typed over an amount filled from money starts that rent again from nothing
  val autoDropped = freight > 0 && filled(e.rentExpr)
  val base = rentSet?.toLong() ?: heldRent ?: if (autoDropped) 0L else e.baseRent
  val rent = base + freight
  val coolie = coolieSet?.toLong() ?: heldCoolie ?: e.coolie
  // a typed charge is this shop's own, no longer an amount filled from the money
  val rentExpr = rentSet?.let { if (it == "0") "" else it } ?: heldRent?.let(::filledExpr) ?: if (autoDropped) "" else e.rentExpr
  val coolieExpr = coolieSet?.let { if (it == "0") "" else it } ?: heldCoolie?.let(::filledExpr) ?: e.coolieExpr
  val auto = openSide(rent, coolie, rentExpr, coolieExpr)
  // a less holds an automatic charge still, so the money no longer changes it
  val open = when {
    auto == 0 && rent > 0 && (lessFor == 0 || lessFor == 2 || (rentLess.toLongOrNull() ?: 0L) > 0) -> -1
    auto == 1 && coolie > 0 && (lessFor == 1 || (coolieLess.toLongOrNull() ?: 0L) > 0) -> -1
    else -> auto
  }
  val baseLess = if (open == 0) 0L else minOf(rentLess.toLongOrNull() ?: 0L, base)
  val fl = if (open == 0) 0L else minOf(freightLess.toLongOrNull() ?: 0L, freight)
  val rl = baseLess + fl
  val cl = if (open == 1) 0L else minOf(coolieLess.toLongOrNull() ?: 0L, coolie)
  val netRent = rent - rl
  val netFreight = freight - fl
  val netCoolie = coolie - cl
  val wallet = walletText?.let { calc(it) ?: 0L } ?: oldWallet
  // lowering the wallet below extra money already received corrects what was received
  val kept = if (open == -1 && walletText != null && wallet < extra(old + netRent + netCoolie, e.received)) old + netRent + netCoolie + wallet else e.received
  // the old amounts are paid first; the rest is shared out as before
  val before = split(netRent, netCoolie, extra(old, kept), open, wallet)
  val stillDue = pending(old + before.rent + before.coolie + before.wallet, kept)
  // until a key is pressed the box suggests what is still due
  // Cash is suggested only while GPay is untouched; GPay is suggested what the typed cash leaves over
  val cashTyped = if (!suggested) entered else if (!byGpay && gpaySuggested && stillDue > 0) stillDue.toString() else ""
  val gpayLeft = pending(stillDue, if (suggested) 0L else calc(Pad(entered).expr) ?: 0L)
  val gpayTyped = if (!gpaySuggested) gpayEntered else if (byGpay && gpayLeft > 0) gpayLeft.toString() else ""
  val typed = if (byGpay) gpayTyped else cashTyped
  val cashNow = calc(Pad(cashTyped).expr)
  val gpayNow = calc(Pad(gpayTyped).expr)
  val now = if (cashNow == null || gpayNow == null) null else cashNow + gpayNow
  val add = now ?: 0L
  val x = split(netRent, netCoolie, extra(old, kept + add), open, wallet)
  val remaining = pending(old + x.rent + x.coolie + x.wallet, kept + add)
  val canSave = now != null && (add > 0 || freight != e.freight || fl != e.freightLess || rent != e.rent || coolie != e.coolie || rl != e.rentLess || cl != e.coolieLess || x != Split(e.netRent, e.netCoolie, oldWallet))
  val c = MaterialTheme.colorScheme

  // received money goes to the rent first, then the coolie
  val got = kept + add
  val gotOld = minOf(got, old)
  val gotRent = minOf(got - gotOld, x.rent)
  val gotCoolie = minOf(got - gotOld - gotRent, x.coolie)
  val gotBase = minOf(gotRent, maxOf(0L, x.rent - rl - netFreight))

  fun tap(key: String) {
    // the charge, less and earnings boxes take digits only
    if (chargeFor >= 0 || lessFor >= 0 || onWallet) {
      if (key in listOf("+", "-", "×", "÷", "=")) return
      if (key == "00") { tap("0"); tap("0"); return }
      if (key == "C") {
        if (chargeFor == 0) rentSet = "0" else if (chargeFor == 1) coolieSet = "0" else if (chargeFor == 2) freightSet = "0"
        else if (lessFor == 0) rentLess = "0" else if (lessFor == 1) coolieLess = "0" else if (lessFor == 2) freightLess = "0"
        else walletText = ""
        chargeFresh = false; walletFresh = false
        return
      }
    }
    if (chargeFor >= 0) {
      val old = if (chargeFresh) "" else (if (chargeFor == 0) rentSet else if (chargeFor == 1) coolieSet else freightSet) ?: ""
      var next = if (key == "⌫") old.dropLast(1) else if (old == "0") key else old + key
      if (next.length > 9) return
      next = next.ifEmpty { "0" }
      if (chargeFor == 0) rentSet = next else if (chargeFor == 1) coolieSet = next else freightSet = next
      chargeFresh = false
      return
    }
    if (lessFor >= 0) {
      val old = if (lessFor == 0) rentLess else if (lessFor == 1) coolieLess else freightLess
      val next = if (key == "⌫") old.dropLast(1).ifEmpty { "0" } else if (old == "0") key else old + key
      if (next.length > 9 || next.toLong() > (if (lessFor == 0) base else if (lessFor == 1) coolie else freight)) return
      if (lessFor == 0) rentLess = next else if (lessFor == 1) coolieLess = next else freightLess = next
      return
    }
    if (onWallet) {
      val old = if (walletFresh) "" else walletText ?: ""
      val next = if (key == "⌫") old.dropLast(1) else if (old == "0") key else old + key
      if (next.length <= 9) { walletText = next; walletFresh = false }
      return
    }
    val replace = if (byGpay) gpaySuggested else suggested
    if (replace && key == "=") return
    // a digit replaces the suggested amount; a sign carries on from it
    val now = Pad(typed, history)
    val next = press(if (replace && (key.first().isDigit() || key == "⌫")) Pad() else now, key)
    if (replace && next == now) return
    history = next.history
    if (byGpay) { gpayEntered = next.typed; gpaySuggested = false } else { entered = next.typed; suggested = false }
  }

  @Composable fun box(label: String, value: Long, modifier: Modifier, active: Boolean = false, note: String = "", onClick: (() -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (active) c.primaryContainer else c.surfaceContainer,
      border = if (onClick != null) BorderStroke(if (active) 2.dp else 1.dp, c.primary) else null) {
      Column((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
        Text(rupees(value), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.labelSmall, color = c.secondary)
      }
    }

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        // while being typed the box shows the charge itself, before any less
        box("Rent", if (chargeFor == 0) base else x.rent - freight, Modifier.weight(1f), chargeFor == 0, "Got ${rupees(gotBase)}") {
          chargeFor = 0; chargeFresh = true; lessFor = -1; onWallet = false }
        box("Coolie", if (chargeFor == 1) coolie else x.coolie, Modifier.weight(1f), chargeFor == 1, "Got ${rupees(gotCoolie)}") {
          chargeFor = 1; chargeFresh = true; lessFor = -1; onWallet = false }
        box("Freight", freight, Modifier.weight(1f), chargeFor == 2, "Got ${rupees(gotRent - gotBase)}") {
          chargeFor = 2; chargeFresh = true; lessFor = -1; onWallet = false }
        box("Earnings", x.wallet, Modifier.weight(1f), onWallet,
          note = "Got ${rupees(got - gotOld - gotRent - gotCoolie)}",
          onClick = { onWallet = true; lessFor = -1; chargeFor = -1; walletFresh = true })
      }
      RentFreightTotal((if (chargeFor == 0) base else x.rent - freight) + freight)
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        box("Rent less", baseLess, Modifier.weight(1f), lessFor == 0,
          onClick = if (base == 0L && x.rent == freight) null else ({
            if (auto == 0) heldRent = x.rent
            lessFor = 0; onWallet = false; chargeFor = -1 }))
        box("Coolie less", cl, Modifier.weight(1f), lessFor == 1,
          onClick = if (coolie == 0L && x.coolie == 0L) null else ({
            if (auto == 1) heldCoolie = x.coolie
            lessFor = 1; onWallet = false; chargeFor = -1 }))
        box("Freight less", fl, Modifier.weight(1f), lessFor == 2,
          onClick = if (freight == 0L) null else ({ lessFor = 2; onWallet = false; chargeFor = -1 }))
        Spacer(Modifier.weight(1f))
      }
      if (old > 0) Text("Old ${rupees(old)} · Got ${rupees(gotOld)}",
        color = c.tertiary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
      OldDays(ui, e)
      if (e.note.isNotEmpty()) Text(e.note, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
      if (e.received > 0) Text("Already received ${rupees(e.received)} (Cash ${rupees(e.received - e.gpay)}${gpayNote(e.gpay)})",
        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      if (onWallet) Text("Typing the earnings amount. Tap 'Received now' to go back.", style = MaterialTheme.typography.bodySmall,
        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      if (chargeFor >= 0) Text("Typing the ${if (chargeFor == 0) "rent" else if (chargeFor == 1) "coolie" else "freight"} amount. Tap 'Received now' to go back.",
        style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      if (lessFor >= 0) Text("Typing the less amount. Tap 'Received now' to go back.", style = MaterialTheme.typography.bodySmall,
        color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ ui.go("pay:$shopId@$date") }) { Text("Edit amounts") }
        TextButton({ ui.go("shop:$shopId") }) { Text("Shop details") }
      }
    }
    Spacer(Modifier.height(8.dp))
    Segmented(listOf("Cash ${rupees(cashNow ?: 0L)}", "GPay ${rupees(gpayNow ?: 0L)}"), if (byGpay) 1 else 0) {
      byGpay = it == 1; history = ""; onWallet = false; lessFor = -1; chargeFor = -1
    }
    // the amount sits right on the keys,
    val away = onWallet || lessFor >= 0 || chargeFor >= 0
    val answered = history.isNotEmpty() && calc(history)?.toString() == typed
    // one low row, so the boxes and old days above keep their room
    Surface(Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(14.dp), color = c.surfaceContainer) {
      Row(Modifier.clickable { onWallet = false; lessFor = -1; chargeFor = -1 }.padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
          Text(if (byGpay) "Received now · GPay" else "Received now · Cash", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
          Text(if (remaining > 0) "Balance ${rupees(remaining)}" else "Fully paid", style = MaterialTheme.typography.labelLarge,
            color = if (remaining > 0) c.tertiary else c.secondary, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
          if (answered) Text(history, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, textAlign = TextAlign.End)
          Text("₹${typed.ifEmpty { "0" }}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = if (away) c.outline else if (if (byGpay) gpaySuggested else suggested) c.primary else c.onSurface, textAlign = TextAlign.End)
          if (!answered && typed.any { !it.isDigit() }) Text("= ${now?.let(::rupees) ?: "?"}",
            style = MaterialTheme.typography.labelMedium, color = c.primary)
        }
      }
    }
    CalcKeypad(44.dp) { tap(it) }
    Box(Modifier.padding(vertical = 10.dp)) {
      val cashAdd = cashNow ?: 0L
      val gpayAdd = gpayNow ?: 0L
      BigButton(if (add > 0 && cashAdd > 0 && gpayAdd > 0) "Cash ${rupees(cashAdd)} + GPay ${rupees(gpayAdd)} · Save"
        else if (add > 0) "${if (gpayAdd > 0) "GPay" else "Cash"} ${rupees(add)} · Save" else if (canSave) "Save" else "Enter the amount", enabled = canSave) {
        val saved = e.copy(
          rent = if (open == 0) x.rent else rent, coolie = if (open == 1) x.coolie else coolie,
          rentLess = rl, coolieLess = cl, freight = freight, freightLess = fl,
          rentExpr = if (open == 0) filledExpr(x.rent) else rentExpr,
          coolieExpr = if (open == 1) filledExpr(x.coolie) else coolieExpr,
          received = kept + add, gpay = minOf(e.gpay, kept) + gpayAdd,
          deposit = if (walletText != null) wallet else e.deposit,
          receivedExpr = if (add == 0L && kept == e.received) e.receivedExpr else listOfNotNull(
            if (kept == 0L) null else e.receivedExpr.takeIf { kept == e.received && it.isNotEmpty() } ?: kept.toString(),
            Pad(cashTyped).expr.takeIf { cashAdd > 0 }, Pad(gpayTyped).expr.takeIf { gpayAdd > 0 }).joinToString("+"))
        ui.scope.launch { ui.store.save(saved) }
        ui.message("${ui.shop(shopId)?.name}: saved", "Undo") { if (ui.store.day(date).any { it.copy(paidOn = saved.paidOn) == saved }) ui.store.restore(listOf(e)) }
        ui.back()
      }
    }
  }
}

/** Calculator for a shop's rent, coolie and wallet. Enter saves the box and moves on. */
@Composable fun ChargeScreen(ui: Ui, shopId: Long, date: String) {
  val e = ui.all.firstOrNull { it.date == date && it.shopId == shopId && it.page == 0 } ?: Entry(date, shopId)
  var onCoolie by rememberSaveable { mutableStateOf(false) }
  var typed by rememberSaveable { mutableStateOf("") }
  var history by rememberSaveable { mutableStateOf("") } // the sum that "=" answered
  var onWallet by rememberSaveable { mutableStateOf(false) }
  var onFreight by rememberSaveable { mutableStateOf(false) }
  var oldTab by rememberSaveable { mutableStateOf(false) }
  var note by rememberSaveable { mutableStateOf(e.note) }
  var writing by remember { mutableStateOf(false) } // the description box has the keyboard
  val latest by rememberUpdatedState(note to e.note)
  // saved on leaving the page, by any way out
  DisposableEffect(Unit) { onDispose {
    val (now, saved) = latest
    if (now.trim() != saved) ui.scope.launch { ui.store.setNote(date, shopId, now.trim()) }
  } }
  val expr = typed.trimEnd('+', '-', '×', '÷')
  val value = calc(expr)
  fun shown(active: Boolean, stored: Long) = if (active && typed.isNotEmpty()) value ?: stored else stored
  val rent = shown(!oldTab && !onWallet && !onCoolie && !onFreight, e.baseRent)
  val freight = shown(!oldTab && onFreight, e.freight)
  val coolie = shown(!oldTab && !onWallet && onCoolie, e.coolie)
  val oldRent = shown(oldTab && !onCoolie, e.oldRent)
  val oldCoolie = shown(oldTab && onCoolie, e.oldCoolie)
  val wallet = if (onWallet && typed.isNotEmpty()) value ?: 0L else e.walletAmount
  val c = MaterialTheme.colorScheme

  fun clear() { typed = ""; history = "" }
  // nothing typed means nothing to save, so an untouched shop is never added to the day
  fun commit() {
    if (expr.isEmpty()) return
    val v = value ?: return
    if (onWallet) {
      ui.scope.launch { ui.store.setWallet(date, shopId, v) }
      clear()
      return
    }
    if (onFreight) {
      ui.scope.launch { ui.store.setFreight(date, shopId, v) }
      clear()
      return
    }
    val isRent = !onCoolie
    if (oldTab) {
      ui.scope.launch { ui.store.setOld(date, shopId, isRent, v) }
      clear()
      return
    }
    val full = Pad(typed, history).stored
    val kept = if (filled(full)) v.toString() else full // "0+" marks an automatic amount
    ui.scope.launch { ui.store.setCharge(date, shopId, isRent, v, kept) }
    clear()
  }

  @Composable fun box(label: String, amount: Long, modifier: Modifier, active: Boolean = false, onClick: (() -> Unit)? = null) =
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = if (active) c.primaryContainer else c.surfaceContainer,
      border = if (active) BorderStroke(2.dp, c.primary) else null) {
      Column((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, maxLines = 1)
        Text(rupees(amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
      }
    }
  val focus = LocalFocusManager.current
  // leaving the description brings the keypad back
  fun pick(toCoolie: Boolean) { focus.clearFocus(); writing = false; if (onWallet || onFreight || toCoolie != onCoolie) { commit(); clear(); onWallet = false; onFreight = false; onCoolie = toCoolie } }
  fun pickFreight() { focus.clearFocus(); writing = false; if (!onFreight) { commit(); clear(); onWallet = false; onCoolie = false; onFreight = true } }
  fun pickWallet() { if (!onWallet) { commit(); clear(); onWallet = true; onFreight = false; onCoolie = false } }

  fun showOld(on: Boolean) { focus.clearFocus(); writing = false; if (on != oldTab) { commit(); clear(); onWallet = false; onFreight = false; onCoolie = false; oldTab = on } }

  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
    Segmented(listOf("Rent & coolie", "Old rent & coolie"), if (oldTab) 1 else 0) { showOld(it == 1) }
    Column(Modifier.padding(top = 8.dp).weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      if (oldTab) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          box("Old rent", oldRent, Modifier.weight(1f), !onCoolie) { pick(false) }
          box("Old coolie", oldCoolie, Modifier.weight(1f), onCoolie) { pick(true) }
        }
        OldDays(ui, e)
        val carriedOld = ui.all.filter {
          it.shopId == shopId && it.date < date && it.page == 0 && !it.inSet &&
            it.carried.isNotEmpty() && it.carried <= date && pending(it.due, it.received) > 0
        }.sortedBy { it.date }
        if (carriedOld.isNotEmpty()) {
          val carriedTotal = carriedOld.sumOf { pending(it.due, it.received) }
          Text("Previous pending records · ${rupees(carriedTotal)}",
            Modifier.fillMaxWidth(), color = c.tertiary, fontWeight = FontWeight.Bold)
          carriedOld.forEach { previous ->
            val shopName = ui.shop(shopId)?.name ?: ""
            LinkRow(shopName,
              "${ui.day(previous.date)} · Rent ${rupees(previous.netBaseRent - previous.paidBaseRent)}${freightNote(previous.netFreight - previous.paidFreight)} · Coolie ${rupees(previous.netCoolie - previous.paidCoolie)}",
              amount = rupees(pending(previous.due, previous.received)),
              amountColor = c.tertiary,
              leading = { Box(Modifier.size(48.dp), Alignment.Center) { Badge(shopName) } }) { ui.go("${entryPage(previous)}:$shopId@${previous.date}") }
          }
        }
        OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth().onFocusChanged { writing = it.isFocused },
          label = { Text("Description") }, minLines = 2, maxLines = 2, shape = RoundedCornerShape(12.dp))
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          box("Rent", rent, Modifier.weight(1f), !onWallet && !onCoolie && !onFreight) { pick(false) }
          box("Coolie", coolie, Modifier.weight(1f), !onWallet && onCoolie) { pick(true) }
          box("Freight", freight, Modifier.weight(1f), onFreight) { pickFreight() }
          box("Earnings", if (onWallet) wallet else maxOf(e.deposit, extra(pending(total(rent + freight, coolie) + e.old, e.less), e.received)),
            Modifier.weight(1f), onWallet) { pickWallet() }
        }
        RentFreightTotal(rent + freight)
        if (e.old > 0) Text(oldNote(e.oldRent, e.oldCoolie).removePrefix(" · "), color = c.tertiary, fontWeight = FontWeight.Bold)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
      }
      if (e.money > 0) Text("Already received ${rupees(e.money)}${gpayNote(e.gpayMoney)}", color = c.onSurfaceVariant)
      if (onWallet) {
        Text("Type the earnings amount. It is added to the amount to collect.", style = MaterialTheme.typography.bodySmall,
          color = c.onSurfaceVariant, textAlign = TextAlign.Center)
      }
      if (e.less > 0) Text("Less ${rupees(e.less)}", color = c.tertiary)
      if (e.inSet) Text("This shop is in the set list", color = c.tertiary)
      TextButton({ ui.go("shop:$shopId") }) { Text("Shop details") }
    }
    // the keypad makes room for the phone keyboard while the description is typed
    if (!oldTab || !writing) {
      CalcDisplay(Pad(typed, history), "₹0",
        (if (oldTab) "Old " else "") + if (onWallet) "Earnings" else if (onCoolie) "Coolie" else if (onFreight) "Freight" else "Rent")
      CalcKeypad { key -> val next = press(Pad(typed, history), key); typed = next.typed; history = next.history }
    }
    val valid = typed.isEmpty() || value != null
    Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton({ commit(); ui.back() }, Modifier.weight(1f).heightIn(min = 54.dp), enabled = valid,
        shape = RoundedCornerShape(16.dp)) { Text("Finish", style = MaterialTheme.typography.titleMedium) }
      Box(Modifier.weight(1f)) {
        BigButton("Enter", enabled = valid) {
          commit(); clear()
          // Rent, then Coolie, Freight and Earnings, then round again
          if (oldTab) onCoolie = !onCoolie
          else if (onWallet) onWallet = false else if (onCoolie) { onCoolie = false; onFreight = true }
          else if (onFreight) { onFreight = false; onWallet = true } else onCoolie = true
        }
      }
    }
  }
}

/** Corrections: rent, coolie and the total received. */
@Composable fun PayScreen(ui: Ui, shopId: Long, date: String) {
  val saved = ui.all.firstOrNull { it.date == date && it.shopId == shopId && it.page == 0 }
  val e = saved ?: Entry(date, shopId)
  fun start(expr: String, v: Long) = if (expr.isEmpty() || filled(expr)) { if (v == 0L) "" else v.toString() } else expr
  fun keep(text: String, old: String, v: Long) = if (filled(old) && text == start(old, v)) old else text
  var rentText by rememberSaveable { mutableStateOf(start(e.rentExpr, e.baseRent)) }
  var freightText by rememberSaveable { mutableStateOf(start("", e.freight)) }
  var coolieText by rememberSaveable { mutableStateOf(start(e.coolieExpr, e.coolie)) }
  var gotText by rememberSaveable { mutableStateOf( // the cash part
    if (e.gpay == 0L) start(e.receivedExpr, e.received) else start("", e.received - e.gpay)) }
  var gpayText by rememberSaveable { mutableStateOf(start("", e.gpay)) }
  var oldRentText by rememberSaveable { mutableStateOf(start("", e.oldRent)) }
  var oldCoolieText by rememberSaveable { mutableStateOf(start("", e.oldCoolie)) }
  var note by rememberSaveable { mutableStateOf(e.note) }
  var finalText by rememberSaveable { mutableStateOf<String?>(null) }
  var calcFor by remember { mutableStateOf<Int?>(null) }
  var confirm by remember { mutableStateOf(false) }
  val texts = listOf(rentText, coolieText, gotText, gpayText, oldRentText, oldCoolieText, freightText)
  fun set(i: Int, x: String) { when (i) { 0 -> rentText = x; 1 -> coolieText = x; 2 -> gotText = x; 3 -> gpayText = x; 4 -> oldRentText = x; 5 -> oldCoolieText = x; else -> freightText = x }; finalText = null }
  val rent = calc(rentText); val coolie = calc(coolieText); val got = calc(gotText); val gpay = calc(gpayText)
  val oldRent = calc(oldRentText); val oldCoolie = calc(oldCoolieText); val freight = calc(freightText)
  val finalOk = finalText.let { it == null || (rent != null && freight != null && (it.toLongOrNull() ?: -1) >= rent + freight) }
  val labels = listOf("Rent", "Coolie", "Cash received", "GPay received", "Old rent", "Old coolie", "Freight charge")
  val sum = if (rent != null && freight != null && coolie != null) rent + freight + coolie else null

  Page(bottom = {
    BigButton("Save changes", enabled = rent != null && coolie != null && got != null && gpay != null && oldRent != null && oldCoolie != null && freight != null && finalOk) {
      ui.scope.launch { ui.store.save(e.copy(oldRent = oldRent!!, oldCoolie = oldCoolie!!, note = note.trim(), rent = rent!! + freight!!, freight = freight, coolie = coolie!!, received = got!! + gpay!!, gpay = gpay,
        rentExpr = keep(rentText, e.rentExpr, e.baseRent), coolieExpr = keep(coolieText, e.coolieExpr, e.coolie), receivedExpr = listOf(gotText, gpayText).filter { it.isNotBlank() }.joinToString("+"))) }
      ui.back()
    }
  }) {
    item { Text(ui.day(date) + lessNote(e.less), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    items(listOf(0, 1, 6, 4, 5, 2, 3)) { i ->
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
        if (n != null && rent != null && freight != null && n >= rent + freight) coolieText = "${n - rent - freight}"
      }, Modifier.fillMaxWidth(), isError = !finalOk, label = { Text("Rent + freight + coolie (changes coolie)") })
    }
    item { OutlinedTextField(note, { note = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 2, maxLines = 2) }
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
      ui.message("Entry removed", "Undo") { if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.restore(listOf(e)) }
      ui.home() // the collect screen underneath has nothing left to show
    }) { Text("Remove") } },
    dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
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

/** One line of the collection list: name, rent, coolie, old rent, old coolie. */
@Composable fun FourRow(name: String, amounts: List<String>, modifier: Modifier = Modifier, strong: Boolean = false) {
  val style = if (strong) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall
  val weight = if (strong) FontWeight.Bold else FontWeight.Normal
  Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1.5f), style = style, fontWeight = weight)
    amounts.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.End, style = style, fontWeight = weight) }
  }
}

/** Under the collection list: the column totals, then what was charged beside how it came in. */
@Composable fun CollectionTotals(rows: List<Entry>, day: Totals) =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
    // only what has been collected; pending money stays in To collect
    val rent = rows.sumOf { it.paidRent }
    val freight = rows.sumOf { it.paidFreight }
    val coolie = rows.sumOf { it.paidCoolie }
    val oldRent = rows.sumOf { minOf(it.paidOld, it.oldRent) }
    val oldCoolie = rows.sumOf { it.paidOld } - oldRent
    val todayCoolie = rows.sumOf { it.todayCoolie }
    val c = MaterialTheme.colorScheme
    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      FourRow("Total", listOfNotNull(rent - freight, freight.takeIf { it > 0 }, coolie, oldRent, oldCoolie).map(::rupees), strong = true)
      HorizontalDivider(Modifier.padding(horizontal = 8.dp), color = c.outlineVariant)
      Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text("Grand", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
          Text(rupees(rent + coolie + oldRent + oldCoolie), Modifier.weight(1f).padding(start = 8.dp),
            style = MaterialTheme.typography.titleLarge, color = c.onSurface, maxLines = 1)
        }
        SplitTotals(rent + coolie + oldRent + oldCoolie - todayCoolie, todayCoolie)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Pill("Cash", day.cash, c.secondaryContainer, c.onSecondaryContainer, Modifier.weight(1f))
          Pill("GPay", day.gpayCollected, c.primaryContainer, c.onPrimaryContainer, Modifier.weight(1f))
        }
        Pill("Earnings", day.earned, c.surfaceContainer, c.onSurface, Modifier.fillMaxWidth())
        SumNotes(if (day.advance > 0) "Workers −${rupees(day.advance)}" else null,
          if (day.earned > 0) "Earnings: Cash ${rupees(day.earnedCash)}, GPay ${rupees(day.earnedGpay)}" else null)
      }
    }
  }

/** The chosen day's shops that have paid something. */
@Composable fun CollectionScreen(ui: Ui) {
  val rows = ui.all.filter { it.bookDay == ui.date && it.received > 0 }.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
  val day = totals(rows).copy(advance = ui.taken(ui.date))
  Page(index = rows.mapIndexed { i, e -> indexLetter(ui.shop(e.shopId)?.name ?: "") to 2 + i },
    bottom = if (rows.isEmpty() && day.advance == 0L) null else ({ CollectionTotals(rows, day) }), swipe = Modifier.daySwipe(ui)) {
    item { DateBar(ui) }
    if (rows.isEmpty()) item { Text("Nothing collected on this day.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
    else {
      // the freight has a column only on a day that has some
      val freight = rows.any { it.paidFreight > 0 }
      item { FourRow("Shop", listOfNotNull("Rent", "Freight".takeIf { freight }, "Coolie", "Old rent", "Old coolie"), strong = true) }
      items(rows, key = { "${it.date}|${it.shopId}|${it.page}" }) { e ->
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
          fun old(v: Long) = if (v > 0) rupees(v) else "–"
          val paidOldRent = minOf(e.paidOld, e.oldRent)
          FourRow((ui.shop(e.shopId)?.name ?: "") + lessNote(e.less) + gpayNote(e.chargeGpay),
            listOfNotNull(rupees(e.paidBaseRent), if (rows.any { it.paidFreight > 0 }) old(e.paidFreight) else null,
              rupees(e.paidCoolie), old(paidOldRent), old(e.paidOld - paidOldRent)), Modifier.padding(vertical = 14.dp))
        }
      }
    }
  }
}

/** The day's shops that were set aside: names and charges, with column totals. */
@Composable fun SetScreen(ui: Ui) {
  var selected by remember(ui.date) { mutableStateOf(setOf<String>()) }
  val rows = ui.everything.filter { it.inSet && it.workerId == 0L && setDay(it) == ui.date }.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
  fun key(e: Entry) = "${e.date}|${e.shopId}|${e.page}"
  val picked = rows.filter { key(it) in selected }
  // a filled amount was never this shop's charge, so it reads as 0
  fun rentOf(e: Entry) = if (filled(e.rentExpr)) 0L else e.netBaseRent
  fun coolieOf(e: Entry) = if (filled(e.coolieExpr)) 0L else e.netCoolie
  var editing by remember(ui.date) { mutableStateOf<Entry?>(null) }
  var toAssign by remember(ui.date) { mutableStateOf<List<Entry>?>(null) } // waiting for a worker
  toAssign?.let { list ->
    WorkerPicker(ui, list, close = { toAssign = null }) { w ->
      toAssign = null
      ui.scope.launch {
        val change = ui.store.setToWorker(list, w)
        ui.message("${list.size} moved to ${w.name}", "Undo") { ui.store.undo(change) }
      }
      selected = emptySet()
    }
  }
  Markable(ui, picked.size, all = { selected = rows.map(::key).toSet() }, close = { selected = emptySet() },
    over = editing?.let { e -> { EditAsidePage(ui, e) { editing = null; selected = emptySet() } } }) {
  Page(index = rows.mapIndexed { i, e -> indexLetter(ui.shop(e.shopId)?.name ?: "") to 2 + i },
    bottom = if (rows.isEmpty()) null else ({
    if (picked.isEmpty()) ColumnTotals(rows.map(::rentOf), rows.map(::coolieOf), freightNote(rows.sumOf { it.netFreight }))
    else {
      val today = LocalDate.now().toString()
      fun back(to: String) {
        val list = picked
        ui.scope.launch {
          val change = ui.store.unsetTo(list, to)
          // one stays on its own day when that shop is set aside on the chosen day
          val stayed = list.filter { it.date < to && pending(it.due, it.received) > 0 }.distinctBy { it.date to it.shopId }.size - change.moved
          ui.message("${list.size} moved back" + if (stayed > 0) ", $stayed stayed on the earlier day" else "", "Undo") {
            ui.store.undo(change)
          }
        }
        selected = emptySet()
      }
      val rent = picked.sumOf(::rentOf); val coolie = picked.sumOf(::coolieOf); val freight = picked.sumOf { it.netFreight }
      PickedBar(rent + coolie + freight, "Rent ${rupees(rent)} · Coolie ${rupees(coolie)}" + freightNote(freight), listOfNotNull(
        PickAction(Icons.Filled.Edit, "Edit", picked.size == 1) { editing = picked[0] },
        PickAction(Icons.Filled.Person, "Worker") { toAssign = picked },
        if (ui.date != today) PickAction(Icons.AutoMirrored.Filled.ArrowForward, dayName(ui)) { back(ui.date) } else null,
        if (ui.date <= today) PickAction(Icons.AutoMirrored.Filled.ArrowForward, "Today") { back(today) } else null))
    }
  }), swipe = Modifier.daySwipe(ui)) {
    item { DateBar(ui) }
    if (rows.isEmpty()) item { Text("Nothing in the set list for this day.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center) }
    else {
      item { AmountRow("Shop", "Rent", "Coolie", strong = true) }
      items(rows, key = { key(it) }) { e ->
        val on = key(e) in selected
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
          color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
          AmountRow((ui.shop(e.shopId)?.name ?: "") + (if (e.date == ui.date) "" else " · ${ui.day(e.date)}") + freightNote(e.netFreight) + oldNote(e.oldRent, e.oldCoolie) + lessNote(e.less), rupees(rentOf(e)), rupees(coolieOf(e)),
            Modifier.markRow(picked.isNotEmpty()) { selected = if (on) selected - key(e) else selected + key(e) }
              .heightIn(min = 52.dp).padding(vertical = 8.dp))
        }
      }
      item { Text("Hold a shop to select and move it back.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
  }
  }
}

/** The closed accounts of one day. */
@Composable fun SettledScreen(ui: Ui) {
  val date = ui.date
  val closed = ui.all.filter { it.bookDay == date && it.page > 0 }.groupBy { it.page }
  val pages = (closed.keys + ui.advances.filter { it.date == date && it.page > 0 }.map { it.page })
    .associateWith { closed[it].orEmpty() }.toSortedMap()
  // the settlements ticked in the undo dialog; null while it is closed
  var undo by remember(date) { mutableStateOf<Set<Int>?>(null) }
  // the settlement whose amount is being changed; null while that dialog is closed
  var editing by remember(date) { mutableStateOf<Int?>(null) }
  editing?.let { page ->
    var handed by remember(page) { mutableStateOf("${ui.settlements.firstOrNull { it.date == date && it.page == page }?.amount ?: ""}") }
    var wrong by remember(page) { mutableStateOf(false) }
    BlurBehind()
    AlertDialog({ editing = null }, title = { Text("Settlement $page") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          CashHint(cashToSettle(closed[page].orEmpty(), ui.taken(date, page)))
          OutlinedTextField(handed, { new -> handed = new.filter { it.isDigit() }.take(9); wrong = false }, Modifier.fillMaxWidth(),
            label = { Text("Settlement amount") }, prefix = { Text("₹") }, singleLine = true, isError = wrong,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
          if (wrong) Text("This does not match the cash. It must be within ₹$SETTLE_MARGIN.", color = MaterialTheme.colorScheme.error)
        }
      },
      confirmButton = { TextButton({
        val amount = handed.toLongOrNull() ?: return@TextButton
        if (!matchesCash(amount, cashToSettle(closed[page].orEmpty(), ui.taken(date, page)))) { wrong = true; return@TextButton }
        editing = null
        ui.scope.launch { ui.store.putSettlement(Settlement(date, page, amount)) }
      }, enabled = handed.isNotEmpty()) { Text("Save") } },
      dismissButton = { TextButton({ editing = null }) { Text("Cancel") } })
  }
  undo?.let { chosen ->
    AlertDialog({ undo = null }, title = { Text("Undo settlement") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          pages.forEach { (page, list) ->
            val on = page in chosen
            Row(Modifier.fillMaxWidth().clickable { undo = if (on) chosen - page else chosen + page }.heightIn(min = 52.dp),
              verticalAlignment = Alignment.CenterVertically) {
              Checkbox(on, null)
              Text("Settlement $page · ${list.size} shops · ${rupees(list.sumOf { it.chargeMoney })}", Modifier.padding(start = 12.dp))
            }
          }
        }
      },
      confirmButton = { TextButton({
        undo = null
        // the latest first, so a shop in two settlements comes back with its newest one
        ui.scope.launch { chosen.sortedDescending().forEach { ui.store.unsettle(date, it) } }
      }, enabled = chosen.isNotEmpty()) { Text("Confirm") } },
      dismissButton = { TextButton({ undo = null }) { Text("Cancel") } })
  }
  Page(swipe = Modifier.daySwipe(ui)) {
    item { DateBar(ui) }
    if (pages.isEmpty()) item { Text("No settlement on this day.") }
    else item { OutlinedButton({ undo = emptySet() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Undo settlement") } }
    pages.forEach { (page, list) ->
      item { Heading("Settlement $page · ${list.size} shops") }
      item { PaidTotals(totals(list).copy(old = list.sumOf { it.paidOld }, rent = list.sumOf { it.paidRent },
        coolie = list.sumOf { it.paidCoolie }, wallet = list.sumOf { it.paidWallet }, advance = ui.taken(date, page),
        freight = list.sumOf { it.paidFreight }), list.sumOf { it.todayCoolie },
        ui.settlements.firstOrNull { it.date == date && it.page == page }?.amount) { editing = page } }
      item {
        Panel { list.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }.forEach { e ->
          Row(Modifier.padding(vertical = 4.dp)) {
            Column(Modifier.weight(1f)) {
              Text(ui.shop(e.shopId)?.name ?: "")
              if (e.date != date) Text("From ${ui.day(e.date)}", style = MaterialTheme.typography.bodySmall)
              Text("Rent ${rupees(e.paidBaseRent)}${freightNote(e.paidFreight)} · Coolie ${rupees(e.paidCoolie)}" + pendingNote(e.paidOld) +
                lessNote(e.less) + gpayNote(e.chargeGpay) + balanceNote(balanceLeft(e, ui.everything)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              if (e.note.isNotEmpty()) Text(e.note, style = MaterialTheme.typography.bodySmall)
            }
            Text(rupees(e.chargeMoney), fontWeight = FontWeight.Bold)
          }
        } }
      }
    }
  }
}

/** Money received against an earlier balance. */
private fun pendingNote(amount: Long) = if (amount > 0) " · Old paid ${rupees(amount)}" else ""
private fun balanceNote(amount: Long) = if (amount > 0) " · Balance ${rupees(amount)}" else ""

/** The old part of a list row, on its own line so the amounts do not run into each other. */
private fun oldLine(e: Entry): String {
  if (e.old == 0L) return ""
  val days = oldDays(e).count { it.date.isNotEmpty() }
  return "\nOld ${rupees(e.old - e.paidOld)}" + if (days == 0) "" else if (days == 1) " · 1 day" else " · $days days"
}

/** The old balance day by day, rent and coolie apart, with the number of days of each. */
@Composable private fun OldDays(ui: Ui, e: Entry) {
  val days = oldDays(e).filter { it.rent + it.coolie > 0 }
  if (days.isEmpty()) return
  val c = MaterialTheme.colorScheme
  fun count(n: Int) = if (n == 1) "1 day" else "$n days"
  @Composable fun line(first: String, rent: String, coolie: String, strong: Boolean = false, color: Color = Color.Unspecified) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      val weight = if (strong) FontWeight.Bold else FontWeight.Normal
      val style = MaterialTheme.typography.bodyMedium
      Text(first, Modifier.weight(1.3f), style = style, fontWeight = weight, color = color)
      Text(rent, Modifier.weight(1f), style = style, fontWeight = weight, color = color, textAlign = TextAlign.End)
      Text(coolie, Modifier.weight(1f), style = style, fontWeight = weight, color = color, textAlign = TextAlign.End)
    }
  fun money(v: Long) = if (v > 0) rupees(v) else "–"
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = c.surfaceContainer) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
      line("Old balance", "Rent", "Coolie", color = c.onSurfaceVariant)
      HorizontalDivider(color = c.outlineVariant)
      days.forEach { line(if (it.date.isEmpty()) "Earlier" else ui.day(it.date), money(it.rent), money(it.coolie)) }
      HorizontalDivider(color = c.outlineVariant)
      line("Total", money(days.sumOf { it.rent }), money(days.sumOf { it.coolie }), strong = true, color = c.tertiary)
      line("Days", count(days.count { it.date.isNotEmpty() && it.rent > 0 }),
        count(days.count { it.date.isNotEmpty() && it.coolie > 0 }), color = c.onSurfaceVariant)
      if (days.any { it.date.isEmpty() }) Text("\"Earlier\" has no saved date and is not counted in Days.",
        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
    }
  }
}
