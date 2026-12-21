import express from "express"
import { getIndianStocks, streamIndianStocks, searchStocks, getStockHistory, getStockDetails } from "../controllers/stockController.mjs"

const router = express.Router()

router.get("/", getIndianStocks)
router.get("/stream", streamIndianStocks)
router.get("/search", searchStocks)
router.get("/history", getStockHistory)
router.get("/details", getStockDetails)

export default router
