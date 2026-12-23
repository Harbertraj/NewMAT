package com.mat.shop

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable fun Page(content: LazyListScope.() -> Unit) =
  LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable fun Heading(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable fun SearchField(label: String, v: String, set: (String) -> Unit) =
  OutlinedTextField(v, set, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
    leadingIcon = { Icon(Icons.Filled.Search, null) })

@Composable fun Stat(label: String, value: Long, modifier: Modifier = Modifier) =
  Card(modifier) { Column(Modifier.padding(12.dp)) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Text("₹$value", style = MaterialTheme.typography.titleLarge)
  } }

@Composable fun TotalsBlock(ui: Ui, x: Totals) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Stat(ui.t("Received", "பெற்றது"), x.received, Modifier.weight(1f))
    Stat(ui.t("Pending", "நிலுவை"), x.pending, Modifier.weight(1f))
  }
  LinearProgressIndicator(progress = { x.progress }, modifier = Modifier.fillMaxWidth())
  Text("${ui.t("Rent", "வாடகை")} ₹${x.rent} + ${ui.t("Coolie", "கூலி")} ₹${x.coolie} = ₹${x.due}  •  ${ui.t("Wallet", "வாலட்")} ₹${x.wallet}",
    style = MaterialTheme.typography.bodySmall)
}

/** A full-width row that is visibly tappable. */
@Composable fun LinkRow(title: String, detail: String, onClick: () -> Unit) =
  Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium)
      }
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
  }

@Composable fun DateBar(ui: Ui) {
  val context = LocalContext.current
  val d = LocalDate.parse(ui.date)
  Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton({ ui.setDate(d.minusDays(1).toString()) }) {
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, ui.t("Previous day", "முந்தைய நாள்"))
    }
    OutlinedButton({
      DatePickerDialog(context, { _, y, m, day -> ui.setDate(LocalDate.of(y, m + 1, day).toString()) },
        d.year, d.monthValue - 1, d.dayOfMonth).show()
    }, Modifier.weight(1f)) { Text(ui.day(ui.date)) }
    IconButton({ ui.setDate(d.plusDays(1).toString()) }) {
      Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, ui.t("Next day", "அடுத்த நாள்"))
    }
  }
}

fun open(context: Context, action: String, uri: String) {
  runCatching { context.startActivity(Intent(action, Uri.parse(uri))) }
    .onFailure { Toast.makeText(context, "No app can open this", Toast.LENGTH_SHORT).show() }
}

fun share(context: Context, text: String) {
  val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
  runCatching { context.startActivity(Intent.createChooser(send, null)) }
}
