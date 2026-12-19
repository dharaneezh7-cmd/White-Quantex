package com.whitequantex.app.ui.screens.investment

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.ui.components.FiveColumnTickerGridCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.toTickerGridItem
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@Composable
fun WatchlistScreen(
    viewModel: WqMainViewModel,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val explore by viewModel.explore.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }

    val allInstruments = explore.companies + explore.ventures
    val pinned = allInstruments.filter { instrument ->
        watchlist.any { it.equals(instrument.ticker, ignoreCase = true) }
    }
    val filtered = pinned.filter { instrument ->
        val kindMatch = when (filter) {
            "Listed" -> !instrument.isVenture
            "Ventures" -> instrument.isVenture
            else -> true
        }
        val queryMatch = query.isBlank() ||
            instrument.ticker.contains(query.trim(), ignoreCase = true) ||
            instrument.shortName.contains(query.trim(), ignoreCase = true) ||
            instrument.name.contains(query.trim(), ignoreCase = true) ||
            instrument.sector.contains(query.trim(), ignoreCase = true)
        kindMatch && queryMatch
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
                    text = "Watchlist",
                    color = colors.fg,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Every ticker you pinned, in one mobile grid.",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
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
                        contentDescription = "Refresh watchlist",
                        tint = colors.accent,
                    )
                }
            }
        }

        WqSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "Search your watchlist…",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("All", "Listed", "Ventures").forEach { item ->
                WqFilterChip(
                    text = item,
                    selected = filter == item,
                    onClick = { filter = item },
                )
            }
        }

        WqSectionLabel(text = "Pinned Instruments • ${filtered.size}")

        if (filtered.isEmpty()) {
            WqEmptyMessage(
                text = "No pinned instruments for this filter. Tap the star on Markets or in a dossier to add one.",
            )
        } else {
            filtered.chunked(5).forEach { chunk ->
                FiveColumnTickerGridCard(
                    title = "Watchlist",
                    icon = Icons.Outlined.Star,
                    items = chunk.map {
                        it.toTickerGridItem(
                            metric = if (it.isVenture) {
                                it.tier.ifBlank { "Private" }
                            } else {
                                formatPercent(it.changePercent, it.isPositive)
                            },
                            metricPositive = it.isPositive,
                        )
                    },
                    pillText = "${filtered.size} Pinned",
                    pillColor = colors.warning,
                    onItemClick = { ticker ->
                        if (ticker.ticker.isNotBlank()) {
                            onOpenStock(ticker.ticker)
                        }
                        chunk.firstOrNull { it.ticker == ticker.ticker }?.let(viewModel::selectCompany)
                    },
                )
            }
        }

        Text(
            text = "Watchlists sync through your Spring account.",
            color = colors.subtle,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}
