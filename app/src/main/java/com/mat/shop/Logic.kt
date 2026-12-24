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

data class Totals(val rent: Long = 0, val coolie: Long = 0, val received: Long = 0, val pending: Long = 0, val wallet: Long = 0) {
  val due: Long get() = rent + coolie
  /** Share of the due amount already collected, 0..1. Extra money does not count twice. */
  val progress: Float get() = if (due == 0L) 0f else (due - pending).toFloat() / due
}

/** A day entry with no amounts needs rent and coolie before money can be collected. */
fun entryPage(e: Entry) = if (total(e.rent, e.coolie) == 0L && e.received == 0L) "pay" else "collect"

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
