package com.whitequantex.app.ui.screens.investment

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Star as FilledStar
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.UpcomingCompany
import com.whitequantex.app.ui.components.ExplainerBanner
import com.whitequantex.app.ui.components.FiveColumnTickerGridCard
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.toTickerGridItem
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

private val ventureFilters = listOf("All", "Early Stage", "Growth Stage", "Pre-IPO")

@Composable
fun VenturesScreen(
    viewModel: WqMainViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val venturesState by viewModel.ventures.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }

    val allVentures = venturesState.ventures.filter { it.matchesVenture(query) }
    val filtered = when (filter) {
        "Early Stage" -> allVentures.filter { it.isEarlyStage() }
        "Growth Stage" -> allVentures.filter { !it.isEarlyStage() }
        else -> allVentures
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ventures",
                    color = colors.fg,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Diligence-gated private rounds and pre-IPO pipelines.",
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
                        contentDescription = "Refresh ventures",
                        tint = colors.accent,
                    )
                }
            }
        }

        WqSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search ventures, sectors, founders…",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ventureFilters.forEach { item ->
                WqFilterChip(
                    text = item,
                    selected = filter == item,
                    onClick = { filter = item },
                )
            }
        }

        ExplainerBanner(
            isVentures = true,
            activeRoundsCount = allVentures.size,
        )

        FiveColumnTickerGridCard(
            title = "Venture Launchpad",
            icon = Icons.Outlined.BusinessCenter,
            items = filtered.take(5).map {
                it.toTickerGridItem(
                    metric = it.tier.ifBlank { formatPercent(it.changePercent, it.isPositive) },
                    metricPositive = it.isPositive,
                )
            },
            explanationColor = colors.accent,
            explanationLines = listOf(
                "Highlights active private venture rounds open for direct allocation on White Quantex.",
                "Every startup completes entity, founder, and cap-table diligence before listing.",
                "Displays current round tier and indicative secondary mark-to-market change.",
                "Tap any circular ticker to view the venture dossier and allocation sheet.",
            ),
            pillText = "${filtered.size} Rounds",
            pillColor = colors.info,
            emptyText = "No ventures match these filters right now.",
            onItemClick = { ticker ->
                filtered.firstOrNull { it.ticker == ticker.ticker }?.let(viewModel::selectCompany)
            },
        )

        if (filtered.size > 5) {
            filtered.drop(5).chunked(5).forEach { chunk ->
                FiveColumnTickerGridCard(
                    title = "More Venture Rounds",
                    icon = Icons.Outlined.TrendingUp,
                    items = chunk.map {
                        it.toTickerGridItem(
                            metric = it.tier.ifBlank { formatPercent(it.changePercent, it.isPositive) },
                            metricPositive = it.isPositive,
                        )
                    },
                    pillText = "Private",
                    pillColor = colors.info,
                    onItemClick = { ticker ->
                        chunk.firstOrNull { it.ticker == ticker.ticker }?.let(viewModel::selectCompany)
                    },
                )
            }
        }

        WqSectionLabel(text = "Launchpad Cards • ${filtered.size} Deals")
        if (filtered.isEmpty()) {
            WqEmptyMessage(text = "No launchpad cards for this filter.")
        } else {
            filtered.forEach { venture ->
                VentureLaunchpadCard(
                    venture = venture,
                    watched = watchlist.any { it.equals(venture.ticker, ignoreCase = true) },
                    onToggleWatch = { viewModel.toggleWatchlist(venture.ticker) },
                    onInvest = { viewModel.requestTrade(venture) },
                )
            }
        }

        if (venturesState.upcoming.isNotEmpty()) {
            UpcomingPipelineCard(
                upcoming = venturesState.upcoming,
                onOpen = viewModel::selectCompany,
            )
        }
    }
}

@Composable
private fun VentureLaunchpadCard(
    venture: CompanyCardItem,
    watched: Boolean,
    onToggleWatch: () -> Unit,
    onInvest: () -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonogramAvatar(
                colorHex = venture.logoColor,
                label = venture.ticker.ifBlank { venture.shortName },
                size = 46.dp,
                textSize = 12.sp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = venture.name.ifBlank { venture.shortName },
                    color = colors.fg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${venture.ticker} • ${venture.sector.ifBlank { "Private" }}",
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                WqPill(text = venture.tier.ifBlank { "PRIVATE" }, tint = colors.info)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatPercent(venture.changePercent, venture.isPositive),
                    color = if (venture.isPositive) colors.accent else colors.destructive,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WqPill(text = "VALUATION ${venture.valuation.ifBlank { "—" }}", tint = colors.muted)
            Spacer(modifier = Modifier.width(6.dp))
            WqPill(text = venture.metricLabel.ifBlank { "Private round" }, tint = colors.accent)
        }

        if (venture.description.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = venture.description,
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (venture.founderName.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Founder • ${venture.founderName}",
                color = colors.subtle,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onToggleWatch,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (watched) colors.warning.copy(alpha = 0.6f) else colors.borderStrong,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (watched) colors.warning else colors.fg,
                ),
            ) {
                Icon(
                    imageVector = if (watched) Icons.Filled.FilledStar else Icons.Outlined.Star,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (watched) "Watchlisted" else "Watchlist",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Button(
                onClick = onInvest,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.TrendingUp,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(text = "Quick Invest", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun UpcomingPipelineCard(
    upcoming: List<UpcomingCompany>,
    onOpen: (CompanyCardItem) -> Unit,
) {
    val colors = WqTheme.colors
    WqCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.accentSubtle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Whatshot,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Pre-IPO Pipeline",
                color = colors.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            WqPill(text = "${upcoming.size} Filings", tint = colors.info)
        }
        Spacer(modifier = Modifier.height(8.dp))
        upcoming.take(6).forEachIndexed { index, item ->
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
                        text = "${item.targetValuation} • ${item.expectedDate}",
                        color = colors.muted,
                        fontSize = 10.sp,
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
            if (index != upcoming.take(6).lastIndex) {
                HorizontalDivider(color = colors.border, thickness = 1.dp)
            }
        }
    }
}

private fun CompanyCardItem.matchesVenture(query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase()
    return ticker.lowercase().contains(q) ||
        shortName.lowercase().contains(q) ||
        name.lowercase().contains(q) ||
        sector.lowercase().contains(q) ||
        founderName.lowercase().contains(q) ||
        tier.lowercase().contains(q)
}

private fun CompanyCardItem.isEarlyStage(): Boolean {
    val t = tier.uppercase()
    return t.contains("SERIES A") ||
        t.contains("SERIES B") ||
        t.contains("SERIES C") ||
        t.contains("SEED")
}
