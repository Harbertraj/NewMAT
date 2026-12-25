package com.mat.shop

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** One file per day in the phone's NewMAT folder, which stays when the app is uninstalled. */
object AutoBackup {
  private const val KEEP = 30
  private val lock = Mutex()
  var saved by mutableStateOf(""); private set
  var failed by mutableStateOf(false); private set

  private fun folder() = File(Environment.getExternalStorageDirectory(), "NewMAT")
  /** The day whose file this install may write over. */
  private fun owner(c: Context) = File(c.noBackupFilesDir, "backup-day")

  fun allowed(c: Context) =
    if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
    else c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

  /** Call after a restore, so today's file from before it is kept as a separate copy. */
  fun keepCurrent(c: Context) { owner(c).delete() }

  private fun files() = folder().listFiles { f -> f.name.startsWith("NewMAT-backup-") && f.name.endsWith(".json") }
    ?.sortedByDescending { it.name }.orEmpty()

  /** The newest readable backup and how many shops it holds. */
  fun latest(): Pair<File, Int>? = files().firstNotNullOfOrNull { f ->
    runCatching { f to JSONObject(f.readText()).getJSONArray("shops").length() }.getOrNull()
  }

  suspend fun save(c: Context, store: Store) = lock.withLock {
    withContext(Dispatchers.IO) {
      // an empty app never writes, so it cannot replace a good backup with nothing
      if (!allowed(c) || store.allShops().isEmpty()) return@withContext
      val result = runCatching {
        val dir = folder()
        check(dir.isDirectory || dir.mkdirs())
        val today = LocalDate.now().toString()
        val target = File(dir, "NewMAT-backup-$today.json")
        val mine = owner(c)
        // a file from an earlier install, or from before a restore, is set aside and not written over
        if (target.exists() && (!mine.exists() || mine.readText() != today))
          check(target.renameTo(File(dir, "NewMAT-old-${System.currentTimeMillis()}.json")))
        val part = File(dir, "backup.tmp")
        part.writeText(toJson(store))
        check(part.renameTo(target))
        mine.writeText(today)
        files().drop(KEEP).forEach { it.delete() }
      }
      failed = result.isFailure
      if (result.isSuccess) saved = "· saved " + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a"))
    }
  }
}

/** Whether the backup folder can be used, and the way to ask for it. */
@Composable fun storageAccess(): Pair<Boolean, () -> Unit> {
  val context = LocalContext.current
  val focused = LocalWindowInfo.current.isWindowFocused
  var allowed by remember { mutableStateOf(AutoBackup.allowed(context)) }
  // Android grants this on its own settings page, so look again on coming back
  LaunchedEffect(focused) { allowed = AutoBackup.allowed(context) }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    allowed = AutoBackup.allowed(context)
  }
  return allowed to {
    if (Build.VERSION.SDK_INT >= 30) {
      runCatching {
        context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
      }.onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
      Unit
    } else permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
  }
}

/** First launch: bring back the earlier data, or start new. */
@Composable fun WelcomeScreen(store: Store, startNew: () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val (allowed, ask) = storageAccess()
  var busy by remember { mutableStateOf(false) }
  var looked by remember { mutableStateOf(false) }
  var found by remember { mutableStateOf<Pair<File, Int>?>(null) }
  LaunchedEffect(allowed) {
    if (allowed) { found = withContext(Dispatchers.IO) { AutoBackup.latest() }; looked = true }
  }
  fun restore(read: () -> String) {
    if (busy) return
    busy = true
    scope.launch {
      val ok = runCatching { withContext(Dispatchers.IO) { fromJson(store, read()) } }.isSuccess
      if (ok) AutoBackup.keepCurrent(context)
      Toast.makeText(context, if (ok) "Data restored" else "Could not read this backup", Toast.LENGTH_LONG).show()
      busy = false
    }
  }
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) restore { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }
  }
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
    Text("NewMAT", style = MaterialTheme.typography.displaySmall)
    val backup = found
    if (!allowed) {
      Text("Used NewMAT before? Allow file access to look for your backup, then come back here.", textAlign = TextAlign.Center)
      BigButton("Find my backup", onClick = ask)
    } else if (backup != null) {
      LinkRow("Backup found. Tap to restore",
        "${backup.first.name.removePrefix("NewMAT-backup-").removeSuffix(".json")} · ${backup.second} shops") {
        restore { backup.first.readText() }
      }
    } else if (looked) Text("No backup found in the NewMAT folder.", textAlign = TextAlign.Center)
    TextButton({ pick.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Choose a backup file") }
    TextButton(startNew, enabled = !busy) { Text("Start new") }
  }
}
