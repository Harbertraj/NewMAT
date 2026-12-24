package com.mat.shop

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*
import org.json.JSONObject

/** Looks for a newer GitHub release, downloads its APK and hands it to Android to install. */
object Updater {
  private const val LATEST = "https://api.github.com/repos/Harbertraj/NewMAT/releases/latest"

  data class Release(val version: String, val url: String, val size: Long)
  var release by mutableStateOf<Release?>(null); private set
  var progress by mutableStateOf<Int?>(null); private set // percent, null = not downloading
  var status by mutableStateOf(""); private set
  private var checking = false
  /** Downloaded, and waiting for the user to allow installs from this app. */
  var waiting by mutableStateOf(false); private set

  fun installed(c: Context): String = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""

  private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
    connectTimeout = 15_000; readTimeout = 30_000
  }

  /** [manual] = the user asked, so say what happened; the check on opening stays quiet. */
  suspend fun check(c: Context, manual: Boolean = false) {
    if (checking || progress != null) return
    checking = true
    if (manual) status = "Checking…"
    val result = runCatching {
      withContext(Dispatchers.IO) {
        val con = connect(LATEST)
        try {
          val r = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
          val version = r.getString("tag_name").removePrefix("v")
          val assets = r.getJSONArray("assets")
          val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first { it.getString("name").endsWith(".apk") }
          Release(version, apk.getString("browser_download_url"), apk.getLong("size"))
        } finally { con.disconnect() }
      }
    }
    checking = false
    result.onSuccess { release = it.takeIf { r -> isNewer(r.version, installed(c)) } }
    status = when {
      !manual -> ""
      result.isFailure -> "Could not check. Is the internet on?"
      release == null -> "You have the latest version."
      else -> ""
    }
  }

  private fun file(c: Context, r: Release) = File(File(c.cacheDir, "update"), "NewMAT-${r.version}.apk")

  suspend fun update(c: Context) {
    val r = release ?: return
    if (progress != null) return
    status = ""
    val target = file(c, r)
    if (target.length() != r.size) {
      progress = 0
      val ok = try {
        withContext(Dispatchers.IO) {
          target.parentFile?.apply { deleteRecursively(); mkdirs() } // old downloads are not kept
          val con = connect(r.url)
          try {
            con.inputStream.use { input -> target.outputStream().use { out ->
              val buffer = ByteArray(65536)
              var done = 0L
              while (true) {
                ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                done += n
                progress = (done * 100 / r.size.coerceAtLeast(1)).toInt()
              }
            } }
          } finally { con.disconnect() }
          target.length() == r.size
        }
      } catch (e: CancellationException) { throw e
      } catch (e: Exception) { false
      } finally { progress = null }
      if (!ok) { target.delete(); status = "Download failed. Try again."; return }
    }
    install(c, target)
  }

  /** Asks once for permission to install from this app, then opens Android's installer. */
  private fun install(c: Context, target: File) {
    // the context is the application's, so every screen opened from here needs NEW_TASK
    val allowed = c.packageManager.canRequestPackageInstalls()
    val intent = if (allowed) Intent(Intent.ACTION_VIEW).setDataAndType(
        FileProvider.getUriForFile(c, "${c.packageName}.files", target), "application/vnd.android.package-archive")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    else Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
    waiting = !allowed
    status = if (allowed) "" else "Downloaded. Turn on 'Allow from this source', then come back."
    runCatching { c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
      .onFailure { waiting = false; status = "Could not open the installer." }
  }
}

/** Shown only when a newer version is waiting. */
@Composable fun UpdateCard(c: Context, scope: CoroutineScope) {
  val r = Updater.release ?: return
  val percent = Updater.progress
  // back from the permission screen: carry on without another tap
  val focused = LocalWindowInfo.current.isWindowFocused
  LaunchedEffect(focused) {
    if (focused && Updater.waiting && c.packageManager.canRequestPackageInstalls()) scope.launch { Updater.update(c.applicationContext) }
  }
  Panel {
    Text("Update available: ${r.version}", style = MaterialTheme.typography.titleMedium)
    if (Updater.status.isNotBlank()) Text(Updater.status)
    Spacer(Modifier.height(8.dp))
    if (percent != null) {
      LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth())
      Text("Downloading $percent%")
    } else BigButton("Update now") { scope.launch { Updater.update(c.applicationContext) } }
  }
}
