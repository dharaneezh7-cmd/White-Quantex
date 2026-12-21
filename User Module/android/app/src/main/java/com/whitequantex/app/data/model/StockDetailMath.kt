package com.whitequantex.app.data.model

import java.util.Locale
import kotlin.math.abs

object StockDetailMath {

    data class ChartBounds(
        val minPrice: Double,
        val maxPrice: Double,
        val paddedMin: Double,
        val paddedMax: Double,
        val topGridLabel: Double,
        val midGridLabel: Double,
        val bottomGridLabel: Double,
    )

    data class TimeframeDelta(
        val initialPrice: Double,
        val latestPrice: Double,
        val change: Double,
        val changePercent: Double,
        val formattedPillText: String,
        val isPositive: Boolean,
    )

    data class MarketStrength(
        val sentiment: String,
        val isBullish: Boolean,
        val buyerPercent: Int,
        val sellerPercent: Int,
        val dominanceLabel: String,
    )

    /**
     * Calculates min/max Y-axis bounds, padded bounds, and 3 horizontal gridlines.
     */
    fun calculateChartBounds(prices: List<Double>): ChartBounds {
        if (prices.isEmpty()) {
            return ChartBounds(
                minPrice = 0.0,
                maxPrice = 100.0,
                paddedMin = 0.0,
                paddedMax = 100.0,
                topGridLabel = 100.0,
                midGridLabel = 50.0,
                bottomGridLabel = 0.0,
            )
        }
        val min = prices.minOrNull() ?: 0.0
        val max = prices.maxOrNull() ?: 0.0
        val diff = max - min
        val padding = if (diff == 0.0) (if (max == 0.0) 1.0 else max * 0.05) else diff * 0.05
        val paddedMin = (min - padding).coerceAtLeast(0.0)
        val paddedMax = max + padding
        val mid = (paddedMin + paddedMax) / 2.0
        return ChartBounds(
            minPrice = min,
            maxPrice = max,
            paddedMin = paddedMin,
            paddedMax = paddedMax,
            topGridLabel = paddedMax,
            midGridLabel = mid,
            bottomGridLabel = paddedMin,
        )
    }

    /**
     * Calculates timeframe price change and percentage change across points in [prices] for [timeframe].
     */
    fun calculateTimeframeDelta(
        prices: List<Double>,
        timeframe: String,
        currentQuotePrice: Double = 0.0,
    ): TimeframeDelta {
        if (prices.isEmpty()) {
            val initial = currentQuotePrice
            val latest = currentQuotePrice
            return TimeframeDelta(
                initialPrice = initial,
                latestPrice = latest,
                change = 0.0,
                changePercent = 0.0,
                formattedPillText = "0.00 (0.00%) $timeframe",
                isPositive = true,
            )
        }
        val initial = prices.first()
        val latest = if (currentQuotePrice > 0.0) currentQuotePrice else prices.last()
        val change = latest - initial
        val changePercent = if (initial > 0.0) (change / initial) * 100.0 else 0.0
        val isPositive = change >= 0.0

        val arrow = if (isPositive) "↗" else "↘"
        val sign = if (isPositive) "+" else "-"
        val formattedAmount = String.format(Locale.US, "%.2f", abs(change))
        val formattedPct = String.format(Locale.US, "%.2f", abs(changePercent))
        val pillText = "$arrow $sign$formattedAmount ($sign$formattedPct%) $timeframe"

        return TimeframeDelta(
            initialPrice = initial,
            latestPrice = latest,
            change = change,
            changePercent = changePercent,
            formattedPillText = pillText,
            isPositive = isPositive,
        )
    }

    /**
     * Calculates market sentiment (Bullish vs Bearish) and Buyers/Sellers % split.
     */
    fun calculateMarketStrength(
        quoteChangePercent: Double,
        orderBook: OrderBookData = OrderBookData(),
    ): MarketStrength {
        val buyerPct = if (orderBook.buyerPercent > 0) orderBook.buyerPercent else if (quoteChangePercent >= 0.0) 58 else 42
        val sellerPct = 100 - buyerPct
        val isBullish = buyerPct >= 50
        val sentiment = if (isBullish) "Bullish" else "Bearish"
        val dominance = if (buyerPct >= sellerPct) "BUYERS DOMINANT" else "SELLERS DOMINANT"

        return MarketStrength(
            sentiment = sentiment,
            isBullish = isBullish,
            buyerPercent = buyerPct,
            sellerPercent = sellerPct,
            dominanceLabel = dominance,
        )
    }

    /**
     * Generates chart history points when live history array is empty or unavailable.
     */
    fun generateChartPointsForQuote(
        quote: StockQuote,
        timeframe: String,
        count: Int = 30,
    ): List<StockHistoryPoint> {
        val basePrice = if (quote.price > 0.0) quote.price else 1000.0
        val totalDelta = if (quote.change != 0.0) quote.change else basePrice * (quote.changePercent / 100.0)
        val startPrice = basePrice - totalDelta

        val now = System.currentTimeMillis()
        val intervalMs = when (timeframe) {
            "1D" -> 5 * 60 * 1000L
            "1W" -> 2 * 3600 * 1000L
            "1M" -> 24 * 3600 * 1000L
            "1Y" -> 7 * 24 * 3600 * 1000L
            "5Y" -> 30 * 24 * 3600 * 1000L
            else -> 24 * 3600 * 1000L
        }

        return (0 until count).map { i ->
            val progress = i.toDouble() / (count - 1)
            val noise = Math.sin(i * 0.5) * (basePrice * 0.005)
            val price = startPrice + (totalDelta * progress) + noise
            val time = now - ((count - 1 - i) * intervalMs)
            StockHistoryPoint(
                timestamp = time,
                price = price.coerceAtLeast(1.0),
                open = price * 0.998,
                high = price * 1.005,
                low = price * 0.995,
                volume = quote.volume / count,
            )
        }
    }

    /**
     * Creates default order book levels if backend order book array is empty.
     */
    fun createDefaultOrderBookLevels(currentPrice: Double): List<OrderBookLevel> {
        val base = if (currentPrice > 0.0) currentPrice else 1000.0
        return listOf(
            OrderBookLevel(bidPrice = base - 0.50, bidQty = 1450, askPrice = base + 0.50, askQty = 1200),
            OrderBookLevel(bidPrice = base - 1.00, bidQty = 2100, askPrice = base + 1.00, askQty = 1850),
            OrderBookLevel(bidPrice = base - 1.50, bidQty = 3400, askPrice = base + 1.50, askQty = 2900),
            OrderBookLevel(bidPrice = base - 2.00, bidQty = 1800, askPrice = base + 2.00, askQty = 2400),
            OrderBookLevel(bidPrice = base - 2.50, bidQty = 4200, askPrice = base + 2.50, askQty = 3800),
        )
    }
}
