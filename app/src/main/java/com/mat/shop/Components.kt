package com.mat.shop

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** A scrolling screen with an optional action that stays at the bottom. */
@Composable fun Page(bottom: (@Composable () -> Unit)? = null, index: List<Pair<String, Int>> = emptyList(),
                     swipe: Modifier = Modifier, content: LazyListScope.() -> Unit) =
  Column(Modifier.fillMaxSize()) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Box(Modifier.weight(1f).fillMaxWidth().then(swipe)) {
      LazyColumn(Modifier.fillMaxSize(), state,
        contentPadding = PaddingValues(start = 16.dp, end = if (index.isEmpty()) 16.dp else 30.dp, top = 4.dp,
          bottom = if (bottom == null) 96.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
      if (index.isNotEmpty()) AlphabetBar(index, Modifier.align(Alignment.CenterEnd)) { scope.launch { state.scrollToItem(it) } }
    }
    // right edges line up with the list, which leaves room for the A to Z bar
    if (bottom != null) Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (index.isEmpty()) 16.dp else 30.dp,
      top = 8.dp, bottom = 12.dp)) { bottom() }
  }

/** A to Z down the right edge: touch or slide to jump through the list. */
@Composable fun AlphabetBar(anchors: List<Pair<String, Int>>, modifier: Modifier, jump: (Int) -> Unit) {
  val latin = ('A'..'Z').map { it.toString() }
  val present = anchors.map { it.first }.distinct()
  // names in another script get their own letters after Z
  val letters = present.filter { it == "#" } + latin + present.filter { it != "#" && it !in latin }.sorted()
  val current by rememberUpdatedState(letters to anchors)
  var held by remember { mutableStateOf<String?>(null) }
  BoxWithConstraints(modifier.fillMaxSize(), Alignment.CenterEnd) {
    // short and centred, so a thumb reaches both ends
    val height = (14 * letters.size).dp.coerceAtMost(maxHeight * 0.65f)
    if (height < 250.dp) return@BoxWithConstraints // too short to read, e.g. with the keyboard open
    held?.let {
      Surface(Modifier.align(Alignment.Center).size(72.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
        Box(contentAlignment = Alignment.Center) { Text(it, style = MaterialTheme.typography.headlineMedium) }
      }
    }
    Column(Modifier.width(28.dp).height(height).pointerInput(Unit) {
      awaitEachGesture {
        fun at(y: Float) {
          val (all, rows) = current
          val letter = all[(y / size.height * all.size).toInt().coerceIn(0, all.lastIndex)]
          if (letter != held) { held = letter; indexTarget(rows, letter)?.let(jump) }
        }
        val down = awaitFirstDown()
        down.consume(); at(down.position.y)
        do {
          val event = awaitPointerEvent()
          event.changes.forEach { if (it.pressed) at(it.position.y); it.consume() }
        } while (event.changes.any { it.pressed })
        held = null
      }
    }, horizontalAlignment = Alignment.CenterHorizontally) {
      letters.forEach {
        Box(Modifier.weight(1f), Alignment.Center) {
          Text(it, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1,
            color = if (it in present) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
        }
      }
    }
  }
}

@Composable fun Heading(text: String) = Text(text, Modifier.padding(top = 8.dp, start = 4.dp),
  style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The one main action of a screen. */
@Composable fun BigButton(text: String, enabled: Boolean = true, onClick: () -> Unit) =
  Button(onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled, shape = RoundedCornerShape(16.dp)) {
    Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
  }

@Composable fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
  Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Column((if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(16.dp), content = content)
  }

/** Every word starts in capitals: on opening the keyboard and again after each space. */
val WordCaps = KeyboardOptions(capitalization = KeyboardCapitalization.Words)

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SearchField(label: String, v: String, set: (String) -> Unit) {
  val focus = LocalFocusManager.current
  val keyboard = WindowInsets.isImeVisible
  var focused by remember { mutableStateOf(false) }
  var wasOpen by remember { mutableStateOf(false) }
  var field by remember { mutableStateOf(TextFieldValue(v, TextRange(v.length))) }
  // the screen can change the words too, such as clearing them
  val shown = if (field.text == v) field else TextFieldValue(v, TextRange(v.length))
  val latest by rememberUpdatedState(v)
  // tapping back into the box marks the old words, so typing replaces them
  LaunchedEffect(focused) {
    if (!focused) return@LaunchedEffect
    val before = latest
    delay(200) // the tap puts the cursor down first
    if (latest == before) field = TextFieldValue(before, TextRange(0, before.length))
  }
  // closing the keyboard with Back leaves the cursor blinking, so let go of the field too
  LaunchedEffect(keyboard) {
    if (!keyboard && wasOpen && focused) focus.clearFocus()
    wasOpen = keyboard
  }
  OutlinedTextField(shown, { field = it; if (it.text != v) set(it.text) }, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }, singleLine = true,
    shape = CircleShape, keyboardOptions = WordCaps,
    colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent,
      unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer),
    placeholder = { Text(label) }, leadingIcon = { Icon(Icons.Filled.Search, null) })
}

/** First letter of the shop, or a tick once it is paid. While marking, [marked] makes it a tick circle. */
@Composable fun Badge(name: String, paid: Boolean = false, marked: Boolean? = null) {
  val c = MaterialTheme.colorScheme
  val fill = when { marked == true -> c.primary; marked == false -> Color.Transparent; paid -> c.secondaryContainer; else -> c.primaryContainer }
  Box(Modifier.size(40.dp).clip(CircleShape).background(fill)
    .then(if (marked == false) Modifier.border(2.dp, c.outline, CircleShape) else Modifier), Alignment.Center) {
    if (marked == true) Icon(Icons.Filled.Check, "Marked", tint = c.onPrimary)
    else if (marked == null && paid) Icon(Icons.Filled.Check, null, tint = c.onSecondaryContainer)
    else if (marked == null) Text(name.take(initialLength(name)).uppercase(), color = c.onPrimaryContainer, fontWeight = FontWeight.Bold)
  }
}

/** A full-width row that is visibly tappable. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun LinkRow(title: String, detail: String = "", amount: String = "", amountColor: Color = Color.Unspecified,
                        leading: (@Composable () -> Unit)? = null, onLongClick: (() -> Unit)? = null, selected: Boolean = false,
                        phone: String = "",
                        onClick: () -> Unit) =
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick,
      onLongClickLabel = if (onLongClick == null) null else "Options").heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      leading?.invoke()
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      if (amount.isNotBlank()) Text(amount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = amountColor)
      // a saved number takes the arrow's place
      if (phone.isNotBlank()) CallButton(phone, title)
      // an arrow only where there is no amount: it marks a way into another page
      else if (amount.isBlank()) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.outline)
    }
  }

/** One shop on the home screen, a low card of its own: name and details, then [onMore] and the
 *  amount on the same line, the amount doubling as the Pay button when [onPay] is given. While marking, [marked] shows the tick circle instead of the buttons. */
@OptIn(ExperimentalFoundationApi::class)
@Composable fun ShopCard(name: String, detail: String, amount: String, amountColor: Color, marked: Boolean? = null,
                         onPay: (() -> Unit)? = null, onMore: (() -> Unit)? = null,
                         onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
  val c = MaterialTheme.colorScheme
  Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
    border = if (marked == true) BorderStroke(1.5.dp, c.primary) else null,
    color = if (marked == true) c.primaryContainer.copy(alpha = 0.5f) else c.surfaceContainer) {
    Row(Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick,
      onLongClickLabel = if (onLongClick == null) null else "Options").heightIn(min = 60.dp)
      .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      if (marked != null) Badge(name, marked = marked)
      Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        // the old balance is set apart so it is not read as part of today's charge
        val old = detail.substringAfter("\nOld ", "")
        Text(if (old.isEmpty()) detail else detail.substringBefore("\nOld "),
          style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        if (old.isNotEmpty()) Text("Old $old", style = MaterialTheme.typography.labelMedium, color = c.tertiary)
      }
      if (marked == null && onMore != null) MoreButton(name, onMore)
      if (marked == null && onPay != null) PayPill(name, amount, onPay)
      else Text(amount, Modifier.widthIn(min = 58.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        color = amountColor, textAlign = TextAlign.End, maxLines = 1)
    }
  }
}

/** The amount and the way to pay it in one button: the figure on the left, Pay at its end. */
@Composable private fun PayPill(name: String, amount: String, onPay: () -> Unit) {
  val c = MaterialTheme.colorScheme
  Surface(onPay, Modifier.semantics { contentDescription = "Pay $amount, $name" }, shape = RoundedCornerShape(12.dp),
    color = c.tertiaryContainer) {
    Row(Modifier.height(38.dp), verticalAlignment = Alignment.CenterVertically) {
      // one width for every amount, so the buttons and the options beside them line up; it grows with the
      // phone's text size. An amount keeps the usual size unless it would not fit, and only then shrinks to fit
      val density = LocalDensity.current
      val width = with(density) { 66.sp.toDp() }
      val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
      val measurer = rememberTextMeasurer()
      val room = with(density) { (width - 8.dp).toPx() }
      val needed = measurer.measure(amount, style, softWrap = false, maxLines = 1).size.width
      val fit = if (needed > room) style.copy(fontSize = style.fontSize * (room / needed)) else style
      Text(amount, Modifier.width(width).padding(horizontal = 4.dp), style = fit, color = c.onTertiaryContainer,
        textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
      Box(Modifier.fillMaxHeight().background(c.primary).padding(horizontal = 12.dp), Alignment.Center) {
        Text("Pay", style = MaterialTheme.typography.labelLarge, color = c.onPrimary, maxLines = 1)
      }
    }
  }
}

/** A light grey that stands apart from the card in both themes. */
@Composable private fun greyFill() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

@Composable private fun MoreButton(name: String, onClick: () -> Unit) =
  FilledTonalIconButton(onClick, Modifier.size(32.dp), shape = RoundedCornerShape(10.dp),
    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = greyFill(),
      contentColor = MaterialTheme.colorScheme.onSurface)) {
    Icon(Icons.Filled.MoreVert, "Options for $name", Modifier.size(20.dp))
  }

/** Opens the phone's dialler with the number filled in. */
@Composable fun CallButton(phone: String, name: String) {
  val context = LocalContext.current
  FilledTonalIconButton({ open(context, Intent.ACTION_DIAL, "tel:$phone") }, Modifier.size(40.dp)) {
    Icon(Icons.Filled.Call, "Call $name", Modifier.size(20.dp))
  }
}

/** Two or three choices side by side, one selected. */
@Composable fun Segmented(labels: List<String>, selected: Int, trailing: (@Composable () -> Unit)? = null, pick: (Int) -> Unit) =
  Surface(Modifier.fillMaxWidth(), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
    Row(Modifier.padding(4.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      labels.forEachIndexed { i, label ->
        Surface(selected = i == selected, onClick = { pick(i) }, modifier = Modifier.weight(1f).fillMaxHeight(),
          shape = CircleShape, color = if (i == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
          Box(Modifier.heightIn(min = 40.dp).padding(6.dp), Alignment.Center) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
              color = if (i == selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
      trailing?.invoke()
    }
  }

/** The bottom edge of a torn receipt: the signature shape of the summary card. */
private val Receipt = GenericShape { size, _ ->
  val tooth = size.width / 28f
  moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width, size.height - tooth / 2)
  for (i in 27 downTo 0) { lineTo(tooth * i + tooth / 2, size.height); lineTo(tooth * i, size.height - tooth / 2) }
  close()
}

@Composable fun TotalsBlock(ui: Ui, x: Totals, title: String = "To collect", note: String = "") {
  val soft = Color(0xFFB9B1C9)
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).clip(Receipt).background(Ink)
    .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, color = soft, style = MaterialTheme.typography.labelLarge)
    Text(rupees(x.pending), color = Color.White, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color(0xFF352D45))) {
      Box(Modifier.fillMaxWidth(x.progress.coerceIn(0f, 1f)).fillMaxHeight().background(BrandSweep))
    }
    Row {
      Text("Received ${rupees(x.collected)}", Modifier.weight(1f), color = Color.White)
      if (note.isNotBlank()) Text(note, color = soft)
    }
    Text(moneyNote(x), color = Color.White, fontWeight = FontWeight.Bold)
    Text("Rent ${rupees(x.rent - x.freight)}${freightNote(x.freight)}  ·  Coolie ${rupees(x.coolie)}${if (x.old > 0) "  ·  Old ${rupees(x.old)}" else ""}${lessNote(x.less)}",
      color = soft, style = MaterialTheme.typography.bodySmall)
  }
}

/** Previous / next arrows around a title. */
@Composable fun Stepper(title: String, sub: String, previous: String, next: String, onPrevious: () -> Unit,
                        onNext: () -> Unit, onTitle: (() -> Unit)? = null) =
  Row(verticalAlignment = Alignment.CenterVertically) {
    IconButton(onPrevious) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, previous) }
    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
      .then(if (onTitle == null) Modifier else Modifier.clickable(onClick = onTitle)).padding(vertical = 4.dp),
      horizontalAlignment = Alignment.CenterHorizontally) {
      Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
      if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    IconButton(onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, next) }
  }

fun dayName(ui: Ui): String {
  val d = LocalDate.parse(ui.date)
  val today = LocalDate.now()
  return when (d) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> d.format(DateTimeFormatter.ofPattern("d MMM", ui.locale))
  }
}

/** Swipe to the right for the day before, to the left for the day after. */
fun Modifier.daySwipe(ui: Ui) = pointerInput(ui.date) {
  var dragged = 0f
  detectHorizontalDragGestures(onDragStart = { dragged = 0f }, onDragEnd = {
    val step = if (dragged > 60.dp.toPx()) -1L else if (dragged < -60.dp.toPx()) 1L else 0L
    if (step != 0L) ui.setDate(LocalDate.parse(ui.date).plusDays(step).toString())
  }) { _, amount -> dragged += amount }
}

@Composable fun DateBar(ui: Ui) {
  var open by rememberSaveable { mutableStateOf(false) }
  val d = LocalDate.parse(ui.date)
  Stepper(dayName(ui), ui.day(ui.date), "Previous day", "Next day",
    { ui.setDate(d.minusDays(1).toString()) }, { ui.setDate(d.plusDays(1).toString()) }) { open = true }
  if (open) CalendarDialog(ui) { open = false }
}

fun open(context: Context, action: String, uri: String) {
  runCatching { context.startActivity(Intent(action, Uri.parse(uri))) }
    .onFailure { Toast.makeText(context, "No app can open this", Toast.LENGTH_SHORT).show() }
}

fun share(context: Context, text: String) {
  val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
  runCatching { context.startActivity(Intent.createChooser(send, null)) }
}

/** Whether a list is in time order, remembered for each list by its [key]. */
@Composable fun rememberByTime(key: String): Pair<Boolean, (Boolean) -> Unit> {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("ui", Context.MODE_PRIVATE) }
  var byTime by remember(key) { mutableStateOf(prefs.getBoolean("byTime_$key", false)) }
  return byTime to { it: Boolean -> byTime = it; prefs.edit().putBoolean("byTime_$key", it).apply() }
}

/** The search box with the sort order beside it, so sorting takes no line of its own. */
@Composable fun SearchSortRow(label: String, query: String, setQuery: (String) -> Unit, searchable: Boolean,
                              sortable: Boolean, byTime: Boolean, setByTime: (Boolean) -> Unit) =
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    verticalAlignment = Alignment.CenterVertically) {
    if (searchable) Box(Modifier.weight(1f)) { SearchField(label, query, setQuery) }
    if (sortable) SortButton(byTime, setByTime)
  }

/** Shows the order in use; tap it to choose the other. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SortButton(byTime: Boolean, set: (Boolean) -> Unit, modifier: Modifier = Modifier.height(56.dp),
                           color: Color = MaterialTheme.colorScheme.surfaceContainer) {
  var open by remember { mutableStateOf(false) }
  val order = if (byTime) "Time" else "Name"
  Box {
    Surface({ open = true }, modifier.semantics { contentDescription = "Sort by $order" },
      shape = CircleShape, color = color) {
      Row(Modifier.fillMaxHeight().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(order, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Icon(Icons.Filled.ArrowDropDown, null)
      }
    }
    DropdownMenu(open, { open = false }) {
      listOf(false to "Sort by name", true to "Sort by time").forEach { (time, text) ->
        DropdownMenuItem({ Text(text) }, { set(time); open = false },
          trailingIcon = { if (time == byTime) Icon(Icons.Filled.Check, "Selected") })
      }
    }
  }
}

/** Rent and freight added up, small, under the rent to freight boxes in a row of four. */
@Composable fun RentFreightTotal(total: Long) {
  if (total <= 0) return
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Surface(Modifier.weight(3f), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
      Text("Rent + Freight ${rupees(total)}", Modifier.padding(horizontal = 4.dp, vertical = 4.dp), textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.weight(1f))
  }
}
