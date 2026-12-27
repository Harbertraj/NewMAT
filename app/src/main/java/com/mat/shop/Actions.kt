package com.mat.shop

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** The options of a long-pressed shop, in a sheet within reach of the thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ShopActions(name: String, day: String, amount: String, paid: Boolean, close: () -> Unit,
                            tomorrow: (() -> Unit)?, setList: () -> Unit, deleteNote: String, delete: () -> Unit) {
  val c = MaterialTheme.colorScheme
  ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = c.surfaceContainerHigh) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(Modifier.padding(horizontal = 8.dp).padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Badge(name, paid)
        Column(Modifier.weight(1f)) {
          Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
          Text(day, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(amount, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = if (paid) c.secondary else c.tertiary)
          Text(if (paid) "Paid" else "Pending", style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
        }
      }
      HorizontalDivider(Modifier.padding(bottom = 4.dp), color = c.outlineVariant)
      if (tomorrow != null) Action(Icons.AutoMirrored.Filled.ArrowForward, "Move to tomorrow", "Carries on every day until paid",
        c.primary, onClick = tomorrow)
      Action(Icons.AutoMirrored.Filled.List, "Move to set list", "Kept on record, left out of totals", c.primary, onClick = setList)
      HorizontalDivider(Modifier.padding(vertical = 4.dp), color = c.outlineVariant)
      Action(Icons.Filled.Delete, "Delete", deleteNote, c.error, c.error, delete)
    }
  }
}

/** One choice: what it is, and in small type what it will do. */
@Composable private fun Action(icon: ImageVector, title: String, detail: String, tint: Color,
                               titleColor: Color = Color.Unspecified, onClick: () -> Unit) =
  Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.Transparent) {
    Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Surface(Modifier.size(42.dp), shape = RoundedCornerShape(14.dp), color = tint.copy(alpha = 0.14f)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
      }
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
