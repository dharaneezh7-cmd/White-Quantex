package com.whitequantex.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star as FilledStar
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whitequantex.app.data.model.CompanyCardItem
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.ui.theme.WqTheme

/**
 * One ticker as rendered by the mobile 5-column grid: circular monogram,
 * two-letter ticker and a single emerald/rose metric line.
 */
data class TickerGridItem(
    val id: String,
    val ticker: String,
    val shortName: String,
    val logoColor: String,
    val metric: String,
    val metricPositive: Boolean,
    val secondaryMetric: String? = null,
)

fun CompanyCardItem.toTickerGridItem(
    metric: String = metricLabel.ifBlank { formatPercent(changePercent, isPositive) },
    metricPositive: Boolean = isPositive,
    secondaryMetric: String? = null,
): TickerGridItem = TickerGridItem(
    id = id.ifBlank { ticker },
    ticker = ticker.ifBlank { shortName },
    shortName = shortName.ifBlank { ticker },
    logoColor = logoColor,
    metric = metric,
    metricPositive = metricPositive,
    secondaryMetric = secondaryMetric,
)

@Composable
fun FiveColumnTickerGridCard(
    title: String,
    icon: ImageVector,
    items: List<TickerGridItem>,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    pillText: String? = null,
    pillColor: Color? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    emptyText: String = "No records for this category today.",
    explanationColor: Color? = null,
    explanationLines: List<String>? = null,
    onItemClick: (TickerGridItem) -> Unit = {},
) {
    val colors = WqTheme.colors
    val resolvedIconTint = iconTint ?: colors.accent
    val visible = items.take(5)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(resolvedIconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = resolvedIconTint,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                color = colors.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when {
                pillText != null -> WqPill(text = pillText, tint = pillColor ?: colors.accent)
                actionText != null -> Text(
                    text = actionText,
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = onActionClick != null) { onActionClick?.invoke() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (visible.isEmpty()) {
            WqEmptyMessage(text = emptyText)
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                visible.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onItemClick(item) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .border(2.dp, colors.border, CircleShape)
                                .padding(2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            MonogramAvatar(
                                colorHex = item.logoColor,
                                label = item.ticker,
                                size = 42.dp,
                                textSize = 12.sp,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.shortName,
                            color = colors.fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.metric,
                            color = if (item.metricPositive) colors.accent else colors.destructive,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!item.secondaryMetric.isNullOrBlank()) {
                            Text(
                                text = item.secondaryMetric,
                                color = if (item.metricPositive) colors.accent.copy(alpha = 0.85f) else colors.destructive.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                repeat(5 - visible.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        if (!explanationLines.isNullOrEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            CategoryExplanationBox(
                accent = explanationColor ?: resolvedIconTint,
                lines = explanationLines,
            )
        }
    }
}

@Composable
fun CategoryExplanationBox(
    accent: Color,
    lines: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.border, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "About Category",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "Hide" else "What does this mean?",
                color = colors.subtle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(modifier = Modifier.width(3.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.subtle,
                modifier = Modifier.size(14.dp),
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.elevated)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = "CATEGORY DEFINITION & METHODOLOGY",
                    color = colors.muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                )
                lines.forEach { line ->
                    Row(verticalAlignment = Alignment.Top) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = line,
                            color = colors.muted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MoreMarketMoversBar(
    showAll: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.elevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Layers,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (showAll) "All Market Movers (6 Categories)" else "More Market Movers",
                    color = colors.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (showAll) {
                        "Showing Most & Least Invested, Top Gainers & Losers, Most Active, and 52W Highs"
                    } else {
                        "View Todays Least Invested, Top Losers, Most Active, and 52W Highs"
                    },
                    color = colors.muted,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.fg)
                .clickable(onClick = onToggle)
                .padding(vertical = 10.dp, horizontal = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (showAll) "Show Less" else "View All Categories",
                color = colors.bg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            if (!showAll) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.accent.copy(alpha = 0.22f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "+4",
                        color = colors.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (showAll) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.bg,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun DemoModeBanner(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.warning.copy(alpha = 0.12f))
            .border(1.dp, colors.warning.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = colors.warning,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Offline Demo Mode",
                color = colors.warning,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Backend unreachable — showing verified White Quantex demo data.",
                color = colors.muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(26.dp)) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Dismiss demo banner",
                tint = colors.muted,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun ExplainerBanner(
    isVentures: Boolean,
    activeRoundsCount: Int = 18,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    var isOpen by rememberSaveable { mutableStateOf(false) }

    if (!isOpen) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.elevated)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isVentures) Icons.Outlined.RocketLaunch else Icons.Outlined.Info,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isVentures) "About White Quantex Ventures" else "About Explore",
                    color = colors.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(6.dp))
                WqPill(
                    text = if (isVentures) "Direct Venture Capital" else "Direct Private Capital",
                    tint = colors.accent,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.fg)
                    .clickable { isOpen = true }
                    .padding(vertical = 8.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "About the Page",
                    color = colors.bg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.accent)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "OPEN",
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.bg,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.accentSubtle)
                .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WqPill(
                    text = if (isVentures) "Direct Venture Investment" else "Direct Corporate Investment",
                    tint = colors.accent,
                )
                Spacer(modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { isOpen = false }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Close",
                        color = colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = "Close",
                        tint = colors.muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Text(
                text = if (isVentures) {
                    "Direct venture allocation into vetted startups raising growth rounds ($activeRoundsCount active) — not public stock trading."
                } else {
                    "Direct private investment into verified operating companies raising capital ($activeRoundsCount active) — not public stock trading."
                },
                color = colors.fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 17.sp,
            )
            Text(
                text = "Tap any circular ticker in the 5-column grids below to open its institutional dossier, valuation, and allocation sheet.",
                color = colors.muted,
                fontSize = 11.sp,
                lineHeight = 16.sp,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyDetailBottomSheet(
    company: CompanyCardItem,
    isWatchlisted: Boolean,
    onToggleWatchlist: () -> Unit,
    onTrade: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = WqTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramAvatar(
                    colorHex = company.logoColor,
                    label = company.ticker.ifBlank { company.shortName },
                    size = 52.dp,
                    textSize = 14.sp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = company.name.ifBlank { company.shortName },
                        color = colors.fg,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${company.ticker} • ${company.sector.ifBlank { "Private Markets" }}",
                        color = colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                IconButton(onClick = onToggleWatchlist) {
                    Icon(
                        imageVector = if (isWatchlisted) Icons.Filled.FilledStar else Icons.Outlined.Star,
                        contentDescription = if (isWatchlisted) "Remove from watchlist" else "Add to watchlist",
                        tint = if (isWatchlisted) colors.warning else colors.muted,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WqInfoTile(
                    label = "VALUATION",
                    value = company.valuation.ifBlank { "—" },
                    modifier = Modifier.weight(1f),
                )
                WqInfoTile(
                    label = "CHANGE",
                    value = formatPercent(company.changePercent, company.isPositive),
                    valueColor = if (company.isPositive) colors.accent else colors.destructive,
                    modifier = Modifier.weight(1f),
                )
                WqInfoTile(
                    label = "TIER",
                    value = company.tier.ifBlank { "—" },
                    modifier = Modifier.weight(1f),
                )
            }

            if (company.founderName.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Founder",
                        color = colors.subtle,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = company.founderName,
                        color = colors.fg,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (company.description.isNotBlank()) {
                Text(
                    text = company.description,
                    color = colors.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onToggleWatchlist,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isWatchlisted) colors.warning.copy(alpha = 0.6f) else colors.borderStrong,
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isWatchlisted) colors.warning else colors.fg,
                    ),
                ) {
                    Icon(
                        imageVector = if (isWatchlisted) Icons.Filled.FilledStar else Icons.Outlined.Star,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isWatchlisted) "Watchlisted" else "Watchlist",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Button(
                    onClick = onTrade,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TrendingUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (company.isVenture) "Quick Invest" else "Trade Now",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Text(
                text = "Orders route directly to the live Spring trading engine.",
                color = colors.subtle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeOrderBottomSheet(
    symbol: String,
    name: String,
    logoColor: String,
    price: Double,
    initialSide: OrderSide = OrderSide.BUY,
    isVenture: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (OrderSide, Int) -> Unit,
) {
    val colors = WqTheme.colors
    var side by rememberSaveable { mutableStateOf(initialSide) }
    var quantity by rememberSaveable { mutableStateOf(1) }

    val isBuy = side == OrderSide.BUY
    val estimatedTotal = price * quantity

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        contentColor = colors.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramAvatar(
                    colorHex = logoColor,
                    label = symbol,
                    size = 46.dp,
                    textSize = 12.sp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = symbol.uppercase(),
                        color = colors.fg,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = name.ifBlank { symbol },
                        color = colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (price > 0.0) formatMoney(price) else "—",
                        color = colors.fg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "per unit",
                        color = colors.subtle,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            WqSegmentedTabs(
                options = listOf("BUY", "SELL"),
                selectedIndex = if (isBuy) 0 else 1,
                onSelect = { index -> side = if (index == 0) OrderSide.BUY else OrderSide.SELL },
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.elevated)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Quantity",
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { if (quantity > 1) quantity -= 1 },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Remove,
                                contentDescription = "Decrease quantity",
                                tint = colors.fg,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = quantity.toString(),
                            color = colors.fg,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(colors.surface)
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { quantity += 1 },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "Increase quantity",
                                tint = colors.fg,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 5, 10, 25, 50).forEach { preset ->
                        WqFilterChip(
                            text = preset.toString(),
                            selected = quantity == preset,
                            onClick = { quantity = preset },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Estimated total",
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = if (price > 0.0) formatMoney(estimatedTotal) else "Awaiting quote",
                        color = if (isBuy) colors.accent else colors.destructive,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                WqPill(text = "MARKET ORDER", tint = colors.info)
                WqPill(
                    text = if (isVenture) "PRIVATE VENTURE" else "LISTED EQUITY",
                    tint = colors.muted,
                )
            }

            Button(
                onClick = { onConfirm(side, quantity) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isBuy) colors.accent else colors.destructive,
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    text = "Confirm ${if (isBuy) "Buy" else "Sell"} Order",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Text(
                text = if (price > 0.0) {
                    "Market orders fill at the last traded price via the live Spring backend."
                } else {
                    "No live quote is available for this instrument yet."
                },
                color = colors.subtle,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
