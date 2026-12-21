try {
  if (typeof process.loadEnvFile === "function") {
    process.loadEnvFile()
  }
} catch {}
import http from "http"
import mongoose from "mongoose"
import app from "./app.mjs"
import { connectDB } from "./config/database.mjs"
import { syncCommentCounts } from "./sync_comment_counts.mjs"
import { initSocketIO } from "./services/socketService.mjs"

const PORT = process.env.PORT || 3001

async function startServer() {
  await connectDB()
  await syncCommentCounts()

  const server = http.createServer(app)
  // Explicit timeouts to mitigate slowloris / hung connections
  server.requestTimeout = 30_000
  server.headersTimeout = 15_000
  server.keepAliveTimeout = 65_000

  const io = initSocketIO(server)

  server.listen(PORT, "0.0.0.0", 4096, () => {
    console.log(`[Node Backend] Running on http://127.0.0.1:${PORT} with Socket.IO enabled`)
  })

  const shutdown = (signal) => {
    console.log(`[Node Backend] Received ${signal}, shutting down gracefully...`)
    if (io && typeof io.close === "function") {
      io.close()
    }
    server.close(async () => {
      try {
        await mongoose.connection.close()
      } catch {}
      process.exit(0)
    })
    setTimeout(() => process.exit(1), 10_000).unref()
  }

  process.on("SIGTERM", () => shutdown("SIGTERM"))
  process.on("SIGINT", () => shutdown("SIGINT"))
}

startServer()
