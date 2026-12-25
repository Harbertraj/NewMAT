package com.mat.shop
import org.junit.Assert.*
import org.junit.Test
class LogicTest {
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
    assertEquals(Totals(rent = 200, coolie = 50, received = 240, pending = 60, wallet = 50), x)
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
    assertEquals(Entry("2026-01-01", 1, rent = 100), unpaid(e))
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
    assertEquals(Split(0, 500, 100), split(100, 500, 600, 0, 999))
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
    assertEquals(listOf(a), toAsk(list, "2026-01-02"))
  }
  @Test fun walletBeforePaymentLeavesChargesPending() {
    val e = withWallet(Entry("2026-01-01", 1, rent = 100, coolie = 50), 80, true)
    assertEquals(0L, e.received); assertEquals(80L, e.walletAmount); assertEquals(80L, e.gpayMoney)
    assertEquals(Totals(rent = 100, coolie = 50, received = 80, pending = 150, wallet = 80, gpay = 80), totals(listOf(e)))
    assertEquals(0L, withWallet(e, 0, false).gpayMoney)
  }
  @Test fun walletOfAPaidShopChangesWhatCameIn() {
    val e = Entry("2026-01-01", 1, rent = 200, coolie = 100, received = 350, gpay = 100)
    val more = withWallet(e, 80, true)
    assertEquals(380L, more.received); assertEquals(130L, more.gpay)
    val none = withWallet(e, 0, false)
    assertEquals(300L, none.received); assertEquals(100L, none.gpay); assertTrue(none.settled)
  }
  @Test fun cashAndGpayTotals() {
    val x = totals(listOf(Entry("2026-01-01", 1, rent = 200, coolie = 100, received = 300, gpay = 100)))
    assertEquals(200L, x.cash); assertEquals(100L, x.gpay); assertEquals(0L, x.pending)
    assertEquals(0L, unpaid(Entry("2026-01-01", 1, rent = 100, received = 100, gpay = 100)).gpay)
  }
}
