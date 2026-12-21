import React, { useState, useEffect, useMemo } from "react"
import {
  Briefcase,
  TrendingUp,
  TrendingDown,
  RefreshCw,
  Radio,
  Lock,
  ArrowUpRight,
  ArrowDownRight,
} from "lucide-react"
import type { LiveIndianStockQuote } from "./StockTickerGrid"

export interface StockHoldingItem {
  _id: string
  symbol: string
  buyPrice: number
  quantity: number
  notes?: string
  createdAt?: string
}

interface OwnedStocksPanelProps {
  holdings: StockHoldingItem[]
  cashBalance: number
  initialGrant?: number
  isLoading?: boolean
  onRefresh?: () => void
  onSelectStock?: (symbol: string) => void
  onTradeStock?: (symbol: string, side: "BUY" | "SELL") => void
}

function formatInr(val: number) {
  return `₹${Number(val || 0).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`
}

export function OwnedStocksPanel({
  holdings,
  cashBalance,
  initialGrant = 100000,
  isLoading = false,
  onRefresh,
  onSelectStock,
  onTradeStock,
}: OwnedStocksPanelProps) {
  const [liveMap, setLiveMap] = useState<Record<string, LiveIndianStockQuote>>({})
  const [isStreamConnected, setIsStreamConnected] = useState(false)

  const symbolsKey = useMemo(
    () => [...new Set(holdings.map((h) => h.symbol.trim().toUpperCase()).filter(Boolean))].sort().join(","),
    [holdings]
  )

  useEffect(() => {
    if (!symbolsKey) {
      setIsStreamConnected(false)
      return
    }

    const springBase = import.meta.env.VITE_SPRING_BASE_URL || "/api/spring"
    const streamUrl = `${springBase}/stocks/stream?symbols=${encodeURIComponent(symbolsKey)}`
    const es = new EventSource(streamUrl)

    es.addEventListener("stocks", (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data)
        const list: LiveIndianStockQuote[] = data?.stocks || []
        const next: Record<string, LiveIndianStockQuote> = {}
        for (const item of list) {
          if (item?.symbol) next[item.symbol.toUpperCase()] = item
        }
        setLiveMap((prev) => ({ ...prev, ...next }))
        setIsStreamConnected(true)
      } catch {}
    })

    es.onerror = () => {
      setIsStreamConnected(false)
    }

    return () => {
      es.close()
      setIsStreamConnected(false)
    }
  }, [symbolsKey])

  const summary = useMemo(() => {
    let totalInvested = 0
    let currentValue = 0

    for (const h of holdings) {
      const invested = h.buyPrice * h.quantity
      const quote = liveMap[h.symbol.toUpperCase()]
      const currentPrice = quote ? quote.price : h.buyPrice
      totalInvested += invested
      currentValue += currentPrice * h.quantity
    }

    const pnl = currentValue - totalInvested
    const pnlPercent = totalInvested > 0 ? (pnl / totalInvested) * 100 : 0
    return {
      totalInvested,
      currentValue,
      pnl,
      pnlPercent,
      isPositive: pnl >= 0,
    }
  }, [holdings, liveMap])

  return (
    <div className="p-4 sm:p-5 rounded-2xl bg-white dark:bg-zinc-900/40 border border-slate-200/80 dark:border-zinc-800/60 shadow-xs space-y-4">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 pb-3 border-b border-slate-100 dark:border-zinc-800/80">
        <div className="flex items-center gap-2.5">
          <div className="h-9 w-9 rounded-xl bg-emerald-500/10 text-[#00d09c] flex items-center justify-center shrink-0">
            <Briefcase className="h-4 w-4" />
          </div>
          <div>
            <h3 className="text-sm font-extrabold text-slate-900 dark:text-white flex items-center gap-2 flex-wrap">
              <span>Live Stock Holdings &amp; Locked Trading Wallet</span>
              {isStreamConnected && (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-bold bg-emerald-500/10 text-[#00d09c]">
                  <Radio className="h-2.5 w-2.5 animate-pulse" />
                  Live
                </span>
              )}
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] font-bold bg-amber-500/10 text-amber-600 dark:text-amber-400 border border-amber-500/20">
                <Lock className="h-2.5 w-2.5" />
                {formatInr(initialGrant)} Locked Capital
              </span>
            </h3>
            <p className="text-[11px] text-slate-500 dark:text-zinc-400">
              Buy or sell Indian NSE/BSE stocks anytime. Trading capital is locked at {formatInr(initialGrant)}.
            </p>
          </div>
        </div>

        {onRefresh && (
          <button
            type="button"
            onClick={onRefresh}
            className="px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-zinc-800 text-xs font-semibold text-slate-600 dark:text-zinc-300 hover:bg-slate-100 dark:hover:bg-zinc-800 flex items-center gap-1.5 self-start sm:self-auto cursor-pointer"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${isLoading ? "animate-spin" : ""}`} />
            <span>Sync</span>
          </button>
        )}
      </div>

      {/* KPI Summary Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
        <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-950/70 border border-slate-200/70 dark:border-zinc-800">
          <span className="text-[10px] uppercase font-bold tracking-wider text-slate-400 flex items-center gap-1">
            <Lock className="h-3 w-3 text-amber-500" />
            Available Cash
          </span>
          <span className="text-base sm:text-lg font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
            {formatInr(cashBalance)}
          </span>
        </div>

        <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-950/70 border border-slate-200/70 dark:border-zinc-800">
          <span className="text-[10px] uppercase font-bold tracking-wider text-slate-400 block">
            Total Invested
          </span>
          <span className="text-base sm:text-lg font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
            {formatInr(summary.totalInvested)}
          </span>
        </div>

        <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-950/70 border border-slate-200/70 dark:border-zinc-800">
          <span className="text-[10px] uppercase font-bold tracking-wider text-slate-400 block">
            Current Value
          </span>
          <span className="text-base sm:text-lg font-black font-mono text-slate-900 dark:text-white mt-0.5 block">
            {formatInr(summary.currentValue)}
          </span>
        </div>

        <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-zinc-950/70 border border-slate-200/70 dark:border-zinc-800">
          <span className="text-[10px] uppercase font-bold tracking-wider text-slate-400 block">
            Unrealized P&amp;L
          </span>
          <div className="flex items-baseline gap-1.5 mt-0.5 flex-wrap">
            <span
              className={`text-base sm:text-lg font-black font-mono ${
                summary.isPositive ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-400"
              }`}
            >
              {summary.isPositive ? "+" : ""}
              {formatInr(summary.pnl)}
            </span>
            <span
              className={`text-xs font-mono font-bold ${
                summary.isPositive ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-400"
              }`}
            >
              ({summary.isPositive ? "+" : ""}
              {summary.pnlPercent.toFixed(2)}%)
            </span>
          </div>
        </div>
      </div>

      {/* Holdings List */}
      {holdings.length === 0 ? (
        <div className="p-8 text-center rounded-xl bg-slate-50 dark:bg-zinc-950/40 border border-dashed border-slate-200 dark:border-zinc-800 text-xs text-slate-500 dark:text-zinc-400 space-y-1">
          <p className="font-bold text-slate-700 dark:text-zinc-200">No active stock holdings yet</p>
          <p>
            You have <strong>{formatInr(cashBalance)}</strong> available. Click <strong>Buy / Sell</strong> on any Indian NSE/BSE stock in the Stock Screener or Index to start trading.
          </p>
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse text-xs">
            <thead>
              <tr className="border-b border-slate-200/80 dark:border-zinc-800 text-[10px] uppercase tracking-wider text-slate-500 dark:text-zinc-400">
                <th className="py-2.5 px-3">Stock</th>
                <th className="py-2.5 px-3 text-right">Shares</th>
                <th className="py-2.5 px-3 text-right">Avg Buy Price</th>
                <th className="py-2.5 px-3 text-right">Live Price</th>
                <th className="py-2.5 px-3 text-right">Current Value</th>
                <th className="py-2.5 px-3 text-right">P&amp;L</th>
                <th className="py-2.5 px-3 text-right">Trade</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-zinc-800/60">
              {holdings.map((h) => {
                const quote = liveMap[h.symbol.toUpperCase()]
                const livePrice = quote ? quote.price : h.buyPrice
                const invested = h.buyPrice * h.quantity
                const current = livePrice * h.quantity
                const pnl = current - invested
                const pct = invested > 0 ? (pnl / invested) * 100 : 0
                const isPos = pnl >= 0

                return (
                  <tr
                    key={h._id}
                    onClick={() => onSelectStock?.(h.symbol)}
                    className="hover:bg-slate-50 dark:hover:bg-zinc-800/40 transition-colors cursor-pointer"
                  >
                    <td className="py-3 px-3">
                      <span className="font-mono font-bold text-slate-900 dark:text-white">{h.symbol}</span>
                      {h.notes && (
                        <span className="block text-[10px] text-slate-400 truncate max-w-[180px]">{h.notes}</span>
                      )}
                    </td>
                    <td className="py-3 px-3 text-right font-mono font-semibold text-slate-700 dark:text-zinc-300">
                      {h.quantity}
                    </td>
                    <td className="py-3 px-3 text-right font-mono text-slate-700 dark:text-zinc-300">
                      {formatInr(h.buyPrice)}
                    </td>
                    <td className="py-3 px-3 text-right font-mono font-bold text-slate-900 dark:text-white">
                      {formatInr(livePrice)}
                    </td>
                    <td className="py-3 px-3 text-right font-mono font-bold text-slate-900 dark:text-white">
                      {formatInr(current)}
                    </td>
                    <td className="py-3 px-3 text-right font-mono font-bold">
                      <span
                        className={`inline-flex items-center gap-1 ${
                          isPos ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-600 dark:text-rose-400"
                        }`}
                      >
                        {isPos ? <TrendingUp className="h-3 w-3" /> : <TrendingDown className="h-3 w-3" />}
                        {isPos ? "+" : ""}
                        {formatInr(pnl)} ({isPos ? "+" : ""}
                        {pct.toFixed(2)}%)
                      </span>
                    </td>
                    <td className="py-3 px-3 text-right" onClick={(e) => e.stopPropagation()}>
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => onTradeStock?.(h.symbol, "BUY")}
                          className="px-2.5 py-1 rounded-lg bg-[#00d09c]/15 hover:bg-[#00d09c]/25 text-[#00a87e] dark:text-[#00d09c] font-bold text-[11px] inline-flex items-center gap-0.5 cursor-pointer"
                        >
                          <ArrowUpRight className="h-3 w-3" />
                          Buy
                        </button>
                        <button
                          type="button"
                          onClick={() => onTradeStock?.(h.symbol, "SELL")}
                          className="px-2.5 py-1 rounded-lg bg-rose-500/15 hover:bg-rose-500/25 text-rose-600 dark:text-rose-400 font-bold text-[11px] inline-flex items-center gap-0.5 cursor-pointer"
                        >
                          <ArrowDownRight className="h-3 w-3" />
                          Sell
                        </button>
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
