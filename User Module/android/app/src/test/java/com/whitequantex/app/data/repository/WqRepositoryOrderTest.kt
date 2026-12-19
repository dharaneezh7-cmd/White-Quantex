package com.whitequantex.app.data.repository

import com.whitequantex.app.data.FakeWqRemoteSource
import com.whitequantex.app.data.FakeWqSettings
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.PortfolioMath
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Verifies live order routing, validation, and PortfolioMath calculations.
 */
class WqRepositoryOrderTest {

    private lateinit var settings: FakeWqSettings
    private lateinit var remote: FakeWqRemoteSource
    private lateinit var repository: WqRepository

    @Before
    fun setUp() {
        settings = FakeWqSettings()
        remote = FakeWqRemoteSource(online = false)
        repository = WqRepository(settings = settings, remote = remote)
    }

    @Test
    fun `offline order placement fails cleanly without fake execution`() = runTest {
        val result = repository.placeOrder("MSFT", 5, OrderSide.BUY)

        assertFalse(result.success)
        assertFalse(result.isOfflineDemo)
        assertTrue(result.message.contains("unreachable", ignoreCase = true))
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun `online order placement routes to remote and succeeds`() = runTest {
        remote.online = true

        val result = repository.placeOrder("tcs", 3, OrderSide.BUY)

        assertTrue(result.success)
        assertFalse(result.isOfflineDemo)
        assertEquals(1, remote.orderCalls)
        assertNotNull(result.order)
        assertEquals("TCS", result.order?.symbol)
    }

    @Test
    fun `blank symbol or non-positive quantity is rejected before network call`() = runTest {
        remote.online = true

        assertFalse(repository.placeOrder("", 1, OrderSide.BUY).success)
        assertFalse(repository.placeOrder("TCS", 0, OrderSide.BUY).success)
        assertFalse(repository.placeOrder("TCS", -2, OrderSide.SELL).success)
        assertEquals(0, remote.orderCalls)
    }

    @Test
    fun `portfolio math computes holding and summary totals accurately`() {
        val h1 = PortfolioMath.holding(
            symbol = "TCS",
            name = "Tata Consultancy Services",
            sector = "IT",
            quantity = 10,
            avgPrice = 3500.0,
            currentPrice = 4000.0,
            logoColor = "#00D09C",
        )
        assertEquals(35000.0, h1.investedAmount, 0.001)
        assertEquals(40000.0, h1.currentValue, 0.001)
        assertEquals(5000.0, h1.pnl, 0.001)

        val summary = PortfolioMath.summarize(listOf(h1), cashBalance = 10000.0)
        assertEquals(40000.0, summary.totalValue, 0.001)
        assertEquals(10000.0, summary.cashBalance, 0.001)
        assertEquals(35000.0, summary.investedAmount, 0.001)
        assertEquals(5000.0, summary.totalReturn, 0.001)
    }
}
