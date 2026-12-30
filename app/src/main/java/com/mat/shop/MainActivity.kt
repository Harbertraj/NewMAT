package com.mat.shop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// outlives the screen, so a backup started on leaving still finishes
private val exitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class MainActivity : ComponentActivity() {
  /** Every time the app is left, the backup file is brought up to date. */
  override fun onStop() {
    super.onStop()
    if (isChangingConfigurations) return
    val app = applicationContext
    exitScope.launch { AutoBackup.save(app, Db.get(app).store()) }
  }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    val prefs = getSharedPreferences("ui", MODE_PRIVATE)
    val store = Db.get(this).store()
    setContent {
      var dark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
      val wave = remember { Animatable(0f) }
      val fade = remember { Animatable(1f) }
      var waveColor by remember { mutableStateOf(Color.White) }
      val scope = rememberCoroutineScope()
      SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).apply {
          isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark
        }
      }
      MatTheme(dark) {
        Box(Modifier.fillMaxSize()) {
          Surface(Modifier.fillMaxSize()) {
            App(store, dark,
              onTheme = { if (!wave.isRunning && !fade.isRunning) scope.launch {
                waveColor = if (dark) Color.White else Color(0xFF141218)
                wave.animateTo(1f, tween(450))
                dark = !dark; prefs.edit().putBoolean("dark", dark).apply()
                fade.animateTo(0f, tween(250))
                wave.snapTo(0f); fade.snapTo(1f)
              } })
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

/** Everything the screens need. */
class Ui(
  val store: Store, val scope: CoroutineScope, val snack: SnackbarHostState,
  val date: String, val shops: List<Shop>,
  val entries: List<Entry>, val all: List<Entry>, // counted entries only
  val everything: List<Entry>, // counted and set list together
  val workers: List<Worker>, val advances: List<Advance>,
  val settlements: List<Settlement>,
  val newShop: (String) -> Unit, // opens the form with this name, then the amounts
  val setDate: (String) -> Unit, val go: (String) -> Unit,
  val openDay: (String, String) -> Unit, // opens a page on a day, leaving the home day alone
  val back: () -> Unit, val tab: (Int) -> Unit, val home: () -> Unit,
  val paidMany: Int, // goes up after each payment over several shops
  val marking: MutableState<Boolean>) { // shops are being marked, so their own bars replace the app's
  val locale: Locale = Locale.ENGLISH
  fun day(d: String): String = LocalDate.parse(d).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale))
  fun shop(id: Long) = shops.firstOrNull { it.id == id }
  /** The chosen day with its settlements. [entries] is only the running account. */
  val dayAll: List<Entry> get() = all.filter { it.date == date }
  /** What the workers took on a day: in one account ([page]), or in all of them. */
  fun taken(date: String, page: Int? = null) =
    advances.filter { it.date == date && (page == null || it.page == page) }.sumOf { it.amount }
  fun message(text: String, action: String? = null, onAction: suspend () -> Unit = {}) {
    scope.launch {
      snack.currentSnackbarData?.dismiss()
      if (snack.showSnackbar(text, action, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onAction()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun App(store: Store, dark: Boolean, onTheme: () -> Unit) {
  val scope = rememberCoroutineScope()
  val snack = remember { SnackbarHostState() }
  var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  // an app left open overnight moves on to the new day; a day picked by hand stays
  var today by rememberSaveable { mutableStateOf(date) }
  val focused = LocalWindowInfo.current.isWindowFocused
  LaunchedEffect(focused) {
    val now = LocalDate.now().toString()
    if (now != today) { if (date == today) date = now; today = now }
  }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var stack by rememberSaveable { mutableStateOf("") } // open pages, separated by /
  var newName by rememberSaveable { mutableStateOf("") }
  var paidMany by rememberSaveable { mutableIntStateOf(0) }
  val shops by remember { store.shops() }.collectAsState(null)
  val all by remember { store.everyEntry() }.collectAsState(null)
  val workers by remember { store.workers() }.collectAsState(null)
  val advances by remember { store.everyAdvance() }.collectAsState(null)
  val settlements by remember { store.everySettlement() }.collectAsState(null)
  val holder = rememberSaveableStateHolder()
  val marking = remember { mutableStateOf(false) }
  // the day picked on an inner page; empty = the home day
  var inner by rememberSaveable { mutableStateOf("") }
  val shown = if (stack.isEmpty() || inner.isEmpty()) date else inner
  SideEffect { if (stack.isEmpty()) inner = "" }
  val context = LocalContext.current
  LaunchedEffect(Unit) { Updater.check(context.applicationContext) }
  val (backupOn, _) = storageAccess()
  val welcomed = remember { File(context.noBackupFilesDir, "welcomed") }
  var welcome by remember { mutableStateOf(!welcomed.exists()) }

  val loadedShops = shops
  val loadedAll = all
  val loadedWorkers = workers
  val loadedAdvances = advances
  val loadedSettlements = settlements
  if (loadedShops == null || loadedAll == null || loadedWorkers == null || loadedAdvances == null || loadedSettlements == null) {
    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    return
  }
  // every change goes into today's backup file
  LaunchedEffect(loadedShops, loadedAll, loadedWorkers, loadedAdvances, loadedSettlements, backupOn) {
    if (loadedShops.isNotEmpty()) { delay(500); AutoBackup.save(context.applicationContext, store) }
  }
  // a fresh install offers the earlier backup before anything else
  LaunchedEffect(loadedShops.isEmpty()) { if (loadedShops.isNotEmpty()) { welcomed.writeText(""); welcome = false } }
  if (welcome && loadedShops.isEmpty()) {
    WelcomeScreen(store) { welcomed.writeText(""); welcome = false }
    return
  }
  val here = stack
  // only on opening and on a new day, so a past day being typed is not moved away half way
  // a day left without a settlement is settled once, when the next day begins
  LaunchedEffect(today) {
    store.carryPending(today)
    val prefs = context.getSharedPreferences("ui", android.content.Context.MODE_PRIVATE)
    store.settlePast(prefs.getString("settledUpTo", "") ?: "", today)
    prefs.edit().putString("settledUpTo", today).apply()
  }
  // forget what was typed on pages being closed, so it cannot reappear later
  fun closeAll() {
    var s = stack
    while (s.isNotEmpty()) { holder.removeState("$tab|$s"); s = s.substringBeforeLast('/', "") }
    stack = ""
  }
  val ui = Ui(store, scope, snack, shown, loadedShops,
    loadedAll.filter { it.date == shown && !it.inSet && it.page == 0 }, loadedAll.filter { !it.inSet }, loadedAll, loadedWorkers, loadedAdvances, loadedSettlements,
    newShop = { newName = it; stack = if (stack.isEmpty()) "newshop" else "$stack/newshop" },
    setDate = { if (stack.isEmpty()) date = it else inner = it },
    openDay = { day, to -> inner = day; stack = if (stack.isEmpty()) to else "$stack/$to" },
    go = { stack = if (stack.isEmpty()) it else "$stack/$it" },
    back = { if (stack == here) { holder.removeState("$tab|$stack"); stack = stack.substringBeforeLast('/', "") } }, // a double tap goes back once
    tab = { closeAll(); tab = it },
    home = { closeAll() }, paidMany = paidMany, marking = marking)
  val page = stack.substringAfterLast('/')
  val name = page.substringBefore(':')
  val arg = page.substringAfter(':', "").substringBefore('@').toLongOrNull() ?: 0L
  val pageDate = page.substringAfter('@', shown) // a payment page stays on the day it was opened for

  BackHandler(page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) ui.back() else tab = 0 }

  val tabs = listOf(
    Triple("Today", Icons.Filled.Home, 0),
    Triple("Shops", Icons.Filled.ShoppingCart, 1),
    Triple("Accounts", Icons.Filled.DateRange, 2))
  val title = when (name) {
    "" -> if (tab == 0) "NewMAT" else tabs[tab].first
    "collect", "pay", "entry" -> ui.shop(arg)?.name ?: ""
    "shop" -> "" // the page has its own centred header
    "newshop" -> "New shop"
    "paymany" -> "Pay ${page.substringAfter(':').substringBefore('@').split(',').size} shops"
    "master" -> "All shops"
    "workers" -> "Employees"
    "worker" -> ui.workers.firstOrNull { it.id == arg }?.name ?: ""
    "collection" -> "Collection list"
    "edit", "editadd" -> if (arg == 0L) "New shop" else "Edit shop"
    "set" -> "Set list"
    "assigned" -> if (arg == 0L) "Worker list" else ui.workers.firstOrNull { it.id == arg }?.name ?: ""
    "wallet" -> "Earnings"
    "settled" -> "Settlements"
    "reports" -> "Monthly report"
    "history" -> "Change history"
    "settings" -> "Settings"
    else -> "How to use"
  }

  Scaffold(
    topBar = { if (!marking.value) TopAppBar(title = { if (page.isEmpty() && tab == 0) DayTitle(ui) else Text(title, maxLines = 1) }, navigationIcon = {
      if (page.isNotEmpty()) IconButton(ui.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
    }, actions = {
      if (name in listOf("collect", "pay", "entry")) ui.shop(arg)?.let { if (it.phone.isNotBlank()) CallButton(it.phone, it.name) }
      if (page.isEmpty() && tab == 0) DueChip(ui)
    }) },
    bottomBar = { if (page.isEmpty() && !marking.value) TabBar(tabs.map { it.first to it.second }, tab) { tab = it } },
    floatingActionButton = { if ((page.isEmpty() && tab == 1) || page == "master") ExtendedFloatingActionButton(
      text = { Text("New shop") },
      icon = { Icon(Icons.Filled.Add, null) },
      onClick = { if (page == "master") ui.go("edit:0") else ui.newShop("") }) },
  ) { pad ->
    Column(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
    // under the title, and the screen moves down for it, so it never covers a button or a detail
    SnackbarHost(snack) { UndoBar(it) }
    Box(Modifier.weight(1f).fillMaxWidth()) {
      holder.SaveableStateProvider("$tab|$stack") {
        when (name) {
          "" -> when (tab) {
            0 -> TodayScreen(ui)
            1 -> ShopsScreen(ui)
            else -> AccountsScreen(ui)
          }
          // rebuilt when the stored row changes, so old typed values cannot be saved over newer ones
          "pay" -> key(ui.all.firstOrNull { it.date == pageDate && it.shopId == arg && it.page == 0 }.toString()) { PayScreen(ui, arg, pageDate) }
          "collect" -> key(ui.all.firstOrNull { it.date == pageDate && it.shopId == arg && it.page == 0 }.toString()) { CollectScreen(ui, arg, pageDate) }
          "entry" -> ChargeScreen(ui, arg, pageDate)
          "paymany" -> {
            // each mark is "shopId~date"
            val list = page.substringAfter(':').substringBefore('@').split(',').mapNotNull { mark ->
              val id = mark.substringBefore('~').toLongOrNull()
              val day = mark.substringAfter('~', pageDate)
              ui.all.firstOrNull { it.date == day && it.shopId == id && !it.inSet && it.page == 0 }
            }
            PayManyScreen(ui, list) { before, after ->
              ui.scope.launch { ui.store.saveAll(after) }
              ui.message("Payment saved for ${after.size} shops", "Undo") {
                ui.store.restore(before.filterIndexed { i, _ ->
                  ui.store.day(after[i].date).any { it.copy(paidOn = after[i].paidOn) == after[i] } })
              }
              paidMany++
              ui.back()
            }
          }
          "master" -> MasterScreen(ui)
          "workers" -> WorkersScreen(ui)
          "worker" -> WorkerScreen(ui, arg)
          "newshop" -> ShopFormScreen(ui, 0, false, newName) { ui.go("entry:$it@${ui.date}") }
          "set" -> SetScreen(ui)
          "assigned" -> if (arg == 0L) WorkerListScreen(ui) else AssignedScreen(ui, arg)
          "settled" -> SettledScreen(ui)
          "collection" -> CollectionScreen(ui)
          "shop" -> ShopScreen(ui, arg)
          "edit" -> ShopFormScreen(ui, arg, false)
          "editadd" -> ShopFormScreen(ui, arg, true)
          "wallet" -> WalletScreen(ui)
          "reports" -> ReportScreen(ui)
          "history" -> HistoryScreen(ui)
          "settings" -> SettingsScreen(ui, dark, onTheme)
          else -> HelpScreen(ui)
        }
      }
    }
    }
  }
}

/** What just happened, in one slim line, with Undo where there is something to undo. */
@Composable private fun UndoBar(data: SnackbarData) {
  val c = MaterialTheme.colorScheme
  Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = RoundedCornerShape(14.dp),
    color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
    Row(Modifier.heightIn(min = 44.dp).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Text(data.visuals.message, Modifier.weight(1f).padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
      data.visuals.actionLabel?.let { TextButton({ data.performAction() }) { Text(it, fontWeight = FontWeight.Bold) } }
    }
  }
}

