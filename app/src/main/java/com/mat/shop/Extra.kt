package com.mat.shop

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

@Composable fun MonthCalendar(selected: String, all: List<Entry>, locale: java.util.Locale, pick: (String) -> Unit) {
  var month by remember { mutableStateOf(YearMonth.from(LocalDate.parse(selected))) }
  val days = all.groupBy { it.date }
  Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
      TextButton({ month = month.minusMonths(1) }) { Text("‹") }
      Text(month.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", locale)), Modifier.weight(1f))
      TextButton({ month = month.plusMonths(1) }) { Text("›") }
    }
    Row { java.time.DayOfWeek.values().forEach { Text(it.getDisplayName(java.time.format.TextStyle.SHORT, locale), Modifier.weight(1f), maxLines = 1) } }
    val blanks = month.atDay(1).dayOfWeek.value - 1
    val cells = List(blanks) { 0 } + (1..month.lengthOfMonth()).toList()
    cells.chunked(7).forEach { week ->
      Row {
        (week + List(7 - week.size) { 0 }).forEach { d ->
          val key = if (d == 0) "" else month.atDay(d).toString()
          val sheet = days[key]
          Column(Modifier.weight(1f).height(52.dp).clickable(enabled = d != 0) { pick(key) }) {
            if (d != 0) Text(if (key == selected) "[$d]" else "$d")
            if (sheet != null) {
              val done = sheet.all { status(total(it.rent, it.coolie), it.received) == 2 }
              Text("●", color = if (done) Color(0xFF2E7D32) else Color(0xFFEF6C00))
            }
          }
        }
      }
    }
  }
}

private fun <T> JSONArray.map(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }

private suspend fun toJson(store: Store): String {
  val root = JSONObject().put("app", "shopcollection").put("version", 1)
  root.put("shops", JSONArray(store.allShops().map {
    JSONObject().put("id", it.id).put("name", it.name).put("person", it.person).put("phone", it.phone)
      .put("address", it.address).put("location", it.location).put("active", it.active)
      .put("created", it.created).put("updated", it.updated)
  }))
  root.put("entries", JSONArray(store.allEntries().map {
    JSONObject().put("date", it.date).put("shop", it.shopId).put("rent", it.rent).put("coolie", it.coolie)
      .put("received", it.received).put("re", it.rentExpr).put("ce", it.coolieExpr).put("ge", it.receivedExpr)
  }))
  root.put("logs", JSONArray(store.allLogs().map {
    JSONObject().put("id", it.id).put("date", it.date).put("shop", it.shopId).put("time", it.time).put("text", it.text)
  }))
  return root.toString()
}

/** Reads and checks the whole file before any data is touched. */
private suspend fun fromJson(store: Store, text: String) {
  val r = JSONObject(text)
  require(r.getString("app") == "shopcollection" && r.getInt("version") == 1)
  val shops = r.getJSONArray("shops").map {
    Shop(it.getLong("id"), it.getString("name"), it.getString("person"), it.getString("phone"),
      it.getString("address"), it.getString("location"), it.getBoolean("active"),
      it.getString("created"), it.getString("updated"))
  }
  val entries = r.getJSONArray("entries").map {
    Entry(it.getString("date"), it.getLong("shop"), it.getLong("rent"), it.getLong("coolie"),
      it.getLong("received"), it.getString("re"), it.getString("ce"), it.getString("ge"))
      .also { e -> LocalDate.parse(e.date); require(e.rent >= 0 && e.coolie >= 0 && e.received >= 0) }
  }
  val logs = r.getJSONArray("logs").map {
    Log(it.getLong("id"), it.getString("date"), it.getLong("shop"), it.getLong("time"), it.getString("text"))
  }
  store.replaceAll(shops, entries, logs)
}

@Composable fun BackupDialog(store: Store, t: (String, String) -> String, close: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  fun run(job: suspend () -> Unit) {
    scope.launch {
      val ok = runCatching { withContext(Dispatchers.IO) { job() } }.isSuccess
      Toast.makeText(context, if (ok) t("Done", "முடிந்தது") else t("Failed", "தோல்வி"), Toast.LENGTH_LONG).show()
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
    }
  }
  AlertDialog(close, title = { Text(t("Backup", "காப்புப்பிரதி")) },
    text = { Text(t("Restore replaces all current data. Back up first.",
      "மீட்டமைத்தால் தற்போதைய தரவு அனைத்தும் மாற்றப்படும். முதலில் காப்பு எடுக்கவும்.")) },
    confirmButton = { TextButton({ save.launch("NewMAT-backup-${LocalDate.now()}.json") }) { Text(t("Back up", "காப்பு எடு")) } },
    dismissButton = { TextButton({ open.launch(arrayOf("*/*")) }) { Text(t("Restore", "மீட்டமை")) } })
}
