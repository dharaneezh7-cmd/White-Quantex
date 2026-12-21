import React, { useState, useEffect, useMemo } from "react"
import { useParams, useSearchParams, useNavigate, Link } from "react-router"
import { useQuery } from "@tanstack/react-query"
import { ArrowLeft, CheckCircle2, Lock } from "lucide-react"
import { springApi } from "../../../services/api/client"
import { useAuthStore } from "../../../stores/auth-store"
import { StockTradeModal } from "../../../components/market/StockTradeModal"
import { AppErrorBoundary } from "../../../components/common/AppErrorBoundary"
import { MarketIndicesTicker } from "../../../components/market/MarketIndicesTicker"

const WATCHLIST_KEY = "portfolio_stock_watchlist"

export default function MarketSymbolPage() {
  const navigate = useNavigate()
  const { user, isAuthenticated } = useAuthStore()
  const isGuest = !isAuthenticated || !user
  const { symbol } = useParams<{ symbol: string }>()
  const [searchParams] = useSearchParams()
  const safeSymbol = decodeURIComponent(symbol || "RELIANCE.NS").toUpperCase()
  const initialSide = searchParams.get("side") === "SELL" ? "SELL" : "BUY"

  const [toastMessage, setToastMessage] = useState<string | null>(null)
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

  const { data: walletPayload, refetch: refetchWallet } = useQuery<{
    wallet: { cashBalance: number; initialGrant: number }
    holdings: Array<{ symbol: string; quantity: number; buyPrice: number }>
  }>({
    queryKey: ["node-trading-wallet"],
    queryFn: async () => {
      const res = await springApi.get("/trading/wallet")
      return res.data?.data
    },
    enabled: !isGuest,
    staleTime: 5_000,
  })

  const cashBalance = walletPayload?.wallet?.cashBalance ?? 100000
  const holdings = walletPayload?.holdings || []
  const activeHolding = useMemo(
    () => holdings.find((h) => h.symbol.toUpperCase() === safeSymbol) || null,
    [holdings, safeSymbol]
  )

  const isWatched = watchlist.includes(safeSymbol)
  const toggleWatchlist = () => {
    if (isGuest) {
      navigate("/login")
      return
    }
    setWatchlist((prev) => {
      const exists = prev.includes(safeSymbol)
      setToastMessage(exists ? `Removed ${safeSymbol} from Watchlist` : `Added ${safeSymbol} to Watchlist`)
      setTimeout(() => setToastMessage(null), 3000)
      return exists ? prev.filter((s) => s !== safeSymbol) : [safeSymbol, ...prev]
    })
  }

  const handleTradeSuccess = (msg: string) => {
    setToastMessage(msg)
    setTimeout(() => setToastMessage(null), 3500)
    refetchWallet()
  }

  return (
    <div className="min-h-screen bg-[#f8fafc] dark:bg-black text-slate-900 dark:text-white pb-20">
      <div className="sticky top-16 z-30 bg-[#f8fafc]/95 dark:bg-black/95 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-2">
          <MarketIndicesTicker />
        </div>
      </div>

      {toastMessage && (
        <div className="fixed bottom-6 right-6 z-50 px-4 py-3 rounded-xl bg-slate-900 dark:bg-zinc-900 text-white text-xs font-semibold shadow-2xl border border-slate-700 flex items-center gap-2.5">
          <CheckCircle2 className="h-4 w-4 text-[#00d09c]" />
          <span>{toastMessage}</span>
        </div>
      )}

      <div className="w-full max-w-6xl mx-auto px-4 sm:px-6 lg:px-8 py-6 space-y-5">
        {/* Top Breadcrumb Navigation */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Link
            to="/markets"
            className="inline-flex items-center gap-2 text-xs font-bold font-mono text-slate-600 dark:text-zinc-300 hover:text-slate-900 dark:hover:text-white px-3.5 py-2 rounded-xl bg-white dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 transition-colors shadow-2xs"
          >
            <ArrowLeft className="h-4 w-4" />
            <span>Back to Markets</span>
          </Link>

          <div className="flex items-center gap-3">
            <div className="px-3 py-1.5 rounded-xl bg-white dark:bg-zinc-900 border border-slate-200 dark:border-zinc-800 text-xs font-mono flex items-center gap-2">
              <Lock className="h-3.5 w-3.5 text-amber-500" />
              <span className="text-slate-500">Cash:</span>
              <strong className="text-slate-900 dark:text-white">
                ₹{cashBalance.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}
              </strong>
            </div>

            <div className="hidden sm:flex items-center gap-2 text-xs font-mono text-slate-400 dark:text-zinc-500">
              <span>Markets</span>
              <span>/</span>
              <span className="text-slate-900 dark:text-white font-bold">{safeSymbol}</span>
            </div>
          </div>
        </div>

        {/* Dedicated Full-Page Stock Inspector & Trading Terminal */}
        <AppErrorBoundary
          title="Stock Terminal Error"
          fallbackMessage="Unable to render the stock terminal. Please return to Markets."
        >
          <StockTradeModal
            symbol={safeSymbol}
            initialSide={initialSide}
            cashBalance={cashBalance}
            ownedQuantity={activeHolding?.quantity || 0}
            avgBuyPrice={activeHolding?.buyPrice || 0}
            isPage={true}
            isWatched={isWatched}
            onToggleWatchlist={toggleWatchlist}
            onClose={() => {}}
            onTradeSuccess={handleTradeSuccess}
          />
        </AppErrorBoundary>
      </div>
    </div>
  )
}
