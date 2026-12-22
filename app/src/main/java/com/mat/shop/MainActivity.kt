package com.mat.shop

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.view.WindowCompat
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val prefs = getSharedPreferences("ui", MODE_PRIVATE)
    val store = Db.get(this).store()
    setContent {
      var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
      var tamil by remember { mutableStateOf(prefs.getBoolean("ta", false)) }
      val wave = remember { Animatable(0f) }
      val fade = remember { Animatable(1f) }
      var waveColor by remember { mutableStateOf(Color.White) }
      val scope = rememberCoroutineScope()
      SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
          isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
        }
      }
      val colors = if (dark) darkColorScheme(primary = Color(0xFFFF9A3D))
        else lightColorScheme(primary = Color(0xFF7B1FA2), background = Color.White)
      MaterialTheme(colors) {
        Box(Modifier.fillMaxSize()) {
          Surface(Modifier.fillMaxSize()) {
            App(store, dark, tamil,
              onTheme = { if (!wave.isRunning && !fade.isRunning) scope.launch {
                waveColor = if (dark) Color.White else Color(0xFF141218)
                wave.animateTo(1f, tween(450))
                dark = !dark; prefs.edit().putBoolean("dark", dark).apply()
                fade.animateTo(0f, tween(250))
                wave.snapTo(0f); fade.snapTo(1f)
              } },
              onLang = { tamil = !tamil; prefs.edit().putBoolean("ta", tamil).apply() })
          }
          // wave grows from the top-right corner in the next theme's colour
          Canvas(Modifier.fillMaxSize()) {
            if (wave.value > 0f) drawCircle(waveColor, wave.value * size.maxDimension * 1.6f, Offset(size.width, 0f), alpha = fade.value)
          }
        }
      }
    }
  }
}

@Composable fun App(store: Store, dark: Boolean, tamil: Boolean, onTheme: () -> Unit, onLang: () -> Unit) {
  fun t(en: String, ta: String) = if (tamil) ta else en
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  val shops by remember { store.shops() }.collectAsState(emptyList())
  val entries by remember(date) { store.entries(date) }.collectAsState(emptyList())
  val logs by remember { store.logs() }.collectAsState(emptyList())
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var query by rememberSaveable { mutableStateOf("") }
  var onlyPending by rememberSaveable { mutableStateOf(false) }
  var editing by remember { mutableStateOf<Entry?>(null) }
  var shopForm by remember { mutableStateOf<Shop?>(null) }
  var picking by remember { mutableStateOf(false) }
  var quick by remember { mutableStateOf<Pair<Entry, Boolean>?>(null) } // true = rent

  val all by remember { store.everyEntry() }.collectAsState(emptyList())
  var filter by rememberSaveable { mutableIntStateOf(0) }
  var backup by remember { mutableStateOf(false) }
  val names = shops.associateBy { it.id }
  fun sum(f: (Entry) -> Long) = entries.sumOf(f)
  fun match(id: Long) = names[id]?.name?.contains(query, true) == true
  fun keep(e: Entry) = when (filter) {
    1 -> e.rent > 0
    2 -> e.coolie > 0
    3, 4, 5 -> status(total(e.rent, e.coolie), e.received) == filter - 3
    6 -> extra(total(e.rent, e.coolie), e.received) > 0
    else -> true
  }
  val rows = entries.filter { match(it.shopId) && (tab != 0 || keep(it)) }.sortedBy { status(total(it.rent, it.coolie), it.received) }
  val (paid, due) = rows.partition { status(total(it.rent, it.coolie), it.received) == 2 }

  @Composable fun row(e: Entry) {
    val tot = total(e.rent, e.coolie)
    val s = status(tot, e.received)
    Card(Modifier.fillMaxWidth().clickable { editing = e }) {
      Column(Modifier.padding(12.dp)) {
        Text((if (s == 2) "✓ " else "") + (names[e.shopId]?.name ?: ""), style = MaterialTheme.typography.titleMedium)
        Row {
          TextButton({ quick = e to true }) { Text("${t("Rent", "வாடகை")} ₹${e.rent} 🧮") }
          TextButton({ quick = e to false }) { Text("${t("Coolie", "கூலி")} ₹${e.coolie} 🧮") }
        }
        Text("${t("Total", "மொத்தம்")} ₹$tot" + if (s == 2 && tot < e.received) "  •  ${t("Wallet", "வாலட்")} ₹${extra(tot, e.received)}" else "")
        Text("${t("Received", "பெற்றது")} ₹${e.received}  •  " +
          listOf(t("Pending", "நிலுவை"), t("Partly Paid", "பகுதி"), t("Paid", "செலுத்தியது"))[s] +
          if (s < 2) " ₹${pending(tot, e.received)}" else "")
      }
    }
  }
  fun LazyListScope.section(title: String, list: List<Entry>) {
    item { Text("$title (${list.size})", style = MaterialTheme.typography.titleLarge) }
    items(list, key = { "$title${it.shopId}" }) { row(it) }
  }

  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      TextButton({
        val d = LocalDate.parse(date)
        DatePickerDialog(context, { _, y, m, day -> date = LocalDate.of(y, m + 1, day).toString() },
          d.year, d.monthValue - 1, d.dayOfMonth).show()
      }) { Text("📅 $date") }
      Spacer(Modifier.weight(1f))
      TextButton({ backup = true }) { Text("💾") }
      TextButton(onLang) { Text(if (tamil) "EN" else "த") }
      TextButton(onTheme) { Text(if (dark) "☀️" else "🌙") }
    }
    TabRow(tab) {
      listOf(t("Daily", "தினசரி"), t("Shops", "கடைகள்"), t("Wallet", "வாலட்"), t("Calendar", "நாட்காட்டி")).forEachIndexed { i, n ->
        Tab(tab == i, { tab = i }, text = { Text(n) })
      }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
      label = { Text(t("Search shop", "கடை தேடு")) })
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(vertical = 8.dp)) {
      when (tab) {
        0 -> {
          item {
            Text("${t("Rent", "வாடகை")} ₹${sum { it.rent }}  ${t("Coolie", "கூலி")} ₹${sum { it.coolie }}  " +
              "${t("Total", "மொத்தம்")} ₹${sum { total(it.rent, it.coolie) }}\n" +
              "${t("Received", "பெற்றது")} ₹${sum { it.received }}  ${t("Wallet", "வாலட்")} ₹${sum { extra(total(it.rent, it.coolie), it.received) }}\n" +
              "${t("Total pending", "மொத்த நிலுவை")} ₹${sum { pending(total(it.rent, it.coolie), it.received) }}")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(t("All", "அனைத்தும்"), t("Rent", "வாடகை"), t("Coolie", "கூலி"), t("Pending", "நிலுவை"),
                t("Partly", "பகுதி"), t("Paid", "செலுத்தியது"), t("Has wallet", "வாலட் உள்ளவை")).forEachIndexed { i, n ->
                FilterChip(filter == i, { filter = i }, label = { Text(n) })
              }
            }
            FilterChip(onlyPending, { onlyPending = !onlyPending }, label = {
              Text("${t("To collect", "வசூலிக்க")} ₹${sum { pending(total(it.rent, it.coolie), it.received) }}")
            })
            Row {
              TextButton({ picking = true }) { Text(t("+ Add to day", "+ சேர்")) }
              TextButton({ shopForm = Shop(name = "", created = date) }) { Text(t("New shop", "புதிய கடை")) }
              TextButton({ scope.launch { store.copyDay(LocalDate.parse(date).minusDays(1).toString(), date) } }) {
                Text(t("Copy previous", "நேற்றையது"))
              }
            }
          }
          if (entries.isEmpty()) item { Text(t("No sheet yet. Tap + Add to day.", "பட்டியல் இல்லை. + சேர் அழுத்தவும்.")) }
          val newIds = shops.filter { it.created == date }.map { it.id }.toSet()
          section(t("Pending", "நிலுவை"), due.filter { it.shopId !in newIds })
          if (!onlyPending) section(t("Received", "பெற்றவை"), paid.filter { it.shopId !in newIds })
          section(t("New shops - Pending", "புதிய கடைகள் - நிலுவை"), due.filter { it.shopId in newIds })
          if (!onlyPending) section(t("New shops - Received", "புதிய கடைகள் - பெற்றவை"), paid.filter { it.shopId in newIds })
          // added today but not yet on this sheet
          if (filter == 0) items(shops.filter { s -> s.id in newIds && s.active && match(s.id) && entries.none { it.shopId == s.id } }) { s ->
            TextButton({ editing = Entry(date, s.id) }) { Text("+ ${s.name}") }
          }
        }
        1 -> {
          item { Button({ shopForm = Shop(name = "", created = date) }) { Text(t("Add shop", "கடை சேர்")) } }
          items(shops.filter { match(it.id) }) { s ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
              Text(s.name + if (s.active) "" else " (${t("inactive", "செயலற்றது")})", style = MaterialTheme.typography.titleMedium)
              Text(listOf(s.person, s.phone, s.address).filter { it.isNotBlank() }.joinToString("\n"))
              Row {
                TextButton({ shopForm = s }) { Text(t("Edit", "திருத்து")) }
                TextButton({ scope.launch { store.editShop(s.copy(active = !s.active, updated = date)) } }) {
                  Text(if (s.active) t("Deactivate", "நிறுத்து") else t("Activate", "இயக்கு"))
                }
                if (s.location.isNotBlank()) TextButton({
                  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(s.location)))) }
                }) { Text(t("Map", "வரைபடம்")) }
              }
            } }
          }
        }
        3 -> item { MonthCalendar(date, all) { date = it; filter = 0; tab = 0 } }
        else -> {
          item { Text("${t("Wallet for this day", "இன்றைய வாலட்")}: ₹${sum { extra(total(it.rent, it.coolie), it.received) }}",
            style = MaterialTheme.typography.titleLarge) }
          items(rows.filter { extra(total(it.rent, it.coolie), it.received) > 0 }) {
            Text("${names[it.shopId]?.name}: ₹${extra(total(it.rent, it.coolie), it.received)}")
          }
          item { Text(t("Wallet history (all days)", "வாலட் வரலாறு (அனைத்து நாட்கள்)"), style = MaterialTheme.typography.titleLarge) }
          val past = all.filter { match(it.shopId) && extra(total(it.rent, it.coolie), it.received) > 0 }
            .groupBy { it.date }.toSortedMap(reverseOrder())
          past.forEach { (day, list) ->
            item { Text("$day  •  ₹${list.sumOf { extra(total(it.rent, it.coolie), it.received) }}", style = MaterialTheme.typography.titleMedium) }
            items(list) { Text("${names[it.shopId]?.name}: ₹${extra(total(it.rent, it.coolie), it.received)}") }
          }
          item { Text(t("All changes", "அனைத்து மாற்றங்கள்"), style = MaterialTheme.typography.titleLarge) }
          items(logs.filter { match(it.shopId) }) {
            val time = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.time))
            Text("${it.date} • ${names[it.shopId]?.name} • $time\n${it.text}")
          }
        }
      }
    }
  }

  if (backup) BackupDialog(store, ::t) { backup = false }
  if (picking) {
    val chosen = remember { mutableStateMapOf<Long, Pair<String, String>>() }
    val open = shops.filter { s -> s.active && entries.none { it.shopId == s.id } }
    var find by remember { mutableStateOf("") }
    AlertDialog({ picking = false }, title = { Text(t("Select shops", "கடைகளைத் தேர்வுசெய்")) },
      text = { Column {
        OutlinedTextField(find, { find = it }, label = { Text(t("Search", "தேடு")) })
        LazyColumn(Modifier.heightIn(max = 350.dp)) {
          items(open.filter { it.name.contains(find, true) }) { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(s.id in chosen, { if (it) chosen[s.id] = "" to "" else chosen.remove(s.id) })
              Text(s.name)
            }
            chosen[s.id]?.let { (r, c) ->
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountField(t("Rent", "வாடகை"), r, Modifier.weight(1f)) { chosen[s.id] = it to c }
                AmountField(t("Coolie", "கூலி"), c, Modifier.weight(1f)) { chosen[s.id] = r to it }
              }
            }
          }
        }
      } },
      confirmButton = { TextButton({
        val picked = chosen.toMap()
        scope.launch { picked.forEach { (id, a) ->
          store.save(Entry(date, id, rent = calc(a.first)!!, coolie = calc(a.second)!!, rentExpr = a.first, coolieExpr = a.second))
        } }
        picking = false
      }, enabled = chosen.values.all { calc(it.first) != null && calc(it.second) != null }) { Text(t("Add", "சேர்")) } })
  }
  quick?.let { (e, isRent) ->
    CalcDialog(if (isRent) t("Rent", "வாடகை") else t("Coolie", "கூலி"),
      if (isRent) e.rentExpr.ifEmpty { e.rent.toString() } else e.coolieExpr.ifEmpty { e.coolie.toString() },
      ::t, { quick = null }) { x ->
      val n = calc(x)!!
      scope.launch { store.save(if (isRent) e.copy(rent = n, rentExpr = x) else e.copy(coolie = n, coolieExpr = x)) }
      quick = null
    }
  }
  editing?.let { e ->
    EntryDialog(e, names[e.shopId]?.name ?: "", ::t, onClose = { editing = null },
      onSave = { scope.launch { store.save(it) }; editing = null },
      onDelete = { scope.launch { store.delete(e) }; editing = null })
  }
  shopForm?.let { old ->
    var s by remember(old) { mutableStateOf(old) }
    val duplicate = shops.any { it.id != s.id && it.name.equals(s.name.trim(), true) }
    val valid = s.name.isNotBlank() && !duplicate && (s.phone.isEmpty() || s.phone.matches(Regex("\\+?\\d{10,13}")))
    @Composable fun field(label: String, v: String, set: (String) -> Unit) =
      OutlinedTextField(v, set, label = { Text(label) }, singleLine = true)
    AlertDialog({ shopForm = null }, title = { Text(t("Shop", "கடை")) },
      text = { LazyColumn {
        item {
          field(t("Name", "பெயர்"), s.name) { s = s.copy(name = it) }
          if (duplicate) Text(t("Shop already exists", "கடை ஏற்கனவே உள்ளது"))
          field(t("Contact person", "தொடர்பு நபர்"), s.person) { s = s.copy(person = it) }
          field(t("Phone", "தொலைபேசி"), s.phone) { s = s.copy(phone = it) }
          field(t("Address", "முகவரி"), s.address) { s = s.copy(address = it) }
          field(t("Location: lat,long", "இடம்: lat,long"), s.location) { s = s.copy(location = it) }
        }
      } },
      confirmButton = { TextButton({
        val v = s.copy(name = s.name.trim(), updated = date)
        val addToSheet = tab == 0
        scope.launch {
          if (v.id != 0L) store.editShop(v) else {
            val id = store.addShop(v)
            if (addToSheet && id > 0) store.save(Entry(date, id))
          }
        }
        shopForm = null
      }, enabled = valid) { Text(t("Save", "சேமி")) } })
  }
}

@Composable fun EntryDialog(e: Entry, name: String, t: (String, String) -> String,
                            onClose: () -> Unit, onSave: (Entry) -> Unit, onDelete: () -> Unit) {
  fun start(expr: String, v: Long) = expr.ifEmpty { if (v == 0L) "" else v.toString() }
  val f = remember { mutableStateListOf(start(e.rentExpr, e.rent), start(e.coolieExpr, e.coolie), start(e.receivedExpr, e.received)) }
  var calcFor by remember { mutableStateOf<Int?>(null) }
  var finalText by remember { mutableStateOf<String?>(null) }
  var confirm by remember { mutableStateOf(false) }
  val v = f.map { calc(it) }
  val rent = v[0]; val coolie = v[1]; val got = v[2]
  val finalOk = finalText.let { it == null || (rent != null && (it.toLongOrNull() ?: -1) >= rent) }
  val labels = listOf(t("Rent", "வாடகை"), t("Coolie", "கூலி"), t("Received", "பெற்றது"))

  AlertDialog(onClose, title = { Text(name) },
    text = { LazyColumn { item {
      val sum = if (rent != null && coolie != null) rent + coolie else null
      if (sum != null && got != null) {
        Text("${t("Need to collect", "வசூலிக்க வேண்டியது")}: ₹${pending(sum, got)}", style = MaterialTheme.typography.headlineSmall)
        if (got > sum) Text("${t("To wallet", "வாலட்டுக்கு")}: ₹${extra(sum, got)}", color = MaterialTheme.colorScheme.primary)
      }
      // Changing the final total puts the remainder into coolie
      OutlinedTextField(finalText ?: sum?.toString() ?: "",
        { new ->
          val digits = new.filter { it.isDigit() }.take(9)
          finalText = digits
          val n = digits.toLongOrNull()
          if (n != null && rent != null && n >= rent) f[1] = "${n - rent}"
        }, label = { Text(t("Final total", "இறுதி மொத்தம்")) }, isError = !finalOk,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
      labels.forEachIndexed { i, label ->
        OutlinedTextField(f[i], { f[i] = it; finalText = null }, label = { Text(label) }, placeholder = { Text("0") },
          isError = v[i] == null, supportingText = { Text("= ₹${v[i] ?: "?"}") }, singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          trailingIcon = { TextButton({ calcFor = i }) { Text("🧮") } })
      }
      TextButton({ confirm = true }) { Text(t("Delete entry", "நீக்கு")) }
    } } },
    confirmButton = { TextButton({
      onSave(e.copy(rent = rent!!, coolie = coolie!!, received = got!!,
        rentExpr = f[0], coolieExpr = f[1], receivedExpr = f[2]))
    }, enabled = v.none { it == null } && finalOk) { Text(t("Save", "சேமி")) } },
    dismissButton = { TextButton(onClose) { Text(t("Cancel", "ரத்து")) } })

  calcFor?.let { i ->
    CalcDialog(labels[i], f[i], t, { calcFor = null }) { f[i] = it; finalText = null; calcFor = null }
  }
  if (confirm) AlertDialog({ confirm = false }, title = { Text(t("Delete this entry?", "நீக்கவா?")) },
    confirmButton = { TextButton(onDelete) { Text(t("Delete", "நீக்கு")) } },
    dismissButton = { TextButton({ confirm = false }) { Text(t("Cancel", "ரத்து")) } })
}

@Composable fun AmountField(label: String, v: String, m: Modifier, set: (String) -> Unit) =
  OutlinedTextField(v, set, m, label = { Text(label) }, placeholder = { Text("0") }, singleLine = true,
    isError = calc(v) == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))

@Composable fun CalcDialog(title: String, initial: String, t: (String, String) -> String,
                           onClose: () -> Unit, onDone: (String) -> Unit) {
  var x by remember { mutableStateOf(if (initial == "0") "" else initial) }
  AlertDialog(onClose, title = { Text(title) },
    text = { Column {
      Text("${x.ifEmpty { "0" }} = ${calc(x) ?: "?"}", style = MaterialTheme.typography.headlineSmall)
      listOf("789÷", "456×", "123-", "C0⌫+").forEach { line ->
        Row { line.forEach { c ->
          TextButton({ x = when (c) { 'C' -> ""; '⌫' -> x.dropLast(1); else -> x + c } }, Modifier.weight(1f)) {
            Text("$c", style = MaterialTheme.typography.titleLarge)
          }
        } }
      }
    } },
    confirmButton = { TextButton({ onDone(x) }, enabled = calc(x) != null) { Text(t("Add", "சேர்")) } },
    dismissButton = { TextButton(onClose) { Text(t("Cancel", "ரத்து")) } })
}
