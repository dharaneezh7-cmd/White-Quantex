package com.whitequantex.app.ui.screens.investment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.whitequantex.app.data.model.PortfolioSummary
import com.whitequantex.app.ui.components.HoldingsSkeleton
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.WqSegmentedTabs
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.formatQuantity
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoldingsScreen(
    viewModel: WqMainViewModel,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val holdings by viewModel.holdings.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val scrollState = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }

    if (holdings.isLoading && holdings.holdings.isEmpty() && !isRefreshing) {
        HoldingsSkeleton(modifier = modifier)
        return
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortBy by rememberSaveable { mutableStateOf("VALUE_DESC") }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var divisionTab by rememberSaveable { mutableStateOf("ALL") }
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    var sortMenuExpanded by rememberSaveable { mutableStateOf(false) }

    val rawHoldings = holdings.holdings
    val summary = holdings.summary

    // Compute division counts
    val companiesCount = rawHoldings.count {
        it.assetType.equals("COMPANY", ignoreCase = true) || it.assetType.contains("CORP", ignoreCase = true)
    }
    val venturesCount = rawHoldings.count {
        it.assetType.equals("VENTURE", ignoreCase = true) || it.assetType.contains("STARTUP", ignoreCase = true)
    }
    val stocksCount = rawHoldings.count {
        it.assetType.equals("STOCK", ignoreCase = true) || it.assetType.contains("EQUITY", ignoreCase = true) ||
                (companiesCount == 0 && venturesCount == 0)
    }

    // Filter and sort items (remembered for UI performance)
    val sortedHoldings = remember(rawHoldings, divisionTab, searchQuery, sortBy) {
        val filteredByDivision = rawHoldings.filter { item ->
            when (divisionTab) {
                "COMPANY" -> item.assetType.equals("COMPANY", ignoreCase = true) || item.assetType.contains("CORP", ignoreCase = true)
                "VENTURE" -> item.assetType.equals("VENTURE", ignoreCase = true) || item.assetType.contains("STARTUP", ignoreCase = true)
                "STOCK" -> item.assetType.equals("STOCK", ignoreCase = true) || item.assetType.contains("EQUITY", ignoreCase = true) ||
                        (companiesCount == 0 && venturesCount == 0)
                else -> true
            }
        }
        val filteredBySearch = filteredByDivision.filter { item ->
            if (searchQuery.isBlank()) true
            else item.name.contains(searchQuery, ignoreCase = true) ||
                    item.symbol.contains(searchQuery, ignoreCase = true) ||
                    item.sector.contains(searchQuery, ignoreCase = true)
        }
        filteredBySearch.sortedWith { a, b ->
            when (sortBy) {
                "VALUE_DESC" -> b.currentValue.compareTo(a.currentValue)
                "PL_DESC" -> b.pnlPercent.compareTo(a.pnlPercent)
                "PL_ASC" -> a.pnlPercent.compareTo(b.pnlPercent)
                "NAME_ASC" -> a.name.compareTo(b.name, ignoreCase = true)
                else -> 0
            }
        }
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
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        // ── TOP BAR HEADER ────────────────────────────────────────────────────
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Holdings",
                    color = colors.fg,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Portfolio, positions & execution history",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            WqPill(
                text = "LIVE",
                tint = colors.accent,
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = { viewModel.refreshAll() }) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh portfolio",
                        tint = colors.accent,
                    )
                }
            }
        }

        // ── 6 COMPACT METRIC SUMMARY CARDS GRID ────────────────────────────────
        SummaryMetricGrid(summary = summary, rawHoldingsCount = rawHoldings.size)

        // ── DIVISION TABS (ALL, Companies, Ventures, Stocks) ──────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DivisionChip(
                label = "ALL",
                count = rawHoldings.size,
                selected = divisionTab == "ALL",
                onClick = { divisionTab = "ALL" },
                modifier = Modifier.weight(1f),
            )
            DivisionChip(
                label = "Companies",
                count = companiesCount,
                selected = divisionTab == "COMPANY",
                onClick = { divisionTab = "COMPANY" },
                modifier = Modifier.weight(1f),
            )
            DivisionChip(
                label = "Ventures",
                count = venturesCount,
                selected = divisionTab == "VENTURE",
                onClick = { divisionTab = "VENTURE" },
                modifier = Modifier.weight(1f),
            )
            DivisionChip(
                label = "Stocks",
                count = stocksCount,
                selected = divisionTab == "STOCK",
                onClick = { divisionTab = "STOCK" },
                modifier = Modifier.weight(1f),
            )
        }

        // ── CONTROLS ROW: SEARCH, SORT, GRID/LIST TOGGLE ──────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = "Search holdings...",
                        fontSize = 11.sp,
                        color = colors.subtle,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.elevated,
                    unfocusedContainerColor = colors.elevated,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedTextColor = colors.fg,
                    unfocusedTextColor = colors.fg,
                ),
                shape = RoundedCornerShape(10.dp),
            )

            // Sort Dropdown Trigger
            Box {
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.elevated)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .clickable { sortMenuExpanded = true }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Sort",
                            tint = colors.muted,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = when (sortBy) {
                                "VALUE_DESC" -> "Value"
                                "PL_DESC" -> "Profit %"
                                "PL_ASC" -> "Loss %"
                                "NAME_ASC" -> "A-Z"
                                else -> "Sort"
                            },
                            color = colors.fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Highest Value", fontSize = 12.sp) },
                        onClick = { sortBy = "VALUE_DESC"; sortMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Highest Profit %", fontSize = 12.sp) },
                        onClick = { sortBy = "PL_DESC"; sortMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Highest Loss %", fontSize = 12.sp) },
                        onClick = { sortBy = "PL_ASC"; sortMenuExpanded = false },
                    )
                    DropdownMenuItem(
                        text = { Text("Name (A-Z)", fontSize = 12.sp) },
                        onClick = { sortBy = "NAME_ASC"; sortMenuExpanded = false },
                    )
                }
            }

            // Grid vs List View Toggle
            Row(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.elevated)
                    .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isGridView) colors.accent else Color.Transparent)
                        .clickable { isGridView = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridView,
                        contentDescription = "Grid View",
                        tint = if (isGridView) colors.onAccent else colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!isGridView) colors.accent else Color.Transparent)
                        .clickable { isGridView = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.List,
                        contentDescription = "List View",
                        tint = if (!isGridView) colors.onAccent else colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // ── SEGMENTED TABS: POSITIONS VS ORDERS ──────────────────────────────
        WqSegmentedTabs(
            options = listOf("Positions (${sortedHoldings.size})", "Orders (${holdings.orders.size})"),
            selectedIndex = tabIndex,
            onSelect = { tabIndex = it },
        )

        // ── MAIN CONTENT ─────────────────────────────────────────────────────
        if (tabIndex == 0) {
            WqSectionLabel(
                text = if (isGridView) "Open Positions Grid" else "Open Positions List",
            )
            if (sortedHoldings.isEmpty()) {
                WqEmptyMessage(text = "No open positions match your search/filter.")
            } else if (isGridView) {
                // 2-COLUMN MOBILE CARD GRID
                val pairedHoldings = sortedHoldings.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pairedHoldings.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            pair.forEach { holding ->
                                GridPositionCard(
                                    holding = holding,
                                    onOpenStock = onOpenStock,
                                    onTrade = { side ->
                                        viewModel.requestTrade(
                                            symbol = holding.symbol,
                                            name = holding.name,
                                            logoColor = holding.logoColor,
                                            price = holding.currentPrice,
                                            side = side,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                // DETAILED 1-COLUMN LIST
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sortedHoldings.forEach { holding ->
                        PositionCard(
                            holding = holding,
                            onOpenStock = onOpenStock,
                            onTrade = { side ->
                                viewModel.requestTrade(
                                    symbol = holding.symbol,
                                    name = holding.name,
                                    logoColor = holding.logoColor,
                                    price = holding.currentPrice,
                                    side = side,
                                )
                            },
                        )
                    }
                }
            }
        } else {
            WqSectionLabel(text = "Order History")
            if (holdings.orders.isEmpty()) {
                WqEmptyMessage(text = "No orders yet. Executed trades appear here instantly.")
            } else {
                WqCard {
                    holdings.orders.forEachIndexed { index, order ->
                        OrderRow(
                            order = order,
                            onOpenStock = onOpenStock,
                        )
                        if (index != holdings.orders.lastIndex) {
                            HorizontalDivider(color = colors.border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}
}

/**
 * 6 Compact Summary Metric Cards in a 2-Column Grid Layout matching http://localhost:7000/holdings.
 */
@Composable
fun SummaryMetricGrid(
    summary: PortfolioSummary,
    rawHoldingsCount: Int,
) {
    val positive = summary.totalReturn >= 0

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Card 1: Holdings Value
            MetricCard(
                title = "Holdings Value",
                value = formatMoney(summary.totalValue),
                subText = if (summary.totalValue > 0) "100.0% of portfolio" else "0.0% of portfolio",
                isPulsing = summary.totalValue > 0,
                modifier = Modifier.weight(1f),
            )
            // Card 2: Total Profit / Loss
            MetricCard(
                title = "Total Profit / Loss",
                value = formatMoney(summary.totalReturn),
                percent = formatPercent(summary.returnPercent, positive),
                subText = if (positive) "Net Appreciation" else "Net Drawdown",
                statusBadge = if (positive) "PROFIT" else "LOSS",
                isPositive = positive,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Card 3: 1-Day Profit / Loss
            MetricCard(
                title = "1-Day Profit / Loss",
                value = formatMoney(summary.dayReturn),
                percent = formatPercent(summary.dayReturnPercent, summary.dayReturn >= 0),
                subText = "24h profit amount",
                isPositive = summary.dayReturn >= 0,
                modifier = Modifier.weight(1f),
            )
            // Card 4: 1-Month Profit / Loss
            MetricCard(
                title = "1-Month Profit / Loss",
                value = formatMoney(summary.monthReturn),
                percent = formatPercent(summary.monthReturnPercent, summary.monthReturn >= 0),
                subText = "30d profit amount",
                isPositive = summary.monthReturn >= 0,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Card 5: Cost Basis
            MetricCard(
                title = "Cost Basis",
                value = formatMoney(summary.investedAmount),
                subText = "Capital committed",
                modifier = Modifier.weight(1f),
            )
            // Card 6: Position Overview
            MetricCard(
                title = "Position Overview",
                value = "$rawHoldingsCount Positions",
                subText = "Cash • ${formatMoney(summary.cashBalance)}",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    percent: String? = null,
    subText: String = "",
    statusBadge: String? = null,
    isPulsing: Boolean = false,
    isPositive: Boolean = true,
) {
    val colors = WqTheme.colors
    val accentColor = if (isPositive) colors.accent else colors.destructive

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.elevated)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.uppercase(),
                color = colors.muted,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isPulsing) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            } else if (statusBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor.copy(alpha = 0.15f))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = statusBadge,
                        color = accentColor,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = colors.fg,
            fontSize = 15.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        if (percent != null) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isPositive) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(10.dp),
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = percent,
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (subText.isNotBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subText,
                color = colors.subtle,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DivisionChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.accent else colors.elevated)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.border,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                color = if (selected) colors.onAccent else colors.fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) colors.onAccent.copy(alpha = 0.25f)
                        else colors.border.copy(alpha = 0.6f),
                    )
                    .padding(horizontal = 4.dp, vertical = 1.dp),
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

/**
 * Mobile Card Grid Position Card (2-Column format) matching web grid-cols-1 md:grid-cols-2 lg:grid-cols-3.
 */
@Composable
fun GridPositionCard(
    holding: HoldingItem,
    onTrade: (OrderSide) -> Unit,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val positive = holding.pnl >= 0

    WqCard(modifier = modifier) {
        // Header: Monogram Logo + Symbol/Sector + P&L Badge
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
                size = 32.dp,
                textSize = 10.sp,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holding.symbol,
                    color = colors.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = holding.name,
                    color = colors.muted,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (positive) colors.accentSubtle
                        else colors.destructive.copy(alpha = 0.12f),
                    )
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = formatPercent(holding.pnlPercent, positive),
                    color = if (positive) colors.accent else colors.destructive,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 2x2 Financial Metrics Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.elevated)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("SHARES", color = colors.subtle, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text(formatQuantity(holding.quantity), color = colors.fg, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("LTP", color = colors.subtle, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text(formatMoney(holding.currentPrice), color = colors.fg, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("COST", color = colors.subtle, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text(formatMoney(holding.investedAmount), color = colors.muted, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("VALUE", color = colors.subtle, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                    Text(formatMoney(holding.currentValue), color = colors.fg, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Footer: P&L Amount & Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "UNREALIZED P&L",
                    color = colors.subtle,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatMoney(holding.pnl),
                    color = if (positive) colors.accent else colors.destructive,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .height(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.accent)
                        .clickable { onTrade(OrderSide.BUY) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Buy", color = colors.onAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .height(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.elevated)
                        .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                        .clickable { onTrade(OrderSide.SELL) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Sell", color = colors.destructive, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * 1-Column List Position Card layout.
 */
@Composable
private fun PositionCard(
    holding: HoldingItem,
    onTrade: (OrderSide) -> Unit,
    onOpenStock: (String) -> Unit = {},
) {
    val colors = WqTheme.colors
    val positive = holding.pnl >= 0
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
                size = 42.dp,
                textSize = 11.sp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = holding.symbol,
                        color = colors.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    WqPill(
                        text = holding.assetType.replace('_', ' '),
                        tint = colors.muted,
                    )
                }
                Text(
                    text = holding.name,
                    color = colors.muted,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatMoney(holding.currentValue),
                    color = colors.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = formatPercent(holding.pnlPercent, positive),
                    color = if (positive) colors.accent else colors.destructive,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WqInfo(label = "QTY", value = formatQuantity(holding.quantity), modifier = Modifier.weight(1f))
            WqInfo(label = "AVG", value = formatMoney(holding.avgPrice), modifier = Modifier.weight(1f))
            WqInfo(label = "LTP", value = formatMoney(holding.currentPrice), modifier = Modifier.weight(1f))
            WqInfo(
                label = "P&L",
                value = formatMoney(holding.pnl),
                valueColor = if (positive) colors.accent else colors.destructive,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TradeAction(
                label = "Buy More",
                background = colors.accent,
                contentColor = colors.onAccent,
                modifier = Modifier.weight(1f),
                onClick = { onTrade(OrderSide.BUY) },
            )
            TradeAction(
                label = "Sell",
                background = colors.elevated,
                contentColor = colors.destructive,
                bordered = true,
                modifier = Modifier.weight(1f),
                onClick = { onTrade(OrderSide.SELL) },
            )
        }
    }
}

@Composable
private fun WqInfo(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = WqTheme.colors.fg,
) {
    val colors = WqTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.elevated)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = colors.subtle,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TradeAction(
    label: String,
    background: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    bordered: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .then(
                if (bordered) {
                    Modifier.border(1.dp, colors.border, RoundedCornerShape(9.dp))
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun OrderRow(
    order: OrderItem,
    onOpenStock: (String) -> Unit = {},
) {
    val colors = WqTheme.colors
    val buy = order.side.equals("BUY", ignoreCase = true)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onOpenStock(order.symbol) }
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    if (buy) colors.accentSubtle else colors.destructive.copy(alpha = 0.12f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = order.side.take(1),
                color = if (buy) colors.accent else colors.destructive,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
            )
        }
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatMoney(order.totalAmount),
                color = colors.fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = order.status,
                color = colors.subtle,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
