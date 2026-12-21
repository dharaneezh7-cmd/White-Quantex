import mongoose from "mongoose"

const stockHoldingSchema = new mongoose.Schema(
  {
    userId: {
      type: String,
      default: "default",
      index: true,
    },
    symbol: {
      type: String,
      required: true,
      trim: true,
      uppercase: true,
    },
    buyPrice: {
      type: Number,
      required: true,
      min: 0,
    },
    quantity: {
      type: Number,
      required: true,
      min: 0,
    },
    notes: {
      type: String,
      default: "",
      trim: true,
    },
  },
  { timestamps: true }
)

stockHoldingSchema.index({ userId: 1, symbol: 1 })

const StockHolding = mongoose.models.StockHolding || mongoose.model("StockHolding", stockHoldingSchema)
export default StockHolding
