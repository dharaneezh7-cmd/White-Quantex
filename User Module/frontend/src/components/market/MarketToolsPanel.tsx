import React, { useMemo, useState } from "react"
import { Calculator, TrendingUp, Target, Percent, Wallet } from "lucide-react"

type ToolTab = "returns" | "pnl" | "targets" | "cagr"

function formatInr(amount: number): string {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2,
  }).format(Number.isFinite(amount) ? amount : 0)
}

export function MarketToolsPanel() {
  const [activeTool, setActiveTool] = useState<ToolTab>("returns")

  // 1. Returns / SIP Calculator state
  const [mode, setMode] = useState<"SIP" | "LUMPSUM">("SIP")
  const [investAmount, setInvestAmount] = useState("5000")
  const [annualReturnPct, setAnnualReturnPct] = useState("12")
  const [years, setYears] = useState("5")

  // 2. P&L & Brokerage state
  const [buyPrice, setBuyPrice] = useState("1000")
  const [sellPrice, setSellPrice] = useState("1120")
  const [qty, setQty] = useState("25")

  // 3. Target & Stop-Loss state
  const [entryPrice, setEntryPrice] = useState("1500")
  const [targetPct, setTargetPct] = useState("10")
  const [stopLossPct, setStopLossPct] = useState("4")
  const [capital, setCapital] = useState("25000")

  // 4. CAGR state
  const [initialVal, setInitialVal] = useState("100000")
  const [finalVal, setFinalVal] = useState("185000")
  const [cagrYears, setCagrYears] = useState("4")

  const returnsResult = useMemo(() => {
    const p = Math.max(0, Number(investAmount) || 0)
    const r = Math.max(0, Number(annualReturnPct) || 0)
    const t = Math.max(1, Number(years) || 1)

    if (mode === "LUMPSUM") {
      const total = p * Math.pow(1 + r / 100, t)
      return { invested: p, estReturns: total - p, total }
    }

    const months = t * 12
    const monthlyRate = r / 12 / 100
    const invested = p * months
    const total =
      monthlyRate === 0
        ? invested
        : p * ((Math.pow(1 + monthlyRate, months) - 1) / monthlyRate) * (1 + monthlyRate)
    return { invested, estReturns: total - invested, total }
  }, [mode, investAmount, annualReturnPct, years])

  const pnlResult = useMemo(() => {
    const buy = Math.max(0, Number(buyPrice) || 0)
    const sell = Math.max(0, Number(sellPrice) || 0)
    const q = Math.max(0, Math.floor(Number(qty) || 0))
    const buyVal = buy * q
    const sellVal = sell * q
    const grossPnl = sellVal - buyVal
    // Approximate NSE delivery/intraday statutory + brokerage charges (~0.12% of turnover)
    const charges = (buyVal + sellVal) * 0.0012
    const netPnl = grossPnl - charges
    const roi = buyVal > 0 ? (netPnl / buyVal) * 100 : 0
    return { buyVal, grossPnl, charges, netPnl, roi }
  }, [buyPrice, sellPrice, qty])

  const targetResult = useMemo(() => {
    const entry = Math.max(0, Number(entryPrice) || 0)
    const tPct = Math.max(0, Number(targetPct) || 0)
    const slPct = Math.max(0, Number(stopLossPct) || 0)
    const cap = Math.max(0, Number(capital) || 0)

    const shares = entry > 0 ? Math.floor(cap / entry) : 0
    const targetPrice = entry * (1 + tPct / 100)
    const stopPrice = entry * (1 - slPct / 100)
    const maxProfit = (targetPrice - entry) * shares
    const maxLoss = (entry - stopPrice) * shares
    const rrRatio = slPct > 0 ? (tPct / slPct).toFixed(2) : "∞"
    return { shares, targetPrice, stopPrice, maxProfit, maxLoss, rrRatio }
  }, [entryPrice, targetPct, stopLossPct, capital])

  const cagrResult = useMemo(() => {
    const init = Math.max(0, Number(initialVal) || 0)
    const fin = Math.max(0, Number(finalVal) || 0)
    const y = Math.max(0.1, Number(cagrYears) || 1)
    if (init <= 0 || fin <= 0) return { cagr: 0, absPct: 0, gain: 0 }
    const cagr = (Math.pow(fin / init, 1 / y) - 1) * 100
    const absPct = ((fin - init) / init) * 100
    return { cagr, absPct, gain: fin - init }
  }, [initialVal, finalVal, cagrYears])

  const tools = [
    { id: "returns" as ToolTab, label: "Returns & SIP", icon: TrendingUp },
    { id: "pnl" as ToolTab, label: "P&L & Charges", icon: Wallet },
    { id: "targets" as ToolTab, label: "Target & Stop-Loss", icon: Target },
    { id: "cagr" as ToolTab, label: "CAGR", icon: Percent },
  ]

  return (
    <div className="pt-4 border-t border-slate-200 dark:border-white/15 space-y-3">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <div className="h-5 w-5 rounded-md bg-emerald-500/10 flex items-center justify-center">
            <Calculator className="h-3.5 w-3.5 text-emerald-600 dark:text-[#00d09c]" />
          </div>
          <h3 className="text-xs sm:text-sm font-bold text-slate-900 dark:text-white">
            Market Tools &amp; Calculators
          </h3>
        </div>
        <span className="text-[10px] font-semibold text-slate-500 dark:text-zinc-400">
          Instant Estimates
        </span>
      </div>

      {/* Tool Selector */}
      <div className="flex items-center gap-1.5 overflow-x-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {tools.map((t) => {
          const isActive = activeTool === t.id
          const Icon = t.icon
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => setActiveTool(t.id)}
              className={`shrink-0 whitespace-nowrap px-2.5 py-1.5 rounded-lg text-[11px] font-semibold transition-all cursor-pointer flex items-center gap-1.5 ${
                isActive
                  ? "bg-slate-900 text-white dark:bg-white dark:text-zinc-950 font-bold"
                  : "bg-slate-100 dark:bg-zinc-900 text-slate-600 dark:text-zinc-400 hover:text-slate-900 dark:hover:text-white"
              }`}
            >
              <Icon className={`h-3.5 w-3.5 ${isActive ? "text-[#00d09c]" : ""}`} />
              <span>{t.label}</span>
            </button>
          )
        })}
      </div>

      {/* 1. Returns & SIP */}
      {activeTool === "returns" && (
        <div className="space-y-3">
          <div className="inline-flex rounded-lg bg-slate-100 dark:bg-zinc-900 p-0.5 text-[11px] font-bold">
            {(["SIP", "LUMPSUM"] as const).map((m) => (
              <button
                key={m}
                type="button"
                onClick={() => setMode(m)}
                className={`px-3 py-1 rounded-md cursor-pointer transition-colors ${
                  mode === m
                    ? "bg-[#00d09c] text-zinc-950"
                    : "text-slate-500 dark:text-zinc-400"
                }`}
              >
                {m === "SIP" ? "Monthly SIP" : "Lumpsum"}
              </button>
            ))}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>{mode === "SIP" ? "Monthly Amount (₹)" : "Investment (₹)"}</span>
              <input
                type="number"
                min={0}
                value={investAmount}
                onChange={(e) => setInvestAmount(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Expected Return (% p.a.)</span>
              <input
                type="number"
                min={0}
                step="0.5"
                value={annualReturnPct}
                onChange={(e) => setAnnualReturnPct(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Time Period (Years)</span>
              <input
                type="number"
                min={1}
                max={50}
                value={years}
                onChange={(e) => setYears(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
          </div>

          <div className="grid grid-cols-3 gap-2 pt-1">
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Invested</span>
              <span className="text-xs sm:text-sm font-black font-mono text-slate-900 dark:text-white">
                {formatInr(returnsResult.invested)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Est. Returns</span>
              <span className="text-xs sm:text-sm font-black font-mono text-emerald-600 dark:text-[#00d09c]">
                +{formatInr(returnsResult.estReturns)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Total Value</span>
              <span className="text-xs sm:text-sm font-black font-mono text-slate-900 dark:text-white">
                {formatInr(returnsResult.total)}
              </span>
            </div>
          </div>
        </div>
      )}

      {/* 2. P&L & Brokerage */}
      {activeTool === "pnl" && (
        <div className="space-y-3">
          <div className="grid grid-cols-3 gap-2.5">
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Buy Price (₹)</span>
              <input
                type="number"
                min={0}
                value={buyPrice}
                onChange={(e) => setBuyPrice(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Sell Price (₹)</span>
              <input
                type="number"
                min={0}
                value={sellPrice}
                onChange={(e) => setSellPrice(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Quantity</span>
              <input
                type="number"
                min={1}
                value={qty}
                onChange={(e) => setQty(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
          </div>

          <div className="grid grid-cols-3 gap-2 pt-1">
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Gross P&amp;L</span>
              <span className={`text-xs sm:text-sm font-black font-mono ${pnlResult.grossPnl >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                {pnlResult.grossPnl >= 0 ? "+" : ""}{formatInr(pnlResult.grossPnl)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Est. Charges</span>
              <span className="text-xs sm:text-sm font-black font-mono text-slate-900 dark:text-white">
                {formatInr(pnlResult.charges)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Net P&amp;L ({pnlResult.roi.toFixed(2)}%)</span>
              <span className={`text-xs sm:text-sm font-black font-mono ${pnlResult.netPnl >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                {pnlResult.netPnl >= 0 ? "+" : ""}{formatInr(pnlResult.netPnl)}
              </span>
            </div>
          </div>
        </div>
      )}

      {/* 3. Target & Stop-Loss */}
      {activeTool === "targets" && (
        <div className="space-y-3">
          <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Entry Price (₹)</span>
              <input
                type="number"
                min={0}
                value={entryPrice}
                onChange={(e) => setEntryPrice(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Target (%)</span>
              <input
                type="number"
                min={0}
                value={targetPct}
                onChange={(e) => setTargetPct(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Stop-Loss (%)</span>
              <input
                type="number"
                min={0}
                value={stopLossPct}
                onChange={(e) => setStopLossPct(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Capital (₹)</span>
              <input
                type="number"
                min={0}
                value={capital}
                onChange={(e) => setCapital(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
          </div>

          <div className="grid grid-cols-3 gap-2 pt-1">
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Target ({targetResult.shares} qty)</span>
              <span className="text-xs sm:text-sm font-black font-mono text-emerald-600 dark:text-[#00d09c]">
                {formatInr(targetResult.targetPrice)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Stop-Loss</span>
              <span className="text-xs sm:text-sm font-black font-mono text-rose-500">
                {formatInr(targetResult.stopPrice)}
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Risk : Reward</span>
              <span className="text-xs sm:text-sm font-black font-mono text-slate-900 dark:text-white">
                1 : {targetResult.rrRatio}
              </span>
            </div>
          </div>
        </div>
      )}

      {/* 4. CAGR */}
      {activeTool === "cagr" && (
        <div className="space-y-3">
          <div className="grid grid-cols-3 gap-2.5">
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Initial Value (₹)</span>
              <input
                type="number"
                min={0}
                value={initialVal}
                onChange={(e) => setInitialVal(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Final Value (₹)</span>
              <input
                type="number"
                min={0}
                value={finalVal}
                onChange={(e) => setFinalVal(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
            <label className="space-y-1 text-[11px] text-slate-500 dark:text-zinc-400 font-semibold">
              <span>Years</span>
              <input
                type="number"
                min={1}
                value={cagrYears}
                onChange={(e) => setCagrYears(e.target.value)}
                className="w-full rounded-xl bg-slate-100 dark:bg-zinc-900 px-3 py-2 text-xs font-mono font-bold text-slate-900 dark:text-white focus:outline-none"
              />
            </label>
          </div>

          <div className="grid grid-cols-3 gap-2 pt-1">
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">CAGR</span>
              <span className={`text-xs sm:text-sm font-black font-mono ${cagrResult.cagr >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                {cagrResult.cagr >= 0 ? "+" : ""}{cagrResult.cagr.toFixed(2)}%
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Total Return</span>
              <span className={`text-xs sm:text-sm font-black font-mono ${cagrResult.absPct >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                {cagrResult.absPct >= 0 ? "+" : ""}{cagrResult.absPct.toFixed(2)}%
              </span>
            </div>
            <div>
              <span className="text-[10px] uppercase text-slate-400 block font-bold">Net Gain</span>
              <span className={`text-xs sm:text-sm font-black font-mono ${cagrResult.gain >= 0 ? "text-emerald-600 dark:text-[#00d09c]" : "text-rose-500"}`}>
                {cagrResult.gain >= 0 ? "+" : ""}{formatInr(cagrResult.gain)}
              </span>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
