import React, { useState, useMemo, useRef, useEffect } from "react"
import { useQuery, keepPreviousData } from "@tanstack/react-query"
import { springApi } from "../../services/api/client"
import {
  TrendingUp,
  TrendingDown,
  Search,
  X,
  ArrowUpDown,
  Table as TableIcon,
  LayoutGrid,
  ChevronRight,
  ChevronLeft,
  ChevronsLeft,
  ChevronsRight,
  Star,
  BarChart3,
  Layers,
  Globe,
} from "lucide-react"
import { type StockTableItem } from "./StockScreenerTable"
import { type LiveIndianStockQuote } from "./StockTickerGrid"
import { StockLogo } from "./StockLogo"

export interface MarketStockIndexViewProps {
  stocks: StockTableItem[]
  watchlist: string[]
  onToggleWatchlist: (symbol: string) => void
  onSelectStock: (symbol: string) => void
}

export function MarketStockIndexView({
  stocks,
  watchlist,
  onToggleWatchlist,
  onSelectStock,
}: MarketStockIndexViewProps) {
  const directoryTopRef = useRef<HTMLDivElement>(null)

  // Local state for market filter, index search, sorting, filtering, and view mode
  const [marketFilter, setMarketFilter] = useState<"ALL" | "IN" | "US">("ALL")
  const [searchQuery, setSearchQuery] = useState("")
  const [debouncedSearch, setDebouncedSearch] = useState("")
  const [selectedSector, setSelectedSector] = useState("All")
  const [selectedLetter, setSelectedLetter] = useState("ALL")
  const [sortBy, setSortBy] = useState<"marketCap" | "priceDesc" | "priceAsc" | "changeDesc" | "changeAsc" | "volume" | "name">("marketCap")
  const [viewMode, setViewMode] = useState<"table" | "grid">("table")
  const [currentPage, setCurrentPage] = useState(1)
  const pageSize = 25

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(searchQuery.trim())
    }, 350)
    return () => clearTimeout(timer)
  }, [searchQuery])

  const { data: pagedPayload, isFetching: isIndexFetching } = useQuery<{
    data: LiveIndianStockQuote[]
    page: number
    limit: number
    total: number
    totalPages: number
  }>({
    queryKey: ["market-index-stocks", marketFilter, currentPage, debouncedSearch],
    queryFn: async () => {
      const qParam = debouncedSearch ? `&q=${encodeURIComponent(debouncedSearch)}` : ""
      const res = await springApi.get(`/stocks?market=${marketFilter}&page=${currentPage}&limit=${pageSize}${qParam}`)
      return res.data
    },
    placeholderData: keepPreviousData,
    staleTime: 10_000,
  })

  const apiStocks: StockTableItem[] = useMemo(() => {
    const rawList = pagedPayload?.data
    if (!Array.isArray(rawList) || rawList.length === 0) {
      return marketFilter === "IN" ? stocks : []
    }
    return rawList.map((q) => ({
      id: q.symbol,
      ticker: q.symbol,
      name: q.name,
      shortName: q.displaySymbol || q.symbol.replace(/\.(NS|BO)$/i, ""),
      sector: q.sector || q.exchange || "Equities",
      exchangeTier: q.currency === "INR" ? "India · NSE (₹)" : `US · ${q.exchange || "NASDAQ/NYSE"} ($)`,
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
      volumeStr: (q.volume || 0).toLocaleString("en-IN"),
      marketCap: `Vol ${(q.volume || 0).toLocaleString("en-IN")}`,
    }))
  }, [pagedPayload, stocks, marketFilter])

  const sectorList = useMemo(() => {
    const unique = Array.from(new Set(apiStocks.map((s) => s.sector).filter(Boolean)))
    return ["All", ...unique]
  }, [apiStocks])

  const alphabetLetters = ["ALL", ..."ABCDEFGHIJKLMNOPQRSTUVWXYZ".split("")]

  // Filtered and sorted stocks for the current API page
  const filteredStocks = useMemo(() => {
    return apiStocks
      .filter((stk) => {
        const q = searchQuery.toLowerCase().trim()
        const matchesQuery =
          !q ||
          (debouncedSearch.length > 0 && debouncedSearch.toLowerCase() === q) ||
          stk.ticker.toLowerCase().includes(q) ||
          stk.name.toLowerCase().includes(q) ||
          stk.shortName.toLowerCase().includes(q) ||
          stk.sector.toLowerCase().includes(q)

        const matchesSector =
          selectedSector === "All" ||
          stk.sector.toLowerCase() === selectedSector.toLowerCase()

        const matchesLetter =
          selectedLetter === "ALL" ||
          stk.ticker.toUpperCase().startsWith(selectedLetter) ||
          stk.name.toUpperCase().startsWith(selectedLetter)

        return matchesQuery && matchesSector && matchesLetter
      })
      .sort((a, b) => {
        switch (sortBy) {
          case "priceDesc":
            return b.price - a.price
          case "priceAsc":
            return a.price - b.price
          case "changeDesc":
            return b.changePercent - a.changePercent
          case "changeAsc":
            return a.changePercent - b.changePercent
          case "volume":
            return b.volume - a.volume
          case "name":
            return a.ticker.localeCompare(b.ticker)
          case "marketCap":
          default:
            return b.valuationNum - a.valuationNum
        }
      })
  }, [apiStocks, searchQuery, selectedSector, selectedLetter, sortBy])

  // Server-side Pagination calculations
  const totalItems = pagedPayload?.total ?? filteredStocks.length
  const totalPages = pagedPayload?.totalPages ?? Math.max(1, Math.ceil(totalItems / pageSize))
  const safeCurrentPage = Math.min(currentPage, totalPages)
  const startIndex = (safeCurrentPage - 1) * pageSize
  const endIndex = Math.min(startIndex + filteredStocks.length, totalItems)
  const paginatedStocks = filteredStocks

  const getCurrencySymbol = (stk: StockTableItem) =>
    stk.exchangeTier?.includes("₹") || stk.ticker?.endsWith(".NS") || stk.ticker?.endsWith(".BO") ? "₹" : "$"

  const handlePageChange = (newPage: number) => {
    setCurrentPage(newPage)
    if (directoryTopRef.current) {
      directoryTopRef.current.scrollIntoView({ behavior: "smooth", block: "start" })
    }
  }

  return (
    <div className="space-y-6">
      {/* ── SEARCH, FILTER & VIEW CONTROLS ── */}
      <div ref={directoryTopRef} className="space-y-3">
        {/* Market Region Filter: All / India / US */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="inline-flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-zinc-900 text-xs">
            {[
              { id: "ALL" as const, label: "All Markets" },
              { id: "IN" as const, label: "India Stocks (NSE)" },
              { id: "US" as const, label: "US Stocks (NASDAQ/NYSE)" },
            ].map((m) => {
              const active = marketFilter === m.id
              return (
                <button
                  key={m.id}
                  type="button"
                  onClick={() => {
                    setMarketFilter(m.id)
                    setSelectedSector("All")
                    setCurrentPage(1)
                  }}
                  className={`px-3 py-1.5 rounded-lg text-[11px] sm:text-xs font-bold transition-all cursor-pointer flex items-center gap-1.5 ${
                    active
                      ? "bg-[#00d09c] text-zinc-950 shadow-xs"
                      : "text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white"
                  }`}
                >
                  <Globe className="h-3.5 w-3.5" />
                  <span>{m.label}</span>
                </button>
              )
            })}
          </div>
          {isIndexFetching && (
            <span className="text-[11px] font-mono text-[#00d09c] animate-pulse">
              Loading page {currentPage}...
            </span>
          )}
        </div>

        {/* Search Input, Sort Selector & View Toggle */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="relative flex-1">
            <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400 dark:text-zinc-500" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => {
                setSearchQuery(e.target.value)
                setCurrentPage(1)
              }}
              placeholder="Search all 8,000+ India & US stocks (e.g. ZOMATO, AAPL, NVDA, RELIANCE)..."
              className="w-full pl-10 pr-9 py-2 rounded-xl text-xs sm:text-sm bg-slate-100/90 dark:bg-zinc-900 border-0 text-slate-900 dark:text-white placeholder-slate-400 focus:outline-none focus:bg-slate-100 dark:focus:bg-zinc-800 transition-colors"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => {
                  setSearchQuery("")
                  setCurrentPage(1)
                }}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 dark:hover:text-white transition-colors cursor-pointer"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {/* Sort Selector */}
            <div className="flex items-center gap-1.5 px-3 py-2 rounded-xl bg-slate-100/80 dark:bg-zinc-900 text-xs">
              <ArrowUpDown className="h-3.5 w-3.5 text-slate-400" />
              <span className="text-slate-500 dark:text-zinc-400 font-semibold hidden sm:inline">Sort:</span>
              <select
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value as any)}
                className="bg-transparent font-bold text-slate-900 dark:text-white focus:outline-none cursor-pointer text-xs"
              >
                <option value="marketCap" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Market Cap (High to Low)</option>
                <option value="priceDesc" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Stock Price (High to Low)</option>
                <option value="priceAsc" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Stock Price (Low to High)</option>
                <option value="changeDesc" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Top 24h Gainers (%)</option>
                <option value="changeAsc" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Top 24h Losers (%)</option>
                <option value="volume" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Trading Volume</option>
                <option value="name" className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white">Stock Symbol (A-Z)</option>
              </select>
            </div>

            {/* View Mode Toggle: Table / Grid */}
            <div className="flex items-center p-1 rounded-xl bg-slate-100 dark:bg-zinc-900">
              <button
                type="button"
                onClick={() => setViewMode("table")}
                className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all flex items-center gap-1.5 cursor-pointer ${
                  viewMode === "table"
                    ? "bg-white dark:bg-zinc-800 text-slate-900 dark:text-white shadow-xs font-bold"
                    : "text-slate-500 hover:text-slate-900 dark:text-zinc-400 dark:hover:text-white"
                }`}
                title="Table Index View"
              >
                <TableIcon className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Table</span>
              </button>
              <button
                type="button"
                onClick={() => setViewMode("grid")}
                className={`px-2.5 py-1 rounded-lg text-xs font-semibold transition-all flex items-center gap-1.5 cursor-pointer ${
                  viewMode === "grid"
                    ? "bg-white dark:bg-zinc-800 text-slate-900 dark:text-white shadow-xs font-bold"
                    : "text-slate-500 hover:text-slate-900 dark:text-zinc-400 dark:hover:text-white"
                }`}
                title="Grid Cards View"
              >
                <LayoutGrid className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">Cards</span>
              </button>
            </div>
          </div>
        </div>

        {/* Sector Filter Dropdown */}
        <div className="flex items-center gap-2 pt-1">
          <div className="flex items-center gap-2 px-3 py-2 rounded-xl bg-slate-100/80 dark:bg-zinc-900 text-xs w-full sm:w-auto">
            <Layers className="h-3.5 w-3.5 text-slate-400 shrink-0" />
            <span className="text-slate-500 dark:text-zinc-400 font-semibold shrink-0">Sector:</span>
            <select
              value={selectedSector}
              onChange={(e) => {
                setSelectedSector(e.target.value)
                setCurrentPage(1)
              }}
              className="w-full sm:w-auto bg-transparent font-bold text-slate-900 dark:text-white focus:outline-none cursor-pointer text-xs"
            >
              {sectorList.map((sec) => (
                <option
                  key={sec}
                  value={sec}
                  className="bg-white dark:bg-zinc-900 text-slate-900 dark:text-white"
                >
                  {sec}
                </option>
              ))}
            </select>
          </div>
        </div>

        {/* Alphabet Jump Bar (A-Z) */}
        <div className="flex items-center gap-1 p-1 sm:p-2 bg-transparent border-0 sm:rounded-xl sm:bg-slate-50 sm:dark:bg-zinc-900/60 sm:border sm:border-slate-200/60 sm:dark:border-zinc-800/60 overflow-x-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
          <span className="shrink-0 text-[10px] font-bold text-slate-400 uppercase tracking-wider mr-1.5 hidden sm:inline">
            A-Z Jump:
          </span>
          {alphabetLetters.map((letter) => {
            const isSel = selectedLetter === letter
            return (
              <button
                key={letter}
                type="button"
                onClick={() => {
                  setSelectedLetter(letter)
                  setCurrentPage(1)
                }}
                className={`shrink-0 min-w-[24px] h-6 px-1.5 rounded text-[11px] font-bold transition-all cursor-pointer flex items-center justify-center ${
                  isSel
                    ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 shadow-xs"
                    : "text-slate-500 hover:text-slate-900 dark:text-zinc-400 dark:hover:text-white hover:bg-slate-200/80 dark:hover:bg-zinc-800"
                }`}
              >
                {letter}
              </button>
            )
          })}
        </div>
      </div>

      {/* ── STOCK RESULTS COUNT ── */}
      <div className="flex items-center justify-between text-xs text-slate-500 dark:text-zinc-400 px-1">
        <span>
          Showing <strong>{totalItems === 0 ? 0 : startIndex + 1}–{endIndex}</strong> of <strong>{totalItems}</strong> stocks
        </span>
        <span className="font-mono text-[11px]">
          Market: <strong>{marketFilter === "IN" ? "India (NSE)" : marketFilter === "US" ? "US (NASDAQ/NYSE)" : "India + US"}</strong>
        </span>
      </div>

      {/* ── EMPTY STATE ── */}
      {paginatedStocks.length === 0 ? (
        <div className="p-12 text-center rounded-2xl bg-slate-50 dark:bg-zinc-900/60 border border-dashed border-slate-200 dark:border-zinc-800 space-y-3">
          <BarChart3 className="h-8 w-8 text-slate-400 mx-auto" />
          <h3 className="text-sm font-bold text-slate-900 dark:text-white">No listed stocks match your filter criteria</h3>
          <p className="text-xs text-slate-500 dark:text-zinc-400 max-w-md mx-auto">
            Try adjusting your search query, sector selection, or alphabetical letter filter to explore other public equities.
          </p>
          <button
            type="button"
            onClick={() => {
              setSearchQuery("")
              setSelectedSector("All")
              setSelectedLetter("ALL")
              setCurrentPage(1)
            }}
            className="px-3 py-1.5 rounded-xl bg-slate-900 text-white dark:bg-white dark:text-zinc-900 text-xs font-bold hover:opacity-90 transition-opacity cursor-pointer inline-flex items-center gap-1.5"
          >
            <span>Reset All Stock Filters</span>
          </button>
        </div>
      ) : viewMode === "table" ? (
        /* ── TABLE VIEW (STOCK MARKET SPECIFIC) ── */
        <div className="border-0 shadow-none bg-transparent sm:rounded-2xl overflow-hidden sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/80 sm:bg-white sm:dark:bg-[#07090b] sm:shadow-xs">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="bg-slate-50 dark:bg-zinc-900/90 text-slate-500 dark:text-zinc-400 uppercase text-[10px] tracking-wider border-b border-slate-200/80 dark:border-zinc-800/80 font-mono">
                <tr>
                  <th className="py-3 px-3 text-center w-10">★</th>
                  <th className="py-3 px-4 min-w-[200px]">Stock Symbol &amp; Company</th>
                  <th className="py-3 px-3">Sector</th>
                  <th className="py-3 px-3">Exchange Tier</th>
                  <th className="py-3 px-4 text-right">Share Price</th>
                  <th className="py-3 px-4 text-right">24h Return</th>
                  <th className="py-3 px-4 text-right hidden md:table-cell">24h Range</th>
                  <th className="py-3 px-4 text-right hidden lg:table-cell">Volume</th>
                  <th className="py-3 px-4 text-right">Market Cap</th>
                  <th className="py-3 px-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 dark:divide-zinc-800/60">
                {paginatedStocks.map((stk) => {
                  const isWatched = watchlist.includes((stk.ticker || "").toUpperCase().trim())
                  return (
                    <tr
                      key={stk.id || stk.ticker}
                      onClick={() => onSelectStock(stk.ticker)}
                      className="hover:bg-slate-50/80 dark:hover:bg-zinc-900/60 transition-colors cursor-pointer group"
                    >
                      {/* Watchlist Star */}
                      <td
                        className="py-3.5 px-3 text-center"
                        onClick={(e) => {
                          e.stopPropagation()
                          onToggleWatchlist(stk.ticker)
                        }}
                      >
                        <button
                          type="button"
                          className="p-1 rounded-md text-slate-300 dark:text-zinc-600 hover:text-amber-400 dark:hover:text-amber-400 transition-colors cursor-pointer"
                        >
                          <Star className={`h-4 w-4 ${isWatched ? "fill-amber-400 text-amber-400" : ""}`} />
                        </button>
                      </td>

                      {/* Stock Symbol & Name */}
                      <td className="py-3.5 px-4 min-w-[200px]">
                        <div className="flex items-center gap-3">
                          <StockLogo
                            symbol={stk.ticker}
                            logoUrl={stk.logoUrl}
                            shortName={stk.shortName || stk.ticker}
                            logoColor={stk.logoColor || "bg-emerald-600"}
                            sizeClass="w-9 h-9"
                            textClass="text-xs"
                            roundedClass="rounded-xl"
                            className="ring-1 ring-slate-200 dark:ring-zinc-800"
                          />
                          <div className="min-w-0">
                            <div className="flex items-center gap-1.5">
                              <span className="font-mono font-black text-sm text-slate-900 dark:text-white group-hover:text-[#00d09c] transition-colors">
                                {stk.ticker}
                              </span>
                            </div>
                            <span className="text-[11px] text-slate-500 dark:text-zinc-400 truncate block max-w-[180px]">
                              {stk.name}
                            </span>
                          </div>
                        </div>
                      </td>

                      {/* Sector */}
                      <td className="py-3.5 px-3">
                        <span className="px-2 py-0.5 rounded-md text-[11px] font-semibold bg-slate-100 dark:bg-zinc-800 text-slate-700 dark:text-zinc-300">
                          {stk.sector}
                        </span>
                      </td>

                      {/* Exchange Tier */}
                      <td className="py-3.5 px-3">
                        <span className="text-[11px] font-mono text-slate-600 dark:text-zinc-400">
                          {stk.exchangeTier}
                        </span>
                      </td>

                      {/* Live Share Price */}
                      <td className="py-3.5 px-4 text-right font-mono font-black text-sm text-slate-900 dark:text-white">
                        {getCurrencySymbol(stk)}{stk.price.toFixed(2)}
                      </td>

                      {/* 24h Price Change & % */}
                      <td className="py-3.5 px-4 text-right font-mono">
                        <span
                          className={`inline-flex items-center gap-0.5 text-xs font-extrabold ${
                            stk.isPositive
                              ? "text-emerald-600 dark:text-[#00d09c]"
                              : "text-rose-600 dark:text-rose-500"
                          }`}
                        >
                          {stk.isPositive ? <TrendingUp className="h-3.5 w-3.5" /> : <TrendingDown className="h-3.5 w-3.5" />}
                          {stk.isPositive ? "+" : ""}
                          {stk.changePercent.toFixed(2)}%
                        </span>
                        <span className="text-[10px] text-slate-400 block mt-0.5">
                          {stk.isPositive ? `+${getCurrencySymbol(stk)}` : `-${getCurrencySymbol(stk)}`}
                          {Math.abs(stk.changeAmount).toFixed(2)}
                        </span>
                      </td>

                      {/* 24h Range */}
                      <td className="py-3.5 px-4 text-right font-mono text-[11px] text-slate-500 dark:text-zinc-400 hidden md:table-cell">
                        {getCurrencySymbol(stk)}{stk.dayLow.toFixed(2)} – {getCurrencySymbol(stk)}{stk.dayHigh.toFixed(2)}
                      </td>

                      {/* Daily Volume */}
                      <td className="py-3.5 px-4 text-right font-mono text-[11px] text-slate-600 dark:text-zinc-400 hidden lg:table-cell">
                        {stk.volumeStr} shares
                      </td>

                      {/* Market Cap */}
                      <td className="py-3.5 px-4 text-right font-mono font-extrabold text-xs text-slate-900 dark:text-white">
                        {stk.marketCap}
                      </td>

                      {/* Action */}
                      <td className="py-3.5 px-3 text-right">
                        <button
                          type="button"
                          onClick={(e) => {
                            e.stopPropagation()
                            onSelectStock(stk.ticker)
                          }}
                          className="px-2.5 py-1 rounded-lg text-xs font-semibold bg-slate-100 hover:bg-[#00d09c] hover:text-zinc-950 dark:bg-zinc-800 dark:hover:bg-[#00d09c] dark:hover:text-zinc-950 text-slate-700 dark:text-zinc-200 transition-colors inline-flex items-center gap-1 cursor-pointer font-mono"
                        >
                          <span>Inspect</span>
                          <ChevronRight className="h-3 w-3" />
                        </button>
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        </div>
      ) : (
        /* ── GRID CARDS VIEW (STOCK MARKET SPECIFIC) ── */
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-4">
          {paginatedStocks.map((stk) => {
            const isWatched = watchlist.includes((stk.ticker || "").toUpperCase().trim())
            return (
              <div
                key={stk.id || stk.ticker}
                onClick={() => onSelectStock(stk.ticker)}
                className="p-3 sm:p-4 rounded-xl sm:rounded-2xl bg-transparent border-0 shadow-none sm:bg-white sm:dark:bg-[#07090b] sm:border sm:border-slate-200/80 sm:dark:border-zinc-800/80 hover:border-[#00d09c]/60 dark:hover:border-[#00d09c]/60 sm:shadow-xs hover:shadow-md transition-all cursor-pointer group flex flex-col justify-between space-y-3"
              >
                <div>
                  <div className="flex items-start justify-between gap-2">
                    <div className="flex items-center gap-2.5">
                      <StockLogo
                        symbol={stk.ticker}
                        logoUrl={stk.logoUrl}
                        shortName={stk.shortName || stk.ticker}
                        logoColor={stk.logoColor || "bg-emerald-600"}
                        sizeClass="w-10 h-10"
                        textClass="text-sm"
                        roundedClass="rounded-xl"
                      />
                      <div>
                        <span className="font-mono font-black text-sm text-slate-900 dark:text-white group-hover:text-[#00d09c] transition-colors block">
                          {stk.ticker}
                        </span>
                        <span className="text-xs text-slate-500 dark:text-zinc-400 truncate block max-w-[140px]">
                          {stk.shortName || stk.name}
                        </span>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation()
                        onToggleWatchlist(stk.ticker)
                      }}
                      className="p-1.5 rounded-lg text-slate-300 dark:text-zinc-600 hover:text-amber-400 dark:hover:text-amber-400 transition-colors cursor-pointer"
                    >
                      <Star className={`h-4 w-4 ${isWatched ? "fill-amber-400 text-amber-400" : ""}`} />
                    </button>
                  </div>

                  <div className="mt-3 pt-3 border-t border-slate-100 dark:border-zinc-800/60 flex items-baseline justify-between">
                    <div>
                      <span className="text-[10px] text-slate-400 uppercase tracking-wider block font-bold">Share Price</span>
                      <span className="text-lg font-black font-mono text-slate-900 dark:text-white">
                        {getCurrencySymbol(stk)}{stk.price.toFixed(2)}
                      </span>
                    </div>
                    <div className="text-right">
                      <span
                        className={`text-xs font-extrabold px-2 py-0.5 rounded-full inline-flex items-center gap-1 font-mono ${
                          stk.isPositive
                            ? "bg-emerald-500/10 text-emerald-600 dark:text-[#00d09c]"
                            : "bg-rose-500/10 text-rose-600 dark:text-rose-400"
                        }`}
                      >
                        {stk.isPositive ? "+" : ""}
                        {stk.changePercent.toFixed(2)}%
                      </span>
                    </div>
                  </div>
                </div>

                <div className="pt-2 border-t border-slate-100 dark:border-zinc-800/60 flex items-center justify-between text-[11px] text-slate-500 dark:text-zinc-400 font-mono">
                  <span>Cap: {stk.marketCap}</span>
                  <span className="px-2 py-0.5 rounded-md bg-slate-100 dark:bg-zinc-800 text-[10px] font-semibold text-slate-700 dark:text-zinc-300">
                    {stk.sector}
                  </span>
                </div>
              </div>
            )
          })}
        </div>
      )}

      {/* ── PAGINATION CONTROLS ── */}
      {totalPages > 1 && (
        <div className="flex flex-col sm:flex-row items-center justify-between gap-3 pt-4 border-t border-slate-200/60 dark:border-zinc-800/60 text-xs">
          <span className="text-slate-500 dark:text-zinc-400">
            Page <strong>{safeCurrentPage}</strong> of <strong>{totalPages}</strong>
          </span>

          <div className="flex items-center gap-1">
            <button
              type="button"
              disabled={safeCurrentPage === 1}
              onClick={() => handlePageChange(1)}
              className="p-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 disabled:opacity-30 disabled:cursor-not-allowed hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors cursor-pointer"
              title="First Page"
            >
              <ChevronsLeft className="h-4 w-4" />
            </button>
            <button
              type="button"
              disabled={safeCurrentPage === 1}
              onClick={() => handlePageChange(safeCurrentPage - 1)}
              className="p-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 disabled:opacity-30 disabled:cursor-not-allowed hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors cursor-pointer"
              title="Previous Page"
            >
              <ChevronLeft className="h-4 w-4" />
            </button>

            {/* Jump Buttons */}
            {(() => {
              const maxVisible = 5
              let startPage = Math.max(1, safeCurrentPage - Math.floor(maxVisible / 2))
              const endPage = Math.min(totalPages, startPage + maxVisible - 1)
              if (endPage - startPage + 1 < maxVisible) {
                startPage = Math.max(1, endPage - maxVisible + 1)
              }
              return Array.from({ length: endPage - startPage + 1 }, (_, i) => startPage + i).map((pageNum) => {
                const isCurrent = pageNum === safeCurrentPage
                return (
                  <button
                    key={pageNum}
                    type="button"
                    onClick={() => handlePageChange(pageNum)}
                    className={`w-7 h-7 rounded-lg text-xs font-bold transition-all cursor-pointer ${
                      isCurrent
                        ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 shadow-xs"
                        : "text-slate-600 dark:text-zinc-400 hover:bg-slate-100 dark:hover:bg-zinc-800"
                    }`}
                  >
                    {pageNum}
                  </button>
                )
              })
            })()}

            <button
              type="button"
              disabled={safeCurrentPage === totalPages}
              onClick={() => handlePageChange(safeCurrentPage + 1)}
              className="p-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 disabled:opacity-30 disabled:cursor-not-allowed hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors cursor-pointer"
              title="Next Page"
            >
              <ChevronRight className="h-4 w-4" />
            </button>
            <button
              type="button"
              disabled={safeCurrentPage === totalPages}
              onClick={() => handlePageChange(totalPages)}
              className="p-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 disabled:opacity-30 disabled:cursor-not-allowed hover:bg-slate-100 dark:hover:bg-zinc-800 transition-colors cursor-pointer"
              title="Last Page"
            >
              <ChevronsRight className="h-4 w-4" />
            </button>
          </div>
        </div>
      )}
    </div>
  )
}
