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
  val advance: Long = 0,
  /** The freight inside [rent]. */
  val freight: Long = 0) {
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
/** [Entry.rent] without the freight, and the two after their less. */
val Entry.baseRent get() = maxOf(0L, rent - freight)
val Entry.netFreight get() = maxOf(0L, freight - freightLess)
val Entry.netBaseRent get() = maxOf(0L, netRent - netFreight)
fun freightNote(freight: Long) = if (freight > 0) " · Freight ${rupees(freight)}" else ""
/** Makes the freight [value]; the rent beside it stays as it was. An amount that was only filled
 *  from money is not the shop's rent, so it is dropped. */
fun withFreight(e: Entry, value: Long): Entry {
  if (value == e.freight) return e
  val auto = filled(e.rentExpr)
  val base = if (auto) 0L else e.baseRent
  return e.copy(rent = base + value, freight = value, freightLess = minOf(e.freightLess, value),
    rentLess = e.rentLess - e.freightLess + minOf(e.freightLess, value), rentExpr = if (auto) "" else e.rentExpr)
}
/** Keeps the freight inside the rent, and its less inside the rent's less. */
fun withFreightInRange(e: Entry): Entry {
  val rentLess = minOf(e.rentLess, e.rent)
  val freight = e.freight.coerceIn(0L, e.rent)
  val least = maxOf(0L, rentLess - (e.rent - freight))
  val freightLess = e.freightLess.coerceIn(least, maxOf(least, minOf(freight, rentLess)))
  return e.copy(rentLess = rentLess, freight = freight, freightLess = freightLess,
    rentExpr = if (freight > 0 && filled(e.rentExpr)) "" else e.rentExpr)
}
/** The entries a settlement of [date] closes. Without [split] only fully paid shops close. */
fun closingEntries(all: List<Entry>, date: String, split: Boolean = true) =
  all.filter { it.bookDay == date && it.page == 0 && !it.inSet && (if (split) it.inPaid else it.settled) }
/** The cash in hand for [closing]: no GPay, no earnings, less what the workers took. */
fun cashToSettle(closing: List<Entry>, advance: Long): Long {
  val cash = closing.sumOf { it.chargeMoney - it.chargeGpay }
  return cash - advance
}
/** The amount typed for a settlement may differ from the cash by this much. */
const val SETTLE_MARGIN = 100L
fun matchesCash(typed: Long, cash: Long) = kotlin.math.abs(typed - maxOf(0L, cash)) <= SETTLE_MARGIN
/** What an undone settlement was typed above or below its cash, kept for the next one. */
fun typedDifference(handed: Long, cash: Long) = (handed - maxOf(0L, cash)).coerceIn(-SETTLE_MARGIN, SETTLE_MARGIN)
/** The amount of a settlement that is not typed: the cash, with what was remembered. */
fun settleAmount(cash: Long, difference: Long) = maxOf(0L, maxOf(0L, cash) + difference)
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
/** Money for the rent fills the rent first, then the freight. */
val Entry.paidBaseRent get() = minOf(paidRent, netBaseRent)
val Entry.paidFreight get() = paidRent - paidBaseRent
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
data class OldPart(val date: String, val rent: Long, val coolie: Long, val wallet: Long = 0,
  /** The freight inside [rent]. */
  val freight: Long = 0)
fun readParts(text: String) = text.split(';').mapNotNull {
  val p = it.split(':')
  if (p.size !in 4..5) null else OldPart(p[0], p[1].toLongOrNull() ?: 0L, p[2].toLongOrNull() ?: 0L, p[3].toLongOrNull() ?: 0L,
    p.getOrNull(4)?.toLongOrNull() ?: 0L)
}
/** One part for each day, oldest first. */
fun mergeParts(parts: List<OldPart>) = parts.groupBy { it.date }.toSortedMap().map { (date, l) ->
  OldPart(date, l.sumOf { it.rent }, l.sumOf { it.coolie }, l.sumOf { it.wallet }, l.sumOf { it.freight })
}.filter { it.rent > 0 || it.coolie > 0 || it.wallet > 0 }
fun writeParts(parts: List<OldPart>) = mergeParts(parts).joinToString(";") { "${it.date}:${it.rent}:${it.coolie}:${it.wallet}" + if (it.freight > 0) ":${it.freight}" else "" }
/** The unpaid old balance of [e], day by day. Payments clear the oldest days first, so what is
 *  left is matched from the newest day back. An amount typed in later has no day of its own, so it joins
 *  a carried day; only a balance with no carried day at all has an empty date. */
fun oldDays(e: Entry): List<OldPart> {
  val paidRent = minOf(e.paidOld, e.oldRent)
  var rent = e.oldRent - paidRent
  var coolie = e.oldCoolie - (e.paidOld - paidRent)
  var wallet = e.walletAmount - e.paidWallet
  val dated = mergeParts(readParts(e.oldParts)).asReversed().map {
    val p = OldPart(it.date, minOf(it.rent, rent), minOf(it.coolie, coolie), minOf(it.wallet, wallet), minOf(it.freight, it.rent, rent))
    rent -= p.rent; coolie -= p.coolie; wallet -= p.wallet
    p
  }.filter { it.rent > 0 || it.coolie > 0 || it.wallet > 0 }.toMutableList()
  // rent typed in goes beside the newest day that has none, and the same for coolie
  fun join(amount: Long, missing: (OldPart) -> Boolean, add: (OldPart) -> OldPart): Long {
    if (amount <= 0 || dated.isEmpty()) return amount
    val i = dated.indexOfFirst(missing).coerceAtLeast(0) // newest first
    dated[i] = add(dated[i])
    return 0
  }
  val looseRent = join(rent, { it.rent == 0L }) { it.copy(rent = it.rent + rent) }
  val looseCoolie = join(coolie, { it.coolie == 0L }) { it.copy(coolie = it.coolie + coolie) }
  return mergeParts(dated + OldPart("", looseRent, looseCoolie))
}
/** What one shop was charged for one day. [pending] is still to be collected, [settledOn] the days of the
 *  settlements that closed it, [entry] the row that holds it. An empty [date] is old money with no known day.
 *  [aside] is the part of [pending] in the set list, by worker; worker 0 is the set list itself. */
data class ShopDay(val date: String, val month: String, val rent: Long, val coolie: Long, val pending: Long,
  val settledOn: List<String>, val entry: Entry, val freight: Long = 0,
  val aside: Map<Long, Long> = emptyMap())

/** A shop's charges day by day, oldest first. A day carried forward is read from the old balance holding it. */
fun shopDays(entries: List<Entry>): List<ShopDay> {
  val pieces = entries.flatMap { e ->
    val closed = if (e.page > 0 && e.received > 0) listOf(e.bookDay) else emptyList()
    fun piece(date: String, rent: Long, coolie: Long, pending: Long, freight: Long) =
      ShopDay(date, date.ifEmpty { e.date }.take(7), rent, coolie, pending, closed, e, freight,
        if (e.inSet && pending > 0) mapOf(e.workerId to pending) else emptyMap())
    // the old amounts as charged, then what of them is unpaid
    val unpaid = oldDays(e).associateBy { it.date }
    val old = oldDays(e.copy(received = 0, deposit = 0)).map {
      val u = unpaid[it.date]
      piece(it.date, it.rent, it.coolie, (u?.rent ?: 0L) + (u?.coolie ?: 0L), it.freight)
    }
    old + piece(e.date, e.netRent, e.netCoolie, (e.netRent - e.paidRent) + (e.netCoolie - e.paidCoolie), e.netFreight)
  }.filter { it.rent + it.coolie > 0 }
  return pieces.groupBy { it.month to it.date }.values.map { day ->
    ShopDay(day[0].date, day[0].month, day.sumOf { it.rent }, day.sumOf { it.coolie }, day.sumOf { it.pending },
      day.flatMap { it.settledOn }.distinct().sorted(),
      day.maxWith(compareBy<ShopDay> { it.entry.date }.thenBy { !it.entry.inSet }).entry, day.sumOf { it.freight },
      day.flatMap { it.aside.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() })
  }.sortedWith(compareBy<ShopDay> { it.month }.thenBy { it.date })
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
  val target = p.copy(rent = rent, coolie = coolie, freight = p.freight + own.sumOf { it.freight },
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
    maxOf(0L, e.walletAmount - e.paidWallet - carriedDays.sumOf { it.wallet }), e.netFreight - e.paidFreight)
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
  return Rolled(e.copy(balance = pending(e.due, e.received), freight = e.paidFreight + e.freightLess, rent = rent, coolie = coolie, oldRent = paidOldRent, oldCoolie = paidOldCoolie,
    deposit = e.paidWallet, carried = "", oldParts = "", heldOn = "", rentExpr = expr(e.rentExpr, e.rent, rent),
    coolieExpr = expr(e.coolieExpr, e.coolie, coolie)), moved)
}
/** Undo of a settlement that split [part] from its balance: the paid part and what is left, [rest], become
 *  one entry again. With [wasBalance] the part was itself a balance, so the old amounts stay old. */
fun joinBack(part: Entry, rest: Entry, wasBalance: Boolean): Entry {
  val (own, older) = readParts(rest.oldParts).partition { it.date == part.date && !wasBalance }
  val ownRent = minOf(own.sumOf { it.rent }, rest.oldRent)
  val ownCoolie = minOf(own.sumOf { it.coolie }, rest.oldCoolie)
  val rent = part.rent + rest.rent + ownRent
  val coolie = part.coolie + rest.coolie + ownCoolie
  fun expr(was: String, before: Long, now: Long) = if (now == before) was else if (now == 0L) "" else "$now"
  return rest.copy(page = 0, balance = 0, rent = rent, coolie = coolie,
    freight = part.freight + rest.freight + minOf(own.sumOf { it.freight }, ownRent), freightLess = part.freightLess + rest.freightLess,
    oldRent = part.oldRent + rest.oldRent - ownRent, oldCoolie = part.oldCoolie + rest.oldCoolie - ownCoolie,
    oldParts = writeParts(older), deposit = part.deposit + rest.deposit,
    received = part.received + rest.received, gpay = part.gpay + rest.gpay,
    rentLess = part.rentLess + rest.rentLess, coolieLess = part.coolieLess + rest.coolieLess,
    rentExpr = expr(part.rentExpr, part.rent, rent), coolieExpr = expr(part.coolieExpr, part.coolie, coolie),
    receivedExpr = listOf(part.receivedExpr, rest.receivedExpr).filter { it.isNotEmpty() }.joinToString("+"),
    note = rest.note.ifEmpty { part.note }, paidOn = part.paidOn.ifEmpty { rest.paidOn })
}
/** For a shop paid in part, going to the set list: what was paid stays where it is, and only what is
 *  pending becomes a row of its own at [page], below zero so it never meets the running account or a
 *  settlement. Null when nothing is paid or nothing is pending, so the whole entry moves. */
fun splitForSet(e: Entry, page: Int, on: String): Pair<Entry, Entry>? {
  if (e.page != 0 || e.received == 0L || pending(e.due, e.received) == 0L) return null
  val paid = rollOver(e, null, e.date).source!!.copy(balance = 0)
  val paidOldRent = minOf(e.paidOld, e.oldRent)
  val aside = Entry(e.date, e.shopId, page = page, inSet = true, setOn = on, note = e.note,
    rent = e.netRent - e.paidRent, coolie = e.netCoolie - e.paidCoolie, freight = e.netFreight - e.paidFreight,
    oldRent = e.oldRent - paidOldRent, oldCoolie = e.oldCoolie - (e.paidOld - paidOldRent),
    deposit = e.walletAmount - e.paidWallet, oldParts = writeParts(oldDays(e)))
  return paid to aside
}
/** Puts a set aside balance back beside what was already paid, in the running account [run]. */
fun mergeBack(run: Entry?, aside: Entry): Entry {
  if (run == null) return aside.copy(page = 0, inSet = false, setOn = "", workerId = 0)
  fun expr(was: String, added: Long, now: Long) = if (added == 0L) was else if (filled(was)) filledExpr(now) else ""
  return run.copy(inSet = false, setOn = "", carried = "", workerId = 0,
    rentLess = run.rentLess + aside.rentLess, coolieLess = run.coolieLess + aside.coolieLess,
    freightLess = run.freightLess + aside.freightLess,
    rent = run.rent + aside.rent, coolie = run.coolie + aside.coolie, freight = run.freight + aside.freight,
    rentExpr = expr(run.rentExpr, aside.rent, run.rent + aside.rent),
    coolieExpr = expr(run.coolieExpr, aside.coolie, run.coolie + aside.coolie),
    oldRent = run.oldRent + aside.oldRent, oldCoolie = run.oldCoolie + aside.oldCoolie,
    deposit = run.deposit + aside.deposit, oldParts = writeParts(readParts(run.oldParts) + readParts(aside.oldParts)),
    note = run.note.ifEmpty { aside.note })
}
/** The coolie collected that was charged for the very day it was collected on. Everything else
 *  collected is rent or old money. */
val Entry.todayCoolie: Long get() {
  if (date != bookDay) return 0
  // a balance left by a settlement on the same day is kept as old, but it is still that day's coolie
  val charged = oldDays(copy(received = 0, deposit = 0)).filter { it.date == date }.sumOf { it.coolie }
  val unpaid = oldDays(this).filter { it.date == date }.sumOf { it.coolie }
  return paidCoolie + maxOf(0L, charged - unpaid)
}
/** How much of the balance left when [e] was closed is still to be collected. [rows] are all entries,
 *  wherever the balance has been moved since. */
fun balanceLeft(e: Entry, rows: List<Entry>): Long = if (e.balance == 0L) 0L else minOf(e.balance,
  rows.filter { it.shopId == e.shopId && it.date >= e.date }.sumOf { row ->
    if (row.date == e.date) pending(row.due, row.received)
    else oldDays(row).filter { it.date.isNotEmpty() && it.date <= e.date }.sumOf { it.rent + it.coolie }
  })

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
  rentLess = 0, coolieLess = 0, freightLess = 0, balance = 0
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

/** The boxes changed by hand for one shop in a payment over several shops. Null = not touched. */
data class PayInput(val total: Long? = null, val rent: Long? = null, val coolie: Long? = null, val old: Long? = null,
  val earnings: Long? = null, val rentLess: Long = 0, val coolieLess: Long = 0,
  val freight: Long? = null, val freightLess: Long = 0)
/** What the boxes show, and the entry to save. */
/** [rent] is without the freight. */
data class PayPlan(val total: Long, val old: Long, val rent: Long, val coolie: Long, val earnings: Long, val after: Entry,
  val freight: Long = 0)

/** One shop's payment. The total starts as everything it owes, so a rent or coolie lowered by hand
 *  leaves the difference in earnings. A typed total pays the old amount, the rent, the coolie and then
 *  the earnings, and fills the charge that was never set. A less box gives that money up. */
fun payPlan(e: Entry, input: PayInput, byGpay: Boolean): PayPlan {
  val dueOld = e.old - e.paidOld
  val dueRent = e.netRent - e.paidRent
  val dueCoolie = e.netCoolie - e.paidCoolie
  val dueEarn = maxOf(0L, e.walletAmount - e.paidWallet)
  val dueBase = e.netBaseRent - e.paidBaseRent
  val dueFreight = e.netFreight - e.paidFreight
  val lessBase = minOf(input.rentLess, dueBase)
  val lessFreight = minOf(input.freightLess, dueFreight)
  val lessRent = lessBase + lessFreight
  val lessCoolie = minOf(input.coolieLess, dueCoolie)
  var base = input.rent ?: (dueBase - lessBase)
  var freight = input.freight ?: (dueFreight - lessFreight)
  var coolie = input.coolie ?: (dueCoolie - lessCoolie)
  var old = input.old ?: dueOld
  val wanted = input.earnings ?: dueEarn
  val total = input.total ?: maxOf(old + dueRent - lessRent + dueCoolie - lessCoolie + wanted, old + base + freight + coolie + wanted)
  val open = openSide(e.rent, e.coolie, e.rentExpr, e.coolieExpr)
  var fillRent = 0L
  var fillCoolie = 0L
  if (input.total != null) {
    old = input.old ?: minOf(dueOld, total)
    // the rent is paid first, then the freight
    base = input.rent ?: minOf(base, maxOf(0L, total - old))
    freight = input.freight ?: minOf(freight, maxOf(0L, total - old - base))
    coolie = input.coolie ?: minOf(coolie, maxOf(0L, total - old - base - freight))
    val spare = maxOf(0L, total - old - base - freight - coolie - wanted)
    if (open == 1 && input.coolie == null && lessCoolie == 0L && e.coolieLess == 0L) fillCoolie = spare
    if (open == 0 && input.rent == null && input.freight == null && lessRent == 0L && e.rentLess == 0L) fillRent = spare
    base += fillRent
    coolie += fillCoolie
  }
  val rentLess = e.rentLess + lessRent
  val coolieLess = e.coolieLess + lessCoolie
  val freightLess = e.freightLess + lessFreight
  // a charge typed by hand becomes this shop's charge for the day
  val newFreight = input.freight?.let { e.paidFreight + it + freightLess } ?: e.freight
  val newBase = input.rent?.let { e.paidBaseRent + it + rentLess - freightLess } ?: (e.baseRent + fillRent)
  val newRent = newBase + newFreight
  val newCoolie = input.coolie?.let { e.paidCoolie + it + coolieLess } ?: (e.coolie + fillCoolie)
  fun expr(was: String, before: Long, now: Long, fill: Long) =
    if (fill > 0) filledExpr(now) else if (now == before) was else if (now == 0L) "" else "$now"
  val after = e.copy(
    rent = newRent, coolie = newCoolie, rentLess = rentLess, coolieLess = coolieLess,
    freight = newFreight, freightLess = freightLess,
    rentExpr = expr(e.rentExpr, e.baseRent, newBase, fillRent), coolieExpr = expr(e.coolieExpr, e.coolie, newCoolie, fillCoolie),
    deposit = input.earnings?.let { e.paidWallet + it } ?: e.deposit,
    received = e.received + total, gpay = e.gpay + (if (byGpay) total else 0L),
    receivedExpr = if (total == 0L) e.receivedExpr else if (e.received == 0L) "$total"
      else "${e.receivedExpr.ifEmpty { e.received.toString() }}+$total")
  return PayPlan(total, old, base, coolie, after.paidWallet - e.paidWallet, after, freight)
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

/** What was typed over a set aside entry. [rent] is without freight and [rentLess] without the freight's
 *  less. Null leaves that box as it is. */
data class AsideEdit(val rent: Long? = null, val freight: Long? = null, val coolie: Long? = null, val earnings: Long? = null,
  val rentLess: Long? = null, val freightLess: Long? = null, val coolieLess: Long? = null)

fun editAsideEntry(e: Entry, x: AsideEdit): Entry {
  val freight = x.freight ?: e.freight
  // an amount filled from money starts again from nothing under a freight, as on the collect page
  val base = x.rent ?: if (freight > 0 && filled(e.rentExpr)) 0L else e.baseRent
  val coolie = x.coolie ?: e.coolie
  val baseLess = minOf(x.rentLess ?: (e.rentLess - e.freightLess), base)
  val freightLess = minOf(x.freightLess ?: e.freightLess, freight)
  return e.copy(rent = base + freight, freight = freight, coolie = coolie,
    rentLess = baseLess + freightLess, freightLess = freightLess,
    coolieLess = minOf(x.coolieLess ?: e.coolieLess, coolie), deposit = x.earnings ?: e.deposit,
    rentExpr = if (x.rent == null) e.rentExpr else if (x.rent == 0L) "" else "${x.rent}",
    coolieExpr = if (x.coolie == null) e.coolieExpr else if (x.coolie == 0L) "" else "${x.coolie}")
}

/** When each shop of a day was first saved: the order it was typed in. [logs] are oldest first.
 *  A deleted entry written again counts from the new save. */
fun savedTimes(logs: List<Log>): Map<Pair<String, Long>, Long> {
  val first = mutableMapOf<Pair<String, Long>, Long>()
  for (l in logs) {
    if (l.text.startsWith("Deleted")) first.remove(l.date to l.shopId)
    else if (l.text.startsWith("Saved") && l.date to l.shopId !in first) first[l.date to l.shopId] = l.time
  }
  return first
}
private val receivedInLog = Regex("received ₹(\\d+)")
/** When the money of each shop of a day came to be [received]: the order it was paid in. Saving the
 *  entry again with the same money does not move it. [logs] are oldest first. */
fun paidTimes(logs: List<Log>, received: (Pair<String, Long>) -> Long?): Map<Pair<String, Long>, Long> {
  val since = mutableMapOf<Pair<String, Long>, Long>()
  for (l in logs) {
    if (!l.text.startsWith("Saved")) continue
    val key = l.date to l.shopId
    if (receivedInLog.find(l.text)?.groupValues?.get(1)?.toLongOrNull() != received(key)) since.remove(key)
    else if (key !in since) since[key] = l.time
  }
  return since
}
/** By name, or by [time] with the earliest first; one with no time goes last, by name. */
fun <T> inOrder(list: List<T>, byTime: Boolean, name: (T) -> String, time: (T) -> Long?): List<T> =
  if (!byTime) list.sortedBy { name(it).lowercase() }
  else list.sortedWith(compareBy<T> { time(it) ?: Long.MAX_VALUE }.thenBy { name(it).lowercase() })
