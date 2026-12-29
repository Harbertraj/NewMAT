package com.mat.shop
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
  @Test fun pendingMovesOnByItself() {
    val e = Entry("2026-01-01", 1, rent = 100)
    assertEquals(listOf(e), toAsk(listOf(e), "2026-01-02"))
    assertEquals(0, toAsk(listOf(e.copy(carried = "2026-01-03")), "2026-01-02").size)
    assertEquals("2026-01-01", setDay(e)); assertEquals("2026-01-02", setDay(e.copy(setOn = "2026-01-02")))
  }
  @Test fun contactNumbers() { assertEquals("+919876543210", cleanPhone("+91 (98765) 432-10")) }
  private fun type(keys: String) = keys.split(' ').fold(Pad()) { p, k -> press(p, k) }
  @Test fun calculatorKeys() {
    assertEquals(Pad("6", "2×3"), type("2 × 3 =")); assertEquals("2×3", type("2 × 3 =").stored)
    assertEquals(Pad("7"), type("2 × 3 = 7")); assertEquals(Pad("6+4"), type("2 × 3 = + 4"))
    assertEquals(Pad("5÷0"), type("5 ÷ 0 =")); assertEquals(Pad("100+0"), type("1 00 + 00"))
    assertEquals(Pad("5"), type("0 5")); assertEquals(Pad(), type("2 C")); assertEquals("12", type("1 2 +").stored)
  }
  @Test fun workersComeOutOfCashOnly() {
    val x = totals(listOf(Entry("2026-01-01", 1, rent = 500, coolie = 200, received = 800, gpay = 100))).copy(advance = 250)
    assertEquals(350L, x.cash); assertEquals(100L, x.gpayCollected); assertEquals(700L, x.due); assertEquals(100L, x.wallet)
    assertEquals("-₹1,000", rupees(-1000))
    assertEquals("Cash ₹600 − Workers ₹250 = ₹350", workersSum(x))
  }
  @Test fun calculator() {
    assertEquals(170L, calc("150+20")); assertEquals(0L, calc(""))
    assertEquals(70L, calc("10+20×3")); assertNull(calc("5÷0")); assertNull(calc("2-5"))
  }
  @Test fun emptyIsZeroAndExtraGoesToWallet() {
    assertEquals(150L, total(calc("150")!!, calc("")!!))
    assertEquals(50L, extra(total(calc("")!!, 200), 250))
  }
  @Test fun money() {
    assertEquals(200L, total(150, 50)); assertEquals(50L, extra(200, 250))
    assertEquals(0L, pending(200, 250)); assertEquals(1, status(200, 100))
  }
  @Test fun dayTotals() {
    val x = totals(listOf(Entry("2026-01-01", 1, rent = 100, coolie = 50, received = 200),
      Entry("2026-01-01", 2, rent = 100, received = 40)))
    assertEquals(Totals(rent = 200, coolie = 50, received = 240, pending = 60, wallet = 50, earned = 50), x)
    assertEquals(0.76f, x.progress, 0.001f)
  }
  @Test fun rupeeGroupingAndInitials() {
    assertEquals("₹0", rupees(0)); assertEquals("₹999", rupees(999)); assertEquals("₹1,000", rupees(1000))
    assertEquals("₹12,34,567", rupees(1234567))
    assertEquals(1, initialLength("Ravi")); assertEquals(2, initialLength("மீனா")); assertEquals(0, initialLength(""))
  }
  @Test fun versionOrder() {
    assertTrue(isNewer("1.5.0", "1.4.0")); assertTrue(isNewer("1.10.0", "1.9.2"))
    assertFalse(isNewer("1.4.0", "1.4.0")); assertFalse(isNewer("1.3.0", "1.4.0"))
  }
  @Test fun deletingPaymentKeepsTheCharge() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 80, received = 180, receivedExpr = "180", coolieExpr = "0+80")
    assertEquals(Entry("2026-01-01", 1, rent = 100, coolie = 80, coolieExpr = "0+80"), unpaid(e))
  }
  @Test fun returningPaidOldEntryKeepsItsHistoryAndReopensIt() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 80, oldRent = 40,
      received = 220, receivedExpr = "220", paidOn = "2026-01-03", carried = "2026-01-08")
    val reopened = reopenPaid(e, "2026-01-04")
    assertEquals(0L, reopened.received)
    assertEquals("", reopened.paidOn)
    assertEquals("2026-01-04", reopened.carried)
    assertEquals("2026-01-01", reopened.date)
    assertEquals(listOf(reopened), toAsk(listOf(reopened), "2026-01-05"))
    assertEquals(40L, reopened.oldRent)
    assertEquals(100L, reopened.rent)
    assertEquals(80L, reopened.coolie)
    assertEquals(220L, pending(reopened.due, reopened.received))
    val lessPaid = unpaid(e.copy(received = 0, rentLess = 100))
    assertEquals(0L, lessPaid.rentLess)
    assertEquals(220L, pending(lessPaid.due, lessPaid.received))
  }
  @Test fun unpaidBalanceMovesToOld() {
    val r = rollOver(Entry("2026-01-01", 1, rent = 252, coolie = 90), null, "2026-01-02")
    assertEquals(null, r.source)
    assertEquals(252L, r.target.oldRent)
    assertEquals(90L, r.target.oldCoolie)
    assertEquals(0L, r.target.rent + r.target.coolie)
  }

  @Test fun onlyTheUnpaidPartMovesAndAddsUp() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 80, oldRent = 40, received = 90)
    val r = rollOver(e, Entry("2026-01-02", 1, rent = 10, oldCoolie = 5), "2026-01-02")
    assertEquals(50L, r.target.oldRent)
    assertEquals(85L, r.target.oldCoolie)
    assertEquals(10L, r.target.rent)
    assertEquals(0L, pending(r.source!!.due, r.source!!.received))
    assertEquals(90L, r.source!!.received)
  }

  @Test fun alphabetIndex() {
    assertEquals("R", indexLetter(" ravi")); assertEquals("#", indexLetter("7 Stars")); assertEquals("ம", indexLetter("மீனா"))
    val rows = listOf("A" to 1, "A" to 2, "M" to 3)
    assertEquals(1, indexTarget(rows, "A")); assertEquals(3, indexTarget(rows, "C")); assertEquals(3, indexTarget(rows, "Z"))
    assertNull(indexTarget(emptyList(), "A"))
  }
  @Test fun entryWithoutAmountsOpensEditor() {
    assertEquals("pay", entryPage(Entry("2026-01-01", 1)))
    assertEquals("collect", entryPage(Entry("2026-01-01", 1, rent = 100)))
  }
  @Test fun extraFillsTheSideThatIsNotSet() {
    assertEquals(Split(100, 500, 0), split(0, 500, 600, openSide(0, 500, "", ""), 0))
    assertEquals(Split(80, 500, 20), split(100, 500, 600, openSide(100, 500, "0+100", ""), 20))
    assertEquals(Split(500, 80, 20), split(500, 0, 600, openSide(500, 0, "", ""), 20))
    assertEquals(Split(0, 500, 0), split(0, 500, 300, 0, 0))
    assertEquals(Split(300, 200, 100), split(300, 200, 600, openSide(300, 200, "", ""), 0))
    assertEquals(Split(0, 500, 999), split(100, 500, 600, 0, 999))
  }
  @Test fun lessReducesTheDue() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 50, received = 130, rentLess = 20)
    assertEquals(130L, e.due); assertEquals(20L, e.less); assertTrue(e.settled)
    assertEquals(Totals(rent = 80, coolie = 50, received = 130, less = 20), totals(listOf(e)))
  }
  @Test fun moneyPaysRentFirst() {
    val e = Entry("2026-01-01", 1, rent = 450, coolie = 200, received = 500)
    assertEquals(450L, e.paidRent); assertEquals(50L, e.paidCoolie); assertTrue(e.inPaid); assertFalse(e.settled)
  }
  @Test fun asksOnlyUndecidedEarlierPending() {
    val a = Entry("2026-01-01", 1, rent = 100)
    val list = listOf(a, a.copy(shopId = 2, inSet = true), a.copy(shopId = 3, carried = "2026-01-02"), a.copy(shopId = 4, received = 100))
    assertEquals(listOf(a, list[2]), toAsk(list, "2026-01-02"))
  }
  @Test fun walletIsCollectedNotReceived() {
    val e = withWallet(Entry("2026-01-01", 1, rent = 45, coolie = 15), 10)
    assertEquals(0L, e.received); assertEquals(70L, e.due); assertFalse(e.inPaid)
    val x = totals(listOf(e))
    assertEquals(Totals(rent = 45, coolie = 15, pending = 70, wallet = 10, walletDue = 10), x)
    assertEquals(60L, x.due)
    val paid = e.copy(received = 70)
    assertTrue(paid.settled); assertEquals(10L, paid.paidWallet); assertEquals(60L, totals(listOf(paid)).cash)
  }
  @Test fun earningsAreNeitherCashNorGpay() {
    val mixed = totals(listOf(Entry("2026-01-01", 1, rent = 100, coolie = 50, received = 200, gpay = 100)))
    assertEquals(50L, mixed.cash); assertEquals(100L, mixed.gpayCollected); assertEquals(50L, mixed.earned)
    val allGpay = totals(listOf(Entry("2026-01-01", 1, rent = 100, coolie = 50, received = 200, gpay = 200)))
    assertEquals(0L, allGpay.cash); assertEquals(150L, allGpay.gpayCollected)
  }
  @Test fun walletStaysEditableWhenBothChargesAreSet() {
    val e = Entry("2026-01-01", 1, rent = 20, coolie = 50, received = 80, gpay = 80)
    assertEquals(10L, e.walletAmount)
    val more = withWallet(e, 15)
    assertEquals(80L, more.received); assertEquals(5L, pending(more.due, more.received))
    val less = withWallet(e, 5)
    assertEquals(75L, less.received); assertEquals(75L, less.gpay); assertTrue(less.settled)
  }
  @Test fun oldWalletMoneyIsNotLost() {
    val e = fromOldWallet(Entry("2026-01-01", 1, rent = 100, received = 50, deposit = 10, depositGpay = 10))
    assertEquals(60L, e.received); assertEquals(10L, e.gpay); assertEquals(50L, pending(e.due, e.received))
    assertEquals(0L, fromOldWallet(Entry("2026-01-01", 1, rent = 100, deposit = 10)).received)
  }
  @Test fun onePaymentFillsRentsThenCooliesThenWallet() {
    val a = Entry("2026-01-01", 1, rent = 100, coolie = 50)
    val b = Entry("2026-01-01", 2, rent = 200, coolie = 40, deposit = 10)
    assertEquals(listOf(100L, 200L), payMany(listOf(a, b), 300, false).map { it.received })
    assertEquals(listOf(150L, 220L), payMany(listOf(a, b), 370, false).map { it.received })
    val all = payMany(listOf(a, b), 420, true)
    assertEquals(listOf(150L, 270L), all.map { it.received }); assertEquals(30L, all[1].walletAmount); assertEquals(420L, totals(all).gpay)
  }
  @Test fun moneyOverFillsTheChargeThatWasNotSet() {
    val list = listOf(Entry("2026-01-01", 1, rent = 100), Entry("2026-01-01", 2, rent = 100), Entry("2026-01-01", 3, rent = 50, coolie = 50))
    val out = payMany(list, 351, false)
    assertEquals(listOf(26L, 25L, 50L), out.map { it.coolie }); assertEquals("0+26", out[0].coolieExpr)
    assertEquals(351L, out.sumOf { it.received }); assertEquals(0L, totals(out).wallet)
  }
  @Test fun aBoxTypedShortBecomesLess() {
    val e = Entry("2026-01-01", 1, rent = 500, coolie = 50)
    val x = payShop(e, 496, 50, 0, true, false, false)
    assertEquals(546L, x.received); assertEquals(4L, x.less); assertTrue(x.settled)
    val kept = payShop(e, 496, 50, 0, false, false, false)
    assertEquals(0L, kept.less); assertEquals(4L, pending(kept.due, kept.received))
    assertEquals(0L, payShop(e, 510, 40, 0, true, true, false).less)
    assertEquals(e, payShop(e, 0, 0, 0, true, true, false))
  }
  @Test fun cashAndGpayTotals() {
    val x = totals(listOf(Entry("2026-01-01", 1, rent = 200, coolie = 100, received = 300, gpay = 100)))
    assertEquals(200L, x.cash); assertEquals(100L, x.gpay); assertEquals(0L, x.pending)
    assertEquals(0L, unpaid(Entry("2026-01-01", 1, rent = 100, received = 100, gpay = 100)).gpay)
  }
  @Test fun payingManyShopsLeavesNoShortBalance() {
    // typed short: coolie 300 instead of 400
    val typed = payShop(Entry("2026-01-01", 1, rent = 300, coolie = 400), 300, 300, 0, true, true, false)
    assertEquals(100L, typed.less); assertTrue(typed.settled)
    // the amount ran out: what the last shop is short of is less too
    val list = listOf(Entry("2026-01-01", 1, rent = 100), Entry("2026-01-01", 2, rent = 200))
    val out = payMany(list, 280, false).mapIndexed { i, x -> payShop(list[i], x.paidRent, x.paidCoolie, 0, true, true, false) }
    assertEquals(listOf(0L, 20L), out.map { it.less }); assertTrue(out.all { it.settled })
  }
  @Test fun oldAmountsAreAskedAndPaidFirst() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 50, oldRent = 40, oldCoolie = 10)
    assertEquals(200L, e.due); assertEquals("collect", entryPage(Entry("2026-01-01", 1, oldRent = 5)))
    val part = e.copy(received = 80)
    assertEquals(50L, part.paidOld); assertEquals(30L, part.paidRent); assertEquals(0L, part.paidWallet)
    val full = payMany(listOf(e), 200, false)[0]
    assertTrue(full.settled); assertEquals(0L, full.walletAmount)
    assertEquals(50L, totals(listOf(full)).old); assertEquals(200L, totals(listOf(full)).due)
    assertTrue(payShop(e, 100, 50, 0, true, true, false, 50).settled)
  }
  @Test fun movedToTomorrowKeepsMovingUntilPaid() {
    val e = Entry("2026-01-01", 1, rent = 100, carried = "2026-01-02")
    assertEquals(listOf(e), toAsk(listOf(e), "2026-01-02"))
    assertEquals(listOf(e), toAsk(listOf(e), "2026-01-03"))
    assertEquals(0, toAsk(listOf(e.copy(received = 100)), "2026-01-03").size)
  }
  @Test fun moneyIsBookedOnTheDayItComesIn() {
    val e = Entry("2026-01-01", 1, rent = 100)
    val paid = e.copy(received = 100)
    assertEquals("2026-01-05", paidDay(paid, e, "2026-01-05"))
    assertEquals("", paidDay(paid, e, "2026-01-01"))
    val booked = paid.copy(paidOn = "2026-01-05")
    assertEquals("2026-01-05", booked.bookDay); assertEquals("2026-01-01", e.bookDay)
    assertEquals("2026-01-05", paidDay(booked.copy(note = "x"), booked, "2026-01-09"))
    assertEquals("", paidDay(unpaid(booked), booked, "2026-01-09"))
  }
  @Test fun settlementNumberIsFreeOnBothDays() {
    val older = Entry("2026-01-01", 1, rent = 100, received = 100, paidOn = "2026-01-05")
    val all = listOf(older, Entry("2026-01-01", 2, page = 2), Entry("2026-01-05", 3, page = 1))
    assertEquals(3, nextPage(all, "2026-01-05", listOf(older), 0))
  }

  @Test fun oldBalanceKeepsItsDaysAndCanGoBackOne() {
    val first = rollOver(Entry("2026-01-01", 1, rent = 100, coolie = 20), Entry("2026-01-02", 1, rent = 50), "2026-01-02").target
    val second = rollOver(first, null, "2026-01-03").target
    assertEquals(listOf(OldPart("2026-01-01", 100, 20), OldPart("2026-01-02", 50, 0)), oldDays(second))
    val back = rollBack(second, null, "2026-01-03")!!
    assertEquals(null, back.source)
    assertEquals(50L, back.target.rent); assertEquals(100L, back.target.oldRent); assertEquals(20L, back.target.oldCoolie)
    assertEquals(0, toAsk(listOf(back.target), "2026-01-03").size)
    assertEquals(1, toAsk(listOf(back.target), "2026-01-04").size)
  }
  @Test fun paymentClearsTheOldestDayFirst() {
    val e = Entry("2026-01-03", 1, oldRent = 150, oldParts = "2026-01-01:100:0:0;2026-01-02:50:0:0", received = 120)
    assertEquals(listOf(OldPart("2026-01-02", 30, 0)), oldDays(e))
  }
  @Test fun moveDaysFollowTheViewedDay() {
    fun days(viewed: String, older: Boolean) = moveDays(viewed, "2026-01-29", older).map { it.date }
    assertEquals(listOf("2026-01-27", "2026-01-30", "2026-01-29"), days("2026-01-26", true))
    assertEquals(listOf("2026-01-30", "2026-01-29"), days("2026-01-28", true))
    assertEquals(listOf("2026-01-30"), days("2026-01-29", false))
    assertEquals(listOf("2026-01-30", "2026-01-29"), days("2026-01-29", true))
  }
}
