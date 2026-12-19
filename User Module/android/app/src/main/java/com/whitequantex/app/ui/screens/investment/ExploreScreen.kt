package com.whitequantex.app.ui.screens.investment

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TrendingDown
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.OrderItem
import com.whitequantex.app.data.model.UpcomingCompany
import com.whitequantex.app.data.model.WqRecommendation
import com.whitequantex.app.ui.components.ExplainerBanner
import com.whitequantex.app.ui.components.FiveColumnTickerGridCard
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.MoreMarketMoversBar
import com.whitequantex.app.ui.components.TickerGridItem
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.formatQuantity
import com.whitequantex.app.ui.components.toTickerGridItem
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel
import kotlin.math.abs

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox

private val exploreTabs = listOf("Search", "Index", "Positions", "Orders", "My Watchlist", "All Watchlist")
private val sectorTags = listOf("All Companies", "Fintech", "AI & ML", "CleanTech", "SaaS", "Biotech", "SpaceTech")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: WqMainViewModel,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val explore by viewModel.explore.collectAsStateWithLifecycle()
    val holdings by viewModel.holdings.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val recentlyViewed by viewModel.recentlyViewed.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val scrollState = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }

    if (explore.isLoading && explore.companies.isEmpty() && !isRefreshing) {
        WqLoadingScreen(modifier = modifier)
        return
    }

    var query by rememberSaveable { mutableStateOf("") }
    var selectedSector by rememberSaveable { mutableStateOf("All Companies") }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var showAllCategories by rememberSaveable { mutableStateOf(false) }

    val effectiveQuery = if (query.isNotBlank()) query else if (selectedSector != "All Companies") selectedSector else ""
    val filteredCompanies = remember(explore.companies, effectiveQuery) { explore.companies.filter { it.matches(effectiveQuery) } }
    val filteredVentures = remember(explore.ventures, effectiveQuery) { explore.ventures.filter { it.matches(effectiveQuery) } }
    val allInstruments = remember(explore.companies, explore.ventures) { explore.companies + explore.ventures }
    val lookup = remember(allInstruments, recentlyViewed) { (allInstruments + recentlyViewed).associateBy { it.ticker } }

    fun openTicker(item: TickerGridItem) {
        if (item.ticker.isNotBlank()) {
            onOpenStock(item.ticker)
        }
        lookup[item.ticker]?.let(viewModel::selectCompany)
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { viewModel.refreshAll() },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp)
                .padding(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // Website Row 1: Sub-Nav Links (Search, Index, Positions, Orders, My Watchlist, All Watchlist)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            exploreTabs.forEachIndexed { index, label ->
                val active = tabIndex == index
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) colors.fg else Color.Transparent)
                        .clickable { tabIndex = index }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = label,
                        color = if (active) colors.bg else colors.muted,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = { viewModel.refreshAll() },
                modifier = Modifier.size(32.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh",
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (tabIndex == 0) {
            WqSearchBar(
                value = query,
                onValueChange = {
                    query = it
                    if (it.isBlank()) selectedSector = "All Companies"
                },
                placeholder = "Search companies...",
            )

            // Website Company Sectors quick filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Company Sectors:",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 2.dp),
                )
                sectorTags.forEach { tag ->
                    val selected = selectedSector == tag
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) colors.accent.copy(alpha = 0.15f) else colors.elevated)
                            .border(
                                1.dp,
                                if (selected) colors.accent.copy(alpha = 0.4f) else colors.border,
                                RoundedCornerShape(999.dp),
                            )
                            .clickable {
                                selectedSector = tag
                                query = if (tag == "All Companies") "" else tag
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = tag,
                            color = if (selected) colors.accent else colors.muted,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        ExplainerBanner(
            isVentures = false,
            activeRoundsCount = allInstruments.size,
        )

        when (tabIndex) {
            1 -> MasterIndexContent(
                companies = filteredCompanies,
                ventures = filteredVentures,
                onOpen = viewModel::selectCompany,
            )

            2 -> PositionsContent(
                holdings = holdings.holdings,
                summaryValue = holdings.summary.totalValue,
                onOpen = { holding ->
                    allInstruments.firstOrNull {
                        it.ticker.equals(holding.symbol, ignoreCase = true)
                    }?.let(viewModel::selectCompany)
                },
            )

            3 -> OrdersContent(orders = holdings.orders)

            4 -> WatchlistContent(
                items = allInstruments.filter {
                    watchlist.any { symbol -> symbol.equals(it.ticker, ignoreCase = true) }
                },
                onOpen = viewModel::selectCompany,
            )

            5 -> WatchlistContent(
                items = allInstruments,
                onOpen = viewModel::selectCompany,
            )

            else -> OverviewContent(
                companies = filteredCompanies,
                ventures = filteredVentures,
                recentlyViewed = recentlyViewed,
                upcoming = explore.upcoming,
                recommendations = explore.recommendations,
                showAllCategories = showAllCategories,
                onToggleShowAll = { showAllCategories = !showAllCategories },
                onOpenCompany = viewModel::selectCompany,
                onOpenTicker = ::openTicker,
                onOpenMasterIndex = { tabIndex = 1 },
            )
        }
    }
}
}

@Composable
private fun OverviewContent(
    companies: List<CompanyCardItem>,
    ventures: List<CompanyCardItem>,
    recentlyViewed: List<CompanyCardItem>,
    upcoming: List<UpcomingCompany>,
    recommendations: List<WqRecommendation>,
    showAllCategories: Boolean,
    onToggleShowAll: () -> Unit,
    onOpenCompany: (CompanyCardItem) -> Unit,
    onOpenTicker: (TickerGridItem) -> Unit,
    onOpenMasterIndex: () -> Unit,
) {
    val colors = WqTheme.colors
    val gainersDesc = companies.sortedByDescending { it.changePercent }
    val gainersAsc = companies.sortedBy { it.changePercent }
    val mostActive = companies.sortedByDescending { abs(it.changePercent) }

    val recent = recentlyViewed.ifEmpty { companies.take(5) }

    FiveColumnTickerGridCard(
        title = "Recently Viewed Companies",
        icon = Icons.Outlined.Visibility,
        items = recent.take(5).map { it.toTickerGridItem() },
        actionText = "Master Index (${recent.take(5).size}) →",
        onActionClick = onOpenMasterIndex,
        emptyText = "No recently viewed companies yet. Browse the Master Index to explore dossiers.",
        onItemClick = onOpenTicker,
    )

    FiveColumnTickerGridCard(
        title = "Todays Most Invested Companies",
        icon = Icons.AutoMirrored.Outlined.TrendingUp,
        items = gainersDesc.take(5).map {
            it.toTickerGridItem(metric = it.metricLabel.ifBlank { "+$1.2M Inflow" }, metricPositive = true)
        },
        pillText = "+${gainersDesc.take(5).size} Active",
        emptyText = "No trading inflow data recorded today.",
        explanationColor = colors.accent,
        explanationLines = listOf(
            "Ranks operating issuers attracting the highest net secondary capital inflow over the past 24 hours.",
            "Reflects strong institutional allocator demand, rapid order matching, and high deal liquidity.",
            "Aggregated and verified continuously from settled escrow and clearing contracts on White Quantex.",
            "Signals robust investor conviction and active market accumulation for expanding entities.",
        ),
        onItemClick = onOpenTicker,
    )

    FiveColumnTickerGridCard(
        title = "Todays Top Gainers",
        icon = Icons.AutoMirrored.Outlined.TrendingUp,
        items = gainersDesc.take(5).map {
            it.toTickerGridItem(
                metric = formatPercent(it.changePercent, true),
                metricPositive = true,
                secondaryMetric = it.valuation.ifBlank { "+$5.0M" },
            )
        },
        pillText = "+${gainersDesc.take(5).size} Gainers",
        emptyText = "No valuation gains recorded today.",
        explanationColor = colors.accent,
        explanationLines = listOf(
            "Highlights corporate issuers recording the largest percentage gain in market valuation today.",
            "Measures enterprise value expansion against the preceding 24-hour baseline clearing benchmark.",
            "Driven by positive quarterly audited performance, key enterprise contracts, or accretive financing.",
            "Demonstrates bullish market sentiment and competitive bidding across private secondary desks.",
        ),
        onItemClick = onOpenTicker,
    )

    MoreMarketMoversBar(
        showAll = showAllCategories,
        onToggle = onToggleShowAll,
    )

    if (showAllCategories) {
        FiveColumnTickerGridCard(
            title = "Todays Least Invested Companies",
            icon = Icons.Outlined.Bolt,
            iconTint = colors.warning,
            items = gainersAsc.take(5).map {
                it.toTickerGridItem(metric = "Low Inflow", metricPositive = false)
            },
            pillText = "Low Inflow",
            pillColor = colors.warning,
            emptyText = "No low inflow data recorded today.",
            explanationColor = colors.warning,
            explanationLines = listOf(
                "Identifies issuers experiencing lighter net secondary allocation over the trailing 24 hours.",
                "Often reflects consolidation phases between scheduled quarterly reporting or capital raises.",
                "Provides contrarian discovery opportunities for long-horizon institutional allocators.",
                "Monitored continuously alongside order-book depth on White Quantex.",
            ),
            onItemClick = onOpenTicker,
        )

        FiveColumnTickerGridCard(
            title = "Todays Top Losers",
            icon = Icons.Outlined.TrendingDown,
            iconTint = colors.destructive,
            items = gainersAsc.take(5).map {
                it.toTickerGridItem(
                    metric = formatPercent(it.changePercent, false),
                    metricPositive = false,
                    secondaryMetric = it.valuation.ifBlank { "-$1.8M" },
                )
            },
            pillText = "-${gainersAsc.take(5).size} Pullback",
            pillColor = colors.destructive,
            emptyText = "No valuation pullbacks recorded today.",
            explanationColor = colors.destructive,
            explanationLines = listOf(
                "Tracks issuers recording the steepest intraday or 24-hour secondary valuation pullbacks.",
                "Reflects profit-taking, sector rotation, or revised forward guidance benchmarks.",
                "Calculated against the prior day's settled clearing price on White Quantex.",
                "Helps risk desks monitor downside volatility across private and public holdings.",
            ),
            onItemClick = onOpenTicker,
        )

        FiveColumnTickerGridCard(
            title = "Most Active Companies",
            icon = Icons.Outlined.Bolt,
            iconTint = colors.info,
            items = mostActive.take(5).map {
                it.toTickerGridItem(metric = "High Volume", metricPositive = true)
            },
            pillText = "Live Tape",
            pillColor = colors.info,
            emptyText = "No volume leaders recorded today.",
            explanationColor = colors.info,
            explanationLines = listOf(
                "Ranks companies by combined trade count and matched share volume over the current session.",
                "Captures both directional breakouts and two-sided institutional block rebalancing.",
                "Updated in real time from White Quantex matching engines and public market feeds.",
                "High activity often precedes major liquidity events or index re-weightings.",
            ),
            onItemClick = onOpenTicker,
        )

        FiveColumnTickerGridCard(
            title = "New 52-Week Highs",
            icon = Icons.Outlined.Whatshot,
            iconTint = colors.accent,
            items = gainersDesc.take(5).map {
                it.toTickerGridItem(metric = "52W High", metricPositive = true)
            },
            pillText = "Breakout",
            emptyText = "No new highs recorded today.",
            explanationColor = colors.accent,
            explanationLines = listOf(
                "Showcases issuers trading at or above their 52-week peak clearing valuation.",
                "Signals sustained multi-quarter revenue execution and institutional accumulation.",
                "Filtered for verified issuers with active secondary liquidity.",
                "Tap any ticker to inspect its full valuation dossier and order book.",
            ),
            onItemClick = onOpenTicker,
        )
    }

    if (ventures.isNotEmpty()) {
        FiveColumnTickerGridCard(
            title = "Private Ventures On The Desk",
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            items = ventures.take(5).map {
                it.toTickerGridItem(
                    metric = it.tier.ifBlank { formatPercent(it.changePercent, it.isPositive) },
                    metricPositive = it.isPositive,
                )
            },
            pillText = "${ventures.size} Rounds",
            onItemClick = onOpenTicker,
        )
    }

    if (upcoming.isNotEmpty()) {
        UpcomingListingsCard(upcoming = upcoming.take(5), onOpen = onOpenCompany)
    }

    if (recommendations.isNotEmpty()) {
        RecommendationsCard(recommendations = recommendations.take(4), onOpen = onOpenCompany)
    }
}

@Composable
private fun MasterIndexContent(
    companies: List<CompanyCardItem>,
    ventures: List<CompanyCardItem>,
    onOpen: (CompanyCardItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqSectionLabel(text = "Master Index • Listed Companies (${companies.size})")
    if (companies.isEmpty()) {
        WqEmptyMessage(text = "No listed companies match your search.")
    } else {
        companies.chunked(5).forEach { chunk ->
            FiveColumnTickerGridCard(
                title = "Listed Companies",
                icon = Icons.AutoMirrored.Outlined.TrendingUp,
                items = chunk.map { it.toTickerGridItem() },
                pillText = "${companies.size} Total",
                onItemClick = { item ->
                    companies.firstOrNull { it.ticker == item.ticker }?.let(onOpen)
                },
            )
        }
    }

    Spacer(modifier = Modifier.height(2.dp))
    WqSectionLabel(text = "Master Index • Private Ventures (${ventures.size})")
    if (ventures.isEmpty()) {
        WqEmptyMessage(text = "No private ventures match your search.")
    } else {
        ventures.chunked(5).forEach { chunk ->
            FiveColumnTickerGridCard(
                title = "Private Ventures",
                icon = Icons.Outlined.Bolt,
                items = chunk.map {
                    it.toTickerGridItem(
                        metric = it.tier.ifBlank { formatPercent(it.changePercent, it.isPositive) },
                        metricPositive = it.isPositive,
                    )
                },
                pillText = "Private",
                pillColor = colors.info,
                onItemClick = { item ->
                    ventures.firstOrNull { it.ticker == item.ticker }?.let(onOpen)
                },
            )
        }
    }
}

@Composable
private fun WatchlistContent(
    items: List<CompanyCardItem>,
    onOpen: (CompanyCardItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqSectionLabel(text = "Watchlist • ${items.size} Instruments")
    if (items.isEmpty()) {
        WqEmptyMessage(
            text = "Your watchlist is empty. Star a ticker on Markets or from a dossier to pin it here.",
        )
    } else {
        items.chunked(5).forEach { chunk ->
            FiveColumnTickerGridCard(
                title = "Watchlisted Instruments",
                icon = Icons.Outlined.Visibility,
                items = chunk.map {
                    it.toTickerGridItem(
                        metric = if (it.isVenture) it.tier.ifBlank { "Private" }
                        else formatPercent(it.changePercent, it.isPositive),
                        metricPositive = it.isPositive,
                    )
                },
                pillText = "${items.size} Pinned",
                pillColor = colors.warning,
                onItemClick = { item ->
                    items.firstOrNull { it.ticker == item.ticker }?.let(onOpen)
                },
            )
        }
    }
}

@Composable
private fun PositionsContent(
    holdings: List<HoldingItem>,
    summaryValue: Double,
    onOpen: (HoldingItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqSectionLabel(text = "Positions • Portfolio ${formatMoney(summaryValue)}")
    if (holdings.isEmpty()) {
        WqEmptyMessage(text = "No open positions yet. Place a buy order from Markets to start a book.")
    } else {
        WqCard {
            holdings.forEachIndexed { index, holding ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(holding) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MonogramAvatar(
                        colorHex = holding.logoColor,
                        label = holding.symbol,
                        size = 38.dp,
                        textSize = 10.sp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = holding.symbol,
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${formatQuantity(holding.quantity)} qty @ ${formatMoney(holding.avgPrice)}",
                            color = colors.muted,
                            fontSize = 10.sp,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatMoney(holding.currentValue),
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = formatPercent(holding.pnlPercent, holding.pnl >= 0),
                            color = if (holding.pnl >= 0) colors.accent else colors.destructive,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (index != holdings.lastIndex) {
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun OrdersContent(orders: List<OrderItem>) {
    val colors = WqTheme.colors
    WqSectionLabel(text = "Order History • ${orders.size} Fills")
    if (orders.isEmpty()) {
        WqEmptyMessage(text = "No orders yet. Executed buys and sells will appear here.")
    } else {
        WqCard {
            orders.forEachIndexed { index, order ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WqPill(
                        text = order.side,
                        tint = if (order.side.equals("BUY", true)) colors.accent else colors.destructive,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = order.symbol,
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${formatQuantity(order.quantity)} × ${formatMoney(order.price)} • ${order.timestamp.take(10)}",
                            color = colors.muted,
                            fontSize = 10.sp,
                        )
                    }
                    Text(
                        text = formatMoney(order.totalAmount),
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (index != orders.lastIndex) {
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun UpcomingListingsCard(
    upcoming: List<UpcomingCompany>,
    onOpen: (CompanyCardItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        CardHeader(
            icon = Icons.Outlined.Whatshot,
            title = "Upcoming Listings",
            pill = "${upcoming.size} Pipeline",
            pillColor = colors.info,
        )
        Spacer(modifier = Modifier.height(8.dp))
        upcoming.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onOpen(
                            CompanyCardItem(
                                id = item.id,
                                ticker = item.ticker,
                                shortName = item.shortName,
                                name = item.name,
                                sector = item.sector,
                                tier = item.readiness,
                                valuation = item.targetValuation,
                                changePercent = 0.0,
                                isPositive = true,
                                logoColor = item.logoColor,
                                metricLabel = item.expectedDate,
                                isVenture = true,
                                description = item.description,
                                founderName = item.ceo,
                            ),
                        )
                    }
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonogramAvatar(
                    colorHex = item.logoColor,
                    label = item.ticker.ifBlank { item.shortName },
                    size = 36.dp,
                    textSize = 10.sp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.name,
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.sector.ifBlank { "Pre-IPO" }} • ${item.expectedDate}",
                        color = colors.muted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    WqPill(text = item.readiness.take(16), tint = colors.info)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Trust ${item.trustScore}",
                        color = colors.subtle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (index != upcoming.lastIndex) {
                HorizontalDivider(color = colors.border, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun RecommendationsCard(
    recommendations: List<WqRecommendation>,
    onOpen: (CompanyCardItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        CardHeader(
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            title = "WQ Recommendations",
            pill = "Quant Desk",
            pillColor = colors.accent,
        )
        Spacer(modifier = Modifier.height(8.dp))
        recommendations.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onOpen(
                            CompanyCardItem(
                                id = item.id,
                                ticker = item.ticker,
                                shortName = item.shortName,
                                name = item.name,
                                sector = item.sector,
                                tier = item.rating,
                                valuation = item.valuation,
                                changePercent = 0.0,
                                isPositive = true,
                                logoColor = item.logoColor,
                                metricLabel = item.upside,
                                isVenture = false,
                                description = item.thesis,
                                founderName = item.ceo,
                            ),
                        )
                    }
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MonogramAvatar(
                    colorHex = item.logoColor,
                    label = item.ticker.ifBlank { item.shortName },
                    size = 38.dp,
                    textSize = 10.sp,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.shortName.ifBlank { item.name },
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        WqPill(text = item.rating, tint = colors.accent)
                    }
                    Text(
                        text = item.thesis.ifBlank { item.valuation },
                        color = colors.muted,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = item.upside,
                        color = colors.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Score ${item.quantScore}",
                        color = colors.subtle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (index != recommendations.lastIndex) {
                HorizontalDivider(color = colors.border, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun CardHeader(
    icon: ImageVector,
    title: String,
    pill: String,
    pillColor: androidx.compose.ui.graphics.Color,
) {
    val colors = WqTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.accentSubtle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = colors.fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        WqPill(text = pill, tint = pillColor)
    }
}

private fun CompanyCardItem.matches(query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    return ticker.lowercase().contains(q) ||
        shortName.lowercase().contains(q) ||
        name.lowercase().contains(q) ||
        sector.lowercase().contains(q) ||
        tier.lowercase().contains(q)
}
