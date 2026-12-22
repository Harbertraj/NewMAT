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
}
