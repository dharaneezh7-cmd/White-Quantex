/**
 * Indian & Global Stock Market Controller
 * Dual-provider architecture:
 *   1) Twelve Data API (when process.env.TWELVE_DATA_API_KEY is set)
 *   2) Yahoo Finance NSE/Global fallback (when TWELVE_DATA_API_KEY is not set)
 *
 * Includes 1000ms quoteCache, inFlightRequests deduplication, and lastKnownQuotes fallback.
 */

const CACHE_TTL_MS = 1000
const UPSTREAM_TIMEOUT_MS = 6000

const DEFAULT_INDIAN_STOCKS = [
  "RELIANCE.NS",
  "TCS.NS",
  "HDFCBANK.NS",
  "INFY.NS",
  "ICICIBANK.NS",
  "HINDUNILVR.NS",
  "SBIN.NS",
  "BHARTIARTL.NS",
  "ITC.NS",
  "KOTAKBANK.NS",
  "LT.NS",
  "AXISBANK.NS",
  "BAJFINANCE.NS",
  "ASIANPAINT.NS",
  "MARUTI.NS",
  "SUNPHARMA.NS",
  "TITAN.NS",
  "WIPRO.NS",
  "ULTRACEMCO.NS",
  "NESTLEIND.NS",
  "TATAMOTORS.NS",
  "NTPC.NS",
  "POWERGRID.NS",
  "M&M.NS",
]

// Caches & deduplication maps
const quoteCache = new Map() // symbol -> { data, expiresAt }
const inFlightRequests = new Map() // symbol -> Promise<quote | null>
const lastKnownQuotes = new Map() // symbol -> quote
const historyCache = new Map() // `${symbol}:${range}` -> { payload, expiresAt }
const detailsCache = new Map() // symbol -> { payload, expiresAt }

const YAHOO_HEADERS = {
  "User-Agent":
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
  Accept: "application/json",
}

let yahooAuthCache = { cookie: "", crumb: "", expiresAt: 0 }

async function getYahooAuth(force = false) {
  if (!force && yahooAuthCache.crumb && yahooAuthCache.expiresAt > Date.now()) {
    return yahooAuthCache
  }
  const r1 = await fetch("https://fc.yahoo.com", { headers: YAHOO_HEADERS, redirect: "manual" })
  const setCookie = typeof r1.headers.getSetCookie === "function"
    ? r1.headers.getSetCookie()
    : [r1.headers.get("set-cookie")].filter(Boolean)
  const cookie = setCookie.map((c) => c.split(";")[0]).join("; ")
  const r2 = await fetch("https://query1.finance.yahoo.com/v1/test/getcrumb", {
    headers: { "User-Agent": YAHOO_HEADERS["User-Agent"], Accept: "text/plain,*/*", Cookie: cookie },
  })
  const crumb = (await r2.text()).trim()
  if (!r2.ok || !crumb || crumb.includes("<") || crumb.includes("{")) {
    throw new Error("Failed to obtain Yahoo Finance crumb")
  }
  yahooAuthCache = { cookie, crumb, expiresAt: Date.now() + 30 * 60_000 }
  return yahooAuthCache
}

async function fetchYahooQuoteSummary(rawSym) {
  if (rawSym.startsWith("^")) return null
  const candidates = rawSym.endsWith(".NS") || rawSym.endsWith(".BO") ? [rawSym] : [`${rawSym}.NS`, rawSym]
  const modules = "price,summaryDetail,defaultKeyStatistics,financialData,incomeStatementHistory,incomeStatementHistoryQuarterly"

  for (const sym of candidates) {
    try {
      let auth = await getYahooAuth(false)
      const url = `https://query2.finance.yahoo.com/v10/finance/quoteSummary/${encodeURIComponent(sym)}?modules=${modules}&crumb=${encodeURIComponent(auth.crumb)}`
      let res = await fetch(url, { headers: { ...YAHOO_HEADERS, Cookie: auth.cookie } })
      if (res.status === 401 || res.status === 403) {
        auth = await getYahooAuth(true)
        const retryUrl = `https://query2.finance.yahoo.com/v10/finance/quoteSummary/${encodeURIComponent(sym)}?modules=${modules}&crumb=${encodeURIComponent(auth.crumb)}`
        res = await fetch(retryUrl, { headers: { ...YAHOO_HEADERS, Cookie: auth.cookie } })
      }
      if (!res.ok) continue
      const json = await res.json()
      const result = json?.quoteSummary?.result?.[0]
      if (result) return result
    } catch {
      // try next candidate
    }
  }
  return null
}

function getTwelveDataApiKey() {
  return process.env.TWELVE_DATA_API_KEY?.trim() || ""
}

function normalizeSymbolInput(rawSymbol) {
  return String(rawSymbol || "")
    .trim()
    .toUpperCase()
}

function mapToTwelveDataSymbol(symbol) {
  const sym = normalizeSymbolInput(symbol)
  if (!sym) return sym
  if (sym.includes(":")) return sym
  if (sym.endsWith(".NS")) return `${sym.slice(0, -3)}:NSE`
  if (sym.endsWith(".BO")) return `${sym.slice(0, -3)}:BSE`
  return `${sym}:NSE`
}

function formatTwelveDataQuote(raw, requestedSymbol) {
  if (!raw || raw.status === "error" || !raw.symbol) return null
  const price = Number(raw.close ?? raw.price ?? 0)
  const previousClose = Number(raw.previous_close ?? price)
  const change = Number(raw.change ?? price - previousClose)
  const changePercent = Number(
    raw.percent_change ?? (previousClose > 0 ? (change / previousClose) * 100 : 0)
  )
  const fiftyTwo = raw.fifty_two_week || {}

  return {
    symbol: requestedSymbol || raw.symbol,
    displaySymbol: String(requestedSymbol || raw.symbol).replace(/\.(NS|BO)$/i, ""),
    name: raw.name || requestedSymbol || raw.symbol,
    exchange: raw.exchange || "NSE",
    currency: raw.currency || "INR",
    price: Number.isFinite(price) ? Number(price.toFixed(2)) : 0,
    previousClose: Number.isFinite(previousClose) ? Number(previousClose.toFixed(2)) : 0,
    change: Number.isFinite(change) ? Number(change.toFixed(2)) : 0,
    changePercent: Number.isFinite(changePercent) ? Number(changePercent.toFixed(2)) : 0,
    open: Number(raw.open ?? price) || 0,
    high: Number(raw.high ?? price) || 0,
    low: Number(raw.low ?? price) || 0,
    high52w: Number(fiftyTwo.high ?? raw.high ?? price) || 0,
    low52w: Number(fiftyTwo.low ?? raw.low ?? price) || 0,
    volume: Number(raw.volume ?? 0) || 0,
    isPositive: change >= 0,
    timestamp: raw.datetime || new Date().toISOString(),
    provider: "twelvedata",
  }
}

async function fetchJsonWithTimeout(url, options = {}) {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS)
  try {
    const res = await fetch(url, { ...options, signal: controller.signal })
    if (!res.ok) {
      throw new Error(`HTTP ${res.status} from ${url}`)
    }
    return await res.json()
  } finally {
    clearTimeout(timer)
  }
}

async function fetchTwelveDataSingle(symbol, apiKey) {
  const tdSymbol = mapToTwelveDataSymbol(symbol)
  const url = `https://api.twelvedata.com/quote?symbol=${encodeURIComponent(tdSymbol)}&apikey=${encodeURIComponent(apiKey)}`
  const raw = await fetchJsonWithTimeout(url)
  return formatTwelveDataQuote(raw, normalizeSymbolInput(symbol))
}

async function fetchYahooChart(yahooSymbol) {
  const url = `https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(yahooSymbol)}?interval=1d&range=1d`
  const json = await fetchJsonWithTimeout(url, { headers: YAHOO_HEADERS })
  const result = json?.chart?.result?.[0]
  if (!result || !result.meta) return null

  const meta = result.meta
  const quoteIndicator = result.indicators?.quote?.[0] || {}
  const price = Number(meta.regularMarketPrice ?? meta.previousClose ?? 0)
  const previousClose = Number(meta.chartPreviousClose ?? meta.previousClose ?? price)
  if (!Number.isFinite(price) || price <= 0) return null

  const change = price - previousClose
  const changePercent = previousClose > 0 ? (change / previousClose) * 100 : 0

  const highs = Array.isArray(quoteIndicator.high) ? quoteIndicator.high.filter((n) => typeof n === "number") : []
  const lows = Array.isArray(quoteIndicator.low) ? quoteIndicator.low.filter((n) => typeof n === "number") : []
  const volumes = Array.isArray(quoteIndicator.volume) ? quoteIndicator.volume.filter((n) => typeof n === "number") : []

  const dayHigh = Number(meta.regularMarketDayHigh ?? (highs.length ? Math.max(...highs) : price))
  const dayLow = Number(meta.regularMarketDayLow ?? (lows.length ? Math.min(...lows) : price))
  const volume = Number(meta.regularMarketVolume ?? (volumes.length ? volumes[volumes.length - 1] : 0))

  return {
    symbol: meta.symbol || yahooSymbol,
    displaySymbol: String(meta.symbol || yahooSymbol).replace(/\.(NS|BO)$/i, ""),
    name: meta.longName || meta.shortName || meta.symbol || yahooSymbol,
    exchange: meta.fullExchangeName || meta.exchangeName || (yahooSymbol.endsWith(".NS") ? "NSE" : "GLOBAL"),
    currency: meta.currency || (yahooSymbol.endsWith(".NS") || yahooSymbol.endsWith(".BO") ? "INR" : "USD"),
    price: Number(price.toFixed(2)),
    previousClose: Number(previousClose.toFixed(2)),
    change: Number(change.toFixed(2)),
    changePercent: Number(changePercent.toFixed(2)),
    open: Number(meta.regularMarketOpen ?? previousClose) || Number(price.toFixed(2)),
    high: Number(dayHigh.toFixed(2)),
    low: Number(dayLow.toFixed(2)),
    high52w: Number((meta.fiftyTwoWeekHigh ?? dayHigh).toFixed(2)),
    low52w: Number((meta.fiftyTwoWeekLow ?? dayLow).toFixed(2)),
    volume: Number.isFinite(volume) ? volume : 0,
    isPositive: change >= 0,
    timestamp: meta.regularMarketTime
      ? new Date(meta.regularMarketTime * 1000).toISOString()
      : new Date().toISOString(),
    provider: "yahoo",
  }
}

async function fetchYahooNseQuote(symbol) {
  const norm = normalizeSymbolInput(symbol)
  if (!norm) return null

  // Index symbols (e.g. ^NSEI, ^BSESN) or explicit exchange suffixes (.NS / .BO)
  if (norm.startsWith("^")) {
    return await fetchYahooChart(norm).catch(() => null)
  }

  if (norm.endsWith(".NS") || norm.endsWith(".BO")) {
    const direct = await fetchYahooChart(norm).catch(() => null)
    if (direct) return direct
    const bare = norm.replace(/\.(NS|BO)$/i, "")
    return await fetchYahooChart(bare).catch(() => null)
  }

  // Try NSE (.NS) first, then global bare symbol fallback
  const nseQuote = await fetchYahooChart(`${norm}.NS`).catch(() => null)
  if (nseQuote) return nseQuote
  return await fetchYahooChart(norm).catch(() => null)
}

export async function fetchSingleQuote(rawSymbol, bypassCache = false) {
  const symbol = normalizeSymbolInput(rawSymbol)
  if (!symbol) return null

  const now = Date.now()
  if (!bypassCache) {
    const cached = quoteCache.get(symbol)
    if (cached && cached.expiresAt > now) {
      return cached.data
    }
  }

  if (inFlightRequests.has(symbol)) {
    return inFlightRequests.get(symbol)
  }

  const requestPromise = (async () => {
    try {
      const apiKey = getTwelveDataApiKey()
      let quote = null

      if (apiKey) {
        quote = await fetchTwelveDataSingle(symbol, apiKey).catch(() => null)
      }
      if (!quote) {
        quote = await fetchYahooNseQuote(symbol)
      }

      if (quote) {
        quoteCache.set(symbol, { data: quote, expiresAt: Date.now() + CACHE_TTL_MS })
        lastKnownQuotes.set(symbol, quote)
        return quote
      }

      return lastKnownQuotes.get(symbol) || null
    } catch {
      return lastKnownQuotes.get(symbol) || null
    } finally {
      inFlightRequests.delete(symbol)
    }
  })()

  inFlightRequests.set(symbol, requestPromise)
  return requestPromise
}

async function fetchBatchQuotes(symbols, bypassCache = false) {
  const uniqueSymbols = [...new Set(symbols.map(normalizeSymbolInput).filter(Boolean))]
  const results = await Promise.all(uniqueSymbols.map((sym) => fetchSingleQuote(sym, bypassCache)))
  return results.filter(Boolean)
}

function resolveTargetSymbols(query) {
  const symbolsParam = query?.symbols ? String(query.symbols) : ""
  if (symbolsParam.trim()) {
    const list = symbolsParam
      .split(",")
      .map(normalizeSymbolInput)
      .filter(Boolean)
    return {
      targetSymbols: list,
      page: 1,
      limit: list.length || 6,
      total: list.length,
      totalPages: 1,
    }
  }

  const page = Math.max(1, parseInt(query?.page, 10) || 1)
  const limit = Math.min(30, Math.max(1, parseInt(query?.limit, 10) || 6))
  const total = DEFAULT_INDIAN_STOCKS.length
  const totalPages = Math.max(1, Math.ceil(total / limit))
  const safePage = Math.min(page, totalPages)
  const start = (safePage - 1) * limit
  const targetSymbols = DEFAULT_INDIAN_STOCKS.slice(start, start + limit)

  return {
    targetSymbols,
    page: safePage,
    limit,
    total,
    totalPages,
  }
}

/**
 * GET /api/stocks
 * Paginated stock quotes (page, limit default 6, symbols, refresh)
 */
export async function getIndianStocks(req, res) {
  try {
    const bypassCache = req.query.refresh === "true" || req.query.refresh === "1"
    const { targetSymbols, page, limit, total, totalPages } = resolveTargetSymbols(req.query)
    const quotes = await fetchBatchQuotes(targetSymbols, bypassCache)
    const provider = getTwelveDataApiKey() ? "twelvedata" : "yahoo"

    return res.json({
      success: true,
      provider,
      page,
      limit,
      total,
      totalPages,
      count: quotes.length,
      timestamp: new Date().toISOString(),
      data: quotes,
    })
  } catch (err) {
    return res.status(500).json({
      success: false,
      message: err.message || "Failed to fetch stock quotes",
      data: [],
    })
  }
}

/**
 * GET /api/stocks/stream
 * Server-Sent Events (SSE): pushes `event: stocks` immediately and every 1000ms until close.
 */
export async function streamIndianStocks(req, res) {
  res.setHeader("Content-Type", "text/event-stream")
  res.setHeader("Cache-Control", "no-cache, no-transform")
  res.setHeader("Connection", "keep-alive")
  res.setHeader("X-Accel-Buffering", "no")
  if (typeof res.flushHeaders === "function") {
    res.flushHeaders()
  }

  const { targetSymbols, page, limit, total, totalPages } = resolveTargetSymbols(req.query)
  const provider = getTwelveDataApiKey() ? "twelvedata" : "yahoo"
  let closed = false

  const pushSnapshot = async () => {
    if (closed) return
    try {
      const quotes = await fetchBatchQuotes(targetSymbols, false)
      if (closed) return
      const payload = JSON.stringify({
        provider,
        page,
        limit,
        total,
        totalPages,
        timestamp: new Date().toISOString(),
        stocks: quotes,
      })
      res.write(`event: stocks\ndata: ${payload}\n\n`)
    } catch {
      // Keep SSE connection alive across transient upstream errors
    }
  }

  await pushSnapshot()

  const intervalId = setInterval(() => {
    pushSnapshot()
  }, 1000)

  req.on("close", () => {
    closed = true
    clearInterval(intervalId)
    res.end()
  })
}

/**
 * GET /api/stocks/search?q=...
 * Live stock search via Twelve Data /symbol_search or Yahoo Finance /v1/finance/search
 */
export async function searchStocks(req, res) {
  const q = String(req.query.q || "").trim()
  if (!q) {
    return res.json({ success: true, provider: getTwelveDataApiKey() ? "twelvedata" : "yahoo", data: [] })
  }

  try {
    const apiKey = getTwelveDataApiKey()

    if (apiKey) {
      const url = `https://api.twelvedata.com/symbol_search?symbol=${encodeURIComponent(q)}&apikey=${encodeURIComponent(apiKey)}`
      const json = await fetchJsonWithTimeout(url)
      const list = Array.isArray(json?.data) ? json.data : []
      const normalized = list.slice(0, 12).map((item) => {
        const exch = String(item.exchange || "").toUpperCase()
        const suffix = exch === "NSE" ? ".NS" : exch === "BSE" ? ".BO" : ""
        const baseSym = String(item.symbol || "").toUpperCase()
        return {
          symbol: suffix && !baseSym.endsWith(suffix) ? `${baseSym}${suffix}` : baseSym,
          displaySymbol: baseSym,
          name: item.instrument_name || baseSym,
          exchange: item.exchange || "NSE",
          country: item.country || "India",
          currency: item.currency || (suffix ? "INR" : "USD"),
          type: item.instrument_type || "Common Stock",
        }
      })

      return res.json({
        success: true,
        provider: "twelvedata",
        data: normalized,
      })
    }

    // Yahoo Finance search fallback
    const url = `https://query1.finance.yahoo.com/v1/finance/search?q=${encodeURIComponent(q)}&quotesCount=12&newsCount=0`
    const json = await fetchJsonWithTimeout(url, { headers: YAHOO_HEADERS })
    const quotes = Array.isArray(json?.quotes) ? json.quotes : []
    const normalized = quotes
      .filter((item) => item && item.symbol && (item.quoteType === "EQUITY" || item.quoteType === "ETF" || !item.quoteType))
      .slice(0, 12)
      .map((item) => ({
        symbol: String(item.symbol).toUpperCase(),
        displaySymbol: String(item.symbol).replace(/\.(NS|BO)$/i, "").toUpperCase(),
        name: item.longname || item.shortname || item.symbol,
        exchange: item.exchDisp || item.exchange || "NSE",
        country: String(item.symbol).endsWith(".NS") || String(item.symbol).endsWith(".BO") ? "India" : "Global",
        currency: String(item.symbol).endsWith(".NS") || String(item.symbol).endsWith(".BO") ? "INR" : "USD",
        type: item.quoteType || "EQUITY",
      }))

    return res.json({
      success: true,
      provider: "yahoo",
      data: normalized,
    })
  } catch (err) {
    return res.status(500).json({
      success: false,
      message: err.message || "Failed to search stocks",
      data: [],
    })
  }
}

/**
 * GET /api/stocks/history?symbol=...&range=1D|1W|1M|1Y|5Y|ALL
 * Live historical price series from Yahoo Finance chart API (or Twelve Data time_series)
 */
export async function getStockHistory(req, res) {
  const rawSym = normalizeSymbolInput(req.query.symbol || "RELIANCE.NS")
  const rangeParam = String(req.query.range || "1M").toUpperCase()
  const cacheKey = `${rawSym}:${rangeParam}`
  const cachedHist = historyCache.get(cacheKey)
  if (cachedHist && cachedHist.expiresAt > Date.now()) {
    return res.json(cachedHist.payload)
  }

  const rangeMap = {
    "1D": { yahooRange: "1d", interval: "5m", tdInterval: "5min", tdOutput: 78 },
    "1W": { yahooRange: "5d", interval: "30m", tdInterval: "30min", tdOutput: 65 },
    "1M": { yahooRange: "1mo", interval: "1d", tdInterval: "1day", tdOutput: 30 },
    "1Y": { yahooRange: "1y", interval: "1wk", tdInterval: "1week", tdOutput: 52 },
    "5Y": { yahooRange: "5y", interval: "1mo", tdInterval: "1month", tdOutput: 60 },
    "ALL": { yahooRange: "max", interval: "1mo", tdInterval: "1month", tdOutput: 120 },
  }
  const cfg = rangeMap[rangeParam] || rangeMap["1M"]

  try {
    const apiKey = getTwelveDataApiKey()
    if (apiKey && !rawSym.startsWith("^")) {
      const tdSymbol = mapToTwelveDataSymbol(rawSym)
      const url = `https://api.twelvedata.com/time_series?symbol=${encodeURIComponent(tdSymbol)}&interval=${cfg.tdInterval}&outputsize=${cfg.tdOutput}&apikey=${encodeURIComponent(apiKey)}`
      const json = await fetchJsonWithTimeout(url).catch(() => null)
      if (json && Array.isArray(json.values) && json.values.length > 0) {
        const points = [...json.values]
          .reverse()
          .map((v) => ({
            timestamp: v.datetime,
            price: Number(v.close),
            volume: Number(v.volume || 0),
          }))
          .filter((p) => Number.isFinite(p.price) && p.price > 0)

        if (points.length > 0) {
          const payload = {
            success: true,
            symbol: rawSym,
            range: rangeParam,
            source: "TWELVEDATA",
            dataStatus: "LIVE",
            points,
          }
          historyCache.set(cacheKey, {
            payload,
            expiresAt: Date.now() + (rangeParam === "1D" ? 15_000 : 60_000),
          })
          return res.json(payload)
        }
      }
    }

    const candidates = rawSym.startsWith("^") || rawSym.endsWith(".NS") || rawSym.endsWith(".BO")
      ? [rawSym]
      : [`${rawSym}.NS`, rawSym]

    for (const sym of candidates) {
      const url = `https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(sym)}?interval=${cfg.interval}&range=${cfg.yahooRange}`
      const json = await fetchJsonWithTimeout(url, { headers: YAHOO_HEADERS }).catch(() => null)
      const result = json?.chart?.result?.[0]
      if (!result || !Array.isArray(result.timestamp)) continue

      const closes = result.indicators?.quote?.[0]?.close || []
      const volumes = result.indicators?.quote?.[0]?.volume || []
      const points = result.timestamp
        .map((ts, i) => ({
          timestamp: new Date(ts * 1000).toISOString(),
          price: Number(closes[i]),
          volume: Number(volumes[i] || 0),
        }))
        .filter((p) => Number.isFinite(p.price) && p.price > 0)

      if (points.length > 0) {
        const payload = {
          success: true,
          symbol: sym,
          range: rangeParam,
          source: "YAHOO_FINANCE",
          dataStatus: "LIVE",
          points,
        }
        historyCache.set(cacheKey, {
          payload,
          expiresAt: Date.now() + (rangeParam === "1D" ? 15_000 : 60_000),
        })
        return res.json(payload)
      }
    }

    return res.json({
      success: true,
      symbol: rawSym,
      range: rangeParam,
      source: "NONE",
      dataStatus: "EMPTY",
      points: [],
    })
  } catch (err) {
    return res.status(500).json({
      success: false,
      message: err.message || "Failed to fetch stock history",
      points: [],
    })
  }
}

function calcSMA(values, period) {
  if (!Array.isArray(values) || values.length < period) return null
  const slice = values.slice(-period)
  return Number((slice.reduce((a, b) => a + b, 0) / period).toFixed(2))
}

function calcEMA(values, period) {
  if (!Array.isArray(values) || values.length < period) return null
  const k = 2 / (period + 1)
  let ema = values.slice(0, period).reduce((a, b) => a + b, 0) / period
  for (let i = period; i < values.length; i++) {
    ema = values[i] * k + ema * (1 - k)
  }
  return Number(ema.toFixed(2))
}

function calcRSI(closes, period = 14) {
  if (!Array.isArray(closes) || closes.length <= period) return null
  let gains = 0
  let losses = 0
  for (let i = 1; i <= period; i++) {
    const diff = closes[i] - closes[i - 1]
    if (diff >= 0) gains += diff
    else losses += Math.abs(diff)
  }
  let avgGain = gains / period
  let avgLoss = losses / period
  for (let i = period + 1; i < closes.length; i++) {
    const diff = closes[i] - closes[i - 1]
    const g = diff >= 0 ? diff : 0
    const l = diff < 0 ? Math.abs(diff) : 0
    avgGain = (avgGain * (period - 1) + g) / period
    avgLoss = (avgLoss * (period - 1) + l) / period
  }
  if (avgLoss === 0) return 100
  const rs = avgGain / avgLoss
  return Number((100 - 100 / (1 + rs)).toFixed(2))
}

function calcATR(candles, period = 14) {
  if (!Array.isArray(candles) || candles.length <= period) return null
  const trs = []
  for (let i = 1; i < candles.length; i++) {
    const cur = candles[i]
    const prevClose = candles[i - 1].close
    const tr = Math.max(
      cur.high - cur.low,
      Math.abs(cur.high - prevClose),
      Math.abs(cur.low - prevClose)
    )
    trs.push(tr)
  }
  if (trs.length < period) return null
  const recent = trs.slice(-period)
  return Number((recent.reduce((a, b) => a + b, 0) / period).toFixed(2))
}

function computeTechnicalsAndStrength(candles, livePrice) {
  if (!Array.isArray(candles) || candles.length === 0) {
    return {
      technicals: null,
      orderStrength: null,
    }
  }
  const closes = candles.map((c) => c.close)
  const last = candles[candles.length - 1]
  const rsi14 = calcRSI(closes, 14)
  const sma20 = calcSMA(closes, 20)
  const sma50 = calcSMA(closes, 50)
  const ema20 = calcEMA(closes, 20)
  const ema12 = calcEMA(closes, 12)
  const ema26 = calcEMA(closes, 26)
  const macd = ema12 !== null && ema26 !== null ? Number((ema12 - ema26).toFixed(2)) : null
  const atr14 = calcATR(candles, 14)

  const avgVolSlice = candles.slice(-20)
  const avgVolume = avgVolSlice.length
    ? Math.round(avgVolSlice.reduce((a, c) => a + (c.volume || 0), 0) / avgVolSlice.length)
    : 0

  // Classic Floor Pivot Points from previous session candle
  const ref = candles.length >= 2 ? candles[candles.length - 2] : last
  const pivot = Number(((ref.high + ref.low + ref.close) / 3).toFixed(2))
  const r1 = Number((2 * pivot - ref.low).toFixed(2))
  const s1 = Number((2 * pivot - ref.high).toFixed(2))

  // Buyers vs Sellers Strength from real recent candles using Close Location Value (CLV) * volume
  const strengthWindow = candles.slice(-14)
  let buyPressureVol = 0
  let sellPressureVol = 0
  for (const c of strengthWindow) {
    const vol = c.volume > 0 ? c.volume : 1
    const range = c.high - c.low
    const clv = range > 0 ? Math.min(1, Math.max(0, (c.close - c.low) / range)) : c.close >= c.open ? 0.65 : 0.35
    buyPressureVol += vol * clv
    sellPressureVol += vol * (1 - clv)
  }
  const totalPressure = buyPressureVol + sellPressureVol || 1
  const buyerStrengthPct = Number(((buyPressureVol / totalPressure) * 100).toFixed(1))
  const sellerStrengthPct = Number((100 - buyerStrengthPct).toFixed(1))

  let rsiSignal = "Neutral"
  if (rsi14 !== null) {
    if (rsi14 >= 70) rsiSignal = "Overbought"
    else if (rsi14 <= 30) rsiSignal = "Oversold"
    else if (rsi14 >= 55) rsiSignal = "Bullish Momentum"
    else if (rsi14 <= 45) rsiSignal = "Bearish Momentum"
  }

  let trendSignal = "Neutral"
  if (sma20 !== null && sma50 !== null) {
    if (livePrice > sma20 && sma20 > sma50) trendSignal = "Strong Bullish"
    else if (livePrice > sma20) trendSignal = "Bullish"
    else if (livePrice < sma20 && sma20 < sma50) trendSignal = "Strong Bearish"
    else if (livePrice < sma20) trendSignal = "Bearish"
  }

  let strengthLabel = "Balanced"
  if (buyerStrengthPct >= 62) strengthLabel = "Strong Buyers"
  else if (buyerStrengthPct >= 53) strengthLabel = "Buyers Dominant"
  else if (sellerStrengthPct >= 62) strengthLabel = "Strong Sellers"
  else if (sellerStrengthPct >= 53) strengthLabel = "Sellers Dominant"

  return {
    technicals: {
      rsi14,
      rsiSignal,
      sma20,
      sma50,
      ema20,
      macd,
      atr14,
      avgVolume,
      pivot,
      resistanceR1: r1,
      supportS1: s1,
      trendSignal,
    },
    orderStrength: {
      buyerStrengthPct,
      sellerStrengthPct,
      buyVolume: Math.round(buyPressureVol),
      sellVolume: Math.round(sellPressureVol),
      sentiment: strengthLabel,
    },
  }
}

async function fetchOhlcvCandles(rawSym, apiKey) {
  if (apiKey && !rawSym.startsWith("^")) {
    const tdSymbol = mapToTwelveDataSymbol(rawSym)
    const url = `https://api.twelvedata.com/time_series?symbol=${encodeURIComponent(tdSymbol)}&interval=1day&outputsize=90&apikey=${encodeURIComponent(apiKey)}`
    const json = await fetchJsonWithTimeout(url).catch(() => null)
    if (json && Array.isArray(json.values) && json.values.length > 0) {
      const candles = [...json.values]
        .reverse()
        .map((v) => ({
          timestamp: v.datetime,
          open: Number(v.open),
          high: Number(v.high),
          low: Number(v.low),
          close: Number(v.close),
          volume: Number(v.volume || 0),
        }))
        .filter((c) => Number.isFinite(c.close) && c.close > 0)
      if (candles.length > 0) return { source: "twelvedata", candles }
    }
  }

  const candidates =
    rawSym.startsWith("^") || rawSym.endsWith(".NS") || rawSym.endsWith(".BO")
      ? [rawSym]
      : [`${rawSym}.NS`, rawSym]

  for (const sym of candidates) {
    const url = `https://query1.finance.yahoo.com/v8/finance/chart/${encodeURIComponent(sym)}?interval=1d&range=6mo`
    const json = await fetchJsonWithTimeout(url, { headers: YAHOO_HEADERS }).catch(() => null)
    const result = json?.chart?.result?.[0]
    if (!result || !Array.isArray(result.timestamp)) continue
    const q = result.indicators?.quote?.[0] || {}
    const candles = result.timestamp
      .map((ts, i) => ({
        timestamp: new Date(ts * 1000).toISOString(),
        open: Number(q.open?.[i] ?? q.close?.[i]),
        high: Number(q.high?.[i] ?? q.close?.[i]),
        low: Number(q.low?.[i] ?? q.close?.[i]),
        close: Number(q.close?.[i]),
        volume: Number(q.volume?.[i] ?? 0),
      }))
      .filter((c) => Number.isFinite(c.close) && c.close > 0)
    if (candles.length > 0) return { source: "yahoo", candles }
  }

  return { source: "none", candles: [] }
}

/**
 * GET /api/stocks/details?symbol=...
 * Comprehensive stock terminal details: quote, bid/ask, market cap & fundamentals,
 * profit statement, technical indicators, buyers/sellers strength, and live news.
 */
export async function getStockDetails(req, res) {
  const rawSym = normalizeSymbolInput(req.query.symbol || "RELIANCE.NS")
  const bypass = req.query.refresh === "true"
  const cached = detailsCache.get(rawSym)
  if (!bypass && cached && cached.expiresAt > Date.now()) {
    return res.json(cached.payload)
  }

  try {
    const apiKey = getTwelveDataApiKey()
    const quote = await fetchSingleQuote(rawSym, bypass)
    const livePrice = quote?.price || 0
    const companyName = quote?.name || rawSym.replace(/\.(NS|BO)$/i, "")

    // Run OHLCV candles, news, and (if Twelve Data key is set) fundamentals & income statements in parallel
    const tdSymbol = mapToTwelveDataSymbol(rawSym)
    const [candleRes, newsRes, tdStats, tdIncome, tdAnnualIncome] = await Promise.all([
      fetchOhlcvCandles(rawSym, apiKey),
      fetchJsonWithTimeout(
        `https://query1.finance.yahoo.com/v1/finance/search?q=${encodeURIComponent(companyName)}&quotesCount=1&newsCount=6`,
        { headers: YAHOO_HEADERS }
      ).catch(() => null),
      apiKey && !rawSym.startsWith("^")
        ? fetchJsonWithTimeout(
            `https://api.twelvedata.com/statistics?symbol=${encodeURIComponent(tdSymbol)}&apikey=${encodeURIComponent(apiKey)}`
          ).catch(() => null)
        : Promise.resolve(null),
      apiKey && !rawSym.startsWith("^")
        ? fetchJsonWithTimeout(
            `https://api.twelvedata.com/income_statement?symbol=${encodeURIComponent(tdSymbol)}&period=quarterly&apikey=${encodeURIComponent(apiKey)}`
          ).catch(() => null)
        : Promise.resolve(null),
      apiKey && !rawSym.startsWith("^")
        ? fetchJsonWithTimeout(
            `https://api.twelvedata.com/income_statement?symbol=${encodeURIComponent(tdSymbol)}&period=annual&apikey=${encodeURIComponent(apiKey)}`
          ).catch(() => null)
        : Promise.resolve(null),
    ])

    const { technicals, orderStrength } = computeTechnicalsAndStrength(candleRes.candles, livePrice)

    // Fundamentals & Market Cap from Twelve Data /statistics (if available)
    const statsRoot = tdStats?.statistics || null
    const valMetrics = statsRoot?.valuations_metrics || {}
    const finStats = statsRoot?.financials || {}
    const stockStats = statsRoot?.stock_statistics || {}
    const divStats = statsRoot?.dividends_and_splits || {}

    let fundamentals = statsRoot
      ? {
          available: true,
          provider: "twelvedata",
          marketCap: Number(valMetrics.market_capitalization || 0) || null,
          enterpriseValue: Number(valMetrics.enterprise_value || 0) || null,
          peRatio: Number(valMetrics.trailing_pe || 0) || null,
          forwardPe: Number(valMetrics.forward_pe || 0) || null,
          priceToBook: Number(valMetrics.price_to_book_mrq || 0) || null,
          eps: Number(finStats.income_statement?.diluted_eps_ttm ?? finStats.diluted_eps_ttm ?? 0) || null,
          profitMargin: Number(finStats.profit_margin || 0) || null,
          operatingMargin: Number(finStats.operating_margin || 0) || null,
          roe: Number(finStats.return_on_equity_ttm || 0) || null,
          revenueTtm: Number(finStats.income_statement?.revenue_ttm ?? finStats.revenue_ttm ?? 0) || null,
          ebitda: Number(finStats.income_statement?.ebitda ?? finStats.ebitda ?? 0) || null,
          netIncomeTtm: Number(finStats.income_statement?.net_income_to_common_ttm ?? finStats.net_income_to_common_ttm ?? 0) || null,
          beta: Number(stockStats.beta || 0) || null,
          sharesOutstanding: Number(stockStats.shares_outstanding || 0) || null,
          dividendYield: Number(divStats.trailing_annual_dividend_yield ?? divStats.forward_annual_dividend_yield ?? 0) || null,
        }
      : null

    // Profit Statements from Twelve Data /income_statement (quarterly & annual 5Y)
    const rawStatements = Array.isArray(tdIncome?.income_statement) ? tdIncome.income_statement : []
    let profitStatement = rawStatements.slice(0, 8).map((row) => ({
      fiscalDate: row.fiscal_date || row.date || "",
      revenue: Number(row.sales || 0),
      grossProfit: Number(row.gross_profit || 0),
      operatingIncome: Number(row.operating_income || 0),
      netIncome: Number(row.net_income || 0),
      ebitda: Number(row.ebitda || 0),
      eps: Number(row.eps_diluted ?? row.eps ?? 0),
    }))

    const rawAnnualStatements = Array.isArray(tdAnnualIncome?.income_statement) ? tdAnnualIncome.income_statement : []
    let annualStatement = rawAnnualStatements.slice(0, 5).map((row) => ({
      fiscalDate: row.fiscal_date || row.date || "",
      revenue: Number(row.sales || 0),
      grossProfit: Number(row.gross_profit || 0),
      operatingIncome: Number(row.operating_income || 0),
      netIncome: Number(row.net_income || 0),
      ebitda: Number(row.ebitda || 0),
      eps: Number(row.eps_diluted ?? row.eps ?? 0),
    }))

    // Automatic Yahoo Finance quoteSummary fallback & real Bid/Ask retrieval
    const ySummary = await fetchYahooQuoteSummary(rawSym).catch(() => null)
    if (ySummary) {
      if (!fundamentals) {
        const yp = ySummary.price || {}
        const ysd = ySummary.summaryDetail || {}
        const yks = ySummary.defaultKeyStatistics || {}
        const yfd = ySummary.financialData || {}
        fundamentals = {
          available: true,
          provider: "yahoo",
          marketCap: Number(yp.marketCap?.raw ?? ysd.marketCap?.raw ?? 0) || null,
          enterpriseValue: Number(yks.enterpriseValue?.raw ?? 0) || null,
          peRatio: Number(ysd.trailingPE?.raw ?? 0) || null,
          forwardPe: Number(yks.forwardPE?.raw ?? ysd.forwardPE?.raw ?? 0) || null,
          priceToBook: Number(yks.priceToBook?.raw ?? 0) || null,
          eps: Number(yks.trailingEps?.raw ?? 0) || null,
          profitMargin: Number(yfd.profitMargins?.raw ?? yks.profitMargins?.raw ?? 0) || null,
          operatingMargin: Number(yfd.operatingMargins?.raw ?? 0) || null,
          roe: Number(yfd.returnOnEquity?.raw ?? 0) || null,
          revenueTtm: Number(yfd.totalRevenue?.raw ?? 0) || null,
          ebitda: Number(yfd.ebitda?.raw ?? 0) || null,
          netIncomeTtm: Number(yks.netIncomeToCommon?.raw ?? 0) || null,
          beta: Number(yks.beta?.raw ?? ysd.beta?.raw ?? 0) || null,
          sharesOutstanding: Number(yks.sharesOutstanding?.raw ?? 0) || null,
          dividendYield: Number(ysd.dividendYield?.raw ?? ysd.trailingAnnualDividendYield?.raw ?? 0) || null,
        }
      }
      const sharesOut = Number(ySummary.defaultKeyStatistics?.sharesOutstanding?.raw || 0)
      if (profitStatement.length === 0) {
        const yQuarters = ySummary.incomeStatementHistoryQuarterly?.incomeStatementHistory || []
        profitStatement = yQuarters.slice(0, 8).map((q) => {
          const netInc = Number(q.netIncome?.raw ?? q.netIncomeApplicableToCommonShares?.raw ?? 0)
          const epsCalc = sharesOut > 0 && netInc ? Number((netInc / sharesOut).toFixed(2)) : 0
          return {
            fiscalDate: q.endDate?.fmt || "",
            revenue: Number(q.totalRevenue?.raw ?? 0),
            grossProfit: Number(q.grossProfit?.raw ?? 0),
            operatingIncome: Number(q.operatingIncome?.raw ?? 0),
            netIncome: netInc,
            ebitda: Number(q.ebit ?? q.operatingIncome?.raw ?? 0),
            eps: epsCalc,
          }
        })
      }
      if (annualStatement.length === 0) {
        const yAnnual = ySummary.incomeStatementHistory?.incomeStatementHistory || []
        annualStatement = yAnnual.slice(0, 5).map((a) => {
          const netInc = Number(a.netIncome?.raw ?? a.netIncomeApplicableToCommonShares?.raw ?? 0)
          const epsCalc = sharesOut > 0 && netInc ? Number((netInc / sharesOut).toFixed(2)) : 0
          return {
            fiscalDate: a.endDate?.fmt || "",
            revenue: Number(a.totalRevenue?.raw ?? 0),
            grossProfit: Number(a.grossProfit?.raw ?? 0),
            operatingIncome: Number(a.operatingIncome?.raw ?? 0),
            netIncome: netInc,
            ebitda: Number(a.ebit ?? a.operatingIncome?.raw ?? 0),
            eps: epsCalc,
          }
        })
      }
    }

    if (!fundamentals) {
      fundamentals = {
        available: false,
        provider: apiKey ? "twelvedata_unavailable" : "yahoo_unavailable",
        marketCap: null,
        peRatio: null,
        eps: null,
        profitMargin: null,
        operatingMargin: null,
        roe: null,
        revenueTtm: null,
        ebitda: null,
        netIncomeTtm: null,
        beta: null,
        dividendYield: null,
      }
    }

    // Real Bid & Ask from API (null when exchange is closed or unavailable)
    const rawBid = Number(ySummary?.summaryDetail?.bid?.raw ?? 0)
    const rawAsk = Number(ySummary?.summaryDetail?.ask?.raw ?? 0)
    const bidPrice = rawBid > 0 ? Number(rawBid.toFixed(2)) : null
    const askPrice = rawAsk > 0 ? Number(rawAsk.toFixed(2)) : null
    const spread = bidPrice !== null && askPrice !== null ? Number((askPrice - bidPrice).toFixed(2)) : null
    const spreadPercent =
      spread !== null && livePrice > 0 ? Number(((spread / livePrice) * 100).toFixed(3)) : null

    // Real News items from Yahoo Finance search API
    const news = Array.isArray(newsRes?.news)
      ? newsRes.news.slice(0, 6).map((n) => ({
          uuid: n.uuid || n.link,
          title: n.title,
          publisher: n.publisher || "Market Wire",
          link: n.link,
          publishedAt: n.providerPublishTime ? new Date(n.providerPublishTime * 1000).toISOString() : null,
          thumbnail: n.thumbnail?.resolutions?.[0]?.url || null,
        }))
      : []

    const payload = {
      success: true,
      symbol: quote?.symbol || rawSym,
      provider: apiKey ? "twelvedata" : "yahoo",
      hasTwelveDataKey: Boolean(apiKey),
      quote,
      orderBook: {
        bidPrice,
        askPrice,
        spread,
        spreadPercent,
      },
      technicals,
      orderStrength,
      fundamentals,
      profitStatement,
      annualStatement,
      news,
      timestamp: new Date().toISOString(),
    }

    detailsCache.set(rawSym, { payload, expiresAt: Date.now() + 30_000 })
    return res.json(payload)
  } catch (err) {
    return res.status(500).json({
      success: false,
      message: err.message || "Failed to load stock details",
    })
  }
}
