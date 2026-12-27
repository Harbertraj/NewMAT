package com.mat.shop

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** The launcher icons to choose from. [alias] is the manifest entry that carries each one. */
private enum class AppIcon(val alias: String, val label: String, val back: Int, val fore: Int) {
  Dark("IconDark", "Dark", R.drawable.ic_back_dark, R.drawable.ic_fore_dark),
  Colorful("IconColor", "Colorful", R.drawable.ic_back_color, R.drawable.ic_fore_color),
  Light("IconLight", "Light", R.drawable.ic_back_light, R.drawable.ic_fore_light)
}

private fun component(c: Context, icon: AppIcon) = ComponentName(c.packageName, "com.mat.shop.${icon.alias}")

private fun current(c: Context) = AppIcon.entries.firstOrNull {
  c.packageManager.getComponentEnabledSetting(component(c, it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
} ?: AppIcon.Dark

/** The new one is switched on first, so there is always an icon to open the app with. */
private fun use(c: Context, pick: AppIcon) {
  (listOf(pick) + (AppIcon.entries - pick)).forEach {
    c.packageManager.setComponentEnabledSetting(component(c, it),
      if (it == pick) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
      PackageManager.DONT_KILL_APP)
  }
}

/** Settings: the three icons side by side, the one in use ringed. */
@Composable fun IconPicker() {
  val context = LocalContext.current
  var chosen by remember { mutableStateOf(current(context)) }
  var asking by remember { mutableStateOf<AppIcon?>(null) }
  val c = MaterialTheme.colorScheme
  asking?.let { pick ->
    AlertDialog({ asking = null }, title = { Text("Use the ${pick.label} icon?") },
      text = { Text("The app may close. If the icon leaves your home screen, add it again from the app list.") },
      confirmButton = { TextButton({ asking = null; chosen = pick; use(context, pick) }) { Text("Change") } },
      dismissButton = { TextButton({ asking = null }) { Text("Cancel") } })
  }
  Panel {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      AppIcon.entries.forEach { icon ->
        val on = icon == chosen
        Surface(selected = on, onClick = { if (!on) asking = icon }, shape = RoundedCornerShape(16.dp), color = Color.Transparent,
          border = if (on) BorderStroke(2.dp, c.primary) else null) {
          Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // a launcher shows the middle two thirds of each layer
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)), Alignment.Center) {
              Image(painterResource(icon.back), null, Modifier.requiredSize(90.dp))
              Image(painterResource(icon.fore), null, Modifier.requiredSize(90.dp))
            }
            Text(icon.label, style = MaterialTheme.typography.labelMedium, color = if (on) c.primary else c.onSurfaceVariant)
          }
        }
      }
    }
  }
}
