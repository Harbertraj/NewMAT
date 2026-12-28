package com.mat.shop

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A floating ink capsule. The chosen tab stretches into a pill in the brand sweep and shows its name;
 *  the others shrink to their icons. */
@Composable fun TabBar(tabs: List<Pair<String, ImageVector>>, selected: Int, pick: (Int) -> Unit) =
  Surface(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
    shape = CircleShape, color = Ink, shadowElevation = 10.dp) {
    Row(Modifier.padding(6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      tabs.forEachIndexed { i, (label, icon) ->
        val on = i == selected
        val width by animateFloatAsState(if (on) 2.2f else 1f,
          spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "width")
        val glow by animateFloatAsState(if (on) 1f else 0f, tween(250), label = "glow")
        Row(Modifier.weight(width).height(52.dp).clip(CircleShape).background(BrandSweep, alpha = glow)
          .selectable(on, role = Role.Tab) { pick(i) },
          horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
          Icon(icon, if (on) null else label, tint = if (on) Color.White else Color(0xFFB9B1C9))
          AnimatedVisibility(on, enter = fadeIn(tween(220, delayMillis = 60)) + expandHorizontally(),
            exit = fadeOut(tween(100)) + shrinkHorizontally()) {
            Text(label, Modifier.padding(start = 8.dp), color = Color.White, fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
