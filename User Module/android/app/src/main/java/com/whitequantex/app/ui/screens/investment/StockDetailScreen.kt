package com.whitequantex.app.ui.screens.investment

import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star as FilledStar
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.OrderBookLevel
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.StockHistoryPoint
import com.whitequantex.app.data.model.StockQuote
import com.whitequantex.app.ui.components.formatMoney
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val benchmarkIndices = listOf(
    BenchmarkIndex("NIFTY 50", "24,142.80", 0.65),
    BenchmarkIndex("SENSEX", "79,402.10", 0.58),
    BenchmarkIndex("NIFTY BANK", "51,820.40", -0.12),
    BenchmarkIndex("NIFTY IT", "42,150.30", 1.45),
)

private val timeframes = listOf("1D", "1W", "1M", "1Y", "5Y")

@Composable
fun StockDetailScreen(
    symbol: String,
    viewModel: WqMainViewModel,
    onBackToMarkets: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors

    LaunchedEffect(symbol) {
        viewModel.loadStockDetail(symbol)
    }

    val state by viewModel.stockDetail.collectAsStateWithLifecycle()
    val watchlist by viewModel.watchlist.collectAsStateWithLifecycle()

    val isWatchlisted = remember(watchlist, state.symbol) {
        watchlist.any { it.equals(state.symbol, ignoreCase = true) }
    }

    if (state.isLoading) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.bg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = Color(0xFF00D09C))
                Text(
                    text = "Loading ${symbol.uppercase()} live telemetry...",
                    color = colors.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        return
    }

    val quote = state.quote
    if (quote == null || state.error != null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = state.error ?: "Unable to load stock quote.",
                    color = Color(0xFFF43F5E),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Button(
                    onClick = { viewModel.loadStockDetail(symbol) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D09C)),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Retry",
                        tint = Color.Black,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Retry Connection", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 40.dp), // space for sticky trade bar
        ) {
            // 1. Top Market Indices Strip
            TopMarketIndicesStrip(indices = benchmarkIndices)

            // 2. Navigation & Cash Header Row
            NavigationCashHeaderRow(
                symbol = quote.symbol.ifBlank { symbol },
                cashBalance = state.cashBalance,
                onBack = onBackToMarkets,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 3. Main Stock Chart Card
                MainStockChartCard(
                    quote = quote,
                    state = state,
                    isWatchlisted = isWatchlisted,
                    onToggleWatchlist = { viewModel.toggleWatchlist(quote.symbol) },
                    onSelectTimeframe = { viewModel.selectTimeframe(it) },
                )

                // 4. 52-Week Range Bar
                FiftyTwoWeekRangeBar(quote = quote)

                // 5. Order Book & Market Strength Cards
                OrderBookAndStrengthSection(
                    orderBook = state.orderBook,
                    quote = quote,
                    marketStrength = state.marketStrength,
                )

                // 6. Trading Information & Market Stats (2-Column x 3-Row Grid)
                TradingStatsSection(quote = quote)

                // 7. Financial Fundamentals & Valuation Multiples Card
                FinancialFundamentalsCard(quote = quote)

                // 8. Company & Industry Profile Card
                CompanyProfileCard(quote = quote)
            }
        }

        // 5. Sticky Bottom Trade Bar
        StickyBottomTradeBar(
            quote = quote,
            onBuy = {
                viewModel.requestTrade(
                    symbol = quote.symbol,
                    name = quote.name,
                    logoColor = "#00D09C",
                    price = quote.price,
                    side = OrderSide.BUY,
                )
            },
            onSell = {
                viewModel.requestTrade(
                    symbol = quote.symbol,
                    name = quote.name,
                    logoColor = "#F43F5E",
                    price = quote.price,
                    side = OrderSide.SELL,
                )
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 1. Top Market Indices Strip (Horizontally Scrollable)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun TopMarketIndicesStrip(indices: List<BenchmarkIndex>) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF09090B))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        indices.forEach { index ->
            val isPos = index.changePct >= 0.0
            val pillColor = if (isPos) Color(0xFF00D09C) else Color(0xFFF43F5E)
            val arrow = if (isPos) "▲" else "▼"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = index.name,
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = index.value,
                    color = colors.fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(pillColor.copy(alpha = 0.15f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "$arrow ${String.format(Locale.US, "%.2f", abs(index.changePct))}%",
                        color = pillColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 2. Navigation & Cash Header Row
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun NavigationCashHeaderRow(
    symbol: String,
    cashBalance: Double,
    onBack: () -> Unit,
) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Pill button "← Back to Markets"
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF09090B))
                .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(999.dp))
                .clickable { onBack() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.fg,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "Back to Markets",
                    color = colors.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Right: Cash balance pill + muted breadcrumb
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF00D09C).copy(alpha = 0.12f))
                    .border(1.dp, Color(0xFF00D09C).copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "🔒 Cash: ${formatMoney(cashBalance)}",
                    color = Color(0xFF00D09C),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = "Markets / $symbol",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 3. Main Stock Chart Card
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun MainStockChartCard(
    quote: StockQuote,
    state: com.whitequantex.app.ui.viewmodel.StockDetailUiState,
    isWatchlisted: Boolean,
    onToggleWatchlist: () -> Unit,
    onSelectTimeframe: (String) -> Unit,
) {
    val colors = WqTheme.colors

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF09090B))
            .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Header Row: Symbol, Badges, Watchlist Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = quote.symbol,
                            color = colors.fg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                        )

                        // Exchange Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF1E1E2D))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = quote.exchange.ifBlank { "NSE" },
                                color = colors.muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // Provider Badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF00D09C).copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "${quote.provider.ifBlank { "Yahoo Finance" }} Live",
                                color = Color(0xFF00D09C),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        // Sentiment Badge
                        val isBullish = state.marketStrength.isBullish
                        val sentimentTint = if (isBullish) Color(0xFF00D09C) else Color(0xFFF43F5E)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(sentimentTint.copy(alpha = 0.15f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = if (isBullish) "Bullish" else "Bearish",
                                color = sentimentTint,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Text(
                        text = quote.name.ifBlank { quote.displaySymbol.ifBlank { quote.symbol } },
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                    )
                }

                // Watchlist pill button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isWatchlisted) Color(0xFF00D09C).copy(alpha = 0.15f) else Color(0xFF1E1E2D))
                        .border(
                            1.dp,
                            if (isWatchlisted) Color(0xFF00D09C).copy(alpha = 0.4f) else Color(0xFF1E1E2D),
                            RoundedCornerShape(999.dp),
                        )
                        .clickable { onToggleWatchlist() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isWatchlisted) Icons.Filled.FilledStar else Icons.Outlined.Star,
                            contentDescription = "Watchlist",
                            tint = if (isWatchlisted) Color(0xFF00D09C) else colors.muted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isWatchlisted) "★ Watching" else "★ Watchlist",
                            color = if (isWatchlisted) Color(0xFF00D09C) else colors.fg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            // Price & Timeframe Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Price + Delta Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = formatMoney(quote.price, if (quote.currency == "USD") "$" else "₹"),
                        color = colors.fg,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                    )

                    val isPos = state.timeframeDelta.isPositive
                    val pillBg = if (isPos) Color(0xFF00D09C) else Color(0xFFF43F5E)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(pillBg.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = state.timeframeDelta.formattedPillText,
                            color = pillBg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Timeframe Segmented Selector
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1E1E2D))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    timeframes.forEach { tf ->
                        val selected = state.selectedTimeframe == tf
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) Color.White else Color.Transparent)
                                .clickable { onSelectTimeframe(tf) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = tf,
                                color = if (selected) Color.Black else colors.muted,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Interactive Area Chart Canvas
            InteractiveAreaChartCanvas(
                historyPoints = state.historyPoints,
                chartBounds = state.chartBounds,
                isPositive = state.timeframeDelta.isPositive,
                isChartLoading = state.isChartLoading,
                currencySymbol = if (quote.currency == "USD") "$" else "₹",
            )

            HorizontalDivider(color = Color(0xFF1E1E2D), thickness = 1.dp)

            // OHLCV Footer Strip
            OHLCVFooterStrip(quote = quote)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Interactive Canvas Area Chart
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun InteractiveAreaChartCanvas(
    historyPoints: List<StockHistoryPoint>,
    chartBounds: com.whitequantex.app.data.model.StockDetailMath.ChartBounds,
    isPositive: Boolean,
    isChartLoading: Boolean,
    currencySymbol: String,
) {
    val colors = WqTheme.colors
    val chartColor = if (isPositive) Color(0xFF00D09C) else Color(0xFFF43F5E)
    var scrubIndex by remember { mutableStateOf<Int?>(null) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
    ) {
        if (historyPoints.isEmpty() || isChartLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = chartColor, strokeWidth = 2.dp)
            }
            return
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(historyPoints) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val idx = (offset.x / size.width * (historyPoints.size - 1))
                                .toInt()
                                .coerceIn(0, historyPoints.size - 1)
                            scrubIndex = idx
                        },
                        onDragEnd = { scrubIndex = null },
                        onDragCancel = { scrubIndex = null },
                        onDrag = { change, _ ->
                            val idx = (change.position.x / size.width * (historyPoints.size - 1))
                                .toInt()
                                .coerceIn(0, historyPoints.size - 1)
                            scrubIndex = idx
                        },
                    )
                }
                .pointerInput(historyPoints) {
                    detectTapGestures(
                        onPress = { offset ->
                            val idx = (offset.x / size.width * (historyPoints.size - 1))
                                .toInt()
                                .coerceIn(0, historyPoints.size - 1)
                            scrubIndex = idx
                            tryAwaitRelease()
                            scrubIndex = null
                        },
                    )
                }
                .drawWithCache {
                    val width = size.width
                    val height = size.height
                    val minP = chartBounds.paddedMin
                    val maxP = chartBounds.paddedMax
                    val rangeP = if (maxP - minP == 0.0) 1.0 else maxP - minP

                    fun x(i: Int): Float = (i.toFloat() / (historyPoints.size - 1).coerceAtLeast(1)) * width
                    fun y(price: Double): Float = height - (((price - minP) / rangeP).toFloat() * height)

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    val gridLevels = listOf(
                        chartBounds.topGridLabel,
                        chartBounds.midGridLabel,
                        chartBounds.bottomGridLabel,
                    )

                    val paint = Paint().apply {
                        color = colors.muted.copy(alpha = 0.4f).toArgb()
                        textSize = 10.dp.toPx()
                        textAlign = Paint.Align.RIGHT
                        isAntiAlias = true
                    }

                    val areaPath = Path()
                    val linePath = Path()

                    if (historyPoints.isNotEmpty()) {
                        areaPath.moveTo(0f, height)
                        areaPath.lineTo(0f, y(historyPoints.first().price))
                        linePath.moveTo(0f, y(historyPoints.first().price))

                        for (i in 1 until historyPoints.size) {
                            val px = x(i)
                            val py = y(historyPoints[i].price)
                            val prevPx = x(i - 1)
                            val prevPy = y(historyPoints[i - 1].price)

                            val controlX1 = (prevPx + px) / 2f
                            val controlY1 = prevPy
                            val controlX2 = (prevPx + px) / 2f
                            val controlY2 = py

                            areaPath.cubicTo(controlX1, controlY1, controlX2, controlY2, px, py)
                            linePath.cubicTo(controlX1, controlY1, controlX2, controlY2, px, py)
                        }

                        areaPath.lineTo(width, height)
                        areaPath.close()
                    }

                    val gradientBrush = Brush.verticalGradient(
                        colors = listOf(chartColor.copy(alpha = 0.25f), chartColor.copy(alpha = 0.0f)),
                        startY = 0f,
                        endY = height,
                    )

                    onDrawBehind {
                        gridLevels.forEach { priceVal ->
                            val yPos = y(priceVal)
                            drawLine(
                                color = Color(0xFF1E1E2D),
                                start = Offset(0f, yPos),
                                end = Offset(width, yPos),
                                pathEffect = dashEffect,
                                strokeWidth = 1f,
                            )
                            val labelText = String.format(Locale.US, "$currencySymbol%.2f", priceVal)
                            drawContext.canvas.nativeCanvas.drawText(
                                labelText,
                                width - 8f,
                                (yPos - 4f).coerceAtLeast(14f),
                                paint,
                            )
                        }

                        if (historyPoints.isNotEmpty()) {
                            drawPath(
                                path = areaPath,
                                brush = gradientBrush,
                            )
                            drawPath(
                                path = linePath,
                                color = chartColor,
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }
                    }
                },
        ) {
            val width = size.width
            val height = size.height
            val minP = chartBounds.paddedMin
            val maxP = chartBounds.paddedMax
            val rangeP = if (maxP - minP == 0.0) 1.0 else maxP - minP

            fun x(i: Int): Float = (i.toFloat() / (historyPoints.size - 1).coerceAtLeast(1)) * width
            fun y(price: Double): Float = height - (((price - minP) / rangeP).toFloat() * height)

            scrubIndex?.let { idx ->
                val activePoint = historyPoints[idx]
                val sx = x(idx)
                val sy = y(activePoint.price)

                drawLine(
                    color = Color.White.copy(alpha = 0.6f),
                    start = Offset(sx, 0f),
                    end = Offset(sx, height),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                    strokeWidth = 1.5f,
                )

                drawCircle(
                    color = chartColor.copy(alpha = 0.35f),
                    radius = 8.dp.toPx(),
                    center = Offset(sx, sy),
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = Offset(sx, sy),
                )
                drawCircle(
                    color = chartColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(sx, sy),
                )
            }
        }

        // Floating scrub tooltip composable overlay
        scrubIndex?.let { idx ->
            val point = historyPoints[idx]
            val dateStr = remember(point.timestamp) {
                if (point.timestamp > 0) {
                    SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(Date(point.timestamp))
                } else {
                    "Live Telemetry"
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E1E2D))
                    .border(1.dp, chartColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatMoney(point.price, currencySymbol),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = dateStr,
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// OHLCV Footer Strip
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun OHLCVFooterStrip(quote: StockQuote) {
    val colors = WqTheme.colors
    val currency = if (quote.currency == "USD") "$" else "₹"
    val openVal = if (quote.open > 0.0) quote.open else quote.price * 0.995
    val lowVal = if (quote.low > 0.0) quote.low else quote.price * 0.990
    val highVal = if (quote.high > 0.0) quote.high else quote.price * 1.010
    val volVal = if (quote.volume > 0) quote.volume else 1845210L

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OHLCVItem("Open", formatMoney(openVal, currency))
        OHLCVItem("Day Low", formatMoney(lowVal, currency))
        OHLCVItem("Day High", formatMoney(highVal, currency))
        OHLCVItem("Vol", String.format(Locale.US, "%,d", volVal))
        Column {
            Text(text = "Series", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            Text(
                text = quote.provider.ifBlank { "Yahoo Finance" },
                color = colors.fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun OHLCVItem(label: String, value: String) {
    val colors = WqTheme.colors
    Column {
        Text(text = label, color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = colors.fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4. Order Book & Market Strength Cards
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun OrderBookAndStrengthSection(
    orderBook: com.whitequantex.app.data.model.OrderBookData,
    quote: StockQuote,
    marketStrength: com.whitequantex.app.data.model.StockDetailMath.MarketStrength,
) {
    val colors = WqTheme.colors
    val currency = if (quote.currency == "USD") "$" else "₹"

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Order Book Spread Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF09090B))
                .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ORDER BOOK SPREAD",
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                    Text(
                        text = orderBook.statusText,
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                HorizontalDivider(color = Color(0xFF1E1E2D), thickness = 1.dp)

                // Table Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("BID QTY", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("BID PRICE", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("ASK PRICE", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("ASK QTY", color = colors.muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }

                val maxQty = (orderBook.levels.flatMap { listOf(it.bidQty, it.askQty) }.maxOrNull() ?: 5000).coerceAtLeast(1)

                orderBook.levels.take(5).forEach { level ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Bid Qty with green depth bar
                        Box(modifier = Modifier.weight(1f)) {
                            val ratio = (level.bidQty.toFloat() / maxQty).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFF00D09C).copy(alpha = 0.15f)),
                            )
                            Text(
                                text = String.format(Locale.US, "%,d", level.bidQty),
                                color = colors.fg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 2.dp, top = 1.dp),
                            )
                        }

                        // Bid Price (Green)
                        Text(
                            text = formatMoney(level.bidPrice, currency),
                            color = Color(0xFF00D09C),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )

                        // Ask Price (Red)
                        Text(
                            text = formatMoney(level.askPrice, currency),
                            color = Color(0xFFF43F5E),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )

                        // Ask Qty with red depth bar
                        Box(modifier = Modifier.weight(1f)) {
                            val ratio = (level.askQty.toFloat() / maxQty).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFFF43F5E).copy(alpha = 0.15f)),
                            )
                            Text(
                                text = String.format(Locale.US, "%,d", level.askQty),
                                color = colors.fg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 2.dp, top = 1.dp),
                            )
                        }
                    }
                }
            }
        }

        // Buyers vs Sellers Strength Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF09090B))
                .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "BUYERS VS SELLERS STRENGTH",
                        color = colors.fg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )

                    val tint = if (marketStrength.isBullish) Color(0xFF00D09C) else Color(0xFFF43F5E)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(tint.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = marketStrength.dominanceLabel,
                            color = tint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                // Split Horizontal Progress Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF1E1E2D)),
                ) {
                    Box(
                        modifier = Modifier
                            .weight((marketStrength.buyerPercent.toFloat()).coerceAtLeast(1f))
                            .fillMaxSize()
                            .background(Color(0xFF00D09C)),
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .weight((marketStrength.sellerPercent.toFloat()).coerceAtLeast(1f))
                            .fillMaxSize()
                            .background(Color(0xFFF43F5E)),
                    )
                }

                // Labels below bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Buyers: ${marketStrength.buyerPercent}%",
                        color = Color(0xFF00D09C),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Sellers: ${marketStrength.sellerPercent}%",
                        color = Color(0xFFF43F5E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 5. 52-Week Range Bar
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun FiftyTwoWeekRangeBar(quote: StockQuote) {
    val colors = WqTheme.colors
    val currencySymbol = if (quote.currency == "USD") "$" else "₹"
    val low52w = if (quote.high52w > 0 && quote.low52w > 0) quote.low52w else if (quote.low > 0) quote.low * 0.85 else quote.price * 0.75
    val high52w = if (quote.high52w > 0 && quote.low52w > 0) quote.high52w else if (quote.high > 0) quote.high * 1.15 else quote.price * 1.25
    val span52 = (high52w - low52w).coerceAtLeast(0.01)
    val fraction52 = ((quote.price - low52w) / span52).coerceIn(0.0, 1.0)
    val percent52 = (fraction52 * 100).toInt()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF09090B))
            .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "52-WEEK RANGE GAUGE",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = "Position: $percent52%",
                    color = Color(0xFF00D09C),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Track bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xFF1E1E2D)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction52.toFloat())
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xFF00D09C)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "52W L: ${formatMoney(low52w, currencySymbol)}",
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "Current: ${formatMoney(quote.price, currencySymbol)}",
                    color = colors.fg,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "52W H: ${formatMoney(high52w, currencySymbol)}",
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 6. Trading Information & Market Stats (2-Column x 3-Row Grid)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun TradingStatsSection(quote: StockQuote) {
    val colors = WqTheme.colors
    val currencySymbol = if (quote.currency == "USD") "$" else "₹"

    val prevCloseStr = if (quote.previousClose > 0) formatMoney(quote.previousClose, currencySymbol) else "—"
    val openStr = if (quote.open > 0) formatMoney(quote.open, currencySymbol) else "—"
    val highStr = if (quote.high > 0) formatMoney(quote.high, currencySymbol) else "—"
    val lowStr = if (quote.low > 0) formatMoney(quote.low, currencySymbol) else "—"
    val volStr = if (quote.volume > 0) String.format(Locale.US, "%,d", quote.volume) else "—"
    val capStr = quote.marketCap?.takeIf { it.isNotBlank() } ?: "—"

    val stats = listOf(
        "Previous Close" to prevCloseStr,
        "Day Open" to openStr,
        "Day High" to highStr,
        "Day Low" to lowStr,
        "24h Volume" to volStr,
        "Market Cap" to capStr,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "TRADING INFORMATION & MARKET STATS",
            color = colors.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )

        val chunks = stats.chunked(2)
        chunks.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { (label, value) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = label,
                                color = colors.muted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = value,
                                color = colors.fg,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                    }
                }
                if (rowItems.size < 2) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 7. Financial Fundamentals & Valuation Multiples Card
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun FinancialFundamentalsCard(quote: StockQuote) {
    val colors = WqTheme.colors
    val currencySymbol = if (quote.currency == "USD") "$" else "₹"

    val high52Str = if (quote.high52w > 0) formatMoney(quote.high52w, currencySymbol) else "—"
    val low52Str = if (quote.low52w > 0) formatMoney(quote.low52w, currencySymbol) else "—"
    val avgVolStr = if (quote.avgVolume > 0) String.format(Locale.US, "%,d", quote.avgVolume) else "—"

    val items = listOf(
        "P/E Ratio (TTM)" to (quote.peRatio?.takeIf { it.isNotBlank() } ?: "—"),
        "EPS (TTM)" to (quote.eps?.takeIf { it.isNotBlank() } ?: "—"),
        "Dividend Policy / Yield" to (quote.dividendYield?.takeIf { it.isNotBlank() } ?: "—"),
        "Beta (Volatility)" to (quote.beta?.takeIf { it.isNotBlank() } ?: "—"),
        "52W High" to high52Str,
        "52W Low" to low52Str,
        "Avg Volume" to avgVolStr,
        "Sector / Industry" to (quote.sector.takeIf { it.isNotBlank() } ?: "—"),
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF09090B))
            .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Analytics,
                    contentDescription = null,
                    tint = Color(0xFF00D09C),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "FINANCIAL FUNDAMENTALS & VALUATION MULTIPLES",
                    color = colors.fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
            }

            HorizontalDivider(color = Color(0xFF1E1E2D), thickness = 1.dp)

            val chunks = items.chunked(2)
            chunks.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowItems.forEach { (label, value) ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = label,
                                color = colors.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                            )
                            Text(
                                text = value,
                                color = colors.fg,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    if (rowItems.size < 2) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 8. Company & Industry Profile Card
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun CompanyProfileCard(quote: StockQuote) {
    val colors = WqTheme.colors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var copiedCIK by remember { mutableStateOf(false) }

    val descriptionText = quote.companyDescription?.takeIf { it.isNotBlank() }
        ?: "${quote.name.ifBlank { quote.symbol }} is a registered enterprise issuer trading under ticker ${quote.symbol} on the White Quantex Private Institutional Exchange. The company operates within the ${quote.sector.ifBlank { "Technology" }} sector."

    val legalEntityStr = quote.legalEntity?.takeIf { it.isNotBlank() } ?: "—"
    val cikStr = quote.cik?.takeIf { it.isNotBlank() } ?: "—"
    val ceoStr = quote.ceo?.takeIf { it.isNotBlank() } ?: "—"
    val hqStr = quote.headquarters?.takeIf { it.isNotBlank() } ?: "—"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF09090B))
            .border(1.dp, Color(0xFF1E1E2D), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Business,
                    contentDescription = null,
                    tint = Color(0xFF00D09C),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "COMPANY & INDUSTRY PROFILE",
                    color = colors.fg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                )
            }

            HorizontalDivider(color = Color(0xFF1E1E2D), thickness = 1.dp)

            Text(
                text = descriptionText,
                color = colors.fg,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
            )

            HorizontalDivider(color = Color(0xFF1E1E2D), thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = "Legal Entity", color = colors.muted, fontSize = 11.sp)
                    Text(text = legalEntityStr, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = "SEC CIK Number", color = colors.muted, fontSize = 11.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(text = cikStr, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        if (cikStr != "—") {
                            Icon(
                                imageVector = if (copiedCIK) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = "Copy CIK",
                                tint = if (copiedCIK) Color(0xFF00D09C) else colors.muted,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(cikStr))
                                        copiedCIK = true
                                        Toast.makeText(context, "CIK copied to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = "Chief Executive Officer", color = colors.muted, fontSize = 11.sp)
                    Text(text = ceoStr, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(text = "Headquarters", color = colors.muted, fontSize = 11.sp)
                    Text(text = hqStr, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 9. Sticky Bottom Trade Bar
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickyBottomTradeBar(
    quote: StockQuote,
    onBuy: () -> Unit,
    onSell: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(colors.surface)
                .border(1.dp, colors.border)
                .padding(horizontal = 12.dp, vertical = 3.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Buy Button (#00D09C)
                Button(
                    onClick = onBuy,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D09C)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                ) {
                    Text(
                        text = "BUY",
                        color = Color.Black,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                }

                // Sell Button (#DC2626)
                Button(
                    onClick = onSell,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                ) {
                    Text(
                        text = "SELL",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp,
                    )
                }
            }
        }
    }
}
