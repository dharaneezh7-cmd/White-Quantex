import React, { useState, useEffect, useMemo, useRef } from "react"
import { useNavigate } from "react-router"
import { useQueryClient } from "@tanstack/react-query"
import { useAuthStore } from "../../stores/auth-store"
import {
  X,
  TrendingUp,
  TrendingDown,
  Lock,
  CheckCircle2,
  AlertCircle,
  RefreshCw,
  ArrowUpRight,
  ArrowDownRight,
  Activity,
  BarChart3,
  Newspaper,
  Scale,
  ExternalLink,
} from "lucide-react"
import { springApi } from "../../services/api/client"
import type { LiveIndianStockQuote } from "./StockTickerGrid"

interface HistoryPoint {
  timestamp: string
  price: number
  volume?: number
}

interface StockDetailsResponse {
  success: boolean
  symbol: string
  provider: string
  hasTwelveDataKey: boolean
  orderBook: {
    bidPrice: number | null
    askPrice: number | null
    spread: number | null
    spreadPercent: number | null
  }
  technicals: {
    rsi14: number | null
    rsiSignal: string
    sma20: number | null
    sma50: number | null
    ema20: number | null
    macd: number | null
    atr14: number | null
    avgVolume: number
    pivot: number
    resistanceR1: number
    supportS1: number
    trendSignal: string
  } | null
  orderStrength: {
    buyerStrengthPct: number
    sellerStrengthPct: number
    buyVolume: number
    sellVolume: number
    sentiment: string
  } | null
  fundamentals: {
    available: boolean
    provider: string
    marketCap: number | null
    enterpriseValue?: number | null
    peRatio: number | null
    forwardPe?: number | null
    priceToBook?: number | null
    eps: number | null
    profitMargin: number | null
    operatingMargin: number | null
    roe: number | null
    revenueTtm: number | null
    ebitda: number | null
    netIncomeTtm: number | null
    beta: number | null
    dividendYield: number | null
  }
  profitStatement: Array<{
    fiscalDate: string
    revenue: number
    grossProfit: number
    operatingIncome: number
    netIncome: number
    ebitda: number
    eps: number
  }>
  annualStatement?: Array<{
    fiscalDate: string
    revenue: number
    grossProfit: number
    operatingIncome: number
    netIncome: number
    ebitda: number
    eps: number
  }>
  news: Array<{
    uuid: string
    title: string
    publisher: string
    link: string
    publishedAt: string | null
    thumbnail?: string | null
  }>
}

interface StockTradeModalProps {
  symbol: string
  initialSide?: "BUY" | "SELL"
  cashBalance: number
  ownedQuantity: number
  avgBuyPrice?: number
  isPage?: boolean
  isWatched?: boolean
  onToggleWatchlist?: () => void
  onClose: () => void
  onTradeSuccess: (message: string) => void
}

function formatInr(val: number) {
  return `₹${Number(val || 0).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

function formatCompactInr(val: number | null | undefined) {
  if (val === null || val === undefined || !Number.isFinite(val) || val === 0) return "—"
  const abs = Math.abs(val)
  const sign = val < 0 ? "-" : ""
  if (abs >= 1e7) {
    const cr = abs / 1e7
    return `${sign}₹${cr.toLocaleString("en-IN", {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })} Cr`
  }
  if (abs >= 1e5) return `${sign}₹${(abs / 1e5).toFixed(2)} L`
  return `${sign}₹${abs.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
}

export function StockTradeModal({
  symbol,
  initialSide = "BUY",
  cashBalance,
  ownedQuantity,
  avgBuyPrice = 0,
  isPage = false,
  isWatched = false,
  onToggleWatchlist,
  onClose,
  onTradeSuccess,
}: StockTradeModalProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { user, isAuthenticated } = useAuthStore()
  const isGuest = !isAuthenticated || !user

  const [activeTab, setActiveTab] = useState<"trade" | "technicals" | "financials" | "news">("trade")
  const [finPeriod, setFinPeriod] = useState<"yearly" | "quarterly">("yearly")
  const [selectedFinIdx, setSelectedFinIdx] = useState<number | null>(null)
  const [side, setSide] = useState<"BUY" | "SELL">(initialSide)
  const [quantity, setQuantity] = useState<string>("1")
  const [quote, setQuote] = useState<LiveIndianStockQuote | null>(null)
  const [details, setDetails] = useState<StockDetailsResponse | null>(null)
  const [range, setRange] = useState<"1D" | "1W" | "1M" | "1Y" | "5Y" | "ALL">("1M")
  const [historyPoints, setHistoryPoints] = useState<HistoryPoint[]>([])
  const [historySource, setHistorySource] = useState<string>("")
  const [allTimePoints, setAllTimePoints] = useState<HistoryPoint[]>([])
  const [hoverIndex, setHoverIndex] = useState<number | null>(null)
  const svgRef = useRef<SVGSVGElement>(null)
  const [isLoadingQuote, setIsLoadingQuote] = useState(true)
  const [isLoadingHistory, setIsLoadingHistory] = useState(true)
  const [isLoadingDetails, setIsLoadingDetails] = useState(true)
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [errorMsg, setErrorMsg] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    setIsLoadingQuote(true)
    springApi
      .get(`/stocks?symbols=${encodeURIComponent(symbol)}&refresh=true`)
      .then((res) => {
        if (!active) return
        const q = res.data?.data?.[0] || null
        setQuote(q)
      })
      .catch(() => {})
      .finally(() => {
        if (active) setIsLoadingQuote(false)
      })

    setIsLoadingDetails(true)
    springApi
      .get(`/stocks/details?symbol=${encodeURIComponent(symbol)}`)
      .then((res) => {
        if (!active) return
        setDetails(res.data || null)
      })
      .catch(() => {})
      .finally(() => {
        if (active) setIsLoadingDetails(false)
      })

    const springBase = import.meta.env.VITE_SPRING_BASE_URL || "/api/spring"
    const es = new EventSource(`${springBase}/stocks/stream?symbols=${encodeURIComponent(symbol)}`)
    es.addEventListener("stocks", (e: MessageEvent) => {
      if (!active) return
      try {
        const data = JSON.parse(e.data)
        const q = data?.stocks?.[0]
        if (q) setQuote(q)
      } catch {}
    })

    return () => {
      active = false
      es.close()
    }
  }, [symbol])

  useEffect(() => {
    let active = true
    setIsLoadingHistory(true)
    setHoverIndex(null)
    springApi
      .get(`/stocks/history?symbol=${encodeURIComponent(symbol)}&range=${range}`)
      .then((res) => {
        if (!active) return
        const pts: HistoryPoint[] = res.data?.points || []
        setHistoryPoints(pts)
        setHistorySource(res.data?.source || "")
        if (range === "ALL") {
          setAllTimePoints(pts)
        }
      })
      .catch(() => {
        if (active) setHistoryPoints([])
      })
      .finally(() => {
        if (active) setIsLoadingHistory(false)
      })
    return () => {
      active = false
    }
  }, [symbol, range])

  useEffect(() => {
    let active = true
    springApi
      .get(`/stocks/history?symbol=${encodeURIComponent(symbol)}&range=ALL`)
      .then((res) => {
        if (!active) return
        setAllTimePoints(res.data?.points || [])
      })
      .catch(() => {
        if (active) setAllTimePoints([])
      })
    return () => {
      active = false
    }
  }, [symbol])

  const isIndianTradable = useMemo(() => {
    if (!quote) return symbol.endsWith(".NS") || symbol.endsWith(".BO")
    const s = String(quote.symbol || symbol).toUpperCase()
    const ex = String(quote.exchange || "").toUpperCase()
    const cur = String(quote.currency || "").toUpperCase()
    return cur === "INR" || s.endsWith(".NS") || s.endsWith(".BO") || ex === "NSE" || ex === "BSE" || ex === "NSI"
  }, [quote, symbol])

  const parsedQty = Math.max(0, Math.floor(Number(quantity) || 0))
  const livePrice = quote?.price || 0
  const estimatedTotal = Number((livePrice * parsedQty).toFixed(2))
  const maxBuyable = livePrice > 0 ? Math.floor(cashBalance / livePrice) : 0

  const canExecute =
    isIndianTradable &&
    livePrice > 0 &&
    parsedQty >= 1 &&
    !isSubmitting &&
    (side === "BUY" ? estimatedTotal <= cashBalance : parsedQty <= ownedQuantity)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (isGuest) {
      navigate("/login")
      return
    }
    setErrorMsg(null)
    if (!canExecute) return

    setIsSubmitting(true)
    try {
      const endpoint = side === "BUY" ? "/trading/buy" : "/trading/sell"
      const res = await springApi.post(endpoint, {
        symbol: quote?.symbol || symbol,
        quantity: parsedQty,
      })
      queryClient.invalidateQueries({ queryKey: ["user-holdings"] })
      queryClient.invalidateQueries({ queryKey: ["node-trading-wallet"] })
      queryClient.invalidateQueries({ queryKey: ["node-trading-orders"] })
      useAuthStore.getState().fetchUser()
      onTradeSuccess(
        res.data?.message ||
          `${side === "BUY" ? "Bought" : "Sold"} ${parsedQty} shares of ${quote?.symbol || symbol}`
      )
      if (!isPage) {
        onClose()
      }
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || "Order execution failed.")
    } finally {
      setIsSubmitting(false)
    }
  }

  // Interactive SVG Chart Geometry
  const svgW = 560
  const svgH = 150
  const padX = 10
  const padY = 14
  const chartW = svgW - padX * 2 - 48
  const chartH = svgH - padY * 2

  const { pointCoords, linePath, areaPath, paddedMin, paddedMax, startHistPrice } = useMemo(() => {
    if (historyPoints.length < 2) {
      return { pointCoords: [], linePath: "", areaPath: "", paddedMin: 0, paddedMax: 100, startHistPrice: 0 }
    }
    const prices = historyPoints.map((p) => p.price)
    const min = Math.min(...prices)
    const max = Math.max(...prices)
    const span = max - min || max * 0.02 || 1
    const pMin = Math.max(0, min - span * 0.15)
    const pMax = max + span * 0.15
    const pSpan = pMax - pMin || 1

    const coords = historyPoints.map((p, i) => {
      const x = padX + (i / (historyPoints.length - 1)) * chartW
      const y = svgH - padY - ((p.price - pMin) / pSpan) * chartH
      return { x, y }
    })

    const line = coords
      .map((pt, i) => `${i === 0 ? "M" : "L"} ${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`)
      .join(" ")
    const bottomY = (svgH - padY).toFixed(1)
    const area = `${line} L ${coords[coords.length - 1].x.toFixed(1)} ${bottomY} L ${coords[0].x.toFixed(1)} ${bottomY} Z`

    return {
      pointCoords: coords,
      linePath: line,
      areaPath: area,
      paddedMin: pMin,
      paddedMax: pMax,
      startHistPrice: historyPoints[0].price,
    }
  }, [historyPoints])

  const handleChartMouseMove = (e: React.MouseEvent<SVGSVGElement>) => {
    if (!svgRef.current || pointCoords.length === 0) return
    const rect = svgRef.current.getBoundingClientRect()
    const targetX = ((e.clientX - rect.left) / rect.width) * svgW
    let closest = 0
    let minDiff = Infinity
    for (let i = 0; i < pointCoords.length; i++) {
      const d = Math.abs(pointCoords[i].x - targetX)
      if (d < minDiff) {
        minDiff = d
        closest = i
      }
    }
    setHoverIndex(closest)
  }

  const hoveredPoint = hoverIndex !== null && historyPoints[hoverIndex] ? historyPoints[hoverIndex] : null
  const hoveredCoord = hoverIndex !== null && pointCoords[hoverIndex] ? pointCoords[hoverIndex] : null

  const { displayHeaderPrice, displayChange, displayPercent } = useMemo(() => {
    if (hoveredPoint && startHistPrice > 0) {
      const chg = hoveredPoint.price - startHistPrice
      return {
        displayHeaderPrice: hoveredPoint.price,
        displayChange: chg,
        displayPercent: (chg / startHistPrice) * 100,
      }
    }
    if (range !== "1D" && historyPoints.length >= 2 && startHistPrice > 0) {
      const endPrice = livePrice > 0 ? livePrice : historyPoints[historyPoints.length - 1].price
      const chg = endPrice - startHistPrice
      return {
        displayHeaderPrice: endPrice,
        displayChange: chg,
        displayPercent: (chg / startHistPrice) * 100,
      }
    }
    const chg = quote?.change ?? (historyPoints.length >= 2 ? historyPoints[historyPoints.length - 1].price - historyPoints[0].price : 0)
    const pct = quote?.changePercent ?? (historyPoints.length >= 2 && historyPoints[0].price > 0 ? (chg / historyPoints[0].price) * 100 : 0)
    return {
      displayHeaderPrice: livePrice > 0 ? livePrice : (historyPoints[historyPoints.length - 1]?.price || 0),
      displayChange: chg,
      displayPercent: pct,
    }
  }, [hoveredPoint, startHistPrice, range, historyPoints, livePrice, quote])

  const allTimeGrowth = useMemo(() => {
    if (allTimePoints.length < 2) return null
    const first = allTimePoints[0].price
    const last = livePrice > 0 ? livePrice : allTimePoints[allTimePoints.length - 1].price
    if (first <= 0) return null
    const diff = last - first
    const pct = (diff / first) * 100
    const startYear = new Date(allTimePoints[0].timestamp).getFullYear()
    return { diff, pct, startYear: Number.isFinite(startYear) ? startYear : null }
  }, [allTimePoints, livePrice])

  const isPos = displayChange >= 0
  const strokeColor = isPos ? "#00d09c" : "#f43f5e"

  return (
    <div
      className={
        isPage
          ? "w-full"
          : "fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-black/75 backdrop-blur-xs"
      }
    >
      <div
        className={
          isPage
            ? "w-full rounded-2xl bg-white dark:bg-zinc-950 border border-slate-200 dark:border-zinc-800 shadow-xs overflow-hidden"
            : "w-full max-w-4xl rounded-2xl bg-white dark:bg-zinc-950 border border-slate-200 dark:border-zinc-800 shadow-2xl overflow-hidden"
        }
      >
        {/* Header */}
        <div className="px-5 py-3.5 border-b border-slate-100 dark:border-zinc-800 flex items-center justify-between gap-3">
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <span className="font-mono font-black text-lg text-slate-900 dark:text-white">
                {quote?.displaySymbol || symbol.replace(/\.(NS|BO)$/i, "")}
              </span>
              <span className="px-2 py-0.5 rounded text-[10px] font-mono font-bold bg-slate-100 dark:bg-zinc-800 text-slate-600 dark:text-zinc-300">
                {quote?.exchange || "NSE"}
              </span>
              <span className="px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/10 text-[#00d09c]">
                {quote?.provider === "twelvedata" ? "Twelve Data API" : "Yahoo Finance Live"}
              </span>
              {details?.technicals?.trendSignal && (
                <span className="px-2 py-0.5 rounded text-[10px] font-bold bg-indigo-500/10 text-indigo-500 border border-indigo-500/20">
                  {details.technicals.trendSignal}
                </span>
              )}
            </div>
            <p className="text-xs text-slate-500 dark:text-zinc-400 mt-0.5">
              {quote?.name || symbol}
            </p>
          </div>
          <div className="flex items-center gap-2">
            {onToggleWatchlist && (
              <button
                type="button"
                onClick={() => {
                  if (isGuest) {
                    navigate("/login")
                    return
                  }
                  onToggleWatchlist()
                }}
                className={`px-3 py-1.5 rounded-xl text-xs font-bold border transition-colors cursor-pointer ${
                  isWatched
                    ? "bg-amber-500/10 text-amber-500 border-amber-500/30"
                    : "bg-slate-100 dark:bg-zinc-900 text-slate-600 dark:text-zinc-300 border-slate-200 dark:border-zinc-800 hover:text-amber-500"
                }`}
              >
                {isWatched ? "★ Watchlisted" : "☆ Watchlist"}
              </button>
            )}
            {!isPage && (
              <button
                type="button"
                onClick={onClose}
                className="p-2 rounded-xl text-slate-400 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-zinc-800 cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>

        <div className={isPage ? "p-5 space-y-5" : "p-5 space-y-4 max-h-[86vh] overflow-y-auto"}>
          {/* Live Price + Interactive Chart */}
          <div className="p-4 rounded-2xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-baseline gap-2.5">
                {isLoadingQuote && !quote ? (
                  <RefreshCw className="h-5 w-5 animate-spin text-[#00d09c]" />
                ) : (
                  <>
                    <span className="text-2xl font-black font-mono text-slate-900 dark:text-white">
                      {quote?.currency === "USD" ? `$${displayHeaderPrice.toFixed(2)}` : formatInr(displayHeaderPrice)}
                    </span>
                    {(quote || historyPoints.length >= 2) && (
                      <span
                        className={`inline-flex items-center gap-1 text-xs font-mono font-bold px-2 py-0.5 rounded-lg ${
                          isPos
                            ? "bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c]"
                            : "bg-rose-500/10 text-rose-600 dark:text-rose-400"
                        }`}
                      >
                        {isPos ? <TrendingUp className="h-3.5 w-3.5" /> : <TrendingDown className="h-3.5 w-3.5" />}
                        {isPos ? "+" : ""}
                        {displayChange.toFixed(2)} ({isPos ? "+" : ""}
                        {displayPercent.toFixed(2)}%)
                        <span className="ml-1 text-[10px] opacity-75">{range}</span>
                      </span>
                    )}
                  </>
                )}
              </div>

              <div className="flex items-center gap-1 bg-white dark:bg-zinc-950 p-1 rounded-xl border border-slate-200 dark:border-zinc-800">
                {(["1D", "1W", "1M", "1Y", "5Y", "ALL"] as const).map((r) => (
                  <button
                    key={r}
                    type="button"
                    onClick={() => setRange(r)}
                    className={`px-2.5 py-1 rounded-lg text-[11px] font-bold cursor-pointer transition-colors ${
                      range === r
                        ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950"
                        : "text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    {r}
                  </button>
                ))}
              </div>
            </div>

            <div className="relative">
              {isLoadingHistory ? (
                <div className="h-36 flex items-center justify-center text-xs text-slate-400">
                  Loading historical candles from API...
                </div>
              ) : linePath ? (
                <svg
                  ref={svgRef}
                  viewBox={`0 0 ${svgW} ${svgH}`}
                  onMouseMove={handleChartMouseMove}
                  onMouseLeave={() => setHoverIndex(null)}
                  className="w-full h-36 cursor-crosshair overflow-visible select-none"
                >
                  <defs>
                    <linearGradient id={`tradeChartGrad_${symbol}_${range}`} x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor={strokeColor} stopOpacity="0.24" />
                      <stop offset="100%" stopColor={strokeColor} stopOpacity="0.00" />
                    </linearGradient>
                  </defs>

                  {[0.2, 0.5, 0.8].map((ratio) => {
                    const yVal = padY + chartH * ratio
                    const priceAt = paddedMax - (paddedMax - paddedMin) * ratio
                    return (
                      <g key={ratio}>
                        <line
                          x1={padX}
                          y1={yVal}
                          x2={padX + chartW}
                          y2={yVal}
                          stroke="currentColor"
                          className="text-slate-200 dark:text-zinc-800"
                          strokeDasharray="4 4"
                          strokeWidth="1"
                        />
                        <text
                          x={padX + chartW + 6}
                          y={yVal + 3}
                          className="text-[9px] font-mono fill-slate-400 dark:fill-zinc-500"
                        >
                          ₹{priceAt.toFixed(2)}
                        </text>
                      </g>
                    )
                  })}

                  <path d={areaPath} fill={`url(#tradeChartGrad_${symbol}_${range})`} />
                  <path
                    d={linePath}
                    fill="none"
                    stroke={strokeColor}
                    strokeWidth="2.25"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  />

                  {hoveredCoord && (
                    <g>
                      <line
                        x1={hoveredCoord.x}
                        y1={padY}
                        x2={hoveredCoord.x}
                        y2={svgH - padY}
                        stroke={strokeColor}
                        strokeWidth="1.2"
                        strokeDasharray="3 3"
                      />
                      <circle cx={hoveredCoord.x} cy={hoveredCoord.y} r="4" fill="#ffffff" stroke={strokeColor} strokeWidth="2" />
                    </g>
                  )}
                </svg>
              ) : (
                <div className="h-32 flex items-center justify-center text-xs text-slate-400">
                  No historical price series available for {symbol}.
                </div>
              )}

              {hoveredPoint && hoveredCoord && (
                <div
                  className="absolute top-1 pointer-events-none z-20 px-2.5 py-1.5 rounded-lg bg-slate-900/95 text-white border border-slate-700 text-[11px] font-mono shadow-lg"
                  style={{
                    left: `${Math.min(72, Math.max(4, (hoveredCoord.x / svgW) * 100))}%`,
                  }}
                >
                  <div className="font-bold">
                    {quote?.currency === "USD" ? `$${hoveredPoint.price.toFixed(2)}` : formatInr(hoveredPoint.price)}{" "}
                    <span className={hoveredPoint.price >= startHistPrice ? "text-[#00d09c]" : "text-rose-400"}>
                      ({startHistPrice > 0 ? (((hoveredPoint.price - startHistPrice) / startHistPrice) * 100).toFixed(2) : "0.00"}%)
                    </span>
                  </div>
                  <div className="text-[10px] text-zinc-400">
                    {new Date(hoveredPoint.timestamp).toLocaleString(
                      undefined,
                      range === "1D" || range === "1W"
                        ? { day: "2-digit", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" }
                        : { day: "2-digit", month: "short", year: "numeric" }
                    )}
                  </div>
                </div>
              )}
            </div>

            {quote && (
              <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-200/70 dark:border-zinc-800 text-[11px] font-mono text-slate-500 dark:text-zinc-400">
                <div>Open: <strong className="text-slate-900 dark:text-white">{formatInr(quote.open || quote.previousClose)}</strong></div>
                <div>Day Low: <strong className="text-slate-900 dark:text-white">{formatInr(quote.low)}</strong></div>
                <div>Day High: <strong className="text-slate-900 dark:text-white">{formatInr(quote.high)}</strong></div>
                <div>Vol: <strong className="text-slate-900 dark:text-white">{quote.volume.toLocaleString()}</strong></div>
                {allTimeGrowth && (
                  <div>
                    All-Time{allTimeGrowth.startYear ? ` (since ${allTimeGrowth.startYear})` : ""}:{" "}
                    <strong className={allTimeGrowth.diff >= 0 ? "text-emerald-500" : "text-rose-500"}>
                      {allTimeGrowth.diff >= 0 ? "+" : ""}
                      {allTimeGrowth.pct.toFixed(2)}%
                    </strong>
                  </div>
                )}
                <div>
                  Series: <strong className="text-emerald-500">{historySource === "TWELVEDATA" ? "Twelve Data API" : "Yahoo Finance"}</strong>
                </div>
              </div>
            )}
          </div>

          {/* Bid / Ask & Buyers vs Sellers Strength Strip */}
          {details && (
            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {/* Bid & Ask Price */}
              <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800 space-y-2">
                <div className="flex items-center justify-between text-[11px] font-bold uppercase tracking-wider text-slate-400">
                  <span>Order Book Spread</span>
                  <span className="font-mono text-slate-500">
                    {details.orderBook.spread !== null
                      ? `Spread: ${formatInr(details.orderBook.spread)} (${details.orderBook.spreadPercent}%)`
                      : "Market Closed / Live Feed"}
                  </span>
                </div>
                <div className="grid grid-cols-2 gap-2.5">
                  <div className="p-2.5 rounded-lg bg-emerald-500/10 border border-emerald-500/20">
                    <span className="text-[10px] font-bold text-emerald-600 dark:text-[#00d09c] uppercase block">
                      Bid Price (Buyers)
                    </span>
                    <span className="text-base font-black font-mono text-slate-900 dark:text-white">
                      {details.orderBook.bidPrice !== null ? formatInr(details.orderBook.bidPrice) : "—"}
                    </span>
                  </div>
                  <div className="p-2.5 rounded-lg bg-rose-500/10 border border-rose-500/20">
                    <span className="text-[10px] font-bold text-rose-600 dark:text-rose-400 uppercase block">
                      Ask Price (Sellers)
                    </span>
                    <span className="text-base font-black font-mono text-slate-900 dark:text-white">
                      {details.orderBook.askPrice !== null ? formatInr(details.orderBook.askPrice) : "—"}
                    </span>
                  </div>
                </div>
              </div>

              {/* Buyers vs Sellers Strength */}
              <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800 space-y-2.5">
                <div className="flex items-center justify-between text-[11px] font-bold uppercase tracking-wider text-slate-400">
                  <span>Buyers vs Sellers Strength</span>
                  <span className="text-[#00d09c] font-extrabold">
                    {details.orderStrength?.sentiment || "Balanced"}
                  </span>
                </div>
                {details.orderStrength ? (
                  <>
                    <div className="h-3 w-full rounded-full overflow-hidden flex bg-slate-200 dark:bg-zinc-800">
                      <div
                        style={{ width: `${details.orderStrength.buyerStrengthPct}%` }}
                        className="bg-[#00d09c] h-full transition-all"
                      />
                      <div
                        style={{ width: `${details.orderStrength.sellerStrengthPct}%` }}
                        className="bg-rose-500 h-full transition-all"
                      />
                    </div>
                    <div className="flex items-center justify-between text-xs font-mono font-bold">
                      <span className="text-emerald-600 dark:text-[#00d09c]">
                        Buyers: {details.orderStrength.buyerStrengthPct}%
                      </span>
                      <span className="text-rose-600 dark:text-rose-400">
                        Sellers: {details.orderStrength.sellerStrengthPct}%
                      </span>
                    </div>
                  </>
                ) : (
                  <p className="text-xs text-slate-400">Order flow strength unavailable.</p>
                )}
              </div>
            </div>
          )}

          {/* Inspector Navigation Tabs */}
          <div className="flex items-center gap-1.5 p-1 rounded-xl bg-slate-100 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 text-xs overflow-x-auto no-scrollbar whitespace-nowrap">
            {[
              { id: "trade", label: "Buy / Sell Order", icon: ArrowUpRight },
              { id: "technicals", label: "Technicals", icon: Activity },
              { id: "financials", label: "Market Cap & Profit Statement", icon: BarChart3 },
              { id: "news", label: `News (${details?.news?.length || 0})`, icon: Newspaper },
            ].map((t) => (
              <button
                key={t.id}
                type="button"
                onClick={() => setActiveTab(t.id as any)}
                className={`px-3 py-1.5 rounded-lg font-bold flex items-center gap-1.5 shrink-0 whitespace-nowrap cursor-pointer transition-all ${
                  activeTab === t.id
                    ? "bg-white dark:bg-zinc-800 text-slate-900 dark:text-white shadow-2xs"
                    : "text-slate-500 hover:text-slate-900 dark:hover:text-white"
                }`}
              >
                <t.icon className={`h-3.5 w-3.5 shrink-0 ${activeTab === t.id ? "text-[#00d09c]" : ""}`} />
                <span>{t.label}</span>
              </button>
            ))}
          </div>

          {/* TAB 1: BUY / SELL ORDER */}
          {activeTab === "trade" && (
            !isIndianTradable ? (
              <div className="p-4 rounded-xl bg-amber-500/10 border border-amber-500/30 text-xs text-amber-700 dark:text-amber-300 flex items-start gap-2.5">
                <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" />
                <span>
                  Only Indian NSE/BSE (₹) stocks can be bought or sold with the ₹1,00,000 trading wallet.
                </span>
              </div>
            ) : (
              <form onSubmit={handleSubmit} className="space-y-4">
                <div className="grid grid-cols-2 gap-2 p-1 rounded-xl bg-slate-100 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800">
                  <button
                    type="button"
                    onClick={() => {
                      if (isGuest) {
                        navigate("/login")
                        return
                      }
                      setSide("BUY")
                    }}
                    className={`py-2 rounded-lg text-xs font-extrabold flex items-center justify-center gap-1.5 cursor-pointer transition-all ${
                      side === "BUY"
                        ? "bg-[#00d09c] text-zinc-950 shadow-xs"
                        : "text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    <ArrowUpRight className="h-4 w-4" />
                    BUY STOCK
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (isGuest) {
                        navigate("/login")
                        return
                      }
                      setSide("SELL")
                    }}
                    className={`py-2 rounded-lg text-xs font-extrabold flex items-center justify-center gap-1.5 cursor-pointer transition-all ${
                      side === "SELL"
                        ? "bg-rose-500 text-white shadow-xs"
                        : "text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    <ArrowDownRight className="h-4 w-4" />
                    SELL STOCK
                  </button>
                </div>

                <div className="grid grid-cols-2 gap-3 text-xs">
                  <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800">
                    <span className="text-[10px] uppercase font-bold text-slate-400 flex items-center gap-1">
                      <Lock className="h-3 w-3 text-[#00d09c]" />
                      Available Trading Cash
                    </span>
                    <span className="text-sm font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
                      {formatInr(cashBalance)}
                    </span>
                  </div>
                  <div className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800">
                    <span className="text-[10px] uppercase font-bold text-slate-400 block">
                      Owned Shares
                    </span>
                    <span className="text-sm font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
                      {ownedQuantity} shares {avgBuyPrice > 0 ? `@ ${formatInr(avgBuyPrice)}` : ""}
                    </span>
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="flex items-center justify-between text-xs">
                    <label className="font-bold text-slate-700 dark:text-zinc-300">Quantity (Shares)</label>
                    {side === "BUY" ? (
                      <button
                        type="button"
                        onClick={() => setQuantity(String(Math.max(1, maxBuyable)))}
                        className="text-[11px] font-mono text-[#00a87e] dark:text-[#00d09c] hover:underline cursor-pointer"
                      >
                        Max Buyable: {maxBuyable}
                      </button>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setQuantity(String(Math.max(0, ownedQuantity)))}
                        className="text-[11px] font-mono text-rose-500 hover:underline cursor-pointer"
                      >
                        Sell All ({ownedQuantity})
                      </button>
                    )}
                  </div>
                  <input
                    type="number"
                    min="1"
                    step="1"
                    value={quantity}
                    onChange={(e) => setQuantity(e.target.value)}
                    className="w-full px-3.5 py-2.5 rounded-xl bg-slate-50 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 font-mono font-bold text-sm text-slate-900 dark:text-white focus:outline-none focus:ring-2 focus:ring-[#00d09c]/40"
                  />
                </div>

                <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-900/80 border border-slate-200 dark:border-zinc-800 flex items-center justify-between text-xs">
                  <span className="text-slate-500 dark:text-zinc-400 font-semibold">
                    Estimated {side === "BUY" ? "Cost" : "Proceeds"}
                  </span>
                  <span className="text-base font-black font-mono text-slate-900 dark:text-white">
                    {formatInr(estimatedTotal)}
                  </span>
                </div>

                {side === "BUY" && estimatedTotal > cashBalance && (
                  <p className="text-xs text-rose-500 font-medium">
                    Insufficient balance. Your ₹1,00,000 trading capital is locked and cannot be increased.
                  </p>
                )}
                {side === "SELL" && parsedQty > ownedQuantity && (
                  <p className="text-xs text-rose-500 font-medium">
                    You only own {ownedQuantity} shares of this stock.
                  </p>
                )}
                {errorMsg && <p className="text-xs text-rose-500 font-medium">{errorMsg}</p>}

                <button
                  type="submit"
                  disabled={isGuest ? false : !canExecute}
                  className={`w-full py-3 rounded-xl font-extrabold text-sm flex items-center justify-center gap-2 transition-all cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed ${
                    side === "BUY"
                      ? "bg-[#00d09c] hover:bg-[#00b888] text-zinc-950"
                      : "bg-rose-500 hover:bg-rose-600 text-white"
                  }`}
                >
                  <CheckCircle2 className="h-4 w-4" />
                  <span>
                    {isSubmitting
                      ? "Executing Order..."
                      : `${side === "BUY" ? "Confirm Buy" : "Confirm Sell"} · ${parsedQty} ${parsedQty === 1 ? "Share" : "Shares"}`}
                  </span>
                </button>
              </form>
            )
          )}

          {/* TAB 2: TECHNICAL TERMS & INDICATORS */}
          {activeTab === "technicals" && (
            isLoadingDetails ? (
              <div className="py-10 text-center text-xs text-slate-400">Calculating real-time technical indicators...</div>
            ) : details?.technicals ? (
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3 text-xs">
                {[
                  { label: "RSI (14)", value: details.technicals.rsi14 ?? "—", sub: details.technicals.rsiSignal },
                  { label: "SMA (20)", value: details.technicals.sma20 ? formatInr(details.technicals.sma20) : "—", sub: "20-Day Moving Avg" },
                  { label: "SMA (50)", value: details.technicals.sma50 ? formatInr(details.technicals.sma50) : "—", sub: "50-Day Moving Avg" },
                  { label: "EMA (20)", value: details.technicals.ema20 ? formatInr(details.technicals.ema20) : "—", sub: "Exponential MA" },
                  { label: "MACD (12,26)", value: details.technicals.macd ?? "—", sub: (details.technicals.macd ?? 0) >= 0 ? "Positive Crossover" : "Negative Spread" },
                  { label: "ATR (14)", value: details.technicals.atr14 ? formatInr(details.technicals.atr14) : "—", sub: "Daily Volatility" },
                  { label: "Pivot Point", value: formatInr(details.technicals.pivot), sub: `R1: ${formatInr(details.technicals.resistanceR1)}` },
                  { label: "Support (S1)", value: formatInr(details.technicals.supportS1), sub: "Key Support Level" },
                  { label: "52-Week High", value: quote?.high52w ? formatInr(quote.high52w) : "—", sub: "52W Peak" },
                  { label: "52-Week Low", value: quote?.low52w ? formatInr(quote.low52w) : "—", sub: "52W Floor" },
                  { label: "Avg Volume (20D)", value: details.technicals.avgVolume.toLocaleString("en-IN"), sub: "20-Session Avg" },
                  { label: "Trend Signal", value: details.technicals.trendSignal, sub: "SMA Alignment" },
                ].map((item) => (
                  <div
                    key={item.label}
                    className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800 space-y-1"
                  >
                    <span className="text-[10px] uppercase font-bold text-slate-400 block">{item.label}</span>
                    <span className="text-sm font-black font-mono text-slate-900 dark:text-white block">
                      {item.value}
                    </span>
                    <span className="text-[10px] text-slate-500 dark:text-zinc-400 block">{item.sub}</span>
                  </div>
                ))}
              </div>
            ) : (
              <div className="py-8 text-center text-xs text-slate-400">Technical data unavailable for this symbol.</div>
            )
          )}

          {/* TAB 3: MARKET CAP, FUNDAMENTALS & PROFIT STATEMENT */}
          {activeTab === "financials" && (
            <div className="space-y-4">
              {!details?.fundamentals?.available && (
                <div className="p-3.5 rounded-xl bg-amber-500/10 border border-amber-500/30 text-xs text-amber-700 dark:text-amber-300 flex items-start gap-2.5">
                  <Scale className="h-4 w-4 shrink-0 mt-0.5" />
                  <span>
                    Market Cap, P/E Ratio, EPS, and Quarterly Profit Statements are fetched from Twelve Data (<code className="font-mono">/statistics</code> &amp; <code className="font-mono">/income_statement</code>). Add <code className="font-mono">TWELVE_DATA_API_KEY</code> in <code className="font-mono">User Module/backend-node/.env</code> to populate them live.
                  </span>
                </div>
              )}

              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3 text-xs">
                {[
                  { label: "Market Cap", value: formatCompactInr(details?.fundamentals?.marketCap) },
                  { label: "P/E Ratio", value: details?.fundamentals?.peRatio ? `${details.fundamentals.peRatio.toFixed(2)}x` : "—" },
                  { label: "Diluted EPS", value: details?.fundamentals?.eps ? formatInr(details.fundamentals.eps) : "—" },
                  { label: "Price / Book", value: details?.fundamentals?.priceToBook ? `${details.fundamentals.priceToBook.toFixed(2)}x` : "—" },
                  { label: "Profit Margin", value: details?.fundamentals?.profitMargin ? `${(details.fundamentals.profitMargin * 100).toFixed(2)}%` : "—" },
                  { label: "Operating Margin", value: details?.fundamentals?.operatingMargin ? `${(details.fundamentals.operatingMargin * 100).toFixed(2)}%` : "—" },
                  { label: "Return on Equity", value: details?.fundamentals?.roe ? `${(details.fundamentals.roe * 100).toFixed(2)}%` : "—" },
                  { label: "Revenue (TTM)", value: formatCompactInr(details?.fundamentals?.revenueTtm) },
                  { label: "EBITDA", value: formatCompactInr(details?.fundamentals?.ebitda) },
                  { label: "Net Income (TTM)", value: formatCompactInr(details?.fundamentals?.netIncomeTtm) },
                  { label: "Beta", value: details?.fundamentals?.beta ? details.fundamentals.beta.toFixed(2) : "—" },
                  { label: "Dividend Yield", value: details?.fundamentals?.dividendYield ? `${(details.fundamentals.dividendYield * 100).toFixed(2)}%` : "—" },
                ].map((stat) => (
                  <div
                    key={stat.label}
                    className="p-3 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800"
                  >
                    <span className="text-[10px] uppercase font-bold text-slate-400 block">{stat.label}</span>
                    <span className="text-sm font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
                      {stat.value}
                    </span>
                  </div>
                ))}
              </div>

              {/* Financial Performance: 5-Year & Quarterly Side-by-Side Revenue vs Profit Graph */}
              {(() => {
                const rawRows =
                  finPeriod === "yearly"
                    ? details?.annualStatement || []
                    : details?.profitStatement || []
                // Sort chronologically (oldest -> newest) for left-to-right chart
                const chartRows = [...rawRows]
                  .filter((r) => r.fiscalDate)
                  .sort((a, b) => a.fiscalDate.localeCompare(b.fiscalDate))

                const activeIdx =
                  selectedFinIdx !== null && chartRows[selectedFinIdx]
                    ? selectedFinIdx
                    : Math.max(0, chartRows.length - 1)
                const activeRow = chartRows[activeIdx]
                const prevRow = activeIdx > 0 ? chartRows[activeIdx - 1] : null

                const revChangePct =
                  activeRow && prevRow && prevRow.revenue > 0
                    ? ((activeRow.revenue - prevRow.revenue) / prevRow.revenue) * 100
                    : null
                const netChangePct =
                  activeRow && prevRow && prevRow.netIncome !== 0
                    ? ((activeRow.netIncome - prevRow.netIncome) / Math.abs(prevRow.netIncome)) * 100
                    : null

                const maxVal = Math.max(
                  1,
                  ...chartRows.flatMap((r) => [Math.abs(r.revenue || 0), Math.abs(r.netIncome || 0)])
                )

                const formatAxisCr = (val: number) => {
                  const cr = val / 1e7
                  return `${cr.toLocaleString("en-IN", { maximumFractionDigits: 2 })} Cr`
                }

                const formatPeriodLabel = (dateStr: string) => {
                  if (finPeriod === "yearly") return `FY ${dateStr.slice(0, 4)}`
                  const d = new Date(dateStr)
                  if (isNaN(d.getTime())) return dateStr
                  return d.toLocaleDateString("en-US", { month: "short", year: "2-digit" }).replace(" ", " '")
                }

                return (
                  <div className="space-y-3 pt-1">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <h4 className="text-sm font-extrabold text-slate-900 dark:text-white">
                        Financial Performance ({finPeriod === "yearly" ? "5-Year Annual" : "Quarterly"})
                      </h4>

                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => {
                            setFinPeriod("quarterly")
                            setSelectedFinIdx(null)
                          }}
                          className={`px-3 py-1 rounded-full text-xs font-bold border transition-colors cursor-pointer ${
                            finPeriod === "quarterly"
                              ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 border-slate-900 dark:border-white"
                              : "bg-white dark:bg-zinc-900 text-slate-600 dark:text-zinc-400 border-slate-200 dark:border-zinc-800 hover:text-slate-900 dark:hover:text-white"
                          }`}
                        >
                          Quarterly
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setFinPeriod("yearly")
                            setSelectedFinIdx(null)
                          }}
                          className={`px-3 py-1 rounded-full text-xs font-bold border transition-colors cursor-pointer ${
                            finPeriod === "yearly"
                              ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 border-slate-900 dark:border-white"
                              : "bg-white dark:bg-zinc-900 text-slate-600 dark:text-zinc-400 border-slate-200 dark:border-zinc-800 hover:text-slate-900 dark:hover:text-white"
                          }`}
                        >
                          Yearly (5Y)
                        </button>
                      </div>
                    </div>

                    {chartRows.length === 0 ? (
                      <div className="p-5 rounded-xl bg-slate-50 dark:bg-zinc-900/40 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500 text-center">
                        No {finPeriod} revenue &amp; profit history available from API for this symbol.
                      </div>
                    ) : (
                      <div className="p-4 sm:p-5 rounded-2xl bg-slate-50/70 dark:bg-zinc-900/50 border border-slate-200/80 dark:border-zinc-800 space-y-4">
                        {/* Selected Period Revenue & Profit Readout */}
                        {activeRow && (
                          <div className="space-y-1.5">
                            <span className="text-[11px] font-bold uppercase tracking-wider text-slate-400 block">
                              {formatPeriodLabel(activeRow.fiscalDate)}
                            </span>
                            <div className="flex flex-wrap items-center gap-6">
                              <div>
                                <div className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wider text-slate-500 dark:text-zinc-400">
                                  <span className="h-2.5 w-2.5 rounded-xs bg-slate-500 inline-block" />
                                  <span>Revenue</span>
                                </div>
                                <div className="flex items-baseline gap-1.5 mt-0.5">
                                  <span className="text-base sm:text-lg font-black font-mono text-slate-900 dark:text-white">
                                    {formatCompactInr(activeRow.revenue)}
                                  </span>
                                  {revChangePct !== null && (
                                    <span className={`text-xs font-mono font-bold ${revChangePct >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                                      {revChangePct >= 0 ? "+" : ""}
                                      {revChangePct.toFixed(2)}%
                                    </span>
                                  )}
                                </div>
                              </div>

                              <div>
                                <div className="flex items-center gap-1.5 text-[10px] font-bold uppercase tracking-wider text-slate-500 dark:text-zinc-400">
                                  <span className="h-2.5 w-2.5 rounded-xs bg-[#00d09c] inline-block" />
                                  <span>Profit</span>
                                </div>
                                <div className="flex items-baseline gap-1.5 mt-0.5">
                                  <span className="text-base sm:text-lg font-black font-mono text-slate-900 dark:text-white">
                                    {formatCompactInr(activeRow.netIncome)}
                                  </span>
                                  {netChangePct !== null && (
                                    <span className={`text-xs font-mono font-bold ${netChangePct >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                                      {netChangePct >= 0 ? "+" : ""}
                                      {netChangePct.toFixed(2)}%
                                    </span>
                                  )}
                                </div>
                              </div>
                            </div>
                          </div>
                        )}

                        {/* Side-by-Side Paired Bar Chart */}
                        <div className="relative pt-2">
                          <div className="flex items-end gap-2">
                            {/* Bars Plot Area */}
                            <div className="flex-1 relative h-44 border-b border-dashed border-slate-300 dark:border-zinc-700 flex items-end justify-around gap-2 px-2">
                              {/* Horizontal Gridlines */}
                              {[0.25, 0.5, 0.75, 1].map((step) => (
                                <div
                                  key={step}
                                  style={{ bottom: `${step * 100}%` }}
                                  className="absolute left-0 right-0 border-t border-dashed border-slate-200/80 dark:border-zinc-800/80 pointer-events-none"
                                />
                              ))}

                              {chartRows.map((row, idx) => {
                                const isSel = idx === activeIdx
                                const revH = Math.max(4, (Math.abs(row.revenue || 0) / maxVal) * 100)
                                const netH = Math.max(4, (Math.abs(row.netIncome || 0) / maxVal) * 100)
                                const isProfitPos = (row.netIncome || 0) >= 0

                                return (
                                  <button
                                    key={row.fiscalDate + idx}
                                    type="button"
                                    onMouseEnter={() => setSelectedFinIdx(idx)}
                                    onClick={() => setSelectedFinIdx(idx)}
                                    className="relative z-10 flex-1 h-full flex items-end justify-center gap-1.5 sm:gap-2 cursor-pointer group"
                                  >
                                    {/* Revenue Bar */}
                                    <div
                                      style={{ height: `${revH}%` }}
                                      className={`w-5 sm:w-7 rounded-t-md transition-all ${
                                        isSel
                                          ? "bg-slate-600 dark:bg-slate-400"
                                          : "bg-slate-300 dark:bg-zinc-700 group-hover:bg-slate-400 dark:group-hover:bg-zinc-600"
                                      }`}
                                      title={`Revenue: ${formatCompactInr(row.revenue)}`}
                                    />
                                    {/* Profit Bar */}
                                    <div
                                      style={{ height: `${netH}%` }}
                                      className={`w-5 sm:w-7 rounded-t-md transition-all ${
                                        isProfitPos
                                          ? isSel
                                            ? "bg-[#00d09c]"
                                            : "bg-[#00d09c]/45 group-hover:bg-[#00d09c]/75"
                                          : isSel
                                          ? "bg-rose-500"
                                          : "bg-rose-500/45 group-hover:bg-rose-500/75"
                                      }`}
                                      title={`Profit: ${formatCompactInr(row.netIncome)}`}
                                    />
                                  </button>
                                )
                              })}
                            </div>

                            {/* Right-Aligned Y-Axis Scale */}
                            <div className="w-16 h-44 flex flex-col justify-between text-right text-[10px] font-mono text-slate-400 dark:text-zinc-500 shrink-0">
                              <span>{formatAxisCr(maxVal)}</span>
                              <span>{formatAxisCr(maxVal * 0.75)}</span>
                              <span>{formatAxisCr(maxVal * 0.5)}</span>
                              <span>{formatAxisCr(maxVal * 0.25)}</span>
                              <span>0</span>
                            </div>
                          </div>

                          {/* X-Axis Labels */}
                          <div className="flex items-center pr-16 mt-2">
                            <div className="flex-1 flex items-center justify-around gap-2 px-2">
                              {chartRows.map((row, idx) => (
                                <button
                                  key={row.fiscalDate + idx}
                                  type="button"
                                  onClick={() => setSelectedFinIdx(idx)}
                                  className={`flex-1 text-center text-[11px] font-mono cursor-pointer transition-colors ${
                                    idx === activeIdx
                                      ? "font-extrabold text-slate-900 dark:text-white"
                                      : "text-slate-400 dark:text-zinc-500 hover:text-slate-700 dark:hover:text-zinc-300"
                                  }`}
                                >
                                  {formatPeriodLabel(row.fiscalDate)}
                                </button>
                              ))}
                            </div>
                          </div>
                        </div>
                      </div>
                    )}
                  </div>
                )
              })()}

              {/* Profit Statement Table */}
              <div className="space-y-2">
                <h4 className="text-xs font-extrabold uppercase tracking-wider text-slate-500 dark:text-zinc-400">
                  {finPeriod === "yearly" ? "Annual Profit & Loss Statement" : "Quarterly Profit & Loss Statement"}
                </h4>
                {(() => {
                  const tableRows = finPeriod === "yearly" ? (details?.annualStatement || []) : (details?.profitStatement || [])
                  return tableRows.length > 0 ? (
                    <div className="overflow-x-auto rounded-xl border border-slate-200 dark:border-zinc-800">
                      <table className="w-full text-left border-collapse text-xs">
                        <thead>
                          <tr className="bg-slate-50 dark:bg-zinc-900 border-b border-slate-200 dark:border-zinc-800 text-[10px] uppercase text-slate-500">
                            <th className="py-2.5 px-3">{finPeriod === "yearly" ? "Fiscal Year" : "Quarter"}</th>
                            <th className="py-2.5 px-3 text-right">Revenue</th>
                            <th className="py-2.5 px-3 text-right">Gross Profit</th>
                            <th className="py-2.5 px-3 text-right">Operating Income</th>
                            <th className="py-2.5 px-3 text-right">Net Profit</th>
                            <th className="py-2.5 px-3 text-right">EPS</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-slate-100 dark:divide-zinc-800/60 font-mono">
                          {tableRows.map((row, idx) => (
                            <tr key={idx}>
                              <td className="py-2.5 px-3 font-bold text-slate-900 dark:text-white">{row.fiscalDate}</td>
                              <td className="py-2.5 px-3 text-right">{formatCompactInr(row.revenue)}</td>
                              <td className="py-2.5 px-3 text-right">{formatCompactInr(row.grossProfit)}</td>
                              <td className="py-2.5 px-3 text-right">{formatCompactInr(row.operatingIncome)}</td>
                              <td className="py-2.5 px-3 text-right font-bold text-emerald-600 dark:text-[#00d09c]">
                                {formatCompactInr(row.netIncome)}
                              </td>
                              <td className="py-2.5 px-3 text-right">{row.eps ? formatInr(row.eps) : "—"}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  ) : (
                    <div className="p-4 rounded-xl bg-slate-50 dark:bg-zinc-900/40 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500 text-center">
                      No statement rows returned for this period.
                    </div>
                  )
                })()}
              </div>
            </div>
          )}

          {/* TAB 4: LIVE MARKET NEWS */}
          {activeTab === "news" && (
            <div className="space-y-2.5">
              {isLoadingDetails ? (
                <div className="py-8 text-center text-xs text-slate-400">Loading latest stock news...</div>
              ) : details?.news && details.news.length > 0 ? (
                details.news.map((item) => (
                  <a
                    key={item.uuid}
                    href={item.link}
                    target="_blank"
                    rel="noreferrer"
                    className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-slate-200/80 dark:border-zinc-800 hover:border-[#00d09c]/50 transition-all flex items-start justify-between gap-3 group"
                  >
                    <div className="space-y-1 min-w-0">
                      <h5 className="text-xs sm:text-sm font-bold text-slate-900 dark:text-white group-hover:text-[#00d09c] transition-colors leading-snug">
                        {item.title}
                      </h5>
                      <div className="flex items-center gap-2 text-[11px] text-slate-500 dark:text-zinc-400 font-mono">
                        <span>{item.publisher}</span>
                        {item.publishedAt && (
                          <>
                            <span>•</span>
                            <span>{new Date(item.publishedAt).toLocaleString()}</span>
                          </>
                        )}
                      </div>
                    </div>
                    <ExternalLink className="h-4 w-4 text-slate-400 group-hover:text-[#00d09c] shrink-0 mt-0.5" />
                  </a>
                ))
              ) : (
                <div className="py-8 text-center text-xs text-slate-400">
                  No recent news headlines found for {quote?.name || symbol}.
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
