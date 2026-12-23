package com.mat.shop

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable fun ShopsScreen(ui: Ui) {
  var query by rememberSaveable { mutableStateOf("") }
  val list = ui.shops.filter { it.name.contains(query, true) || it.phone.contains(query) }
  Page {
    item { SearchField(ui.t("Search name or phone", "பெயர் அல்லது எண் தேடு"), query) { query = it } }
    if (ui.shops.isEmpty()) item { Text(ui.t("No shops yet. Tap New shop.", "கடைகள் இல்லை. புதிய கடை அழுத்தவும்.")) }
    items(list, key = { it.id }) { s ->
      val owed = totals(ui.all.filter { it.shopId == s.id }).pending
      LinkRow(s.name + if (s.active) "" else " (${ui.t("inactive", "செயலற்றது")})",
        listOfNotNull(s.person.ifBlank { null }, if (owed > 0) "${ui.t("Unpaid", "நிலுவை")} ₹$owed" else null)
          .joinToString("  •  ")) { ui.go("shop:${s.id}") }
    }
  }
}

@Composable fun ShopScreen(ui: Ui, id: Long) {
  val s = ui.shop(id) ?: return
  val context = LocalContext.current
  val past = ui.all.filter { it.shopId == id }.sortedByDescending { it.date }
  val x = totals(past)
  Page {
    item {
      Column {
        listOf(s.person, s.phone, s.address).filter { it.isNotBlank() }.forEach { Text(it) }
        if (!s.active) Text(ui.t("Inactive: not offered when adding shops to a day", "செயலற்றது: நாளில் சேர்க்க வராது"))
      }
    }
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (s.phone.isNotBlank()) Button({ open(context, Intent.ACTION_DIAL, "tel:${s.phone}") }) { Text(ui.t("Call", "அழை")) }
        if (s.location.isNotBlank()) OutlinedButton({ open(context, Intent.ACTION_VIEW, "geo:0,0?q=" + Uri.encode(s.location)) }) { Text(ui.t("Map", "வரைபடம்")) }
        OutlinedButton({ ui.go("edit:$id") }) { Text(ui.t("Edit", "திருத்து")) }
      }
    }
    item {
      TextButton({ ui.scope.launch { ui.store.editShop(s.copy(active = !s.active, updated = ui.date)) } }) {
        Text(if (s.active) ui.t("Deactivate shop", "கடையை நிறுத்து") else ui.t("Activate shop", "கடையை இயக்கு"))
      }
    }
    item { Heading(ui.t("All days", "அனைத்து நாட்கள்")) }
    item { TotalsBlock(ui, x) }
    items(past, key = { it.date }) { e ->
      val due = total(e.rent, e.coolie)
      LinkRow(ui.day(e.date), "${ui.t("Due", "தொகை")} ₹$due  •  ${ui.t("Received", "பெற்றது")} ₹${e.received}") {
        ui.go("pay:$id@${e.date}")
      }
    }
  }
}

@Composable fun ShopFormScreen(ui: Ui, id: Long, addToDay: Boolean) {
  val old = ui.shop(id) ?: Shop(name = "", created = ui.date)
  var name by rememberSaveable { mutableStateOf(old.name) }
  var person by rememberSaveable { mutableStateOf(old.person) }
  var phone by rememberSaveable { mutableStateOf(old.phone) }
  var address by rememberSaveable { mutableStateOf(old.address) }
  var location by rememberSaveable { mutableStateOf(old.location) }
  val duplicate = ui.shops.any { it.id != id && it.name.equals(name.trim(), true) }
  val phoneOk = phone.isEmpty() || phone.matches(Regex("\\+?\\d{10,13}"))
  @Composable fun field(label: String, v: String, error: String?, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
      isError = error != null, supportingText = { if (error != null) Text(error) })
  Page {
    item { field(ui.t("Name (required)", "பெயர் (அவசியம்)"), name, if (duplicate) ui.t("Shop already exists", "கடை ஏற்கனவே உள்ளது") else null) { name = it } }
    item { field(ui.t("Contact person", "தொடர்பு நபர்"), person, null) { person = it } }
    item { field(ui.t("Phone", "தொலைபேசி"), phone, if (phoneOk) null else ui.t("10 to 13 digits", "10 முதல் 13 இலக்கங்கள்")) { phone = it } }
    item { field(ui.t("Address", "முகவரி"), address, null) { address = it } }
    item { field(ui.t("Location: lat,long", "இடம்: lat,long"), location, null) { location = it } }
    item {
      Button({
        val v = old.copy(name = name.trim(), person = person, phone = phone, address = address, location = location, updated = ui.date)
        ui.scope.launch {
          if (v.id != 0L) ui.store.editShop(v) else {
            val newId = ui.store.addShop(v)
            if (addToDay && newId > 0) ui.store.save(Entry(ui.date, newId))
          }
        }
        ui.back()
      }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !duplicate && phoneOk) { Text(ui.t("Save", "சேமி")) }
    }
  }
}

@Composable fun CalendarScreen(ui: Ui) = Page {
  item { MonthCalendar(ui.date, ui.all, ui.locale) { ui.setDate(it) } }
  item { Text(ui.t("● Green: all paid   ● Orange: money pending", "● பச்சை: அனைத்தும் செலுத்தப்பட்டது   ● ஆரஞ்சு: நிலுவை உள்ளது")) }
  item { Heading(ui.day(ui.date)) }
  item { TotalsBlock(ui, totals(ui.entries)) }
  item { Button({ ui.tab(1) }, Modifier.fillMaxWidth()) { Text(ui.t("Open this day", "இந்த நாளைத் திற")) } }
}

@Composable fun MoreScreen(ui: Ui) = Page {
  item { LinkRow(ui.t("Wallet", "வாலட்"), ui.t("Extra money received, by day", "கூடுதலாகப் பெற்ற பணம்")) { ui.go("wallet") } }
  item { LinkRow(ui.t("Monthly report", "மாத அறிக்கை"), ui.t("Totals, unpaid shops, share", "மொத்தம், நிலுவை, பகிர்")) { ui.go("reports") } }
  item { LinkRow(ui.t("Change history", "மாற்ற வரலாறு"), ui.t("Every save and delete", "ஒவ்வொரு சேமிப்பும் நீக்கமும்")) { ui.go("history") } }
  item { LinkRow(ui.t("Settings and backup", "அமைப்புகள் & காப்பு"), ui.t("Language, theme, back up, restore", "மொழி, தோற்றம், காப்பு")) { ui.go("settings") } }
  item { LinkRow(ui.t("How to use", "பயன்படுத்தும் முறை"), "") { ui.go("help") } }
}

@Composable fun WalletScreen(ui: Ui) = Page {
  val days = ui.all.filter { extra(total(it.rent, it.coolie), it.received) > 0 }.groupBy { it.date }.toSortedMap(reverseOrder())
  item { Stat("${ui.t("Wallet on", "வாலட்")} ${ui.day(ui.date)}", totals(ui.entries).wallet, Modifier.fillMaxWidth()) }
  if (days.isEmpty()) item { Text(ui.t("No extra money received yet.", "கூடுதல் பணம் இன்னும் இல்லை.")) }
  days.forEach { (day, list) ->
    item { Heading("${ui.day(day)}  •  ₹${totals(list).wallet}") }
    items(list) { Text("${ui.shop(it.shopId)?.name}: ₹${extra(total(it.rent, it.coolie), it.received)}") }
  }
}

@Composable fun ReportScreen(ui: Ui) {
  var monthText by rememberSaveable { mutableStateOf(ui.date.take(7)) }
  val month = YearMonth.parse(monthText)
  val title = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ui.locale))
  val list = ui.all.filter { it.date.startsWith(monthText) }
  val x = totals(list)
  val unpaid = list.groupBy { it.shopId }.mapValues { totals(it.value).pending }.filterValues { it > 0 }
    .entries.sortedByDescending { it.value }
  val context = LocalContext.current
  Page {
    item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton({ monthText = month.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, ui.t("Previous month", "முந்தைய மாதம்")) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        IconButton({ monthText = month.plusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, ui.t("Next month", "அடுத்த மாதம்")) }
      }
    }
    item { TotalsBlock(ui, x) }
    item {
      Button({
        share(context, "NewMAT $title\n${ui.t("Due", "தொகை")} ₹${x.due}\n${ui.t("Received", "பெற்றது")} ₹${x.received}\n" +
          "${ui.t("Pending", "நிலுவை")} ₹${x.pending}\n${ui.t("Wallet", "வாலட்")} ₹${x.wallet}\n" +
          unpaid.joinToString("\n") { "${ui.shop(it.key)?.name}: ₹${it.value}" })
      }, Modifier.fillMaxWidth(), enabled = list.isNotEmpty()) { Text(ui.t("Share report", "அறிக்கையைப் பகிர்")) }
    }
    item { Heading(ui.t("Unpaid shops", "நிலுவைக் கடைகள்")) }
    if (unpaid.isEmpty()) item { Text(ui.t("None", "இல்லை")) }
    items(unpaid, key = { it.key }) { LinkRow(ui.shop(it.key)?.name ?: "", "₹${it.value}") { ui.go("shop:${it.key}") } }
  }
}

@Composable fun HistoryScreen(ui: Ui) {
  val logs by remember { ui.store.logs() }.collectAsState(emptyList())
  var query by rememberSaveable { mutableStateOf("") }
  Page {
    item { SearchField(ui.t("Search shop", "கடை தேடு"), query) { query = it } }
    items(logs.filter { ui.shop(it.shopId)?.name?.contains(query, true) == true }, key = { it.id }) {
      val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.time))
      Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
        Heading(ui.shop(it.shopId)?.name ?: "")
        Text("${it.date} • $time\n${it.text}")
      } }
    }
  }
}

@Composable fun SettingsScreen(ui: Ui, dark: Boolean, onTheme: () -> Unit, onLang: () -> Unit) {
  var backup by remember { mutableStateOf(false) }
  Page {
    item { LinkRow(ui.t("Language: English", "மொழி: தமிழ்"), ui.t("Tap for Tamil", "English-க்கு அழுத்தவும்"), onLang) }
    item { LinkRow(if (dark) ui.t("Theme: dark", "தோற்றம்: இருள்") else ui.t("Theme: light", "தோற்றம்: ஒளி"), ui.t("Tap to change", "மாற்ற அழுத்தவும்"), onTheme) }
    item { LinkRow(ui.t("Back up or restore", "காப்பு / மீட்டமை"), ui.t("Save all data to a file", "அனைத்துத் தரவையும் கோப்பாகச் சேமி")) { backup = true } }
  }
  if (backup) BackupDialog(ui.store, { a, b -> ui.t(a, b) }) { backup = false }
}

@Composable fun HelpScreen(ui: Ui) = Page {
  val steps = listOf(
    ui.t("Add your shops once in Shops.", "கடைகள் பகுதியில் கடைகளை ஒருமுறை சேர்க்கவும்."),
    ui.t("Each morning, copy the previous day or choose shops.", "தினமும் காலை நேற்றையதை நகலெடுக்கவும் அல்லது கடைகளைத் தேர்வு செய்யவும்."),
    ui.t("In Collect, tap Paid in full, or Enter amount.", "வசூலில் முழுதும் அல்லது தொகை உள்ளிடு அழுத்தவும்."),
    ui.t("Extra money goes to the Wallet.", "கூடுதல் பணம் வாலட்டுக்குச் செல்லும்."),
    ui.t("Back up often from More, Settings.", "மேலும், அமைப்புகளில் அடிக்கடி காப்பு எடுக்கவும்."))
  items(steps.size) { Text("${it + 1}. ${steps[it]}") }
}
