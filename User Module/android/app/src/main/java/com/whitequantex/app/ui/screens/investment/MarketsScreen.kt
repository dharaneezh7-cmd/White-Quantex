package com.whitequantex.app.ui.screens.investment

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star as FilledStar
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.OrderItem
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.ui.components.MarketsSkeleton
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.formatQuantity
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

data class BenchmarkIndex(
    val name: String,
    val value: String,
    val changePct: Double,
)

private val mockIndices = listOf(
    BenchmarkIndex("NIFTY 50", "24,142.80", 0.65),
    BenchmarkIndex("SENSEX", "79,402.10", 0.58),
    BenchmarkIndex("NIFTY BANK", "51,820.40", -0.12),
    BenchmarkIndex("NIFTY IT", "42,150.30", 1.45),
    BenchmarkIndex("NIFTY AUTO", "25,680.15", 0.92),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketsScreen(
    viewModel: WqMainViewModel,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val markets by viewModel.markets.collectAsStateWithLifecycle()
    val holdings by viewModel.holdings.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    val scrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }

    if (markets.isLoading && markets.quotes.isEmpty() && !isRefreshing) {
        MarketsSkeleton(modifier = modifier)
        return
    }

    var activeTab by rememberSaveable { mutableStateOf(0) } // 0: Screener, 1: Index, 2: Holding, 3: Orders, 4: Watchlist
    var query by rememberSaveable { mutableStateOf("") }
    var exchangeFilter by rememberSaveable { mutableStateOf("All") }
    var sectorFilter by rememberSaveable { mutableStateOf("All") }
    var orderSideFilter by rememberSaveable { mutableStateOf("ALL") }

    val allQuotes = markets.quotes
    val recentlyViewedStockSymbols by viewModel.recentlyViewedStockSymbols.collectAsStateWithLifecycle()

    val recentlyViewedQuotes = remember(allQuotes, recentlyViewedStockSymbols) {
        recentlyViewedStockSymbols.mapNotNull { symbol ->
            allQuotes.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
                ?: StockQuote(symbol = symbol, name = symbol, price = 0.0)
        }
    }

    val watchlistedQuotes = remember(allQuotes, watchlist) {
        allQuotes.filter { quote ->
            watchlist.any { it.equals(quote.symbol, ignoreCase = true) }
        }
    }

    // Sectors performance computation (remembered)
    val sectorPerformance = remember(allQuotes) {
        allQuotes
            .groupBy { if (it.sector.isNotBlank()) it.sector else "Equities" }
            .map { (sectorName, quotes) ->
                val avgPct = if (quotes.isNotEmpty()) quotes.map { it.changePercent }.average() else 0.0
                val gainers = quotes.count { it.isPositive }
                val losers = quotes.count { !it.isPositive }
                SectorStat(sectorName, avgPct, gainers, losers)
            }
            .sortedByDescending { it.avgPct }
    }

    // Market movers (remembered)
    val topGainers = remember(allQuotes) { allQuotes.filter { it.isPositive }.sortedByDescending { it.changePercent }.take(5) }
    val topLosers = remember(allQuotes) { allQuotes.filter { !it.isPositive }.sortedBy { it.changePercent }.take(5) }
    val near52wHigh = remember(allQuotes) { allQuotes.sortedByDescending { it.high }.take(5) }
    val near52wLow = remember(allQuotes) { allQuotes.sortedBy { it.low }.take(5) }
    val trendingQuotes = remember(allQuotes) { allQuotes.sortedByDescending { it.volume }.take(5) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshAll() },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // ── BENCHMARK INDICES TICKER BAR ──────────────────────────────────────
        MarketIndicesTickerBar(indices = mockIndices)

        // ── MAIN NAVIGATION TABS ──────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tabs = listOf(
                NavTabItem("Stocks Home", allQuotes.size),
                NavTabItem("Index", allQuotes.size),
                NavTabItem("Holding", holdings.holdings.size),
                NavTabItem("Market Orders", holdings.orders.size),
                NavTabItem("Watchlist", watchlist.size),
            )
            tabs.forEachIndexed { index, tab ->
                MarketNavTabChip(
                    label = tab.label,
                    count = tab.count,
                    selected = activeTab == index,
                    onClick = { activeTab = index },
                )
            }
        }

        // ── TAB CONTENT ───────────────────────────────────────────────────────
        when (activeTab) {
            0 -> StocksHomeTabContent(
                recentlyViewedQuotes = recentlyViewedQuotes,
                trendingQuotes = trendingQuotes,
                sectorPerformance = sectorPerformance,
                topGainers = topGainers,
                topLosers = topLosers,
                near52wHigh = near52wHigh,
                near52wLow = near52wLow,
                watchlist = watchlist,
                onToggleWatch = { viewModel.toggleWatchlist(it) },
                onOpenStock = onOpenStock,
                onTrade = { quote, side ->
                    viewModel.requestTrade(
                        symbol = quote.symbol,
                        name = quote.name,
                        logoColor = quote.logoColor(),
                        price = quote.price,
                        side = side,
                    )
                },
            )

            1 -> MarketIndexTabContent(
                quotes = allQuotes,
                query = query,
                onQueryChange = { query = it },
                exchangeFilter = exchangeFilter,
                onExchangeChange = { exchangeFilter = it },
                sectorFilter = sectorFilter,
                onSectorChange = { sectorFilter = it },
                watchlist = watchlist,
                onToggleWatch = { viewModel.toggleWatchlist(it) },
                onOpenStock = onOpenStock,
                onTrade = { quote, side ->
                    viewModel.requestTrade(
                        symbol = quote.symbol,
                        name = quote.name,
                        logoColor = quote.logoColor(),
                        price = quote.price,
                        side = side,
                    )
                },
            )

            2 -> StockHoldingsTabContent(
                holdings = holdings.holdings,
                summary = holdings.summary,
                onOpenStock = onOpenStock,
                onTrade = { symbol, side ->
                    val quote = allQuotes.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
                    viewModel.requestTrade(
                        symbol = symbol,
                        name = quote?.name ?: symbol,
                        logoColor = quote?.logoColor() ?: "#00D09C",
                        price = quote?.price ?: 100.0,
                        side = side,
                    )
                },
            )

            3 -> MarketOrdersTabContent(
                orders = holdings.orders,
                orderFilter = orderSideFilter,
                onFilterChange = { orderSideFilter = it },
                onOpenStock = onOpenStock,
            )

            4 -> WatchlistTabContent(
                watchlistedQuotes = watchlistedQuotes,
                watchlistSymbols = watchlist,
                onToggleWatch = { viewModel.toggleWatchlist(it) },
                onOpenStock = onOpenStock,
                onTrade = { quote, side ->
                    viewModel.requestTrade(
                        symbol = quote.symbol,
                        name = quote.name,
                        logoColor = quote.logoColor(),
                        price = quote.price,
                        side = side,
                    )
                },
            )
        }
    }
}
}

// ── BENCHMARK INDICES TICKER BAR ─────────────────────────────────────────────
@Composable
fun MarketIndicesTickerBar(indices: List<BenchmarkIndex>) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        indices.forEach { idx ->
            val positive = idx.changePct >= 0
            val accentColor = if (positive) colors.accent else colors.destructive
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = idx.name,
                    color = colors.fg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = idx.value,
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor.copy(alpha = 0.12f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = formatPercent(idx.changePct, positive),
                        color = accentColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
    }
}

// ── NAVIGATION TAB CHIP ──────────────────────────────────────────────────────
private data class NavTabItem(val label: String, val count: Int)

@Composable
private fun MarketNavTabChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accent else colors.elevated)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = label,
                color = if (selected) colors.onAccent else colors.fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) colors.onAccent.copy(alpha = 0.25f)
                            else colors.border.copy(alpha = 0.6f),
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = count.toString(),
                        color = if (selected) colors.onAccent else colors.muted,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. TAB: STOCKS HOME / SCREENER CONTENT
// ─────────────────────────────────────────────────────────────────────────────
data class SectorStat(val name: String, val avgPct: Double, val gainers: Int, val losers: Int)

@Composable
private fun StocksHomeTabContent(
    recentlyViewedQuotes: List<StockQuote>,
    trendingQuotes: List<StockQuote>,
    sectorPerformance: List<SectorStat>,
    topGainers: List<StockQuote>,
    topLosers: List<StockQuote>,
    near52wHigh: List<StockQuote>,
    near52wLow: List<StockQuote>,
    watchlist: Set<String>,
    onToggleWatch: (String) -> Unit,
    onOpenStock: (String) -> Unit,
    onTrade: (StockQuote, OrderSide) -> Unit,
) {
    val colors = WqTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // ── RECENTLY VIEWED STOCKS (Yahoo Finance Live Only) ─────────
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            WqSectionLabel(text = "RECENTLY VIEWED STOCKS · ${recentlyViewedQuotes.size} TRACKED")
            if (recentlyViewedQuotes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = "No recently viewed stocks yet. Explore live market quotes below to track real-time stocks.",
                        color = colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    recentlyViewedQuotes.forEach { quote ->
                        val isPos = quote.isPositive
                        val tint = if (isPos) colors.accent else colors.destructive
                        val currency = if (quote.currency.equals("USD", ignoreCase = true)) "$" else "₹"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                .clickable { onOpenStock(quote.symbol) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MonogramAvatar(
                                    colorHex = quote.logoColor(),
                                    label = quote.symbol,
                                    size = 32.dp,
                                    textSize = 10.sp,
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = quote.symbol,
                                            color = colors.fg,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = formatPercent(quote.changePercent, isPos),
                                            color = tint,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Text(
                                        text = if (quote.price > 0.0) formatMoney(quote.price, currency) else "Yahoo Finance",
                                        color = colors.muted,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── TRENDING STOCKS (HIGH VOLUME) ──────────────────────────────────
        if (trendingQuotes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WqSectionLabel(text = "Trending Stocks (NSE) • High Volume")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trendingQuotes.forEach { quote ->
                        val positive = quote.isPositive
                        val accentColor = if (positive) colors.accent else colors.destructive
                        Column(
                            modifier = Modifier
                                .width(100.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.elevated)
                                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                .clickable { onOpenStock(quote.symbol) }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            MonogramAvatar(
                                colorHex = quote.logoColor(),
                                label = quote.symbol,
                                size = 30.dp,
                                textSize = 10.sp,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = quote.symbol,
                                color = colors.fg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatPercent(quote.changePercent, positive),
                                color = accentColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                }
            }
        }

        // ── FIELD GROWTH & LOSS (2-COLUMN GRID MATCHING WEB UI) ─────────────
        if (sectorPerformance.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF6366F1).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.BarChart,
                                contentDescription = null,
                                tint = Color(0xFF6366F1),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = "Field Growth & Loss",
                            color = colors.fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Text(
                        text = "${sectorPerformance.size} Sectors",
                        color = colors.subtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // 2-Column Sector Pairs
                val pairedSectors = sectorPerformance.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pairedSectors.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { stat ->
                                SectorCard(
                                    stat = stat,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // ── LIVE MARKET MOVERS CARDS GRID ─────────────────────────────────────
        WqSectionLabel(text = "Live Market Movers")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MoversCard(
                title = "Today's Top Gainers",
                quotes = topGainers,
                badge = "+${topGainers.size} Gainers",
                isPositive = true,
                onTrade = onTrade,
                onOpenStock = onOpenStock,
                modifier = Modifier.weight(1f),
            )
            MoversCard(
                title = "Today's Top Losers",
                quotes = topLosers,
                badge = "${topLosers.size} Decliners",
                isPositive = false,
                onTrade = onTrade,
                onOpenStock = onOpenStock,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MoversCard(
                title = "Near 52W High",
                quotes = near52wHigh,
                badge = "52W Peak",
                isPositive = true,
                onTrade = onTrade,
                onOpenStock = onOpenStock,
                modifier = Modifier.weight(1f),
            )
            MoversCard(
                title = "Near 52W Low",
                quotes = near52wLow,
                badge = "52W Support",
                isPositive = false,
                onTrade = onTrade,
                onOpenStock = onOpenStock,
                modifier = Modifier.weight(1f),
            )
        }

        // ── MARKET CALCULATORS TOOL PANEL ─────────────────────────────────────
        MarketToolsPanelCard()
    }
}

@Composable
private fun SectorCard(
    stat: SectorStat,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val positive = stat.avgPct >= 0
    val accentColor = if (positive) colors.accent else colors.destructive

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stat.name,
                color = colors.fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${stat.gainers}↑ · ${stat.losers}↓",
                color = colors.subtle,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(accentColor.copy(alpha = 0.15f))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            Text(
                text = formatPercent(stat.avgPct, positive),
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@Composable
fun MoversCard(
    title: String,
    quotes: List<StockQuote>,
    badge: String,
    isPositive: Boolean,
    onTrade: (StockQuote, OrderSide) -> Unit,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val accentColor = if (isPositive) colors.accent else colors.destructive

    WqCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = colors.fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(accentColor.copy(alpha = 0.15f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Text(
                    text = badge,
                    color = accentColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (quotes.isEmpty()) {
            Text(text = "No instruments recorded", color = colors.subtle, fontSize = 9.sp)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                quotes.take(4).forEach { quote ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.elevated)
                            .clickable { onOpenStock(quote.symbol) }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonogramAvatar(
                            colorHex = quote.logoColor(),
                            label = quote.symbol,
                            size = 20.dp,
                            textSize = 8.sp,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = quote.symbol,
                            color = colors.fg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = formatPercent(quote.changePercent, quote.isPositive),
                            color = if (quote.isPositive) colors.accent else colors.destructive,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Market Tools Panel Card (Returns, Target/SL, CAGR Calculators).
 */
@Composable
fun MarketToolsPanelCard() {
    val colors = WqTheme.colors
    var investAmountText by rememberSaveable { mutableStateOf("100000") }
    var expectedReturnPctText by rememberSaveable { mutableStateOf("15") }

    val investAmount = investAmountText.toDoubleOrNull() ?: 0.0
    val expectedPct = expectedReturnPctText.toDoubleOrNull() ?: 0.0
    val estimatedProfit = investAmount * (expectedPct / 100.0)
    val totalValue = investAmount + estimatedProfit

    WqCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Calculate,
                contentDescription = "Calculators",
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Market Returns Calculator",
                color = colors.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = investAmountText,
                onValueChange = { investAmountText = it },
                label = { Text("Capital (₹)", fontSize = 9.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.fg,
                    unfocusedTextColor = colors.fg,
                ),
            )
            OutlinedTextField(
                value = expectedReturnPctText,
                onValueChange = { expectedReturnPctText = it },
                label = { Text("Return %", fontSize = 9.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.fg,
                    unfocusedTextColor = colors.fg,
                ),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.elevated)
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("ESTIMATED PROFIT", color = colors.subtle, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text(formatMoney(estimatedProfit), color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("TOTAL VALUE", color = colors.subtle, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                Text(formatMoney(totalValue), color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. TAB: MARKET INDEX (FULL STOCK SCREENER GRID)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun MarketIndexTabContent(
    quotes: List<StockQuote>,
    query: String,
    onQueryChange: (String) -> Unit,
    exchangeFilter: String,
    onExchangeChange: (String) -> Unit,
    sectorFilter: String,
    onSectorChange: (String) -> Unit,
    watchlist: Set<String>,
    onToggleWatch: (String) -> Unit,
    onOpenStock: (String) -> Unit = {},
    onTrade: (StockQuote, OrderSide) -> Unit,
) {
    val colors = WqTheme.colors

    val exchanges = listOf("All", "NSE", "NASDAQ")
    val sectors = listOf("All") + quotes
        .map { it.sector }
        .filter { it.isNotBlank() }
        .distinct()

    val filtered = quotes.filter { quote ->
        val exchangeMatch = exchangeFilter == "All" || quote.exchange.equals(exchangeFilter, ignoreCase = true)
        val sectorMatch = sectorFilter == "All" || quote.sector.equals(sectorFilter, ignoreCase = true)
        val queryMatch = query.isBlank() ||
                quote.symbol.contains(query.trim(), ignoreCase = true) ||
                quote.name.contains(query.trim(), ignoreCase = true) ||
                quote.sector.contains(query.trim(), ignoreCase = true)
        exchangeMatch && sectorMatch && queryMatch
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WqSearchBar(
            value = query,
            onValueChange = onQueryChange,
            placeholder = "Search symbol, company or sector…",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            exchanges.forEach { item ->
                WqFilterChip(
                    text = item,
                    selected = exchangeFilter == item,
                    onClick = { onExchangeChange(item) },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            sectors.forEach { item ->
                WqFilterChip(
                    text = item,
                    selected = sectorFilter == item,
                    onClick = { onSectorChange(item) },
                )
            }
        }

        WqSectionLabel(text = "Stock Index • ${filtered.size} Instruments")

        if (filtered.isEmpty()) {
            WqEmptyMessage(text = "No instruments match these search criteria.")
        } else {
            val paired = filtered.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                paired.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { quote ->
                            StockTickerCard(
                                quote = quote,
                                watched = watchlist.any { it.equals(quote.symbol, ignoreCase = true) },
                                onToggleWatch = { onToggleWatch(quote.symbol) },
                                onOpenStock = onOpenStock,
                                onTrade = { side -> onTrade(quote, side) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. TAB: STOCK HOLDINGS / POSITIONS & WALLET
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun StockHoldingsTabContent(
    holdings: List<HoldingItem>,
    summary: com.whitequantex.app.data.model.PortfolioSummary,
    onOpenStock: (String) -> Unit = {},
    onTrade: (String, OrderSide) -> Unit,
) {
    val colors = WqTheme.colors
    val positive = summary.totalReturn >= 0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Locked ₹1,00,000 Trading Wallet Header Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.accent)
                .padding(16.dp),
        ) {
            Text(
                text = "TRADING WALLET (INR)",
                color = colors.onAccent.copy(alpha = 0.7f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatMoney(summary.totalValue),
                color = colors.onAccent,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.onAccent.copy(alpha = 0.15f))
                        .padding(8.dp),
                ) {
                    Text("CASH BALANCE", color = colors.onAccent.copy(alpha = 0.7f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(formatMoney(summary.cashBalance), color = colors.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.onAccent.copy(alpha = 0.15f))
                        .padding(8.dp),
                ) {
                    Text("NET RETURN", color = colors.onAccent.copy(alpha = 0.7f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(formatMoney(summary.totalReturn), color = colors.onAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        WqSectionLabel(text = "Stock Positions (${holdings.size})")

        if (holdings.isEmpty()) {
            WqEmptyMessage(text = "No open stock positions. Place a buy order from Stock Screener.")
        } else {
            holdings.forEach { holding ->
                WqCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenStock(holding.symbol) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MonogramAvatar(
                            colorHex = holding.logoColor,
                            label = holding.symbol,
                            size = 36.dp,
                            textSize = 10.sp,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(holding.symbol, color = colors.fg, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(holding.name, color = colors.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatMoney(holding.currentValue), color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                formatPercent(holding.pnlPercent, holding.pnl >= 0),
                                color = if (holding.pnl >= 0) colors.accent else colors.destructive,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TradeChip(
                            label = "Buy More",
                            background = colors.accent,
                            contentColor = colors.onAccent,
                            modifier = Modifier.weight(1f),
                            onClick = { onTrade(holding.symbol, OrderSide.BUY) },
                        )
                        TradeChip(
                            label = "Sell",
                            background = colors.destructive,
                            contentColor = Color.White,
                            modifier = Modifier.weight(1f),
                            onClick = { onTrade(holding.symbol, OrderSide.SELL) },
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. TAB: MARKET ORDERS AUDIT TRAIL
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun MarketOrdersTabContent(
    orders: List<OrderItem>,
    orderFilter: String,
    onFilterChange: (String) -> Unit,
    onOpenStock: (String) -> Unit = {},
) {
    val colors = WqTheme.colors
    val filteredOrders = orders.filter {
        if (orderFilter == "ALL") true else it.side.equals(orderFilter, ignoreCase = true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("ALL", "BUY", "SELL").forEach { f ->
                WqFilterChip(
                    text = f,
                    selected = orderFilter == f,
                    onClick = { onFilterChange(f) },
                )
            }
        }

        WqSectionLabel(text = "Executed Orders (${filteredOrders.size})")

        if (filteredOrders.isEmpty()) {
            WqEmptyMessage(text = "No executed orders found.")
        } else {
            WqCard {
                filteredOrders.forEachIndexed { index, order ->
                    val isBuy = order.side.equals("BUY", ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenStock(order.symbol) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(if (isBuy) colors.accentSubtle else colors.destructive.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = order.side.take(1),
                                color = if (isBuy) colors.accent else colors.destructive,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(order.symbol, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${formatQuantity(order.quantity)} × ${formatMoney(order.price)}",
                                color = colors.muted,
                                fontSize = 10.sp,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(formatMoney(order.totalAmount), color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(order.status, color = colors.subtle, fontSize = 9.sp)
                        }
                    }
                    if (index != filteredOrders.lastIndex) {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. TAB: WATCHLIST
// ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun WatchlistTabContent(
    watchlistedQuotes: List<StockQuote>,
    watchlistSymbols: Set<String>,
    onToggleWatch: (String) -> Unit,
    onOpenStock: (String) -> Unit = {},
    onTrade: (StockQuote, OrderSide) -> Unit,
) {
    val colors = WqTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WqSectionLabel(text = "Live Stock Watchlist (${watchlistedQuotes.size})")

        if (watchlistedQuotes.isEmpty()) {
            WqEmptyMessage(text = "Your watchlist is empty. Click the ★ icon on any stock to save it here.")
        } else {
            val paired = watchlistedQuotes.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                paired.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { quote ->
                            StockTickerCard(
                                quote = quote,
                                watched = true,
                                onToggleWatch = { onToggleWatch(quote.symbol) },
                                onOpenStock = onOpenStock,
                                onTrade = { side -> onTrade(quote, side) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockTickerCard(
    quote: StockQuote,
    watched: Boolean,
    onToggleWatch: () -> Unit,
    onTrade: (OrderSide) -> Unit,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val currency = if (quote.currency.equals("USD", ignoreCase = true)) "$" else "₹"
    val tint = if (quote.isPositive) colors.accent else colors.destructive

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .clickable { onOpenStock(quote.symbol) }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonogramAvatar(
                colorHex = quote.logoColor(),
                label = quote.symbol,
                size = 32.dp,
                textSize = 10.sp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = quote.symbol,
                    color = colors.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = quote.exchange.ifBlank { "NSE" },
                    color = colors.subtle,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(onClick = onToggleWatch, modifier = Modifier.size(26.dp)) {
                Icon(
                    imageVector = if (watched) Icons.Filled.FilledStar else Icons.Outlined.Star,
                    contentDescription = if (watched) "Remove from watchlist" else "Add to watchlist",
                    tint = if (watched) colors.warning else colors.subtle,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Text(
            text = quote.name,
            color = colors.muted,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = formatMoney(quote.price, currency),
                color = colors.fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatPercent(quote.changePercent, quote.isPositive),
                color = tint,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }

        Text(
            text = "H ${formatMoney(quote.high, currency)} · L ${formatMoney(quote.low, currency)}",
            color = colors.subtle,
            fontSize = 8.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TradeChip(
                label = "Buy",
                background = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier.weight(1f),
                onClick = { onTrade(OrderSide.BUY) },
            )
            TradeChip(
                label = "Sell",
                background = colors.destructive,
                contentColor = Color.White,
                modifier = Modifier.weight(1f),
                onClick = { onTrade(OrderSide.SELL) },
            )
        }
    }
}

@Composable
private fun TradeChip(
    label: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun StockQuote.logoColor(): String = when (symbol.uppercase()) {
    "RELIANCE" -> "#1E5AA8"
    "TCS" -> "#1B4F8A"
    "HDFCBANK" -> "#0B4F9C"
    "INFY" -> "#0A7B83"
    "BHARTIARTL" -> "#E4002B"
    "LT" -> "#005BAA"
    "TATAMOTORS" -> "#123C69"
    "DMART" -> "#F6A21E"
    "ZOMATO" -> "#E23744"
    "DIXON" -> "#5B2C83"
    "NVDA" -> "#76B900"
    "ASML" -> "#0B6E99"
    "MSFT" -> "#1F6FB5"
    "TSLA" -> "#B32222"
    "SUNPHARMA" -> "#B35A00"
    "ICICIBANK" -> "#AE282E"
    else -> "#0B4F9C"
}
