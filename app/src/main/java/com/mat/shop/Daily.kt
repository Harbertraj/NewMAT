package com.mat.shop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.launch

private fun copyPrevious(ui: Ui) {
  ui.scope.launch {
    val from = LocalDate.parse(ui.date).minusDays(1).toString()
    val have = ui.entries.map { it.shopId }.toSet()
    val n = ui.store.day(from).count { it.shopId !in have }
    ui.store.copyDay(from, ui.date)
    ui.message(if (n == 0) ui.t("Nothing to copy from the previous day", "நேற்றையதில் நகலெடுக்க ஒன்றுமில்லை")
      else ui.t("Copied $n shops", "$n கடைகள் நகலெடுக்கப்பட்டன"))
  }
}

@Composable fun HomeScreen(ui: Ui) = Page {
  item { DateBar(ui) }
  item { TotalsBlock(ui, totals(ui.entries)) }
  val left = ui.entries.count { status(total(it.rent, it.coolie), it.received) != 2 }
  item {
    Button({ ui.tab(1) }, Modifier.fillMaxWidth()) {
      Text(if (ui.entries.isEmpty()) ui.t("Start this day", "இந்த நாளைத் தொடங்கு")
        else ui.t("Collect now ($left left)", "வசூலிக்க ($left மீதம்)"))
    }
  }
  item { Heading(ui.t("Quick actions", "விரைவு செயல்கள்")) }
  item { LinkRow(ui.t("Add shops to this day", "இந்த நாளில் கடைகள் சேர்"), "") { ui.go("add") } }
  item { LinkRow(ui.t("Copy previous day", "நேற்றையதை நகலெடு"), ui.t("Same shops and amounts, nothing received yet", "அதே கடைகள், தொகைகள்")) { copyPrevious(ui) } }
  item { LinkRow(ui.t("New shop", "புதிய கடை"), "") { ui.go("editadd:0") } }
  item { LinkRow(ui.t("Wallet", "வாலட்"), "₹${totals(ui.entries).wallet}") { ui.go("wallet") } }
  item { LinkRow(ui.t("Monthly report", "மாத அறிக்கை"), "") { ui.go("reports") } }
}

@Composable fun CollectScreen(ui: Ui) {
  var query by rememberSaveable { mutableStateOf("") }
  var filter by rememberSaveable { mutableIntStateOf(0) }
  val labels = listOf(ui.t("To collect", "வசூலிக்க"), ui.t("Partly", "பகுதி"), ui.t("Paid", "செலுத்தியது"), ui.t("All", "அனைத்தும்"))
  fun fits(e: Entry, f: Int): Boolean {
    val s = status(total(e.rent, e.coolie), e.received)
    return when (f) { 0 -> s != 2; 1 -> s == 1; 2 -> s == 2; else -> true }
  }
  val rows = ui.entries.filter { fits(it, filter) && ui.shop(it.shopId)?.name?.contains(query, true) == true }
    .sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
  Page {
    item { DateBar(ui) }
    item { SearchField(ui.t("Search shop", "கடை தேடு"), query) { query = it } }
    item {
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, n ->
          FilterChip(filter == i, { filter = i }, label = { Text("$n (${ui.entries.count { fits(it, i) }})") })
        }
      }
    }
    if (ui.entries.isEmpty()) {
      item { Text(ui.t("No shops on this day yet.", "இந்த நாளில் கடைகள் இல்லை.")) }
      item { Button({ copyPrevious(ui) }, Modifier.fillMaxWidth()) { Text(ui.t("Copy previous day", "நேற்றையதை நகலெடு")) } }
      item { OutlinedButton({ ui.go("add") }, Modifier.fillMaxWidth()) { Text(ui.t("Choose shops", "கடைகளைத் தேர்வுசெய்")) } }
    } else if (rows.isEmpty()) item { Text(ui.t("Nothing in this list.", "இந்தப் பட்டியலில் ஒன்றுமில்லை.")) }
    items(rows, key = { it.shopId }) { e -> EntryCard(ui, e) }
  }
}

@Composable private fun EntryCard(ui: Ui, e: Entry) {
  val due = total(e.rent, e.coolie)
  val s = status(due, e.received)
  Card(Modifier.fillMaxWidth().clickable { ui.go("pay:${e.shopId}@${e.date}") }) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(ui.shop(e.shopId)?.name ?: "", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(listOf(ui.t("Pending", "நிலுவை"), ui.t("Partly paid", "பகுதி"), ui.t("Paid ✓", "செலுத்தியது ✓"))[s],
          color = if (s == 2) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
      }
      Text("${ui.t("Rent", "வாடகை")} ₹${e.rent}  •  ${ui.t("Coolie", "கூலி")} ₹${e.coolie}  •  ${ui.t("Received", "பெற்றது")} ₹${e.received}")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s != 2 && due > 0) Button({
          ui.scope.launch {
            val paid = e.copy(received = due, receivedExpr = due.toString())
            ui.store.save(paid)
            ui.message(ui.t("Marked paid", "செலுத்தியதாகக் குறிக்கப்பட்டது"), ui.t("Undo", "மீளமை")) { if (ui.store.day(e.date).any { it == paid }) ui.store.save(e) }
          }
        }) { Text(ui.t("Paid in full ₹${pending(due, e.received)}", "முழுதும் ₹${pending(due, e.received)}")) }
        OutlinedButton({ ui.go("pay:${e.shopId}@${e.date}") }) { Text(ui.t("Enter amount", "தொகை உள்ளிடு")) }
      }
    }
  }
}

@Composable fun PayScreen(ui: Ui, shopId: Long, date: String) {
  val saved = ui.all.firstOrNull { it.date == date && it.shopId == shopId }
  val e = saved ?: Entry(date, shopId)
  fun start(expr: String, v: Long) = expr.ifEmpty { if (v == 0L) "" else v.toString() }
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
  val labels = listOf(ui.t("Rent", "வாடகை"), ui.t("Coolie", "கூலி"), ui.t("Received", "பெற்றது"))
  val sum = if (rent != null && coolie != null) rent + coolie else null

  Page {
    item { Text(ui.day(date)) }
    if (sum != null && got != null) item {
      Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) {
        Text(ui.t("Need to collect", "வசூலிக்க வேண்டியது"))
        Text("₹${pending(sum, got)}", style = MaterialTheme.typography.headlineMedium)
        if (got > sum) Text("${ui.t("To wallet", "வாலட்டுக்கு")}: ₹${extra(sum, got)}", color = MaterialTheme.colorScheme.primary)
      } }
    }
    items(listOf(0, 1, 2)) { i ->
      AmountField(labels[i], texts[i], Modifier.fillMaxWidth()) { set(i, it) }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("= ₹${calc(texts[i]) ?: "?"}", Modifier.weight(1f))
        TextButton({ calcFor = i }) { Text(ui.t("Calculator", "கணிப்பான்")) }
      }
    }
    if (sum != null && sum > 0) item {
      OutlinedButton({ set(2, sum.toString()) }) { Text(ui.t("Received full ₹$sum", "முழுத் தொகை ₹$sum பெற்றது")) }
    }
    item {
      // Changing the final total puts the remainder into coolie
      OutlinedTextField(finalText ?: sum?.toString() ?: "", { new ->
        val digits = new.filter { it.isDigit() }.take(9)
        finalText = digits
        val n = digits.toLongOrNull()
        if (n != null && rent != null && n >= rent) coolieText = "${n - rent}"
      }, Modifier.fillMaxWidth(), isError = !finalOk, label = { Text(ui.t("Final total (adjusts coolie)", "இறுதி மொத்தம் (கூலி மாறும்)")) })
    }
    item {
      Button({
        ui.scope.launch { ui.store.save(e.copy(rent = rent!!, coolie = coolie!!, received = got!!,
          rentExpr = rentText, coolieExpr = coolieText, receivedExpr = gotText)) }
        ui.back()
      }, Modifier.fillMaxWidth(), enabled = rent != null && coolie != null && got != null && finalOk) { Text(ui.t("Save", "சேமி")) }
    }
    item { TextButton({ ui.go("shop:$shopId") }) { Text(ui.t("Shop details and past days", "கடை விவரம் & பழைய நாட்கள்")) } }
    if (saved != null) item { TextButton({ confirm = true }) { Text(ui.t("Remove from this day", "இந்த நாளிலிருந்து நீக்கு")) } }
  }

  calcFor?.let { i ->
    CalcDialog(labels[i], texts[i], { a, b -> ui.t(a, b) }, { calcFor = null }) { set(i, it); calcFor = null }
  }
  if (confirm) AlertDialog({ confirm = false }, title = { Text(ui.t("Remove this entry?", "நீக்கவா?")) },
    confirmButton = { TextButton({
      confirm = false
      ui.scope.launch { ui.store.delete(e) }
      ui.message(ui.t("Entry removed", "நீக்கப்பட்டது"), ui.t("Undo", "மீளமை")) { if (ui.store.day(e.date).none { it.shopId == e.shopId }) ui.store.save(e) }
      ui.back()
    }) { Text(ui.t("Remove", "நீக்கு")) } },
    dismissButton = { TextButton({ confirm = false }) { Text(ui.t("Cancel", "ரத்து")) } })
}

@Composable fun AddToDayScreen(ui: Ui) {
  val chosen = remember { mutableStateMapOf<Long, Pair<String, String>>() }
  var find by rememberSaveable { mutableStateOf("") }
  val open = ui.shops.filter { s -> s.active && ui.entries.none { it.shopId == s.id } }
  val shown = open.filter { it.name.contains(find, true) }
  // start from the amounts this shop had on its latest earlier day
  fun usual(id: Long): Pair<String, String> {
    val last = ui.all.filter { it.shopId == id && it.date < ui.date }.maxByOrNull { it.date }
    return (last?.rent?.toString() ?: "") to (last?.coolie?.toString() ?: "")
  }
  Page {
    item { Text(ui.day(ui.date)) }
    item { SearchField(ui.t("Search shop", "கடை தேடு"), find) { find = it } }
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ shown.forEach { if (it.id !in chosen) chosen[it.id] = usual(it.id) } }) { Text(ui.t("Select all", "அனைத்தும்")) }
        if (chosen.isEmpty()) OutlinedButton({ ui.go("editadd:0") }) { Text(ui.t("New shop", "புதிய கடை")) }
      }
    }
    item {
      Button({
        val picked = chosen.toMap()
        ui.scope.launch { picked.forEach { (id, a) ->
          ui.store.save(Entry(ui.date, id, rent = calc(a.first)!!, coolie = calc(a.second)!!, rentExpr = a.first, coolieExpr = a.second))
        } }
        ui.back()
      }, Modifier.fillMaxWidth(), enabled = chosen.isNotEmpty() && chosen.values.all { calc(it.first) != null && calc(it.second) != null }) {
        Text(ui.t("Add ${chosen.size} shops", "${chosen.size} கடைகள் சேர்"))
      }
    }
    if (open.isEmpty()) item { Text(ui.t("All active shops are already on this day.", "அனைத்துக் கடைகளும் சேர்க்கப்பட்டுள்ளன.")) }
    items(shown, key = { it.id }) { s ->
      Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(8.dp)) {
        Row(Modifier.fillMaxWidth().clickable { if (s.id in chosen) chosen.remove(s.id) else chosen[s.id] = usual(s.id) },
          verticalAlignment = Alignment.CenterVertically) {
          Checkbox(s.id in chosen, null, Modifier.padding(12.dp))
          Text(s.name)
        }
        chosen[s.id]?.let { (r, c) ->
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AmountField(ui.t("Rent", "வாடகை"), r, Modifier.weight(1f)) { chosen[s.id] = it to c }
            AmountField(ui.t("Coolie", "கூலி"), c, Modifier.weight(1f)) { chosen[s.id] = r to it }
          }
        }
      } }
    }
  }
}
