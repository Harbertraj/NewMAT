package com.mat.shop
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
  @Test fun timeOrder() {
    fun log(shop: Long, time: Long, text: String) = Log(time, "2026-01-01", shop, time, text)
    val logs = listOf(log(2, 1, "Saved: received ₹0, x"), log(1, 2, "Saved: received ₹0, x"),
      log(1, 3, "Saved: received ₹50, x"), log(2, 4, "Saved: received ₹70, x"), log(1, 5, "Saved: received ₹50, x"))
    assertEquals(mapOf(("2026-01-01" to 2L) to 1L, ("2026-01-01" to 1L) to 2L), savedTimes(logs))
    assertEquals(mapOf(("2026-01-01" to 1L) to 3L, ("2026-01-01" to 2L) to 4L), paidTimes(logs) { if (it.second == 1L) 50L else 70L })
    assertEquals(listOf("b", "a", "c"), inOrder(listOf("c", "a", "b"), true, { it }) { mapOf("b" to 1L, "a" to 2L)[it] })
    assertEquals(listOf("a", "b", "c"), inOrder(listOf("c", "a", "b"), false, { it }) { null })
  }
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
  @Test fun cashAndGpayTotals() {
    val x = totals(listOf(Entry("2026-01-01", 1, rent = 200, coolie = 100, received = 300, gpay = 100)))
    assertEquals(200L, x.cash); assertEquals(100L, x.gpay); assertEquals(0L, x.pending)
    assertEquals(0L, unpaid(Entry("2026-01-01", 1, rent = 100, received = 100, gpay = 100)).gpay)
  }
  @Test fun oldAmountsAreAskedAndPaidFirst() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 50, oldRent = 40, oldCoolie = 10)
    assertEquals(200L, e.due); assertEquals("collect", entryPage(Entry("2026-01-01", 1, oldRent = 5)))
    val part = e.copy(received = 80)
    assertEquals(50L, part.paidOld); assertEquals(30L, part.paidRent); assertEquals(0L, part.paidWallet)
    val full = payPlan(e, PayInput(), false).after
    assertTrue(full.settled); assertEquals(0L, full.walletAmount)
    assertEquals(50L, totals(listOf(full)).old); assertEquals(200L, totals(listOf(full)).due)
  }
  @Test fun loweringAChargeMovesTheMoneyToEarnings() {
    val e = Entry("2026-01-01", 1, rent = 50)
    // coolie never set: the typed total fills it
    val filled = payPlan(e, PayInput(total = 100), false)
    assertEquals(50L, filled.coolie); assertEquals(0L, filled.earnings); assertEquals("0+50", filled.after.coolieExpr)
    val lowered = payPlan(e, PayInput(total = 100, coolie = 30), false)
    assertEquals(30L, lowered.after.coolie); assertEquals(20L, lowered.earnings); assertTrue(lowered.after.settled)
    // the prefilled total is held too
    val prefilled = payPlan(Entry("2026-01-01", 1, rent = 50, coolie = 50), PayInput(coolie = 30), true)
    assertEquals(100L, prefilled.total); assertEquals(20L, prefilled.earnings); assertEquals(100L, prefilled.after.gpay)
  }
  @Test fun lessAndShortTotalsInPayingManyShops() {
    val e = Entry("2026-01-01", 1, rent = 45, coolie = 20)
    val less = payPlan(e, PayInput(rentLess = 5), false)
    assertEquals(40L, less.rent); assertEquals(60L, less.total); assertEquals(5L, less.after.less); assertTrue(less.after.settled)
    val short = payPlan(e, PayInput(total = 50), false)
    assertEquals(5L, short.coolie); assertEquals(0L, short.after.less); assertEquals(15L, pending(short.after.due, short.after.received))
    val extra = payPlan(e, PayInput(earnings = 10), false)
    assertEquals(75L, extra.total); assertEquals(10L, extra.earnings); assertTrue(extra.after.settled)
    val none = payPlan(e, PayInput(rentLess = 45, coolieLess = 20), false)
    assertEquals(0L, none.total); assertEquals(65L, none.after.less); assertTrue(none.after.settled)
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
  @Test fun aShopsMonthListsEachDayAndItsSettlement() {
    val closed = Entry("2026-01-03", 1, rent = 10, oldRent = 40, oldCoolie = 15, oldParts = "2026-01-02:40:15:0", received = 65, page = 1)
    val open = Entry("2026-01-04", 1, coolie = 20)
    val days = shopDays(listOf(open, closed))
    assertEquals(listOf("2026-01-02", "2026-01-03", "2026-01-04"), days.map { it.date })
    assertEquals(listOf(40L, 10L, 0L), days.map { it.rent })
    assertEquals(listOf(0L, 0L, 20L), days.map { it.pending })
    assertEquals(listOf("2026-01-03"), days[0].settledOn)
  }
  @Test fun aShopsMonthMarksSetListAndWorkerDays() {
    val set = Entry("2026-01-05", 1, rent = 10, inSet = true)
    val given = Entry("2026-01-06", 1, coolie = 20, page = -1, inSet = true, workerId = 7)
    val days = shopDays(listOf(set, given))
    assertEquals(listOf(mapOf(0L to 10L), mapOf(7L to 20L)), days.map { it.aside })
  }
  @Test fun anOldAmountTypedLaterJoinsTheCarriedDay() {
    val rentAdded = Entry("2026-01-03", 1, oldRent = 40, oldCoolie = 15, oldParts = "2026-01-02:0:15:0")
    assertEquals(listOf(OldPart("2026-01-02", 40, 15)), oldDays(rentAdded))
    val coolieAdded = Entry("2026-01-03", 1, oldRent = 42, oldCoolie = 15, oldParts = "2026-01-02:42:0:0")
    assertEquals(listOf(OldPart("2026-01-02", 42, 15)), oldDays(coolieAdded))
    val noCarriedDay = Entry("2026-01-03", 1, oldRent = 42)
    assertEquals(listOf(OldPart("", 42, 0)), oldDays(noCarriedDay))
  }
  @Test fun aSettledPartLeavesItsBalanceAndCanBeJoinedAgain() {
    val e = Entry("2026-01-01", 1, rent = 100, coolie = 50, received = 120)
    val r = rollOver(e, null, "2026-01-01")
    val part = r.source!!.copy(page = 1)
    assertTrue(part.settled); assertEquals(30L, part.balance); assertEquals(120L, part.chargeMoney)
    assertEquals(30L, pending(r.target.due, r.target.received)); assertEquals(30L, r.target.old); assertTrue(!r.target.inPaid)
    val joined = joinBack(part, r.target, false)
    assertEquals(100L, joined.rent); assertEquals(50L, joined.coolie); assertEquals(0L, joined.old)
    assertEquals(120L, joined.received); assertEquals("", joined.oldParts)
    // the balance paid in part and settled again, then undone
    val second = rollOver(r.target.copy(received = 10), null, "2026-01-01")
    val again = joinBack(second.source!!.copy(page = 2), second.target, true)
    assertEquals(30L, again.old); assertEquals(0L, again.rent); assertEquals(20L, pending(again.due, again.received))
  }
  @Test fun moveDaysFollowTheViewedDay() {
    fun days(viewed: String, older: Boolean) = moveDays(viewed, "2026-01-29", older).map { it.date }
    assertEquals(listOf("2026-01-27", "2026-01-30", "2026-01-29"), days("2026-01-26", true))
    assertEquals(listOf("2026-01-30", "2026-01-29"), days("2026-01-28", true))
    assertEquals(listOf("2026-01-30"), days("2026-01-29", false))
    assertEquals(listOf("2026-01-30", "2026-01-29"), days("2026-01-29", true))
  }
  @Test fun onlyThePendingPartGoesToTheSetList() {
    val e = Entry("2026-01-01", 1, rent = 220, coolie = 15, received = 220)
    val (paid, aside) = splitForSet(e, -1, "")!!
    assertTrue(paid.settled); assertEquals(220L, paid.chargeMoney); assertEquals(0L, paid.coolie); assertEquals(0L, paid.balance)
    assertEquals(15L, aside.coolie); assertEquals(0L, aside.rent); assertEquals(15L, aside.due); assertTrue(aside.inSet)
    val back = mergeBack(paid, aside)
    assertEquals(235L, back.due); assertEquals(220L, back.received); assertEquals(0, back.page); assertEquals(15L, pending(back.due, back.received))
    assertNull(splitForSet(Entry("2026-01-01", 1, rent = 100), -1, ""))
    assertNull(splitForSet(Entry("2026-01-01", 1, rent = 100, received = 100), -1, ""))
  }
  @Test fun todaysCoolieIsApartFromRentAndOld() {
    val e = Entry("2026-01-02", 1, rent = 100, coolie = 15, oldRent = 40, oldCoolie = 5, received = 160)
    assertEquals(15L, e.todayCoolie)
    assertEquals(0L, e.copy(paidOn = "2026-01-03").todayCoolie)
    // left by a settlement on the same day, then paid
    val left = rollOver(Entry("2026-01-01", 1, rent = 220, coolie = 15, received = 220), null, "2026-01-01").target
    assertEquals(0L, left.todayCoolie)
    assertEquals(15L, left.copy(received = 15).todayCoolie)
  }
  @Test fun aSettlementShowsOnlyTheBalanceStillToCome() {
    val r = rollOver(Entry("2026-01-01", 1, rent = 220, coolie = 15, received = 220), null, "2026-01-01")
    val part = r.source!!.copy(page = 1)
    assertEquals(15L, balanceLeft(part, listOf(part, r.target)))
    val moved = rollOver(r.target, null, "2026-01-02").target
    assertEquals(15L, balanceLeft(part, listOf(part, moved)))
    assertEquals(0L, balanceLeft(part, listOf(part, moved.copy(received = 15))))
  }
  @Test fun freightIsPaidAfterRentAndStaysApart() {
    val e = Entry("2026-01-01", 1, rent = 130, freight = 30, coolie = 20, received = 110)
    assertEquals(150L, e.due); assertEquals(100L, e.paidBaseRent); assertEquals(10L, e.paidFreight)
    val r = rollOver(e, null, "2026-01-01")
    assertEquals(10L, r.source!!.freight); assertEquals(20L, oldDays(r.target)[0].freight)
    val joined = joinBack(r.source!!.copy(page = 1), r.target, false)
    assertEquals(130L, joined.rent); assertEquals(30L, joined.freight)
    val (paid, aside) = splitForSet(e, -1, "")!!
    assertEquals(20L, aside.freight); assertEquals(30L, mergeBack(paid, aside).freight)
  }
  @Test fun freightInPayingManyShops() {
    val e = Entry("2026-01-01", 1, rent = 130, freight = 30, coolie = 20)
    val full = payPlan(e, PayInput(), false)
    assertEquals(100L, full.rent); assertEquals(30L, full.freight); assertEquals(150L, full.total); assertTrue(full.after.settled)
    val less = payPlan(e, PayInput(freightLess = 5), false)
    assertEquals(25L, less.freight); assertEquals(5L, less.after.freightLess); assertEquals(5L, less.after.rentLess); assertTrue(less.after.settled)
  }
  @Test fun anUndoneSettlementAmountIsUsedAgain() {
    val difference = typedDifference(480, 450)
    assertEquals(480L, settleAmount(450, difference))
    // something removed after the undo comes off the amount
    assertEquals(380L, settleAmount(350, difference))
    // closed by itself it had exactly the cash
    assertEquals(350L, settleAmount(350, typedDifference(450, 450)))
    assertEquals(0L, settleAmount(0, -30))
  }
  @Test fun settlementAmountMustBeNearTheCash() {
    val list = listOf(Entry("2026-01-01", 1, rent = 500, received = 500, gpay = 100),
      Entry("2026-01-01", 2, rent = 100, received = 120))
    assertEquals(450L, cashToSettle(closingEntries(list, "2026-01-01"), 50))
    assertTrue(matchesCash(550, 450)); assertTrue(matchesCash(350, 450))
    assertTrue(!matchesCash(551, 450)); assertTrue(!matchesCash(349, 450))
  }
  @Test fun movedBackFromWorkerKeepsLess() {
    val given = Entry("2026-01-01", 1, rent = 100, coolie = 50, rentLess = 20, page = -1, inSet = true, workerId = 3)
    assertEquals(given.copy(page = 0, inSet = false, workerId = 0), mergeBack(null, given))
    val both = mergeBack(Entry("2026-01-01", 1, rent = 40), given)
    assertEquals(170L, both.due); assertEquals(0L, both.workerId)
  }
  @Test fun editedSetAsideEntry() {
    val e = Entry("2026-01-01", 1, rent = 130, coolie = 50, rentLess = 10, freight = 30, page = -1, inSet = true)
    assertEquals(e, editAsideEntry(e, AsideEdit()))
    val x = editAsideEntry(e, AsideEdit(rent = 200, coolie = 60, earnings = 25, freightLess = 5, coolieLess = 90))
    assertEquals(230L, x.rent); assertEquals(30L, x.freight); assertEquals(15L, x.rentLess); assertEquals(5L, x.freightLess)
    assertEquals(60L, x.coolieLess); assertEquals(25L, x.deposit)
  }
}
