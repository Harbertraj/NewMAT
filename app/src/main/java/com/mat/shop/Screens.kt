package com.mat.shop

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.animation.AnimatedVisibility
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone as ContactPhone
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOf

/** The day's shops that have rent or coolie. Searching looks through the whole master. */
@Composable fun ShopsScreen(ui: Ui) {
  var query by rememberSaveable { mutableStateOf("") }
  val text = query.trim()
  val today = ui.entries.filter { total(it.rent, it.coolie) + it.old + it.deposit > 0 }.associateBy { it.shopId }
  val (byTime, setByTime) = rememberByTime("shops")
  val logs by remember(byTime) { if (byTime) ui.store.saveLogs() else flowOf(emptyList()) }.collectAsState(emptyList())
  val times = savedTimes(logs)
  val rows = inOrder(ui.shops.filter {
    if (text.isEmpty()) it.id in today else it.name.contains(text, true) || it.phone.contains(text)
  }, byTime, { it.name }) { times[ui.date to it.id] }
  // today's workers who took money; searching offers every active worker
  val taken = ui.advances.filter { it.date == ui.date && it.page == 0 }.associate { it.workerId to it.amount }
  val workers = ui.workers.filter {
    if (text.isEmpty()) it.id in taken else (it.active || it.id in taken) && it.name.contains(text, true)
  }
  var paying by remember { mutableStateOf<Worker?>(null) }
  paying?.let { AdvanceDialog(ui, it, ui.date) { paying = null } }
  var deleting by remember { mutableStateOf<Entry?>(null) }
  deleting?.let { DeletePaymentDialog(ui, it) { deleting = null } }
  // swiping down brings the search box in, swiping up hides it; it stays while something is typed
  var searchShown by rememberSaveable { mutableStateOf(true) }
  val scrolls = remember {
    object : NestedScrollConnection {
      override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (consumed.y + available.y > 1f) searchShown = true else if (consumed.y < -1f) searchShown = false
        return Offset.Zero
      }
    }
  }
  Column(Modifier.fillMaxSize().nestedScroll(scrolls)) {
  AnimatedVisibility(searchShown || query.isNotEmpty()) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
      SearchSortRow("Search name or phone", query, { query = it }, true, rows.isNotEmpty(), byTime, setByTime)
    }
  }
  Box(Modifier.weight(1f)) {
  Page(index = if (byTime) emptyList() else rows.mapIndexed { i, it -> indexLetter(it.name) to i }) {
    items(rows, key = { it.id }) { s ->
      val e = today[s.id]
      val left = if (e == null) 0L else pending(e.due, e.received)
      LinkRow(s.name,
        if (e == null) listOf(s.person, s.phone).filter { it.isNotBlank() }.joinToString(" · ")
        else "Rent ${rupees(e.netBaseRent)}${freightNote(e.netFreight)} · Coolie ${rupees(e.netCoolie)}${oldNote(e.oldRent, e.oldCoolie)}${walletNote(if (left > 0) e.walletAmount else 0L)}${lessNote(e.less)}" +
          if (e.chargeMoney > 0) " · Received ${rupees(e.chargeMoney)}${gpayNote(e.chargeGpay)}" else "",
        amount = if (e == null) "" else if (left > 0) rupees(left) else "✓",
        amountColor = if (left > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
        leading = { Badge(s.name) }, phone = s.phone,
        onLongClick = if (e != null && e.received > 0) ({ deleting = e }) else null) { query = ""; ui.go("entry:${s.id}@${ui.date}") }
    }
    if (rows.isEmpty() && (text.isEmpty() || workers.isEmpty())) {
      item { Text(if (text.isEmpty()) "No shops added on ${ui.day(ui.date)}." else "No shop matches.") }
      item { BigButton("Add new shop") { ui.newShop(text) } }
    }
    if (workers.isNotEmpty()) {
      item { Heading("Workers") }
      items(workers, key = { "worker|${it.id}" }) { w ->
        val amount = taken[w.id] ?: 0L
        LinkRow(w.name, if (amount > 0) "Taken from cash" else "Tap to enter amount",
          amount = if (amount > 0) rupees(amount) else "", leading = { Badge(w.name) }) { query = ""; paying = w }
      }
    }
  }
  }
  }
}

/** Every shop ever added. */
@Composable fun MasterScreen(ui: Ui) {
  var query by rememberSaveable { mutableStateOf("") }
  val (active, inactive) = ui.shops.filter { it.name.contains(query, true) || it.phone.contains(query) }.partition { it.active }
  val owed = ui.all.groupBy { it.shopId }.mapValues { totals(it.value).pending }
  @Composable fun row(s: Shop) {
    val o = owed[s.id] ?: 0L
    LinkRow(s.name, listOf(s.person, s.phone).filter { it.isNotBlank() }.joinToString(" · "),
      amount = if (o > 0) rupees(o) else "", amountColor = MaterialTheme.colorScheme.tertiary,
      leading = { Badge(s.name) }, phone = s.phone) { ui.go("shop:${s.id}") }
  }
  // the search box sits outside the list, so it stays on top however far down one is
  Column(Modifier.fillMaxSize()) {
  Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { SearchField("Search name or phone", query) { query = it } }
  Box(Modifier.weight(1f)) {
  Page(index = active.mapIndexed { i, it -> indexLetter(it.name) to i } +
    inactive.mapIndexed { i, it -> indexLetter(it.name) to 1 + active.size + i }) {
    if (ui.shops.isEmpty()) item { Text("No shops yet. Tap New shop.") }
    items(active, key = { it.id }) { row(it) }
    if (inactive.isNotEmpty()) {
      item { Heading("Inactive") }
      items(inactive, key = { it.id }) { row(it) }
    }
  }
  }
  }
}

@Composable fun ShopScreen(ui: Ui, id: Long) {
  val s = ui.shop(id) ?: return
  // set list and worker entries are part of the month too
  val past = ui.everything.filter { it.shopId == id }
  var monthText by rememberSaveable { mutableStateOf(ui.date.take(7)) }
  val month = YearMonth.parse(monthText)
  val days = shopDays(past).filter { it.month == monthText }
  fun short(d: String) = java.time.LocalDate.parse(d).format(DateTimeFormatter.ofPattern("d MMM", ui.locale))
  Page {
    item { ShopHeader(ui, s) }
    item {
      Stepper(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ui.locale)), "", "Previous month", "Next month",
        { monthText = month.minusMonths(1).toString() }, { monthText = month.plusMonths(1).toString() })
    }
    if (days.isEmpty()) item { Text("Nothing in this month.", Modifier.fillMaxWidth().padding(16.dp), textAlign = TextAlign.Center) }
    else item {
      // one card for the whole month, a line between the days
      Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
          MonthRow("Date", "Coolie", "Rent", "Status",
            Modifier.background(MaterialTheme.colorScheme.primaryContainer).heightIn(min = 48.dp).padding(vertical = 8.dp),
            strong = true, color = MaterialTheme.colorScheme.onPrimaryContainer,
            stateColor = MaterialTheme.colorScheme.onPrimaryContainer)
          days.forEachIndexed { i, d ->
            val e = d.entry
            // paid (with its settlement days), still pending, and what sits in the set list or with a worker
            val closed = d.settledOn.joinToString("\n") { "Paid ${short(it)}" }
            val open = d.pending - d.aside.values.sum()
            val asideOnly = closed.isEmpty() && open == 0L && d.aside.size == 1
            val lines = listOf(closed, if (open > 0) "Pending ${rupees(open)}" else "") +
              d.aside.map { (worker, amount) ->
                val who = if (worker == 0L) "Set list" else ui.workers.firstOrNull { it.id == worker }?.name ?: "Worker"
                if (asideOnly) who else "$who ${rupees(amount)}"
              }
            val state = lines.filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { "Paid" }
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MonthRow(if (d.date.isEmpty()) "Earlier" else short(d.date), rupees(d.coolie),
              rupees(d.rent - d.freight) + if (d.freight > 0) "\n+${rupees(d.freight)} freight" else "", state,
              Modifier.clickable {
                if (e.workerId > 0) ui.go("assigned:${e.workerId}") else if (e.inSet) ui.openDay(setDay(e), "set")
                else if (e.page > 0) ui.openDay(e.bookDay, "settled") else ui.go("${entryPage(e)}:$id@${e.date}")
              }
                .heightIn(min = 52.dp).padding(vertical = 8.dp),
              stateColor = if (d.pending > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary)
          }
        }
      }
    }
  }
}

/** The shop's name and details in the middle, with what can be done for it right under them. */
@Composable private fun ShopHeader(ui: Ui, s: Shop) {
  val context = LocalContext.current
  val c = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(72.dp).clip(CircleShape).background(BrandSweep), Alignment.Center) {
      Text(s.name.take(initialLength(s.name)).uppercase(), color = Color.White,
        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
    Text(s.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    listOf(listOf(s.person, s.phone).filter { it.isNotBlank() }.joinToString(" · "), s.address).filter { it.isNotBlank() }
      .forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center) }
    if (!s.active) Text("Inactive: not offered when adding shops to a day", color = c.tertiary, textAlign = TextAlign.Center)
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
      @Composable fun action(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) =
        Column(Modifier.widthIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = label, onClick = onClick)
          .padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Box(Modifier.size(52.dp).clip(CircleShape).background(c.primaryContainer), Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp), tint = c.onPrimaryContainer)
          }
          Text(label, style = MaterialTheme.typography.labelMedium)
        }
      if (s.phone.isNotBlank()) action("Call", Icons.Filled.Phone) { open(context, Intent.ACTION_DIAL, "tel:${s.phone}") }
      if (s.location.isNotBlank()) action("Map", Icons.Filled.Place) { open(context, Intent.ACTION_VIEW, "geo:0,0?q=" + Uri.encode(s.location)) }
      action("Edit", Icons.Filled.Edit) { ui.go("edit:${s.id}") }
    }
  }
}

/** One line of a shop's month: the day, its coolie and rent, and when it was settled. */
@Composable private fun MonthRow(date: String, coolie: String, rent: String, state: String, modifier: Modifier = Modifier,
                                 strong: Boolean = false, color: Color = Color.Unspecified, stateColor: Color = Color.Unspecified) {
  val style = MaterialTheme.typography.bodyMedium
  val weight = if (strong) FontWeight.Bold else FontWeight.Normal
  Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    @Composable fun cell(text: String, width: Float, tint: Color = color) =
      Text(text, Modifier.weight(width), style = style, fontWeight = weight, color = tint, textAlign = TextAlign.Center)
    cell(date, 1f)
    cell(coolie, 0.9f)
    cell(rent, 0.9f)
    cell(state, 1.4f, stateColor)
  }
}

@Composable fun ShopFormScreen(ui: Ui, id: Long, addToDay: Boolean, startName: String = "", onAdded: (Long) -> Unit = {}) {
  val old = ui.shop(id) ?: Shop(name = "", created = ui.date)
  var name by rememberSaveable { mutableStateOf(old.name.ifEmpty { startName }) }
  var person by rememberSaveable { mutableStateOf(old.person) }
  var phone by rememberSaveable { mutableStateOf(old.phone) }
  var address by rememberSaveable { mutableStateOf(old.address) }
  var location by rememberSaveable { mutableStateOf(old.location) }
  var active by rememberSaveable { mutableStateOf(old.active) }
  val duplicate = ui.shops.any { it.id != id && it.name.equals(name.trim(), true) }
  val phoneOk = phone.isEmpty() || phone.matches(Regex("\\+?\\d{10,13}"))
  @Composable fun field(label: String, v: String, error: String?, set: (String) -> Unit) =
    OutlinedTextField(v, set, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
      keyboardOptions = WordCaps,
      isError = error != null, supportingText = error?.let { { Text(it) } })
  val context = LocalContext.current
  // the phone's own contact list; it shares only the number picked, so no permission is asked
  val contacts = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    val uri = result.data?.data ?: return@rememberLauncherForActivityResult
    runCatching {
      context.contentResolver.query(uri, arrayOf(ContactPhone.NUMBER, ContactPhone.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) {
          phone = cleanPhone(it.getString(0).orEmpty())
          if (person.isBlank()) person = it.getString(1).orEmpty()
        }
      }
    }.onFailure { Toast.makeText(context, "Could not read the contact", Toast.LENGTH_SHORT).show() }
  }
  fun pickContact() {
    runCatching { contacts.launch(Intent(Intent.ACTION_PICK, ContactPhone.CONTENT_URI)) }
      .onFailure { Toast.makeText(context, "No contacts app found", Toast.LENGTH_SHORT).show() }
  }
  Page(bottom = {
    BigButton("Save", enabled = name.isNotBlank() && !duplicate && phoneOk) {
      val v = old.copy(name = name.trim(), person = person, phone = phone, address = address, location = location,
        active = active, updated = ui.date)
      ui.scope.launch {
        if (v.id != 0L) ui.store.editShop(v) else {
          val newId = ui.store.addShop(v)
          if (addToDay && newId > 0) ui.store.save(Entry(ui.date, newId))
          if (newId > 0) onAdded(newId)
        }
      }
      ui.back()
    }
  }) {
    item { field("Name (required)", name, if (duplicate) "Shop already exists" else null) { name = it } }
    item { field("Contact person", person, null) { person = it } }
    item {
      OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Phone") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), isError = !phoneOk,
        supportingText = if (phoneOk) null else ({ Text("10 to 13 digits") }),
        trailingIcon = { IconButton({ pickContact() }) { Icon(Icons.Filled.Person, "Choose from contacts", tint = MaterialTheme.colorScheme.primary) } })
    }
    item { field("Address", address, null) { address = it } }
    item { field("Location: lat,long", location, null) { location = it } }
    if (id != 0L) item {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Shop is active", Modifier.weight(1f))
        Switch(active, { active = it })
      }
    }
  }
}

/** The day's balance, then everything else as tiles in two columns. */
@Composable fun AccountsScreen(ui: Ui) = Page {
  item { TotalsBlock(ui, totals(ui.dayAll).copy(advance = ui.taken(ui.date)), "${ui.day(ui.date)} · balance") }
  item { Heading("Daily") }
  item { Tiles(Tile("Collection list", "Rent and coolie, with totals") { ui.go("collection") },
    Tile("Settlements", "Closed accounts, by day") { ui.go("settled") }) }
  item { Heading("Reports") }
  item { Tiles(Tile("Monthly report", "Totals, unpaid, share") { ui.go("reports") },
    Tile("Earnings", "Extra money, by day") { ui.go("wallet") }) }
  item { Heading("Manage") }
  item { Tiles(Tile("All shops", "Add or edit shops") { ui.go("master") },
    Tile("Employees", "Workers and money taken") { ui.go("workers") }) }
  item { Tiles(Tile("Set list", "Shops set aside") { ui.go("set") },
    Tile("Worker list", "Rent and coolie by worker") { ui.go("assigned") }) }
  item { Tiles(Tile("Settings", "Theme, backup, update") { ui.go("settings") }, null) }
}

private class Tile(val title: String, val detail: String, val open: () -> Unit)

/** Two tiles of equal height side by side. */
@Composable private fun Tiles(left: Tile, right: Tile?) =
  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOfNotNull(left, right).forEach {
      Panel(Modifier.weight(1f).fillMaxHeight().heightIn(min = 80.dp), it.open) {
        Text(it.title, style = MaterialTheme.typography.titleMedium)
        Text(it.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    if (right == null) Spacer(Modifier.weight(1f))
  }

@Composable fun WalletScreen(ui: Ui) = Page {
  // by the day the money came in, the same day its settlement is under
  val days = ui.all.filter { it.paidWallet > 0 }.groupBy { it.bookDay }.toSortedMap(reverseOrder())
  val today = totals(days[ui.date].orEmpty())
  item {
    Panel {
      Text("Earnings on ${ui.day(ui.date)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(rupees(today.earned), style = MaterialTheme.typography.displaySmall)
      Text("GPay ${rupees(today.earnedGpay)}", style = MaterialTheme.typography.titleMedium)
      Text("Cash ${rupees(today.earnedCash)}", style = MaterialTheme.typography.titleMedium)
    }
  }
  if (days.isEmpty()) item { Text("No extra money received yet.") }
  days.forEach { (day, list) ->
    item { Heading("${ui.day(day)}  ·  ${rupees(list.sumOf { it.paidWallet })}") }
    // shops not settled yet first, then the newest settlement
    list.groupBy { it.page }.entries.sortedBy { if (it.key == 0) Int.MIN_VALUE else -it.key }.forEach { (page, shops) ->
      item {
        Panel {
          Text("${if (page == 0) "Not settled" else "Settlement $page"}  ·  ${rupees(shops.sumOf { it.paidWallet })}",
            style = MaterialTheme.typography.titleMedium)
          @Composable fun part(label: String, amount: (Entry) -> Long) {
            val paid = shops.filter { amount(it) > 0 }.sortedBy { ui.shop(it.shopId)?.name?.lowercase() }
            Row(Modifier.padding(top = 8.dp)) {
              Text(label, Modifier.weight(1f), fontWeight = FontWeight.Bold)
              Text(rupees(paid.sumOf(amount)), fontWeight = FontWeight.Bold)
            }
            paid.forEach {
              Row(Modifier.padding(vertical = 4.dp)) {
                Text(ui.shop(it.shopId)?.name ?: "", Modifier.weight(1f))
                Text(rupees(amount(it)))
              }
            }
          }
          part("GPay") { it.paidWalletGpay }
          part("Cash") { it.paidWallet - it.paidWalletGpay }
        }
      }
    }
  }
}

@Composable fun ReportScreen(ui: Ui) {
  var monthText by rememberSaveable { mutableStateOf(ui.date.take(7)) }
  val month = YearMonth.parse(monthText)
  val title = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ui.locale))
  val list = ui.all.filter { it.date.startsWith(monthText) }
  val x = totals(list).copy(advance = ui.advances.filter { it.date.startsWith(monthText) }.sumOf { it.amount })
  val unpaid = list.groupBy { it.shopId }.mapValues { totals(it.value).pending }.filterValues { it > 0 }
    .entries.sortedByDescending { it.value }
  val context = LocalContext.current
  Page(bottom = {
    BigButton("Share report", enabled = list.isNotEmpty() || x.advance > 0) {
      share(context, "NewMAT $title\nDue ₹${x.due}\nReceived ₹${x.collected}\nCash ₹${x.cash}\nGPay ₹${x.gpayCollected}\n" +
        (if (x.advance > 0) "Workers ₹${x.advance} (taken from cash)\n" else "") +
        (if (x.freight > 0) "Freight ₹${x.freight}\n" else "") +
        "${if (x.old > 0) "Old ₹${x.old}\n" else ""}Less ₹${x.less}\nPending ₹${x.pending}\n" +
        unpaid.joinToString("\n") { "${ui.shop(it.key)?.name}: ₹${it.value}" })
    }
  }) {
    item {
      Stepper(title, "", "Previous month", "Next month",
        { monthText = month.minusMonths(1).toString() }, { monthText = month.plusMonths(1).toString() })
    }
    item { TotalsBlock(ui, x, "Balance this month") }
    item { Heading("Unpaid shops") }
    if (unpaid.isEmpty()) item { Text("None") }
    items(unpaid, key = { it.key }) {
      LinkRow(ui.shop(it.key)?.name ?: "", amount = rupees(it.value), amountColor = MaterialTheme.colorScheme.tertiary,
        phone = ui.shop(it.key)?.phone.orEmpty()) { ui.go("shop:${it.key}") }
    }
  }
}

@Composable fun HistoryScreen(ui: Ui) {
  val logs by remember { ui.store.logs() }.collectAsState(emptyList())
  var query by rememberSaveable { mutableStateOf("") }
  Page {
    item { SearchField("Search shop", query) { query = it } }
    fun who(id: Long) = if (id < 0) ui.workers.firstOrNull { it.id == -id }?.name else ui.shop(id)?.name
    items(logs.filter { who(it.shopId)?.contains(query, true) == true }, key = { it.id }) {
      val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.time))
      Panel {
        Text(who(it.shopId) ?: "", style = MaterialTheme.typography.titleMedium)
        Text("${it.date} · $time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(it.text, style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}

@Composable fun SettingsScreen(ui: Ui, dark: Boolean, onTheme: () -> Unit) {
  var backup by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val (autoOn, askAccess) = storageAccess()
  Page {
    item {
      Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text("Dark theme", Modifier.weight(1f))
          Switch(dark, { onTheme() })
        }
      }
    }
    item { Heading("App icon") }
    item { IconPicker() }
    item { Heading("Data") }
    item {
      LinkRow("Auto backup", if (!autoOn) "Off · tap to allow file access"
        else if (AutoBackup.failed) "Could not save · tap to try again"
        else "On · NewMAT folder ${AutoBackup.saved}") {
        if (autoOn) ui.scope.launch { AutoBackup.save(context.applicationContext, ui.store) } else askAccess()
      }
    }
    item { LinkRow("Back up or restore", "Save all data to a file") { backup = true } }
    item { LinkRow("Change history", "Every save and delete") { ui.go("history") } }
    item { Heading("App update") }
    item {
      LinkRow("Check for update", "Version ${Updater.installed(context)}" +
        if (Updater.status.isNotBlank() && Updater.release == null) " · ${Updater.status}" else "") {
        ui.scope.launch { Updater.check(context.applicationContext, manual = true) }
      }
    }
    if (Updater.release != null) item { UpdateCard(context, ui.scope) }
    item { Heading("Help") }
    item { LinkRow("How to use") { ui.go("help") } }
  }
  if (backup) BackupDialog(ui.store) { backup = false }
}

@Composable fun HelpScreen(ui: Ui) = Page {
  val steps = listOf(
    "Add your shops once in Shops.",
    "Each day, tap a shop in Shops and enter rent and coolie.",
    "Tap a shop, type the amount received, and save.",
    "Choose Cash or GPay under the amount. One payment can use both.",
    "Tap the Earnings box to add an amount to collect. Extra money also goes to Earnings.",
    "Enter money owed from earlier weeks under Old, with a short description.",
    "Hold a shop and choose Move to tomorrow. Until it is paid it moves on every day by itself, under Old. Once paid, it goes to that day's Paid list and settlement.",
    "On Paid, tap Settlement to close the money collected; any balance stays in To collect. Type the cash you hand over; it must be within ₹100 of the cash. After an undo, Settlement takes the earlier amount without asking, less anything you removed. A day you leave unsettled is settled by itself the next day, with the cash it has. See them under Accounts.",
    "To give a shop to a worker, hold it on To collect and choose Move to worker, or mark several and tap Worker. See them in Accounts, Worker list.",
    "Add your workers in Accounts, Employees. In Shops, search a worker's name and enter what they took. It comes out of the cash.",
    "Allow file access once. A backup is then saved in the NewMAT folder on every change and every time you leave the app.")
  items(steps.size) { i -> Panel { Text("${i + 1}. ${steps[i]}") } }
}
