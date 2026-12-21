import React, { useEffect, useState } from "react"
import { TrendingUp, TrendingDown } from "lucide-react"
import { springApi } from "../../services/api/client"

interface LiveIndexItem {
  symbol: string
  name: string
  price: number
  change: number
  changePercent: number
  isPositive: boolean
}

const INDEX_SYMBOLS = ["^NSEI", "^BSESN", "^NSEBANK", "^CNXIT"]

const INDEX_DISPLAY_NAMES: Record<string, string> = {
  "^NSEI": "NIFTY 50",
  "^BSESN": "SENSEX",
  "^NSEBANK": "NIFTY BANK",
  "^CNXIT": "NIFTY IT",
}

export function MarketIndicesTicker() {
  const [indices, setIndices] = useState<LiveIndexItem[]>([])
  const [isLoading, setIsLoading] = useState(true)

  useEffect(() => {
    let active = true
    const symbolsParam = INDEX_SYMBOLS.join(",")

    springApi
      .get(`/stocks?symbols=${encodeURIComponent(symbolsParam)}`)
      .then((res) => {
        if (!active) return
        const list = Array.isArray(res.data?.data) ? res.data.data : []
        if (list.length > 0) {
          setIndices(list)
        }
      })
      .catch(() => {})
      .finally(() => {
        if (active) setIsLoading(false)
      })

    const springBase = import.meta.env.VITE_SPRING_BASE_URL || "/api/spring"
    const es = new EventSource(`${springBase}/stocks/stream?symbols=${encodeURIComponent(symbolsParam)}`)

    es.addEventListener("stocks", (e: MessageEvent) => {
      if (!active) return
      try {
        const data = JSON.parse(e.data)
        const list = Array.isArray(data?.stocks) ? data.stocks : []
        if (list.length > 0) {
          setIndices(list)
          setIsLoading(false)
        }
      } catch {}
    })

    return () => {
      active = false
      es.close()
    }
  }, [])

  if (isLoading && indices.length === 0) {
    return (
      <div className="w-full flex items-center gap-2 overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {INDEX_SYMBOLS.map((sym) => (
          <div
            key={sym}
            className="h-7 min-w-[200px] flex-1 shrink-0 rounded-lg bg-slate-100/60 dark:bg-zinc-900/60 animate-pulse"
          />
        ))}
      </div>
    )
  }

  return (
    <div className="w-full flex items-center gap-3 overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
      {indices.map((idx) => {
        const isPos = idx.isPositive
        const changePct = Number(idx.changePercent || 0)
        const changeVal = Number(idx.change || 0)
        const sign = changeVal >= 0 ? "+" : ""
        const pctSign = changePct >= 0 ? "+" : ""
        const label = INDEX_DISPLAY_NAMES[idx.symbol] || idx.name

        return (
          <div
            key={idx.symbol}
            className="shrink-0 lg:flex-1 px-1.5 py-1 flex items-center justify-between gap-2 whitespace-nowrap"
          >
            <div className="flex items-center gap-1.5 min-w-0">
              <span className="font-bold text-[11px] text-slate-900 dark:text-zinc-100 truncate" title={idx.name}>
                {label}
              </span>
              <span className="font-mono text-[11px] text-slate-500 dark:text-zinc-400 shrink-0">
                {Number(idx.price || 0).toLocaleString("en-IN", { maximumFractionDigits: 2 })}
              </span>
            </div>
            <span
              className={`inline-flex items-center gap-1 font-mono text-[10px] font-bold px-1.5 py-0.5 rounded-full shrink-0 ${
                isPos
                  ? "text-emerald-600 dark:text-[#00d09c] bg-emerald-500/10 dark:bg-[#00d09c]/10"
                  : "text-rose-600 dark:text-rose-400 bg-rose-500/10"
              }`}
            >
              {isPos ? <TrendingUp className="h-2.5 w-2.5 shrink-0" /> : <TrendingDown className="h-2.5 w-2.5 shrink-0" />}
              <span>
                {sign}
                {changeVal.toFixed(2)} ({pctSign}
                {changePct.toFixed(2)}%)
              </span>
            </span>
          </div>
        )
      })}
    </div>
  )
}
