package com.mat.shop

import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.Icons
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

@Composable fun MonthCalendar(ui: Ui, onPick: () -> Unit) {
  var monthText by rememberSaveable { mutableStateOf(ui.date.take(7)) }
  val month = YearMonth.parse(monthText)
  val days = ui.all.groupBy { it.date }
  val c = MaterialTheme.colorScheme
  Column {
    Stepper(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", ui.locale)), "",
      "Previous month", "Next month",
      { monthText = month.minusMonths(1).toString() }, { monthText = month.plusMonths(1).toString() })
    Row { DayOfWeek.values().forEach {
      Text(it.getDisplayName(TextStyle.SHORT, ui.locale), Modifier.weight(1f), maxLines = 1,
        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
    } }
    val blanks = month.atDay(1).dayOfWeek.value - 1
    val cells = List(blanks) { 0 } + (1..month.lengthOfMonth()).toList()
    cells.chunked(7).forEach { week ->
      Row {
        (week + List(7 - week.size) { 0 }).forEach { d ->
          val key = if (d == 0) "" else month.atDay(d).toString()
          val sheet = days[key]
          val picked = key == ui.date
          Column(Modifier.weight(1f).height(48.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
            .background(if (picked) c.primary else Color.Transparent)
            .clickable(enabled = d != 0) { ui.setDate(key); onPick() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (d != 0) Text("$d", color = if (picked) c.onPrimary else c.onSurface)
            if (sheet != null) {
              val done = sheet.all { it.settled }
              // a tick or a ring, so the meaning does not depend on colour alone
              Text(if (done) "✓" else "○", style = MaterialTheme.typography.labelSmall,
                color = if (picked) c.onPrimary else if (done) c.secondary else c.tertiary)
            }
          }
        }
      }
    }
    Text("✓ all paid    ○ money pending",
      Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
  }
}

/** The top-left title of the home screen: the chosen day, tap for the calendar. */
@Composable fun DayTitle(ui: Ui) {
  var open by rememberSaveable { mutableStateOf(false) }
  Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Choose day") { open = true }
    .padding(horizontal = 8.dp, vertical = 4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(dayName(ui), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
      Icon(Icons.Filled.KeyboardArrowDown, "Choose day")
    }
    Text(ui.day(ui.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
  }
  if (open) AlertDialog({ open = false }, text = { MonthCalendar(ui) { open = false } },
    confirmButton = { TextButton({ ui.setDate(LocalDate.now().toString()); open = false }) { Text("Today") } },
    dismissButton = { TextButton({ open = false }) { Text("Close") } })
}

private fun <T> JSONArray.map(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }

suspend fun toJson(store: Store): String {
  val root = JSONObject().put("app", "shopcollection").put("version", 4)
  root.put("shops", JSONArray(store.allShops().map {
    JSONObject().put("id", it.id).put("name", it.name).put("person", it.person).put("phone", it.phone)
      .put("address", it.address).put("location", it.location).put("active", it.active)
      .put("created", it.created).put("updated", it.updated)
  }))
  root.put("entries", JSONArray(store.allEntries().map {
    JSONObject().put("date", it.date).put("shop", it.shopId).put("rent", it.rent).put("coolie", it.coolie)
      .put("received", it.received).put("re", it.rentExpr).put("ce", it.coolieExpr).put("ge", it.receivedExpr).put("set", it.inSet)
      .put("rl", it.rentLess).put("cl", it.coolieLess).put("carried", it.carried)
      .put("gp", it.gpay).put("dp", it.deposit).put("dg", it.depositGpay)
      .put("page", it.page).put("or", it.oldRent).put("oc", it.oldCoolie).put("note", it.note).put("so", it.setOn).put("po", it.paidOn).put("ops", it.oldParts).put("held", it.heldOn).put("bal", it.balance)
  }))
  root.put("logs", JSONArray(store.allLogs().map {
    JSONObject().put("id", it.id).put("date", it.date).put("shop", it.shopId).put("time", it.time).put("text", it.text)
  }))
  root.put("workers", JSONArray(store.allWorkers().map {
    JSONObject().put("id", it.id).put("name", it.name).put("active", it.active)
  }))
  root.put("advances", JSONArray(store.allAdvances().map {
    JSONObject().put("date", it.date).put("worker", it.workerId).put("amount", it.amount).put("page", it.page)
  }))
  return root.toString()
}

/** Reads and checks the whole file before any data is touched. */
suspend fun fromJson(store: Store, text: String) {
  val r = JSONObject(text)
  val version = r.getInt("version")
  require(r.getString("app") == "shopcollection" && version in 1..4)
  val shops = r.getJSONArray("shops").map {
    Shop(it.getLong("id"), it.getString("name"), it.getString("person"), it.getString("phone"),
      it.getString("address"), it.getString("location"), it.getBoolean("active"),
      it.getString("created"), it.getString("updated"))
  }
  val entries = r.getJSONArray("entries").map {
    Entry(it.getString("date"), it.getLong("shop"), it.getLong("rent"), it.getLong("coolie"),
      it.getLong("received"), it.getString("re"), it.getString("ce"), it.getString("ge"),
      it.optBoolean("set", false), it.optLong("rl"), it.optLong("cl"), it.optString("carried"),
      it.optLong("gp"), it.optLong("dp"), it.optLong("dg"),
      it.optInt("page"), it.optLong("or"), it.optLong("oc"), it.optString("note"), it.optString("so"), it.optString("po"),
      it.optString("ops"), it.optString("held"), it.optLong("bal"))
      .also { e -> LocalDate.parse(e.date); require(e.page >= 0 && e.oldRent >= 0 && e.oldCoolie >= 0 && e.rent >= 0 && e.coolie >= 0 && e.received >= 0 && e.gpay in 0..e.received && e.depositGpay in 0..e.deposit) }
      .let { e -> if (version == 1) fromOldWallet(e) else e }
  }
  val logs = r.getJSONArray("logs").map {
    Log(it.getLong("id"), it.getString("date"), it.getLong("shop"), it.getLong("time"), it.getString("text"))
  }
  // files from before version 4 have no workers
  val workers = r.optJSONArray("workers")?.map { Worker(it.getLong("id"), it.getString("name"), it.getBoolean("active")) }.orEmpty()
  val advances = r.optJSONArray("advances")?.map {
    Advance(it.getString("date"), it.getLong("worker"), it.getLong("amount"), it.getInt("page"))
      .also { a -> LocalDate.parse(a.date); require(a.amount >= 0 && a.page >= 0) }
  }.orEmpty()
  store.replaceAll(shops, entries, logs, workers, advances)
}

@Composable fun BackupDialog(store: Store, close: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  fun run(job: suspend () -> Unit) {
    scope.launch {
      val ok = runCatching { withContext(Dispatchers.IO) { job() } }.isSuccess
      Toast.makeText(context, if (ok) "Done" else "Failed", Toast.LENGTH_LONG).show()
      close()
    }
  }
  val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
    if (uri != null) run {
      val data = toJson(store).toByteArray()
      context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(data) }
    }
  }
  val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) run {
      val text = context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
      fromJson(store, text)
      AutoBackup.keepCurrent(context)
    }
  }
  AlertDialog(close, title = { Text("Backup") },
    text = { Text("Restore replaces all current data. Back up first.") },
    confirmButton = { TextButton({ save.launch("NewMAT-backup-${LocalDate.now()}.json") }) { Text("Back up") } },
    dismissButton = { TextButton({ open.launch(arrayOf("*/*")) }) { Text("Restore") } })
}
