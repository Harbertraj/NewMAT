package com.mat.shop

fun total(rent: Long, coolie: Long) = rent + coolie
fun pending(total: Long, received: Long) = maxOf(0L, total - received)
fun extra(total: Long, received: Long) = maxOf(0L, received - total)
/** 0 pending, 1 partly, 2 paid */
fun status(total: Long, received: Long) = if (received == 0L) 0 else if (received < total) 1 else 2

/** Whole rupees. Blank = 0. Returns null if invalid, negative or not a whole number. */
fun calc(input: String): Long? {
  val s = input.replace(" ", "").replace('×', '*').replace('÷', '/')
  if (s.isEmpty()) return 0
  if (!s.matches(Regex("\\d{1,9}([-+*/]\\d{1,9})*"))) return null
  return try {
    var sum = 0L
    for (term in Regex("[+-]?[^+-]+").findAll(s).map { it.value }) {
      val sign = if (term.startsWith("-")) -1 else 1
      val parts = Regex("[*/]?\\d+").findAll(term.trimStart('+', '-')).map { it.value }
      var v = 0L
      for (p in parts) v = when (p[0]) {
        '*' -> Math.multiplyExact(v, p.drop(1).toLong())
        '/' -> p.drop(1).toLong().let { d -> if (d == 0L || v % d != 0L) return null else v / d }
        else -> p.toLong()
      }
      sum = Math.addExact(sum, sign * v)
    }
    sum.takeIf { it >= 0 }
  } catch (e: ArithmeticException) { null }
}

data class Totals(val rent: Long = 0, val coolie: Long = 0, val received: Long = 0, val pending: Long = 0, val wallet: Long = 0, val less: Long = 0, val gpay: Long = 0,
  /** Wallet money asked from shops on top of rent and coolie. */
  val walletDue: Long = 0,
  /** Old rent and old coolie from earlier weeks. */
  val old: Long = 0,
  /** Earnings that have actually come in, and the part of them that came by GPay. */
  val earned: Long = 0, val earnedGpay: Long = 0,
  /** Money the workers took. It comes out of the cash only. */
  val advance: Long = 0) {
  val earnedCash: Long get() = earned - earnedGpay
  /** Rent, coolie and old money received: the earnings are never part of it. */
  val collected: Long get() = received - earned
  val gpayCollected: Long get() = gpay - earnedGpay
  val cash: Long get() = collected - gpayCollected - advance
  /** Rent, coolie and the old amounts: the wallet is never part of the total. */
  val due: Long get() = rent + coolie + old
  /** Share of the due amount already collected, 0..1. Extra money does not count twice. */
  val progress: Float get() = (due + walletDue).let { if (it == 0L) 0f else (it - pending).toFloat() / it }
}

val Entry.netRent get() = maxOf(0L, rent - rentLess)
val Entry.netCoolie get() = maxOf(0L, coolie - coolieLess)
/** Everything to collect from the shop: rent, coolie and the wallet ([Entry.deposit]). */
/** Old rent and old coolie still asked from the shop. Money received pays these first. */
val Entry.old get() = oldRent + oldCoolie
val Entry.due get() = netRent + netCoolie + old + deposit
val Entry.less get() = rent + coolie - netRent - netCoolie
/** The wallet of this entry: what was asked for it, or more if the shop paid above that. */
val Entry.walletAmount get() = maxOf(deposit, extra(netRent + netCoolie + old, received))
/** Only money that actually came in, and the GPay part of it. A wallet amount is not money until collected. */
val Entry.money get() = received
val Entry.gpayMoney get() = gpay
fun gpayNote(gpay: Long) = if (gpay > 0) " · GPay ${rupees(gpay)}" else ""
fun moneyNote(x: Totals) = "Cash ${rupees(x.cash)} · GPay ${rupees(x.gpayCollected)}" +
  if (x.advance > 0) "\n${workersSum(x)}" else ""
/** The cash sum written out: what came in, less what the workers took, and what is left. */
fun workersSum(x: Totals) = "Cash ${rupees(x.cash + x.advance)} − Workers ${rupees(x.advance)} = ${rupees(x.cash)}"

/** Makes the wallet of this entry [value]. It is added to what is to be collected. Lowering it below
 *  extra money already received corrects what was received. */
fun withWallet(e: Entry, value: Long): Entry {
  if (value == e.walletAmount) return e
  val net = e.netRent + e.netCoolie + e.old
  val received = if (value < extra(net, e.received)) net + value else e.received
  return e.copy(deposit = value, depositGpay = 0, received = received, gpay = minOf(e.gpay, received),
    receivedExpr = if (received == e.received) e.receivedExpr else "")
}
/** An entry from before the wallet became an amount to collect: the same change as database version 5. */
fun fromOldWallet(e: Entry) =
  if (e.deposit > 0 && e.received > 0)
    e.copy(received = e.received + e.deposit, gpay = e.gpay + e.depositGpay, receivedExpr = "", depositGpay = 0)
  else e.copy(depositGpay = 0)
/** Nothing left to collect, by money or by less. */
val Entry.settled get() = received >= due && (received > 0 || less > 0)
/** Money received pays the old amounts first, then the rent, then the coolie. */
val Entry.paidOld get() = minOf(received, old)
val Entry.paidRent get() = minOf(received - paidOld, netRent)
val Entry.paidCoolie get() = minOf(received - paidOld - paidRent, netCoolie)
/** The wallet money that has actually come in, after rent and coolie. */
val Entry.paidWallet get() = received - paidOld - paidRent - paidCoolie
/** Earnings are taken out of the cash first; only what the cash cannot cover counts against GPay. */
val Entry.paidWalletGpay get() = maxOf(0L, paidWallet - (received - gpay))
/** Money received towards old, rent and coolie: what every paid figure shows, earnings left out. */
val Entry.chargeMoney get() = received - paidWallet
val Entry.chargeGpay get() = gpay - paidWalletGpay
/** Listed under Paid: fully settled, or some money has come in. */
val Entry.inPaid get() = settled || received > 0
fun walletNote(wallet: Long) = if (wallet > 0) " · Earnings ${rupees(wallet)}" else ""
fun oldNote(rent: Long, coolie: Long) =
  (if (rent > 0) " · Old rent ${rupees(rent)}" else "") + (if (coolie > 0) " · Old coolie ${rupees(coolie)}" else "")
fun lessNote(less: Long) = if (less > 0) " · Less ${rupees(less)}" else ""
/** Earlier days' money still pending that has not reached [today]. One moved past today stays there. */
fun toAsk(all: List<Entry>, today: String) =
  all.filter { it.date < today && !it.inSet && it.carried <= today && it.heldOn < today && pending(it.due, it.received) > 0 }
enum class MoveKind { NEXT_DAY, TOMORROW, TODAY }
data class MoveDay(val kind: MoveKind, val date: String)
/** The days a pending balance can be moved to, from the day being viewed. [older] = it was entered before today. */
fun moveDays(viewed: String, today: String, older: Boolean): List<MoveDay> {
  fun after(d: String) = java.time.LocalDate.parse(d).plusDays(1).toString()
  if (viewed > today) return listOf(MoveDay(MoveKind.NEXT_DAY, after(viewed)))
  val next = if (viewed < today && after(viewed) < today) MoveDay(MoveKind.NEXT_DAY, after(viewed)) else null
  return listOfNotNull(next, MoveDay(MoveKind.TOMORROW, after(today)),
    if (older || viewed < today) MoveDay(MoveKind.TODAY, today) else null)
}
/** A pending entry after its balance has left it: [source] keeps only what was paid (null when nothing
 *  was), and [target] holds the balance as old rent and old coolie. */
data class Rolled(val source: Entry?, val target: Entry)

/** What one day still owes inside an old balance. An empty [date] is money whose day is not known. */
data class OldPart(val date: String, val rent: Long, val coolie: Long, val wallet: Long = 0)
fun readParts(text: String) = text.split(';').mapNotNull {
  val p = it.split(':')
  if (p.size != 4) null else OldPart(p[0], p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L, p[3].toLongOrNull() ?: 0L)
}
/** One part for each day, oldest first. */
fun mergeParts(parts: List<OldPart>) = parts.groupBy { it.date }.toSortedMap().map { (date, l) ->
  OldPart(date, l.sumOf { it.rent }, l.sumOf { it.coolie }, l.sumOf { it.wallet })
}.filter { it.rent > 0 || it.coolie > 0 || it.wallet > 0 }
fun writeParts(parts: List<OldPart>) = mergeParts(parts).joinToString(";") { "${it.date}:${it.rent}:${it.coolie}:${it.wallet}" }
/** The unpaid old balance of [e], day by day. Payments clear the oldest days first, so what is
 *  left is matched from the newest day back. Anything no day accounts for has an empty date. */
fun oldDays(e: Entry): List<OldPart> {
  val paidRent = minOf(e.paidOld, e.oldRent)
  var rent = e.oldRent - paidRent
  var coolie = e.oldCoolie - (e.paidOld - paidRent)
  var wallet = e.walletAmount - e.paidWallet
  val dated = mergeParts(readParts(e.oldParts)).asReversed().map {
    val p = OldPart(it.date, minOf(it.rent, rent), minOf(it.coolie, coolie), minOf(it.wallet, wallet))
    rent -= p.rent; coolie -= p.coolie; wallet -= p.wallet
    p
  }
  return mergeParts(dated + OldPart("", rent, coolie))
}
/** The reverse of [rollOver] by one day: the unpaid old balance of [e] goes to the day before it.
 *  That day's own share becomes its rent and coolie again; older days stay old there. */
fun rollBack(e: Entry, prior: Entry?, today: String): Rolled? {
  val to = java.time.LocalDate.parse(e.date).minusDays(1).toString()
  val days = oldDays(e)
  if (days.isEmpty()) return null
  val (own, older) = days.partition { it.date == to }
  val p = prior ?: Entry(to, e.shopId)
  val rent = p.rent + own.sumOf { it.rent }
  val coolie = p.coolie + own.sumOf { it.coolie }
  val wallet = days.sumOf { it.wallet }
  fun expr(old: String, before: Long, now: Long) = if (now == before) old else if (filled(old)) filledExpr(now) else ""
  val target = p.copy(rent = rent, coolie = coolie,
    rentExpr = expr(p.rentExpr, p.rent, rent), coolieExpr = expr(p.coolieExpr, p.coolie, coolie),
    oldRent = p.oldRent + older.sumOf { it.rent }, oldCoolie = p.oldCoolie + older.sumOf { it.coolie },
    deposit = p.deposit + wallet, oldParts = writeParts(readParts(p.oldParts) + older),
    note = p.note.ifEmpty { e.note }, carried = "", heldOn = today)
  val paidRent = minOf(e.paidOld, e.oldRent)
  val left = e.copy(oldRent = paidRent, oldCoolie = e.paidOld - paidRent,
    deposit = maxOf(0L, e.deposit - wallet), oldParts = "")
  val empty = total(left.rent, left.coolie) + left.old + left.deposit + left.received == 0L
  return Rolled(if (empty) null else left, target)
}
fun rollOver(e: Entry, target: Entry?, to: String): Rolled {
  val paidOldRent = minOf(e.paidOld, e.oldRent)
  val paidOldCoolie = e.paidOld - paidOldRent
  val t = target ?: Entry(to, e.shopId)
  val carriedDays = oldDays(e)
  val own = OldPart(e.date, e.netRent - e.paidRent, e.netCoolie - e.paidCoolie,
    maxOf(0L, e.walletAmount - e.paidWallet - carriedDays.sumOf { it.wallet }))
  val moved = t.copy(
    oldParts = writeParts(readParts(t.oldParts) + carriedDays + own), heldOn = "",
    oldRent = t.oldRent + (e.oldRent - paidOldRent) + (e.netRent - e.paidRent),
    oldCoolie = t.oldCoolie + (e.oldCoolie - paidOldCoolie) + (e.netCoolie - e.paidCoolie),
    deposit = t.deposit + (e.walletAmount - e.paidWallet),
    note = t.note.ifEmpty { e.note })
  if (e.received == 0L) return Rolled(null, moved)
  // what was given up stays recorded on the day it was given up
  val rent = e.paidRent + e.rentLess
  val coolie = e.paidCoolie + e.coolieLess
  fun expr(old: String, before: Long, now: Long) = if (now == before) old else if (filled(old)) filledExpr(now) else ""
  return Rolled(e.copy(rent = rent, coolie = coolie, oldRent = paidOldRent, oldCoolie = paidOldCoolie,
    deposit = e.paidWallet, carried = "", oldParts = "", heldOn = "", rentExpr = expr(e.rentExpr, e.rent, rent),
    coolieExpr = expr(e.coolieExpr, e.coolie, coolie)), moved)
}
/** The day whose set list shows this entry. */
fun setDay(e: Entry) = e.setOn.ifEmpty { e.date }

/** The day whose Paid list and settlement take this entry. */
val Entry.bookDay get() = paidOn.ifEmpty { date }
/** The payment day to store when [new] replaces [stored]: today for new money on an earlier day's entry. */
fun paidDay(new: Entry, stored: Entry?, today: String) = when {
  new.received == 0L -> ""
  new.received > (stored?.received ?: 0L) -> if (today > new.date) today else ""
  else -> new.paidOn
}
/** The settlement number for [date], free on every day an entry in [closing] comes from. */
fun nextPage(all: List<Entry>, date: String, closing: List<Entry>, advancePage: Int): Int {
  val days = closing.map { it.date }.toSet() + date
  return maxOf(all.filter { it.date in days || it.bookDay == date }.maxOfOrNull { it.page } ?: 0, advancePage) + 1
}

/** A day entry with no amounts needs rent and coolie before money can be collected. */
fun entryPage(e: Entry) = if (total(e.rent, e.coolie) == 0L && e.old == 0L && e.deposit == 0L && e.received == 0L) "pay" else "collect"

/** "1.10.0" is newer than "1.9.2". */
fun isNewer(latest: String, current: String): Boolean {
  fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
  val a = parts(latest); val b = parts(current)
  for (i in 0 until maxOf(a.size, b.size)) {
    val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
    if (d != 0) return d > 0
  }
  return false
}

/** The entry with its payment cleared. Rent and coolie, including amounts filled from that money, are kept. */
fun unpaid(e: Entry) = e.copy(
  received = 0, receivedExpr = "", gpay = 0, paidOn = "",
  // Reopen the full original charge. Keep the entered rent/coolie values and expressions;
  // clearing a payment must never erase the underlying amounts or carried old history.
  rentLess = 0, coolieLess = 0
)
/** Reopens a paid carried entry on [today] so it is visible in today's Pending list.
 *  Its original date and all rent/coolie/old amounts remain unchanged. */
fun reopenPaid(e: Entry, today: String) = unpaid(e).copy(carried = today)

/** The index letter of a name: A to Z, another script's first letter, or # for numbers and signs. */
fun indexLetter(name: String): String {
  val t = name.trim()
  if (t.isEmpty() || !Character.isLetter(t.codePointAt(0))) return "#"
  return String(Character.toChars(Character.toUpperCase(t.codePointAt(0))))
}
/** Where to scroll for [letter]: its first row, else the next letter that has one, else the last row.
 *  [anchors] pairs each row's letter with its position in the list. */
fun indexTarget(anchors: List<Pair<String, Int>>, letter: String): Int? =
  anchors.firstOrNull { it.first == letter }?.second
    ?: anchors.filter { it.first > letter }.minByOrNull { it.first }?.second
    ?: anchors.lastOrNull()?.second

/** Shares one payment over several shops: every rent first, then every coolie, then the wallets.
 *  Money still over fills the coolie that was never set (else such a rent), shared equally;
 *  with none of those it goes to the last shop's wallet. Returns the entries in the same order. */
fun payMany(list: List<Entry>, amount: Long, byGpay: Boolean): List<Entry> {
  if (list.isEmpty() || amount <= 0) return list
  val share = LongArray(list.size)
  var left = amount
  fun give(want: (Entry) -> Long) = list.forEachIndexed { i, e ->
    val n = minOf(left, want(e)); share[i] += n; left -= n
  }
  give { it.old - it.paidOld }
  give { it.netRent - it.paidRent }
  give { it.netCoolie - it.paidCoolie }
  give { it.walletAmount - it.paidWallet }
  fun openAt(side: Int) = list.indices.filter { i ->
    val e = list[i]
    openSide(e.rent, e.coolie, e.rentExpr, e.coolieExpr) == side && (if (side == 1) e.coolieLess else e.rentLess) == 0L
  }
  val coolieOpen = openAt(1)
  val rentOpen = if (coolieOpen.isEmpty()) openAt(0) else emptyList()
  val open = coolieOpen + rentOpen
  val filling = LongArray(list.size)
  if (left > 0 && open.isNotEmpty()) open.forEachIndexed { n, i ->
    filling[i] = left / open.size + (if (n < left % open.size) 1 else 0)
    share[i] += filling[i]
  } else share[list.lastIndex] += left
  return list.mapIndexed { i, e ->
    val got = share[i]
    if (got == 0L) e else {
      var x = e.copy(received = e.received + got, gpay = e.gpay + (if (byGpay) got else 0L),
        receivedExpr = if (e.received == 0L) "$got" else "${e.receivedExpr.ifEmpty { e.received.toString() }}+$got")
      val more = filling[i]
      if (more > 0 && i in coolieOpen) x = x.copy(coolie = e.coolie + more, coolieExpr = filledExpr(e.coolie + more))
      if (more > 0 && i in rentOpen) x = x.copy(rent = e.rent + more, rentExpr = filledExpr(e.rent + more))
      x
    }
  }
}

/** What one shop gets in a payment over several shops. With [lessRent] or [lessCoolie] a charge paid
 *  short is given up. Money above the charges fills the side that was never set, else it is wallet. */
fun payShop(e: Entry, rent: Long, coolie: Long, wallet: Long, lessRent: Boolean, lessCoolie: Boolean, byGpay: Boolean, old: Long = 0): Entry {
  val got = old + rent + coolie + wallet
  if (got <= 0) return e
  val dueRent = e.netRent - e.paidRent
  val dueCoolie = e.netCoolie - e.paidCoolie
  // money typed above one charge covers the other before anything counts as short
  var over = extra(dueRent, rent) + extra(dueCoolie, coolie)
  var shortRent = pending(dueRent, rent)
  var shortCoolie = pending(dueCoolie, coolie)
  minOf(over, shortRent).let { shortRent -= it; over -= it }
  minOf(over, shortCoolie).let { shortCoolie -= it }
  var x = e.copy(received = e.received + got, gpay = e.gpay + (if (byGpay) got else 0L),
    receivedExpr = if (e.received == 0L) "$got" else "${e.receivedExpr.ifEmpty { e.received.toString() }}+$got",
    rentLess = e.rentLess + (if (lessRent) shortRent else 0L),
    coolieLess = e.coolieLess + (if (lessCoolie) shortCoolie else 0L))
  val spare = extra(x.due, x.received)
  val open = openSide(e.rent, e.coolie, e.rentExpr, e.coolieExpr)
  if (spare > 0 && open == 1 && e.coolieLess == 0L) x = x.copy(coolie = x.coolie + spare, coolieExpr = filledExpr(x.coolie + spare))
  if (spare > 0 && open == 0 && e.rentLess == 0L) x = x.copy(rent = x.rent + spare, rentExpr = filledExpr(x.rent + spare))
  return x
}

/** Indian grouping: the last three digits, then pairs. 1234567 -> ₹12,34,567 */
fun rupees(value: Long): String {
  if (value < 0) return "-" + rupees(-value)
  val s = value.toString()
  if (s.length <= 3) return "₹$s"
  val head = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
  return "₹$head,${s.takeLast(3)}"
}

/** Length of the first visible letter: a Tamil letter keeps its vowel sign. */
fun initialLength(name: String): Int {
  if (name.isEmpty()) return 0
  var n = Character.charCount(name.codePointAt(0))
  while (n < name.length && Character.getType(name[n]).let {
      it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }) n++
  return n
}

/* When only rent or only coolie is set, money above it fills the other one. The filled
 * amount is stored as "0+N", so it is never mistaken for that shop's usual charge. */
fun filled(expr: String) = expr.startsWith("0+")
fun filledExpr(value: Long) = if (value == 0L) "" else "0+$value"
/** 0 = rent takes the extra, 1 = coolie takes it, -1 = both are set, so it goes to the wallet. */
fun openSide(rent: Long, coolie: Long, rentExpr: String, coolieExpr: String) = when {
  filled(rentExpr) || (rent == 0L && coolie > 0) -> 0
  filled(coolieExpr) || (coolie == 0L && rent > 0) -> 1
  else -> -1
}
data class Split(val rent: Long, val coolie: Long, val wallet: Long)
/** Shares out everything received. [wallet] is the wallet amount, kept apart from the open side. */
fun split(rent: Long, coolie: Long, received: Long, open: Int, wallet: Long): Split {
  if (open == -1) return Split(rent, coolie, maxOf(wallet, extra(total(rent, coolie), received)))
  val fixed = if (open == 0) coolie else rent
  val spare = extra(fixed + wallet, received)
  return if (open == 0) Split(spare, coolie, wallet) else Split(rent, spare, wallet)
}

/** The calculator screen: what is being typed, and the sum that "=" turned into it. */
data class Pad(val typed: String = "", val history: String = "") {
  /** The sum without a trailing sign. */
  val expr: String get() = typed.trimEnd('+', '-', '×', '÷')
  /** What gets stored: the full sum, even after "=" has replaced it with the answer. */
  val stored: String get() = if (history.isNotEmpty() && calc(history)?.toString() == typed) history else expr
}

private val sum = Regex("(\\d{1,9}[-+×÷])*\\d{1,9}")

/** One key of an ordinary calculator. */
fun press(p: Pad, key: String): Pad = when (key) {
  "C" -> Pad()
  "⌫" -> Pad(p.typed.dropLast(1))
  "=" -> calc(p.expr)?.toString().let { answer ->
    if (answer == null || answer.length > 9 || p.expr.all { it.isDigit() }) p else Pad(answer, p.expr)
  }
  "+", "-", "×", "÷" -> if (p.expr.isEmpty()) p else Pad(p.expr + key)
  else -> {
    // a digit after "=" starts a new sum
    var base = if (p.history.isNotEmpty()) "" else p.typed
    val last = base.takeLastWhile { it.isDigit() }
    if (last == "0") base = base.dropLast(1)
    val digits = if (key == "00" && (last.isEmpty() || last == "0")) "0" else key
    val next = base + digits
    if (next.matches(sum)) Pad(next) else p
  }
}

/** A number as contacts write it, "+91 98765-43210", down to what the phone box accepts. */
fun cleanPhone(raw: String) = raw.filter { it in '0'..'9' || it == '+' }
