import React, { useState, useMemo, useEffect, useCallback } from "react"
import { useNavigate, useSearchParams } from "react-router"
import { useQuery } from "@tanstack/react-query"
import { springApi } from "../../services/api/client"
import { useAuthStore } from "../../stores/auth-store"
import { MarketIndicesTicker } from "../../components/market/MarketIndicesTicker"
import { type StockTableItem } from "../../components/market/StockScreenerTable"
import { StockTickerGrid, type LiveIndianStockQuote } from "../../components/market/StockTickerGrid"
import { OwnedStocksPanel, type StockHoldingItem } from "../../components/market/OwnedStocksPanel"
import { AppErrorBoundary } from "../../components/common/AppErrorBoundary"
import { MarketStockIndexView } from "../../components/market/MarketStockIndexView"
import { MarketToolsPanel } from "../../components/market/MarketToolsPanel"
import { StockLogo } from "../../components/market/StockLogo"
import {
  BarChart3,
  CheckCircle2,
  RefreshCw,
  Eye,
  Briefcase,
  FileCheck,
  Bookmark,
  Layers,
  TrendingUp,
  TrendingDown,
  ArrowUpRight,
  ArrowDownRight,
  Sparkles,
  Lock,
  Star,
  Trash2,
} from "lucide-react"

interface TradingWalletData {
  userId: string
  initialGrant: number
  cashBalance: number
  locked: boolean
  currency: string
}

interface TradeOrderItem {
  _id: string
  orderNumber: string
  symbol: string
  name: string
  exchange: string
  side: "BUY" | "SELL"
  quantity: number
  price: number
  totalAmount: number
  realizedPnl: number
  status: string
  createdAt: string
}

interface RecentLiveStock {
  symbol: string
  displaySymbol: string
  name: string
  logoUrl?: string
  price: number
  changePercent: number
  isPositive: boolean
}

const RECENT_LIVE_STOCKS_KEY = "wq_recent_live_stocks"
const WATCHLIST_KEY = "portfolio_stock_watchlist"

function formatInr(val: number) {
  return `₹${Number(val || 0).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

export default function MarketsPage() {
  const navigate = useNavigate()
  const { user, isAuthenticated } = useAuthStore()
  const isGuest = !isAuthenticated || !user
  const [searchParams, setSearchParams] = useSearchParams()

  const tabParam = searchParams.get("tab")
  const activeNavTab: "screener" | "index" | "positions" | "orders" | "watchlist" = useMemo(() => {
    if (!tabParam || tabParam === "screener" || tabParam === "search") return "screener"
    if (tabParam === "index") return "index"
    if (tabParam === "positions" || tabParam === "holding" || tabParam === "holdings") return "positions"
    if (tabParam === "orders" || tabParam === "order") return "orders"
    if (tabParam === "watchlist" || tabParam === "my_watchlist" || tabParam === "all_watchlist") return "watchlist"
    return "screener"
  }, [tabParam])

  const handleTabChange = (newTab: string) => {
    const nextParams = new URLSearchParams(searchParams)
    if (newTab === "screener") {
      nextParams.delete("tab")
    } else {
      nextParams.set("tab", newTab)
    }
    setSearchParams(nextParams)
  }

  const [toastMessage, setToastMessage] = useState<string | null>(null)
  const [orderFilter, setOrderFilter] = useState<"ALL" | "BUY" | "SELL">("ALL")

  // Watchlist persisted strictly in localStorage (zero fake defaults)
  const [watchlist, setWatchlist] = useState<string[]>(() => {
    if (typeof window === "undefined") return []
    try {
      const raw = localStorage.getItem(WATCHLIST_KEY)
      const parsed = raw ? JSON.parse(raw) : []
      return Array.isArray(parsed) ? parsed : []
    } catch {
      return []
    }
  })

  useEffect(() => {
    if (typeof window !== "undefined") {
      try {
        localStorage.setItem(WATCHLIST_KEY, JSON.stringify(watchlist))
      } catch {}
    }
  }, [watchlist])

  // Recently viewed live stocks (only real stocks user actually clicked)
  const [recentStocks, setRecentStocks] = useState<RecentLiveStock[]>(() => {
    if (typeof window === "undefined") return []
    try {
      const raw = localStorage.getItem(RECENT_LIVE_STOCKS_KEY)
      const parsed = raw ? JSON.parse(raw) : []
      return Array.isArray(parsed) ? parsed : []
    } catch {
      return []
    }
  })

  const triggerToast = useCallback((msg: string) => {
    setToastMessage(msg)
    setTimeout(() => setToastMessage(null), 3500)
  }, [])

  // 1. Live Indian Stocks from /api/node/stocks (for Index, Movers, & Watchlist)
  const {
    data: liveStocks = [],
    isLoading: isStocksLoading,
    refetch: refetchStocks,
  } = useQuery<LiveIndianStockQuote[]>({
    queryKey: ["node-stocks-all"],
    queryFn: async () => {
      const res = await springApi.get("/stocks?page=1&limit=24")
      return res.data?.data || []
    },
    refetchInterval: 15_000,
    staleTime: 5_000,
  })

  // 2. Live Watchlist Quotes (for any watchlisted symbols not in top 24)
  const { data: watchlistQuotes = [], refetch: refetchWatchlistQuotes } = useQuery<LiveIndianStockQuote[]>({
    queryKey: ["node-stocks-watchlist", watchlist.join(",")],
    queryFn: async () => {
      if (watchlist.length === 0) return []
      const res = await springApi.get(`/stocks?symbols=${encodeURIComponent(watchlist.join(","))}`)
      return res.data?.data || []
    },
    enabled: watchlist.length > 0,
    refetchInterval: 15_000,
    staleTime: 5_000,
  })

  // 3. Locked ₹1,00,000 Trading Wallet & Holdings
  const {
    data: walletPayload,
    isLoading: isWalletLoading,
    refetch: refetchWallet,
  } = useQuery<{ wallet: TradingWalletData; holdings: StockHoldingItem[]; ordersCount: number }>({
    queryKey: ["node-trading-wallet"],
    queryFn: async () => {
      const res = await springApi.get("/trading/wallet")
      return res.data?.data
    },
    enabled: !isGuest,
    staleTime: 5_000,
  })

  // 4. Real Executed Buy/Sell Orders
  const {
    data: tradeOrders = [],
    isLoading: isOrdersLoading,
    refetch: refetchOrders,
  } = useQuery<TradeOrderItem[]>({
    queryKey: ["node-trading-orders"],
    queryFn: async () => {
      const res = await springApi.get("/trading/orders")
      return res.data?.data || []
    },
    enabled: !isGuest,
    staleTime: 5_000,
  })

  const wallet: TradingWalletData = walletPayload?.wallet || {
    userId: "default",
    initialGrant: 100000,
    cashBalance: 100000,
    locked: true,
    currency: "INR",
  }
  const holdings: StockHoldingItem[] = walletPayload?.holdings || []

  const liveQuotesMap = useMemo(() => {
    const map: Record<string, LiveIndianStockQuote> = {}
    for (const q of [...liveStocks, ...watchlistQuotes]) {
      if (q?.symbol) map[q.symbol.toUpperCase()] = q
    }
    return map
  }, [liveStocks, watchlistQuotes])

  const handleToggleWatchlist = (sym: string) => {
    if (isGuest) {
      navigate("/login")
      return
    }
    const norm = sym.trim().toUpperCase()
    setWatchlist((prev) => {
      const exists = prev.includes(norm)
      triggerToast(exists ? `Removed ${norm} from Watchlist` : `Added ${norm} to Watchlist`)
      return exists ? prev.filter((s) => s !== norm) : [norm, ...prev]
    })
  }

  const recordAndOpenTrade = (sym: string, side: "BUY" | "SELL" = "BUY") => {
    const norm = sym.trim().toUpperCase()
    const q = liveQuotesMap[norm]
    const entry: RecentLiveStock = {
      symbol: norm,
      displaySymbol: q?.displaySymbol || norm.replace(/\.(NS|BO)$/i, ""),
      name: q?.name || norm,
      logoUrl: q?.logoUrl,
      price: q?.price || 0,
      changePercent: q?.changePercent || 0,
      isPositive: q ? q.isPositive : true,
    }
    setRecentStocks((prev) => {
      const next = [entry, ...prev.filter((r) => r.symbol !== norm)].slice(0, 8)
      if (typeof window !== "undefined") {
        try {
          localStorage.setItem(RECENT_LIVE_STOCKS_KEY, JSON.stringify(next))
        } catch {}
      }
      return next
    })
    navigate(`/markets/${encodeURIComponent(norm)}?side=${side}`)
  }

  // Convert live API quotes into StockTableItem for MarketStockIndexView & Movers
  const stockItems: StockTableItem[] = useMemo(() => {
    return liveStocks.map((q) => ({
      id: q.symbol,
      ticker: q.symbol,
      name: q.name,
      shortName: q.displaySymbol || q.symbol.replace(/\.(NS|BO)$/i, ""),
      sector: q.sector || q.exchange || "NSE",
      exchangeTier: q.currency === "INR" ? "NSE Equity (₹)" : `${q.exchange} (${q.currency})`,
      logoColor: q.isPositive ? "bg-emerald-600" : "bg-rose-600",
      logoUrl: q.logoUrl,
      valuation: q.volume ? `${(q.volume / 1e5).toFixed(1)}L Vol` : "Live",
      valuationNum: (q.price || 0) * (q.volume || 1),
      price: q.price,
      changeAmount: q.change,
      changePercent: q.changePercent,
      isPositive: q.isPositive,
      dayLow: q.low,
      dayHigh: q.high,
      low52w: q.low52w || q.low,
      high52w: q.high52w || q.high,
      volume: q.volume,
      volumeStr: q.volume.toLocaleString("en-IN"),
      marketCap: `Vol ${q.volume.toLocaleString("en-IN")}`,
    }))
  }, [liveStocks])

  const topGainers = useMemo(
    () => [...stockItems].filter((s) => s.changePercent > 0).sort((a, b) => b.changePercent - a.changePercent).slice(0, 5),
    [stockItems]
  )
  const topLosers = useMemo(
    () => [...stockItems].filter((s) => s.changePercent < 0).sort((a, b) => a.changePercent - b.changePercent).slice(0, 5),
    [stockItems]
  )
  const highs52w = useMemo(
    () =>
      [...stockItems]
        .sort((a, b) => (b.price / (b.high52w || b.price || 1)) - (a.price / (a.high52w || a.price || 1)))
        .slice(0, 5),
    [stockItems]
  )
  const lows52w = useMemo(
    () =>
      [...stockItems]
        .sort((a, b) => (a.price / (a.low52w || a.price || 1)) - (b.price / (b.low52w || b.price || 1)))
        .slice(0, 5),
    [stockItems]
  )

  const trendingStocks = useMemo(
    () => [...stockItems].sort((a, b) => (b.volume || 0) - (a.volume || 0)).slice(0, 5),
    [stockItems]
  )

  const fieldPerformance = useMemo(() => {
    const grouped: Record<string, { sumPct: number; count: number; gainers: number; losers: number }> = {}
    for (const s of stockItems) {
      const field = s.sector || "Equities"
      if (!grouped[field]) grouped[field] = { sumPct: 0, count: 0, gainers: 0, losers: 0 }
      grouped[field].sumPct += s.changePercent || 0
      grouped[field].count += 1
      if (s.changePercent >= 0) grouped[field].gainers += 1
      else grouped[field].losers += 1
    }

    return Object.entries(grouped)
      .map(([field, stats]) => ({
        field,
        avgPct: stats.count > 0 ? stats.sumPct / stats.count : 0,
        count: stats.count,
        gainers: stats.gainers,
        losers: stats.losers,
      }))
      .sort((a, b) => b.avgPct - a.avgPct)
  }, [stockItems])

  const marketMoverCards = useMemo(
    () => [
      {
        key: "gainers",
        title: "Today's Top Gainers (NSE)",
        badge: topGainers.length > 0 ? `+${topGainers.length} Gainers` : null,
        emptyText: "No stock gains recorded right now.",
        items: topGainers,
        icon: ArrowUpRight,
        iconBoxClass: "bg-emerald-500/10 text-emerald-600 dark:text-emerald-400",
        badgeClass: "text-emerald-700 dark:text-emerald-400 bg-emerald-50 dark:bg-emerald-500/10 border-emerald-200 dark:border-emerald-500/20",
        hoverTextClass: "group-hover:text-emerald-600 dark:group-hover:text-[#00d09c]",
        primaryClass: "text-emerald-600 dark:text-[#00d09c]",
        secondaryClass: "text-emerald-700/90 dark:text-emerald-400/80",
        getPrimaryMetric: (s: StockTableItem) => `+${s.changePercent.toFixed(2)}%`,
        getSecondaryMetric: (s: StockTableItem) => `+₹${Math.abs(s.changeAmount).toFixed(2)}`,
      },
      {
        key: "losers",
        title: "Today's Top Losers (NSE)",
        badge: topLosers.length > 0 ? `${topLosers.length} Decliners` : null,
        emptyText: "No stock pullbacks recorded right now.",
        items: topLosers,
        icon: TrendingDown,
        iconBoxClass: "bg-rose-500/10 text-rose-600 dark:text-rose-400",
        badgeClass: "text-rose-700 dark:text-rose-400 bg-rose-50 dark:bg-rose-500/10 border-rose-200 dark:border-rose-500/20",
        hoverTextClass: "group-hover:text-rose-600 dark:group-hover:text-rose-400",
        primaryClass: "text-rose-600 dark:text-rose-400",
        secondaryClass: "text-rose-700/90 dark:text-rose-400/80",
        getPrimaryMetric: (s: StockTableItem) => `${s.changePercent.toFixed(2)}%`,
        getSecondaryMetric: (s: StockTableItem) => `-₹${Math.abs(s.changeAmount).toFixed(2)}`,
      },
      {
        key: "52w_high",
        title: "Near 52W High (NSE)",
        badge: highs52w.length > 0 ? "52W Peak" : null,
        emptyText: "Loading 52-week high data...",
        items: highs52w,
        icon: Sparkles,
        iconBoxClass: "bg-purple-500/10 text-purple-600 dark:text-purple-400",
        badgeClass: "text-purple-700 dark:text-purple-400 bg-purple-50 dark:bg-purple-500/10 border-purple-200 dark:border-purple-500/20",
        hoverTextClass: "group-hover:text-purple-600 dark:group-hover:text-purple-400",
        primaryClass: "text-purple-600 dark:text-purple-400",
        secondaryClass: "text-purple-700/80 dark:text-purple-400/80",
        getPrimaryMetric: (s: StockTableItem) => formatInr(s.price),
        getSecondaryMetric: (s: StockTableItem) => `52W H: ₹${s.high52w.toFixed(2)}`,
      },
      {
        key: "52w_low",
        title: "Near 52W Low (NSE)",
        badge: lows52w.length > 0 ? "52W Support" : null,
        emptyText: "Loading 52-week low data...",
        items: lows52w,
        icon: BarChart3,
        iconBoxClass: "bg-amber-500/10 text-amber-600 dark:text-amber-400",
        badgeClass: "text-amber-700 dark:text-amber-400 bg-amber-50 dark:bg-amber-500/10 border-amber-200 dark:border-amber-500/20",
        hoverTextClass: "group-hover:text-amber-600 dark:group-hover:text-amber-400",
        primaryClass: "text-amber-600 dark:text-amber-400",
        secondaryClass: "text-amber-700/80 dark:text-amber-400/80",
        getPrimaryMetric: (s: StockTableItem) => formatInr(s.price),
        getSecondaryMetric: (s: StockTableItem) => `52W L: ₹${s.low52w.toFixed(2)}`,
      },
    ],
    [topGainers, topLosers, highs52w, lows52w]
  )

  const filteredOrders = useMemo(() => {
    if (orderFilter === "ALL") return tradeOrders
    return tradeOrders.filter((o) => o.side === orderFilter)
  }, [tradeOrders, orderFilter])

  return (
    <div className="min-h-screen bg-[#f8fafc] dark:bg-black text-slate-900 dark:text-white pb-20">
      {/* Live Indian Benchmark Indices Ticker (NIFTY 50, SENSEX, NIFTY BANK, NIFTY IT) */}
      <div className="sticky top-16 z-30 bg-[#f8fafc]/95 dark:bg-black/95 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-1">
          <MarketIndicesTicker />
        </div>
      </div>

      {/* Toast Notification */}
      {toastMessage && (
        <div className="fixed bottom-6 right-6 z-50 px-4 py-3 rounded-xl bg-slate-900 dark:bg-zinc-900 text-white text-xs font-semibold shadow-2xl border border-slate-700 flex items-center gap-2.5">
          <CheckCircle2 className="h-4 w-4 text-[#00d09c]" />
          <span>{toastMessage}</span>
        </div>
      )}

      {/* Main Content Container */}
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 pt-1.5 space-y-3">
        {/* Divider line above tabs */}
        <div className="w-full border-t border-slate-200 dark:border-white/25" />

        {/* Navigation Tabs */}
        <div className="p-0 bg-transparent border-0 shadow-none sm:bg-white sm:dark:bg-zinc-900/60 sm:p-1 sm:rounded-2xl sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/80 sm:shadow-xs">
          <div className="flex items-center gap-1 overflow-x-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
            {[
              { id: "screener", label: "Stocks Home", icon: BarChart3, count: liveStocks.length },
              { id: "index", label: "Index", icon: Layers, count: stockItems.length },
              { id: "positions", label: "Holding", icon: Briefcase, count: holdings.length },
              { id: "orders", label: "Market Orders", icon: FileCheck, count: tradeOrders.length },
              { id: "watchlist", label: "Watchlist", icon: Bookmark, count: watchlist.length },
            ].map((tab) => {
              const isActive = activeNavTab === tab.id
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => handleTabChange(tab.id)}
                  className={`shrink-0 whitespace-nowrap px-2.5 py-1.5 rounded-lg text-[11px] sm:text-xs font-semibold transition-all cursor-pointer flex items-center gap-1.5 ${
                    isActive
                      ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 shadow-xs font-bold"
                      : "text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white hover:bg-slate-200/60 dark:hover:bg-zinc-800/60"
                  }`}
                >
                  <tab.icon className={`h-3.5 w-3.5 ${isActive ? "text-[#00d09c]" : "text-slate-400 dark:text-zinc-500"}`} />
                  <span>{tab.label}</span>
                  {tab.count > 0 && (
                    <span
                      className={`px-1.5 py-0.5 rounded-full text-[9px] font-bold ${
                        isActive
                          ? "bg-emerald-500/20 text-[#00d09c]"
                          : "bg-slate-200/80 dark:bg-zinc-800 text-slate-600 dark:text-zinc-400"
                      }`}
                    >
                      {tab.count}
                    </span>
                  )}
                </button>
              )
            })}
          </div>
        </div>

        {/* 1. TAB: STOCK SCREENER */}
        {activeNavTab === "screener" && (
          <div className="space-y-3 sm:space-y-5">
            {/* Recently Viewed Live Stocks */}
            {recentStocks.length > 0 && (
              <div className="p-0 bg-transparent border-0 shadow-none sm:p-3.5 sm:bg-white sm:dark:bg-zinc-900/40 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/60 sm:rounded-2xl sm:shadow-xs space-y-1.5 sm:space-y-2">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="h-5 w-5 rounded-md bg-emerald-500/10 flex items-center justify-center">
                      <Eye className="h-3 w-3 text-emerald-600 dark:text-emerald-400" />
                    </div>
                    <h3 className="text-xs font-bold text-slate-900 dark:text-white">
                      Recently Viewed Stocks
                    </h3>
                  </div>
                  <span className="text-[10px] font-semibold text-slate-500 dark:text-zinc-400">
                    {recentStocks.length} Tracked
                  </span>
                </div>

                <div className="grid grid-cols-5 sm:grid-cols-6 md:grid-cols-8 gap-1 sm:gap-2 py-0.5">
                  {recentStocks.map((stk, idx) => {
                    const liveQ = liveQuotesMap[stk.symbol.toUpperCase()]
                    const pct = liveQ ? liveQ.changePercent : stk.changePercent
                    const isPos = liveQ ? liveQ.isPositive : stk.isPositive

                    return (
                      <button
                        key={stk.symbol}
                        type="button"
                        onClick={() => recordAndOpenTrade(stk.symbol, "BUY")}
                        className={`${idx >= 5 ? "hidden sm:flex" : "flex"} flex-col items-center justify-center p-1 sm:p-1.5 rounded-xl hover:bg-slate-100/80 dark:hover:bg-zinc-800/60 border-0 transition-all text-center group cursor-pointer w-full`}
                      >
                        <StockLogo
                          symbol={stk.symbol}
                          logoUrl={liveQ?.logoUrl || stk.logoUrl}
                          shortName={stk.displaySymbol}
                          logoColor="bg-indigo-600"
                          sizeClass="h-8 w-8 sm:h-9 sm:w-9"
                          textClass="text-[10px]"
                          roundedClass="rounded-full"
                          className="mb-1 group-hover:scale-105 transition-transform"
                        />
                        <span className="font-bold text-slate-900 dark:text-zinc-200 text-[10px] sm:text-[11px] truncate w-full group-hover:text-emerald-600 dark:group-hover:text-[#00d09c]">
                          {stk.displaySymbol}
                        </span>
                        <span className={`text-[10px] sm:text-[11px] font-extrabold mt-0.5 ${isPos ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-500"}`}>
                          {pct >= 0 ? "+" : ""}
                          {pct.toFixed(2)}%
                        </span>
                      </button>
                    )
                  })}
                </div>
              </div>
            )}

            {/* Trending Stocks (between Recently Viewed and Today's Top Gainers) */}
            {trendingStocks.length > 0 && (
              <div className="pt-3 border-t border-slate-200 dark:border-white/15 space-y-2">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="h-5 w-5 rounded-md bg-emerald-500/10 flex items-center justify-center">
                      <TrendingUp className="h-3.5 w-3.5 text-emerald-600 dark:text-[#00d09c]" />
                    </div>
                    <h3 className="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">
                      Trending Stocks (NSE)
                    </h3>
                  </div>
                  <span className="text-[10px] font-bold px-2 py-0.5 rounded-full text-emerald-700 dark:text-[#00d09c] bg-emerald-50 dark:bg-emerald-500/10">
                    High Volume
                  </span>
                </div>

                <div className="grid grid-cols-5 gap-1.5 sm:gap-2">
                  {trendingStocks.map((item) => {
                    const pct = Number(item.changePercent || 0)
                    const isPos = pct >= 0
                    return (
                      <button
                        key={item.ticker}
                        type="button"
                        title={`${item.shortName} (${item.name})`}
                        onClick={() => recordAndOpenTrade(item.ticker, "BUY")}
                        className="flex flex-col items-center justify-center p-1.5 rounded-xl hover:bg-slate-100/80 dark:hover:bg-zinc-800/60 transition-all text-center group cursor-pointer"
                      >
                        <StockLogo
                          symbol={item.ticker}
                          logoUrl={item.logoUrl}
                          shortName={item.shortName}
                          logoColor={item.logoColor}
                          sizeClass="h-8 w-8 sm:h-9 sm:w-9"
                          textClass="text-[10px] sm:text-xs"
                          roundedClass="rounded-full"
                          className="mb-1 group-hover:scale-105 transition-transform"
                        />
                        <span className={`text-[10px] sm:text-[11px] font-extrabold font-mono ${isPos ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-500"}`}>
                          {isPos ? "+" : ""}
                          {pct.toFixed(2)}%
                        </span>
                      </button>
                    )
                  })}
                </div>
              </div>
            )}

            {/* Field Growth & Loss */}
            {fieldPerformance.length > 0 && (
              <div className="pt-3 border-t border-slate-200 dark:border-white/15 pb-3 border-b border-slate-200 dark:border-white/15 space-y-2">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2">
                    <div className="h-5 w-5 rounded-md bg-indigo-500/10 flex items-center justify-center">
                      <BarChart3 className="h-3.5 w-3.5 text-indigo-500" />
                    </div>
                    <h3 className="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">
                      Field Growth &amp; Loss
                    </h3>
                  </div>
                  <span className="text-[10px] font-semibold text-slate-500 dark:text-zinc-400">
                    {fieldPerformance.length} Sectors
                  </span>
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 gap-2">
                  {fieldPerformance.map((fp) => {
                    const isGrowth = fp.avgPct >= 0
                    return (
                      <div
                        key={fp.field}
                        className="px-3 py-2 rounded-xl bg-slate-100/90 dark:bg-zinc-900/70 flex items-center justify-between gap-2 min-w-0"
                      >
                        <div className="min-w-0">
                          <span className="text-[11px] font-bold text-slate-900 dark:text-white block truncate" title={fp.field}>
                            {fp.field}
                          </span>
                          <span className="text-[9px] text-slate-500 dark:text-zinc-400 block">
                            {fp.gainers}↑ · {fp.losers}↓
                          </span>
                        </div>
                        <span
                          className={`shrink-0 text-[11px] font-extrabold font-mono px-1.5 py-0.5 rounded-full ${
                            isGrowth
                              ? "text-emerald-700 dark:text-[#00d09c] bg-emerald-500/15"
                              : "text-rose-700 dark:text-rose-400 bg-rose-500/15"
                          }`}
                        >
                          {isGrowth ? "+" : ""}
                          {fp.avgPct.toFixed(2)}%
                        </span>
                      </div>
                    )
                  })}
                </div>
              </div>
            )}

            {/* Live Market Movers (Strictly computed from real API quotes) */}
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              {marketMoverCards.map((card, cardIdx) => {
                const Icon = card.icon
                const isLast = cardIdx === marketMoverCards.length - 1
                return (
                  <div
                    key={card.key}
                    className={`p-0 bg-transparent border-0 shadow-none sm:p-4 sm:bg-white sm:dark:bg-zinc-900/40 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/60 sm:rounded-2xl sm:shadow-xs space-y-3 ${
                      !isLast ? "border-b border-slate-200 dark:border-white/15 pb-4 sm:border-b" : ""
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <div className={`h-6 w-6 rounded-md flex items-center justify-center ${card.iconBoxClass}`}>
                          <Icon className="h-3.5 w-3.5" />
                        </div>
                        <h3 className="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">
                          {card.title}
                        </h3>
                      </div>
                      {card.badge && (
                        <span className={`text-[10px] font-bold px-2 py-0.5 rounded-full border ${card.badgeClass}`}>
                          {card.badge}
                        </span>
                      )}
                    </div>

                    {card.items.length === 0 ? (
                      <div className="p-4 text-center rounded-xl bg-slate-50 dark:bg-zinc-900/60 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500">
                        {card.emptyText}
                      </div>
                    ) : (
                      <div className="grid grid-cols-5 gap-1.5 sm:gap-2">
                        {card.items.map((item) => {
                          const pct = Number(item.changePercent || 0)
                          const isPos = pct >= 0
                          return (
                            <button
                              key={item.ticker}
                              type="button"
                              title={`${item.shortName} (${item.name})`}
                              onClick={() => recordAndOpenTrade(item.ticker, "BUY")}
                              className="flex flex-col items-center justify-center p-1.5 rounded-xl hover:bg-slate-100/80 dark:hover:bg-zinc-800/60 transition-all text-center group cursor-pointer"
                            >
                              <StockLogo
                                symbol={item.ticker}
                                logoUrl={item.logoUrl}
                                shortName={item.shortName}
                                logoColor={item.logoColor}
                                sizeClass="h-8 w-8 sm:h-9 sm:w-9"
                                textClass="text-[10px] sm:text-xs"
                                roundedClass="rounded-full"
                                className="mb-1 group-hover:scale-105 transition-transform"
                              />
                              <span className={`text-[10px] sm:text-[11px] font-extrabold font-mono ${isPos ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-500"}`}>
                                {isPos ? "+" : ""}
                                {pct.toFixed(2)}%
                              </span>
                            </button>
                          )
                        })}
                      </div>
                    )}
                  </div>
                )
              })}
            </div>

            {/* Market Tools (Returns Calculator, P&L, Target/SL, CAGR) */}
            <MarketToolsPanel />
          </div>
        )}

        {/* 2. TAB: MARKET INDICES & INDEX */}
        {activeNavTab === "index" && (
          <AppErrorBoundary
            title="Equities Index Error"
            fallbackMessage="An error occurred while loading the equities index."
          >
            <MarketStockIndexView
              stocks={stockItems}
              watchlist={watchlist}
              onToggleWatchlist={handleToggleWatchlist}
              onSelectStock={(sym) => recordAndOpenTrade(sym, "BUY")}
            />
          </AppErrorBoundary>
        )}

        {/* 3. TAB: STOCK HOLDINGS (LOCKED ₹1,00,000 WALLET + LIVE P&L + BUY/SELL) */}
        {activeNavTab === "positions" && (
          <AppErrorBoundary
            title="Stock Holdings Error"
            fallbackMessage="An error occurred while loading stock holdings."
          >
            <OwnedStocksPanel
              holdings={holdings}
              cashBalance={wallet.cashBalance}
              initialGrant={wallet.initialGrant}
              isLoading={isWalletLoading}
              onRefresh={refetchWallet}
              onSelectStock={(sym) => recordAndOpenTrade(sym, "BUY")}
              onTradeStock={(sym, side) => recordAndOpenTrade(sym, side)}
            />
          </AppErrorBoundary>
        )}

        {/* 4. TAB: MARKET ORDERS (REAL BUY/SELL EXECUTION HISTORY) */}
        {activeNavTab === "orders" && (
          <div className="p-0 bg-transparent border-0 shadow-none sm:p-5 sm:rounded-2xl sm:bg-white sm:dark:bg-zinc-900/40 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/60 sm:shadow-xs space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pb-3 border-b border-slate-100 dark:border-zinc-800">
              <div>
                <h3 className="text-sm font-extrabold text-slate-900 dark:text-white flex items-center gap-2">
                  <FileCheck className="h-4 w-4 text-[#00d09c]" />
                  <span>Executed Stock Orders</span>
                </h3>
                <p className="text-[11px] text-slate-500 dark:text-zinc-400">
                  Real-time Buy &amp; Sell executions settled against your locked ₹1,00,000 trading wallet
                </p>
              </div>

              <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 text-xs">
                {(["ALL", "BUY", "SELL"] as const).map((f) => (
                  <button
                    key={f}
                    type="button"
                    onClick={() => setOrderFilter(f)}
                    className={`px-3 py-1 rounded-lg font-bold cursor-pointer transition-colors ${
                      orderFilter === f
                        ? "bg-white dark:bg-zinc-800 text-slate-900 dark:text-white shadow-2xs"
                        : "text-slate-500 hover:text-slate-900 dark:hover:text-white"
                    }`}
                  >
                    {f}
                  </button>
                ))}
              </div>
            </div>

            {isOrdersLoading ? (
              <div className="py-10 text-center text-xs text-slate-400">Loading executed orders...</div>
            ) : filteredOrders.length === 0 ? (
              <div className="p-8 text-center rounded-xl bg-slate-50 dark:bg-zinc-950/40 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500 dark:text-zinc-400">
                No executed orders yet. Buy or sell any Indian NSE/BSE stock to see your settlement audit trail here.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left border-collapse text-xs">
                  <thead>
                    <tr className="border-b border-slate-200/80 dark:border-zinc-800 text-[10px] uppercase tracking-wider text-slate-500 dark:text-zinc-400">
                      <th className="py-2.5 px-3">Order ID</th>
                      <th className="py-2.5 px-3">Side</th>
                      <th className="py-2.5 px-3">Stock</th>
                      <th className="py-2.5 px-3 text-right">Qty @ Price</th>
                      <th className="py-2.5 px-3 text-right">Total</th>
                      <th className="py-2.5 px-3 text-right">Realized P&amp;L</th>
                      <th className="py-2.5 px-3 text-right">Time</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 dark:divide-zinc-800/60">
                    {filteredOrders.map((ord) => (
                      <tr key={ord._id} className="hover:bg-slate-50 dark:hover:bg-zinc-800/40 transition-colors">
                        <td className="py-3 px-3 font-mono text-[11px] text-slate-500">{ord.orderNumber}</td>
                        <td className="py-3 px-3">
                          <span
                            className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-md text-[10px] font-extrabold ${
                              ord.side === "BUY"
                                ? "bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c]"
                                : "bg-rose-500/10 text-rose-600 dark:text-rose-400"
                            }`}
                          >
                            {ord.side === "BUY" ? <ArrowUpRight className="h-3 w-3" /> : <ArrowDownRight className="h-3 w-3" />}
                            {ord.side}
                          </span>
                        </td>
                        <td className="py-3 px-3">
                          <span className="font-mono font-bold text-slate-900 dark:text-white">{ord.symbol}</span>
                          {ord.name && <span className="block text-[10px] text-slate-400 truncate max-w-[160px]">{ord.name}</span>}
                        </td>
                        <td className="py-3 px-3 text-right font-mono text-slate-700 dark:text-zinc-300">
                          {ord.quantity} @ {formatInr(ord.price)}
                        </td>
                        <td className="py-3 px-3 text-right font-mono font-bold text-slate-900 dark:text-white">
                          {formatInr(ord.totalAmount)}
                        </td>
                        <td className="py-3 px-3 text-right font-mono font-bold">
                          {ord.side === "SELL" ? (
                            <span className={ord.realizedPnl >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-400"}>
                              {ord.realizedPnl >= 0 ? "+" : ""}
                              {formatInr(ord.realizedPnl)}
                            </span>
                          ) : (
                            <span className="text-slate-400">—</span>
                          )}
                        </td>
                        <td className="py-3 px-3 text-right font-mono text-[11px] text-slate-400">
                          {new Date(ord.createdAt).toLocaleString()}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}

        {/* 5. TAB: WATCHLIST (REAL SAVED STOCKS + LIVE QUOTES) */}
        {activeNavTab === "watchlist" && (
          <div className="p-0 bg-transparent border-0 shadow-none sm:p-5 sm:rounded-2xl sm:bg-white sm:dark:bg-zinc-900/40 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/60 sm:shadow-xs space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100 dark:border-zinc-800">
              <div>
                <h3 className="text-sm font-extrabold text-slate-900 dark:text-white flex items-center gap-2">
                  <Star className="h-4 w-4 text-amber-400 fill-amber-400" />
                  <span>Your Live Stock Watchlist</span>
                </h3>
                <p className="text-[11px] text-slate-500 dark:text-zinc-400">
                  Saved equities tracked with live API market quotes
                </p>
              </div>
              <button
                type="button"
                onClick={() => refetchWatchlistQuotes()}
                className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 text-xs font-semibold text-slate-600 dark:text-zinc-300 hover:bg-slate-100 dark:hover:bg-zinc-800 flex items-center gap-1.5 cursor-pointer"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Refresh
              </button>
            </div>

            {watchlist.length === 0 ? (
              <div className="p-8 text-center rounded-xl bg-slate-50 dark:bg-zinc-950/40 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500 dark:text-zinc-400">
                Your watchlist is empty. Click the ★ icon on any stock in the Stock Screener or Index to track it here.
              </div>
            ) : (
              <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
                {watchlist.map((sym) => {
                  const q = liveQuotesMap[sym.toUpperCase()]
                  const isPos = q ? q.isPositive : true
                  return (
                    <div
                      key={sym}
                      onClick={() => recordAndOpenTrade(sym, "BUY")}
                      className="p-3 sm:p-4 rounded-xl sm:rounded-2xl bg-transparent border-0 sm:bg-slate-50/70 sm:dark:bg-zinc-950/70 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800 hover:border-[#00d09c]/50 transition-all space-y-2.5 cursor-pointer"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <span className="font-mono font-black text-sm text-slate-900 dark:text-white block">
                            {q?.displaySymbol || sym.replace(/\.(NS|BO)$/i, "")}
                          </span>
                          <span className="text-[11px] text-slate-500 dark:text-zinc-400 truncate block">
                            {q?.name || sym}
                          </span>
                        </div>
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation()
                            handleToggleWatchlist(sym)
                          }}
                          className="p-1 text-slate-400 hover:text-rose-500 cursor-pointer"
                          title="Remove from watchlist"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>

                      <div className="flex items-baseline justify-between">
                        <span className="text-lg font-black font-mono text-slate-900 dark:text-white">
                          {q ? formatInr(q.price) : "Loading..."}
                        </span>
                        {q && (
                          <span
                            className={`text-xs font-mono font-bold px-2 py-0.5 rounded-lg ${
                              isPos
                                ? "bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c]"
                                : "bg-rose-500/10 text-rose-600 dark:text-rose-400"
                            }`}
                          >
                            {isPos ? "+" : ""}
                            {q.changePercent.toFixed(2)}%
                          </span>
                        )}
                      </div>
                    </div>
                  )
                })}
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  )
}
