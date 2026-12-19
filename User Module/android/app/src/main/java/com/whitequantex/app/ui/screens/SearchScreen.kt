package com.whitequantex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@Composable
fun GlobalSearchScreen(
    viewModel: WqMainViewModel,
    onBack: () -> Unit,
    onOpenStock: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val explore by viewModel.explore.collectAsStateWithLifecycle()
    val markets by viewModel.markets.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()

    val companies = if (q.isBlank()) {
        emptyList()
    } else {
        (explore.companies + explore.ventures).filter {
            it.ticker.contains(q, ignoreCase = true) ||
                it.shortName.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true) ||
                it.sector.contains(q, ignoreCase = true)
        }
    }
    val quotes = if (q.isBlank()) {
        emptyList()
    } else {
        markets.quotes.filter {
            it.symbol.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true) ||
                it.sector.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Global Search",
            color = colors.fg,
            fontSize = 21.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = "Find any company, venture or listed ticker across the terminal.",
            color = colors.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
        )

        WqSearchBar(
            value = query,
            onValueChange = { query = it },
            placeholder = "Try RELIANCE, Zepto, fintech…",
        )

        if (q.isBlank()) {
            WqCard {
                Text(
                    text = "Start typing to search the Master Index and live market tape.",
                    color = colors.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            WqSectionLabel(text = "Companies & Ventures • ${companies.size}")
            if (companies.isEmpty()) {
                WqEmptyMessage(text = "No company or venture matches \"$q\".")
            } else {
                WqCard {
                    companies.take(12).forEachIndexed { index, company ->
                        SearchCompanyRow(
                            company = company,
                            onClick = {
                                if (company.ticker.isNotBlank()) {
                                    onOpenStock(company.ticker)
                                } else {
                                    viewModel.selectCompany(company)
                                }
                                onBack()
                            },
                        )
                        if (index != companies.take(12).lastIndex) {
                            HorizontalDivider(color = colors.border, thickness = 1.dp)
                        }
                    }
                }
            }

            WqSectionLabel(text = "Listed Tickers • ${quotes.size}")
            if (quotes.isEmpty()) {
                WqEmptyMessage(text = "No listed ticker matches \"$q\".")
            } else {
                WqCard {
                    quotes.take(12).forEachIndexed { index, quote ->
                        SearchQuoteRow(
                            quote = quote,
                            onClick = {
                                onOpenStock(quote.symbol)
                                onBack()
                            },
                        )
                        if (index != quotes.take(12).lastIndex) {
                            HorizontalDivider(color = colors.border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchCompanyRow(
    company: CompanyCardItem,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonogramAvatar(
            colorHex = company.logoColor,
            label = company.ticker.ifBlank { company.shortName },
            size = 38.dp,
            textSize = 10.sp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = company.name.ifBlank { company.shortName },
                color = colors.fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${company.ticker} • ${company.sector}",
                color = colors.muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WqPill(
            text = if (company.isVenture) "VENTURE" else "LISTED",
            tint = if (company.isVenture) colors.info else colors.accent,
        )
    }
}

@Composable
private fun SearchQuoteRow(
    quote: StockQuote,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonogramAvatar(
            colorHex = "#0B4F9C",
            label = quote.symbol,
            size = 38.dp,
            textSize = 10.sp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = quote.symbol,
                color = colors.fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = "${quote.name} • ${quote.exchange}",
                color = colors.muted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatMoney(quote.price, if (quote.currency == "USD") "$" else "₹"),
                color = colors.fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = formatPercent(quote.changePercent, quote.isPositive),
                color = if (quote.isPositive) colors.accent else colors.destructive,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
