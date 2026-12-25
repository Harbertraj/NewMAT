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

data class Totals(val rent: Long = 0, val coolie: Long = 0, val received: Long = 0, val pending: Long = 0, val wallet: Long = 0, val less: Long = 0, val gpay: Long = 0) {
  /** Money received that was not GPay. */
  val cash: Long get() = received - gpay
  val due: Long get() = rent + coolie
  /** Share of the due amount already collected, 0..1. Extra money does not count twice. */
  val progress: Float get() = if (due == 0L) 0f else (due - pending).toFloat() / due
}

val Entry.netRent get() = maxOf(0L, rent - rentLess)
val Entry.netCoolie get() = maxOf(0L, coolie - coolieLess)
val Entry.due get() = netRent + netCoolie
val Entry.less get() = rent + coolie - due
/** Money in the wallet: paid above the due, plus money put straight into the wallet. */
val Entry.walletAmount get() = extra(due, received) + deposit
/** Everything that came in, and the GPay part of it. */
val Entry.money get() = received + deposit
val Entry.gpayMoney get() = gpay + depositGpay
fun gpayNote(gpay: Long) = if (gpay > 0) " · GPay ${rupees(gpay)}" else ""
fun moneyNote(x: Totals) = "Cash ${rupees(x.cash)} · GPay ${rupees(x.gpay)}"

/** The GPay part after an amount changes from [old] to [new]; [useGpay] says how the difference moved. */
private fun gpayPart(gpay: Long, old: Long, new: Long, useGpay: Boolean) =
  (if (useGpay) gpay + new - old else gpay).coerceIn(0L, new)

/** Makes the wallet of this entry [value]. A fully paid shop's extra changes what was received;
 *  otherwise the money sits in the wallet and rent and coolie stay pending. */
fun withWallet(e: Entry, value: Long, useGpay: Boolean): Entry {
  if (value == e.walletAmount) return e
  val full = e.received > 0 && e.received >= e.due
  val received = if (full) e.due + maxOf(0L, value - e.deposit) else e.received
  val deposit = if (full) minOf(e.deposit, value) else value
  return e.copy(received = received, receivedExpr = if (received == e.received) e.receivedExpr else "",
    gpay = gpayPart(e.gpay, e.received, received, useGpay),
    deposit = deposit, depositGpay = gpayPart(e.depositGpay, e.deposit, deposit, useGpay))
}
/** Nothing left to collect, by money or by less. */
val Entry.settled get() = received >= due && (received > 0 || less > 0)
/** Money received pays the rent first, then the coolie. */
val Entry.paidRent get() = minOf(received, netRent)
val Entry.paidCoolie get() = minOf(received - paidRent, netCoolie)
/** Listed under Paid: fully settled, or some money has come in. */
val Entry.inPaid get() = settled || received > 0
fun lessNote(less: Long) = if (less > 0) " · Less ${rupees(less)}" else ""
/** Earlier days' money still pending that has not been decided for [today]. */
fun toAsk(all: List<Entry>, today: String) =
  all.filter { it.date < today && !it.inSet && it.carried != today && pending(it.due, it.received) > 0 }

/** A day entry with no amounts needs rent and coolie before money can be collected. */
fun entryPage(e: Entry) = if (total(e.rent, e.coolie) == 0L && e.received == 0L) "pay" else "collect"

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

/** The entry as it was before any money came in. Sides filled from that money empty again. */
fun unpaid(e: Entry) = e.copy(received = 0, receivedExpr = "", gpay = 0, rentLess = 0, coolieLess = 0,
  rent = if (filled(e.rentExpr)) 0 else e.rent, rentExpr = if (filled(e.rentExpr)) "" else e.rentExpr,
  coolie = if (filled(e.coolieExpr)) 0 else e.coolie, coolieExpr = if (filled(e.coolieExpr)) "" else e.coolieExpr)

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

/** Indian grouping: the last three digits, then pairs. 1234567 -> ₹12,34,567 */
fun rupees(value: Long): String {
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
/** Shares out everything received. [wallet] is the part to hold back from the open side. */
fun split(rent: Long, coolie: Long, received: Long, open: Int, wallet: Long): Split {
  if (open == -1) return Split(rent, coolie, extra(total(rent, coolie), received))
  val fixed = if (open == 0) coolie else rent
  val spare = extra(fixed, received)
  val kept = wallet.coerceIn(0L, spare)
  return if (open == 0) Split(spare - kept, coolie, kept) else Split(rent, spare - kept, kept)
}
