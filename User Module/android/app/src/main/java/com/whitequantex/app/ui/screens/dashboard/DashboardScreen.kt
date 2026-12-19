package com.whitequantex.app.ui.screens.dashboard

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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Wallet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.DashboardKpiSummary
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.ui.components.HoldingsSkeleton
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.components.formatPercent
import com.whitequantex.app.ui.components.formatQuantity
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: WqMainViewModel,
    onNavigateHoldings: () -> Unit,
    onNavigateStockDetail: (String) -> Unit,
    onNavigateKyc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val session by viewModel.session.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val holdings by viewModel.holdings.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    val scrollState = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }

    LaunchedEffect(Unit) {
        viewModel.loadUserProfile()
    }

    if (holdings.isLoading && holdings.holdings.isEmpty() && !isRefreshing) {
        HoldingsSkeleton(modifier = modifier)
        return
    }

    val positions = holdings.holdings
    val cashBalance = holdings.summary.cashBalance
    val kpi = remember(positions, cashBalance) {
        DashboardKpiSummary.calculate(positions, cashBalance)
    }

    val effectiveName = profile?.effectiveDisplayName ?: session?.displayName ?: "Investor"
    val effectiveEmail = profile?.email ?: session?.email ?: "investor@whitequantex.com"
    val verificationLevel = profile?.effectiveVerificationLevel ?: session?.verificationLevel ?: "NONE"
    val kycStatus = profile?.effectiveKycStatus ?: "NOT_STARTED"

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
                .padding(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── HEADER ROW ────────────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Portfolio & Dashboard",
                            color = colors.fg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                        )
                        if (verificationLevel != "NONE") {
                            Spacer(modifier = Modifier.width(6.dp))
                            VerificationBadge(level = verificationLevel)
                        }
                    }
                    Text(
                        text = "Investor Session: $effectiveName ($effectiveEmail)",
                        color = colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Button(
                    onClick = onNavigateHoldings,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                ) {
                    Text("Explore Holdings", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // ── CONDITIONAL KYC ACTION BANNER ─────────────────────────────────────
            if (kycStatus != "APPROVED") {
                KycActionBanner(
                    status = kycStatus,
                    onNavigateKyc = onNavigateKyc,
                )
            }

            // ── 2x2 FINANCIAL OVERVIEW KPI GRID ───────────────────────────────────
            FinancialKpiGrid(kpi = kpi, activePositionsCount = positions.size)

            // ── ACTIVE POSITIONS LIST ──────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                WqSectionLabel(text = "Active Positions (${positions.size})")
                if (positions.isNotEmpty()) {
                    Text(
                        text = "Tap symbol for live chart",
                        color = colors.subtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (positions.isEmpty()) {
                WqEmptyMessage(text = "No active portfolio positions found. Buy instruments from Explore or Stock Screener to populate your ledger.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    positions.forEach { holding ->
                        PositionCardItem(
                            holding = holding,
                            onClick = { onNavigateStockDetail(holding.symbol) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KycActionBanner(
    status: String,
    onNavigateKyc: () -> Unit,
) {
    val colors = WqTheme.colors
    val (statusLabel, buttonLabel) = when (status) {
        "UNDER_REVIEW" -> Pair("UNDER REVIEW", "View KYC Tracker")
        "ACTION_REQUIRED" -> Pair("ACTION REQUIRED", "Resolve Action Required")
        else -> Pair("NOT STARTED", "Start KYC Verification")
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFD97706).copy(alpha = 0.1f))
            .border(1.dp, Color(0xFFD97706).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFD97706).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = "KYC Alert",
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Individual KYC Verification Required",
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Status: ", color = colors.muted, fontSize = 10.sp)
                        WqPill(text = statusLabel, tint = Color(0xFFD97706))
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedButton(
                onClick = onNavigateKyc,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706)),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Color(0xFFD97706),
                ),
            ) {
                Text(buttonLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FinancialKpiGrid(
    kpi: DashboardKpiSummary,
    activePositionsCount: Int,
) {
    val colors = WqTheme.colors
    val positive = kpi.unrealizedGain >= 0

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Row 1: Total Invested & Portfolio Market Value
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiMetricCard(
                label = "TOTAL INVESTED",
                value = formatMoney(kpi.totalInvested),
                subtext = "$activePositionsCount Active Positions",
                subtextColor = colors.accent,
                icon = Icons.Outlined.ShowChart,
                modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
                label = "PORTFOLIO VALUE",
                value = formatMoney(kpi.portfolioValue),
                subtext = "${formatPercent(kpi.totalReturnPercent, positive)} Total Return",
                subtextColor = if (positive) colors.accent else colors.destructive,
                icon = Icons.Outlined.TrendingUp,
                modifier = Modifier.weight(1f),
            )
        }

        // Row 2: Unrealized Gain & Cash Balance
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiMetricCard(
                label = "UNREALIZED GAIN / LOSS",
                value = formatMoney(kpi.unrealizedGain),
                subtext = "PostgreSQL Verified Ledger",
                subtextColor = if (positive) Color(0xFF059669) else Color(0xFFDC2626),
                icon = Icons.Outlined.AccountBalanceWallet,
                modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
                label = "AVAILABLE CASH",
                value = formatMoney(kpi.cashBalance),
                subtext = "Trading Wallet Balance",
                subtextColor = colors.muted,
                icon = Icons.Outlined.Wallet,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun KpiMetricCard(
    label: String,
    value: String,
    subtext: String,
    subtextColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    color = colors.subtle,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp),
                )
            }

            Text(
                text = value,
                color = colors.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = subtext,
                color = subtextColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PositionCardItem(
    holding: HoldingItem,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    val positive = holding.pnl >= 0

    WqCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonogramAvatar(
                colorHex = holding.logoColor,
                label = holding.symbol,
                size = 40.dp,
                textSize = 11.sp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holding.symbol,
                    color = colors.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "${holding.quantity} Units · Avg ${formatMoney(holding.avgPrice)}",
                    color = colors.muted,
                    fontSize = 10.sp,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatMoney(holding.currentValue),
                    color = colors.fg,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "${if (positive) "+" else ""}${formatMoney(holding.pnl)} (${formatPercent(holding.pnlPercent, positive)})",
                    color = if (positive) Color(0xFF059669) else Color(0xFFDC2626),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
