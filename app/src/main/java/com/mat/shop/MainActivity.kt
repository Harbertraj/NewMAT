package com.mat.shop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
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
import androidx.core.view.WindowCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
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
      val colors = if (dark) darkColorScheme(primary = Color(0xFFFF9A3D), onPrimary = Color(0xFF2B1600),
          primaryContainer = Color(0xFF5A3300), onPrimaryContainer = Color(0xFFFFDCBE))
        else lightColorScheme(primary = Color(0xFF7B1FA2), background = Color.White, surface = Color.White)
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

/** Everything the screens need. */
class Ui(
  val store: Store, val scope: CoroutineScope, val snack: SnackbarHostState, val tamil: Boolean,
  val date: String, val shops: List<Shop>, val entries: List<Entry>, val all: List<Entry>,
  val setDate: (String) -> Unit, val go: (String) -> Unit, val back: () -> Unit, val tab: (Int) -> Unit) {
  fun t(en: String, ta: String) = if (tamil) ta else en
  val locale: Locale = if (tamil) Locale("ta", "IN") else Locale.ENGLISH
  fun day(d: String): String = LocalDate.parse(d).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale))
  fun shop(id: Long) = shops.firstOrNull { it.id == id }
  fun message(text: String, action: String? = null, onAction: suspend () -> Unit = {}) {
    scope.launch {
      snack.currentSnackbarData?.dismiss()
      if (snack.showSnackbar(text, action, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onAction()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun App(store: Store, dark: Boolean, tamil: Boolean, onTheme: () -> Unit, onLang: () -> Unit) {
  val scope = rememberCoroutineScope()
  val snack = remember { SnackbarHostState() }
  var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var stack by rememberSaveable { mutableStateOf("") } // open pages, separated by /
  val shops by remember { store.shops() }.collectAsState(null)
  val all by remember { store.everyEntry() }.collectAsState(null)
  val holder = rememberSaveableStateHolder()

  val loadedShops = shops
  val loadedAll = all
  if (loadedShops == null || loadedAll == null) {
    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
    return
  }
  val here = stack
  val ui = Ui(store, scope, snack, tamil, date, loadedShops,
    loadedAll.filter { it.date == date }, loadedAll,
    setDate = { date = it },
    go = { stack = if (stack.isEmpty()) it else "$stack/$it" },
    back = { if (stack == here) { holder.removeState("$tab|$stack"); stack = stack.substringBeforeLast('/', "") } }, // a double tap goes back once
    tab = {
      // forget what was typed on pages being closed, so it cannot reappear later
      var s = stack
      while (s.isNotEmpty()) { holder.removeState("$tab|$s"); s = s.substringBeforeLast('/', "") }
      tab = it; stack = ""
    })
  val page = stack.substringAfterLast('/')
  val name = page.substringBefore(':')
  val arg = page.substringAfter(':', "").substringBefore('@').toLongOrNull() ?: 0L
  val pageDate = page.substringAfter('@', date) // a payment page stays on the day it was opened for

  BackHandler(page.isNotEmpty() || tab != 0) { if (page.isNotEmpty()) ui.back() else tab = 0 }

  val tabs = listOf(
    Triple(ui.t("Home", "முகப்பு"), Icons.Filled.Home, 0),
    Triple(ui.t("Collect", "வசூல்"), Icons.Filled.CheckCircle, 1),
    Triple(ui.t("Shops", "கடைகள்"), Icons.Filled.ShoppingCart, 2),
    Triple(ui.t("Calendar", "நாட்காட்டி"), Icons.Filled.DateRange, 3),
    Triple(ui.t("More", "மேலும்"), Icons.Filled.Menu, 4))
  val title = when (name) {
    "" -> if (tab == 0) "NewMAT" else tabs[tab].first
    "pay" -> ui.shop(arg)?.name ?: ""
    "shop" -> ui.shop(arg)?.name ?: ""
    "edit", "editadd" -> if (arg == 0L) ui.t("New shop", "புதிய கடை") else ui.t("Edit shop", "கடை திருத்து")
    "add" -> ui.t("Add shops to day", "கடைகளைச் சேர்")
    "wallet" -> ui.t("Wallet", "வாலட்")
    "reports" -> ui.t("Monthly report", "மாத அறிக்கை")
    "history" -> ui.t("Change history", "மாற்ற வரலாறு")
    "settings" -> ui.t("Settings and backup", "அமைப்புகள் & காப்பு")
    else -> ui.t("How to use", "பயன்படுத்தும் முறை")
  }

  Scaffold(
    topBar = { TopAppBar(title = { Text(title, maxLines = 1) }, navigationIcon = {
      if (page.isNotEmpty()) IconButton(ui.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, ui.t("Back", "பின்")) }
    }) },
    bottomBar = { if (page.isEmpty()) NavigationBar {
      tabs.forEach { (label, icon, i) ->
        NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label, maxLines = 1) })
      }
    } },
    floatingActionButton = { if (page.isEmpty() && (tab == 1 || tab == 2)) ExtendedFloatingActionButton(
      text = { Text(if (tab == 1) ui.t("Add to day", "சேர்") else ui.t("New shop", "புதிய கடை")) },
      icon = { Icon(Icons.Filled.Add, null) },
      onClick = { ui.go(if (tab == 1) "add" else "edit:0") }) },
    snackbarHost = { SnackbarHost(snack) }
  ) { pad ->
    Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad).imePadding()) {
      holder.SaveableStateProvider("$tab|$stack") {
        when (name) {
          "" -> when (tab) {
            0 -> HomeScreen(ui)
            1 -> CollectScreen(ui)
            2 -> ShopsScreen(ui)
            3 -> CalendarScreen(ui)
            else -> MoreScreen(ui)
          }
          // rebuilt when the stored row changes, so old typed values cannot be saved over newer ones
          "pay" -> key(ui.all.firstOrNull { it.date == pageDate && it.shopId == arg }.toString()) { PayScreen(ui, arg, pageDate) }
          "shop" -> ShopScreen(ui, arg)
          "edit" -> ShopFormScreen(ui, arg, false)
          "editadd" -> ShopFormScreen(ui, arg, true)
          "add" -> AddToDayScreen(ui)
          "wallet" -> WalletScreen(ui)
          "reports" -> ReportScreen(ui)
          "history" -> HistoryScreen(ui)
          "settings" -> SettingsScreen(ui, dark, onTheme, onLang)
          else -> HelpScreen(ui)
        }
      }
    }
  }
}
