import mongoose from "mongoose"

const tradingWalletSchema = new mongoose.Schema(
  {
    userId: {
      type: String,
      required: true,
      unique: true,
      index: true,
    },
    initialGrant: {
      type: Number,
      default: 100000,
      immutable: true,
    },
    cashBalance: {
      type: Number,
      default: 100000,
      min: 0,
    },
    locked: {
      type: Boolean,
      default: true,
      immutable: true,
    },
    currency: {
      type: String,
      default: "INR",
      immutable: true,
    },
  },
  { timestamps: true }
)

const TradingWallet = mongoose.models.TradingWallet || mongoose.model("TradingWallet", tradingWalletSchema)
export default TradingWallet
