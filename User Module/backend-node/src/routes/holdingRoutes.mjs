import express from "express"
import StockHolding from "../models/StockHolding.mjs"
import { requireAuth } from "../middleware/auth.mjs"

const router = express.Router()
router.use(requireAuth)

/**
 * GET /api/holdings
 * List all owned stock holdings for the authenticated user
 */
router.get("/", async (req, res) => {
  try {
    const holdings = await StockHolding.find({ userId: req.user.id }).sort({ createdAt: -1 }).lean()
    return res.json({ success: true, data: holdings })
  } catch (err) {
    return res.status(500).json({ success: false, message: "Failed to fetch holdings", data: [] })
  }
})

/**
 * POST /api/holdings
 * Add a new stock holding
 */
router.post("/", async (req, res) => {
  try {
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
      userId: req.user.id,
      symbol,
      buyPrice,
      quantity,
      notes,
    })

    return res.status(201).json({ success: true, data: holding })
  } catch (err) {
    return res.status(500).json({ success: false, message: "Failed to create holding" })
  }
})

/**
 * PUT /api/holdings/:id
 * Update an existing holding owned by the authenticated user
 */
router.put("/:id", async (req, res) => {
  try {
    const updates = {}
    if (req.body?.symbol !== undefined) {
      const symbol = String(req.body.symbol).trim().toUpperCase()
      if (!symbol) {
        return res.status(400).json({ success: false, message: "Stock symbol cannot be empty" })
      }
      updates.symbol = symbol
    }
    if (req.body?.buyPrice !== undefined) {
      const buyPrice = Number(req.body.buyPrice)
      if (!Number.isFinite(buyPrice) || buyPrice <= 0) {
        return res.status(400).json({ success: false, message: "Buy price must be a positive number" })
      }
      updates.buyPrice = buyPrice
    }
    if (req.body?.quantity !== undefined) {
      const quantity = Number(req.body.quantity)
      if (!Number.isFinite(quantity) || quantity <= 0) {
        return res.status(400).json({ success: false, message: "Quantity must be a positive number" })
      }
      updates.quantity = quantity
    }
    if (req.body?.notes !== undefined) updates.notes = String(req.body.notes).trim()

    const updated = await StockHolding.findOneAndUpdate(
      { _id: req.params.id, userId: req.user.id },
      updates,
      { new: true, runValidators: true }
    )
    if (!updated) {
      return res.status(404).json({ success: false, message: "Holding not found" })
    }
    return res.json({ success: true, data: updated })
  } catch (err) {
    return res.status(500).json({ success: false, message: "Failed to update holding" })
  }
})

/**
 * DELETE /api/holdings/:id
 * Delete a holding owned by the authenticated user
 */
router.delete("/:id", async (req, res) => {
  try {
    const deleted = await StockHolding.findOneAndDelete({ _id: req.params.id, userId: req.user.id })
    if (!deleted) {
      return res.status(404).json({ success: false, message: "Holding not found" })
    }
    return res.json({ success: true, message: "Holding deleted" })
  } catch (err) {
    return res.status(500).json({ success: false, message: "Failed to delete holding" })
  }
})

export default router
