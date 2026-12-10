import mongoose from "mongoose"

const tradeOrderSchema = new mongoose.Schema(
  {
    userId: {
      type: String,
      required: true,
      index: true,
    },
    orderNumber: {
      type: String,
      required: true,
      unique: true,
    },
    symbol: {
      type: String,
      required: true,
      uppercase: true,
      trim: true,
    },
    name: {
      type: String,
      default: "",
    },
    exchange: {
      type: String,
      default: "NSE",
    },
    side: {
      type: String,
      enum: ["BUY", "SELL"],
      required: true,
    },
    quantity: {
      type: Number,
      required: true,
      min: 1,
    },
    price: {
      type: Number,
      required: true,
      min: 0,
    },
    totalAmount: {
      type: Number,
      required: true,
      min: 0,
    },
    realizedPnl: {
      type: Number,
      default: 0,
    },
    status: {
      type: String,
      default: "FILLED",
    },
  },
  { timestamps: true }
)

tradeOrderSchema.index({ userId: 1, createdAt: -1 })

const TradeOrder = mongoose.models.TradeOrder || mongoose.model("TradeOrder", tradeOrderSchema)
export default TradeOrder
