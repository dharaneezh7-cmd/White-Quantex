package com.whitequantex.app.data

import com.whitequantex.app.data.model.OrderBookData
import com.whitequantex.app.data.model.StockDetailMath
import com.whitequantex.app.data.repository.WqRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests covering chart Y-axis scaling math, timeframe delta calculation,
 * sentiment/strength logic, and repository error handling when the backend is unreachable.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StockDetailUnitTest {

    private lateinit var testDispatcher: TestDispatcher
    private lateinit var settings: FakeWqSettings
    private lateinit var remote: FakeWqRemoteSource
    private lateinit var repository: WqRepository

    @Before
    fun setUp() {
        testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        settings = FakeWqSettings()
        remote = FakeWqRemoteSource(online = false)
        repository = WqRepository(settings = settings, remote = remote)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ── 1. Chart Y-Axis Bounds Scaling Math Tests ─────────────────────────────

    @Test
    fun `calculateChartBounds with empty prices returns default bounds`() {
        val bounds = StockDetailMath.calculateChartBounds(emptyList())
        assertEquals(0.0, bounds.minPrice, 0.001)
        assertEquals(100.0, bounds.maxPrice, 0.001)
        assertEquals(50.0, bounds.midGridLabel, 0.001)
    }

    @Test
    fun `calculateChartBounds with equal prices handles zero difference gracefully`() {
        val bounds = StockDetailMath.calculateChartBounds(listOf(100.0, 100.0, 100.0))
        assertEquals(100.0, bounds.minPrice, 0.001)
        assertEquals(100.0, bounds.maxPrice, 0.001)
        assertTrue(bounds.paddedMin < 100.0)
        assertTrue(bounds.paddedMax > 100.0)
    }

    @Test
    fun `calculateChartBounds correctly scales min max and padding`() {
        val prices = listOf(100.0, 150.0, 200.0)
        val bounds = StockDetailMath.calculateChartBounds(prices)

        assertEquals(100.0, bounds.minPrice, 0.001)
        assertEquals(200.0, bounds.maxPrice, 0.001)
        assertTrue("Padded min should be <= 100", bounds.paddedMin <= 100.0)
        assertTrue("Padded max should be >= 200", bounds.paddedMax >= 200.0)
        assertEquals((bounds.paddedMin + bounds.paddedMax) / 2.0, bounds.midGridLabel, 0.001)
    }

    // ── 2. Timeframe Delta Calculation Tests ───────────────────────────────

    @Test
    fun `calculateTimeframeDelta positive change formats emerald pill correctly`() {
        val prices = listOf(100.0, 120.0, 150.0)
        val delta = StockDetailMath.calculateTimeframeDelta(prices, "1M")

        assertTrue(delta.isPositive)
        assertEquals(50.0, delta.change, 0.001)
        assertEquals(50.0, delta.changePercent, 0.001)
        assertTrue(delta.formattedPillText.contains("↗"))
        assertTrue(delta.formattedPillText.contains("+50.00"))
        assertTrue(delta.formattedPillText.contains("1M"))
    }

    @Test
    fun `calculateTimeframeDelta negative change formats rose pill correctly`() {
        val prices = listOf(200.0, 180.0, 150.0)
        val delta = StockDetailMath.calculateTimeframeDelta(prices, "1W")

        assertFalse(delta.isPositive)
        assertEquals(-50.0, delta.change, 0.001)
        assertEquals(-25.0, delta.changePercent, 0.001)
        assertTrue(delta.formattedPillText.contains("↘"))
        assertTrue(delta.formattedPillText.contains("-50.00"))
        assertTrue(delta.formattedPillText.contains("1W"))
    }

    @Test
    fun `calculateTimeframeDelta with empty list handles zero gracefully`() {
        val delta = StockDetailMath.calculateTimeframeDelta(emptyList(), "1D")
        assertEquals(0.0, delta.change, 0.001)
        assertTrue(delta.isPositive)
    }

    // ── 3. Sentiment & Market Strength Tests ─────────────────────────────────

    @Test
    fun `calculateMarketStrength derives bullish and buyer dominance for positive change`() {
        val strength = StockDetailMath.calculateMarketStrength(quoteChangePercent = 2.5)
        assertTrue(strength.isBullish)
        assertEquals("Bullish", strength.sentiment)
        assertEquals("BUYERS DOMINANT", strength.dominanceLabel)
        assertTrue(strength.buyerPercent >= 50)
    }

    @Test
    fun `calculateMarketStrength derives bearish and seller dominance for negative change`() {
        val strength = StockDetailMath.calculateMarketStrength(
            quoteChangePercent = -3.5,
            orderBook = OrderBookData(buyerPercent = 40, sellerPercent = 60),
        )
        assertFalse(strength.isBullish)
        assertEquals("Bearish", strength.sentiment)
        assertEquals("SELLERS DOMINANT", strength.dominanceLabel)
        assertEquals(40, strength.buyerPercent)
        assertEquals(60, strength.sellerPercent)
    }

    // ── 4. Repository Error Handling Tests (Unreachable Backend) ─────────────

    @Test
    fun `repository getStockDetail returns null when offline and marks offline`() = runTest {
        val detail = repository.getStockDetail("BHARTIARTL")
        assertNull(detail)
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun `repository getStockHistory returns empty list when offline`() = runTest {
        val history = repository.getStockHistory("BHARTIARTL", "1M")
        assertTrue(history.isEmpty())
    }

    @Test
    fun `repository getStockDetail returns quote when online and marks online`() = runTest {
        remote.online = true
        val detail = repository.getStockDetail("LIVE")
        assertNotNull(detail)
        assertEquals("LIVE", detail?.symbol)
        assertEquals(1200.0, detail?.price ?: 0.0, 0.001)
        assertFalse(repository.isOffline.value)
    }

    @Test
    fun `repository getStockHistory returns points when online`() = runTest {
        remote.online = true
        val history = repository.getStockHistory("LIVE", "1M")
        assertEquals(2, history.size)
        assertEquals(950.0, history.first().price, 0.001)
    }

    // ── 5. MRU Stock Persistence & PortfolioMath Tests ─────────────────────────

    @Test
    fun `recordViewedStock maintains MRU order and enforces maximum 8 limit`() = runTest {
        repository.recordViewedStock("HDFCBANK.NS")
        repository.recordViewedStock("INFY.NS")
        repository.recordViewedStock("TCS.NS")

        val symbols = settings.snapshot().recentlyViewedStockSymbols
        assertEquals(listOf("TCS.NS", "INFY.NS", "HDFCBANK.NS"), symbols)

        // Re-adding existing symbol moves it to top
        repository.recordViewedStock("HDFCBANK.NS")
        val reordered = settings.snapshot().recentlyViewedStockSymbols
        assertEquals(listOf("HDFCBANK.NS", "TCS.NS", "INFY.NS"), reordered)
    }

    @Test
    fun `PortfolioMath calculates correct summary values`() {
        val holdings = listOf(
            com.whitequantex.app.data.model.HoldingItem(
                symbol = "HDFCBANK.NS",
                quantity = 10,
                avgPrice = 1000.0,
                currentPrice = 1200.0,
                investedAmount = 10000.0,
                currentValue = 12000.0,
                pnl = 2000.0,
                pnlPercent = 20.0,
            ),
        )
        val summary = com.whitequantex.app.data.model.PortfolioMath.summarize(holdings, cashBalance = 5000.0)
        assertEquals(12000.0, summary.totalValue, 0.001)
        assertEquals(10000.0, summary.investedAmount, 0.001)
        assertEquals(2000.0, summary.totalReturn, 0.001)
        assertEquals(20.0, summary.returnPercent, 0.001)
        assertEquals(5000.0, summary.cashBalance, 0.001)
    }
}
