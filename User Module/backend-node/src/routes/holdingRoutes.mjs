import express from "express"
import StockHolding from "../models/StockHolding.mjs"

const router = express.Router()

function resolveUserId(req) {
  return String(req.headers["x-wq-user-id"] || req.query.userId || "default").trim() || "default"
}

/**
 * GET /api/holdings
 * List all owned stock holdings for the active user
 */
router.get("/", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const filter = userId === "default" ? {} : { $or: [{ userId }, { userId: "default" }] }
    const holdings = await StockHolding.find(filter).sort({ createdAt: -1 }).lean()
    return res.json({ success: true, data: holdings })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to fetch holdings", data: [] })
  }
})

/**
 * POST /api/holdings
 * Add a new stock holding
 */
router.post("/", async (req, res) => {
  try {
    const userId = resolveUserId(req)
    const symbol = String(req.body?.symbol || "").trim().toUpperCase()
    const buyPrice = Number(req.body?.buyPrice)
    const quantity = Number(req.body?.quantity)
    const notes = String(req.body?.notes || "").trim()

    if (!symbol) {
      return res.status(400).json({ success: false, message: "Stock symbol is required" })
    }
    if (!Number.isFinite(buyPrice) || buyPrice <= 0) {
      return res.status(400).json({ success: false, message: "Buy price must be a positive number" })
    }
    if (!Number.isFinite(quantity) || quantity <= 0) {
      return res.status(400).json({ success: false, message: "Quantity must be a positive number" })
    }

    const holding = await StockHolding.create({
      userId,
      symbol,
      buyPrice,
      quantity,
      notes,
    })

    return res.status(201).json({ success: true, data: holding })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to create holding" })
  }
})

/**
 * PUT /api/holdings/:id
 * Update an existing holding
 */
router.put("/:id", async (req, res) => {
  try {
    const updates = {}
    if (req.body?.symbol !== undefined) updates.symbol = String(req.body.symbol).trim().toUpperCase()
    if (req.body?.buyPrice !== undefined) updates.buyPrice = Number(req.body.buyPrice)
    if (req.body?.quantity !== undefined) updates.quantity = Number(req.body.quantity)
    if (req.body?.notes !== undefined) updates.notes = String(req.body.notes).trim()

    const updated = await StockHolding.findByIdAndUpdate(req.params.id, updates, { new: true, runValidators: true })
    if (!updated) {
      return res.status(404).json({ success: false, message: "Holding not found" })
    }
    return res.json({ success: true, data: updated })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to update holding" })
  }
})

/**
 * DELETE /api/holdings/:id
 * Delete a holding
 */
router.delete("/:id", async (req, res) => {
  try {
    const deleted = await StockHolding.findByIdAndDelete(req.params.id)
    if (!deleted) {
      return res.status(404).json({ success: false, message: "Holding not found" })
    }
    return res.json({ success: true, data: deleted })
  } catch (err) {
    return res.status(500).json({ success: false, message: err.message || "Failed to delete holding" })
  }
})

export default router
