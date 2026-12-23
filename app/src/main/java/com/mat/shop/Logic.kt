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
