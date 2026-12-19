import crypto from "crypto"
import express from "express"
import TradingWallet from "../models/TradingWallet.mjs"
import StockHolding from "../models/StockHolding.mjs"
import TradeOrder from "../models/TradeOrder.mjs"
import { fetchSingleQuote } from "../controllers/stockController.mjs"

const router = express.Router()

const INITIAL_TRADING_GRANT_INR = 100000

function resolveUserId(req) {
  return String(req.headers["x-wq-user-id"] || req.query.userId || "default").trim() || "default"
}

function isIndianTradableStock(quote, rawSymbol) {
  if (!quote) return false
  const sym = String(quote.symbol || rawSymbol || "").toUpperCase()
  const exch = String(quote.exchange || "").toUpperCase()
  const curr = String(quote.currency || "").toUpperCase()
  if (sym.startsWith("^")) return false // Market indices cannot be directly bought/sold
  return curr === "INR" || sym.endsWith(".NS") || sym.endsWith(".BO") || exch === "NSE" || exch === "BSE" || exch === "NSI"
}

async function getOrCreateWallet(userId) {
  let wallet = await TradingWallet.findOne({ userId })
  if (!wallet) {
    wallet = await TradingWallet.create({
      userId,
      initialGrant: INITIAL_TRADING_GRANT_INR,
      cashBalance: INITIAL_TRADING_GRANT_INR,
      locked: true,
      currency: "INR",
    })
  }
  return wallet
}

/**
 * GET /api/trading/wallet
 * Returns user's locked ₹1,00,000 trading wallet (auto-created for new & existing users).
 */
router.get("/wallet", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const wallet = await getOrCreateWallet(userId)
    const holdings = await StockHolding.find({ userId }).sort({ createdAt: -1 }).lean()
    const ordersCount = await TradeOrder.countDocuments({ userId })
    return res.json({
      success: true,
      data: {
        wallet,
        holdings,
        ordersCount,
      },
    })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to load trading wallet" })
  }
})

/**
 * GET /api/trading/orders
 * Returns user's executed BUY / SELL stock orders.
 */
router.get("/orders", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const orders = await TradeOrder.find({ userId }).sort({ createdAt: -1 }).limit(100).lean()
    return res.json({ success: true, data: orders })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to fetch trade orders", data: [] })
  }
})

/**
 * POST /api/trading/buy
 * Buy shares of an Indian NSE/BSE (₹) stock using the locked ₹1,00,000 wallet.
 */
router.post("/buy", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const rawSymbol = String(req.body?.symbol || "").trim().toUpperCase()
    const quantity = Number(req.body?.quantity)

    if (!rawSymbol) {
      return res.status(400).json({ success: false, message: "Stock symbol is required" })
    }
    if (!Number.isInteger(quantity) || quantity < 1) {
      return res.status(400).json({ success: false, message: "Quantity must be a whole number of at least 1 share" })
    }

    const quote = await fetchSingleQuote(rawSymbol, true)
    if (!quote || !quote.price || quote.price <= 0) {
      return res.status(404).json({ success: false, message: `Live price unavailable for ${rawSymbol}` })
    }
    if (!isIndianTradableStock(quote, rawSymbol)) {
      return res.status(400).json({
        success: false,
        message: "Only Indian NSE/BSE (₹) stocks can be traded with the ₹1,00,000 trading wallet.",
      })
    }

    await getOrCreateWallet(userId)

    const totalCost = Number((quote.price * quantity).toFixed(2))
    const updatedWallet = await TradingWallet.findOneAndUpdate(
      { userId, cashBalance: { $gte: totalCost } },
      { $inc: { cashBalance: -totalCost } },
      { new: true }
    )

    if (!updatedWallet) {
      const currentWallet = await TradingWallet.findOne({ userId }).lean()
      const avail = currentWallet?.cashBalance ?? 0
      return res.status(400).json({
        success: false,
        message: `Insufficient locked trading balance. Needed ₹${totalCost.toLocaleString("en-IN")}, available ₹${avail.toLocaleString("en-IN")}.`,
      })
    }

    const canonicalSymbol = String(quote.symbol || rawSymbol).toUpperCase()
    let holding = await StockHolding.findOne({ userId, symbol: canonicalSymbol })
    if (holding) {
      const totalQty = holding.quantity + quantity
      const weightedAvg = ((holding.buyPrice * holding.quantity) + totalCost) / totalQty
      holding.quantity = totalQty
      holding.buyPrice = Number(weightedAvg.toFixed(2))
      holding.notes = quote.name || holding.notes
      await holding.save()
    } else {
      holding = await StockHolding.create({
        userId,
        symbol: canonicalSymbol,
        buyPrice: Number(quote.price.toFixed(2)),
        quantity,
        notes: quote.name || "",
      })
    }

    const order = await TradeOrder.create({
      userId,
      orderNumber: `ORD-BUY-${Date.now()}-${crypto.randomBytes(4).toString("hex").toUpperCase()}`,
      symbol: canonicalSymbol,
      name: quote.name || canonicalSymbol,
      exchange: quote.exchange || "NSE",
      side: "BUY",
      quantity,
      price: Number(quote.price.toFixed(2)),
      totalAmount: totalCost,
      realizedPnl: 0,
      status: "FILLED",
    })

    return res.status(201).json({
      success: true,
      message: `Bought ${quantity} shares of ${canonicalSymbol} at ₹${quote.price.toFixed(2)}`,
      data: {
        wallet: updatedWallet,
        holding,
        order,
      },
    })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Buy order failed" })
  }
})

/**
 * POST /api/trading/sell
 * Sell shares from an existing holding at live market price and credit ₹ proceeds to wallet.
 */
router.post("/sell", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const rawSymbol = String(req.body?.symbol || "").trim().toUpperCase()
    const quantity = Number(req.body?.quantity)

    if (!rawSymbol) {
      return res.status(400).json({ success: false, message: "Stock symbol is required" })
    }
    if (!Number.isInteger(quantity) || quantity < 1) {
      return res.status(400).json({ success: false, message: "Quantity must be a whole number of at least 1 share" })
    }

    const quote = await fetchSingleQuote(rawSymbol, true)
    if (!quote || !quote.price || quote.price <= 0) {
      return res.status(404).json({ success: false, message: `Live price unavailable for ${rawSymbol}` })
    }

    const canonicalSymbol = String(quote.symbol || rawSymbol).toUpperCase()
    const holding = await StockHolding.findOne({
      userId,
      symbol: { $in: [canonicalSymbol, rawSymbol] },
    })

    if (!holding || holding.quantity < quantity) {
      const owned = holding?.quantity || 0
      return res.status(400).json({
        success: false,
        message: `Insufficient shares to sell. Owned ${owned} shares of ${canonicalSymbol}.`,
      })
    }

    const proceeds = Number((quote.price * quantity).toFixed(2))
    const realizedPnl = Number(((quote.price - holding.buyPrice) * quantity).toFixed(2))

    if (holding.quantity === quantity) {
      await StockHolding.deleteOne({ _id: holding._id })
    } else {
      holding.quantity -= quantity
      await holding.save()
    }

    await getOrCreateWallet(userId)
    const updatedWallet = await TradingWallet.findOneAndUpdate(
      { userId },
      { $inc: { cashBalance: proceeds } },
      { new: true }
    )

    const order = await TradeOrder.create({
      userId,
      orderNumber: `ORD-SELL-${Date.now()}-${crypto.randomBytes(4).toString("hex").toUpperCase()}`,
      symbol: canonicalSymbol,
      name: quote.name || canonicalSymbol,
      exchange: quote.exchange || "NSE",
      side: "SELL",
      quantity,
      price: Number(quote.price.toFixed(2)),
      totalAmount: proceeds,
      realizedPnl,
      status: "FILLED",
    })

    return res.status(201).json({
      success: true,
      message: `Sold ${quantity} shares of ${canonicalSymbol} at ₹${quote.price.toFixed(2)}`,
      data: {
        wallet: updatedWallet,
        holding: holding.quantity > 0 ? holding : null,
        order,
      },
    })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Sell order failed" })
  }
})

export default router
