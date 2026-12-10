import React, { useState, useEffect, useCallback, useMemo, useRef } from "react"
import {
  TrendingUp,
  TrendingDown,
  Search,
  RefreshCw,
  Radio,
  Pause,
  Play,
  Plus,
  X,
  ChevronLeft,
  ChevronRight,
  Star,
  Activity,
  ExternalLink,
} from "lucide-react"
import { springApi } from "../../services/api/client"

export interface LiveIndianStockQuote {
  symbol: string
  displaySymbol?: string
  name: string
  exchange: string
  sector?: string
  logoUrl?: string
  currency: string
  price: number
  previousClose: number
  change: number
  changePercent: number
  open?: number
  high: number
  low: number
  high52w?: number
  low52w?: number
  volume: number
  isPositive: boolean
  timestamp: string
  provider?: string
}

interface SearchResultItem {
  symbol: string
  displaySymbol: string
  name: string
  exchange: string
  country?: string
  currency?: string
  type?: string
}

interface StockTickerGridProps {
  onSelectStock?: (symbol: string) => void
  onTradeStock?: (symbol: string, side: "BUY" | "SELL") => void
  onToggleWatchlist?: (symbol: string) => void
  externalWatchlist?: string[]
}

const PAGE_SIZE = 6
const WATCHLIST_STORAGE_KEY = "portfolio_stock_watchlist"

function formatCurrency(val: number, currency = "INR") {
  const symbol = currency === "INR" ? "₹" : "$"
  return `${symbol}${Number(val || 0).toLocaleString(currency === "INR" ? "en-IN" : "en-US", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

export function StockTickerGrid({
  onSelectStock,
  onTradeStock,
  onToggleWatchlist,
  externalWatchlist = [],
}: StockTickerGridProps) {
  const [quotes, setQuotes] = useState<LiveIndianStockQuote[]>([])
  const [provider, setProvider] = useState<string>("yahoo")
  const [page, setPage] = useState<number>(1)
  const [totalPages, setTotalPages] = useState<number>(1)
  const [totalCount, setTotalCount] = useState<number>(0)
  const [isLive, setIsLive] = useState<boolean>(true)
  const [isConnected, setIsConnected] = useState<boolean>(false)
  const [isLoading, setIsLoading] = useState<boolean>(true)
  const [errorMsg, setErrorMsg] = useState<string | null>(null)
  const [lastUpdated, setLastUpdated] = useState<string>("")

  // Custom added watchlist symbols persisted in localStorage
  const [customSymbols, setCustomSymbols] = useState<string[]>(() => {
    if (typeof window === "undefined") return []
    try {
      const raw = localStorage.getItem(WATCHLIST_STORAGE_KEY)
      const parsed = raw ? JSON.parse(raw) : []
      return Array.isArray(parsed) ? parsed : []
    } catch {
      return []
    }
  })

  // Search state
  const [searchQuery, setSearchQuery] = useState("")
  const [searchResults, setSearchResults] = useState<SearchResultItem[]>([])
  const [isSearching, setIsSearching] = useState(false)
  const [showDropdown, setShowDropdown] = useState(false)
  const searchRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (typeof window !== "undefined") {
      try {
        localStorage.setItem(WATCHLIST_STORAGE_KEY, JSON.stringify(customSymbols))
      } catch {}
    }
  }, [customSymbols])

  // Close search dropdown on outside click
  useEffect(() => {
    const handleClickOutside = (e: MouseEvent) => {
      if (searchRef.current && !searchRef.current.contains(e.target as Node)) {
        setShowDropdown(false)
      }
    }
    document.addEventListener("mousedown", handleClickOutside)
    return () => document.removeEventListener("mousedown", handleClickOutside)
  }, [])

  // Debounced stock search via /api/node/stocks/search
  useEffect(() => {
    const q = searchQuery.trim()
    if (!q) {
      setSearchResults([])
      setIsSearching(false)
      return
    }
    setIsSearching(true)
    const timer = setTimeout(async () => {
      try {
        const res = await springApi.get(`/stocks/search?q=${encodeURIComponent(q)}`)
        setSearchResults(res.data?.data || [])
        setShowDropdown(true)
      } catch {
        setSearchResults([])
      } finally {
        setIsSearching(false)
      }
    }, 300)
    return () => clearTimeout(timer)
  }, [searchQuery])

  const symbolsQueryParam = useMemo(() => {
    if (customSymbols.length > 0 && page === 1) {
      return ""
    }
    return ""
  }, [customSymbols, page])

  const fetchSnapshot = useCallback(
    async (forceRefresh = false) => {
      setIsLoading(true)
      setErrorMsg(null)
      try {
        const params = new URLSearchParams({
          page: String(page),
          limit: String(PAGE_SIZE),
        })
        if (forceRefresh) params.set("refresh", "true")
        const res = await springApi.get(`/stocks?${params.toString()}`)
        const payload = res.data
        let list: LiveIndianStockQuote[] = payload?.data || []

        // If user has pinned custom watchlist symbols on page 1, fetch & prepend them
        if (page === 1 && customSymbols.length > 0) {
          try {
            const customRes = await springApi.get(
              `/stocks?symbols=${encodeURIComponent(customSymbols.join(","))}${forceRefresh ? "&refresh=true" : ""}`
            )
            const customList: LiveIndianStockQuote[] = customRes.data?.data || []
            const seen = new Set(customList.map((s) => s.symbol))
            list = [...customList, ...list.filter((s) => !seen.has(s.symbol))].slice(0, PAGE_SIZE)
          } catch {}
        }

        setQuotes(list)
        if (payload?.provider) setProvider(payload.provider)
        setTotalPages(payload?.totalPages || 1)
        setTotalCount(payload?.total || list.length)
        setLastUpdated(payload?.timestamp || new Date().toISOString())
      } catch (err: any) {
        setErrorMsg(err?.response?.data?.message || "Unable to load live stock market quotes.")
      } finally {
        setIsLoading(false)
      }
    },
    [page, customSymbols]
  )

  // Live SSE stream via EventSource or paused REST fetch
  useEffect(() => {
    if (!isLive) {
      setIsConnected(false)
      fetchSnapshot(false)
      return
    }

    setIsLoading(true)
    setErrorMsg(null)

    const springBase = import.meta.env.VITE_SPRING_BASE_URL || "/api/spring"
    const streamUrl = `${springBase}/stocks/stream?page=${page}&limit=${PAGE_SIZE}`
    const es = new EventSource(streamUrl)

    es.addEventListener("stocks", (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data)
        const list: LiveIndianStockQuote[] = data?.stocks || []
        setQuotes((prev) => {
          // Preserve any custom pinned quotes on page 1 if present
          if (page === 1 && customSymbols.length > 0) {
            const customSet = new Set(customSymbols)
            const existingCustom = prev.filter((q) => customSet.has(q.symbol))
            const seen = new Set(existingCustom.map((q) => q.symbol))
            if (existingCustom.length > 0) {
              return [...existingCustom, ...list.filter((q) => !seen.has(q.symbol))].slice(0, PAGE_SIZE)
            }
          }
          return list
        })
        if (data?.provider) setProvider(data.provider)
        if (data?.totalPages) setTotalPages(data.totalPages)
        if (data?.total) setTotalCount(data.total)
        setLastUpdated(data?.timestamp || new Date().toISOString())
        setIsConnected(true)
        setIsLoading(false)
      } catch {}
    })

    es.onerror = () => {
      setIsConnected(false)
      // Fallback snapshot fetch if SSE fails
      fetchSnapshot(false)
    }

    // If custom symbols exist on page 1, also fetch their quotes immediately
    if (page === 1 && customSymbols.length > 0) {
      springApi
        .get(`/stocks?symbols=${encodeURIComponent(customSymbols.join(","))}`)
        .then((res) => {
          const customList: LiveIndianStockQuote[] = res.data?.data || []
          if (customList.length > 0) {
            setQuotes((prev) => {
              const seen = new Set(customList.map((s) => s.symbol))
              return [...customList, ...prev.filter((s) => !seen.has(s.symbol))].slice(0, PAGE_SIZE)
            })
          }
        })
        .catch(() => {})
    }

    return () => {
      es.close()
      setIsConnected(false)
    }
  }, [isLive, page, customSymbols, fetchSnapshot, symbolsQueryParam])

  const handleAddSymbol = (sym: string) => {
    const clean = sym.trim().toUpperCase()
    if (!clean) return
    setCustomSymbols((prev) => (prev.includes(clean) ? prev : [clean, ...prev]))
    setSearchQuery("")
    setShowDropdown(false)
    setPage(1)
  }

  const handleRemoveCustomSymbol = (sym: string) => {
    setCustomSymbols((prev) => prev.filter((s) => s !== sym))
  }

  return (
    <div className="p-0 bg-transparent border-0 shadow-none sm:p-5 sm:rounded-2xl sm:bg-white sm:dark:bg-zinc-900/40 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/60 sm:shadow-xs space-y-4">
      {/* Header Bar */}
      <div className="flex flex-col md:flex-row md:items-center justify-between gap-3 pb-2 sm:pb-3 border-0 sm:border-b sm:border-slate-100 sm:dark:border-zinc-800/80">
        <div className="space-y-1">
          <div className="flex items-center gap-2 flex-wrap">
            <span className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c] border border-emerald-500/20">
              <Radio className={`h-3 w-3 ${isConnected && isLive ? "animate-pulse" : ""}`} />
              <span>{isLive ? (isConnected ? "Live SSE Stream" : "Connecting Stream...") : "Paused"}</span>
            </span>
            <span className="px-2 py-0.5 rounded-md text-[10px] font-mono font-semibold bg-slate-100 dark:bg-zinc-800 text-slate-600 dark:text-zinc-300 border border-slate-200/70 dark:border-zinc-700/70">
              Provider: {provider === "twelvedata" ? "Twelve Data API" : "Yahoo Finance NSE"}
            </span>
            {lastUpdated && (
              <span className="text-[10px] font-mono text-slate-400 dark:text-zinc-500">
                Updated {new Date(lastUpdated).toLocaleTimeString()}
              </span>
            )}
          </div>
          <h3 className="text-sm sm:text-base font-extrabold text-slate-900 dark:text-white flex items-center gap-2">
            <Activity className="h-4 w-4 text-[#00d09c]" />
            <span>Live Stock Market Feed (NSE / Global Equities)</span>
          </h3>
        </div>

        {/* Live/Pause + Refresh Controls */}
        <div className="flex items-center gap-2 self-start md:self-auto">
          <button
            type="button"
            onClick={() => setIsLive((prev) => !prev)}
            className={`px-3 py-1.5 rounded-xl text-xs font-bold flex items-center gap-1.5 border transition-all cursor-pointer ${
              isLive
                ? "bg-emerald-500/10 text-emerald-700 dark:text-[#00d09c] border-emerald-500/30 hover:bg-emerald-500/20"
                : "bg-amber-500/10 text-amber-700 dark:text-amber-400 border-amber-500/30 hover:bg-amber-500/20"
            }`}
          >
            {isLive ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
            <span>{isLive ? "Live" : "Paused"}</span>
          </button>

          <button
            type="button"
            onClick={() => fetchSnapshot(true)}
            disabled={isLoading}
            className="px-3 py-1.5 rounded-xl text-xs font-semibold border border-slate-200 dark:border-zinc-800 bg-slate-50 dark:bg-zinc-900 text-slate-700 dark:text-zinc-300 hover:bg-slate-100 dark:hover:bg-zinc-800 transition-all flex items-center gap-1.5 cursor-pointer disabled:opacity-50"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? "animate-spin" : ""}`} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {/* Search & Custom Watchlist Chips */}
      <div className="space-y-2.5">
        <div ref={searchRef} className="relative">
          <div className="relative">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              onFocus={() => searchResults.length > 0 && setShowDropdown(true)}
              placeholder="Search live NSE/BSE or global stocks (e.g., RELIANCE, TCS, INFY, AAPL)..."
              className="w-full pl-9 pr-10 py-2.5 rounded-xl bg-slate-50 dark:bg-zinc-950 border border-slate-200/80 dark:border-zinc-800 text-xs sm:text-sm text-slate-900 dark:text-white placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-[#00d09c]/40"
            />
            {isSearching && (
              <RefreshCw className="absolute right-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[#00d09c] animate-spin" />
            )}
          </div>

          {showDropdown && searchResults.length > 0 && (
            <div className="absolute z-30 mt-1.5 w-full rounded-xl bg-white dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 shadow-xl max-h-64 overflow-y-auto divide-y divide-slate-100 dark:divide-zinc-800">
              {searchResults.map((item) => (
                <button
                  key={`${item.symbol}-${item.exchange}`}
                  type="button"
                  onClick={() => handleAddSymbol(item.symbol)}
                  className="w-full px-3.5 py-2.5 text-left hover:bg-slate-50 dark:hover:bg-zinc-800/70 flex items-center justify-between gap-2 transition-colors cursor-pointer"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="font-mono font-bold text-xs text-slate-900 dark:text-white">
                        {item.symbol}
                      </span>
                      <span className="px-1.5 py-0.5 rounded text-[10px] font-mono bg-slate-100 dark:bg-zinc-800 text-slate-600 dark:text-zinc-400">
                        {item.exchange}
                      </span>
                    </div>
                    <p className="text-[11px] text-slate-500 dark:text-zinc-400 truncate">
                      {item.name}
                    </p>
                  </div>
                  <span className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-[#00d09c]/10 text-[#00a87e] dark:text-[#00d09c] text-[11px] font-bold shrink-0">
                    <Plus className="h-3 w-3" />
                    Add
                  </span>
                </button>
              ))}
            </div>
          )}
        </div>

        {customSymbols.length > 0 && (
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="text-[11px] font-semibold text-slate-500 dark:text-zinc-400 mr-1">
              Pinned Symbols:
            </span>
            {customSymbols.map((sym) => (
              <span
                key={sym}
                className="inline-flex items-center gap-1 px-2 py-0.5 rounded-lg bg-emerald-500/10 text-emerald-700 dark:text-[#00d09c] border border-emerald-500/20 text-[11px] font-mono font-bold"
              >
                {sym}
                <button
                  type="button"
                  onClick={() => handleRemoveCustomSymbol(sym)}
                  className="hover:text-rose-500 cursor-pointer"
                  title="Remove pinned symbol"
                >
                  <X className="h-3 w-3" />
                </button>
              </span>
            ))}
          </div>
        )}
      </div>

      {/* Error State */}
      {errorMsg && (
        <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/20 text-xs text-rose-600 dark:text-rose-400 flex items-center justify-between">
          <span>{errorMsg}</span>
          <button
            type="button"
            onClick={() => fetchSnapshot(true)}
            className="underline font-bold cursor-pointer"
          >
            Retry
          </button>
        </div>
      )}

      {/* Stock Cards Grid (PAGE_SIZE = 6) */}
      {isLoading && quotes.length === 0 ? (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {Array.from({ length: PAGE_SIZE }).map((_, idx) => (
            <div
              key={idx}
              className="h-36 rounded-2xl bg-slate-100/80 dark:bg-zinc-800/40 animate-pulse border border-slate-200/60 dark:border-zinc-800"
            />
          ))}
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
          {quotes.map((stk) => {
            const isWatched = externalWatchlist.includes(stk.symbol) || customSymbols.includes(stk.symbol)
            return (
              <div
                key={stk.symbol}
                onClick={() => onSelectStock?.(stk.symbol)}
                className="p-3 sm:p-4 rounded-xl sm:rounded-2xl bg-transparent border-0 sm:bg-slate-50/70 sm:dark:bg-zinc-950/70 sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/80 hover:border-[#00d09c]/50 transition-all space-y-3 cursor-pointer group"
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="font-mono font-black text-sm text-slate-900 dark:text-white group-hover:text-[#00d09c] transition-colors">
                        {stk.displaySymbol || stk.symbol}
                      </span>
                      <span className="px-1.5 py-0.5 rounded text-[10px] font-mono font-semibold bg-slate-200/70 dark:bg-zinc-800 text-slate-600 dark:text-zinc-400">
                        {stk.exchange}
                      </span>
                    </div>
                    <p className="text-[11px] text-slate-500 dark:text-zinc-400 truncate mt-0.5">
                      {stk.name}
                    </p>
                  </div>

                  {onToggleWatchlist && (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation()
                        onToggleWatchlist(stk.symbol)
                      }}
                      className="text-slate-300 dark:text-zinc-600 hover:text-amber-400 transition-colors cursor-pointer shrink-0"
                      title="Toggle Watchlist"
                    >
                      <Star className={`h-4 w-4 ${isWatched ? "fill-amber-400 text-amber-400" : ""}`} />
                    </button>
                  )}
                </div>

                <div className="flex items-baseline justify-between gap-2">
                  <span className="text-xl font-black font-mono text-slate-900 dark:text-white">
                    {formatCurrency(stk.price, stk.currency)}
                  </span>
                  <span
                    className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-lg text-xs font-mono font-bold ${
                      stk.isPositive
                        ? "bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c]"
                        : "bg-rose-500/10 text-rose-600 dark:text-rose-400"
                    }`}
                  >
                    {stk.isPositive ? (
                      <TrendingUp className="h-3 w-3" />
                    ) : (
                      <TrendingDown className="h-3 w-3" />
                    )}
                    <span>
                      {stk.isPositive ? "+" : ""}
                      {stk.changePercent.toFixed(2)}%
                    </span>
                  </span>
                </div>

                <div className="pt-2 border-t border-slate-200/60 dark:border-zinc-800/80 flex items-center justify-between gap-2 text-[11px] font-mono text-slate-500 dark:text-zinc-400">
                  <span className="truncate">
                    L: {formatCurrency(stk.low, stk.currency)} · H: {formatCurrency(stk.high, stk.currency)}
                  </span>
                  <div className="flex items-center gap-1.5 shrink-0">
                    {onTradeStock && (stk.currency === "INR" || stk.symbol.endsWith(".NS") || stk.symbol.endsWith(".BO")) && (
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation()
                          onTradeStock(stk.symbol, "BUY")
                        }}
                        className="px-2 py-0.5 rounded-md bg-[#00d09c] hover:bg-[#00b888] text-zinc-950 font-bold text-[10px] cursor-pointer transition-colors"
                      >
                        Buy / Sell
                      </button>
                    )}
                    <span className="inline-flex items-center gap-1 text-slate-600 dark:text-zinc-300 group-hover:text-[#00d09c]">
                      <span>Inspect</span>
                      <ExternalLink className="h-3 w-3" />
                    </span>
                  </div>
                </div>
              </div>
            )
          })}
        </div>
      )}

      {/* Pagination Footer */}
      {totalPages > 1 && (
        <div className="flex items-center justify-between pt-3 border-0 sm:border-t sm:border-slate-100 sm:dark:border-zinc-800/80 text-xs">
          <span className="text-slate-500 dark:text-zinc-400">
            Page <strong>{page}</strong> of <strong>{totalPages}</strong> · {totalCount} equities
          </span>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              disabled={page <= 1}
              onClick={() => setPage((p) => Math.max(1, p - 1))}
              className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 text-slate-700 dark:text-zinc-300 hover:bg-slate-100 dark:hover:bg-zinc-800 disabled:opacity-40 disabled:cursor-not-allowed flex items-center gap-1 cursor-pointer"
            >
              <ChevronLeft className="h-3.5 w-3.5" />
              <span>Prev</span>
            </button>
            <button
              type="button"
              disabled={page >= totalPages}
              onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
              className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 bg-white dark:bg-zinc-900 text-slate-700 dark:text-zinc-300 hover:bg-slate-100 dark:hover:bg-zinc-800 disabled:opacity-40 disabled:cursor-not-allowed flex items-center gap-1 cursor-pointer"
            >
              <span>Next</span>
              <ChevronRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
